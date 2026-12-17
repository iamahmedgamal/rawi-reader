package com.rawi.reader

import com.rawi.reader.importer.OcrRepair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The characters OCR actually got wrong on page 5 of the test book. Each case is a line from the
 * scan; the comma that came back as a guillemet is the one that matters most, because the voice's
 * pauses come from the punctuation, not from how sentences are split.
 */
class OcrRepairTest {

    @Test
    fun `a comma read as a guillemet becomes a comma`() {
        assertEquals(
            "صدره ناظرًا حوله بشكل عشوائي كل دقيقة، مرت سيارة",
            OcrRepair.repair("صدره ناظرًا حوله بشكل عشوائي كل دقيقة» مرت سيارة")
        )
        // The same page also had the comma read as a hamza ("هوء أنا"). That one is left alone on
        // purpose: a word that really ends in hamza ("شيء آخر") would be broken by a rule that
        // cannot tell the two apart without a dictionary.
        assertEquals("شيء آخر", OcrRepair.repair("شيء آخر"))
    }

    @Test
    fun `curly quotes become straight quotes`() {
        assertEquals("- \"عرفت توصل للبيت بسهولة؟\"", OcrRepair.repair("- “عرفت توصل للبيت بسهولة؟”"))
    }

    @Test
    fun `scan artefacts are removed`() {
        assertEquals("ملاكي من أمامه", OcrRepair.repair("| ملاكي من أمامه"))
        assertEquals("(أليكساندر) يرتدي بذلة", OcrRepair.repair("<أليكساندر) يرتدي بذلة"))
    }

    @Test
    fun `normal text is left alone`() {
        val line = "وقف (عمر) أمام باب المنزل الحديدي، يشبك يديه أمام صدره."
        assertEquals(line, OcrRepair.repair(line))
    }

    @Test
    fun `the repair does not invent words`() {
        val repaired = OcrRepair.repair("في تلك القصت يختلط الواقع بالخيال» فإن أردت التمييز")
        assertTrue(repaired.contains("القصت")) // a real OCR letter error is NOT guessed at
        assertTrue(repaired.contains("بالخيال، فإن"))
    }
}
