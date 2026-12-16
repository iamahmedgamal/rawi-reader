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

    fun build(pages: List<Page>): Built {
        val ordered = pages.sortedBy { it.index }
        val readable = ordered.filter { OcrQuality.isReadable(it.state) && it.text.isNotBlank() }
        return Built(
            text = readable.joinToString("\n\n") { it.text.trim() },
            firstReadablePage = readable.firstOrNull()?.index,
            readablePages = readable.size,
            unclearPages = ordered.count { it.state == OcrQuality.STATE_UNCLEAR },
            emptyPages = ordered.count { it.state == OcrQuality.STATE_EMPTY }
        )
    }
}
