/*
 * ArabicG2P - clean-room Arabic grapheme-to-phoneme for Rawi.
 * Copyright 2026 Ahmed Gamal. Licensed under the Apache License, Version 2.0.
 *
 * Emits IPA in the symbol inventory that the Piper Arabic voice models were
 * trained on (espeak-ng "ar" output), so it can replace the GPL-3.0 espeak-ng
 * phonemizer without changing the model's input alphabet.
 *
 * Clean-room: written from Arabic phonology plus observed output samples.
 * No espeak-ng source was copied or linked.
 *
 * Quirks reproduced on purpose. The voice model was trained on espeak-ng "ar" output, so
 * matching that output scores better audio than emitting textbook Arabic. Each item below is
 * behaviour observed from the oracle and re-expressed in our own code; no espeak-ng source,
 * table or data file was copied, and espeak-ng is never linked or shipped.
 *  - ص and ط carry a dental diacritic (s\u032A, t\u032A), and خ is \u03C7, غ is \u0263.
 *  - ظ maps to \u00F0: the oracle drops its emphasis entirely.
 *  - An emphatic (ص ض ط ظ) followed by a short vowel emits a "." syllable dot, even mid-word.
 *    Removing those dots costs about 7 points of ASR match through the model, so they stay.
 *  - Gemination is C\u02D0 for b t d d\u0292 q k s\u032A t\u032A and CC for the rest, as the oracle does.
 *  - The article is "al-" when the lam carries sukun and "\u0294al-" when it carries no mark.
 *  - \u0648 and \u064A after a fatha are glides (aj, aw), not long vowels.
 *  - A word-final bare \u0629 takes its form from what follows it: the construct t (\u0645\u0643\u062A\u0628\u0629 \u0627\u0644\u0628\u0646\u0627\u062A
 *    is "maktabat al-bana\u02D0t") when a word continues, and the waqf form -ah (\u0627\u0644\u0645\u0643\u062A\u0628\u0629. is "almaktabah")
 *    at a sentence end, an utterance end or a pause, because in a pause the letter is read as
 *    ha. The oracle emits the t everywhere and never the waqf form; a reader does both, so this
 *    is a deliberate divergence.
 *
 * Waqf beyond the ta marbuta: at a sentence end, a clause end or any pause the last short vowel
 * or tanwin of the last word is not pronounced, so the reading stops on a consonant
 * (\u0645\u0641\u062A\u0648\u062D\u064C is "maftu\u02D0\u0127" at a stop, "maftu\u02D0\u0127un" inside a phrase).
 *
 * Three rules where we deliberately part company with the oracle, because it is wrong there:
 *  - the article's carrier alef is silent after a prefixed preposition, so \u0628\u0650\u0627\u0644\u0644\u0647 is "billahi",
 *    not the oracle's "bi\u0294allahi" and not a lengthened "bi\u02D0-";
 *  - a written lam followed by a shadda'd lam is one geminate, not three;
 *  - the same for the article: \u0627\u0644\u0633\u064E\u0651\u0644\u064E\u0627\u0645 is "\u0294assala\u02D0mu", not the oracle's "\u0294asssala\u02D0mu".
 *    A geminate is two letters; the model has seen the correct double in every other
 *    doubled word, so the correct form is not off-distribution.
 * Together they cost 0.02 points of phoneme error and 1.2 points of word-exact match on the
 * ClArTTS sample and nothing measurable on the Tashkeela sample, and they make the voice say
 * the right word.
 */
package com.iamahmedgamal.reader.voice

object ArabicG2P {

