package com.iamahmedgamal.reader.ui

/**
 * The reader's text size and leading, as whole percentages of the size the surfaces were designed at.
 *
 * Two reasons it is not a float slider: every surface here measures text to place it (the page
 * paginates with the same paint it draws with, the column sizes its own lines), so the value has to be
 * one both of them read the same way; and a percentage is what the reader sees on the chip, so what is
 * stored and what is shown cannot drift apart.
 *
 * Pure arithmetic, no Android: the storage half is [TextSizePrefs], and this half is what a test can
 * check without a device.
 */
object TextSize {

    /** Smallest and largest body size, in percent of the designed size. */
    const val MIN = 85
    const val MAX = 200
    const val STEP = 15

    /** Leading, in percent of the designed leading. 100 is the designed line, 160 is airy. */
    const val LEAD_MIN = 100
    const val LEAD_MAX = 160
    const val LEAD_STEP = 10

    fun size(pct: Int): Int = clamp(pct, MIN, MAX)

    fun lead(pct: Int): Int = clamp(pct, LEAD_MIN, LEAD_MAX)

    /**
     * One step up ([dir] 1) or down (-1), stopping at the end of the range.
     *
     * It stops rather than wraps: a reader who keeps pressing expects to arrive at the largest size and
     * stay there, not to jump back to the smallest text in the app.
     */
    fun step(pct: Int, dir: Int, min: Int = MIN, max: Int = MAX, step: Int = STEP): Int =
        clamp(clamp(pct, min, max) + dir * step, min, max)

    /** The multiplier a surface applies to its designed size. */
    fun scale(pct: Int): Float = size(pct) / 100f

    fun leading(pct: Int): Float = lead(pct) / 100f

    internal fun clamp(v: Int, min: Int, max: Int): Int = when {
        v < min -> min
        v > max -> max
        else -> v
    }
}
