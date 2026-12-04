package com.iamahmedgamal.reader.extract

/**
 * Reading-time estimates before any audio exists: an accurate progress bar and "time left" from the
 * moment a book opens. Own implementation of Text Reader's precomputed ms-per-sentence.
 * Word rates are the engine measurements (2026-12-04): Arabic ~116 wpm, English ~187 wpm at 1.0x;
 * the user's speed scales them. Estimates include the pacing pauses, so long books stay honest.
 */
object ReadingEstimate {
    const val AR_WPM = 116.0
    const val LATIN_WPM = 187.0
    private const val AR_CHARS_PER_WORD = 5.5   // ~4.5 letters + space
    private const val LATIN_CHARS_PER_WORD = 6.0

    /** Estimated speaking time for one sentence at user speed [rate] (1.0 = normal), pauses included. */
    fun sentenceMs(sentence: String, rate: Float = 1f, pauseMs: Int = 300): Long {
        val lang = LangSplit.dominant(sentence)
        val (wpm, cpw) = when (lang) {
            LangSplit.Lang.AR -> AR_WPM to AR_CHARS_PER_WORD
            LangSplit.Lang.LATIN -> LATIN_WPM to LATIN_CHARS_PER_WORD
            LangSplit.Lang.OTHER -> AR_WPM to AR_CHARS_PER_WORD
        }
        val words = (sentence.count { !it.isWhitespace() } / cpw).coerceAtLeast(1.0)
        val speakMs = words / (wpm * rate.coerceIn(0.5f, 2.5f)) * 60_000.0
        return (speakMs + pauseMs).toLong()
    }

    /** Whole chapter/book: sum over sentences. [pauses] per sentence, default flat 300 ms. */
    fun totalMs(sentences: List<String>, rate: Float = 1f, pauseMs: Int = 300): Long =
        sentences.sumOf { sentenceMs(it, rate, pauseMs) }

    /** Milliseconds remaining from sentence [fromIndex], for the time-left display. */
    fun remainingMs(sentences: List<String>, fromIndex: Int, rate: Float = 1f, pauseMs: Int = 300): Long =
        totalMs(sentences.drop(fromIndex.coerceIn(0, sentences.size)), rate, pauseMs)

    /** "3:12" style clock for the UI, no Android needed. */
    fun clock(ms: Long): String {
        val s = ms / 1000
        return "${s / 60}:${"%02d".format(s % 60)}"
    }
}
