package com.retailpos.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Looper
import android.util.Log
import com.retailpos.app.domain.RetailUnits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

data class GlobalCatalogEntry(
    val id: Long,
    val barcode: String,
    val barcodeVerified: Boolean,
    val productName: String,
    val brand: String,
    val category: String,
    val subCategory: String,
    val itemType: String,
    val packSize: String,
    val billingUnit: String,
    val quickQtyPresets: List<String>,
    val mrpPaise: Long?,
    val sellingPricePaise: Long?,
    val estimatedPurchaseCostPaise: Long?,
    val isCostEstimated: Boolean,
    val gstSlabPct: Int,
    val hsnCode: String,
    val searchAliasesEnHi: String,
    val source: String,
)

/**
 * Read-only repository backed by the pre-indexed `global_catalog.sqlite.gz` asset.
 * Decompresses once to `context.getDatabasePath("global_catalog.db")` on `Dispatchers.IO`.
 * Never touches `RetailPosDatabase` or its Supabase outbox sync tables.
 */
class GlobalCatalogRepository(
    private val context: Context,
    private val dbFileOverride: File? = null,
) {
    private val initMutex = Mutex()
    @Volatile
    private var db: SQLiteDatabase? = null

    private suspend fun ensureOpen(): SQLiteDatabase? = withContext(Dispatchers.IO) {
        check(Looper.myLooper() != Looper.getMainLooper()) {
            "GlobalCatalogRepository must never be queried on the main thread."
        }
        db?.takeIf { it.isOpen }?.let { return@withContext it }
        initMutex.withLock {
            db?.takeIf { it.isOpen }?.let { return@withLock it }
            val targetFile = dbFileOverride ?: context.getDatabasePath(DB_NAME)
            if (!targetFile.exists() || targetFile.length() == 0L) {
                targetFile.parentFile?.mkdirs()
                val tmpFile = File(targetFile.parentFile, "$DB_NAME.tmp")
                runCatching {
                    context.assets.open(ASSET_PATH).use { raw ->
                        GZIPInputStream(raw).use { gz ->
                            tmpFile.outputStream().use { out ->
                                gz.copyTo(out)
                            }
                        }
                    }
                    if (tmpFile.exists() && tmpFile.length() > 0L) {
                        tmpFile.renameTo(targetFile)
                    }
                }.onFailure { e ->
                    Log.e(TAG, "Failed to decompress $ASSET_PATH to ${targetFile.absolutePath}", e)
                    tmpFile.delete()
                }
            }
            if (!targetFile.exists() || targetFile.length() == 0L) {
                Log.e(TAG, "Global catalog DB missing or empty at ${targetFile.absolutePath}")
                return@withLock null
            }
            SQLiteDatabase.openDatabase(
                targetFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY,
            ).also { opened ->
                db = opened
                runCatching {
                    opened.rawQuery("SELECT COUNT(*) FROM global_catalog", null).use { c ->
                        if (c.moveToFirst()) {
                            Log.d(TAG, "Opened global_catalog (${c.getLong(0)} SKUs)")
                        }
                    }
                }
            }
        }
    }

    suspend fun findByBarcode(barcode: String): GlobalCatalogEntry? = withContext(Dispatchers.IO) {
        val clean = barcode.trim()
        if (!RetailUnits.isValidRetailBarcode(clean)) {
            Log.d(TAG, "Rejected invalid barcode '$clean'")
            return@withContext null
        }
        val database = ensureOpen() ?: return@withContext null
        val candidates = linkedSetOf(clean).apply {
            val trimmed = clean.trimStart('0')
            if (trimmed.isNotEmpty()) add(trimmed)
            if (clean.length < 13) add(clean.padStart(13, '0'))
        }.toList()
        val placeholders = candidates.joinToString(",") { "?" }
        database.rawQuery(
            """
            SELECT id, barcode, barcode_verified, product_name, brand, category, sub_category,
                   item_type, pack_size, billing_unit, quick_qty_presets,
                   mrp_paise, selling_price_paise, estimated_purchase_cost_paise,
                   is_cost_estimated, gst_slab_pct, hsn_code, search_aliases_en_hi, source
            FROM global_catalog
            WHERE barcode IN ($placeholders)
            LIMIT 1
            """.trimIndent(),
            candidates.toTypedArray(),
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.toEntry().also { Log.d(TAG, "Barcode hit '$clean' -> ${it.productName}") }
            } else {
                Log.d(TAG, "Barcode miss '$clean'")
                null
            }
        }
    }

    suspend fun search(
        query: String,
        itemType: String? = null,
        limit: Int = 20,
    ): List<GlobalCatalogEntry> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()
        val database = ensureOpen() ?: return@withContext emptyList()
        val like = "%$q%"
        val prefix = "$q%"
        val sql = buildString {
            append(
                """
                SELECT id, barcode, barcode_verified, product_name, brand, category, sub_category,
                       item_type, pack_size, billing_unit, quick_qty_presets,
                       mrp_paise, selling_price_paise, estimated_purchase_cost_paise,
                       is_cost_estimated, gst_slab_pct, hsn_code, search_aliases_en_hi, source
                FROM global_catalog
                WHERE (product_name LIKE ? OR brand LIKE ? OR search_aliases_en_hi LIKE ?)
                """.trimIndent()
            )
            if (itemType != null) {
                append(" AND item_type = ?")
            }
            append(
                """
                ORDER BY
                    CASE WHEN product_name LIKE ? THEN 0
                         WHEN search_aliases_en_hi LIKE ? THEN 1
                         ELSE 2 END,
                    LENGTH(product_name) ASC
                LIMIT ?
                """.trimIndent()
            )
        }
        val args = buildList {
            add(like)
            add(like)
            add(like)
            if (itemType != null) add(itemType)
            add(prefix)
            add(like)
            add(limit.toString())
        }.toTypedArray()

        database.rawQuery(sql, args).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(cursor.toEntry())
                }
            }
        }
    }

    suspend fun getLooseStaples(): List<GlobalCatalogEntry> = withContext(Dispatchers.IO) {
        val database = ensureOpen() ?: return@withContext emptyList()
        database.rawQuery(
            """
            SELECT id, barcode, barcode_verified, product_name, brand, category, sub_category,
                   item_type, pack_size, billing_unit, quick_qty_presets,
                   mrp_paise, selling_price_paise, estimated_purchase_cost_paise,
                   is_cost_estimated, gst_slab_pct, hsn_code, search_aliases_en_hi, source
            FROM global_catalog
            WHERE source = 'KIRANA_LOOSE_STAPLE'
            ORDER BY id ASC
            """.trimIndent(),
            null,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(cursor.toEntry())
                }
            }
        }
    }

    /**
     * Optional online fallback (1.5s timeout, never blocking offline checkout).
     */
    suspend fun fetchFromOpenFoodFacts(barcode: String): GlobalCatalogEntry? = withContext(Dispatchers.IO) {
        val clean = barcode.trim()
        if (!RetailUnits.isValidRetailBarcode(clean)) return@withContext null
        runCatching {
            val url = URL("https://world.openfoodfacts.org/api/v2/product/$clean.json?fields=product_name,brands,quantity,categories")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                requestMethod = "GET"
                setRequestProperty("User-Agent", "RetailPOS-Android/3.0")
            }
            try {
                if (conn.responseCode != 200) return@runCatching null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val root = Json.parseToJsonElement(body).jsonObject
                val status = root["status"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
                if (status != 1) return@runCatching null
                val product = root["product"]?.jsonObject ?: return@runCatching null
                val name = product["product_name"]?.jsonPrimitive?.content?.trim().orEmpty()
                if (name.isBlank()) return@runCatching null
                val brand = product["brands"]?.jsonPrimitive?.content?.split(",")?.firstOrNull()?.trim().orEmpty()
                val pack = product["quantity"]?.jsonPrimitive?.content?.trim().orEmpty()
                GlobalCatalogEntry(
                    id = -1L,
                    barcode = clean,
                    barcodeVerified = true,
                    productName = name,
                    brand = brand,
                    category = "General Grocery & Kirana",
                    subCategory = "General",
                    itemType = "PACKED",
                    packSize = pack,
                    billingUnit = "pc",
                    quickQtyPresets = listOf("1", "2", "5"),
                    mrpPaise = null,
                    sellingPricePaise = null,
                    estimatedPurchaseCostPaise = null,
                    isCostEstimated = false,
                    gstSlabPct = 12,
                    hsnCode = "2106",
                    searchAliasesEnHi = "",
                    source = "OPEN_FOOD_FACTS_LIVE",
                )
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun android.database.Cursor.toEntry(): GlobalCatalogEntry {
        val presetsRaw = getString(10).orEmpty()
        return GlobalCatalogEntry(
            id = getLong(0),
            barcode = getString(1).orEmpty(),
            barcodeVerified = getInt(2) == 1,
            productName = getString(3).orEmpty(),
            brand = getString(4).orEmpty(),
            category = getString(5).orEmpty(),
            subCategory = getString(6).orEmpty(),
            itemType = getString(7).orEmpty(),
            packSize = getString(8).orEmpty(),
            billingUnit = getString(9).orEmpty(),
            quickQtyPresets = presetsRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() },
            mrpPaise = if (isNull(11)) null else getLong(11),
            sellingPricePaise = if (isNull(12)) null else getLong(12),
            estimatedPurchaseCostPaise = if (isNull(13)) null else getLong(13),
            isCostEstimated = getInt(14) == 1,
            gstSlabPct = getInt(15),
            hsnCode = getString(16).orEmpty(),
            searchAliasesEnHi = getString(17).orEmpty(),
            source = getString(18).orEmpty(),
        )
    }

    companion object {
        private const val TAG = "GlobalCatalogRepo"
        const val DB_NAME = "global_catalog.db"
        const val ASSET_PATH = "catalog/global_catalog.sqlite.gz"

        @Volatile
        private var instance: GlobalCatalogRepository? = null

        fun getInstance(context: Context): GlobalCatalogRepository {
            return instance ?: synchronized(this) {
                instance ?: GlobalCatalogRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
