package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.PageAlign

/**
 * Turns "where is the voice right now" into "which words on this page to paint".
 *
 * Two sources feed it: word timings from the cached online audio (milliseconds), and the engine's
 * character-range callback from system TTS (a character offset into the spoken sentence). Both end up
 * as a word index, and the index is matched to the page's OCR boxes. Pure, so all of it is tested
 * without a device.
 *
 * When there is no word position, or the word is not found on the page, it falls back to the whole
 * sentence: a highlight that is slightly coarse is better than a wrong one.
 */
object WordHighlight {

    /** Index of the spoken word containing [charOffset], or -1 before the first word. */
    fun indexAt(spoken: String, charOffset: Int): Int {
        if (spoken.isEmpty()) return -1
        val at = charOffset.coerceIn(0, spoken.length)
        var idx = -1
        var inWord = false
        for (i in 0 until at) {
            val letter = spoken[i].isLetterOrDigit()
            if (letter && !inWord) idx++
            inWord = letter
        }
        // a word that starts exactly at the offset belongs to the offset
        if (at < spoken.length && spoken[at].isLetterOrDigit() && (at == 0 || !spoken[at - 1].isLetterOrDigit())) idx++
        return if (idx < 0) -1 else idx
    }

    /** Word index for a playback position in milliseconds, from stored timings; -1 when unknown. */
    fun indexAtMs(timings: List<WordTimings.Word>?, elapsedMs: Int): Int =
        if (timings.isNullOrEmpty()) -1 else WordTimings.indexAt(timings, elapsedMs)

    /** The boxes to paint: the current word when it can be found, otherwise the whole sentence. */
    fun pick(sentence: String, pageWords: List<PageAlign.Word>, wordIndex: Int): List<PageAlign.Word> {
        if (pageWords.isEmpty()) return emptyList()
        if (wordIndex >= 0) {
            val at = PageAlign.boxForWord(sentence, wordIndex, pageWords)
            if (at != null) return listOf(pageWords[at])
        }
        return PageAlign.boxesForSentence(sentence, pageWords).map { pageWords[it] }
    }
}
