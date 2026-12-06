/*
 * LexiconReader - parses the word list, whichever way it arrives.
 * Copyright 2026 Ahmed Gamal. Licensed under the Apache License, Version 2.0.
 *
 * The list is stored gzipped in the repository, but the Android build does not always keep it that
 * way: aapt unpacked `ar-lex.txt.gz` into `ar-lex.txt` when this APK was built. Opening the name the
 * source uses therefore failed, the failure was swallowed, and the app would have read with the rules
 * alone - about nine points worse - while looking perfectly healthy. So the format is decided by the
 * bytes, not by the file name: gzip magic means gunzip, anything else is plain UTF-8.
 *
 * No Android here, so the check runs on a host against the same bytes the APK ships.
 */
package com.iamahmedgamal.reader.voice

import java.io.BufferedInputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

object LexiconReader {

    /** One reading per line; the first reading of a word wins. Empty input gives an empty map. */
    fun read(input: InputStream): HashMap<String, String> {
        val map = HashMap<String, String>(1 shl 16)
        val buffered = BufferedInputStream(input)
        buffered.mark(2)
        val b0 = buffered.read()
        val b1 = buffered.read()
        buffered.reset()
        val gzip = b0 == 0x1f && b1 == 0x8b
        val stream: InputStream = if (gzip) GZIPInputStream(buffered) else buffered
        stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
            for (line in lines) {
                if (line.isEmpty()) continue
                val k = ArabicVowelGuess.keyOf(line)
                if (k.isNotEmpty() && !map.containsKey(k)) map[k] = line
            }
        }
        return map
    }
}
