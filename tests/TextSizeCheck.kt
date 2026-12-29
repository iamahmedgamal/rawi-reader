package com.iamahmedgamal.reader

import com.iamahmedgamal.reader.ui.TextSize

/**
 * The reader's size and leading arithmetic, without a phone.
 *
 * The two things worth pinning: the buttons stop at the ends of the range instead of wrapping, and what
 * is stored is already inside the range, so a preferences file written by an older build (or by hand)
 * cannot hand a surface a size it was never measured at.
 */
object TextSizeCheck {

    @JvmStatic
    fun main(args: Array<String>) {
        var bad = 0
        fun ok(name: String, cond: Boolean) {
            println((if (cond) "PASS " else "FAIL ") + name)
            if (!cond) bad++
        }

        // the range itself
        ok("size 50 clamps to 85", TextSize.size(50) == 85)
        ok("size 100 stays 100", TextSize.size(100) == 100)
        ok("size 300 clamps to 200", TextSize.size(300) == 200)
        ok("leading 50 clamps to 100", TextSize.lead(50) == 100)
        ok("leading 130 stays 130", TextSize.lead(130) == 130)
        ok("leading 999 clamps to 160", TextSize.lead(999) == 160)

        // one press is one step, and the ends hold
        ok("size up from 100 is 115", TextSize.step(100, 1) == 115)
        ok("size down from 100 is 85", TextSize.step(100, -1) == 85)
        ok("size up from 185 stops at 200", TextSize.step(185, 1) == 200)
        ok("size up from 200 stays 200", TextSize.step(200, 1) == 200)
        ok("size down from 85 stays 85", TextSize.step(85, -1) == 85)
        ok("size down from 115 is 100", TextSize.step(115, -1) == 100)

        // leading moves in its own smaller steps
        ok("leading up from 100 is 110",
            TextSize.step(100, 1, TextSize.LEAD_MIN, TextSize.LEAD_MAX, TextSize.LEAD_STEP) == 110)
        ok("leading up from 150 stops at 160",
            TextSize.step(150, 1, TextSize.LEAD_MIN, TextSize.LEAD_MAX, TextSize.LEAD_STEP) == 160)
        ok("leading down from 100 stays 100",
            TextSize.step(100, -1, TextSize.LEAD_MIN, TextSize.LEAD_MAX, TextSize.LEAD_STEP) == 100)

        // what a surface multiplies by
        ok("scale of 115 is 1.15", kotlin.math.abs(TextSize.scale(115) - 1.15f) < 1e-6f)
        ok("leading of 120 is 1.2", kotlin.math.abs(TextSize.leading(120) - 1.2f) < 1e-6f)
        ok("scale of 999 is the largest size, not a bigger one",
            kotlin.math.abs(TextSize.scale(999) - 2f) < 1e-6f)

        // walking the whole range: every press lands in range, and the top is reachable
        var p = TextSize.MIN
        var steps = 0
        var inRange = true
        while (p < TextSize.MAX && steps < 100) {
            p = TextSize.step(p, 1)
            steps++
            if (p < TextSize.MIN || p > TextSize.MAX) inRange = false
        }
        ok("pressing up from the smallest reaches the largest", p == TextSize.MAX)
        ok("no press leaves the range on the way", inRange)
        ok("the range is reachable in a handful of presses (8), got $steps", steps == 8)

        // the ceiling on the product of the two settings, which is what the chip must show
        ok("system 100% and reader 100% draws 100%", TextSize.effective(100, 1f) == 100)
        ok("system 150% and reader 100% draws 150%", TextSize.effective(100, 1.5f) == 150)
        ok("system 200% and reader 200% is held at 250%", TextSize.effective(200, 2f) == 250)
        ok("system 200% and reader 200% reports itself capped", TextSize.capped(200, 2f))
        ok("system 100% and reader 200% is not capped", !TextSize.capped(200, 1f))
        ok("the drawn multiplier is the capped one",
            kotlin.math.abs(TextSize.cappedScale(200, 2f) - 2.5f) < 1e-6f)
        ok("a reader who never touched the buttons still gets their system size",
            TextSize.effective(100, 1.3f) == 130)

        // what the chip shows is what is stored: a clamped value never drifts
        ok("size is idempotent", TextSize.size(TextSize.size(999)) == TextSize.size(999))
        ok("leading is idempotent", TextSize.lead(TextSize.lead(999)) == TextSize.lead(999))

        // Zero or one usable line is a real result, not a minimum of four clipped lines.
        ok("320px pane normal reading reserves margins and footer", TextSize.pageLines(320f, 26f, 32f, 13f) == 7)
        ok("large text fits only one line", TextSize.pageLines(300f, 26f, 128f, 32.5f) == 1)
        ok("very short pane cannot fit a page", TextSize.pageLines(150f, 26f, 128f, 32.5f) == 0)
        ok("invalid line measurement is not a page", TextSize.pageLines(320f, 26f, 0f, 13f) == 0)
        ok("Compose cap is applied without duplicating system scale",
            kotlin.math.abs(TextSize.composeScale(2f, 2f) - 1.25f) < 1e-6f)
        ok("normal Compose scale remains unchanged",
            kotlin.math.abs(TextSize.composeScale(1.15f, 1.3f) - 1.15f) < 1e-6f)

        if (bad > 0) {
            println("$bad FAILED")
            kotlin.system.exitProcess(1)
        }
        println("ALL PASS")
    }
}
