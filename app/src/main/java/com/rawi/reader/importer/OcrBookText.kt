package com.rawi.reader.importer

/**
 * Turns the pages OCR has read into the book's text.
 *
 * The one rule that matters here: a book is never refused because its first pages are a cover, a
 * title page, a copyright page, a dedication or an index. Those pages are stored as empty and the
 * text simply starts later. A listener hears the book begin a little further in, which is far
 * better than "مش قادر أفتح الكتاب" on a book that is perfectly readable.
 */
object OcrBookText {

    data class Page(val index: Int, val text: String, val state: String)

    data class Built(
        /** Everything the voice may read, in page order. */
        val text: String,
        /** Page the book's reading starts at, or null when no page so far has text. */
        val firstReadablePage: Int?,
        val readablePages: Int,
        val unclearPages: Int,
        val emptyPages: Int
    )

    /**
     * The page as one paragraph: blank lines inside a page are collapsed, so the page is a single
     * paragraph and the reader shows one dialect label per page, not one per line.
     */
    fun pageParagraph(pageText: String): String =
        OcrRepair.repair(pageText).lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !isJunkLine(it) }
            .joinToString(" ")
            .trim()

    private val arabicLetter = Regex("[\\u0600-\\u06FF]")
    private val latinOrDigit = Regex("[A-Za-z0-9]")

    /**
     * A line OCR read off a watermark, a copyright stamp or a decorative element — the ones that
     * came out as "لنةءطتامولم8(/عءم.1 ©". The tell is a single token that mixes Arabic letters with
     * Latin letters or digits: real Arabic words do not do that, while "(عمر)" and "2005" are fine.
     */
    fun isJunkLine(line: String): Boolean {
        val tokens = line.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return true
        for (token in tokens) {
            val arabic = arabicLetter.containsMatchIn(token)
            val other = latinOrDigit.containsMatchIn(token)
            if (arabic && other) return true
        }
        // A line with no Arabic letters at all and no digits is a decoration, not text.
        return !arabicLetter.containsMatchIn(line) && !Regex("\\d").containsMatchIn(line)
    }

    fun build(pages: List<Page>): Built {
        val ordered = pages.sortedBy { it.index }
        val readable = ordered.filter { OcrQuality.isReadable(it.state) && it.text.isNotBlank() }
        return Built(
            // One page is one paragraph. OCR puts blank lines between the blocks it sees, and
            // leaving them in made every block its own paragraph — which showed the dialect label
            // ("فصحى") above every line and broke the page into sentence-sized pieces.
            text = readable.joinToString("\n\n") { pageParagraph(it.text) },
            firstReadablePage = readable.firstOrNull()?.index,
            readablePages = readable.size,
            unclearPages = ordered.count { it.state == OcrQuality.STATE_UNCLEAR },
            emptyPages = ordered.count { it.state == OcrQuality.STATE_EMPTY }
        )
    }
}
