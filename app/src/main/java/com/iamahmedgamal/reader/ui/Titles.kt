package com.iamahmedgamal.reader.ui

/**
 * Titles are built from file names, so they mix scripts: "k-أيام-مع-الباشا". A mixed string left bare
 * is reordered by whatever paragraph direction surrounds it, which is what pushed the Latin prefix to
 * the wrong end of the title bar and split the name. Wrapping the whole title in a first-strong
 * isolate makes the platform lay it out by its own first strong character, inside either direction.
 */
object Titles {
    private const val FSI = '\u2068'
    private const val PDI = '\u2069'

    fun display(raw: String): String {
        if (raw.isEmpty()) return raw
        if (raw.first() == FSI && raw.last() == PDI) return raw
        return "$FSI$raw$PDI"
    }

    private val EXT = Regex("""\.(pdf|epub|docx?|txt|mobi|azw3?|fb2)$""", RegexOption.IGNORE_CASE)
    private val TRAILING_SITE = Regex("""[\s\-_]*[A-Za-z0-9][A-Za-z0-9\-]*(\.[A-Za-z]{2,})+\.?$""")
    private val SEPARATORS = Regex("[-_]+")
    private val SPACES = Regex("""\s+""")

    /**
     * A display title is derived, not the raw file name: the extension goes, a trailing site or domain
     * the file was downloaded from goes ("أيام-مع-الباشا-kutub-pdf.net.pdf" carries the shop it came
     * from, not part of the book's name), hyphens and underscores become spaces, and the whitespace is
     * collapsed. "أيام-مع-الباشا-kutub-pdf.net.pdf" becomes «أيام مع الباشا», the book's actual name.
     * The raw name stays in the data - this only decides what is drawn. When cleaning leaves nothing
     * usable, the raw name stands and the bar's ellipsis does its job.
     */
    fun clean(raw: String): String {
        var s = EXT.replace(raw.trim(), "")
        s = TRAILING_SITE.replace(s, "")
        s = SEPARATORS.replace(s, " ")
        s = SPACES.replace(s.trim(), " ")
        return s.ifEmpty { raw }
    }

    /** The title as the screen shows it: cleaned of its file-name baggage, then isolated for layout. */
    fun show(raw: String): String = display(clean(raw))
}
