/*
 * CattTokenizer - the tokenizer CATT's ONNX graphs were trained with, in Kotlin.
 * Copyright 2026 Ahmed Gamal. Licensed under the Apache License, Version 2.0.
 *
 * CATT (abjadai/catt, Apache-2.0) is a character model over Buckwalter, not Arabic: each Arabic
 * letter becomes one input id, and the decoder emits one haraka tag per letter. So the port is three
 * plain conversions and nothing else - Arabic to Buckwalter, letter/haraka pairs, and back - which is
 * why it lives here with no Android and no onnxruntime, and is checked on a host against the same
 * fixtures the Python tokenizer produces (tests/CattCheck.kt).
 *
 * Faithful to the Python original (tashkeel_tokenizer_onnx.py) except in one place: the original
 * cannot encode the lam-alef ligatures at all - its table maps them to two-character strings, which a
 * one-character lookup never matches, so a ligature reaches the id table and throws. Here they expand
 * to the two letters they stand for, which is what the table meant.
 *
 * Note what the model's own preprocessing does to a page: everything outside the Arabic letter and
 * haraka ranges becomes a space, so punctuation and digits do not survive. The output is speech text
 * with the same words in the same order, not a copy of the page.
 */
package com.iamahmedgamal.reader.voice

object CattTokenizer {

    /** The 40 input symbols, in the order the graph's embedding table uses. */
    val LETTERS: List<String> = listOf(
        "<PAD>", "<BOS>", "<EOS>",
        " ", "$", "&", "'", "*", "<", ">", "A", "D", "E", "H", "S", "T", "Y", "Z",
        "b", "d", "f", "g", "h", "j", "k", "l", "m", "n", "p", "q", "r", "s", "t",
        "v", "w", "x", "y", "z", "|", "}", "<MASK>",
    )

    /** The 18 haraka tags. The first four are structural; the rest are the model's output classes. */
    val TASHKEEL: List<String> = listOf(
        "<PAD>", "<BOS>", "<EOS>", "<NT>", "<SD>", "<SDD>", "<SF>", "<SFF>", "<SK>", "<SKK>",
        "F", "K", "N", "a", "i", "o", "u", "~",
    )

    val PAD_LETTER = 0L
    val BOS = 1L
    val EOS = 2L
    val SPACE_LETTER = 3L
    val NO_TASHKEEL = "<NT>"
    val TASHKEEL_PAD = 0L
    val TASHKEEL_BOS = 1L

    /** A shadda and the haraka under it are one tag in the model, and two characters in the text. */
    private val INVERSE_TAGS: Map<String, String> = mapOf(
        "~a" to "<SF>", "~u" to "<SD>", "~i" to "<SK>",
        "~F" to "<SFF>", "~N" to "<SDD>", "~K" to "<SKK>",
    )
    private val TAGS: Map<String, String> = INVERSE_TAGS.entries.associate { (k, v) -> v to k }

    private val LETTER_IDS: Map<String, Long> =
        LETTERS.withIndex().associate { (i, s) -> s to i.toLong() }
    private val TASHKEEL_IDS: Map<String, Long> =
        TASHKEEL.withIndex().associate { (i, s) -> s to i.toLong() }

    /** The single-character members of the tag set: what can follow a letter in Buckwalter text. */
    private fun isTashkeel(c: Char): Boolean = c in "FKNiou~a"

    private val BUCK_TO_UNI: Map<Char, Char> = mapOf(
        '\'' to '\u0621', '|' to '\u0622', '>' to '\u0623', '&' to '\u0624', '<' to '\u0625',
        '}' to '\u0626', 'A' to '\u0627', 'b' to '\u0628', 'p' to '\u0629', 't' to '\u062A',
        'v' to '\u062B', 'j' to '\u062C', 'H' to '\u062D', 'x' to '\u062E', 'd' to '\u062F',
        '*' to '\u0630', 'r' to '\u0631', 'z' to '\u0632', 's' to '\u0633', '$' to '\u0634',
        'S' to '\u0635', 'D' to '\u0636', 'T' to '\u0637', 'Z' to '\u0638', 'E' to '\u0639',
        'g' to '\u063A', '_' to '\u0640', 'f' to '\u0641', 'q' to '\u0642', 'k' to '\u0643',
        'l' to '\u0644', 'm' to '\u0645', 'n' to '\u0646', 'h' to '\u0647', 'w' to '\u0648',
        'Y' to '\u0649', 'y' to '\u064A', 'F' to '\u064B', 'N' to '\u064C', 'K' to '\u064D',
        'a' to '\u064E', 'u' to '\u064F', 'i' to '\u0650', '~' to '\u0651', 'o' to '\u0652',
        '`' to '\u0670', '{' to '\u0671',
    )
    private val UNI_TO_BUCK: Map<Char, Char> =
        BUCK_TO_UNI.entries.associate { (k, v) -> v to k }

    /** The lam-alef ligatures, which the original's table cannot reach. */
    private val LIGATURES: Map<Char, String> = mapOf(
        '\ufefb' to "lA", '\ufef7' to "l>", '\ufef5' to "l|", '\ufef9' to "l<",
    )

    /** Everything the model will look at; anything else becomes a space, as the original does. */
    private fun allowed(c: Char): Boolean =
        (c >= '\u0621' && c <= '\u063A') || (c >= '\u0640' && c <= '\u0652') ||
            c == '\u0670' || c == '\u0671' || c == ' ' ||
            c == '\ufefb' || c == '\ufef7' || c == '\ufef5' || c == '\ufef9'

