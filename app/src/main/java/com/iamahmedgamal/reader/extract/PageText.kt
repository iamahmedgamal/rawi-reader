package com.iamahmedgamal.reader.extract

/**
 * Pure page-text logic: no Android, no Tesseract, fully testable with the standalone compiler.
 * Ocr and Importer delegate here; nothing in this file may gain an Android import.
 */
object PageText {
    val pageLine = Regex("^[-–—\\s]*(صفحة|ص|Page|page)?\\s*[\\d٠-٩]+(\\s*(من|of|/)\\s*[\\d٠-٩]+)?[-–—\\s]*$")

    /** True when a sample of pages has (almost) no text layer. */
    fun looksScanned(extractedSample: String, pagesSampled: Int) =
        extractedSample.count { !it.isWhitespace() } < 40 * pagesSampled.coerceAtLeast(1)

    /**
     * How much of a page is real Arabic: the share of its words that are three or more Arabic letters, no
     * digits, and present in the app's own word list.
     *
     * Measured against eighteen real books, this is the only measure that separated readable pages from
     * noise, and its ceiling on genuine publisher text is about 0.65 rather than 1.0, because a frequency
     * list has no names and no archaic spellings. It is a relative measure, and the bands below are set
     * from that distribution rather than from a perfect score.
     */
    fun readableScore(page: String, dict: Set<String>): Double {
        val text = ArabicFix.normalize(page)
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val good = words.filter { w -> w.count { isArabicLetter(it) } >= 3 && w.none { it.isDigit() } }
        if (good.isEmpty()) return 0.0
        val hit = good.count { it.trim { c -> c in PUNCT } in dict }
        return hit.toDouble() / good.size
    }

    private const val PUNCT = "\u060C\u061B:\u061F!.,\u00AB\u00BB"

    private fun isArabicLetter(c: Char): Boolean =
        c in '\u0600'..'\u06FF' || c in '\u0750'..'\u077F'

    /** What to do with a page, decided by its [readableScore]. */
    enum class Quality {
        /** Not text at all: excluded from playback, and the page says so. */
        NOT_TEXT,
        /** Plays, with one visible line saying the text is approximate. */
        APPROXIMATE,
        /** Normal: no note. */
        NORMAL,
    }

    fun quality(score: Double): Quality = when {
        score < 0.15 -> Quality.NOT_TEXT
        score < 0.45 -> Quality.APPROXIMATE
        else -> Quality.NORMAL
    }

    /** Removes lines that are only a page number ("12", "صفحة ١٢", "Page 4 of 20"). */
    fun dropPageLines(page: String): String = page.lines().filter { !pageLine.matches(it.trim()) }.joinToString("\n")

    /** Drops running headers, footers and watermarks. Delegates to [PageFlow]. */
    fun dropRepeatedEdges(pages: List<String>): List<String> = PageFlow.dropWatermarks(pages)

    /** PDF lines wrap mid-sentence; merge them back unless the line ends a sentence or is a heading. */
    fun joinWrappedLines(s: String): String {
        val sb = StringBuilder()
        for (line in s.lines()) {
            val t = line.trim()
            if (t.isEmpty()) { sb.append("\n\n"); continue }
            if (Text.headingRx.matches(t)) { if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append("\n"); sb.append(t).append("\n"); continue }
            if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append(' ')
            sb.append(t)
            if (Regex("[.!?؟:…]$").containsMatchIn(t) && t.length < 60) sb.append("\n")
        }
        return sb.toString()
    }

    /** Turn raw OCR output for a page range into clean reading text. Delegates to [PageFlow]. */
    fun cleanOcr(raw: String): String = PageFlow.cleanOcr(raw)
}
