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

    /**
     * The engine counts words in the text we handed it, and that is not always the text on the page:
     * numbers become words and replacements rewrite phrases before speaking. When the two do not have the
     * same number of words, word N of the voice is not word N of the page, and painting it would put the
     * marker on the wrong word. Say so, and let the caller fall back to the whole sentence.
     */
    fun alignsWithPage(spoken: String, sentence: String): Boolean = words(spoken) == words(sentence)

    /** Runs of letters or digits, which is what a voice counts as a word. */
    fun words(text: String): Int {
        var n = 0
        var inWord = false
        for (c in text) {
            val letter = c.isLetterOrDigit()
            if (letter && !inWord) n++
            inWord = letter
        }
        return n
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
            // The marker never disappears mid-sentence. Where the voice has a word the page has no box
            // for - a word OCR lost - the nearest earlier box is held and the reading carries on. This
            // is a decision Ahmed sees on the page, so it is written here and in the design note.
            val held = hold(sentence, pageWords, wordIndex)
            if (held != null) return listOf(pageWords[held])
        }
        return PageAlign.boxesForSentence(sentence, pageWords).map { pageWords[it] }
    }

    /**
     * The page to show and the boxes to paint on it. Usually the page the chapter progress maps to;
     * but a sentence carried over a chapter boundary starts on the last page of the chapter before,
     * and there its words are. So when nothing on [page] matches, the page before it is tried, and
     * the view shows that page instead of painting nothing. Measured on the degraded sample book:
     * the carried sentence is the one sentence the plain mapping cannot highlight.
     */
    fun locate(sentence: String, wordIndex: Int, page: Int, load: (Int) -> List<PageAlign.Word>): Pair<Int, List<PageAlign.Word>> {
        val here = pick(sentence, load(page), wordIndex)
        if (here.isNotEmpty() || page <= 1) return page to here
        val prev = page - 1
        val there = pick(sentence, load(prev), wordIndex)
        return if (there.isNotEmpty()) prev to there else page to here
    }

    /** The box to hold when the spoken word has none of its own: the nearest earlier word, then the next. */
    fun hold(sentence: String, pageWords: List<PageAlign.Word>, wordIndex: Int): Int? {
        var i = wordIndex - 1
        while (i >= 0) { PageAlign.boxForWord(sentence, i, pageWords)?.let { return it }; i-- }
        var j = wordIndex + 1
        while (j <= wordIndex + 40) { PageAlign.boxForWord(sentence, j, pageWords)?.let { return it }; j++ }
        return null
    }
}
