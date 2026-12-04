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

    /** Removes lines that are only a page number ("12", "صفحة ١٢", "Page 4 of 20"). */
    fun dropPageLines(page: String): String = page.lines().filter { !pageLine.matches(it.trim()) }.joinToString("\n")

    /** Drops running headers and footers: a first or last line (digits ignored) that repeats on 3+ pages. */
    fun dropRepeatedEdges(pages: List<String>): List<String> {
        fun key(l: String) = l.filter { it.isLetter() }
        val counts = HashMap<String, Int>()
        val edges = pages.map { pg ->
            val ls = pg.lines().filter { it.isNotBlank() }
            (ls.take(2) + ls.takeLast(2)).map { key(it) }.filter { it.length >= 5 }.distinct()
        }
        edges.forEach { e -> e.forEach { counts[it] = (counts[it] ?: 0) + 1 } }
        val repeated = counts.filter { it.value >= 3 }.keys
        if (repeated.isEmpty()) return pages
        return pages.map { pg ->
            val ls = pg.lines().filter { it.isNotBlank() }
            val drop = (ls.take(2) + ls.takeLast(2)).filter { key(it) in repeated }.toSet()
            ls.filter { it !in drop }.joinToString("\n")
        }
    }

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

    /** Turn raw OCR output for a page range into clean reading text. */
    fun cleanOcr(raw: String): String {
        val noMarks = raw.replace("«", "").replace("»", "").replace("\u200F", "").replace("\u200E", "")
        val lines = noMarks.lines().map { it.trim() }.filter { l ->
            // drop page-number-only lines and stray symbols
            l.isNotEmpty() && !(l.length <= 4 && l.all { it.isDigit() || it in "٠١٢٣٤٥٦٧٨٩-–— " }) && !pageLine.matches(l) && l.any { it.isLetter() }
        }
        var joined = lines.joinToString(" ").replace("\uFFFD", " ")
        // Illustrations, headers and stamps make Tesseract invent short Latin junk inside Arabic pages. Drop it when the page is Arabic.
        if (Text.arabicRatio(joined) > 0.75) {
            joined = joined.split(" ").filter { tok -> tok.none { it in 'A'..'Z' || it in 'a'..'z' } && tok !in setOf("*", "+", "'", "|", "~", "_", "=") }.joinToString(" ")
        }
        joined = joined.replace(Regex("([،؛؟!.])(?=[\\u0621-\\u064A])"), "$1 ") // Tesseract glues punctuation to the next word
        return ArabicFix.normalize(joined.replace(Regex("\\s+"), " ").trim())
    }
}
