/*
 * CattChunker - cuts a page into pieces the diacritizer can actually take.
 * Copyright 2026 Ahmed Gamal. Licensed under the Apache License, Version 2.0.
 *
 * CATT's encoder has a fixed positional table of 1,024 tokens, and a page of a book is longer than
 * that: feeding one straight in throws inside the graph (a broadcast of 1,024 against 2,615 was the
 * measured failure on a 2,600-character page). So a page is cut first, at a boundary that a reader
 * would recognise - the end of a sentence, else a clause, else a space - and never inside a word.
 *
 * The pieces concatenate back to exactly the text they came from, so nothing is lost between them and
 * the caller can put the diacritized pieces back in the same order.
 */
package com.iamahmedgamal.reader.voice

object CattChunker {

    /** Where a cut wants to fall. Well inside the graph's 1,024-token table. */
    const val TARGET = 120

    /** The furthest a cut may be pushed to find a boundary. */
    const val HARD = 220

    private const val BOUNDARIES = " \n\t.!?؟،؛:…»«\"'()[]"

    private fun isBoundary(c: Char): Boolean = BOUNDARIES.indexOf(c) >= 0

    /** Pieces of [text], in order, that join back to it exactly. */
    fun chunks(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val out = ArrayList<String>(text.length / TARGET + 1)
        var start = 0
        while (start < text.length) {
            if (text.length - start <= HARD) {
                out.add(text.substring(start))
                break
            }
            val limit = minOf(start + HARD, text.length)
            var cut = -1
            // first choice: the last boundary at or before the target length
            var j = minOf(start + TARGET, limit - 1)
            while (j > start) {
                if (isBoundary(text[j])) { cut = j; break }
                j--
            }
            // nothing that early: take the first boundary after it, up to the hard limit
            if (cut < 0) {
                var k = start + TARGET
                while (k < limit) {
                    if (isBoundary(text[k])) { cut = k; break }
                    k++
                }
            }
            // a single word longer than the hard limit: cut it, there is nothing else to do
            val end = if (cut > start) cut + 1 else limit
            out.add(text.substring(start, end))
            start = end
        }
        return out
    }

    /** The longest piece this text produces, for the settings line and the tests. */
    fun longest(text: String): Int = chunks(text).maxOfOrNull { it.length } ?: 0
}
