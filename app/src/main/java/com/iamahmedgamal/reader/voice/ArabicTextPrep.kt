/*
 * ArabicTextPrep - the dependency-free part of Rawi's Arabic text layer.
 * Copyright 2026 Ahmed Gamal. Licensed under the Apache License, Version 2.0.
 *
 * What it does, and nothing else:
 *   1. Leaves Latin words, digits, links and e-mail addresses exactly as they are. Those are
 *      handled elsewhere; touching them corrupts them.
 *   2. At a sentence end, a question mark or an exclamation mark, drops the final short vowel
 *      or tanwin of the last Arabic word, because a reader stops on the consonant there
 *      (مفتوحٌ reads maftuːħ at a stop, maftuːħun inside a phrase).
 *   3. Is idempotent: preparing an already prepared sentence changes nothing, so a resume that
 *      re-prepares a sentence cannot double anything.
 *
 * What it deliberately does NOT do: add harakat. That needs the rawi-v3-int8 model (2.4 MB) and
 * the ONNX runtime. On text that carries no harakat this module changes nothing, which is the
 * honest description of it: it is the safe half of the text layer, not the diacritiser.
 */
package com.iamahmedgamal.reader.voice

object ArabicTextPrep {

    private const val FATHA = '\u064E'
    private const val DAMMA = '\u064F'
    private const val KASRA = '\u0650'
    private const val FATHATAN = '\u064B'
    private const val DAMMATAN = '\u064C'
    private const val KASRATAN = '\u064D'

    private fun isCaseMark(c: Char): Boolean =
        c == FATHA || c == DAMMA || c == KASRA || c == FATHATAN || c == DAMMATAN || c == KASRATAN

    /** true when the token is Arabic script only, so it is ours to touch */
    private fun isArabicWord(s: String): Boolean {
        if (s.isEmpty()) return false
        for (c in s) if (c !in '\u0621'..'\u064A' && c != '\u0670' && c != '\u0640' &&
            !(c in '\u064B'..'\u0652') && c != '\u0653' && c != '\u0654' && c != '\u0655') return false
        return true
    }

    private fun isStop(c: Char): Boolean = c == '.' || c == '?' || c == '!' || c == '\u061F' ||
        c == '\u06D4' || c == ':' || c == '\n'

    /** Sentence in, sentence out. Latin, digits and links untouched; idempotent. */
    fun prepare(text: String): String {
        if (text.isEmpty()) return text
        val out = StringBuilder(text.length)
        val token = StringBuilder()

        fun flushToken(stop: Boolean) {
            if (token.isEmpty()) return
            val t = token.toString()
            if (stop && isArabicWord(t)) {
                // drop the final case vowel / tanwin; a shadda'd last letter keeps its vowel
                var end = t.length
                var sawShadda = false
                while (end > 0 && isCaseMark(t[end - 1])) {
                    if (t[end - 1] == FATHA || t[end - 1] == DAMMA || t[end - 1] == KASRA) {
                        // keep the vowel if the letter before it carries a shadda
                        if (end >= 2 && t[end - 2] == '\u0651') sawShadda = true
                    }
                    end--
                }
                out.append(if (sawShadda) t else t.substring(0, end))
            } else {
                out.append(t)
            }
            token.setLength(0)
        }

        for (ch in text) {
            when {
                isStop(ch) -> { flushToken(true); out.append(ch) }
                ch.isWhitespace() -> { flushToken(false); out.append(ch) }
                else -> token.append(ch)
            }
        }
        flushToken(true)
        return out.toString()
    }
}
