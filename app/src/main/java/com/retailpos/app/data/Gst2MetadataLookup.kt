package com.retailpos.app.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Gst2Metadata(
    val version: Int = 1,
    val effectiveDate: String = "2025-09-22",
    val notification: String = "CBIC Notification 09/2025 (GST 2.0)",
    val slabs: List<Int> = listOf(0, 5, 18, 40),
    val hsnSlabs: Map<String, Int> = emptyMap(),
    val looseZeroPctKeywords: List<String> = emptyList(),
    val keywordSlabs: Map<String, Int> = emptyMap(),
    val synonyms: Map<String, String> = emptyMap(),
)

/**
 * Post-22 Sept 2025 India GST 2.0 (slabs 0/5/18/40) slab inference and Hinglish/regional
 * grocery synonym expansion backed by `india_gst2_synonyms.json`.
 */
class Gst2MetadataLookup private constructor(
    private val loader: () -> Gst2Metadata,
) {
    constructor(metadata: Gst2Metadata) : this({ metadata })

    constructor(context: Context) : this({ loadFromAssets(context.applicationContext) })

    private val metadata: Gst2Metadata by lazy(loader)

    private val sortedKeywordEntries: List<Triple<String, Regex, Int>> by lazy {
        metadata.keywordSlabs.entries
            .map { (k, v) -> k.trim().lowercase() to normalizeSlab(v) }
            .filter { (k, _) -> k.isNotEmpty() }
            .sortedByDescending { (k, _) -> k.length }
            .map { (k, slab) -> Triple(k, compilePhraseRegex(k), slab) }
    }

    private val normalizedSynonyms: Map<String, String> by lazy {
        metadata.synonyms.entries.associate { (k, v) ->
            k.trim().lowercase() to v.trim().lowercase()
        }
    }

    private val multiWordSynonyms: List<Triple<Regex, Regex, String>> by lazy {
        normalizedSynonyms.entries
            .filter { (k, _) -> k.contains(' ') }
            .sortedByDescending { (k, _) -> k.length }
            .map { (phrase, canonical) ->
                Triple(
                    compilePhraseRegex(phrase),
                    Regex("\\b${Regex.escape(phrase)}\\b"),
                    canonical,
                )
            }
    }

    private val looseKeywordPatterns: List<Regex> by lazy {
        metadata.looseZeroPctKeywords
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
            .map { compilePhraseRegex(it) }
    }

    /**
     * Deterministically infers the GST 2.0 slab percentage (`0`, `5`, `18`, or `40`).
     */
    fun inferGstSlabPct(nameOrCategory: String, hsnCode: String? = null): Int {
        val normalized = normalizeText(nameOrCategory)

        // 1. Explicit loose/unbranded essentials stay at 0%
        if (normalized.isNotEmpty()) {
            val isExplicitlyLoose = normalized.contains("loose") ||
                normalized.contains("unbranded") ||
                normalized.contains("khula")
            if (isExplicitlyLoose && !containsSinOrLuxurySignal(normalized)) {
                return 0
            }
        }

        // 2. HSN 4-digit exact match, then 2-digit chapter match
        val hsnDigits = hsnCode?.filter(Char::isDigit).orEmpty()
        if (hsnDigits.length >= 4) {
            metadata.hsnSlabs[hsnDigits.substring(0, 4)]?.let { return normalizeSlab(it) }
        }
        if (hsnDigits.length >= 2) {
            metadata.hsnSlabs[hsnDigits.substring(0, 2)]?.let { return normalizeSlab(it) }
        }

        // 3. Longest matching phrase/keyword in nameOrCategory
        if (normalized.isNotEmpty()) {
            for ((_, pattern, slab) in sortedKeywordEntries) {
                if (pattern.containsMatchIn(normalized)) {
                    return slab
                }
            }
            for (pattern in looseKeywordPatterns) {
                if (pattern.containsMatchIn(normalized)) {
                    return 0
                }
            }
        }

        // 4. Default GST 2.0 slab for general packaged kirana food/FMCG
        return DEFAULT_SLAB_PCT
    }

    /**
     * Normalizes Hinglish and regional grocery tokens to canonical English/search terms.
     * Preserves original non-synonym tokens when no mapping exists and deduplicates results.
     */
    fun expandHinglishTokens(query: String): List<String> {
        val cleaned = normalizeText(query)
        if (cleaned.isEmpty()) return emptyList()

        val result = linkedSetOf<String>()
        var remaining = cleaned

        // Resolve multi-word regional synonyms first (e.g. "kandi pappu" -> "toor dal")
        for ((matchPattern, replacePattern, canonical) in multiWordSynonyms) {
            if (matchPattern.containsMatchIn(remaining)) {
                result.add(canonical)
                remaining = remaining.replace(replacePattern, " ").trim()
            }
        }

        // Resolve remaining individual tokens
        val tokens = remaining.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        for (token in tokens) {
            val mapped = normalizedSynonyms[token]
            if (mapped != null && mapped.isNotEmpty()) {
                result.add(mapped)
            } else {
                result.add(token)
            }
        }
        return result.toList()
    }

    private fun containsSinOrLuxurySignal(text: String): Boolean {
        return text.contains("tobacco") ||
            text.contains("pan masala") ||
            text.contains("gutka") ||
            text.contains("cigarette") ||
            text.contains("bidi") ||
            text.contains("aerated") ||
            text.contains("energy drink") ||
            text.contains("soft drink") ||
            text.contains("cold drink") ||
            text.contains("cola") ||
            text.contains("soda")
    }

    private fun compilePhraseRegex(phrase: String): Regex =
        Regex("(^|\\s)${Regex.escape(phrase)}(\\s|$)")

    private fun normalizeText(raw: String): String {
        return raw.trim()
            .lowercase()
            .replace(NON_ALNUM_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    private fun normalizeSlab(raw: Int): Int {
        return when (raw) {
            0 -> 0
            5 -> 5
            18 -> 18
            40 -> 40
            // Map legacy pre-GST-2.0 slabs defensively if ever passed
            12 -> 5
            28 -> 40
            else -> DEFAULT_SLAB_PCT
        }
    }

    companion object {
        const val ASSET_FILE = "india_gst2_synonyms.json"
        const val DEFAULT_SLAB_PCT = 5

        private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s-]")
        private val WHITESPACE_REGEX = Regex("\\s+")

        private val json = Json { ignoreUnknownKeys = true }

        @Volatile
        private var instance: Gst2MetadataLookup? = null

        fun getInstance(context: Context): Gst2MetadataLookup {
            return instance ?: synchronized(this) {
                instance ?: Gst2MetadataLookup(context.applicationContext).also { instance = it }
            }
        }

        private fun loadFromAssets(context: Context): Gst2Metadata {
            return runCatching {
                context.assets.open(ASSET_FILE).bufferedReader().use { reader ->
                    json.decodeFromString<Gst2Metadata>(reader.readText())
                }
            }.getOrDefault(Gst2Metadata())
        }
    }
}
