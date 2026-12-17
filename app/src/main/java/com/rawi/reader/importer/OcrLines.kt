package com.rawi.reader.importer

/**
 * Per-line confidence for a page, kept in the cache for diagnosis.
 *
 * The page-level mean decides whether a page is read aloud at all; the per-line numbers never cut
 * anything (a listener must not hear a gap). They are stored so a bad page can be explained later —
 * which line was shaky, and how shaky — without reading the scan again.
 */
object OcrLines {

    data class Line(val text: String, val confidence: Int)

    /**
     * Pairs each line of [text] with the mean confidence of the words that make it up.
     * Tesseract reports confidences in reading order and -1 for entries that are not words, so the
     * words are consumed line by line in the same order.
     */
    fun build(text: String, wordConfidences: IntArray): List<Line> {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyList()
        var cursor = 0
        val out = ArrayList<Line>(lines.size)
        for (line in lines) {
            val words = line.split(Regex("\\s+")).count { it.isNotBlank() }
            val slice = ArrayList<Int>(words)
            while (slice.size < words && cursor < wordConfidences.size) {
                val value = wordConfidences[cursor]
                cursor++
                if (value >= 0) slice += value
            }
            out += Line(line, if (slice.isEmpty()) 0 else slice.sum() / slice.size)
        }
        return out
    }

    /** Small JSON writer: no dependency, and the shape is fixed. */
    fun toJson(lines: List<Line>): String = buildString {
        append('[')
        for ((i, line) in lines.withIndex()) {
            if (i > 0) append(',')
            append("{\"c\":").append(line.confidence).append(",\"t\":\"")
            append(escape(line.text))
            append("\"}")
        }
        append(']')
    }

    private fun escape(s: String): String = buildString(s.length) {
        for (ch in s) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) append(' ') else append(ch)
            }
        }
    }
}
