package com.rawi.reader.ui

import com.rawi.reader.importer.OcrJobs
import com.rawi.reader.ui.screens.ocrLineFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OcrLineTest {

    @Test
    fun runningBookShowsPageOneBased() {
        val p = OcrJobs.Progress(bookId = 7L, page = 0, pageCount = 279, running = true)
        assertEquals("بيقرا الصفحة 1 من 279", ocrLineFor(p))
    }

    @Test
    fun lastPageNeverOvershootsCount() {
        val p = OcrJobs.Progress(bookId = 7L, page = 279, pageCount = 279, running = true)
        assertEquals("بيقرا الصفحة 279 من 279", ocrLineFor(p))
    }

    @Test
    fun finishedBookShowsNothing() {
        val p = OcrJobs.Progress(bookId = 7L, page = 278, pageCount = 279, running = false)
        assertNull(ocrLineFor(p))
    }

    @Test
    fun unknownPageCountShowsNothing() {
        val p = OcrJobs.Progress(bookId = 7L, page = 0, pageCount = 0, running = true)
        assertNull(ocrLineFor(p))
    }

    @Test
    fun noProgressShowsNothing() {
        assertNull(ocrLineFor(null))
    }
}
