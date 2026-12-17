package com.rawi.reader

import com.rawi.reader.importer.OcrBookText
import com.rawi.reader.importer.OcrQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A scanned book whose first pages are a cover, a title page, a dedication and an index must still
 * open and still start reading. These tests pin that: no page count decides whether a book is
 * usable, only whether some page has words in it.
 */
class OcrBookTextTest {

    private fun page(index: Int, text: String) =
        OcrBookText.Page(index, text, OcrQuality.stateFor(text, 85))

    private val realText = "كانت الشمس بتغيب ورا البيوت، وأنا واقف على باب الدار أستنى حد " +
        "يجي ويقول لي إن الدنيا لسه بخير، وكان الكلام ده في يوم من أيام شهر يوليو."

    @Test
    fun `first ten pages empty then real text - book opens and starts at page eleven`() {
        val pages = (0 until 10).map { page(it, "") } + page(10, realText)
        val built = OcrBookText.build(pages)
        assertEquals(10, built.firstReadablePage)
        assertEquals(1, built.readablePages)
        assertTrue("book must have text to read", built.text.isNotBlank())
        assertTrue(built.text.contains("كانت الشمس"))
    }

    @Test
    fun `cover pages are recorded as empty, not as failures`() {
        val pages = (0 until 10).map { page(it, "") }
        val built = OcrBookText.build(pages)
        assertNull(built.firstReadablePage)
        assertEquals(0, built.readablePages)
        assertEquals(10, built.emptyPages)
        // Empty text is not an error: the worker keeps reading and the text arrives later.
        assertEquals("", built.text)
    }

    @Test
    fun `unclear pages are counted and never read aloud`() {
        val unclear = OcrBookText.Page(1, "؟؟ ؟؟ ؟", OcrQuality.STATE_UNCLEAR)
        val built = OcrBookText.build(listOf(page(0, realText), unclear, page(2, realText)))
        assertEquals(1, built.unclearPages)
        assertEquals(2, built.readablePages)
        assertNotNull(built.firstReadablePage)
        assertTrue("unclear page must not reach the voice", built.text.split("\n\n").size == 2)
    }

    @Test
    fun `a page with blank lines between blocks becomes one paragraph`() {
        // This is what Tesseract actually returned for page 3: text, blank line, junk footer.
        val page = "في تلك القصت يختلط الواقع بالخيال؛ فإن أردت التمييز\n\n \n\n" +
            "لنةءطتامولم8(/عءم.1 ©"
        val paragraph = OcrBookText.pageParagraph(page)
        assertTrue("the page must stay one paragraph", !paragraph.contains("\n"))
        assertTrue(paragraph.contains("في تلك القصت"))
        assertTrue("the mangled footer must not reach the reader", !paragraph.contains("لنةء"))
    }

    @Test
    fun `real Arabic lines with brackets, digits and dialogue are not junk`() {
        assertTrue(!OcrBookText.isJunkLine("وقف (عمر) أمام باب المنزل الحديدي"))
        assertTrue(!OcrBookText.isJunkLine("- \"عرفت توصل للبيت بسهولة؟\""))
        assertTrue(!OcrBookText.isJunkLine("الفصل 3"))
        assertTrue(!OcrBookText.isJunkLine("2005"))
        // Watermark / copyright stamp read off the page.
        assertTrue(OcrBookText.isJunkLine("لنةءطتامولم8(/عءم.1 ©"))
    }

    @Test
    fun `pages are read in order even when they arrive out of order`() {
        val built = OcrBookText.build(listOf(page(2, realText), page(0, realText), page(1, realText)))
        assertEquals(0, built.firstReadablePage)
        assertEquals(3, built.readablePages)
    }
}
