package com.iamahmedgamal.reader.pager

import com.iamahmedgamal.reader.extract.PageAlign
import com.iamahmedgamal.reader.extract.Text

/**
 * Lays a chapter out as book pages: a real column measure, margins, a page number, and a box around
 * every word so the marker can follow the voice.
 *
 * This is the surface for everything that has no page image to show — EPUB, Word, and a PDF whose
 * text layer is real rather than scanned. The alternative was a scrolling text view, and that is the
 * one thing the reader must not look like: a page is a page.
 *
 * Pure, so the line breaking and the word boxes are checked on a laptop: the measuring itself is
 * passed in as a function, which on the device is the text paint and in the tests is arithmetic.
 *
 * Arabic is placed from the right edge of the column, first word at the right, which is the order the
 * voice reads in; a Latin line keeps the left edge.
 */
object PageLayout {

    /**
     * @param columnWidth usable width of the text column, in px
     * @param lineHeight distance between baselines, in px
     * @param linesPerPage how many lines fit between the margins, page number excluded
     * @param measure width of a run of text at the reading size, in px
     */
    data class Spec(val columnWidth: Float, val lineHeight: Float, val linesPerPage: Int, val rtl: Boolean)

    /** One laid-out line: its text and the box of each word, in page pixels. */
    data class Line(val text: String, val top: Float, val bottom: Float, val words: List<PageAlign.Word>,
                    /** Absolute UTF-16 offsets in the displayed chapter; one per laid-out word. */
                    val ranges: List<IntRange> = emptyList())

    /** One page: its 1-based number and the lines on it. */
    data class Page(val number: Int, val lines: List<Line>)

    fun paginate(text: String, spec: Spec, measure: (String) -> Float): List<Page> {
        val words = Regex("[^ \\t\\n\\u00A0]+").findAll(text).toList()
        if (words.isEmpty()) return emptyList()
        val lines = ArrayList<List<MatchResult>>()
        var line = ArrayList<MatchResult>()
        var width = 0f
        for (w in words) {
            val ww = measure(w.value)
            val space = if (line.isEmpty()) 0f else measure(" ")
            if (line.isNotEmpty() && width + space + ww > spec.columnWidth) {
                lines.add(line); line = ArrayList(); width = 0f
            }
            width += (if (line.isEmpty()) 0f else measure(" ")) + ww
            line.add(w)
        }
        if (line.isNotEmpty()) lines.add(line)

        val perPage = spec.linesPerPage.coerceAtLeast(1)
        val pages = ArrayList<Page>()
        var n = 0
        while (n < lines.size) {
            val slice = lines.subList(n, minOf(n + perPage, lines.size))
            val laid = ArrayList<Line>(slice.size)
            for ((row, ws) in slice.withIndex()) {
                val top = row * spec.lineHeight
                val boxes = ArrayList<PageAlign.Word>(ws.size)
                var x = if (spec.rtl) spec.columnWidth else 0f
                for (w in ws) {
                    val ww = measure(w.value)
                    val left = if (spec.rtl) x - ww else x
                    boxes.add(PageAlign.Word(w.value, left.toInt(), top.toInt(), (left + ww).toInt(), (top + spec.lineHeight).toInt()))
                    x += (if (spec.rtl) -ww else ww) + (if (spec.rtl) -measure(" ") else measure(" "))
                }
                laid.add(Line(ws.joinToString(" ") { it.value }, top, top + spec.lineHeight, boxes, ws.map { it.range }))
            }
            pages.add(Page(pages.size + 1, laid))
            n += perPage
        }
        return pages
    }

    /** Right to left when the text is mostly Arabic; a mixed line is still laid out as Arabic. */
    fun isRtl(text: String): Boolean = Text.arabicRatio(text) >= 0.5

    /**
     * The page a spoken sentence falls on, for keeping the surface and the voice together after a
     * resume. Returns 0 when the sentence is not on any page.
     */
    fun pageOf(pages: List<Page>, sentence: String): Int {
        val needle = sentence.trim().take(24)
        if (needle.isEmpty()) return 0
        for (p in pages) for (l in p.lines) if (l.text.contains(needle)) return p.number
        // the sentence may be broken across a line, so try its first three words
        val head = needle.split(' ').take(3).joinToString(" ")
        if (head.isNotEmpty()) for (p in pages) for (l in p.lines) if (l.text.contains(head)) return p.number
        return 0
    }
}
