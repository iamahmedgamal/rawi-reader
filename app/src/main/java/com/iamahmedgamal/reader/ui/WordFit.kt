package com.iamahmedgamal.reader.ui

/**
 * Cutting a long line without cutting a word.
 *
 * Compose's own ellipsis cuts at the character, so a long Arabic title ends «...رجعناك لأول ج» - a chopped
 * word reads as a broken screen, where a break at a space reads as a deliberate truncation. This finds the
 * longest run of whole words that still fits and puts the marker after it.
 *
 * Pure: the measuring is passed in as a function, so the rule is checked on the box and the phone supplies
 * the paint. The caller decides what "fits" means - one line in a bar, two in a shelf cell - by answering
 * for the candidate it is given.
 */
object WordFit {

    /** The marker a cut line ends with. One character, so it costs the same in any font. */
    const val MARK = "\u2026"

    /** What to draw, and how many characters of the original survived (0 when none did). */
    data class Cut(val text: String, val cutAt: Int)

    /**
     * [fits] answers whether a candidate would be drawn without being cut by the renderer. When the whole
     * text fits it comes back untouched; otherwise whole words come off the end until what is left fits with
     * the marker after it. A single word too wide for the line leaves the marker alone rather than a
     * half-word: half a word is the thing this exists to prevent.
     */
    fun fit(text: String, fits: (String) -> Boolean): Cut {
        if (text.isEmpty()) return Cut("", 0)
        if (fits(text)) return Cut(text, text.length)
        val words = text.split(' ')
        var n = words.size - 1
        while (n >= 1) {
            val kept = words.subList(0, n).joinToString(" ")
            val candidate = kept + MARK
            if (fits(candidate)) return Cut(candidate, kept.length)
            n--
        }
        return Cut(MARK, 0)
    }
}
