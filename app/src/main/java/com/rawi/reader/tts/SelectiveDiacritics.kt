package com.rawi.reader.tts

/**
 * Diacritics for the few words whose reading changes their meaning — and nothing else.
 *
 * The listener's complaint is not that the letters are wrong; it is that a word is read as its
 * twin. "كأن" is read as "كان", "إنّ" as "أن", "من الذي" as "من المدينة". This marks exactly those
 * words in the spoken copy, in MSA sentences only (dialogue carries its own pronunciation), and
 * leaves everything it is not sure about untouched: a wrong diacritic is worse than none.
 *
 * The displayed text is never modified. The author's own diacritics are never rewritten — a word
 * that already carries any diacritic is left alone.
 */
object SelectiveDiacritics {

    /**
     * The whole table. Every entry was checked by hand against how the word is used in a sentence;
     * anything ambiguous was dropped rather than guessed.
     */
    private val table: List<Pair<String, String>> = listOf(
        // "كأن" (as if) versus "كان" (was): the shadda on the noon is what carries it.
        "كأن" to "كأنَّ",
        // "لعلّ" (perhaps) versus "لعل".
        "لعل" to "لعلَّ",
        // Dropped from the table, on purpose: "إن"/"إنّ" and "أن"/"أنّ" cannot be told apart
        // without the meaning of the sentence, and the already-marked shapes carry their own
        // diacritics, which this never rewrites.
        "و" to "و"
    )

    private val diacritic = Regex("[\\u064B-\\u0652\\u0670]")

    /** True when the word already carries any diacritic of its own. */
    fun hasDiacritics(word: String): Boolean = diacritic.containsMatchIn(word)

    /**
     * @param spoken one sentence of the spoken copy
     * @param egyptian true for Egyptian dialogue, which is left as it is
     */
    fun apply(spoken: String, egyptian: Boolean): String {
        if (egyptian) return spoken
        var out = spoken
        for ((plain, marked) in table) {
            out = replaceWord(out, plain, marked)
        }
        return out
    }

    /** Whole-word replacement only: "كأنها" must not become "كأنَّها" by accident. */
    private fun replaceWord(text: String, plain: String, marked: String): String {
        val out = StringBuilder(text.length + 8)
        var i = 0
        while (i < text.length) {
            val at = text.indexOf(plain, i)
            if (at < 0) {
                out.append(text, i, text.length)
                break
            }
            out.append(text, i, at)
            val before = text.getOrNull(at - 1)
            val after = text.getOrNull(at + plain.length)
            val startsWord = before == null || !before.isLetter()
            // A diacritic already sitting on the word counts as "this word is already marked".
            val endsWord = after == null || !after.isLetter()
            val alreadyMarked = after != null && diacritic.matches(after.toString())
            // Never touch a word that already has diacritics, and never touch part of a longer word.
            if (startsWord && endsWord && !alreadyMarked && !hasDiacritics(plain)) {
                out.append(marked)
            } else {
                out.append(plain)
            }
            i = at + plain.length
        }
        return out.toString()
    }

    /** How many words this table can mark, for reporting. */
    fun tableSize(): Int = table.count { it.first != it.second }
}
