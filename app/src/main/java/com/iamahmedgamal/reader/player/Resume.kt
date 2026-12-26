package com.iamahmedgamal.reader.player

/**
 * Where to start speaking when a paused sentence is resumed. Pause must not throw away the part of the
 * sentence that has already been read, and it must not start in the middle of a word either: the offset
 * the engine last reported is cut back to the beginning of the word it fell in, so that word is repeated
 * and nothing is skipped. Pure, so the arithmetic is testable without a phone.
 */
object Resume {
    /**
     * Some engines never report a character position, so after a speed change there is no offset to resume
     * from and the reading used to start the sentence again. This is the honest fallback: how far into the
     * sentence the voice probably is, from how long it has been speaking and how fast it speaks. It
     * under-estimates on purpose, because repeating a word is a small annoyance and skipping one is a
     * mistake. Pure, and the constant is a documented estimate, not a measurement of his phone.
     */
    fun estimateOffset(spoken: String, elapsedMs: Long, rate: Float, charsPerSecond: Float = 13f): Int {
        if (spoken.isEmpty() || elapsedMs <= 0L) return 0
        val perSecond = charsPerSecond * rate.coerceIn(0.5f, 2.5f) * 0.8f
        val chars = (elapsedMs / 1000.0 * perSecond).toInt()
        return chars.coerceIn(0, (spoken.length * 9 / 10))
    }

    /**
     * How long the current utterance has actually been speaking, for the estimate above. Wall-clock time
     * since it started is not that number: a sentence paused for an hour reports an hour of speech, and the
     * estimate then jumps to the end of the sentence and reads only its last words. Time counts only while
     * the voice runs, so the elapsed amount is folded in when playback is interrupted and the running part
     * is added while it plays. Pure, so the arithmetic is testable without a phone.
     */
    fun speakingMs(accumulated: Long, startedAt: Long, now: Long): Long =
        if (startedAt <= 0L || now <= startedAt) accumulated else accumulated + (now - startedAt)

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

    /**
     * Which chapter to be on after the chapter list is replaced. A scanned book starts as placeholder
     * blocks of 8 pages; the first OCR batch clears them and appends the real chapters, so the list gets
     * much shorter under a chapter he picked ahead of the reader. Keeping the raw index would index past
     * the end and kill the service, so the index is mapped by page instead: the last new chapter that
     * starts at or before the page he was on. Falls back to the first chapter when no chapter has
     * reached that page yet.
     */
    fun chapterAfterOcr(current: Int, oldStarts: List<Int>, newStarts: List<Int>): Int {
        if (newStarts.isEmpty()) return 0
        val page = oldStarts.getOrNull(current)?.takeIf { it > 0 }
        // An in-range index is not proof of the same chapter: newly recognised headings can
        // split or merge earlier sections. When both lists locate physical pages, follow the page.
        if (page != null && newStarts.any { it > 0 }) {
            if (newStarts.getOrNull(current) == page) return current
            return chapterAtPage(page.toLong(), newStarts)
        }
        return current.takeIf { it in newStarts.indices } ?: 0
    }

    /** Unknown page starts (0) cannot identify a physical chapter. */
    fun chapterAtPage(page: Long, newStarts: List<Int>): Int =
        newStarts.indexOfLast { it > 0 && it.toLong() <= page }.coerceAtLeast(0)

    /** Legacy OCR placeholders start at page 1; use Long arithmetic, never allocate a list from a saved index. */
    fun placeholderPage(chapter: Int, pagesPerChapter: Int): Long =
        1L + chapter.coerceAtLeast(0).toLong() * pagesPerChapter.coerceAtLeast(1).toLong()
}
