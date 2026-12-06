/*
 * ArabicVowelGuess - guessed harakat for Arabic text that carries none.
 * Copyright 2026 Ahmed Gamal. Licensed under the Apache License, Version 2.0.
 *
 * Why this exists: the bundled voice was trained on fully diacritized Arabic. Handed a book's
 * unmarked text, ArabicG2P emits a consonant skeleton ("جلس" -> "dʒls") and the voice reads
 * something no ear and no transcriber can recover. Measured on 120 words of real book prose:
 * 0% of the source words came back from the rendered audio.
 *
 * What it does: decides a short vowel for every consonant that needs one, and writes it in.
 * Three sources of knowledge, in order:
 *   1. a lexicon of the words a rule cannot get right (function words, pronouns, the common verbs);
 *   2. clitics, which are regular: و ف ب ك ل س and the article, plus the pronoun suffixes;
 *   3. a pattern pass over the stem, which decides syllable shape from the letters alone.
 *
 * What it is not: a diacritizer. It does not know the case endings and it gets the vowel of an
 * unfamiliar noun wrong about as often as right (قِرْد comes out قَرْد). It aims at the audible
 * word, which is what the voice needs, and it never touches text that already carries harakat:
 * a word with any mark is returned exactly as it came in, so a diacritized book keeps its own
 * reading and this module cannot make it worse.
 *
 * Clean-room, our own code: no table, list or rule was copied from another diacritizer.
 */
package com.iamahmedgamal.reader.voice

object ArabicVowelGuess {

    private const val FATHA = '\u064E'
    private const val DAMMA = '\u064F'
    private const val KASRA = '\u0650'
    private const val SUKUN = '\u0652'
    private const val SHADDA = '\u0651'
    private const val FATHATAN = '\u064B'
    private const val DAMMATAN = '\u064C'
    private const val KASRATAN = '\u064D'
    private const val ALEF = '\u0627'
    private const val ALEF_MAKSURA = '\u0649'
    private const val WAW = '\u0648'
    private const val YEH = '\u064A'
    private const val TEH_MARBUTA = '\u0629'

    private fun isMark(c: Char): Boolean = when (c) {
        FATHA, DAMMA, KASRA, SUKUN, SHADDA, FATHATAN, DAMMATAN, KASRATAN,
        '\u0653', '\u0654', '\u0655', '\u0656', '\u0657', '\u0658', '\u0670', '\u0640' -> true
        else -> false
    }

    private fun isLetter(c: Char): Boolean = c in '\u0621'..'\u064A' && !isMark(c)

    /** the vowel letters: they carry no short vowel of their own */
    private fun isVowelLetter(c: Char): Boolean = c == ALEF || c == ALEF_MAKSURA || c == '\u0622'

    private fun stripMarks(w: String): String = buildString { for (c in w) if (!isMark(c)) append(c) }

    /** Lookup key: no marks, and the alef and alef-maksura forms folded together. */
    private fun normKey(w: String): String {
        val s = stripMarks(w)
        val sb = StringBuilder(s.length)
        for (c in s) sb.append(
            when (c) {
                '\u0623', '\u0625', '\u0622', '\u0671' -> ALEF
                ALEF_MAKSURA -> YEH
                else -> c
            }
        )
        return sb.toString()
    }

    private val SUN = setOf(
        '\u062A', '\u062B', '\u062F', '\u0630', '\u0631', '\u0632', '\u0633', '\u0634',
        '\u0635', '\u0636', '\u0637', '\u0638', '\u0644', '\u0646'
    )

    /**
     * The divine name, whose long a is written with no letter. ArabicG2P has its own list for
     * these and needs them unmarked, so they are handed over exactly as they arrive.
     */
    private val LEAVE = setOf(
        "\u0627\u0644\u0644\u0647", "\u0628\u0627\u0644\u0644\u0647", "\u0644\u0644\u0647",
        "\u0648\u0627\u0644\u0644\u0647", "\u062A\u0627\u0644\u0644\u0647", "\u0627\u0644\u0644\u0647\u0645"
    ).map { normKey(it) }.toSet()

