package com.retailpos.app.voice

import java.util.Locale

/**
 * 0 KB pure-Kotlin unified 6-script Indic -> Kirana-Latin transliterator.
 *
 * Covers Devanagari (U+0900), Bengali (U+0980), Gujarati (U+0A80),
 * Tamil (U+0B80), Telugu (U+0C00), and Kannada (U+0C80) using aligned
 * ISCII 128-codepoint offsets, with simplified Choudhury schwa deletion
 * for Indo-Aryan scripts and English loanword final-cluster preservation.
 */
object IndicTransliterator {

    private enum class IndicScript(val base: Int, val schwaDelete: Boolean, val finalAnusvaraIsM: Boolean) {
        DEVANAGARI(0x0900, schwaDelete = true, finalAnusvaraIsM = false),
        BENGALI(0x0980, schwaDelete = true, finalAnusvaraIsM = false),
        GUJARATI(0x0A80, schwaDelete = true, finalAnusvaraIsM = false),
        TAMIL(0x0B80, schwaDelete = false, finalAnusvaraIsM = true),
        TELUGU(0x0C00, schwaDelete = false, finalAnusvaraIsM = true),
        KANNADA(0x0C80, schwaDelete = false, finalAnusvaraIsM = true),
    }

    private data class SyllableToken(
        val text: String,
        val isConsonant: Boolean = false,
        var vowel: String = "",
        val explicitVowel: Boolean = false,
        val hasVirama: Boolean = false,
    )

    private val LABIAL_PREFIXES = setOf("p", "ph", "b", "bh", "m", "v", "w", "f")

    // English loanword final consonant clusters where trailing inherent schwa is dropped
    // (e.g., चिप्स -> chips, बिस्किट -> biskit, लिस्ट -> list).
    private val ENGLISH_FINAL_CLUSTERS = setOf("ps", "st", "sk", "kt", "nt", "rt", "rk", "nk", "mp", "lp", "lt", "nd")

    private val INDEPENDENT_VOWELS: Map<Int, String> = mapOf(
        0x04 to "a",
        0x05 to "a",
        0x06 to "aa",
        0x07 to "i",
        0x08 to "ee",
        0x09 to "u",
        0x0A to "oo",
        0x0B to "ri",
        0x0C to "l",
        0x0D to "e",
        0x0E to "e",
        0x0F to "e",
        0x10 to "ai",
        0x11 to "o",
        0x12 to "o",
        0x13 to "o",
        0x14 to "au",
        0x60 to "ri",
        0x61 to "l",
    )

    private val DEPENDENT_MATRAS: Map<Int, String> = mapOf(
        0x3E to "aa",
        0x3F to "i",
        0x40 to "ee",
        0x41 to "u",
        0x42 to "oo",
        0x43 to "ri",
        0x44 to "ri",
        0x45 to "e",
        0x46 to "e",
        0x47 to "e",
        0x48 to "ai",
        0x49 to "o",
        0x4A to "o",
        0x4B to "o",
        0x4C to "au",
        0x57 to "au",
        0x62 to "l",
        0x63 to "l",
    )

    private val CONSONANTS: Map<Int, String> = mapOf(
        0x15 to "k",
        0x16 to "kh",
        0x17 to "g",
        0x18 to "gh",
        0x19 to "ng",
        0x1A to "ch",
        0x1B to "chh",
        0x1C to "j",
        0x1D to "jh",
        0x1E to "ny",
        0x1F to "t",
        0x20 to "th",
        0x21 to "d",
        0x22 to "dh",
        0x23 to "n",
        0x24 to "t",
        0x25 to "th",
        0x26 to "d",
        0x27 to "dh",
        0x28 to "n",
        0x29 to "n",
        0x2A to "p",
        0x2B to "ph",
        0x2C to "b",
        0x2D to "bh",
        0x2E to "m",
        0x2F to "y",
        0x30 to "r",
        0x31 to "r",
        0x32 to "l",
        0x33 to "l",
        0x34 to "zh",
        0x35 to "v",
        0x36 to "sh",
        0x37 to "sh",
        0x38 to "s",
        0x39 to "h",
        // Precomposed Devanagari nukta consonants
        0x58 to "q",
        0x59 to "kh",
        0x5A to "gh",
        0x5B to "z",
        0x5C to "r",
        0x5D to "rh",
        0x5E to "f",
        0x5F to "y",
    )