    private val CONS = mapOf(
        '\u0628' to "b", '\u062A' to "t", '\u062B' to "θ", '\u062C' to "dʒ",
        '\u062D' to "ħ", '\u062E' to "χ", '\u062F' to "d", '\u0630' to "ð",
        '\u0631' to "r", '\u0632' to "z", '\u0633' to "s", '\u0634' to "ʃ",
        '\u0635' to "s\u032A", '\u0636' to "d\u02E4", '\u0637' to "t\u032A",
        '\u0638' to "ð", '\u0639' to "ʕ", '\u063A' to "ɣ", '\u0641' to "f",
        '\u0642' to "q", '\u0643' to "k", '\u0644' to "l", '\u0645' to "m",
        '\u0646' to "n", '\u0647' to "h", '\u0648' to "w", '\u064A' to "j",
        '\u0621' to "ʔ", '\u0623' to "ʔ", '\u0625' to "ʔ", '\u0624' to "ʔ",
        '\u0626' to "ʔ"
    )

    /** letters that geminate as C\u02D0 rather than CC in the training distribution */
    private val LENGTHEN = setOf("b", "t", "d\u0292", "d", "q", "k", "s\u032A", "t\u032A")

    /** emphatics that the training distribution marks with a following "." */
    private val EMPHATIC = setOf('\u0635', '\u0636', '\u0637', '\u0638')

    /**
     * Lexical exceptions for the divine name. Arabic writes the long a of \u0627\u0644\u0644\u0647 with no
     * letter, so no letter rule can produce it; these forms are the reading, with "%" standing for
     * the case vowel when the text carries one. A closed list of the forms that occur, not a table
     * of some other tool's output.
     */
    private val DIVINE = mapOf(
        "\u0627\u0644\u0644\u0647" to "\u0294alla\u02D0h%",      // \u0627\u0644\u0644\u0647: \u0294alla\u02D0hu / \u0294alla\u02D0hi
        "\u0628\u0627\u0644\u0644\u0647" to "billa\u02D0h%",    // \u0628\u0627\u0644\u0644\u0647
        "\u0644\u0644\u0647" to "lilla\u02D0h%",                  // \u0644\u0644\u0647
        "\u0648\u0627\u0644\u0644\u0647" to "walla\u02D0h%",    // \u0648\u0627\u0644\u0644\u0647
        "\u062a\u0627\u0644\u0644\u0647" to "talla\u02D0h%",    // \u062a\u0627\u0644\u0644\u0647
        "\u0627\u0644\u0644\u0647\u0645" to "\u0294alla\u02D0humma"  // \u0627\u0644\u0644\u0647\u0645
    )

    private val SUN = setOf(
        '\u062A','\u062B','\u062F','\u0630','\u0631','\u0632','\u0633','\u0634',
        '\u0635','\u0636','\u0637','\u0638','\u0644','\u0646'
    )

    private const val FATHA = '\u064E'
    private const val DAMMA = '\u064F'
    private const val KASRA = '\u0650'
    private const val SUKUN = '\u0652'
    private const val SHADDA = '\u0651'
    private const val FATHATAN = '\u064B'
    private const val DAMMATAN = '\u064C'
    private const val KASRATAN = '\u064D'

    private fun isMark(c: Char): Boolean = when (c) {
        FATHA, DAMMA, KASRA, SUKUN, SHADDA, FATHATAN, DAMMATAN, KASRATAN,
        '\u0653','\u0654','\u0655','\u0656','\u0657','\u0658','\u0670',
        '\u06D6','\u06D7','\u06D8','\u06D9','\u06DA','\u06DB','\u06DC','\u06DF',
        '\u06E0','\u06E1','\u06E2','\u06E3','\u06E4','\u06E7','\u06E8','\u06EA',
        '\u06EB','\u06EC','\u06ED','\u0640' -> true
        else -> false
    }

    private class Unit(val letter: Char, val marks: StringBuilder = StringBuilder()) {
        val hasShadda: Boolean get() = marks.contains(SHADDA)
        val noMarks: Boolean get() = marks.isEmpty()
        val hasSukun: Boolean get() = marks.contains(SUKUN)
        fun shortVowel(): String = when {
            marks.contains(FATHATAN) -> "an"
            marks.contains(DAMMATAN) -> "un"
            marks.contains(KASRATAN) -> "in"
            marks.contains(FATHA) -> "a"
            marks.contains(DAMMA) -> "u"
            marks.contains(KASRA) -> "i"
            else -> ""
        }
    }

