package com.iamahmedgamal.reader.extract

/**
 * Turns the pages of a scanned book into chapters. A scan has no bookmarks to read, so the only signal
 * is the text itself: a line that looks like a heading (الفصل، الباب، الجزء، المقدمة …) starts a new
 * chapter. Where a stretch of pages has no heading at all, it is cut into fixed blocks so the book is
 * still navigable. Every chapter remembers the page it starts on, so the page view can find its way back
 * to the right page after the split. Pure, so the chaptering of a 645-page scan is testable off-device.
 */
object Chaptering {
    data class Split(val title: String, val text: String, val pageStart: Int)

    /**
     * @param pages one cleaned text per page, in reading order; index 0 is page 1
     * @param fallbackPages block size for stretches with no heading
     * @param rangeTitle title for a fallback block, given its first and last page (1-based)
     */
    fun of(pages: List<String>, fallbackPages: Int = 8, rangeTitle: (Int, Int) -> String): List<Split> {
        if (pages.isEmpty()) return emptyList()
        // pages that open a chapter, and the heading that opens it
        val starts = LinkedHashMap<Int, String>() // page index (0-based) -> title
        pages.forEachIndexed { i, text ->
            val head = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() && isHeading(it) }
            if (head != null) starts[i] = head.take(70).trimEnd('"', '\'', '«', '»', '.', ',', '،', '؛', ':', '-', '_').trim()
        }
        if (starts.isEmpty()) {
            return (pages.indices step fallbackPages).map { from ->
                val to = minOf(from + fallbackPages - 1, pages.lastIndex)
                Split(rangeTitle(from + 1, to + 1), join(pages.subList(from, to + 1)), from + 1)
            }
        }
        if (!starts.containsKey(0)) starts[0] = rangeTitle(1, 1)
        val out = ArrayList<Split>()
        val ordered = starts.keys.sorted()
        for ((n, from) in ordered.withIndex()) {
            val to = ordered.getOrNull(n + 1)?.minus(1) ?: pages.lastIndex
            if (to < from) continue
            val body = join(pages.subList(from, to + 1))
            out.add(Split(starts.getValue(from), body, from + 1))
        }
        return out
    }

    /**
     * Joins a chapter's pages. A page that ends mid-sentence continues on the next one, so those pages are
     * joined with a space: joining every page with a line break cut sentences in two at the page boundary,
     * which is heard as a broken sentence when the book is read aloud.
     */
    fun join(pages: List<String>): String {
        val sb = StringBuilder()
        for ((i, raw) in pages.withIndex()) {
            val t = raw.trim()
            if (t.isEmpty()) continue
            if (sb.isNotEmpty()) {
                // Guard notices must be standalone lines: Text.sentences deliberately removes those
                // lines. A space after a notice would also remove the first sentence of the next page.
                val previousNotice = sb.toString().substringAfterLast('\n').trim().startsWith('\u0001')
                val nextNotice = t.startsWith('\u0001')
                sb.append(if (previousNotice || nextNotice || endsSentence(sb)) "\n" else " ")
            }
            sb.append(t)
            if (i == pages.lastIndex) break
        }
        return sb.toString()
    }

    private fun endsSentence(sb: StringBuilder): Boolean {
        val last = sb.trimEnd().lastOrNull() ?: return true
        return last == '.' || last == '!' || last == '?' || last == '؟' || last == ':' || last == '،'
    }

    /** A line that opens a chapter. Short, and starts with a chapter word from [Text.headingRx]. */
    fun isHeading(line: String): Boolean {
        val t = line.trim()
        if (t.length < 2 || t.length > 70) return false
        if (!Text.headingRx.matches(t)) return false
        // a heading does not end like a sentence
        return !t.endsWith(".") && !t.endsWith("،")
    }
}
