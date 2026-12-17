package com.rawi.reader.importer

import kotlin.math.abs
import kotlin.math.tan

/**
 * Finds how far a scanned page is tilted, so it can be straightened before OCR.
 *
 * A page a couple of degrees off makes the line-finding fall apart and the text comes back worse.
 * The angle is measured the way a person would: tilt the page by each candidate angle and see which
 * one lines the text up into the sharpest rows.
 *
 * Measured on the test book's pages: 0° to ±0.5°, i.e. already straight — so this does nothing to
 * that book. The threshold sits at 1°, well above the measurement noise, so a page that is straight
 * is never rotated (rotating always costs a little quality).
 */
object SkewCorrector {

    /** Below this, a page counts as straight. */
    const val MIN_ANGLE = 1.0f

    /** Beyond this the page is not a tilt but a different problem (sideways scan). */
    const val MAX_ANGLE = 8.0f

    /** Best angle in degrees, positive meaning the text rises to the right. 0 when straight. */
    fun estimate(ink: BooleanArray, width: Int, height: Int): Float {
        if (width <= 0 || height <= 0 || ink.size < width * height) return 0f
        val xs = ArrayList<Int>()
        val ys = ArrayList<Int>()
        // Every other pixel is plenty for a projection and keeps this cheap on a phone.
        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                if (ink[y * width + x]) {
                    xs += x
                    ys += y
                }
                x += 2
            }
            y += 1
        }
        if (xs.size < 200) return 0f
        var bestAngle = 0f
        var bestScore = -1.0
        var angle = -MAX_ANGLE
        while (angle <= MAX_ANGLE) {
            val tan = tan(Math.toRadians(angle.toDouble()))
            var minRow = Int.MAX_VALUE
            var maxRow = Int.MIN_VALUE
            val rows = IntArray(xs.size)
            for (i in xs.indices) {
                val row = (ys[i] + xs[i] * tan).toInt()
                rows[i] = row
                if (row < minRow) minRow = row
                if (row > maxRow) maxRow = row
            }
            if (maxRow > minRow) {
                val profile = DoubleArray(maxRow - minRow + 1)
                for (row in rows) profile[row - minRow] += 1.0
                var score = 0.0
                for (value in profile) score += value * value
                if (score > bestScore) {
                    bestScore = score
                    bestAngle = angle
                }
            }
            angle += 0.5f
        }
        return if (abs(bestAngle) < MIN_ANGLE) 0f else bestAngle
    }
}
