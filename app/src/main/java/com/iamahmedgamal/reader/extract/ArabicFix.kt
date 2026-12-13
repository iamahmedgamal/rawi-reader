package com.iamahmedgamal.reader.extract

import java.text.Normalizer

/**
 * Arabic text out of a PDF is not the text a reader should hear. This is the guard that stands between the
 * two, applied wherever raw text enters the app (PdfTools for the reading screen, Importer for imports,
 * OcrService for recognised pages).
 *
 * It is a guard, not a repair of a defect this app had: the app's own PdfBox-Android path already returns
 * clean text (see app/src/test/java/com/iamahmedgamal/reader/ArabicPdfCheck.kt, which prints both numbers).
 * This covers OCR text, any future extractor, and the extractors other tools use - raw PyMuPDF output of a
 * real Arabic novel has 1,811 presentation-form characters in 3,572, 32 Farsi heh/yeh/keheh letters,
 * punctuation at the start of 9 lines and its quote marks flipped.
 *
 * The rules, in the order the voice lane proved them:
 * a. NFKC maps the Arabic presentation forms (U+FB50-FDFF, U+FE70-FEFF) back to base letters.
 * b. Then by code point: the Farsi/Urdu letters a PDF font may use for ه ي ك become those letters.
 *    NFKC leaves them alone, which is why this step is separate.
 * c. A line that starts with punctuation gets it moved to the end of that same line: the PDF stored the
 *    line's final punctuation first, so moving it a line back would put sentence breaks in the wrong place.
 * d. Quote marks arrive flipped (the opening quote as »). They are paired and alternated instead of trusted.
 * e. [flow] joins lines with a space, collapses whitespace and splits sentences after . ؟ !
 *
 * The visual-order reversal is NOT automatic. Presentation forms do not mean the text is reversed - the
 * real novel's raw text has 1,811 of them and reads in the right order - so a caller has to ask for it.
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

    fun normalize(s: String, keepTashkeel: Boolean = false): String = Normalizer.normalize(s, Normalizer.Form.NFKC)
        .map { letterMap[it] ?: it }
        .joinToString("")
        .replace("\u0640", "") // tatweel
        // tashkeel: engines do better without partial diacritics, so the default strips it. A book whose
        // own text says the marks are the reading keeps them; see Tashkeel.
        .let { if (keepTashkeel) it else it.replace(Regex("[\u064B-\u065F\u0670]"), "") }

    /** Was the raw text stored as presentation forms at all? Useful for diagnostics, not for reversing. */
    fun looksVisualOrder(raw: String) = hasPresentationForms(raw)

    private val ltrRun = Regex("[A-Za-z0-9][A-Za-z0-9.,:/%\\-]*")

    fun reverseLine(line: String): String {
        if (Text.arabicRatio(line) < 0.5) return line
        val rev = line.reversed()
        // re-reverse Latin/digit runs that the full reversal flipped
        return ltrRun.replace(rev) { it.value.reversed() }
    }

    /** Punctuation a visual-order line break can push to the front of a line. */
    private const val LINE_PUNCT = "،؛؟!:.,"

    private val quoteChars = "«»\u201C\u201D"

    /** Rule c: the line's own punctuation, moved to the end of the same line. */
    private fun moveLeadingPunctuation(line: String): String {
        val body = line.trimStart(' ')
        val lead = body.takeWhile { it in LINE_PUNCT }
        if (lead.isEmpty()) return line
        return body.drop(lead.length) + lead
    }

    /** Rule d: pair the quote marks and alternate them, whichever glyph arrived first. */
    private fun pairQuotes(line: String): String {
        if (line.none { it in quoteChars }) return line
        val sb = StringBuilder(line.length)
        var opening = true
        for (c in line) {
            if (c in quoteChars) {
                sb.append(if (opening) '\u00AB' else '\u00BB')
                opening = !opening
            } else sb.append(c)
        }
        return sb.toString()
    }

    /** Rules a-d: normalise, then repair each line in place. */
    fun fix(raw: String, forceReverse: Boolean = false, keepTashkeel: Boolean = false): String {
        val norm = normalize(raw, keepTashkeel)
        val ordered = if (!forceReverse) norm else norm.lines().joinToString("\n") { reverseLine(it) }
        return ordered.lines().joinToString("\n") { pairQuotes(moveLeadingPunctuation(it)) }
    }

    /** Rule e: lines joined with a space, whitespace collapsed, one sentence per line. */
    fun flow(s: String): String {
        val collapsed = s.lines().joinToString(" ") { it.trim() }.replace(Regex("\\s+"), " ").trim()
        if (collapsed.isEmpty()) return ""
        return collapsed.split(Regex("(?<=[.؟!])\\s+")).joinToString("\n")
    }

    /**
     * A page whose font has no usable Unicode map comes out as private-use or IPA letters - real glyphs in
     * the wrong alphabet. NFKC cannot repair that, and speaking it would be worse than silence.
     */
    fun looksUnreadable(s: String): Boolean {
        val letters = s.count { it.isLetter() }
        if (letters < 12) return false
        val odd = s.count { it.isLetter() && !isArabicOrLatin(it) }
        return odd.toDouble() / letters > 0.15
    }

    private fun isArabicOrLatin(c: Char): Boolean {
        val o = c.code
        return o in 0x0621..0x064A || o in 0x0660..0x06FF || o in 0x0750..0x077F || o in 0x08A0..0x08FF ||
            o in 0xFB50..0xFDFF || o in 0xFE70..0xFEFF ||
            c in 'a'..'z' || c in 'A'..'Z' || o in 0x00C0..0x024F
    }
}
