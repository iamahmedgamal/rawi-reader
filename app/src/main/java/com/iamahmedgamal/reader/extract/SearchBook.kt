package com.iamahmedgamal.reader.extract

/**
 * Search inside one book.
 *
 * The match is on what the reader means, not on how the file spells it: a word with its harakat, or with
 * an alef written as أ or إ or آ, is the same word, and a reader who types «مدينه» expects to find «مدينة».
 * That is a fold, not a stemmer - it never shortens a word, so a two-letter query cannot match the middle
 * of an unrelated one.
 *
 * The result is a chapter and a sentence, because that is the pair the reader can be moved to: the reader
 * already restores a sentence inside a chapter, and a hit that only knows a character offset would land
 * the voice in the wrong place after a re-chapter.
 */
object SearchBook {

    /** Where a match is: which chapter, which sentence in it, and the sentence as it reads. */
    data class Hit(val chapter: Int, val sentence: Int, val text: String)

    /** One letter is not a search: it would match half the book and cost a scroll to learn nothing. */
    const val MIN_QUERY = 2

    fun find(chapters: List<String>, query: String, limit: Int = 60): List<Hit> {
        val q = fold(query)
        if (q.length < MIN_QUERY) return emptyList()
        val out = ArrayList<Hit>()
        for ((ci, chapter) in chapters.withIndex()) {
            for ((si, sentence) in Text.sentences(chapter).withIndex()) {
                if (fold(sentence).contains(q)) {
                    out.add(Hit(ci, si, sentence.trim()))
                    if (out.size >= limit) return out
                }
            }
        }
        return out
    }

    /**
     * The same word, written plainly: harakat, shadda, sukun, tatweel and the Quranic small marks dropped,
     * the alef forms and the two dots of ي and ة folded, and runs of space made single.
     */
    fun fold(s: String): String {
        val sb = StringBuilder(s.length)
        for (raw in s) {
            val c = when (raw) {
                'أ', 'إ', 'آ', 'ٱ', 'ٲ', 'ٳ' -> 'ا'
                'ة' -> 'ه'
                'ى', 'ئ', 'ے' -> 'ي'
                'ؤ' -> 'و'
                'ک' -> 'ك'
                else -> raw
            }
            if (c == '\u0640') continue
            if (c in '\u0610'..'\u061A' || c in '\u064B'..'\u065F' || c == '\u0670' ||
                c in '\u06D6'..'\u06ED'
            ) continue
            if (c.isWhitespace()) {
                if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                continue
            }
            sb.append(c.lowercaseChar())
        }
        return sb.toString().trim()
    }
}
