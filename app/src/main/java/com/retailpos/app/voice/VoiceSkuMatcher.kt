package com.retailpos.app.voice

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

data class VoiceSkuCandidate(
    val id: String,
    val name: String,
    val sellingPricePaise: Long,
    val unit: String = "pc",
    val isLoose: Boolean = false,
    val salesCount30d: Int = 0,
)

enum class MatchAction {
    AUTO_ADD,
    DISAMBIGUATE,
    UNMATCHED,
}

data class ScoredSkuCandidate(
    val candidate: VoiceSkuCandidate,
    val score: Float,
)

data class VoiceMatchResult(
    val action: MatchAction,
    val best: ScoredSkuCandidate?,
    val candidates: List<ScoredSkuCandidate>,
)

/**
 * Pure-Kotlin <1 ms phonetic SKU matcher over an in-memory catalog.
 *
 * Computes normalized text similarity (`[0, 1]`) combining:
 * - Phonetic Levenshtein + trigram Dice against full and pack-size-stripped SKU names
 * - Spaceless comparison (`"chanadal"` == `"chana dal 1kg"`)
 * - Substring containment (`"chanadal"` inside `"Tata Sampann Chana Dal 500g"`)
 * - Token-level fuzzy coverage (`"chane dal"` -> `"chana dal"`)
 * - Kirana Hinglish/regional synonym expansion (`"chana dal"` <-> `"bengal gram"`, `"cheeni"` <-> `"sugar"`, etc.)
 *
 * Dynamically normalizes weights when `targetMrpInr == null` or `salesCount30d == 0` so exact
 * matches cleanly clear [AUTO_ADD_THRESHOLD] while preserving explicit `PACK_MRP` boost/penalty
 * and learned alias overrides.
 */
object VoiceSkuMatcher {

    const val AUTO_ADD_THRESHOLD = 0.80f
    const val AUTO_ADD_GAP = 0.12f
    const val DISAMBIGUATE_THRESHOLD = 0.42f
    const val MAX_DISAMBIGUATE_CANDIDATES = 4

    private val PACK_SUFFIX_REGEX = Regex(
        "\\b(?:\\d+(?:\\.\\d+)?\\s*(?:kg|kilo|kilos|g|gm|gms|gram|grams|l|lt|ltr|liter|litre|ml|pc|pcs|pkt|pack|packet|pouch|bottle|box|strip)|loose|pkt|pack|packet|pouch|bottle|box|refill)\\b"
    )

    // Bidirectional Kirana synonym groups (already in kiranaPhoneticFold form).
    private val SYNONYM_GROUPS: List<List<String>> = listOf(
        listOf("chana dal", "chane dal", "bengal gram", "bengal gram dal", "senaga papu", "kadale bele", "kadalai parupu"),
        listOf("tur dal", "arhar dal", "kandi papu", "tuwar dal", "togaribele"),
        listOf("mung dal", "pesara papu", "pasi parupu", "hesaru bele"),
        listOf("urad dal", "minapa papu", "ulundhu parupu", "udina bele"),
        listOf("masur dal", "red lentil"),
        listOf("chini", "sugar", "sakar", "chekera", "sakare"),
        listOf("namak", "salt", "upu"),
        listOf("ata", "wet flor", "wheat flour", "goduma pindi"),
        listOf("besan", "gram flor", "gram flour"),
        listOf("tel", "oil", "nune", "enai"),
        listOf("dud", "milk", "palu", "pal"),
        listOf("chawal", "ris", "rice", "biyam", "arisi"),
        listOf("jira", "kumin", "cumin", "jilakara"),
        listOf("haldi", "turmerik", "turmeric", "pasupu", "manjal"),
        listOf("mirch", "chili", "chilli", "karam"),
        listOf("sabun", "sop", "soap"),
        listOf("chai", "ti", "tea"),
        listOf("anda", "eg", "egg", "gudu"),
        listOf("pyaj", "onion", "ulipaya"),
        listOf("alu", "potato", "bangala dumpa"),
    )

