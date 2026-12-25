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
import kotlinx.serialization.json.jsonArray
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
 * Decompresses once to `context.getDatabasePath("global_catalog_v2.db")` on `Dispatchers.IO`.
 * Never touches `RetailPosDatabase` or its Supabase outbox sync tables.
 */
class GlobalCatalogRepository(
    private val context: Context,
    private val dbFileOverride: File? = null,
) {
    private val initMutex = Mutex()
    @Volatile
    private var db: SQLiteDatabase? = null
    @Volatile
    private var hasKiranaCoreTier: Boolean = false
    private val gst2Lookup: Gst2MetadataLookup by lazy { Gst2MetadataLookup.getInstance(context) }

    private suspend fun ensureOpen(): SQLiteDatabase? = withContext(Dispatchers.IO) {
        check(Looper.myLooper() != Looper.getMainLooper()) {
            "GlobalCatalogRepository must never be queried on the main thread."
        }
        db?.takeIf { it.isOpen }?.let { return@withContext it }
        initMutex.withLock {
            db?.takeIf { it.isOpen }?.let { return@withLock it }
            val targetFile = dbFileOverride ?: context.getDatabasePath(DB_NAME)
            if (dbFileOverride == null) {
                listOf(LEGACY_DB_NAME, "$LEGACY_DB_NAME-wal", "$LEGACY_DB_NAME-shm", "$LEGACY_DB_NAME.tmp").forEach { oldName ->
                    val oldFile = context.getDatabasePath(oldName)
                    if (oldFile.exists()) {
                        runCatching { oldFile.delete() }
                    }
                }
            }
            val stampFile = if (dbFileOverride == null) File(context.filesDir, STAMP_FILE_NAME) else null
            val resolvedAsset = if (dbFileOverride == null) resolveAssetStamp() else null
            val expectedStamp = resolvedAsset?.let { "${it.first}:${it.second}" }
            val currentStamp = stampFile?.takeIf { it.exists() }?.let { runCatching { it.readText().trim() }.getOrNull() }
            val needsExtract = !targetFile.exists() || targetFile.length() == 0L ||
                (expectedStamp != null && currentStamp != expectedStamp)
            if (needsExtract) {
                targetFile.parentFile?.mkdirs()
                val tmpFile = File(targetFile.parentFile, "$DB_NAME.tmp")
                val candidates = listOfNotNull(resolvedAsset?.first) +
                    listOf(RAW_ASSET_PATH, ASSET_PATH).filterNot { it == resolvedAsset?.first }
                var extracted = false
                for (assetName in candidates) {
                    val result = runCatching {
                        context.assets.open(assetName).use { raw ->
                            val buffered = raw.buffered()
                            buffered.mark(2)
                            val b0 = buffered.read()
                            val b1 = buffered.read()
                            buffered.reset()
                            val isGzip = (b0 == 0x1F && b1 == 0x8B)
                            if (isGzip) {
                                GZIPInputStream(buffered).use { gz ->
                                    tmpFile.outputStream().use { out -> gz.copyTo(out) }
                                }
                            } else {
                                tmpFile.outputStream().use { out -> buffered.copyTo(out) }
                            }
                        }
                        if (tmpFile.exists() && tmpFile.length() > 0L) {
                            if (targetFile.exists()) targetFile.delete()
                            extracted = tmpFile.renameTo(targetFile)
                        }
                    }
                    if (extracted) {
                        if (stampFile != null && expectedStamp != null && assetName == resolvedAsset?.first) {
                            writeStampAtomically(stampFile, expectedStamp)
                        }
                        Log.d(TAG, "Prepared global catalog from asset '$assetName'")
                        break
                    }
                    result.exceptionOrNull()?.let { e ->
                        if (e !is java.io.FileNotFoundException) {
                            Log.e(TAG, "Failed to extract $assetName to ${targetFile.absolutePath}", e)
                        }
                        tmpFile.delete()
                    }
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
                hasKiranaCoreTier = runCatching {
                    opened.rawQuery(
                        "SELECT 1 FROM global_catalog WHERE source IN ('KIRANA_CORE_PACKED', 'KIRANA_CORE_LOOSE') LIMIT 1",
                        null,
                    ).use { c -> c.moveToFirst() }
                }.getOrDefault(false)
                runCatching {
                    opened.rawQuery("SELECT COUNT(*) FROM global_catalog", null).use { c ->
                        if (c.moveToFirst()) {
                            Log.d(TAG, "Opened global_catalog (${c.getLong(0)} SKUs, hasKiranaCoreTier=$hasKiranaCoreTier)")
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
            ORDER BY CASE WHEN source = 'KIRANA_CORE_PACKED' THEN 0 ELSE 1 END, id ASC
            LIMIT 1
            """.trimIndent(),
            candidates.toTypedArray(),
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                val baseEntry = cursor.toEntry()
                val enriched = if (baseEntry.mrpPaise == null || baseEntry.mrpPaise <= 0L) {
                    val fallbackMrp = findMrpFallbackPaise(baseEntry.brand, baseEntry.productName, baseEntry.packSize)
                    if (fallbackMrp != null && fallbackMrp > 0L) {
                        baseEntry.copy(
                            mrpPaise = fallbackMrp,
                            sellingPricePaise = baseEntry.sellingPricePaise ?: fallbackMrp,
                        )
                    } else {
                        baseEntry
                    }
                } else {
                    baseEntry
                }
                enriched.also { Log.d(TAG, "Barcode hit '$clean' -> ${it.productName} (mrp=${it.mrpPaise}, src=${it.source})") }
            } else {
                Log.d(TAG, "Barcode miss '$clean'")
                null
            }
        }
    }

    /**
     * Looks up a likely MRP in paise from rows with known `mrp_paise > 0`
     * (e.g. `BIGBASKET_INDIA` / `PACKSENSE_PLUS_BIGBASKET_MRP`) when a barcode hit
     * has no MRP in the offline asset.
     */
    suspend fun findMrpFallbackPaise(
        brand: String,
        productName: String,
        packSize: String,
    ): Long? = withContext(Dispatchers.IO) {
        val database = ensureOpen() ?: return@withContext null
        val cleanBrand = brand.trim()
        val cleanPack = packSize.trim().lowercase().replace(" ", "")
        val stopWords = setOf("the", "and", "for", "with", "pack", "new", "india", "indian", "gms", "gm", "kg", "ml", "ltr", "pc", "pcs")
        val tokens = productName.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 3 && it !in stopWords && !it.all(Char::isDigit) }
            .distinct()
            .take(3)
        if (tokens.isEmpty() && cleanBrand.isBlank()) return@withContext null

        val conditions = mutableListOf("mrp_paise > 0")
        val args = mutableListOf<String>()
        if (cleanBrand.isNotBlank()) {
            conditions.add("LOWER(brand) LIKE ? ESCAPE '\\'")
            args.add("%${escapeLike(cleanBrand.lowercase())}%")
        }
        if (tokens.isNotEmpty()) {
            conditions.add("LOWER(product_name) LIKE ? ESCAPE '\\'")
            args.add("%${escapeLike(tokens.first())}%")
        }
        val sql = """
            SELECT mrp_paise, product_name, pack_size, brand
            FROM global_catalog
            WHERE ${conditions.joinToString(" AND ")}
            ORDER BY CASE WHEN source = 'PACKSENSE_PLUS_BIGBASKET_MRP' THEN 0 WHEN source = 'BIGBASKET_INDIA' THEN 1 ELSE 2 END
            LIMIT 25
        """.trimIndent()
        var bestMrp: Long? = null
        var bestScore = 0
        runCatching {
            database.rawQuery(sql, args.toTypedArray()).use { cursor ->
                while (cursor.moveToNext()) {
                    val mrp = cursor.getLong(0)
                    if (mrp <= 0L) continue
                    val rowName = cursor.getString(1).orEmpty().lowercase()
                    val rowPack = cursor.getString(2).orEmpty().lowercase().replace(" ", "")
                    val rowBrand = cursor.getString(3).orEmpty().lowercase()
                    var score = 0
                    var tokenMatches = 0
                    if (cleanBrand.isNotBlank() && rowBrand.contains(cleanBrand.lowercase())) score += 3
                    tokens.forEach { t ->
                        if (rowName.contains(t)) {
                            tokenMatches += 1
                            score += 2
                        }
                    }
                    if (tokens.isNotEmpty() && tokenMatches < 1) continue
                    if (cleanPack.isNotBlank() && (rowPack == cleanPack || rowName.replace(" ", "").contains(cleanPack))) {
                        score += 4
                    }
                    if (score > bestScore && score >= 4) {
                        bestScore = score
                        bestMrp = mrp
                    }
                }
            }
        }
        bestMrp
    }

    suspend fun search(
        query: String,
        itemType: String? = null,
        limit: Int = 20,
    ): List<GlobalCatalogEntry> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()
        val database = ensureOpen() ?: return@withContext emptyList()
        val sql = buildSearchSql(itemType = itemType, hasKiranaCoreTier = hasKiranaCoreTier)
        val queryLimit = (limit * 2).coerceAtLeast(limit)

        fun executeSearchTerm(term: String): List<GlobalCatalogEntry> {
            val escaped = escapeLike(term)
            val like = "%$escaped%"
            val prefix = "$escaped%"
            val args = buildList {
                add(like)
                add(like)
                add(like)
                if (itemType != null) add(itemType)
                add(term)
                add(prefix)
                add(term)
                add(prefix)
                add("%,$escaped%")
                add(queryLimit.toString())
            }.toTypedArray()
            return database.rawQuery(sql, args).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(cursor.toEntry())
                    }
                }
            }
        }

        val seen = HashSet<Triple<String, String, String>>()
        val results = mutableListOf<GlobalCatalogEntry>()

        fun appendUnique(entries: List<GlobalCatalogEntry>) {
            for (entry in entries) {
                val key = Triple(
                    entry.productName.trim().lowercase(),
                    entry.brand.trim().lowercase(),
                    entry.packSize.trim().lowercase(),
                )
                if (seen.add(key)) {
                    results.add(entry)
                    if (results.size >= limit) return
                }
            }
        }

        appendUnique(executeSearchTerm(q))

        // When direct LIKE hits are sparse, expand Hinglish/regional synonyms via GST 2.0 metadata pack
        if (results.size < minOf(limit, 5)) {
            val qLower = q.lowercase()
            val expandedTerms = gst2Lookup.expandHinglishTokens(q)
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals(qLower, ignoreCase = true) }
                .distinct()
            val joinedExpanded = expandedTerms.joinToString(" ").trim()
            val candidates = buildList {
                if (joinedExpanded.isNotEmpty() && !joinedExpanded.equals(qLower, ignoreCase = true)) {
                    add(joinedExpanded)
                }
                addAll(expandedTerms)
            }.distinct()
            for (term in candidates) {
                if (results.size >= limit) break
                appendUnique(executeSearchTerm(term))
            }
        }

        results
    }

    /**
     * Disambiguates barcode-less Indian packs by Brand/Name hint + MRP (±5%) + Net Weight (±10%).
     */
    suspend fun matchByTriplet(
        brandOrNameHint: String,
        mrpPaise: Long?,
        netWeightGrams: Double?,
        limit: Int = 5,
    ): List<GlobalCatalogEntry> = withContext(Dispatchers.IO) {
        val hint = brandOrNameHint.trim()
        if (hint.isEmpty() && mrpPaise == null && netWeightGrams == null) return@withContext emptyList()
        val database = ensureOpen() ?: return@withContext emptyList()

        val conditions = mutableListOf<String>()
        val args = mutableListOf<String>()

        val hintTokens = hint.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 }
            .distinct()
        val expandedHintTokens = gst2Lookup.expandHinglishTokens(hint)
            .flatMap { it.split(Regex("\\s+")) }
            .map { it.replace(Regex("[^a-z0-9]"), "") }
            .filter { it.length >= 2 }
            .distinct()
        val matchTokens = (hintTokens + expandedHintTokens).distinct()

        if (matchTokens.isNotEmpty()) {
            val sqlTokens = matchTokens.take(4)
            val tokenClauses = sqlTokens.joinToString(" OR ") {
                "(LOWER(product_name) LIKE ? ESCAPE '\\' OR LOWER(brand) LIKE ? ESCAPE '\\' OR LOWER(search_aliases_en_hi) LIKE ? ESCAPE '\\')"
            }
            conditions.add("($tokenClauses)")
            sqlTokens.forEach { t ->
                val pattern = "%${escapeLike(t)}%"
                args.add(pattern)
                args.add(pattern)
                args.add(pattern)
            }
        }

        if (mrpPaise != null && mrpPaise > 0L) {
            val minMrp = (mrpPaise * 0.95).toLong().coerceAtLeast(1L)
            val maxMrp = kotlin.math.ceil(mrpPaise * 1.05).toLong()
            conditions.add("mrp_paise BETWEEN ? AND ?")
            args.add(minMrp.toString())
            args.add(maxMrp.toString())
        }

        if (conditions.isEmpty()) return@withContext emptyList()

        val orderByClause = if (mrpPaise != null && mrpPaise > 0L) {
            args.add(mrpPaise.toString())
            "ABS(COALESCE(mrp_paise, 0) - ?) ASC, CASE WHEN source IN ('KIRANA_CORE_PACKED', 'KIRANA_CORE_LOOSE') THEN 0 ELSE 1 END, product_name COLLATE NOCASE ASC"
        } else {
            "CASE WHEN source IN ('KIRANA_CORE_PACKED', 'KIRANA_CORE_LOOSE') THEN 0 ELSE 1 END, CASE WHEN mrp_paise > 0 THEN 0 ELSE 1 END, product_name COLLATE NOCASE ASC"
        }

        val sql = """
            SELECT id, barcode, barcode_verified, product_name, brand, category, sub_category,
                   item_type, pack_size, billing_unit, quick_qty_presets,
                   mrp_paise, selling_price_paise, estimated_purchase_cost_paise,
                   is_cost_estimated, gst_slab_pct, hsn_code, search_aliases_en_hi, source
            FROM global_catalog
            WHERE ${conditions.joinToString(" AND ")}
            ORDER BY $orderByClause
            LIMIT 160
        """.trimIndent()

        val scored = mutableListOf<Pair<Int, GlobalCatalogEntry>>()
        database.rawQuery(sql, args.toTypedArray()).use { cursor ->
            while (cursor.moveToNext()) {
                val entry = cursor.toEntry()
                var score = 0

                if (matchTokens.isNotEmpty()) {
                    val haystack = "${entry.brand} ${entry.productName} ${entry.searchAliasesEnHi}".lowercase()
                    val matchedCount = matchTokens.count { haystack.contains(it) }
                    score += matchedCount * 3
                    if (hint.isNotEmpty() && entry.brand.trim().equals(hint, ignoreCase = true)) {
                        score += 5
                    }
                }

                if (mrpPaise != null && mrpPaise > 0L) {
                    val rowMrp = entry.mrpPaise ?: continue
                    val mrpDiffRatio = kotlin.math.abs(rowMrp - mrpPaise).toDouble() / mrpPaise.toDouble()
                    if (mrpDiffRatio > 0.05) continue
                    score += ((1.0 - mrpDiffRatio / 0.05) * 6.0).toInt().coerceAtLeast(1)
                }

                if (netWeightGrams != null && netWeightGrams > 0.0) {
                    val rowWeight = parsePackWeightGrams(entry.packSize)
                        ?: parsePackWeightGrams(entry.productName)
                        ?: continue
                    val weightDiffRatio = kotlin.math.abs(rowWeight - netWeightGrams) / netWeightGrams
                    if (weightDiffRatio > 0.10) continue
                    score += ((1.0 - weightDiffRatio / 0.10) * 6.0).toInt().coerceAtLeast(1)
                }

                if (score > 0) {
                    if (entry.source == "KIRANA_CORE_PACKED" || entry.source == "KIRANA_CORE_LOOSE") {
                        score += 2
                    }
                    scored.add(score to entry)
                }
            }
        }

        val seen = HashSet<Triple<String, String, String>>()
        scored.sortedByDescending { it.first }
            .map { it.second }
            .filter { entry ->
                seen.add(
                    Triple(
                        entry.productName.trim().lowercase(),
                        entry.brand.trim().lowercase(),
                        entry.packSize.trim().lowercase(),
                    )
                )
            }
            .take(limit)
    }

    suspend fun getLooseStaples(): List<GlobalCatalogEntry> = withContext(Dispatchers.IO) {
        val database = ensureOpen() ?: return@withContext emptyList()
        val whereClause = if (hasKiranaCoreTier) {
            "WHERE source = 'KIRANA_CORE_LOOSE'"
        } else {
            "WHERE source IN ('KIRANA_CORE_LOOSE', 'KIRANA_LOOSE_STAPLE')"
        }
        database.rawQuery(
            """
            SELECT id, barcode, barcode_verified, product_name, brand, category, sub_category,
                   item_type, pack_size, billing_unit, quick_qty_presets,
                   mrp_paise, selling_price_paise, estimated_purchase_cost_paise,
                   is_cost_estimated, gst_slab_pct, hsn_code, search_aliases_en_hi, source
            FROM global_catalog
            $whereClause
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
     * Device-IP HTTP fallback waterfall: OFF v3 -> OBF v3 -> OPF v3.
     * Uses a 30-day local negative cache in SharedPreferences so missing barcodes never stall twice.
     */
    suspend fun fetchFromOpenFoodFacts(barcode: String): GlobalCatalogEntry? = withContext(Dispatchers.IO) {
        val clean = barcode.trim()
        if (!RetailUnits.isValidRetailBarcode(clean)) return@withContext null

        val negPrefs = context.applicationContext.getSharedPreferences(NEG_CACHE_PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val cachedMissAt = negPrefs.getLong(clean, 0L)
        if (cachedMissAt > 0L && (now - cachedMissAt) < NEG_CACHE_TTL_MS) {
            return@withContext null
        }

        val endpoints = listOf(
            "https://world.openfoodfacts.org/api/v3/product/$clean.json?fields=product_name,brands,quantity,categories_tags,image_front_small_url" to "OPEN_FOOD_FACTS_LIVE",
            "https://world.openbeautyfacts.org/api/v3/product/$clean.json?fields=product_name,brands,quantity,categories_tags,image_front_small_url" to "OPEN_BEAUTY_FACTS_LIVE",
            "https://world.openproductsfacts.org/api/v3/product/$clean.json?fields=product_name,brands,quantity,categories_tags,image_front_small_url" to "OPEN_PRODUCTS_FACTS_LIVE",
        )

        var allDefinitive404 = endpoints.isNotEmpty()
        for ((endpoint, sourceTag) in endpoints) {
            var endpointWasDefinitive404 = false
            val hit = runCatching {
                val url = URL(endpoint)
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 2000
                    readTimeout = 2000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "KiranaTap-Android/1.0")
                }
                try {
                    val code = conn.responseCode
                    if (code == 404) {
                        endpointWasDefinitive404 = true
                        return@runCatching null
                    }
                    if (code != 200) return@runCatching null
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val root = Json.parseToJsonElement(body).jsonObject
                    val statusStr = root["status"]?.jsonPrimitive?.content.orEmpty()
                    if (statusStr == "failure" || statusStr == "0") {
                        endpointWasDefinitive404 = true
                        return@runCatching null
                    }
                    val product = root["product"]?.jsonObject ?: return@runCatching null
                    val name = product["product_name"]?.jsonPrimitive?.content?.trim().orEmpty()
                    if (name.isBlank()) return@runCatching null
                    val brand = product["brands"]?.jsonPrimitive?.content?.split(",")?.firstOrNull()?.trim().orEmpty()
                    val pack = product["quantity"]?.jsonPrimitive?.content?.trim().orEmpty()
                    val rawCategory = product["categories_tags"]?.jsonArray
                        ?.firstOrNull()?.jsonPrimitive?.content
                        ?.substringAfter(":")
                        ?.replace("-", " ")
                        ?.replaceFirstChar { it.titlecase() }
                        ?.takeIf { it.isNotBlank() }
                        ?: "General Grocery & Kirana"
                    val inferredSlab = gst2Lookup.inferGstSlabPct("$name $rawCategory")
                    GlobalCatalogEntry(
                        id = -1L,
                        barcode = clean,
                        barcodeVerified = true,
                        productName = name,
                        brand = brand,
                        category = rawCategory,
                        subCategory = "General",
                        itemType = "PACKED",
                        packSize = pack,
                        billingUnit = "pc",
                        quickQtyPresets = listOf("1", "2", "5"),
                        mrpPaise = null,
                        sellingPricePaise = null,
                        estimatedPurchaseCostPaise = null,
                        isCostEstimated = false,
                        gstSlabPct = inferredSlab,
                        hsnCode = "",
                        searchAliasesEnHi = "",
                        source = sourceTag,
                    )
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()

            if (hit != null) {
                negPrefs.edit().remove(clean).apply()
                return@withContext hit
            }
            if (!endpointWasDefinitive404) {
                allDefinitive404 = false
            }
        }

        if (allDefinitive404) {
            negPrefs.edit().putLong(clean, now).apply()
        }
        null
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
            mrpPaise = if (isNull(11)) null else positivePriceOrNull(getLong(11)),
            sellingPricePaise = if (isNull(12)) null else positivePriceOrNull(getLong(12)),
            estimatedPurchaseCostPaise = if (isNull(13)) null else positivePriceOrNull(getLong(13)),
            isCostEstimated = getInt(14) == 1,
            gstSlabPct = getInt(15),
            hsnCode = getString(16).orEmpty(),
            searchAliasesEnHi = getString(17).orEmpty(),
            source = getString(18).orEmpty(),
        )
    }

    private fun resolveAssetStamp(): Pair<String, Long>? {
        for (assetName in listOf(RAW_ASSET_PATH, ASSET_PATH)) {
            val fdResult = runCatching {
                context.assets.openFd(assetName).use { it.length }
            }
            val size = fdResult.getOrElse { err ->
                if (err is java.io.FileNotFoundException) {
                    -1L
                } else {
                    runCatching {
                        context.assets.open(assetName).use { stream ->
                            var total = 0L
                            val buf = ByteArray(8192)
                            while (true) {
                                val n = stream.read(buf)
                                if (n < 0) break
                                total += n
                            }
                            total
                        }
                    }.getOrDefault(-1L)
                }
            }
            if (size > 0L) return assetName to size
        }
        return null
    }

    private fun writeStampAtomically(stampFile: File, stamp: String) {
        runCatching {
            stampFile.parentFile?.mkdirs()
            val tmp = File(stampFile.parentFile, "${stampFile.name}.tmp")
            tmp.writeText(stamp)
            if (!tmp.renameTo(stampFile)) {
                tmp.delete()
            }
        }
    }

    companion object {
        private const val TAG = "GlobalCatalogRepo"
        private const val LEGACY_DB_NAME = "global_catalog.db"
        const val DB_NAME = "global_catalog_v2.db"
        const val STAMP_FILE_NAME = "global_catalog_v2.stamp"
        const val RAW_ASSET_PATH = "catalog/global_catalog.sqlite"
        const val ASSET_PATH = "catalog/global_catalog.sqlite.gz"
        private const val NEG_CACHE_PREFS = "global_catalog_neg_cache"
        private const val NEG_CACHE_TTL_MS = 30L * 24L * 60L * 60L * 1000L

        internal fun escapeLike(raw: String): String =
            raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

        internal fun positivePriceOrNull(raw: Long?): Long? =
            raw?.takeIf { it > 0L }

        internal fun parsePackWeightGrams(raw: String): Double? {
            val s = raw.trim().lowercase()
            if (s.isEmpty()) return null
            // Support multipacks like "2 x 100 g" or "4x70g"
            val multiMatch = Regex("(\\d+)\\s*[x*]\\s*(\\d+(?:\\.\\d+)?)\\s*(kg|kgs|g|gm|gms|gram|grams|ml|l|ltr|ltrs|litre|litres)\\b")
                .find(s)
            if (multiMatch != null) {
                val count = multiMatch.groupValues[1].toDoubleOrNull() ?: return null
                val qty = multiMatch.groupValues[2].toDoubleOrNull() ?: return null
                val unit = multiMatch.groupValues[3]
                val factor = when (unit) {
                    "kg", "kgs", "l", "ltr", "ltrs", "litre", "litres" -> 1000.0
                    else -> 1.0
                }
                return (count * qty * factor).takeIf { it > 0.0 }
            }
            val singleMatch = Regex("(\\d+(?:\\.\\d+)?)\\s*(kg|kgs|g|gm|gms|gram|grams|ml|l|ltr|ltrs|litre|litres)\\b")
                .find(s) ?: return null
            val qty = singleMatch.groupValues[1].toDoubleOrNull() ?: return null
            val unit = singleMatch.groupValues[2]
            val factor = when (unit) {
                "kg", "kgs", "l", "ltr", "ltrs", "litre", "litres" -> 1000.0
                else -> 1.0
            }
            return (qty * factor).takeIf { it > 0.0 }
        }

        internal fun buildSearchSql(itemType: String?, hasKiranaCoreTier: Boolean): String = buildString {
            append(
                """
                SELECT id, barcode, barcode_verified, product_name, brand, category, sub_category,
                       item_type, pack_size, billing_unit, quick_qty_presets,
                       mrp_paise, selling_price_paise, estimated_purchase_cost_paise,
                       is_cost_estimated, gst_slab_pct, hsn_code, search_aliases_en_hi, source
                FROM global_catalog
                WHERE (product_name LIKE ? ESCAPE '\' OR brand LIKE ? ESCAPE '\' OR search_aliases_en_hi LIKE ? ESCAPE '\')
                """.trimIndent()
            )
            if (hasKiranaCoreTier) {
                append(" AND source IN ('KIRANA_CORE_PACKED', 'KIRANA_CORE_LOOSE')")
            }
            if (itemType != null) {
                append(" AND item_type = ?")
            }
            append(
                """
                ORDER BY
                    CASE WHEN LOWER(product_name) = LOWER(?) THEN 0
                         WHEN source IN ('KIRANA_CORE_LOOSE', 'KIRANA_LOOSE_STAPLE') THEN 1
                         WHEN LOWER(product_name) LIKE LOWER(?) ESCAPE '\' THEN 2
                         WHEN LOWER(search_aliases_en_hi) = LOWER(?) OR LOWER(search_aliases_en_hi) LIKE LOWER(?) ESCAPE '\' THEN 2
                         WHEN LOWER(search_aliases_en_hi) LIKE LOWER(?) ESCAPE '\' THEN 3
                         ELSE 4 END,
                    CASE WHEN mrp_paise > 0 THEN 0 ELSE 1 END,
                    CASE WHEN COALESCE(pack_size, '') != '' AND COALESCE(brand, '') != '' THEN 0
                         WHEN COALESCE(pack_size, '') != '' OR COALESCE(brand, '') != '' THEN 1
                         ELSE 2 END,
                    product_name COLLATE NOCASE ASC
                LIMIT ?
                """.trimIndent()
            )
        }

        @Volatile
        private var instance: GlobalCatalogRepository? = null

        fun getInstance(context: Context): GlobalCatalogRepository {
            return instance ?: synchronized(this) {
                instance ?: GlobalCatalogRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
