package com.rawi.reader

import com.rawi.reader.importer.OcrQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rule under test: a page is read aloud whole, or it is refused whole. Nothing in between.
 */
class OcrQualityTest {

    private val page = "وقف (عمر) أمام باب المنزل الحديدي يشبك يديه أمام صدره ناظرًا حوله بشكل عشوائي كل دقيقة"

    @Test
    fun aPageAtTheMeasuredConfidenceIsRead() {
        // Page 5 of the real test book: 96 words, mean 85. It is read, all of it.
        assertEquals(OcrQuality.STATE_OK, OcrQuality.stateFor(page, 85))
        assertTrue(OcrQuality.isReadable(OcrQuality.STATE_OK))
    }

    @Test
    fun aPageBelowFortyIsUnclear_andAboveItIsRead() {
        assertEquals(OcrQuality.STATE_UNCLEAR, OcrQuality.stateFor(page, 39))
        assertEquals(OcrQuality.STATE_OK, OcrQuality.stateFor(page, 40))
        // A page that is merely mediocre is still read: gaps are worse than scrambled words.
        assertEquals(OcrQuality.STATE_OK, OcrQuality.stateFor(page, 55))
    }

    @Test
    fun aBlankOrCoverPageIsEmptyNotUnclear() {
        assertEquals(OcrQuality.STATE_EMPTY, OcrQuality.stateFor("", 0))
        assertEquals(OcrQuality.STATE_EMPTY, OcrQuality.stateFor("2005", 90))
        assertFalse(OcrQuality.isReadable(OcrQuality.STATE_EMPTY))
    }

    @Test
    fun unrecognisedEntriesDoNotDragTheMeanDown() {
        // Tesseract reports -1 for entries that are not words.
        assertEquals(80, OcrQuality.meanOf(intArrayOf(90, -1, 70, -1, 80)))
        assertEquals(0, OcrQuality.meanOf(intArrayOf(-1, -1)))
        assertEquals(0, OcrQuality.meanOf(intArrayOf()))
    }

    @Test
    fun shakyShareIsDiagnosticOnly() {
        assertEquals(50, OcrQuality.shakyShare(intArrayOf(90, 90, 40, 20)))
        assertEquals(0, OcrQuality.shakyShare(intArrayOf(90, 95)))
        assertEquals(0, OcrQuality.shakyShare(intArrayOf()))
    }
}
