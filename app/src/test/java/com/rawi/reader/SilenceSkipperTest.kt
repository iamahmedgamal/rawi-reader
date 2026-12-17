package com.rawi.reader

import com.rawi.reader.tts.EdgeTts
import com.rawi.reader.tts.SilenceSkipper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Long pauses are shortened during playback, not in the file — so the word timings (and therefore
 * the highlight) must stay exactly as the service sent them.
 */
class SilenceSkipperTest {

    private fun word(startMs: Long, lengthMs: Long, text: String = "كلمة") =
        EdgeTts.WordBoundary(offsetTicks = startMs * 10_000, durationTicks = lengthMs * 10_000, word = text)

    @Test
    fun `a pause longer than 700 ms is cut to 450 ms and short pauses are left alone`() {
        val boundaries = listOf(
            word(0, 300),      // ends 300
            word(600, 300),    // 300 ms pause -> untouched, ends 900
            word(2000, 300),   // 1100 ms pause -> cut
            word(2400, 300)    // 100 ms pause -> untouched
        )
        val zones = SilenceSkipper.zones(boundaries)
        assertEquals(1, zones.size)
        assertEquals(900 + 450, zones[0].fromMs)
        assertEquals(2000, zones[0].toMs)
    }

    @Test
    fun `playback inside a long pause jumps to its end, and nowhere else`() {
        val zones = listOf(SilenceSkipper.Zone(1350, 2000))
        assertNull(SilenceSkipper.jumpFor(1300, zones))
        assertEquals(2000L, SilenceSkipper.jumpFor(1350, zones))
        assertEquals(2000L, SilenceSkipper.jumpFor(1900, zones))
        assertNull(SilenceSkipper.jumpFor(2000, zones))
    }

    @Test
    fun `the highlight lands on the word after the pause, not on a shifted one`() {
        // The reported offset is a function of the file's own position; skipping never rewrites it,
        // so the word at the jump target is the next word — exactly where the voice continues.
        val boundaries = listOf(word(0, 300, "اولاني"), word(2000, 300, "تاني"))
        val offsets = EdgeTts.boundaryCharOffsets(boundaries, "اولاني تاني كلمة تالتة")
        val zones = SilenceSkipper.zones(boundaries)
        val target = SilenceSkipper.jumpFor(1000, zones)
        assertTrue("a jump must happen inside the pause", target != null)
        val wordAtTarget = offsets.lastOrNull { it.first <= target!! }?.second
        val wordBeforePause = offsets.lastOrNull { it.first <= 300 }?.second
        assertTrue("the jump lands on a later word", (wordAtTarget ?: 0) > (wordBeforePause ?: 0))
    }
}
