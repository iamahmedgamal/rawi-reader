package com.iamahmedgamal.reader.voice

/**
 * Where the stress falls in a spoken Arabic word.
 *
 * The rule here was fitted on a host, not taken from a grammar. Two passages of ordinary prose
 * (Kalila wa-Dimna, 62 sentences) were diacritized, phonemized by [ArabicG2P], syllabified exactly
 * the way this file does it, and the position of the reference stress was counted back from the
 * end of each word. 558 words survived the alignment check - the two phoneme strings had to agree
 * on the consonants, and the reference could not point past the end of our word. On those it
 * agrees with the reference on 96.4% of words, and on sentences held out of the fit 95.9% and
 * 96.7%. `tests/StressCheck.kt` replays the same words from `tests/fixtures/stress-words.txt`.
 *
 * What it found is the three lines in [fromEnd], not the textbook rule: the reference stresses
 * the antepenult wherever it can, takes the penult in heavy-heavy-light three-syllable words
 * where the textbook takes the antepenult, and puts secondary stress on a final light syllable,
 * which this file does not write at all.
 *
 * Nothing here is derived from the reference's code; the reference was used as a measuring
 * instrument and the arithmetic is ours.
 */
object ArabicStress {

    /** IPA primary stress. */
    const val MARK = "\u02C8"

    private const val LONG = '\u02D0'

    /** The short vowels [ArabicG2P] writes. */
    private const val SHORT = "aiu"

    /**
     * Three-syllable shapes the fit puts the stress on the penult instead of the antepenult.
     * Heavy-heavy-light is the common one; the other two are the same shape with a superheavy
     * syllable, and they were rare enough in the corpus to come out of the fit rather than out
     * of a rule.
     */
    private val PENULT_SHAPES = setOf("HHL", "HSL", "SHL")

    /** [word] with a stress mark before the syllable the rule picks, or [word] unchanged. */
    fun apply(word: String): String {
        if (word.isEmpty() || word.contains(MARK)) return word

        // the emphatic dot is a mark on the vowel, not a syllable of its own, so the analysis
        // runs on the string without it and remembers where each remaining char came from
        val at = IntArray(word.length)
        val clean = StringBuilder(word.length)
        for (i in word.indices) {
            if (word[i] != '.') {
                at[clean.length] = i
                clean.append(word[i])
            }
        }
        val c = clean.toString()
        val vowels = nuclei(c)
        if (vowels.isEmpty()) return word

        val bounds = bounds(c, vowels)
        val shape = StringBuilder(bounds.size)
        for (b in bounds) shape.append(weight(c.substring(b.first, b.last + 1)))

        val stressed = bounds.size - fromEnd(bounds.size, shape.toString())
        val cut = at[bounds[maxOf(stressed, 0)].first]
        return word.substring(0, cut) + MARK + word.substring(cut)
    }

    /** Stress counted back from the end: 1 is the last syllable, 2 the penult. */
    fun fromEnd(syllables: Int, shape: String): Int = when {
        syllables <= 2 -> maxOf(syllables, 1)
        syllables == 3 && shape in PENULT_SHAPES -> 2
        else -> 3
    }

    /** Start of each syllable in [s]: a single consonant goes with the next syllable, more with this one. */
    fun bounds(s: String, vowels: List<Int>): List<IntRange> {
        if (vowels.size == 1) return listOf(0 until s.length)
        val cuts = ArrayList<Int>(vowels.size)
        for (k in 0 until vowels.size - 1) {
            val a = vowels[k]
            val b = vowels[k + 1]
            cuts.add(if (b - a - 1 <= 1) a + 1 else b - 1)
        }
        val edges = listOf(0) + cuts + listOf(s.length)
        return (0 until edges.size - 1).map { edges[it] until edges[it + 1] }
    }

    /** L light, H heavy (long vowel or closed), S superheavy (long and closed). */
    fun weight(syllable: String): Char {
        val long = syllable.contains(LONG) || syllable.contains("aj") || syllable.contains("aw")
        val closed = syllable.isNotEmpty() && syllable.last() !in SHORT && syllable.last() != LONG
        return when {
            long && closed -> 'S'
            long || closed -> 'H'
            else -> 'L'
        }
    }

    /** Index of the first vowel of each syllable: a long vowel or a diphthong counts once. */
    fun nuclei(s: String): List<Int> {
        val out = ArrayList<Int>(4)
        var i = 0
        while (i < s.length) {
            if (s[i] in SHORT) {
                when {
                    i + 1 < s.length && s[i + 1] == LONG -> { out.add(i); i += 2 }
                    s[i] == 'a' && i + 1 < s.length && (s[i + 1] == 'j' || s[i + 1] == 'w') -> { out.add(i); i += 2 }
                    else -> { out.add(i); i++ }
                }
            } else i++
        }
        return out
    }
}
