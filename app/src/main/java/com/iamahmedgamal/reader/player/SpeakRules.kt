package com.iamahmedgamal.reader.player

/**
 * The playback service's decisions, pulled out so they can be tested without a phone: what to speak
 * next, whether a finished utterance still counts, where a pause resumes inside a sentence, and where
 * the headset's next/previous buttons go. The service keeps the side effects; these functions keep the
 * rules. Pure by construction.
 */
sealed interface SpeakStep {
    data class Sentence(val index: Int) : SpeakStep
    object ChapterEnd : SpeakStep
}

/** Where a next/previous jump lands. [Chapter] always starts at its first sentence. */
sealed interface BlockStep {
    data class Sentence(val index: Int) : BlockStep
    data class Chapter(val index: Int) : BlockStep
    object Stay : BlockStep
}

object SpeakRules {
    /** Which sentence to speak, or that this chapter is finished. */
    fun step(sentenceIndex: Int, sentenceCount: Int): SpeakStep =
        if (sentenceIndex in 0 until sentenceCount) SpeakStep.Sentence(sentenceIndex) else SpeakStep.ChapterEnd

    /** What follows a finished utterance, given the index that just finished. */
    fun afterDone(finishedIndex: Int, sentenceCount: Int): SpeakStep =
        step(finishedIndex + 1, sentenceCount)

    /**
     * Whether a "done" callback belongs to the run that is playing now. A callback from a previous
     * generation arrives after a seek, a rate change or a chapter jump, and acting on it moves the
     * position to the wrong sentence.
     */
    fun acceptDone(generation: Int, currentGeneration: Int, playing: Boolean): Boolean =
        playing && generation == currentGeneration

    /**
     * Character offset to start from when a paused sentence resumes. Only a pause inside the sentence
     * being spoken now keeps its word; anything else starts at the beginning.
     */
    fun resumeOffset(text: String, sameSentence: Boolean, lastChar: Int, elapsedMs: Long = 0L, rate: Float = 1f): Int =
        when {
            !sameSentence -> 0
            lastChar > 0 -> Resume.startOf(text, lastChar)
            // no position was ever reported for this utterance: estimate rather than start the sentence over
            elapsedMs > 0L -> Resume.startOf(text, Resume.estimateOffset(text, elapsedMs, rate))
            else -> 0
        }

    fun nextBlock(sentenceIndex: Int, sentenceCount: Int, chapterIndex: Int, chapterCount: Int): BlockStep = when {
        sentenceIndex + 1 < sentenceCount -> BlockStep.Sentence(sentenceIndex + 1)
        chapterIndex + 1 < chapterCount -> BlockStep.Chapter(chapterIndex + 1)
        else -> BlockStep.Stay
    }

    fun prevBlock(sentenceIndex: Int, chapterIndex: Int): BlockStep = when {
        sentenceIndex > 0 -> BlockStep.Sentence(sentenceIndex - 1)
        chapterIndex > 0 -> BlockStep.Chapter(chapterIndex - 1)
        else -> BlockStep.Stay
    }

    /** What the end of a chapter means for playback. */
    enum class ChapterEnd { ADVANCE_PLAY, ADVANCE_PAUSE, WAIT_FOR_OCR, OCR_STOPPED, FINISH }

    /**
     * The decision at the end of a chapter, which used to be three branches inside the service.
     *
     * The last chapter ending is the book ending: it must never rewind to the start, because that erases the
     * place he got to, and it must say something rather than silently stopping. A chapter in the middle
     * advances, and whether it keeps playing is the sleep timer's answer, not the reader's guess.
     */
    fun chapterEnd(hasNext: Boolean, stopBeforeNext: Boolean, pendingOcr: Boolean = false, ocrStopped: Boolean = false): ChapterEnd = when {
        hasNext && stopBeforeNext -> ChapterEnd.ADVANCE_PAUSE
        hasNext -> ChapterEnd.ADVANCE_PLAY
        ocrStopped -> ChapterEnd.OCR_STOPPED
        pendingOcr -> ChapterEnd.WAIT_FOR_OCR
        else -> ChapterEnd.FINISH
    }

    /** A callback from a previous player or render must never move or play the current book. */
    fun acceptsClip(generation: Int, currentGeneration: Int, sentence: Int, currentSentence: Int, playing: Boolean): Boolean =
        playing && generation == currentGeneration && sentence == currentSentence
}
