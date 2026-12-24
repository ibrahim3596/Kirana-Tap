package com.retailpos.app.data

import android.content.Context
import com.retailpos.app.camera.ParsedProductSuggestion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Shared global product metadata keyed by barcode, separated from shop-local
 * pricing, stock, and expiry fields.
 */
data class CollectiveProductEntry(
    val barcode: String,
    val name: String,
    val brand: String,
    val packVariant: String,
    val unit: String,
    val category: String,
    val mrpPaise: Long?,
    val iconPath: String? = null,
    val contributorShopCount: Int = 1,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

/**
 * Offline-first collective product catalog cache.
 * Stores shared barcode -> product metadata locally.
 */
class CollectiveCatalogRepository(
    private val context: Context,
) {
    private val lock = Any()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheFile = File(context.applicationContext.filesDir, "collective_catalog.json")
    private val entries = linkedMapOf<String, CollectiveProductEntry>()
    private var loaded = false

    companion object {
        @Volatile
        private var instance: CollectiveCatalogRepository? = null

        fun getInstance(context: Context): CollectiveCatalogRepository {
            return instance ?: synchronized(this) {
                instance ?: CollectiveCatalogRepository(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }

    init {
        ioScope.launch {
            loadFromDisk()
        }
    }

    fun lookupByBarcode(barcode: String): CollectiveProductEntry? {
        val clean = barcode.trim()
        if (clean.isBlank()) return null
        loadFromDisk()
        return synchronized(lock) { entries[clean] }
    }

    fun allEntries(): List<CollectiveProductEntry> {
        loadFromDisk()
        return synchronized(lock) { entries.values.toList() }
    }

    fun upsertFromScan(
        suggestion: ParsedProductSuggestion,
        iconPath: String? = null,
    ): CollectiveProductEntry? {
        val cleanBarcode = suggestion.barcode.trim()
        if (cleanBarcode.isBlank()) return null

        val saved = synchronized(lock) {
            val existing = entries[cleanBarcode]
            val merged = CollectiveProductEntry(
                barcode = cleanBarcode,
                name = suggestion.name.takeIf { it.isNotBlank() && it != "Possible product name" }
                    ?: existing?.name.orEmpty(),
                brand = suggestion.brand.ifBlank { existing?.brand.orEmpty() },
                packVariant = suggestion.packVariant.ifBlank { existing?.packVariant.orEmpty() },
                unit = suggestion.unit.ifBlank { existing?.unit ?: "pc" },
                category = suggestion.category.ifBlank { existing?.category.orEmpty() },
                mrpPaise = suggestion.mrpPaise ?: existing?.mrpPaise,
                iconPath = iconPath ?: existing?.iconPath,
                contributorShopCount = (existing?.contributorShopCount ?: 0) + 1,
                updatedAtMillis = System.currentTimeMillis(),
            )
            entries[cleanBarcode] = merged
            merged to entries.values.toList()
        }
        ioScope.launch {
            saveSnapshotToDisk(saved.second)
        }
        return saved.first
    }

    private fun loadFromDisk() {
        synchronized(lock) {
            if (loaded) return
            loaded = true
            if (!cacheFile.exists()) return
            runCatching {
                val arr = JSONArray(cacheFile.readText())
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val barcode = obj.optString("barcode").trim()
                    if (barcode.isNotBlank()) {
                        entries[barcode] = CollectiveProductEntry(
                            barcode = barcode,
                            name = obj.optString("name"),
                            brand = obj.optString("brand"),
                            packVariant = obj.optString("packVariant"),
                            unit = obj.optString("unit", "pc"),
                            category = obj.optString("category"),
                            mrpPaise = if (obj.has("mrpPaise") && !obj.isNull("mrpPaise")) obj.getLong("mrpPaise") else null,
                            iconPath = obj.optString("iconPath").takeIf { it.isNotBlank() },
                            contributorShopCount = obj.optInt("contributorShopCount", 1),
                            updatedAtMillis = obj.optLong("updatedAtMillis", 0L),
                        )
                    }
                }
            }
        }
    }

    private fun saveSnapshotToDisk(snapshot: List<CollectiveProductEntry>) {
        synchronized(lock) {
            runCatching {
                val arr = JSONArray()
                snapshot.forEach { entry ->
                    arr.put(
                        JSONObject().apply {
                            put("barcode", entry.barcode)
                            put("name", entry.name)
                            put("brand", entry.brand)
                            put("packVariant", entry.packVariant)
                            put("unit", entry.unit)
                            put("category", entry.category)
                            put("mrpPaise", entry.mrpPaise)
                            put("iconPath", entry.iconPath.orEmpty())
                            put("contributorShopCount", entry.contributorShopCount)
                            put("updatedAtMillis", entry.updatedAtMillis)
                        }
                    )
                }
                cacheFile.parentFile?.mkdirs()
                val tmpFile = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
                tmpFile.writeText(arr.toString())
                if (!tmpFile.renameTo(cacheFile)) {
                    tmpFile.delete()
                }
            }
        }
    }
}
