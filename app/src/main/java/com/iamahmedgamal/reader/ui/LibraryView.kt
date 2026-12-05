package com.iamahmedgamal.reader.ui

/**
 * What a library row says about a book, worked out without Android so it can be checked on the box.
 *
 * A row shows what the file is, where he got to, and whether the app is still preparing it. Each of the
 * three is derived from what the install actually recorded: a book imported before the type was recorded
 * says nothing about its type rather than guessing, and a book with no page number shows none.
 */
object LibraryView {

    enum class Kind { PDF, EPUB, DOCX, TEXT, LINK, UNKNOWN }

    enum class Status { NEW, READING, SCANNING }

    /** The type recorded at import: "pdf", "epub", "docx", "text" or "link". Anything else is unknown. */
    fun kindOf(raw: String): Kind = when (raw.trim().lowercase()) {
        "pdf" -> Kind.PDF
        "epub" -> Kind.EPUB
        "docx" -> Kind.DOCX
        "text", "txt" -> Kind.TEXT
        "link", "url" -> Kind.LINK
        else -> Kind.UNKNOWN
    }

    /**
     * Where the reading stands. A book still being prepared from a scan is preparing whatever position it
     * carries; a book at its first sentence has not been started; anything else has been started.
     */
    fun statusOf(started: Boolean, scanning: Boolean): Status = when {
        scanning -> Status.SCANNING
        started -> Status.READING
        else -> Status.NEW
    }

    /**
     * How far in, as the live position: the page when the book has one, the chapter otherwise, and
     * nothing at all when neither is known. Never a made-up number.
     */
    fun positionOf(page: Int, chapterIdx: Int): String = when {
        page > 0 -> "p$page"
        chapterIdx > 0 -> "c${chapterIdx + 1}"
        else -> ""
    }
}
