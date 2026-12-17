package com.rawi.reader.playback

import com.rawi.reader.data.model.Sentence

/**
 * One paragraph as a single stretch of speech.
 *
 * The reader used to ask the voice for one sentence at a time and start a new player for each, which
 * put a gap between every two sentences — more than a thousand of them in a 279-page book — and reset
 * the voice's intonation at every full stop. A paragraph is spoken as one piece instead; this class
 * holds the joined text and where each sentence sits inside it, so the highlight can still follow the
 * voice word by word.
 */
class ParagraphRun private constructor(
    val sentences: List<Sentence>,
    val text: String,
    /** Start offset of each sentence inside [text]. */
    val offsets: IntArray,
    /**
     * What is actually sent to the voice: the same sentences after the spoken-text normalization
     * (Arabic-Indic digits, tatweel, pauses). Word boundaries come back in this space, so the
     * highlight is mapped here and then back to the displayed sentence.
     */
    val spokenText: String = text,
    val spokenOffsets: IntArray = offsets
) {

    /** Sentence the given offset inside [text] belongs to, clamped to the run. */
    fun sentenceAt(charOffset: Int): Int {
        if (charOffset <= 0) return 0
        var found = 0
        for (i in offsets.indices) {
            if (offsets[i] <= charOffset) found = i else break
        }
        return found
    }

    /** Offset inside the sentence at [sentenceIndex], given an offset inside [text]. */
    fun charInSentence(charOffset: Int, sentenceIndex: Int): Int {
        if (sentenceIndex !in offsets.indices) return 0
        val within = charOffset - offsets[sentenceIndex]
        return within.coerceIn(0, sentences[sentenceIndex].text.length)
    }

    /** Sentence the given offset inside [spokenText] belongs to. */
    fun sentenceAtSpoken(charOffset: Int): Int {
        if (charOffset <= 0) return 0
        var found = 0
        for (i in spokenOffsets.indices) {
            if (spokenOffsets[i] <= charOffset) found = i else break
        }
        return found
    }

    /**
     * Offset inside the displayed sentence at [sentenceIndex], from an offset inside the spoken
     * text. The two lengths differ by a few characters after normalization, so the position is
     * carried across proportionally.
     */
    fun displayCharInSentence(charOffset: Int, sentenceIndex: Int): Int {
        if (sentenceIndex !in sentences.indices) return 0
        val spokenStart = spokenOffsets[sentenceIndex]
        val spokenLength = spokenSentenceLength(sentenceIndex)
        val displayLength = sentences[sentenceIndex].text.length
        if (spokenLength <= 0 || displayLength <= 0) return 0
        val within = (charOffset - spokenStart).coerceIn(0, spokenLength)
        return (within.toLong() * displayLength / spokenLength).toInt().coerceIn(0, displayLength)
    }

    private fun spokenSentenceLength(index: Int): Int {
        val start = spokenOffsets[index]
        val end = if (index + 1 < spokenOffsets.size) spokenOffsets[index + 1] - 1 else spokenText.length
        return (end - start).coerceAtLeast(0)
    }

    /** Rebuilds the run with the text that will actually be spoken. */
    fun withSpokenText(transform: (String) -> String): ParagraphRun {
        val spoken = sentences.map { transform(it.text) }
        val builder = StringBuilder()
        val spokenOffsets = IntArray(spoken.size)
        for ((i, part) in spoken.withIndex()) {
            if (i > 0) builder.append(' ')
            spokenOffsets[i] = builder.length
            builder.append(part)
        }
        return ParagraphRun(sentences, text, offsets, builder.toString(), spokenOffsets)
    }

    companion object {
        fun of(sentences: List<Sentence>): ParagraphRun {
            require(sentences.isNotEmpty()) { "a run needs at least one sentence" }
            val builder = StringBuilder()
            val offsets = IntArray(sentences.size)
            for ((i, sentence) in sentences.withIndex()) {
                if (i > 0) builder.append(' ')
                offsets[i] = builder.length
                builder.append(sentence.text)
            }
            return ParagraphRun(sentences, builder.toString(), offsets)
        }
    }
}
