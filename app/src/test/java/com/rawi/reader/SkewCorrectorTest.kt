package com.rawi.reader

import com.rawi.reader.importer.SkewCorrector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.tan

/**
 * A tilted page is detected by how sharply its text lines up; a straight one must be left alone,
 * because rotating always costs a little quality.
 */
class SkewCorrectorTest {

    private fun page(angleDeg: Double, width: Int = 400, height: Int = 560): BooleanArray {
        val ink = BooleanArray(width * height)
        val tan = tan(Math.toRadians(angleDeg))
        // 12 text lines of 4 pixels. A positive angle means the text rises to the right, which is
        // the direction the detector reports.
        for (line in 0 until 12) {
            val base = 200 + line * 40
            for (x in 20 until width - 20) {
                val y = (base - x * tan).toInt()
                for (d in 0 until 4) if (y + d in 0 until height) ink[(y + d) * width + x] = true
            }
        }
        return ink
    }

    @Test
    fun `a straight page is reported as straight`() {
        assertEquals(0f, SkewCorrector.estimate(page(0.0), 400, 560), 0.01f)
    }

    @Test
    fun `a tilted page is measured within half a degree`() {
        val estimated = SkewCorrector.estimate(page(4.0), 400, 560)
        assertTrue("measured $estimated", kotlin.math.abs(estimated - 4.0f) <= 0.5f)
    }

    @Test
    fun `a small tilt under one degree is treated as straight`() {
        assertEquals(0f, SkewCorrector.estimate(page(0.5), 400, 560), 0.01f)
    }

    @Test
    fun `an empty page reports no tilt`() {
        assertEquals(0f, SkewCorrector.estimate(BooleanArray(400 * 560), 400, 560), 0.01f)
    }
}
