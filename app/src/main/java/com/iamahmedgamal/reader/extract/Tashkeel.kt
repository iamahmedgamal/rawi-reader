package com.iamahmedgamal.reader.extract

/**
 * Should this book keep its diacritics?
 *
 * [ArabicFix.normalize] strips tashkeel because engines read prose better without it. That is right for
 * prose and wrong for a Quran, where the marks are the reading itself, and the difference is visible in
 * the text: measured on 2026-12-13, the vocalised Word file arrives at 42.5 diacritics per hundred Arabic
 * letters and the 20-page text PDF at 0.8. The decision belongs to the book, not to the app.
 *
 * A book under the threshold is unchanged: this adds no rule of its own, it only stops the global rule
 * from applying where the text itself says the marks carry meaning.
 */
object Tashkeel {

    /** Diacritics per Arabic letter at or above which the marks are kept. */
    const val KEEP_AT = 0.05

    fun ratio(raw: String): Double {
        var diacritics = 0
        var letters = 0
        for (c in raw) {
            when {
                c in '\u064B'..'\u065F' || c == '\u0670' -> diacritics++
                c in '\u0621'..'\u064A' || c in '\u0671'..'\u06D3' -> letters++
            }
        }
        return if (letters == 0) 0.0 else diacritics.toDouble() / letters
    }

    /** True when this text is vocalised enough that its marks are part of what it says. */
    fun keep(raw: String): Boolean = ratio(raw) >= KEEP_AT
}
