package com.retailpos.app.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Gs1PrefixEntry(
    val brand: String,
    val category: String? = null,
    val confidence: Double = 1.0,
    val count: Int = 0,
)

@Serializable
data class Gs1PrefixTable(
    val version: Int = 1,
    val source: String = "",
    val entries: Map<String, Gs1PrefixEntry> = emptyMap(),
)

data class Gs1BrandInference(
    val prefix: String,
    val brand: String,
    val category: String?,
    val confidence: Double,
)

/**
 * Offline Longest-Prefix-Match lookup for Indian GS1 `890` barcode company prefixes.
 * Lazy-loads `gs1_890_prefixes.json` from Android assets, or accepts an in-memory map
 * directly for pure JVM unit tests.
 */
class Gs1PrefixLookup private constructor(
    private val loader: () -> Map<String, Gs1PrefixEntry>,
) {
    constructor(entries: Map<String, Gs1PrefixEntry>) : this({ entries })

    constructor(context: Context) : this({ loadFromAssets(context.applicationContext) })

    private val table: Map<String, Gs1PrefixEntry> by lazy(loader)

    /**
     * Validates an Indian GS1 `890` barcode and performs Longest-Prefix-Match
     * from prefix length 10 down to 6.
     */
    fun lookup(barcode: String): Gs1BrandInference? {
        val clean = barcode.trim()
        if (clean.length < MIN_BARCODE_LENGTH || !clean.startsWith(INDIA_PREFIX) || !clean.all(Char::isDigit)) {
            return null
        }
        val map = table
        val maxLen = minOf(MAX_PREFIX_LENGTH, clean.length)
        for (len in maxLen downTo MIN_PREFIX_LENGTH) {
            val prefix = clean.substring(0, len)
            val entry = map[prefix] ?: continue
            return Gs1BrandInference(
                prefix = prefix,
                brand = entry.brand,
                category = entry.category?.takeIf { it.isNotBlank() },
                confidence = entry.confidence,
            )
        }
        return null
    }

    companion object {
        const val ASSET_FILE = "gs1_890_prefixes.json"
        private const val INDIA_PREFIX = "890"
        private const val MIN_BARCODE_LENGTH = 8
        private const val MIN_PREFIX_LENGTH = 6
        private const val MAX_PREFIX_LENGTH = 10

        private val json = Json { ignoreUnknownKeys = true }

        @Volatile
        private var instance: Gs1PrefixLookup? = null

        fun getInstance(context: Context): Gs1PrefixLookup {
            return instance ?: synchronized(this) {
                instance ?: Gs1PrefixLookup(context.applicationContext).also { instance = it }
            }
        }

        private fun loadFromAssets(context: Context): Map<String, Gs1PrefixEntry> {
            return runCatching {
                context.assets.open(ASSET_FILE).bufferedReader().use { reader ->
                    json.decodeFromString<Gs1PrefixTable>(reader.readText()).entries
                }
            }.getOrDefault(emptyMap())
        }
    }
}