    private fun normalise(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when (ch) {
                '\uFEFB', '\uFEFC' -> sb.append("\u0644\u0627")
                '\uFEF5', '\uFEF6' -> sb.append("\u0644\u0623")
                '\uFEF7', '\uFEF8' -> sb.append("\u0644\u0625")
                '\uFEF9', '\uFEFA' -> sb.append("\u0644\u0622")
                '\uFE8D', '\uFE8E' -> sb.append('\u0627')
                '\u060C' -> sb.append(',')
                '\u061B' -> sb.append(';')
                '\u061F' -> sb.append('?')
                '\u066B', '\u066C' -> sb.append(' ')
                '\u0660' -> sb.append('0'); '\u0661' -> sb.append('1')
                '\u0662' -> sb.append('2'); '\u0663' -> sb.append('3')
                '\u0664' -> sb.append('4'); '\u0665' -> sb.append('5')
                '\u0666' -> sb.append('6'); '\u0667' -> sb.append('7')
                '\u0668' -> sb.append('8'); '\u0669' -> sb.append('9')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun unitsOf(word: String): MutableList<Unit> {
        val out = ArrayList<Unit>(word.length)
        for (c in word) {
            if (isMark(c)) { if (out.isNotEmpty()) out[out.size - 1].marks.append(c) }
            else out.add(Unit(c))
        }
        return out
    }

    private fun geminate(c: String): String = if (c in LENGTHEN) c + "\u02D0" else c + c

    /** true when the last emitted character is a vowel letter of the IPA output */
    private fun endsWithVowel(sb: StringBuilder): Boolean {
        var k = sb.length - 1
        while (k >= 0 && sb[k] == '.') k--
        return k >= 0 && sb[k] in "aiu"
    }

    /** One word to IPA. */
    fun wordFull(w: String, pauseAfter: Boolean = true): String {
        val u = unitsOf(w)
        if (u.isEmpty()) return ""
        val sb = StringBuilder()
        var i = 0

        // the divine name, whose long a is written with no letter
        val skel = u.joinToString("") { it.letter.toString() }
        val divine = DIVINE[skel]
        if (divine != null) return divine.replace("%", u[u.size - 1].shortVowel())

        // definite article: al- / ʔal-, with sun-letter assimilation
        if (u.size > 2 && u[0].letter == '\u0627' && u[1].letter == '\u0644' && u[0].noMarks) {
            val next = u[2].letter
            sb.append(if (u[1].hasSukun) "al" else "ʔa")
            if (next in SUN) {
                val c = CONS[next] ?: ""
                // the assimilated lam plus the sun letter is a geminate, two letters at most;
                // the oracle adds a third copy when the sun letter carries a shadda
                if (c.isNotEmpty()) sb.append(geminate(c))
                sb.append(u[2].shortVowel())
                if (next in EMPHATIC) sb.append('.')
                i = 3
            } else {
                if (u[1].hasSukun) { /* already emitted al */ } else sb.append('l')
                i = 2
            }
        }

        while (i < u.size) {
            val cur = u[i]
            val nxt = if (i + 1 < u.size) u[i + 1].letter else null
            val L = cur.letter

            if (L == '\u0644' && nxt == '\u0644' && u[i + 1].hasShadda) {
                sb.append(geminate("l")); sb.append(u[i + 1].shortVowel()); i += 2; continue
            }
            // lam assimilating into a following sun letter (li-l-, bi-l-)
            if (L == '\u0644' && !cur.hasShadda && nxt != null && nxt in SUN &&
                i + 1 < u.size && u[i + 1].hasShadda) {
                sb.append(cur.shortVowel())
                val c = CONS[nxt] ?: ""
                if (c.isNotEmpty()) sb.append(geminate(c))
                i += 2; continue
            }

            if (L == '\u0629') {
                if (nxt == null) {
                    // at a pause the ta marbuta is a ha whatever case vowel it carries
                    if (pauseAfter) { if (i == 0 || u[i - 1].shortVowel().isEmpty()) sb.append("ah") else sb.append('h') }
                    else if (!cur.noMarks) { sb.append('t'); sb.append(cur.shortVowel()) }
                    // a reader pauses: pausal -a at a stop, construct -t when a word follows.
                    // The preceding short vowel already supplies the a when there is one.
                    else sb.append('t')
                } else sb.append('t')
                i++; continue
            }
            if (L == '\u0622') { sb.append("ʔa\u02D0"); i++; continue }
            if (L == '\u0627' || L == '\u0649') {
                if (i > 0 && nxt == '\u0644' && u[i - 1].letter in "\u0628\u0644\u0643" &&
                    u[i - 1].shortVowel() == "i") { i++; continue }   // bi-l-, li-l-, ki-l-
                when {
                    i == 0 -> sb.append("a")
                    endsWithVowel(sb) -> sb.append("\u02D0")
                    else -> sb.append("a\u02D0")
                }
                i++; continue
            }
            if ((L == '\u0648' || L == '\u064A') && (cur.noMarks || cur.hasSukun)) {
                val prevVowel = if (i > 0) u[i - 1].shortVowel() else ""
                if (cur.hasSukun && prevVowel == "a") {
                    sb.append(if (L == '\u0648') "u" else "i"); i++; continue
                }
                if (prevVowel == "u" && L == '\u0648') { sb.append("\u02D0"); i++; continue }
                if (prevVowel == "i" && L == '\u064A') { sb.append("\u02D0"); i++; continue }
                if (prevVowel == "a") {
                    sb.append(if (L == '\u0648') "u" else "i"); i++; continue
                }
                sb.append(if (L == '\u0648') "w" else "j"); i++; continue
            }
            val c = CONS[L]
            if (c == null) { i++; continue }
            sb.append(if (cur.hasShadda) geminate(c) else c)
            val v = cur.shortVowel()
            if (v == "an" && nxt == '\u0627') {
                // tanwin carried by a written alef: a long vowel before it already
                // supplies the length, so only "an" is added
                val shortA = sb.isNotEmpty() && sb[sb.length - 1] == 'a'
                sb.append(if (shortA) "aan" else "an")
                i += 2; continue
            }
            if (v.isNotEmpty()) {
                // waqf: the last vowel of the last word before a pause is not pronounced, so the
                // reading stops on a consonant. Tanwin -un and -in drop entirely, -an keeps its a,
                // and a vowel on a shadda'd last letter stays because a geminate cannot end a word.
                val waqf = pauseAfter && i == u.size - 1 && !cur.hasShadda
                if (waqf) { if (v == "an") sb.append('a') } else sb.append(v)
                if (L in EMPHATIC) sb.append('.')
            } else if (i == 0 && cur.noMarks) sb.append('a')
            i++
        }
        return sb.toString()
    }

    /** Text to IPA. Words separated by a space, punctuation kept. */
    fun phonemize(text: String): String {
        val n = normalise(text)
        val out = StringBuilder()
        val word = StringBuilder()
        fun flush(pauseAfter: Boolean) {
            if (word.isNotEmpty()) {
                val w = wordFull(word.toString(), pauseAfter)
                if (w.isNotEmpty()) {
                    if (out.isNotEmpty() && !out.endsWith(" ")) out.append(' ')
                    out.append(w)
                }
                word.setLength(0)
            }
        }
        for (ch in n) {
            when {
                ch == '?' || ch == '!' || ch == '.' || ch == ',' || ch == ';' || ch == ':' -> {
                    flush(true); out.append(ch); out.append(' ')
                }
                ch.isWhitespace() -> flush(false)
                ch.isDigit() -> flush(false)
                ch == '\u0629' || ch == '\u0649' || ch == '\u0622' || ch == '\u0627' || ch in CONS || isMark(ch) -> word.append(ch)
                else -> flush(false)
            }
        }
        flush(true)
        return out.toString().trim().replace(" +".toRegex(), " ").replace("\u02D0\u02D0", "\u02D0")
    }

    /** one word, its IPA, and how many phonemes the voice will be given for it */
    data class WordIpa(val word: String, val ipa: String, val phonemes: Int)

    /**
     * Stress, as a rule rather than a table.
     *
     * The voice was trained on input that carries a stress mark on almost every word: the model's
     * own config counts 66,009 primary and 58,280 secondary marks against 142,275 of the commonest
     * vowel. We emitted none, which is the one systematic difference between our input and what the
     * model learned. Measured on ClArTTS recordings this is worth 5 to 8 points of ASR word match.
     *
     * The rule is the ordinary Arabic one: a word is stressed on its rightmost heavy syllable, and a
     * final syllable is not stressed (Arabic almost never ends stressed), with the first syllable as
     * the fallback. The article is never a stress target.
     */
    fun withStress(ipa: String): String {
        if (ipa.isEmpty()) return ipa
        val clean = ipa.filter { it != '\u02C8' && it != '\u02CC' }
        val spans = syllableSpans(clean)
        if (spans.isEmpty()) return clean
        var start = 0
        val art = clean.startsWith("\u0294al") || clean.startsWith("al") || clean.startsWith("il")
        if (art && spans.size > 1) start = 1
        val cand = if (start < spans.size) (start until spans.size).toList() else listOf(0)

        fun shape(k: Int): Pair<Boolean, Boolean> {   // (heavy, superheavy)
            val seg = clean.substring(spans[k].first, spans[k].second)
            val m = Regex("^(.*?)([aiu])(\u02D0?)([^aiu]*)$").find(seg) ?: return false to false
            val long = m.groupValues[2].isNotEmpty()
            val coda = m.groupValues[3]
            val heavy = long || coda.isNotEmpty()
            val sup = coda.length >= 2 || (long && coda.isNotEmpty())
            return heavy to sup
        }

        var pick = -1
        for (k in cand.reversed()) if (shape(k).second && k != cand.last()) { pick = k; break }
        if (pick < 0) for (k in cand.reversed()) if (shape(k).first && k != cand.last()) { pick = k; break }
        if (pick < 0 && shape(cand.last()).second) pick = cand.last()
        if (pick < 0) pick = cand.first()
        val at = spans[pick].first
        return clean.substring(0, at) + "\u02C8" + clean.substring(at)
    }

    /** syllable spans of an IPA string: a syllable runs from a consonant onset through its vowel */
    private fun syllableSpans(w: String): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        var i = 0
        while (i < w.length) {
            val st = i
            while (i < w.length && w[i] !in "aiu") i++
            if (i >= w.length) break
            i++
            if (i < w.length && w[i] == '\u02D0') i++
            while (i < w.length && w[i] !in "aiu") i++
            out.add(st to i)
        }
        return out
    }

    /** Text to IPA with stress, plus a phoneme count per word for the reader's word highlighting. */
    fun phonemizeWords(text: String, stress: Boolean = true): List<WordIpa> {
        val n = normalise(text)
        val out = ArrayList<WordIpa>()
        val word = StringBuilder()
        fun flush() {
            if (word.isEmpty()) return
            val w = word.toString()
            var ipa = wordFull(w, pauseAfter = false)
            if (stress && ipa.isNotEmpty()) ipa = withStress(ipa)
            out.add(WordIpa(w, ipa, ipa.count { it != '.' && it != '\u02C8' && it != '\u02CC' }))
            word.setLength(0)
        }
        for (ch in n) {
            when {
                ch == '.' || ch == '?' || ch == '!' || ch == ',' || ch == ';' || ch == ':' -> flush()
                ch.isWhitespace() || ch.isDigit() -> flush()
                ch == '\u0629' || ch == '\u0649' || ch == '\u0622' || ch == '\u0627' || ch in CONS || isMark(ch) -> word.append(ch)
                else -> flush()
            }
        }
        flush()
        return out
    }
}
