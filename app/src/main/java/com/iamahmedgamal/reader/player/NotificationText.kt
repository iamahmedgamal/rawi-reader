package com.iamahmedgamal.reader.player

/**
 * What the notification says about where he is.
 *
 * It used to read "3/12 · 45/120". Two slashed fractions are bare numbers in a right-to-left shade, and the
 * bidi algorithm is free to draw "3/12" as "12/3", so the one place a person glances at to see how far along
 * he is could be read backwards. The words are supplied by the caller, which owns the resources; the rule
 * here is that a place is said in words, and that an impossible place says nothing at all.
 */
object NotificationText {

    /** Null when there is no honest place to show: no chapters, no sentences, or an index outside them. */
    fun where(chapter: Int, chapters: Int, sentence: Int, sentences: Int,
              format: (Int, Int, Int, Int) -> String): String? {
        if (chapters <= 0 || sentences <= 0) return null
        if (chapter !in 0 until chapters || sentence !in 0 until sentences) return null
        return format(chapter + 1, chapters, sentence + 1, sentences)
    }
}