    private val SYNONYM_LOOKUP: Map<String, List<String>> = buildMap {
        for (group in SYNONYM_GROUPS) {
            val foldedGroup = group.map { IndicTransliterator.kiranaPhoneticFold(it) }.distinct()
            for (term in foldedGroup) {
                put(term, foldedGroup.filter { it != term })
                val spaceless = term.replace(" ", "")
                if (spaceless != term) {
                    put(spaceless, foldedGroup.filter { it != term })
                }
            }
        }
    }

    private data class PreparedCandidate(
        val candidate: VoiceSkuCandidate,
        val foldedName: String,
        val strippedName: String,
        val spacelessFull: String,
        val spacelessStripped: String,
        val strippedTokens: List<String>,
    )

    fun match(
        query: String,
        catalog: List<VoiceSkuCandidate>,
        targetMrpInr: Double? = null,
        learnedAliases: Map<String, VoiceAliasEntry> = emptyMap(),
    ): VoiceMatchResult {
        return matchNBest(
            hypotheses = listOf(query),
            confidenceScores = null,
            catalog = catalog,
            targetMrpInr = targetMrpInr,
            learnedAliases = learnedAliases,
        )
    }

    /**
     * Matches across N-best STT hypotheses with rank-decay fallback `1f / (1f + 0.15f * k)`
     * whenever `confidenceScores == null || k >= confidenceScores.size || confidenceScores[k] <= 0.01f`.
     */
    fun matchNBest(
        hypotheses: List<String>,
        confidenceScores: FloatArray? = null,
        catalog: List<VoiceSkuCandidate>,
        targetMrpInr: Double? = null,
        learnedAliases: Map<String, VoiceAliasEntry> = emptyMap(),
    ): VoiceMatchResult {
        if (hypotheses.isEmpty() || catalog.isEmpty()) {
            return VoiceMatchResult(MatchAction.UNMATCHED, null, emptyList())
        }

        val hasSalesSignal = catalog.any { it.salesCount30d > 0 }
        val maxSalesLog = catalog.maxOfOrNull { ln((it.salesCount30d.coerceAtLeast(0) + 1).toDouble()) }
            ?.takeIf { it > 0.0 } ?: 1.0

        val preparedCatalog = catalog.map { candidate ->
            val folded = IndicTransliterator.kiranaPhoneticFold(candidate.name)
            val stripped = stripPackSuffixes(folded)
            PreparedCandidate(
                candidate = candidate,
                foldedName = folded,
                strippedName = stripped,
                spacelessFull = folded.replace(" ", ""),
                spacelessStripped = stripped.replace(" ", ""),
                strippedTokens = stripped.split(' ').filter { it.isNotEmpty() },
            )
        }

        val bestScoreById = HashMap<String, Float>(catalog.size)
        val candidateById = catalog.associateBy { it.id }

        for (k in hypotheses.indices) {
            val rawQuery = hypotheses[k].trim()
            if (rawQuery.isEmpty()) continue
            val foldedQuery = IndicTransliterator.kiranaPhoneticFold(rawQuery)
            if (foldedQuery.isEmpty()) continue

            val rawConf = if (confidenceScores != null && k < confidenceScores.size) confidenceScores[k] else 0f
            // Guard against low Android STT confidence crushing a clean match on top-1 hypothesis:
            // keep rank decay for missing/zero confidence, and floor top-1 valid confidence at 0.85f.
            val weight = when {
                rawConf > 0.01f -> if (k == 0) max(rawConf, 0.85f) else rawConf
                else -> 1f / (1f + 0.15f * k)
            }

            val spacelessQuery = foldedQuery.replace(" ", "")
            val exactAlias = (learnedAliases[foldedQuery] ?: learnedAliases[spacelessQuery])
                ?.takeIf { it.targetType == AliasTargetType.PRODUCT }

            val queryVariants = buildQueryVariants(foldedQuery, spacelessQuery)

            for (prepared in preparedCatalog) {
                val candidate = prepared.candidate
                val textSim = computeBestTextSimilarity(queryVariants, prepared)

                // Pack MRP boost / mismatch penalty
                val targetPaise = targetMrpInr?.takeIf { it > 0.0 }?.let { (it * 100.0).toLong() }
                val hasHardMrpConflict = targetPaise != null && abs(candidate.sellingPricePaise - targetPaise) > 200L
                val mrpComponent = if (targetPaise == null) {
                    0.0f
                } else {
                    val diff = abs(candidate.sellingPricePaise - targetPaise)
                    when {
                        diff <= 50L -> 0.18f   // exact or within ₹0.50
                        diff <= 200L -> 0.09f  // close
                        else -> -0.25f         // explicit PACK_MRP mismatch penalty
                    }
                }

                val salesPrior = if (hasSalesSignal) {
                    (ln((candidate.salesCount30d.coerceAtLeast(0) + 1).toDouble()) / maxSalesLog).toFloat()
                } else {
                    0.0f
                }

                val isExactAliasMatch = exactAlias != null && exactAlias.targetId == candidate.id

                var rawScore = when {
                    targetPaise == null && !hasSalesSignal -> textSim
                    targetPaise == null && hasSalesSignal -> 0.88f * textSim + 0.12f * salesPrior
                    targetPaise != null && !hasSalesSignal -> 0.82f * textSim + mrpComponent
                    else -> 0.70f * textSim + mrpComponent + 0.12f * salesPrior
                }

                if (isExactAliasMatch && !hasHardMrpConflict) {
                    rawScore = maxOf(rawScore, 0.92f)
                }

                val clamped = (rawScore * weight).coerceIn(0f, 1f)
                val prev = bestScoreById[candidate.id] ?: -1f
                if (clamped > prev) {
                    bestScoreById[candidate.id] = clamped
                }
            }
        }

        val ranked = bestScoreById.entries
            .mapNotNull { (id, score) -> candidateById[id]?.let { ScoredSkuCandidate(it, score) } }
            .sortedByDescending { it.score }

        val top = ranked.firstOrNull()
        if (top == null || top.score < DISAMBIGUATE_THRESHOLD) {
            return VoiceMatchResult(
                action = MatchAction.UNMATCHED,
                best = top,
                candidates = ranked.take(MAX_DISAMBIGUATE_CANDIDATES),
            )
        }

        val secondScore = ranked.getOrNull(1)?.score ?: 0f
        val gap = top.score - secondScore

        return if (top.score >= AUTO_ADD_THRESHOLD && gap >= AUTO_ADD_GAP) {
            VoiceMatchResult(
                action = MatchAction.AUTO_ADD,
                best = top,
                candidates = listOf(top),
            )
        } else {
            VoiceMatchResult(
                action = MatchAction.DISAMBIGUATE,
                best = top,
                candidates = ranked.take(MAX_DISAMBIGUATE_CANDIDATES),
            )
        }
    }

