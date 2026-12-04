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
