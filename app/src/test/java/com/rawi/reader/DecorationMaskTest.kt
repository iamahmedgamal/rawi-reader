package com.rawi.reader

import com.rawi.reader.importer.DecorationMask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The stamp is found by stroke shape, not by position: measured on the test book, the stamp's bands
 * scored 91–100% vertical strokes and body text 1.3%. These tests build both shapes.
 */
class DecorationMaskTest {

    private fun page(width: Int, height: Int, blocks: List<Triple<Int, Int, String>>): BooleanArray {
        val ink = BooleanArray(width * height)
        for ((y0, h, kind) in blocks) {
            for (y in y0 until minOf(height, y0 + h)) {
                for (x in 0 until width) {
                    val on = when (kind) {
                        // A stamp: a few very tall solid strokes.
                        "stamp" -> x % 40 in 0..7
                        // A line of text: short strokes, a gap every few pixels.
                        else -> (y - y0) < h / 3 && x % 9 in 0..4
                    }
                    if (on) ink[y * width + x] = true
                }
            }
        }
        return ink
    }

    @Test
    fun `a stamp band is found and a text page has nothing masked`() {
        val w = 400
        val h = 1000
        val textOnly = page(w, h, (0 until 10).map { Triple(100 + it * 60, 20, "text") })
        assertTrue(DecorationMask.regions(textOnly, w, h).isEmpty())

        val withStamp = page(
            w, h,
            (0 until 5).map { Triple(100 + it * 60, 20, "text") } + Triple(600, 160, "stamp")
        )
        val regions = DecorationMask.regions(withStamp, w, h)
        assertEquals(1, regions.size)
        assertTrue("the stamp band is inside the masked region", regions[0].first <= 600)
        assertTrue(regions[0].last >= 760)
        assertTrue("the text above stays untouched", regions[0].first > 400)
    }

    @Test
    fun `an empty page masks nothing`() {
        assertTrue(DecorationMask.regions(BooleanArray(400 * 1000), 400, 1000).isEmpty())
    }
}