    private fun buildQueryVariants(foldedQuery: String, spacelessQuery: String): List<String> {
        val variants = ArrayList<String>(4)
        variants.add(foldedQuery)
        val directSyns = SYNONYM_LOOKUP[foldedQuery] ?: SYNONYM_LOOKUP[spacelessQuery]
        if (directSyns != null) {
            variants.addAll(directSyns)
        }
        return variants.distinct()
    }

    private fun computeBestTextSimilarity(
        queryVariants: List<String>,
        prepared: PreparedCandidate,
    ): Float {
        var best = 0f
        for (idx in queryVariants.indices) {
            val q = queryVariants[idx]
            val sim = singleQueryTextSimilarity(q, prepared)
            // Slight 0.96 factor for expanded synonyms so exact-name SKUs still win ties
            val weighted = if (idx == 0) sim else sim * 0.96f
            if (weighted > best) best = weighted
            if (best >= 0.999f) return 1f
        }
        return best
    }

    private fun singleQueryTextSimilarity(
        foldedQuery: String,
        prepared: PreparedCandidate,
    ): Float {
        val qNoSpace = foldedQuery.replace(" ", "")
        if (qNoSpace.isEmpty() || prepared.spacelessFull.isEmpty()) return 0f

        // 1. Exact or spaceless exact match against full or pack-stripped SKU name
        if (foldedQuery == prepared.foldedName ||
            foldedQuery == prepared.strippedName ||
            qNoSpace == prepared.spacelessFull ||
            qNoSpace == prepared.spacelessStripped
        ) {
            return 1.0f
        }

        // 2. Standard phonetic Levenshtein + trigram Dice (full & pack-stripped)
        val fullSim = 0.55f * normalizedLevenshtein(foldedQuery, prepared.foldedName) +
            0.45f * trigramDice(foldedQuery, prepared.foldedName)
        val strippedSim = 0.55f * normalizedLevenshtein(foldedQuery, prepared.strippedName) +
            0.45f * trigramDice(foldedQuery, prepared.strippedName)

        // 3. Spaceless Levenshtein + Dice (handles "chanadal" vs "chana dal", "toordal" vs "toor dal")
        val spacelessSim = 0.55f * normalizedLevenshtein(qNoSpace, prepared.spacelessStripped) +
            0.45f * trigramDice(qNoSpace, prepared.spacelessStripped)

        // 4. Containment boost (handles "chanadal" inside "Tata Sampann Chana Dal 500g")
        val containmentSim = when {
            qNoSpace.length >= 4 && prepared.spacelessStripped.contains(qNoSpace) -> {
                val ratio = qNoSpace.length.toFloat() / max(prepared.spacelessStripped.length, 1).toFloat()
                0.85f + 0.12f * ratio
            }
            prepared.spacelessStripped.length >= 4 && qNoSpace.contains(prepared.spacelessStripped) -> {
                val ratio = prepared.spacelessStripped.length.toFloat() / max(qNoSpace.length, 1).toFloat()
                0.82f + 0.12f * ratio
            }
            else -> 0f
        }

        // 5. Token-level fuzzy coverage (handles "chane dal" -> "chana dal", word-order swaps)
        val qTokens = foldedQuery.split(' ').filter { it.isNotEmpty() }
        val nTokens = prepared.strippedTokens
        val tokenSim = if (qTokens.isNotEmpty() && nTokens.isNotEmpty()) {
            var sum = 0f
            for (qt in qTokens) {
                var bestTok = 0f
                for (nt in nTokens) {
                    val s = normalizedLevenshtein(qt, nt)
                    if (s > bestTok) bestTok = s
                }
                sum += bestTok
            }
            val avgCov = sum / qTokens.size.toFloat()
            val lengthRatio = qTokens.size.toFloat() / max(qTokens.size, nTokens.size).toFloat()
            avgCov * (0.80f + 0.20f * lengthRatio)
        } else {
            0f
        }

        return maxOf(fullSim, strippedSim, spacelessSim, containmentSim, tokenSim).coerceIn(0f, 1f)
    }

