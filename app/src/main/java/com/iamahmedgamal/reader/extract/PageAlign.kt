package com.iamahmedgamal.reader.extract

/**
 * Maps the sentence being read to the OCR word boxes of the page it is printed on, so the page view
 * can highlight it. Pure: OCR produces [Word]s with pixel boxes, the view scales them.
 *
 * Comparison ignores what OCR is unreliable about: harakat, tatweel, alef/ya/taa variants and
 * punctuation. Words are matched in order, so a repeated word cannot jump the highlight backwards.
 */
object PageAlign {

    data class Word(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int, val conf: Float = 0f)

    private val diacritics = Regex("[\\u0640\\u064B-\\u0652\\u0670]")

    /** Comparison form: no harakat/tatweel, alef/ya/taa normalized, letters only. */
    fun norm(s: String): String =
        diacritics.replace(s, "")
            .replace('\u0623', '\u0627').replace('\u0625', '\u0627').replace('\u0622', '\u0627')
            .replace('\u0649', '\u064A').replace('\u0629', '\u0647')
            .filter { it.isLetterOrDigit() }

    /** Words of a sentence, in order, in comparison form. Diacritics are stripped before splitting,
     *  otherwise a mark between two letters would read as a word break. */
    fun tokens(sentence: String): List<String> =
        diacritics.replace(sentence, "").split(Regex("[^\\p{L}\\p{N}]+")).map { norm(it) }.filter { it.isNotEmpty() }

    /**
     * Box index for the [wordIndex]-th word of [sentence], searching forward from [from] so a repeated
     * word cannot jump the highlight backwards. Null when that word is not on this page, which the view
     * treats as "keep the sentence highlight" rather than guessing a box.
     */
    fun boxForWord(sentence: String, wordIndex: Int, words: List<Word>, from: Int = 0): Int? {
        val toks = tokens(sentence)
        if (wordIndex < 0 || wordIndex >= toks.size || words.isEmpty()) return null
        val target = toks[wordIndex]
        var i = from.coerceIn(0, words.size)
        while (i < words.size) {
            if (norm(words[i].text) == target) return i
            i++
        }
        return null
    }

    /**
     * Indices into [words] that spell [sentence], in reading order. Empty when nothing matches, which
     * the view treats as "no highlight on this page" rather than guessing.
     */
    fun boxesForSentence(sentence: String, words: List<Word>): List<Int> {
        val toks = tokens(sentence)
        if (toks.isEmpty() || words.isEmpty()) return emptyList()
        val out = ArrayList<Int>()
        var ti = 0
        for (i in words.indices) {
            if (ti >= toks.size) break
            val w = norm(words[i].text)
            if (w.isEmpty()) continue
            if (w == toks[ti]) {
                out.add(i)
                ti++
            }
        }
        // A partial match is still useful (OCR drops words), but one stray word is not a highlight
        return if (out.size >= maxOf(1, toks.size / 3)) out else emptyList()
    }
}
