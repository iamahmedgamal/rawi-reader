package com.rawi.reader.importer

/**
 * Finds the decorative stamp a scanned page carries — the publisher's logo and its link — so it can
 * be painted out of the image before OCR reads it.
 *
 * The stamp is not a footer and it is not on every page: measured on the test book it sits in the
 * middle of chapter-opening pages. What gives it away is stroke shape, not position: its strokes run
 * vertically for more than half the height of a text-sized band, while a line of Arabic text never
 * does. Measured on page 3 of the test book the stamp's bands scored 91–100% and the body lines
 * 1.3%; on two body pages no band reached the threshold, so nothing was masked.
 *
 * Pure and JVM-tested: the caller renders the page, downscales it, and passes the ink mask in.
 */
object DecorationMask {

    /** A band this tall (fraction of the page) is the window the strokes are measured over. */
    const val BAND_FRACTION = 0.04f

    /** A band must be at least this inked to be worth measuring. */
    const val MIN_INK = 0.02f

    /** And this inked to be a stamp rather than a large heading. */
    const val STAMP_INK = 0.10f

    /** Fraction of the band height a single stroke must run to be a stamp's stroke. */
    const val MIN_STROKE = 0.55f

    /** Rows of padding added around a found stamp, as a fraction of page height. */
    const val PADDING = 0.02f

    /**
     * @param ink row-major ink mask, true where the pixel is dark
     * @return row ranges (inclusive start, exclusive end) to paint out
     */
    fun regions(ink: BooleanArray, width: Int, height: Int): List<IntRange> {
        if (width <= 0 || height <= 0 || ink.size < width * height) return emptyList()
        val band = (height * BAND_FRACTION).toInt().coerceAtLeast(1)
        val step = (height * 0.01f).toInt().coerceAtLeast(1)
        val found = ArrayList<IntRange>()
        var y0 = 0
        while (y0 + band <= height) {
            var inked = 0
            for (y in y0 until y0 + band) {
                val rowStart = y * width
                for (x in rowStart until rowStart + width) if (ink[x]) inked++
            }
            val density = inked.toFloat() / (band * width)
            if (density >= MIN_INK) {
                var longest = 0
                var x = 0
                while (x < width) {
                    var run = 0
                    for (y in y0 until y0 + band) {
                        if (ink[y * width + x]) {
                            run++
                            if (run > longest) longest = run
                        } else {
                            run = 0
                        }
                    }
                    x += 1
                }
                if (longest.toFloat() / band >= MIN_STROKE && density >= STAMP_INK) {
                    found += y0 until (y0 + band)
                }
            }
            y0 += step
        }
        if (found.isEmpty()) return emptyList()
        // Overlapping windows describe one stamp: merge, then pad.
        val merged = ArrayList<IntRange>()
        for (r in found) {
            val last = merged.lastOrNull()
            if (last != null && r.first <= last.last + band) {
                merged[merged.lastIndex] = last.first until maxOf(last.last, r.last)
            } else {
                merged += r
            }
        }
        val pad = (height * PADDING).toInt()
        return merged.map {
            maxOf(0, it.first - pad) until minOf(height, it.last + pad)
        }
    }
}
