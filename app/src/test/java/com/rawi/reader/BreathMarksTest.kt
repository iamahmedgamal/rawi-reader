package com.rawi.reader

import com.rawi.reader.tts.BreathMarks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A long sentence with no punctuation gets one place to breathe — and nothing else changes. */
class BreathMarksTest {

    private val longNoPunctuation =
        "وقف عمر أمام باب المنزل الحديدي يشبك يديه أمام صدره ناظرًا حوله بشكل عشوائي كل دقيقة " +
            "حيث كانت السيارة تمر من أمامه ببطء شديد ثم توقفت بعد المنزل بقليل"

    @Test
    fun `a long sentence without punctuation gets one comma before a connector`() {
        val spoken = BreathMarks.spoken(longNoPunctuation)
        assertNotEquals(longNoPunctuation, spoken)
        assertEquals("only one comma is added", 1, spoken.count { it == '،' })
        assertTrue(spoken.contains("، حيث") || spoken.contains("، ثم"))
    }

    @Test
    fun `a sentence that already has punctuation is left alone`() {
        val withComma = longNoPunctuation.replace("كل دقيقة", "كل دقيقة،")
        assertEquals(withComma, BreathMarks.spoken(withComma))
        val withQuestion = longNoPunctuation + "؟"
        assertEquals(withQuestion, BreathMarks.spoken(withQuestion))
    }

    @Test
    fun `a short sentence is left alone`() {
        val short = "وقف عمر أمام باب المنزل"
        assertEquals(short, BreathMarks.spoken(short))
    }

    @Test
    fun `no breath is placed where it would leave a fragment`() {
        // The only connector sits 12 characters in: too close to the start to breathe there.
        val text = "ثم قال بعد ذلك كلامًا كثيرًا جدًا " + "طويلًا ".repeat(20)
        val spoken = BreathMarks.spoken(text)
        assertEquals(text, spoken)
    }

    @Test
    fun `the words themselves are never changed`() {
        val spoken = BreathMarks.spoken(longNoPunctuation)
        assertEquals(longNoPunctuation.replace(" ", ""), spoken.replace("،", "").replace(" ", ""))
    }
}