    /**
     * Words no letter rule reaches: the closed class, plus the verbs and nouns frequent enough that
     * guessing them is a coin toss. Written out, one per line, in the reading a reader gives them.
     */
    private val LEX: Map<String, String> = buildMap {
        for (d in listOf(
            "مِنْ",
            "فِي",
            "إِلَى",
            "عَلَى",
            "عَنْ",
            "مَعَ",
            "بَيْنَ",
            "بَعْدَ",
            "قَبْلَ",
            "عِنْدَ",
            "حَتَّى",
            "مُنْذُ",
            "دُونَ",
            "حَوْلَ",
            "خِلَالَ",
            "ضِدَّ",
            "أَمَامَ",
            "خَلْفَ",
            "تَحْتَ",
            "فَوْقَ",
            "دَاخِلَ",
            "خَارِجَ",
            "لَدَى",
            "سِوَى",
            "نَحْوَ",
            "حِينَ",
            "أَيْنَ",
            "كَيْفَ",
            "مَتَى",
            "مَاذَا",
            "لِمَاذَا",
            "هَلْ",
            "ثُمَّ",
            "قَدْ",
            "لَمْ",
            "لَنْ",
            "لَا",
            "مَا",
            "أَنْ",
            "لِأَنَّ",
            "لَكِنْ",
            "إِذَا",
            "إِذْ",
            "لَوْ",
            "كَمَا",
            "أَوْ",
            "أَمْ",
            "بَلْ",
            "حَيْثُ",
            "كَيْ",
            "لِكَيْ",
            "عِنْدَمَا",
            "بَيْنَمَا",
            "بَلَى",
            "نَعَمْ",
            "كَلَّا",
            "إِلَّا",
            "أَمَّا",
            "لِذَلِكَ",
            "كَذَلِكَ",
            "هَكَذَا",
            "أَيْضًا",
            "جِدًّا",
            "فَقَطْ",
            "كَثِيرًا",
            "قَلِيلًا",
            "هُوَ",
            "هِيَ",
            "هُمْ",
            "هُنَّ",
            "أَنَا",
            "نَحْنُ",
            "أَنْتَ",
            "أَنْتُمْ",
            "هَذَا",
            "هَذِهِ",
            "ذَلِكَ",
            "تِلْكَ",
            "هَؤُلَاءِ",
            "أُولَئِكَ",
            "الَّذِي",
            "الَّتِي",
            "الَّذِينَ",
            "اللَّاتِي",
            "أَيُّهَا",
            "يَا",
            "كُلُّ",
            "بَعْضُ",
            "غَيْرُ",
            "مِثْلُ",
            "نَفْسُ",
            "أَيُّ",
            "شَيْءٌ",
            "شَيْئًا",
            "عَلَيْهِ",
            "عَلَيْهَا",
            "عَلَيْهِمْ",
            "إِلَيْهِ",
            "إِلَيْهَا",
            "فِيهِ",
            "فِيهَا",
            "فِيهِمْ",
            "مِنْهُ",
            "مِنْهَا",
            "مِنْهُمْ",
            "بِهِ",
            "بِهَا",
            "بِهِمْ",
            "لَهُ",
            "لَهَا",
            "لَهُمْ",
            "لَكَ",
            "لَكُمْ",
            "لِي",
            "بِي",
            "مَعَهُ",
            "مَعَهَا",
            "بَعْدَهُ",
            "قَبْلَهُ",
            "كَانَ",
            "كَانَتْ",
            "كَانُوا",
            "يَكُونُ",
            "تَكُونُ",
            "نَكُونُ",
            "لَيْسَ",
            "لَيْسَتْ",
            "قَالَ",
            "قَالَتْ",
            "قَالُوا",
            "يَقُولُ",
            "تَقُولُ",
            "نَقُولُ",
            "قُلْ",
            "كُنْ",
            "ذَهَبَ",
            "جَاءَ",
            "رَأَى",
            "رَأَيْتُ",
            "عَلِمَ",
            "يَعْلَمُ",
            "أَرَادَ",
            "يُرِيدُ",
            "أَخَذَ",
            "يَأْخُذُ",
            "أَتَى",
            "يَأْتِي",
            "وَجَدَ",
            "يَجِدُ",
            "جَعَلَ",
            "يَجْعَلُ",
            "يَوْمٌ",
            "يَوْمًا",
            "لَيْلَةً",
            "وَقْتٌ",
            "مَرَّةً",
            "أَحَدٌ",
            "أَحَدًا",
            "أُخْرَى",
            "آخَرُ",
            "النَّاسُ",
            "الْكِتَابُ",
            "الرَّجُلُ",
            "الْمَرْأَةُ",
            "الْوَلَدُ",
            "أَبُوهُ",
            "أُمُّهُ",
            "ابْنُ",
            "ابْنَةُ",
            "رَجُلٌ",
            "رَجُلًا",
            "قَوْمٌ",
            "أَرْضُ",
            "السَّمَاءُ",
            "الْمَاءُ",
            "الْيَوْمُ",
            "اللَّيْلُ",
            "النَّهَارُ",
            "الصَّبَاحُ",
            "الْمَسَاءُ",
            "الطَّرِيقُ",
            "الْبَيْتُ",
            "الدَّارُ",
            "الْعَيْنُ",
            "الْقَلْبُ",
            "الْحَيَاةُ",
            "الْمَوْتُ",
            "الْعَالَمُ",
            "النَّفْسُ",
            "الْأَمْرُ",
            "الْحَقُّ",
            "وَهُوَ",
            "وَهِيَ",
            "وَهُمْ",
            "وَمَا",
            "وَلَا",
            "وَلَمْ",
            "وَلَنْ",
            "وَكَانَ",
            "وَقَالَ",
            "وَفِي",
            "وَمِنْ",
            "وَعَلَى",
            "وَإِلَى",
            "وَلَكِنْ",
            "وَلَقَدْ",
            "وَبِهِ",
            "وَلَهُ",
            "وَلَهَا",
            "وَلَهُمْ",
            "وَإِنَّ",
            "وَاللَّهِ"
        )) put(normKey(d), d)
    }

