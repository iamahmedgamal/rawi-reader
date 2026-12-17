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
    val spokenOffsets: IntArray = offsets,
    /** Display offset the first sentence starts at; non-zero only when resuming mid-sentence. */
    val firstSentenceCharStart: Int = 0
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
        val base = if (sentenceIndex == 0) firstSentenceCharStart else 0
        val spokenStart = spokenOffsets[sentenceIndex]
        val spokenLength = spokenSentenceLength(sentenceIndex)
        val displayLength = (sentences[sentenceIndex].text.length - base).coerceAtLeast(0)
        if (spokenLength <= 0 || displayLength <= 0) return 0
        val within = (charOffset - spokenStart).coerceIn(0, spokenLength)
        val mapped = (within.toLong() * displayLength / spokenLength).toInt()
        return (mapped + base).coerceIn(0, displayLength)
    }

    private fun spokenSentenceLength(index: Int): Int {
        val start = spokenOffsets[index]
        val end = if (index + 1 < spokenOffsets.size) spokenOffsets[index + 1] - 1 else spokenText.length
        return (end - start).coerceAtLeast(0)
    }

    /**
     * The same run, resumed [charOffset] characters into its first sentence — a book reopened in
     * the middle of a sentence continues from there instead of re-reading the sentence alone and
     * losing the paragraph's intonation.
     */
    fun startingAt(charOffset: Int): ParagraphRun {
        if (charOffset <= 0 || sentences.isEmpty()) return this
        val first = sentences.first()
        if (charOffset >= first.text.length) return this
        val spokenStart = spokenOffsets[0]
        val spokenLength = spokenSentenceLength(0)
        if (spokenLength <= 0) return this
        val spokenFrom = (charOffset.toLong() * spokenLength / first.text.length).toInt()
            .coerceIn(0, spokenLength - 1)
        val trimmed = spokenText.substring(spokenStart + spokenFrom, spokenStart + spokenLength)
        val builder = StringBuilder(trimmed)
        val newOffsets = IntArray(spokenOffsets.size)
        newOffsets[0] = 0
        for (i in 1 until spokenOffsets.size) {
            builder.append(' ')
            newOffsets[i] = builder.length
            builder.append(
                spokenText.substring(spokenOffsets[i], spokenOffsets[i] + spokenSentenceLength(i))
            )
        }
        return ParagraphRun(sentences, text, offsets, builder.toString(), newOffsets, charOffset)
    }

    /** Rebuilds the run with the text that will actually be spoken. */
    fun withSpokenText(transform: (String) -> String): ParagraphRun =
        withSpokenTextBy { _, text -> transform(text) }

    /** Same, but the transform also sees the sentence (its dialect decides what is marked). */
    fun withSpokenTextBy(transform: (Sentence, String) -> String): ParagraphRun {
        val spoken = sentences.map { transform(it, it.text) }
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
        /**
         * Whether [other] can join a run that starts at [first]. One run is one request in one
         * voice, so it holds only sentences of the same paragraph, language and dialect — an
         * English sentence inside an Arabic paragraph must not be read with the Arabic voice.
         */
        fun compatible(first: Sentence, other: Sentence): Boolean =
            other.paragraphIndex == first.paragraphIndex &&
                other.language == first.language &&
                other.dialect == first.dialect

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
