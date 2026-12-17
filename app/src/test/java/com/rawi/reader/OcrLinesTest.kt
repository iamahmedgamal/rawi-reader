package com.rawi.reader

import com.rawi.reader.importer.OcrLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Per-line confidences are stored for diagnosis and never used to cut a line. */
class OcrLinesTest {

    @Test
    fun `each line gets the mean of its own words`() {
        val text = "في تلك القصة\nيختلط الواقع بالخيال"
        // 3 words on line one (80, 60, 90 -> 76), 3 on line two (70, 40, 50 -> 53)
        val lines = OcrLines.build(text, intArrayOf(80, 60, 90, 70, 40, 50))
        assertEquals(2, lines.size)
        assertEquals(76, lines[0].confidence)
        assertEquals(53, lines[1].confidence)
        assertEquals("في تلك القصة", lines[0].text)
    }

    @Test
    fun `entries tesseract marks as not-a-word are skipped, not counted as zero`() {
        val lines = OcrLines.build("كلمة واحدة", intArrayOf(-1, 90, 80))
        assertEquals(85, lines[0].confidence)
    }

    @Test
    fun `a line with no confidences at all is kept with zero`() {
        val lines = OcrLines.build("سطر", IntArray(0))
        assertEquals(1, lines.size)
        assertEquals(0, lines[0].confidence)
    }

    @Test
    fun `the stored json escapes quotes and backslashes`() {
        val json = OcrLines.toJson(listOf(OcrLines.Line("قال \"مرحبا\" \\ ثم ذهب", 70)))
        assertTrue(json.contains("\\\""))
        assertTrue(json.contains("\\\\"))
        assertTrue(json.contains("\"c\":70"))
    }
}
