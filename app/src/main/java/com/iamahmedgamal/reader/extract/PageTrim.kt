package com.iamahmedgamal.reader.extract

/**
 * The border trim: the box of a page's ink, in pixels, so the page view can drop the paper margin a
 * scan carries around it.
 *
 * Pure and independent of the bitmap, so the rule is tested on a grid of ink instead of on a device:
 * what counts as ink is the caller's business (brightness on Android), where the ink is, is this.
 *
 * Two guards, both learned from real scans: a page with almost nothing on it (a blank leaf, a
 * frontispiece) keeps its full size rather than being blown up around a speck, and a trim that would
 * leave less than half the page is not a border at all, so the page is left alone.
 */
object PageTrim {

    const val INK_LEVEL = 235
    const val PAD = 6

    /** [left, top, right, bottom] in pixels, or null when the page should be left untrimmed. */
    fun bounds(w: Int, h: Int, ink: (Int, Int) -> Boolean): IntArray? {
        if (w < 8 || h < 8) return null
        var left = w; var right = -1; var top = h; var bottom = -1
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (!ink(x, y)) continue
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
        if (right < 0 || bottom < 0) return null
        if ((right - left) < w / 2 || (bottom - top) < h / 2) return null
        // a trim of a few pixels is a copy for nothing: the page already fills its own bitmap
        if (left <= PAD && top <= PAD && right >= w - 1 - PAD && bottom >= h - 1 - PAD) return null
        return intArrayOf(
            (left - PAD).coerceAtLeast(0),
            (top - PAD).coerceAtLeast(0),
            (right + PAD).coerceAtMost(w - 1),
            (bottom + PAD).coerceAtMost(h - 1),
        )
    }
}
