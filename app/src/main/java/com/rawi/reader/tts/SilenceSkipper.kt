package com.rawi.reader.tts

/**
 * Shortens the long pauses in a paragraph without touching the audio file.
 *
 * Measured on a paragraph of the test book: 19 pauses, longest 1.313 s, mean 0.676 s — 13.08 s of
 * silence in a 54.36 s paragraph. Cutting every pause longer than 700 ms down to 450 ms gives
 * 48.88 s and leaves the speech itself untouched (41.28 s → 41.20 s, 0.2%).
 *
 * The cut happens during playback: the player jumps over the rest of a long pause. The file is not
 * re-encoded, so there is no quality loss — and, just as important, the word boundaries keep their
 * original times, which is what keeps the highlight on the right word. Nothing here rewrites a
 * timestamp.
 */
object SilenceSkipper {

    /** Pauses shorter than this are natural breathing and are left alone. */
    const val LONG_GAP_MS = 700L

    /** How much of a long pause is kept. */
    const val KEEP_MS = 450L

    data class Zone(val fromMs: Long, val toMs: Long)

    /**
     * Pauses to jump over, from the word timings the service sends: the silence between one word's
     * end and the next word's start.
     */
    fun zones(boundaries: List<EdgeTts.WordBoundary>): List<Zone> {
        if (boundaries.size < 2) return emptyList()
        val out = ArrayList<Zone>()
        var previousEnd = boundaries.first().let { it.offsetTicks / 10_000 + it.durationTicks / 10_000 }
        for (i in 1 until boundaries.size) {
            val start = boundaries[i].offsetTicks / 10_000
            val gap = start - previousEnd
            if (gap > LONG_GAP_MS) {
                out += Zone(previousEnd + KEEP_MS, start)
            }
            previousEnd = start + boundaries[i].durationTicks / 10_000
        }
        return out
    }

    /** The position playback should jump to when it is inside a long pause, or null to keep going. */
    fun jumpFor(positionMs: Long, zones: List<Zone>): Long? {
        for (zone in zones) {
            if (positionMs >= zone.fromMs && positionMs < zone.toMs) return zone.toMs
        }
        return null
    }
}