    /** A prefix: its unmarked letters and the reading it carries. */
    private class Prefix(val key: String, val out: String)

    private val PREFIX = listOf(
        Prefix("\u0648\u0627\u0644", "\u0648\u064E\u0627\u0644"),   // وَالْـ
        Prefix("\u0628\u0627\u0644", "\u0628\u0650\u0627\u0644"),   // بِالْـ
        Prefix("\u0643\u0627\u0644", "\u0643\u064E\u0627\u0644"),   // كَالْـ
        Prefix("\u0641\u0627\u0644", "\u0641\u064E\u0627\u0644"),   // فَالْـ
        Prefix("\u0648\u0644\u0644", "\u0648\u064E\u0644\u0650\u0644"), // وَلِلْـ
        Prefix("\u0644\u0644", "\u0644\u0650\u0644"),               // لِلْـ
        Prefix("\u0627\u0644", "\u0627\u0644"),                     // الْـ
        Prefix("\u0648\u0628", "\u0648\u064E\u0628\u0650"),               // وَبِـ
        Prefix("\u0648\u0644", "\u0648\u064E\u0644\u0650"),               // وَلِـ
        Prefix("\u0641\u0628", "\u0641\u064E\u0628\u0650"),               // فَبِـ
        Prefix("\u0641\u0644", "\u0641\u064E\u0644\u0650"),               // فَلِـ
        Prefix("\u0648", "\u0648\u064E"),                                 // وَ
        Prefix("\u0641", "\u0641\u064E"),                                 // فَ
        Prefix("\u0628", "\u0628\u0650"),                                 // بِ
        Prefix("\u0643", "\u0643\u064E"),                                 // كَ
        Prefix("\u0644", "\u0644\u0650"),                                 // لِ
        Prefix("\u0633", "\u0633\u064E")                                  // سَ (future)
    )

