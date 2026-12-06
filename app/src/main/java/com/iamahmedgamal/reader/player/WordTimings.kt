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

    /** Sample rate the timings are computed against: 22.05 kHz, what the phone's own audio uses. */
    const val SAMPLE_RATE = 22050

    /**
     * Timings for audio that arrives without any: the rendered waveform and its text. Each word gets a
     * share of the duration in proportion to its phoneme count, then each boundary is moved to the
     * nearest real silence in the waveform. It is an estimate, and a highlight a little early or late
     * is invisible to a listener, while a whole sentence lighting up at once is not.
     */
    fun estimate(text: String, pcm: ShortArray, rate: Int = SAMPLE_RATE): List<Word> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty() || pcm.isEmpty() || rate <= 0) return emptyList()
        val totalMs = (pcm.size.toLong() * 1000L / rate).toInt()
        val weights = words.map { w ->
            val ipa = runCatching { com.iamahmedgamal.reader.voice.ArabicG2P.phonemize(w) }.getOrDefault("")
            if (ipa.isEmpty()) maxOf(1, w.length) else maxOf(1, ipa.length)
        }
        val sum = weights.sum().coerceAtLeast(1)
        val out = ArrayList<Word>(words.size)
        var acc = 0
        for ((i, w) in words.withIndex()) {
            val start = if (i == 0) 0 else out[i - 1].endMs
            val share = weights[i].toLong() * totalMs / sum
            acc = (start + share.toInt()).coerceAtMost(totalMs)
            val end = if (i == words.lastIndex) totalMs else snapMs(pcm, rate, acc)
            out.add(Word(w, start, maxOf(start, end)))
        }
        return out
    }

    /** The nearest stretch of quiet to [ms], searched within 60 ms; the estimate is kept if none is found. */
    fun snapMs(pcm: ShortArray, rate: Int, ms: Int, windowMs: Int = 60): Int {
        val perMs = rate / 1000.0
        val centre = (ms * perMs).toInt()
        val span = (windowMs * perMs).toInt()
        val quiet = (Short.MAX_VALUE / 40) // about -48 dBFS: real silence between words, not a soft consonant
        var best = -1
        var bestDistance = Int.MAX_VALUE
        var i = maxOf(1, centre - span)
        val last = minOf(pcm.size - 1, centre + span)
        while (i < last) {
            if (kotlin.math.abs(pcm[i].toInt()) < quiet) {
                val distance = kotlin.math.abs(i - centre)
                if (distance < bestDistance) { bestDistance = distance; best = i }
                i += (perMs * 4).toInt().coerceAtLeast(1) // walk past this quiet stretch
            } else i++
        }
        return if (best < 0) ms else (best / perMs).toInt()
    }

    /**
     * The JSON shape the service writes beside a rendered sentence, and [parse] reads back. Pure, so the
     * round trip is a JVM check rather than a hope: a timings file that does not parse is a mark that never
     * moves, and it fails silently on a phone.
     */
    fun toJson(words: List<Word>): String {
        fun esc(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")
        val b = StringBuilder(64 + words.size * 16)
        b.append("{\"words\":[")
        words.forEachIndexed { i, w -> if (i > 0) b.append(','); b.append('"').append(esc(w.text)).append('"') }
        b.append("],\"starts\":[")
        words.forEachIndexed { i, w -> if (i > 0) b.append(','); b.append(w.startMs) }
        b.append("],\"ends\":[")
        words.forEachIndexed { i, w -> if (i > 0) b.append(','); b.append(w.endMs) }
        b.append("]}")
        return b.toString()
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