    internal fun stripPackSuffixes(foldedName: String): String {
        val cleaned = PACK_SUFFIX_REGEX.replace(foldedName, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.ifEmpty { foldedName }
    }

    internal fun normalizedLevenshtein(a: String, b: String): Float {
        if (a == b) return 1f
        if (a.isEmpty() || b.isEmpty()) return 0f
        val dist = levenshteinDistance(a, b)
        return (1f - dist.toFloat() / max(a.length, b.length).toFloat()).coerceIn(0f, 1f)
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        var prev = IntArray(n + 1) { it }
        var cur = IntArray(n + 1)
        for (i in 1..m) {
            cur[0] = i
            val ca = a[i - 1]
            for (j in 1..n) {
                val cost = if (ca == b[j - 1]) 0 else 1
                cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev
            prev = cur
            cur = tmp
        }
        return prev[n]
    }

    internal fun trigramDice(a: String, b: String): Float {
        val ta = trigrams(a)
        val tb = trigrams(b)
        if (ta.isEmpty() || tb.isEmpty()) return 0f
        var intersection = 0
        for (g in ta) {
            if (g in tb) intersection++
        }
        return (2f * intersection.toFloat()) / (ta.size + tb.size).toFloat()
    }

    private fun trigrams(s: String): Set<String> {
        val padded = "  $s  "
        val out = HashSet<String>(padded.length)
        for (i in 0..(padded.length - 3)) {
            out.add(padded.substring(i, i + 3))
        }
        return out
    }
}
