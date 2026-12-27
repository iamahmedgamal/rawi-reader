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

    /**
     * The largest body size the surfaces will draw, in percent of the designed size, whatever the two
     * settings multiply out to.
     *
     * The phone's text size and the reader's size are two independent knobs, and both at their top is not
     * "a bigger book": at 200% and 200% the page holds one word per line, which is not reading. The cap is
     * on the product, not on either setting, so a reader who set a large system size still gets large text
     * here - up to the point where the page stops being a page.
     */
    const val CAP = 250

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

    /**
     * What the reader actually gets, in percent of the designed size: the reader's size times the phone's
     * text size, held at [CAP]. The number on the chip is this one, so it cannot say 200% while the page
     * draws something else.
     */
    fun effective(appPct: Int, systemScale: Float): Int {
        val product = size(appPct) * systemScale
        val capped = if (product > CAP) CAP.toFloat() else product
        return Math.round(capped)
    }

    /** The multiplier the surfaces draw at, after the cap. */
    fun cappedScale(appPct: Int, systemScale: Float): Float = effective(appPct, systemScale) / 100f

    /** True when the cap is what is holding the size down, so the screen can say so instead of lying. */
    fun capped(appPct: Int, systemScale: Float): Boolean = size(appPct) * systemScale > CAP

    /** Compose already applies system font scale to sp; cap the product, not the app knob alone. */
    fun composeScale(scale: Float, systemScale: Float): Float =
        (scale * systemScale).coerceAtMost(CAP / 100f) / systemScale

    /** A page may have no room for even one line after the margins and footer. Never invent rows. */
    fun pageLines(height: Float, margin: Float, lineHeight: Float, footerHeight: Float): Int =
        if (lineHeight <= 0f) 0 else ((height - 2f * margin - footerHeight) / lineHeight)
            .toInt().coerceAtLeast(0)

    internal fun clamp(v: Int, min: Int, max: Int): Int = when {
        v < min -> min
        v > max -> max
        else -> v
    }
}
