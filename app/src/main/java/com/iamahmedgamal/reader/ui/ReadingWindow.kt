package com.iamahmedgamal.reader.ui

/**
 * What the reading screen shows around the sentence being read.
 *
 * The old screen centred one sentence in the middle of the page, which read like a teleprompter and lost
 * the thread of the paragraph. The column keeps the sentence in the top third with the two sentences before
 * it dimmed above, so the eye has somewhere to rest and the paragraph has a shape. This is the arithmetic
 * of that window, kept apart from the drawing so it can be tested.
 */
object ReadingWindow {
    /** How many sentences are shown above the current one. */
    const val ABOVE = 2

    /**
     * The sentences above [index], oldest first, at most [ABOVE] of them. A sentence that is not in the
     * list (the engine re-split the text, the chapter just changed) gives an empty window rather than a
     * wrong one: showing the wrong paragraph above the voice is worse than showing nothing.
     */
    fun previous(sentences: List<String>, index: Int): List<String> {
        if (index <= 0 || index > sentences.size) return emptyList()
        val from = (index - ABOVE).coerceAtLeast(0)
        return sentences.subList(from, index).toList()
    }

    /** Where [sentence] sits in the list, or -1 when it is not there. */
    private val WHITESPACE = Regex("\\s+")

    fun indexOf(sentences: List<String>, sentence: String): Int {
        if (sentence.isBlank()) return -1
        val exact = sentences.indexOf(sentence)
        if (exact >= 0) return exact
        // the reading service collapses whitespace before speaking, so an exact match can miss: compare
        // with runs of whitespace squeezed to one space on both sides
        val squeezed = sentence.trim().replace(WHITESPACE, " ")
        return sentences.indexOfFirst { it.trim().replace(WHITESPACE, " ") == squeezed }
    }
}
