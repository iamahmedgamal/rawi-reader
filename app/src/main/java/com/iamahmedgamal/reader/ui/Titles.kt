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
}
