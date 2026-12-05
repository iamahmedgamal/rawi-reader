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

    /**
     * The bitmap size to render a page at: twice its own width for crisp text, but never more pixels than a
     * phone will hand out. A 300 dpi A4 scan is 2480 x 3508 points, and at twice the width that is 139 MB of
     * ARGB, which is an out-of-memory crash the moment he opens the page view. The aspect is kept, so the
     * marker maths downstream is untouched.
     */
    fun fit(pageW: Int, pageH: Int, maxPixels: Long = 8_000_000L): IntArray {
        if (pageW <= 0 || pageH <= 0) return intArrayOf(1, 1)
        var w = (pageW * 2).coerceAtLeast(600)
        var h = (pageH.toFloat() * w / pageW).toInt().coerceAtLeast(1)
        if (w.toLong() * h > maxPixels) {
            val k = Math.sqrt(maxPixels.toDouble() / (w.toLong() * h)).toFloat()
            w = (w * k).toInt().coerceAtLeast(300)
            h = (pageH.toFloat() * w / pageW).toInt().coerceAtLeast(1)
        }
        return intArrayOf(w, h)
    }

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
