package com.rawi.reader

import com.rawi.reader.data.model.Dialect
import com.rawi.reader.data.model.Language
import com.rawi.reader.data.model.Sentence
import com.rawi.reader.playback.ParagraphRun
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A paragraph is spoken as one request, and the highlight still has to land on the right sentence.
 * These pin the mapping between an offset in the paragraph's text and a sentence inside it.
 */
class ParagraphRunTest {

    private fun sentence(global: Int, text: String, paragraph: Int = 0) = Sentence(
        paragraphIndex = paragraph,
        indexInParagraph = global,
        globalIndex = global,
        text = text,
        language = Language.ARABIC,
        dialect = Dialect.MSA
    )

    private val a = sentence(0, "وقف عمر أمام باب المنزل.")
    private val b = sentence(1, "مرت سيارة ملاكي من أمامه.")
    private val c = sentence(2, "خرج أليكساندر من المقعد المجاور.")

    @Test
    fun `the paragraph text is the sentences joined with single spaces`() {
        val run = ParagraphRun.of(listOf(a, b, c))
        assertEquals("${a.text} ${b.text} ${c.text}", run.text)
        assertEquals(0, run.offsets[0])
        assertEquals(a.text.length + 1, run.offsets[1])
        assertEquals(a.text.length + 1 + b.text.length + 1, run.offsets[2])
    }

    @Test
    fun `resuming inside a sentence starts the paragraph from that character`() {
        val run = ParagraphRun.of(listOf(a, b, c)).withSpokenText { it }
        val resumed = run.startingAt(5)
        assertEquals("the first part starts where the listener stopped",
            a.text.substring(5), resumed.spokenText.substring(0, resumed.spokenOffsets[1] - 1))
        // The marker lands on the character the listener stopped at, not at the sentence start.
        assertEquals(5, resumed.displayCharInSentence(0, 0))
        // The rest of the paragraph is still mapped to its own sentences.
        assertEquals(1, resumed.sentenceAtSpoken(resumed.spokenOffsets[1]))
        assertEquals(2, resumed.sentenceAtSpoken(resumed.spokenOffsets[2]))
        assertEquals(0, resumed.displayCharInSentence(resumed.spokenOffsets[1], 1))
    }

    @Test
    fun `a run never crosses a language or a dialect boundary`() {
        // A run is one request in one voice, so it can only hold sentences that voice can read.
        val english = sentence(3, "The house was still the same.").copy(language = Language.ENGLISH)
        val egyptian = sentence(4, "الدنيا اتغيرت لكن البيت زي ما هو.").copy(dialect = Dialect.EGYPTIAN)
        val mixed = listOf(a, english, egyptian, b)
        val run = mixed.takeWhile { ParagraphRun.compatible(a, it) }
        assertEquals(listOf(a), run)
        assertTrue(ParagraphRun.compatible(a, b))
        assertTrue(!ParagraphRun.compatible(a, english))
        assertTrue(!ParagraphRun.compatible(a, egyptian))
    }

    @Test
    fun `an offset maps to the sentence that contains it`() {
        val run = ParagraphRun.of(listOf(a, b, c))
        assertEquals(0, run.sentenceAt(0))
        assertEquals(0, run.sentenceAt(a.text.length - 1))
        assertEquals(1, run.sentenceAt(run.offsets[1]))
        assertEquals(1, run.sentenceAt(run.offsets[2] - 1))
        assertEquals(2, run.sentenceAt(run.offsets[2]))
        assertEquals(2, run.sentenceAt(run.text.length + 50))
    }

    @Test
    fun `an offset inside a sentence becomes an offset inside that sentence`() {
        val run = ParagraphRun.of(listOf(a, b, c))
        assertEquals(0, run.charInSentence(run.offsets[1], 1))
        assertEquals(5, run.charInSentence(run.offsets[1] + 5, 1))
        assertEquals(0, run.charInSentence(run.offsets[1] - 5, 1))
        assertTrue(run.charInSentence(run.text.length, 2) <= c.text.length)
    }
}