    private val NUKTA_MAP: Map<Int, String> = mapOf(
        0x15 to "q",  // क + ़ -> q
        0x16 to "kh", // ख + ़ -> kh
        0x17 to "gh", // ग + ़ -> gh
        0x1C to "z",  // ज + ़ -> z
        0x21 to "r",  // ड + ़ -> r
        0x22 to "rh", // ढ + ़ -> rh
        0x2B to "f",  // फ + ़ -> f
    )

    private fun scriptOf(ch: Char): IndicScript? {
        val code = ch.code
        return when {
            code in 0x0900..0x097F -> IndicScript.DEVANAGARI
            code in 0x0980..0x09FF -> IndicScript.BENGALI
            code in 0x0A80..0x0AFF -> IndicScript.GUJARATI
            code in 0x0B80..0x0BFF -> IndicScript.TAMIL
            code in 0x0C00..0x0C7F -> IndicScript.TELUGU
            code in 0x0C80..0x0CFF -> IndicScript.KANNADA
            else -> null
        }
    }

    /**
     * Transliterates mixed Indic + Latin/ASCII text to lowercase Kirana-Latin.
     */
    fun transliterate(input: String): String {
        if (input.isEmpty()) return ""
        val out = StringBuilder(input.length * 2)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            val script = scriptOf(ch)
            if (script == null) {
                // Zero-width joiner/non-joiner dropped cleanly
                if (ch != '\u200C' && ch != '\u200D') {
                    out.append(ch.lowercaseChar())
                }
                i++
                continue
            }

            // Collect contiguous characters from the same Indic script as one word
            val start = i
            while (i < input.length && (scriptOf(input[i]) == script || input[i] == '\u200C' || input[i] == '\u200D')) {
                i++
            }
            out.append(transliterateIndicWord(input.substring(start, i), script))
        }
        return out.toString()
    }

    private fun transliterateIndicWord(word: String, script: IndicScript): String {
        val tokens = ArrayList<SyllableToken>(word.length)
        var i = 0
        while (i < word.length) {
            val ch = word[i]
            if (ch == '\u200C' || ch == '\u200D') {
                i++
                continue
            }
            val offset = ch.code - script.base

            // Indic digits (0x66..0x6F -> '0'..'9')
            if (offset in 0x66..0x6F) {
                tokens.add(SyllableToken((offset - 0x66).toString()))
                i++
                continue
            }

            // Devanagari danda / double danda / abbreviation sign
            if (offset == 0x64 || offset == 0x65) {
                tokens.add(SyllableToken("."))
                i++
                continue
            }

            // Independent vowels
            val indepVowel = INDEPENDENT_VOWELS[offset]
            if (indepVowel != null) {
                tokens.add(SyllableToken(text = "", isConsonant = false, vowel = indepVowel, explicitVowel = true))
                i++
                continue
            }

            // Consonants
            var cons = CONSONANTS[offset]
            if (cons != null) {
                i++
                // Handle nukta (0x3C) immediately after consonant
                if (i < word.length && scriptOf(word[i]) == script && (word[i].code - script.base) == 0x3C) {
                    cons = NUKTA_MAP[offset] ?: cons
                    i++
                }
                // Check following virama or dependent matra
                var vowel = "a"
                var explicitVowel = false
                var hasVirama = false
                if (i < word.length && scriptOf(word[i]) == script) {
                    val nextOffset = word[i].code - script.base
                    val matra = DEPENDENT_MATRAS[nextOffset]
                    when {
                        nextOffset == 0x4D -> {
                            vowel = ""
                            hasVirama = true
                            i++
                        }
                        matra != null -> {
                            vowel = if (script.schwaDelete) {
                                when (nextOffset) {
                                    0x3E -> "a"
                                    0x40 -> if (i == word.lastIndex) "i" else "ee"
                                    else -> matra
                                }
                            } else {
                                matra
                            }
                            explicitVowel = true
                            i++
                        }
                    }
                }
                tokens.add(
                    SyllableToken(
                        text = cons,
                        isConsonant = true,
                        vowel = vowel,
                        explicitVowel = explicitVowel,
                        hasVirama = hasVirama,
                    )
                )
                continue
            }

            // Anusvara (0x02) & Chandrabindu (0x01)
            if (offset == 0x02 || offset == 0x01) {
                val nextConsonant = peekNextConsonant(word, i + 1, script)
                val nasal = when {
                    nextConsonant != null && nextConsonant in LABIAL_PREFIXES -> "m"
                    nextConsonant == null && script.finalAnusvaraIsM -> "m"
                    else -> "n"
                }
                tokens.add(SyllableToken(nasal))
                i++
                continue
            }

            // Visarga (0x03)
            if (offset == 0x03) {
                tokens.add(SyllableToken("h"))
                i++
                continue
            }

            // Standalone nukta / virama / unrecognized sign: skip
            if (offset == 0x3C || offset == 0x4D || offset == 0x3D) {
                i++
                continue
            }

            i++
        }

        if (script.schwaDelete) {
            applySchwaDeletion(tokens)
        }

        val sb = StringBuilder(tokens.size * 2)
        for (token in tokens) {
            sb.append(token.text)
            sb.append(token.vowel)
        }
        return sb.toString()
    }

    private fun peekNextConsonant(word: String, startIndex: Int, script: IndicScript): String? {
        var idx = startIndex
        while (idx < word.length) {
            val ch = word[idx]
            if (ch == '\u200C' || ch == '\u200D') {
                idx++
                continue
            }
            if (scriptOf(ch) != script) return null
            val offset = ch.code - script.base
            val c = CONSONANTS[offset]
            if (c != null) return c
            idx++
        }
        return null
    }

    /**
     * Simplified Choudhury schwa deletion for Devanagari/Bengali/Gujarati.
     * Deletes word-final inherent schwa (preserving English loanword final clusters
     * like `ps`, `st`, `sk`, `kt`, `nt`, `rt`, `rk`) and applies right-to-left
     * medial VCaCV schwa deletion.
     */
    private fun applySchwaDeletion(tokens: MutableList<SyllableToken>) {
        if (tokens.size <= 1) return

        // Step 1: Word-final inherent schwa deletion
        val lastIdx = tokens.lastIndex
        val last = tokens[lastIdx]
        if (last.isConsonant && !last.explicitVowel && !last.hasVirama && last.vowel == "a") {
            val prev = tokens[lastIdx - 1]
            val endsInViramaCluster = prev.isConsonant && prev.hasVirama
            if (endsInViramaCluster) {
                val cluster = "${prev.text}${last.text}"
                if (cluster !in ENGLISH_FINAL_CLUSTERS && last.text in setOf("r", "y", "v")) {
                    // Keep final inherent 'a' for Sanskrit/Hindi post-halant liquid/glide conjuncts (e.g. नम्र -> namra)
                    last.vowel = "a"
                } else {
                    last.vowel = ""
                }
            } else {
                last.vowel = ""
            }
        }

        // Step 2: Medial VCaCV schwa deletion (right-to-left)
        for (i in tokens.size - 2 downTo 1) {
            val cur = tokens[i]
            if (!cur.isConsonant || cur.explicitVowel || cur.hasVirama || cur.vowel != "a") {
                continue
            }
            val prev = tokens[i - 1]
            val next = tokens[i + 1]
            val prevHasVowel = prev.vowel.isNotEmpty()
            val nextIsConsonantWithVowel = next.isConsonant && next.vowel.isNotEmpty()
            val prevNotCluster = !(prev.isConsonant && prev.hasVirama)
            if (prevHasVowel && nextIsConsonantWithVowel && prevNotCluster) {
                cur.vowel = ""
            }
        }
    }

    /**
     * Voicing-preserving Kirana phonetic fold (unlike Indic Soundex so `dal != tel`).
     *
     * Folds aspiration (`bh->b, ph->f, dh->d, th->t, gh->g, kh->k, jh->j, chh->ch`),
     * sibilants/fricatives (`sh->s, v->w, z->j, x->ks, c(e/i/y)->s, c->k, ck->k, qu->k`),
     * vowel lengths (`aa->a, ee->i, oo->u, ii->i, uu->u, ai->e, au->o`),
     * and collapses double letters (`tt->t, ll->l, ss->s`, etc.).
     */
    fun kiranaPhoneticFold(text: String): String {
        if (text.isBlank()) return ""
        val latin = transliterate(text).lowercase(Locale.ROOT)

        // Normalize punctuation to spaces, keep ASCII letters/digits/spaces
        val cleaned = StringBuilder(latin.length)
        var lastWasSpace = true
        for (ch in latin) {
            if ((ch in 'a'..'z') || (ch in '0'..'9')) {
                cleaned.append(ch)
                lastWasSpace = false
            } else if (!lastWasSpace) {
                cleaned.append(' ')
                lastWasSpace = true
            }
        }
        val base = cleaned.toString().trim()
        if (base.isEmpty()) return ""

        val out = StringBuilder(base.length)
        var i = 0
        while (i < base.length) {
            val ch = base[i]
            val next = if (i + 1 < base.length) base[i + 1] else '\u0000'
            val next2 = if (i + 2 < base.length) base[i + 2] else '\u0000'

            // 3-char fold
            if (ch == 'c' && next == 'h' && next2 == 'h') {
                out.append("ch")
                i += 3
                continue
            }

            // 2-char folds
            when {
                ch == 'b' && next == 'h' -> { out.append('b'); i += 2; continue }
                ch == 'p' && next == 'h' -> { out.append('f'); i += 2; continue }
                ch == 'd' && next == 'h' -> { out.append('d'); i += 2; continue }
                ch == 't' && next == 'h' -> { out.append('t'); i += 2; continue }
                ch == 'g' && next == 'h' -> { out.append('g'); i += 2; continue }
                ch == 'k' && next == 'h' -> { out.append('k'); i += 2; continue }
                ch == 'j' && next == 'h' -> { out.append('j'); i += 2; continue }
                ch == 's' && next == 'h' -> { out.append('s'); i += 2; continue }
                ch == 'c' && next == 'k' -> { out.append('k'); i += 2; continue }
                ch == 'q' && next == 'u' -> { out.append('k'); i += 2; continue }
                ch == 'c' && next == 'h' -> { out.append("ch"); i += 2; continue }
                ch == 'a' && next == 'a' -> { out.append('a'); i += 2; continue }
                ch == 'e' && next == 'e' -> { out.append('i'); i += 2; continue }
                ch == 'o' && next == 'o' -> { out.append('u'); i += 2; continue }
                ch == 'i' && next == 'i' -> { out.append('i'); i += 2; continue }
                ch == 'u' && next == 'u' -> { out.append('u'); i += 2; continue }
                ch == 'a' && next == 'i' -> { out.append('e'); i += 2; continue }
                ch == 'a' && next == 'u' -> { out.append('o'); i += 2; continue }
            }

            // 1-char folds
            when (ch) {
                'v' -> out.append('w')
                'z' -> out.append('j')
                'x' -> out.append("ks")
                'q' -> out.append('k')
                'c' -> if (next == 'e' || next == 'i' || next == 'y') out.append('s') else out.append('k')
                else -> out.append(ch)
            }
            i++
        }

        // Collapse double consecutive letters (tt->t, ll->l, ss->s, etc.)
        val collapsed = StringBuilder(out.length)
        for (idx in out.indices) {
            val c = out[idx]
            if (idx > 0 && c in 'a'..'z' && c == out[idx - 1]) continue
            collapsed.append(c)
        }
        return collapsed.toString().trim()
    }
}