    /**
     * The model's own normalisation: tatweel out, alef wasla as a plain alef, everything outside the
     * Arabic ranges a space, and runs of spaces collapsed.
     */
    fun clean(text: String): String {
        val sb = StringBuilder(text.length)
        for (raw in text) {
            val c = if (raw == '\u0640') continue else raw
            when {
                c == '\u0671' -> sb.append('\u0627')
                allowed(c) -> sb.append(c)
                else -> sb.append(' ')
            }
        }
        return sb.toString().trim().replace(Regex("\\s+"), " ")
    }

    fun toBuckwalter(arabic: String): String {
        val sb = StringBuilder(arabic.length)
        for (c in arabic) {
            val lig = LIGATURES[c]
            when {
                lig != null -> sb.append(lig)
                else -> sb.append(UNI_TO_BUCK[c] ?: c)
            }
        }
        // the dagger alef has no slot in the model's alphabet; the original drops it too
        return sb.toString().replace("`", "")
    }

    fun toArabic(buckwalter: String): String {
        val sb = StringBuilder(buckwalter.length)
        for (c in buckwalter) sb.append(BUCK_TO_UNI[c] ?: c)
        return sb.toString()
    }

    /**
     * Letter/haraka pairs, with a boundary pair at each end. The text must already be cleaned and in
     * Buckwalter; [inputIds] does both.
     */
    fun pairs(raw: String): List<Pair<String, String>> {
        val buckwalter = normalize(raw)
        val out = ArrayList<Pair<String, String>>(buckwalter.length + 2)
        out.add("<BOS>" to "<BOS>")
        var i = 0
        while (i < buckwalter.length) {
            val c = buckwalter[i]
            if (isTashkeel(c)) {
                // a haraka with no letter before it: nothing to attach it to
                i++
                continue
            }
            val next = if (i + 1 < buckwalter.length) buckwalter[i + 1] else '\u0000'
            if (next == '~') {
                val after = if (i + 2 < buckwalter.length) buckwalter[i + 2] else '\u0000'
                val combined = INVERSE_TAGS["~$after"]
                out.add(c.toString() to (combined ?: "~"))
                i += 2
            } else if (isTashkeel(next)) {
                out.add(c.toString() to next.toString())
                i += 2
            } else {
                out.add(c.toString() to NO_TASHKEEL)
                i += 1
            }
        }
        out.add("<EOS>" to "<EOS>")
        return out
    }

    /**
     * The original's normalisation, and it is not cosmetic: a letter can carry exactly one tag, so a
     * shadda printed after its haraka (`m-a-~`) would be read as "damma" and the shadda thrown away.
     * Moving the shadda in front of the haraka makes it the tag it is meant to be. A doubled haraka is
     * one haraka.
     */
    private fun normalize(buckwalter: String): String {
        var t = buckwalter
        for (short in listOf("a", "u", "i", "F", "N", "K")) t = t.replace("$short~", "~$short")
        for (c in "FKNiou~a") t = t.replace("$c$c", "$c")
        return t
    }

    /** The encoder's input for a piece of Arabic text: one id per letter, boundaries included. */
    fun inputIds(text: String): LongArray {
        val p = pairs(toBuckwalter(clean(text)))
        return LongArray(p.size) { LETTER_IDS[p[it].first] ?: PAD_LETTER }
    }

    /** True when every letter in the pairs is in the alphabet, i.e. the model can be fed this text. */
    fun encodable(text: String): Boolean {
        val p = pairs(toBuckwalter(clean(text)))
        return p.all { LETTER_IDS.containsKey(it.first) }
    }

    /** Buckwalter with the predicted harakat put back, then back to Arabic. */
    fun decode(inputIds: LongArray, targetIds: LongArray): String {
        val letters = ArrayList<String>(inputIds.size)
        for (id in inputIds) {
            val s = LETTERS.getOrNull(id.toInt()) ?: continue
            if (s != "<BOS>" && s != "<EOS>" && s != "<PAD>") letters.add(s)
        }
        val tags = ArrayList<String>(targetIds.size)
        for ((i, id) in targetIds.withIndex()) {
            var s = TASHKEEL.getOrNull(id.toInt()) ?: continue
            // a boundary tag anywhere but at its own end is "no haraka", as the original decides
            if (i != 0 && s == "<BOS>") s = NO_TASHKEEL
            if (i != targetIds.size - 1 && s == "<EOS>") s = NO_TASHKEEL
            if (s != "<BOS>" && s != "<EOS>" && s != "<PAD>") tags.add(s)
        }
        val n = minOf(letters.size, tags.size)
        val sb = StringBuilder(n + 8)
        for (k in 0 until n) {
            sb.append(letters[k])
            val tag = tags[k]
            val expanded = TAGS[tag]
            when {
                expanded != null -> sb.append(expanded)
                tag != NO_TASHKEEL -> sb.append(tag)
            }
        }
        return toArabic(sb.toString())
    }

    /** The tag id the decoder must emit over a space; it carries no haraka of its own. */
    fun noTashkeelId(): Long = TASHKEEL_IDS[NO_TASHKEEL] ?: 3L

    fun letterId(c: Char): Long? = LETTER_IDS[c.toString()]

    fun tashkeelId(tag: String): Long? = TASHKEEL_IDS[tag]
}
