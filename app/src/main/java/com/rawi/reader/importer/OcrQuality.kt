package com.rawi.reader.importer

/**
 * When a scanned page is worth reading aloud, and when it is not.
 *
 * The rule from the product side: never read a page aloud with confidence when the recognition is
 * bad, but also never cut lines out of a page we do read — a listener hears a gap, and a missing
 * line is uglier than a scrambled word. So this decides one thing only: is the whole page usable?
 * Per-word confidences are kept in the cache for diagnosis, not for cutting.
 */
object OcrQuality {

    /** A page whose mean word confidence is below this is treated as unreadable and skipped. */
    const val UNCLEAR_BELOW = 40

    /** Pages with less real text than this are covers, blank pages or empty indexes. */
    const val MIN_USEFUL_CHARS = 40

    const val STATE_OK = "ok"
    const val STATE_UNCLEAR = "unclear"
    const val STATE_EMPTY = "empty"

    /**
     * @param text the recognised text of the page
     * @param meanConfidence mean word confidence, 0..100
     */
    fun stateFor(text: String, meanConfidence: Int): String = when {
        arabicLetters(text) < MIN_USEFUL_CHARS -> STATE_EMPTY
        meanConfidence < UNCLEAR_BELOW -> STATE_UNCLEAR
        else -> STATE_OK
    }

    /** True when this page should be spoken. */
    fun isReadable(state: String): Boolean = state == STATE_OK

    fun arabicLetters(text: String): Int = text.count { it in '\u0600'..'\u06FF' || it.isLetter() }

    /**
     * Mean of the word confidences Tesseract reports for words it actually recognised.
     * Tesseract marks unrecognised entries with -1; those are not words and are left out.
     */
    fun meanOf(wordConfidences: IntArray): Int {
        val real = wordConfidences.filter { it >= 0 }
        if (real.isEmpty()) return 0
        return real.sum() / real.size
    }

    /** How many of the recognised words are shaky, as a percentage. Kept for diagnosis. */
    fun shakyShare(wordConfidences: IntArray, below: Int = 60): Int {
        val real = wordConfidences.filter { it >= 0 }
        if (real.isEmpty()) return 0
        return (real.count { it < below } * 100) / real.size
    }
}
