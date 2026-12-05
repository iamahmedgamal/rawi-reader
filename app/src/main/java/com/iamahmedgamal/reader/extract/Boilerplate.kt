package com.iamahmedgamal.reader.extract

/**
 * Front and back matter that producers write into the book itself, and that the reader would
 * otherwise read aloud as if the author had written it.
 *
 * Seen in Arabic books from the Internet Archive's collection: page one of a 1,637-page scan is
 * "This book was produced in EPUB format by the Internet Archive. The book pages were scanned and
 * converted to EPUB format automatically…", every scanned page carries "The text on this page is
 * estimated to be only 30.78% accurate", and the file starts with a page titled "Notice". Project
 * Gutenberg's files carry the same idea as a licence block between *** markers.
 *
 * Two levels, because the same text means different things by size: a short page that is all notice
 * is dropped whole ([isProducerPage]); inside a real chapter only the notice lines go ([clean]).
 */
object Boilerplate {

    private val noticeSignatures = listOf(
        Regex("this book was produced in epub format by the internet archive", RegexOption.IGNORE_CASE),
    )

    /**
     * A page that is producer matter rather than the book. A Project Gutenberg marker is never a
     * reason to drop a page: in a single-file book the whole text sits between the two markers.
     */
    fun isProducerPage(text: String): Boolean =
        text.length < 4000 && noticeSignatures.any { it.containsMatchIn(text) }

    private val junkLines = listOf(
        Regex("^this book was produced in epub format by the internet archive\\.?$", RegexOption.IGNORE_CASE),
        Regex("^the book pages were scanned and converted to epub format automatically.*$", RegexOption.IGNORE_CASE),
        Regex("^the text on this page is estimated to be only [\\d.]+% accurate\\.?$", RegexOption.IGNORE_CASE),
        Regex("^for more information,? (please )?visit https?://archive\\.org\\S*$", RegexOption.IGNORE_CASE),
        Regex("^page \\d+$", RegexOption.IGNORE_CASE),
        Regex("^\\*\\*\\*\\s*start of (the )?project gutenberg.*$", RegexOption.IGNORE_CASE),
        Regex("^produced by .{0,80}(proofread|distributed|gutenberg).*$", RegexOption.IGNORE_CASE),
    )

    private val endMarker = Regex("^\\*\\*\\*\\s*end of (the )?project gutenberg", RegexOption.IGNORE_CASE)

    /** The scan's accuracy banner often shares a line with the page's first words, so it is cut, not matched. */
    private val bannerPrefix = Regex("^the text on this page is estimated to be only [\\d.]+% accurate\\s*", RegexOption.IGNORE_CASE)

    /**
     * Drops the notice lines from a chapter's text. Everything from a Project Gutenberg end marker on
     * is licence text, so the chapter stops there.
     */
    fun clean(text: String): String {
        if (text.isEmpty()) return text
        val out = StringBuilder(text.length)
        for (line in text.lines()) {
            val t = line.trim()
            if (endMarker.containsMatchIn(t)) break
            if (junkLines.any { it.matches(t) }) continue
            val rest = bannerPrefix.replace(t, "").trim()
            if (rest.isEmpty()) continue
            out.append(rest).append('\n')
        }
        return out.toString().trim()
    }
}
