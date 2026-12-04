package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.Paragraphs

/**
 * What to fetch and what to play, one chapter at a time. Pure: the service only does the I/O this
 * asks for.
 *
 * Two rules shape it. The paragraph the current sentence lives in comes first, because that is the
 * audio the listener is waiting for. And the window never crosses into the next chapter: prefetching
 * the next chapter would download audio the listener may never reach, and it would evict the audio
 * of the chapter being read.
 */
object PlaybackPlan {

    /** Roughly how much speech one paragraph holds at normal speed; only used to size the window. */
    const val SECONDS_PER_PARAGRAPH = 28

    enum class Action { PLAY_CACHED, FETCH_THEN_PLAY, PREFETCH }

    data class Step(val paraId: String, val action: Action)

    data class Plan(
        /** The paragraph the current sentence lives in; null only when the chapter has no text. */
        val current: String?,
        /** True when the current paragraph's audio is on disk and playback can start immediately. */
        val readyToPlay: Boolean,
        /** Ordered work: the current paragraph first when missing, then the prefetch window. */
        val steps: List<Step>,
    ) {
        val mustFetchFirst: String? get() = steps.firstOrNull { it.action == Action.FETCH_THEN_PLAY }?.paraId
        val prefetch: List<String> get() = steps.filter { it.action == Action.PREFETCH }.map { it.paraId }
    }

    /** How many paragraphs to keep ahead for a target buffer in seconds. */
    fun windowFor(seconds: Int): Int = ((seconds + SECONDS_PER_PARAGRAPH - 1) / SECONDS_PER_PARAGRAPH).coerceAtLeast(1)

    /**
     * [present] is the set of paragraph ids the cache reported. Paragraphs after the current one are
     * prefetched in reading order; ones already present are skipped.
     */
    fun plan(paras: List<Paragraphs.Para>, present: Set<String>, sentenceIndex: Int, prefetchCount: Int = 3): Plan {
        val current = Paragraphs.paraOf(paras, sentenceIndex) ?: paras.lastOrNull()
        if (current == null) return Plan(null, false, emptyList())

        val steps = ArrayList<Step>()
        val haveCurrent = current.id in present
        if (haveCurrent) {
            steps.add(Step(current.id, Action.PLAY_CACHED))
        } else {
            steps.add(Step(current.id, Action.FETCH_THEN_PLAY))
        }

        val at = paras.indexOf(current)
        var added = 0
        for (i in at + 1 until paras.size) {
            if (added >= prefetchCount) break
            val p = paras[i]
            if (p.id in present) continue
            steps.add(Step(p.id, Action.PREFETCH))
            added++
        }
        return Plan(current.id, haveCurrent, steps)
    }
}
