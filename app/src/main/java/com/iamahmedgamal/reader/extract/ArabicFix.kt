package com.iamahmedgamal.reader.extract

import java.text.Normalizer

/**
 * PDF text extraction for Arabic is the weak spot of every reader app:
 * - glyphs come out as "presentation forms" (U+FB50-FDFF, U+FE70-FEFF) that TTS engines mispronounce
 * - some PDFs store lines in visual (left-to-right) order, so words and letters arrive reversed
 * Step 1 (always): NFKC folds presentation forms back to normal letters.
 * Step 2 (when the PDF looked visual-order, or the user toggles it): reverse each line, keeping Latin/digit runs intact.
 */
object ArabicFix {
    private fun hasPresentationForms(s: String) = s.any { it in '\uFB50'..'\uFDFF' || it in '\uFE70'..'\uFEFF' }

    fun normalize(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC)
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

    fun fix(raw: String, forceReverse: Boolean = false): String {
        val reverse = forceReverse || looksVisualOrder(raw)
        val norm = normalize(raw)
        if (!reverse) return norm
        return norm.lines().joinToString("\n") { reverseLine(it) }
    }
}
