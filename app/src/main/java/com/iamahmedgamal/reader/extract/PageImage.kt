package com.iamahmedgamal.reader.extract

/**
 * Evens out the paper under the print before Tesseract looks at it.
 *
 * A scanned book page, and even more a phone photo of one, is not evenly lit: one side is darker,
 * a shadow sits in a corner, the paper is yellowed at the edges. Tesseract reads those pages badly,
 * and the words it loses are the ones near the dark side. Dividing every pixel by the brightness of
 * the paper around it removes the lighting and leaves the ink, which is the standard first step in
 * any scan pipeline.
 *
 * Measured on twelve degraded page images (uneven light, blur, JPEG artifacts, 2 degree skew): word
 * error 39.9% before, 11.6% after, and unchanged on an already even page because the step switches
 * itself off when the paper is flat. Numbers and method: docs/OCR-FIXTURES.md.
 *
 * Pure on purpose: no Android, so the whole thing runs in the local test harness on real page images.
 */
object PageImage {

    /** Paper brightness spread (levels between its dark and bright parts) below which a page needs nothing. */
    const val SPREAD_LIMIT = 20

    /** What the paper is scaled to after correction. */
    const val TARGET = 200

    /** How much smaller the background estimate is than the page. */
    const val SHRINK = 4

    /** 0..255 brightness of an ARGB pixel. */
    fun luma(argb: Int): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (r * 77 + g * 150 + b * 29) shr 8
    }

    fun toGray(argb: Int): Int {
        val v = luma(argb)
        return (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }

    /** Separable box blur, repeated [passes] times; three passes approximate a Gaussian. Edges clamp. */
    fun boxBlur(src: IntArray, w: Int, h: Int, radius: Int, passes: Int = 3): IntArray {
        if (radius < 1 || w < 2 || h < 2) return src.copyOf()
        var cur = src.copyOf()
        val tmp = IntArray(src.size)
        repeat(passes) {
            // horizontal
            for (y in 0 until h) {
                val row = y * w
                var sum = 0
                for (i in -radius..radius) sum += cur[row + i.coerceIn(0, w - 1)]
                val span = 2 * radius + 1
                for (x in 0 until w) {
                    tmp[row + x] = sum / span
                    sum += cur[row + (x + radius + 1).coerceIn(0, w - 1)] - cur[row + (x - radius).coerceIn(0, w - 1)]
                }
            }
            // vertical
            for (x in 0 until w) {
                var sum = 0
                for (i in -radius..radius) sum += tmp[i.coerceIn(0, h - 1) * w + x]
                val span = 2 * radius + 1
                for (y in 0 until h) {
                    cur[y * w + x] = sum / span
                    sum += tmp[(y + radius + 1).coerceIn(0, h - 1) * w + x] - tmp[(y - radius).coerceIn(0, h - 1) * w + x]
                }
            }
        }
        return cur
    }

    /** p90 - p10 of the background: how far the paper's brightness moves across the page. */
    fun spread(blurred: IntArray): Int {
        val hist = IntArray(256)
        for (v in blurred) hist[v.coerceIn(0, 255)]++
        val total = blurred.size
        if (total == 0) return 0
        fun pct(p: Double): Int {
            val want = (total * p).toInt()
            var seen = 0
            for (v in 0 until 256) { seen += hist[v]; if (seen >= want) return v }
            return 255
        }
        return pct(0.90) - pct(0.10)
    }

    /** The paper's brightness at a full-size pixel, from the smaller background image: nearest in x, linear in y. */
    fun backgroundAt(bg: IntArray, bw: Int, bh: Int, x: Int, y: Int, w: Int, h: Int): Int {
        val sy = y.toDouble() * bh / h
        val y0 = sy.toInt().coerceIn(0, bh - 1)
        val y1 = (y0 + 1).coerceAtMost(bh - 1)
        val wy = sy - y0
        val sx = (x.toLong() * bw / w).toInt().coerceIn(0, bw - 1)
        val a = bg[y0 * bw + sx]
        val b = bg[y1 * bw + sx]
        return (a + (b - a) * wy).toInt().coerceIn(1, 255)
    }

    /**
     * Corrects a page in place and leaves it grey. Returns true when the lighting was actually evened
     * out. Each output pixel depends only on its own input pixel and on the background, so the array
     * can be rewritten where it lies: no second copy of a full page is ever allocated.
     */
    fun normalizeInPlace(argb: IntArray, w: Int, h: Int, target: Int = TARGET): Boolean {
        if (w < 8 || h < 8) { for (i in argb.indices) argb[i] = toGray(argb[i]); return false }
        val bw = (w / SHRINK).coerceAtLeast(2)
        val bh = (h / SHRINK).coerceAtLeast(2)
        val small = IntArray(bw * bh)
        for (by in 0 until bh) {
            val y0 = by * h / bh
            val y1 = ((by + 1) * h / bh).coerceAtMost(h)
            for (bx in 0 until bw) {
                val x0 = bx * w / bw
                val x1 = ((bx + 1) * w / bw).coerceAtMost(w)
                var sum = 0L
                var n = 0
                var y = y0
                while (y < y1) {
                    var x = x0
                    while (x < x1) { sum += luma(argb[y * w + x]); n++; x++ }
                    y++
                }
                small[by * bw + bx] = if (n == 0) 255 else (sum / n).toInt()
            }
        }
        val bg = boxBlur(small, bw, bh, radius = 4)
        val uneven = spread(bg) >= SPREAD_LIMIT
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                val v = luma(argb[i])
                val g = if (uneven) (v * target / backgroundAt(bg, bw, bh, x, y, w, h)).coerceIn(0, 255) else v
                argb[i] = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
            }
        }
        return uneven
    }
}
