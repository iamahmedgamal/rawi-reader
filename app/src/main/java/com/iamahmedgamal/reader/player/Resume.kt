package com.iamahmedgamal.reader.player

/**
 * Where to start speaking when a paused sentence is resumed. Pause must not throw away the part of the
 * sentence that has already been read, and it must not start in the middle of a word either: the offset
 * the engine last reported is cut back to the beginning of the word it fell in, so that word is repeated
 * and nothing is skipped. Pure, so the arithmetic is testable without a phone.
 */
object Resume {
    /**
     * Index in [spoken] to start from for a pause that happened at [charOffset]. 0 means "read the whole
     * sentence": no offset, an offset at or past the end, or an offset that would leave nothing to read.
     */
    fun startOf(spoken: String, charOffset: Int): Int {
        if (charOffset <= 0 || charOffset >= spoken.length) return 0
        var i = charOffset
        // the offset is "characters already read": inside a word, back up to that word's first letter so
        // it is repeated rather than half-skipped; between words, simply move on to the next one
        if (!spoken[i].isWhitespace() && !spoken[i - 1].isWhitespace()) {
            while (i > 0 && !spoken[i - 1].isWhitespace()) i--
        }
        while (i < spoken.length && spoken[i].isWhitespace()) i++
        return if (i >= spoken.length) 0 else i
    }
}

/**
 * A chapter that was still being OCR'd can gain all of its text while the service is playing. When that
 * text arrives the chapter is reloaded, and the sentence being read has to survive the reload: the old
 * code reloaded at sentence 0, which threw the listener back to the start of the chapter. The index is
 * clamped because the OCR text can split into a different number of sentences than the empty chapter had.
 */
object Reload {
    fun sentenceAfterOcr(current: Int, newCount: Int): Int =
        if (newCount <= 0) 0 else current.coerceIn(0, newCount - 1)
}
