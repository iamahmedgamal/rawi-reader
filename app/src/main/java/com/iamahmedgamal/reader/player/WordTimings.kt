package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.Json

/**
 * Per-word timings that the online voice returns with each paragraph, stored beside the audio.
 *
 * They exist so the page view can highlight the word actually being spoken instead of guessing from
 * sentence position. Pure and defensive: a provider that sends no timings, or a truncated file, must
 * never break playback, so [parse] returns null rather than throwing and the player falls back to the
 * sentence-level highlight it already has.
 *
 * Shape stored by the Worker (`timings/{voice}/{key}.json`):
 *   {"words":["…"],"starts":[0,210,…],"ends":[200,480,…]}   (milliseconds, ends optional)
 */
object WordTimings {

    data class Word(val text: String, val startMs: Int, val endMs: Int)

    fun parse(json: String): List<Word>? {
        val o = Json.parse(json)?.obj() ?: return null
        val words = o["words"]?.arr() ?: return null
        val starts = o["starts"]?.arr() ?: return null
        val ends = o["ends"]?.arr()
        val n = minOf(words.size, starts.size)
        if (n == 0) return null
        val out = ArrayList<Word>(n)
        for (i in 0 until n) {
            val text = words[i].str() ?: continue
            val start = (starts[i] as? Json.Value.Num)?.v?.toInt() ?: continue
            val end = (ends?.getOrNull(i) as? Json.Value.Num)?.v?.toInt() ?: start
            out.add(Word(text, start, end))
        }
        return out.ifEmpty { null }
    }

    /** Index of the word being spoken at [elapsedMs], or -1 before the first word starts. */
    fun indexAt(words: List<Word>, elapsedMs: Int): Int {
        if (words.isEmpty() || elapsedMs < words[0].startMs) return -1
        var lo = 0
        var hi = words.size - 1
        var found = 0
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (words[mid].startMs <= elapsedMs) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return found
    }
}
