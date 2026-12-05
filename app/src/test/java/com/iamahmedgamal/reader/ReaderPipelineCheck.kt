package com.iamahmedgamal.reader

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamahmedgamal.reader.extract.Text
import com.iamahmedgamal.reader.tools.PdfTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * What the app does between "a PDF arrives" and "a sentence is ready to be spoken", on a real Arabic PDF.
 * This is the part a machine without a phone can prove; install, the device voice and audible sound are not.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class ReaderPipelineCheck {
    private fun presentation(s: String) = s.count { it in '\uFB50'..'\uFDFF' || it in '\uFE70'..'\uFEFF' }

    @Test
    fun realPdfBecomesSpeakableSentences() {
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(
            androidx.test.core.app.ApplicationProvider.getApplicationContext()
        )
        val pdf = javaClass.classLoader!!.getResourceAsStream("ar-broken.pdf")!!.readBytes()

        val text = PdfTools.extractText(pdf)
        assertTrue("the PDF gives text", text.length > 200)

        val chapters = Text.chapterize(text, "كتاب")
        assertTrue("the text chapters", chapters.isNotEmpty())
        val first = chapters.first().text
        assertTrue("the first chapter has text", first.length > 100)
        assertTrue("the chapter is Arabic", Text.arabicRatio(first) > 0.5)

        val sentences = Text.sentences(first)
        assertTrue("the chapter splits into sentences", sentences.size >= 3)
        assertTrue("sentences are Arabic", sentences.count { Text.arabicRatio(it) > 0.5 } >= 3)
        assertEquals("no presentation forms reach a sentence", 0, presentation(sentences.joinToString(" ")))
        assertTrue("no sentence is blank", sentences.none { it.isBlank() })

        println(
            "ReaderPipelineCheck: chars=${text.length} chapters=${chapters.size} " +
                "firstChapter=${first.length} sentences=${sentences.size} " +
                "firstSentence=${sentences.first().take(60)}"
        )
    }
}
