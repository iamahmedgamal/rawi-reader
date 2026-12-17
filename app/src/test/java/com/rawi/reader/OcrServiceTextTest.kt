package com.rawi.reader

import com.rawi.reader.importer.OcrService
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the notification says while a scan is being read. */
class OcrServiceTextTest {

    @Test
    fun `the notification names the page being read`() {
        assertEquals("بيقرا الصفحة 12 من 279", OcrService.progressText(12, 279))
    }

    @Test
    fun `an unknown page count says so without inventing a number`() {
        assertEquals("بيقرا صفحات الكتاب", OcrService.progressText(1, 0))
    }

    @Test
    fun `the page number can never exceed the count`() {
        assertEquals("بيقرا الصفحة 279 من 279", OcrService.progressText(300, 279))
        assertEquals("بيقرا الصفحة 1 من 279", OcrService.progressText(0, 279))
    }
}