    /** A suffix: its unmarked letters, the reading of the letters, and the vowel it puts on the stem. */
    private class Suffix(val key: String, val out: String, val stemVowel: Char?)

    private val SUFFIX = listOf(
        Suffix("\u0647\u0645\u0627", "\u0647\u0650\u0645\u064E\u0627", KASRA),          // هما
        Suffix("\u0643\u0645\u0627", "\u0643\u064F\u0645\u064E\u0627", KASRA),          // كما
        Suffix("\u062A\u064A\u0646", "\u062A\u064E\u064A\u0652\u0646\u0650", FATHA),    // تين
        Suffix("\u062A\u0627\u0646", "\u062A\u064E\u0627\u0646\u0650", FATHA),          // تان
        Suffix("\u0647\u0627", "\u0647\u064E\u0627", KASRA),                            // ها
        Suffix("\u0647\u0645", "\u0647\u0650\u0645\u0652", KASRA),                      // هم
        Suffix("\u0647\u0646", "\u0647\u0650\u0646\u0651\u064E", KASRA),                // هن
        Suffix("\u0643\u0645", "\u0643\u064F\u0645\u0652", KASRA),                      // كم
        Suffix("\u0643\u0646", "\u0643\u064F\u0646\u0651\u064E", KASRA),                // كن
        Suffix("\u0646\u0627", "\u0646\u064E\u0627", KASRA),                            // نا
        Suffix("\u0648\u0646", "\u0648\u0646", DAMMA),                                  // ون
        Suffix("\u064A\u0646", "\u064A\u0646", KASRA),                                  // ين
        Suffix("\u0627\u062A", "\u0627\u062A", FATHA),                                  // ات
        Suffix("\u0627\u0646", "\u0627\u0646", FATHA),                                  // ان
        Suffix("\u064A\u0629", "\u064A\u0651\u064E\u0629", KASRA),                      // ية
        Suffix("\u0647", "\u0647\u0650", KASRA),                                        // ه (his)
        Suffix("\u0629", "\u0629", FATHA),                                              // ة
        Suffix("\u064A", "\u064A", KASRA)                                               // ي (my)
    )

    /** The lookup form of a word: no marks, alef and alef-maksura folded. [ArabicLexicon] is keyed by it. */
    fun keyOf(w: String): String = normKey(w)

    /**
     * Text in, text out. Only Arabic words that carry no marks are touched. [lexicon] is asked before
     * the rules and after the closed-class list: a word list knows the reading of a word it has, and
     * the rules are what covers everything else.
     */
    fun guess(text: String, lexicon: ((String) -> String?)? = null): String {
        if (text.isEmpty()) return text
        val out = StringBuilder(text.length + text.length / 3)
        val word = StringBuilder()
        fun flush() {
            if (word.isNotEmpty()) { out.append(word(word.toString(), lexicon)); word.setLength(0) }
        }
        for (ch in text) {
            if (isLetter(ch) || isMark(ch)) word.append(ch)
            else { flush(); out.append(ch) }
        }
        flush()
        return out.toString()
    }

    /** One word. A word carrying any haraka is returned exactly as it came in. */
    fun word(w: String, lexicon: ((String) -> String?)? = null): String {
        if (w.isEmpty()) return w
        for (c in w) if (isMark(c)) return w
        for (c in w) if (!isLetter(c)) return w
        val key = normKey(w)
        if (key in LEAVE) return w
        LEX[key]?.let { return it }
        lexicon?.invoke(key)?.let { return it }

        // clitics first: the stem is what the pattern pass can read
        for (p in PREFIX) {
            if (w.length <= p.key.length || !w.startsWith(p.key)) continue
            val rest = w.substring(p.key.length)
            val min = if (p.key.length == 1) 3 else 2
            if (rest.length < min) continue
            if (rest.all { !isLetter(it) }) continue
            val body = word(rest, lexicon)
            if (body.isNotEmpty()) return p.out + body
        }
        return withSuffix(w)
    }

