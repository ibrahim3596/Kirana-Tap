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
 * Scoring formula:
 * `0.35 * phoneticLevenshtein + 0.25 * trigramDice + 0.18 * packMrpBoost + 0.12 * salesFreqPrior + 0.10 * learnedAliasBoost`
 * with `-0.25` penalty on explicit `PACK_MRP` mismatch and `+0.15` bonus on exact learned alias match.
 */
object VoiceSkuMatcher {

    const val AUTO_ADD_THRESHOLD = 0.80f
    const val AUTO_ADD_GAP = 0.12f
    const val DISAMBIGUATE_THRESHOLD = 0.50f
    const val MAX_DISAMBIGUATE_CANDIDATES = 4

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

        val maxSalesLog = catalog.maxOfOrNull { ln((it.salesCount30d.coerceAtLeast(0) + 1).toDouble()) }
            ?.takeIf { it > 0.0 } ?: 1.0

        val foldedCatalog = catalog.map { candidate ->
            candidate to IndicTransliterator.kiranaPhoneticFold(candidate.name)
        }

        val bestScoreById = HashMap<String, Float>(catalog.size)
        val candidateById = catalog.associateBy { it.id }

        for (k in hypotheses.indices) {
            val rawQuery = hypotheses[k].trim()
            if (rawQuery.isEmpty()) continue
            val foldedQuery = IndicTransliterator.kiranaPhoneticFold(rawQuery)
            if (foldedQuery.isEmpty()) continue

            val rawConf = if (confidenceScores != null && k < confidenceScores.size) confidenceScores[k] else 0f
            val weight = if (rawConf > 0.01f) rawConf else (1f / (1f + 0.15f * k))

            val exactAlias = learnedAliases[foldedQuery]?.takeIf { it.targetType == AliasTargetType.PRODUCT }

            for ((candidate, foldedName) in foldedCatalog) {
                val phoneticSim = normalizedLevenshtein(foldedQuery, foldedName)
                val diceSim = trigramDice(foldedQuery, foldedName)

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

                val salesPrior = (ln((candidate.salesCount30d.coerceAtLeast(0) + 1).toDouble()) / maxSalesLog).toFloat()

                val isExactAliasMatch = exactAlias != null && exactAlias.targetId == candidate.id
                val aliasBase = if (isExactAliasMatch) 1.0f else 0.0f
                val aliasBonus = if (isExactAliasMatch) 0.15f else 0.0f

                var rawScore =
                    0.35f * phoneticSim +
                        0.25f * diceSim +
                        mrpComponent +
                        0.12f * salesPrior +
                        0.10f * aliasBase +
                        aliasBonus

                if (isExactAliasMatch && !hasHardMrpConflict) {
                    rawScore = maxOf(rawScore, 0.88f)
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
