package com.iamahmedgamal.reader.extract

import java.text.Normalizer

/**
 * PDF text extraction for Arabic is the weak spot of every reader app. What a real file hands back:
 * - glyphs as "presentation forms" (U+FB50-FDFF, U+FE70-FEFF) that TTS engines mispronounce;
 * - Farsi/Urdu letters where Arabic has ه and ي (ک ی ہ ە ھ), because the PDF's font mapped them there;
 * - punctuation at the start of a line instead of the end, because the line was stored in visual order;
 * - quote marks reversed, for the same reason.
 *
 * Step 1 (always): NFKC folds presentation forms back to normal letters.
 * Step 2 (when the PDF looked visual-order, or the user toggles it): reverse each line, keeping Latin/digit runs intact.
 * Step 3 (always, in [fix]): repair line breaks and quote marks left over from visual-order storage.
 *
 * The letter map and the line repairs come from the voice lane's work on a real Egyptian novel PDF; the
 * fixture in tests/fixtures/ar-broken-raw.txt is the raw extraction of a PDF that fails this way.
 */
object ArabicFix {
    private fun hasPresentationForms(s: String) = s.any { it in '\uFB50'..'\uFDFF' || it in '\uFE70'..'\uFEFF' }

    /** Letters another keyboard uses where Arabic has a different code point for the same sound. */
    private val letterMap = mapOf(
        '\u06A9' to '\u0643', // ک -> ك
        '\u06AA' to '\u0643', // ڪ -> ك
        '\u06CC' to '\u064A', // ی -> ي
        '\u06D2' to '\u064A', // ے -> ي
        '\u06D3' to '\u064A', // ۓ -> ي
        '\u06C1' to '\u0647', // ہ -> ه
        '\u06C0' to '\u0647', // ۀ -> ه
        '\u06C2' to '\u0647', // ۂ -> ه
        '\u06D5' to '\u0647', // ە -> ه
        '\u06BE' to '\u0647', // ھ -> ه
        '\u06C3' to '\u0629', // ۃ -> ة
        '\u0671' to '\u0627'  // ٱ -> ا
    )

    fun normalize(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC)
        .map { letterMap[it] ?: it }
        .joinToString("")
        .replace("\u0640", "") // tatweel
        .replace(Regex("[\u064B-\u065F\u0670]"), "") // tashkeel: engines do better without partial diacritics

    fun looksVisualOrder(raw: String) = hasPresentationForms(raw)

    private val ltrRun = Regex("[A-Za-z0-9][A-Za-z0-9.,:/%\\-]*")

    fun reverseLine(line: String): String {
        if (Text.arabicRatio(line) < 0.5) return line
        val rev = line.reversed()
        // re-reverse Latin/digit runs that the full reversal flipped
        return ltrRun.replace(rev) { it.value.reversed() }
    }

    /** Punctuation that a visual-order line break can push to the front of the next line. */
    private const val LEADING_PUNCT = "،؛؟!:.,"

    private val quoteSwap = mapOf(
        '\u201D' to '\u201C', '\u201C' to '\u201D', // ” “ 
        '\u00BB' to '\u00AB', '\u00AB' to '\u00BB', // » «
        '\u2019' to '\u2018', '\u2018' to '\u2019'  // ’ ‘
    )

    /** A line that opens with a closing quote has its quote marks the wrong way round. */
    private fun fixQuotes(line: String): String {
        val first = line.firstOrNull { it in quoteSwap } ?: return line
        if (first != '\u201D' && first != '\u00BB' && first != '\u2019') return line
        return line.map { quoteSwap[it] ?: it }.joinToString("")
    }

    /**
     * Move a line's leading punctuation to the end of the previous line, where it belongs: the line
     * break was inserted in visual order, so "،" that closed a sentence now opens the next line.
     */
    fun repairLineBreaks(s: String): String {
        val lines = s.split("\n").toMutableList()
        for (i in lines.indices) {
            val line = lines[i]
            val body = line.trimStart(' ')
            if (body.isEmpty() || body[0] !in LEADING_PUNCT) continue
            val moved = body.takeWhile { it in LEADING_PUNCT }
            val rest = body.drop(moved.length)
            val target = (i - 1 downTo 0).firstOrNull { lines[it].isNotBlank() }
            if (target != null) {
                lines[target] = lines[target].trimEnd(' ') + moved
                lines[i] = rest
            } else {
                lines[i] = rest + moved
            }
        }
        return lines.joinToString("\n")
    }

    fun fix(raw: String, forceReverse: Boolean = false): String {
        val reverse = forceReverse || looksVisualOrder(raw)
        val norm = normalize(raw)
        val ordered = if (!reverse) norm else norm.lines().joinToString("\n") { reverseLine(it) }
        // quotes first: a line that opens with a closing quote is a quote problem, not a stray punctuation mark
        return repairLineBreaks(ordered.lines().joinToString("\n") { fixQuotes(it) })
    }
}
