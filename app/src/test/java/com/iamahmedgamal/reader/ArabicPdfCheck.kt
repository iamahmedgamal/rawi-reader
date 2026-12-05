package com.iamahmedgamal.reader

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamahmedgamal.reader.tools.PdfTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The app's own extractor on a PDF that fails the way real Arabic PDFs fail: text stored as presentation
 * forms in visual order. This runs the same code the reading screen runs (PdfTools.extractText).
 *
 * app/src/test/resources/ar-broken.pdf is built from real Arabic prose by a generator that writes Arabic
 * as presentation forms in visual order; the raw text layer of the same file is the JVM fixture at
 * tests/fixtures/ar-broken-raw.txt.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class ArabicPdfCheck {
    private fun presentation(s: String) = s.count { it in '\uFB50'..'\uFDFF' || it in '\uFE70'..'\uFEFF' }
    private fun farsi(s: String) = s.count { it in "\u06A9\u06CC\u06C1\u06D5\u06BE\u06C0" }

    @Test
    fun brokenArabicPdfComesOutClean() {
        // PdfBox-Android reads its glyph and font resources through the app context
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(
            androidx.test.core.app.ApplicationProvider.getApplicationContext()
        )
        val pdf = javaClass.classLoader!!.getResourceAsStream("ar-broken.pdf")!!.readBytes()
        // what the extractor hands back before the fix: this is the failure being guarded against
        val raw = com.tom_roush.pdfbox.pdmodel.PDDocument.load(pdf).use {
            com.tom_roush.pdfbox.text.PDFTextStripper().apply { sortByPosition = true }.getText(it)
        }
        val text = PdfTools.extractText(pdf)
        fun leading(t: String) = t.split("\n").filter { it.isNotBlank() }.count { it.trimStart()[0] in "،؛؟!:.," }
        fun quotes(t: String) = t.count { it == '\u00BB' } to t.count { it == '\u00AB' }
        println("ArabicPdfCheck raw: chars=${raw.length} presentation=${presentation(raw)} farsi=${farsi(raw)} leading=${leading(raw)} quotes=${quotes(raw)}")
        println("ArabicPdfCheck fixed: chars=${text.length} presentation=${presentation(text)} farsi=${farsi(text)} leading=${leading(text)} quotes=${quotes(text)}")
        println("ArabicPdfCheck: chars=${text.length} presentation=${presentation(text)} farsi=${farsi(text)}")

        // PdfBox-Android already folds presentation forms to base letters on its own; the guard is for the
        // paths that do not (OCR text, other extractors), and it must not damage text PdfBox got right
        println("ArabicPdfCheck note: PdfBox raw presentation forms = ${presentation(raw)}")
        assertTrue("the extractor returned text", text.length > 100)
        assertEquals("no presentation forms reach the reader", 0, presentation(text))
        assertEquals("no Farsi heh/yeh/kaf reaches the reader", 0, farsi(text))
        val leading = text.split("\n").filter { it.isNotBlank() }.count { it.trimStart()[0] in "،؛؟!:.," }
        assertEquals("no line opens with punctuation", 0, leading)
        assertTrue("Arabic letters survived", text.count { it in '\u0621'..'\u064A' } > 100)
    }
}
