/*
 * ArabicLexicon - a word list with its harakat, read from the APK's own assets.
 * Copyright 2026 Ahmed Gamal. Licensed under the Apache License, Version 2.0.
 *
 * What it is: the 40,000 most frequent Arabic words with a full reading, one per line, gzipped
 * (about 200 KB in the APK). ArabicVowelGuess asks it first and falls back to its own rules for
 * anything outside the list, so a book reads at its best on the words people actually use.
 *
 * How it was made: the frequency list already in the app (assets/ar_freq.txt) was diacritized once,
 * offline, with the CATT encoder-decoder model (github.com/abjadai/catt, Apache 2.0, Faris Alasmari
 * and Haris Mansoor). Only the readings are shipped: no model, no runtime, no download. Each word
 * was diacritized on its own, with no sentence around it, so a case ending can come out nominative
 * where a reader would say the genitive. That is a known, accepted limit of a word list and it is
 * in the release notes, not hidden.
 *
 * The list is a lookup, not a rule: a word it does not know changes nothing.
 */
package com.iamahmedgamal.reader.voice

import android.content.Context

class ArabicLexicon private constructor(private val map: HashMap<String, String>) {

    val size: Int get() = map.size

    /** The reading of [key], a form already normalised by [ArabicVowelGuess.keyOf], or null. */
    fun lookup(key: String): String? = map[key]

    companion object {
        /** The name the repository stores, and the name the build has been seen to rewrite it to. */
        const val ASSET_GZ = "vowels/ar-lex.txt.gz"
        const val ASSET_PLAIN = "vowels/ar-lex.txt"

        /**
         * Reads the list once, off the render thread. Both asset names are tried, and the format is
         * decided by the bytes (LexiconReader), because aapt unpacked the .gz when this APK was built:
         * opening only the name the source uses produced an empty list and a silent nine-point loss.
         */
        fun load(context: Context): ArabicLexicon {
            for (name in listOf(ASSET_GZ, ASSET_PLAIN)) {
                val stream = runCatching { context.assets.open(name) }.getOrNull() ?: continue
                val map = runCatching { LexiconReader.read(stream) }.getOrNull() ?: continue
                if (map.isNotEmpty()) return ArabicLexicon(map)
            }
            return ArabicLexicon(HashMap())
        }

        /** An empty list, for tests and for a build that carries no asset. */
        fun empty(): ArabicLexicon = ArabicLexicon(HashMap())
    }
}