    private fun withSuffix(w: String): String {
        for (s in SUFFIX) {
            if (w.length < s.key.length + 2 || !w.endsWith(s.key)) continue
            val st = w.substring(0, w.length - s.key.length)
            if (st.length < 2) continue
            val g = stem(st, s.stemVowel)
            if (g.isNotEmpty()) return g + s.out
        }
        return stem(w, null)
    }

    /**
     * The pattern pass. Decides a vowel for every consonant, from the letters alone: a word of
     * three consonants reads CV-CV-C, a longer one alternates CV-C(sukun)-CV, and a و or ي is read
     * as a long vowel where its neighbours make it one and as a consonant where they do not.
     */
    private fun stem(s: String, finalVowel: Char?): String {
        val n = s.length
        if (n == 0) return s
        val vowel = arrayOfNulls<Char>(n)
        val long = BooleanArray(n)

        var i = 0
        while (i < n) {
            val c = s[i]
            when {
                c == ALEF || c == '\u0622' || c == ALEF_MAKSURA -> {
                    if (i > 0) vowel[i - 1] = FATHA
                    long[i] = true
                }
                c == WAW || c == YEH -> {
                    val prev = if (i > 0) s[i - 1] else null
                    val next = if (i + 1 < n) s[i + 1] else null
                    val prevIsConsonant = prev != null && prev != ALEF && prev != WAW &&
                        prev != YEH && prev != ALEF_MAKSURA && prev != '\u0622'
                    when {
                        prev == null -> vowel[i] = FATHA                       // وعد، يد
                        !prevIsConsonant -> {                                  // vowel after a vowel letter
                            vowel[i] = FATHA
                        }
                        next != null && (next == WAW || next == YEH || next == ALEF ||
                            next == ALEF_MAKSURA || next == '\u0622') -> vowel[i] = FATHA   // طويل، بيوت
                        i == n - 1 -> {                                        // يدنو، لقي
                            long[i] = true
                            vowel[i - 1] = if (c == WAW) DAMMA else KASRA
                        }
                        n == 3 -> {                                            // بيت، يوم
                            vowel[i - 1] = FATHA
                            vowel[i] = SUKUN
                        }
                        i == 1 -> vowel[i] = FATHA                             // و as a radical
                        else -> {
                            long[i] = true
                            vowel[i - 1] = if (c == WAW) DAMMA else KASRA      // يقول، كريم
                        }
                    }
                }
            }
            i++
        }

        // the consonants still without a vowel: first one, then alternate vowel and sukun
        val cons = (0 until n).filter { !long[it] && !isVowelLetter(s[it]) }
        if (cons.isNotEmpty()) {
            val m = cons.size
            for ((j, k) in cons.withIndex()) {
                if (vowel[k] != null) continue
                val last = j == m - 1
                when {
                    last -> vowel[k] = if (k == n - 1) finalVowel else null
                    j == 0 -> vowel[k] = if (s[0] == ALEF && n >= 5) KASRA else FATHA
                    k + 1 < n && (vowel[k + 1] != null || isVowelLetter(s[k + 1])) -> vowel[k] = SUKUN
                    m == 3 -> vowel[k] = FATHA
                    else -> vowel[k] = if (j % 2 == 0) FATHA else SUKUN
                }
            }
        }
        if (finalVowel != null && cons.isNotEmpty()) {
            val k = cons.last()
            if (k == n - 1 && vowel[k] == null) vowel[k] = finalVowel
        }

        val sb = StringBuilder(n * 2)
        for (k in 0 until n) {
            sb.append(s[k])
            val v = vowel[k]
            if (v != null && !long[k] && !isVowelLetter(s[k])) sb.append(v)
        }
        return sb.toString()
    }
}
