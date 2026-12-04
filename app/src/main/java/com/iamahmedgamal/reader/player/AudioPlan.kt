package com.iamahmedgamal.reader.player

import java.security.MessageDigest

/**
 * Audio cache per sentence and pre-render-ahead planning, type/logic level. No Android imports, so
 * every decision the future engine wiring will make is testable here. The disk side (files under
 * cacheDir) and the synthesis side (the chosen engine) plug in later behind these shapes.
 *
 * Why per sentence: resume is exact-sentence, chapters re-OCR in the background, and a cache entry
 * must survive nothing except identical text + voice + speed — which is exactly what the key holds.
 */
object AudioPlan {

    /** One unit of synthesis work. */
    data class WorkItem(val chapter: Int, val sentence: Int, val key: String)

    /** A cached audio file's bookkeeping (the file itself lives on disk). */
    data class Entry(val key: String, val bytes: Long, val lastUsed: Long, val chapter: Int, val sentence: Int)

    /**
     * Deterministic cache key: same text + voice + speed + engine always gives the same key, so a
     * stored position re-finds its audio across restarts. Any change (user edits a replacement,
     * picks another voice, moves the speed slider, the engine updates) misses the old entries and
     * they get evicted by [evict].
     */
    fun keyOf(engine: String, voice: String, rate: Float, text: String): String {
        val norm = text.trim().replace(Regex("\\s+"), " ")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$engine|$voice|$rate|$norm".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    /**
     * What to synthesize next, in listening order: from the current position to the end of the
     * chapter, then straight into the next chapter — the pre-render-next-chapter behavior falls out
     * of the walk, no special case. Cached keys are skipped. [counts] is sentence counts per chapter.
     */
    fun nextBatch(
        counts: List<Int>,
        fromChapter: Int,
        fromSentence: Int,
        cached: Set<String>,
        keyFor: (chapter: Int, sentence: Int) -> String,
        maxItems: Int = 20,
    ): List<WorkItem> {
        val out = ArrayList<WorkItem>()
        var ch = fromChapter
        var s = fromSentence
        while (ch in counts.indices && out.size < maxItems) {
            if (s < counts[ch]) {
                val k = keyFor(ch, s)
                if (k !in cached) out.add(WorkItem(ch, s, k))
                s++
            } else { ch++; s = 0 }
        }
        return out
    }

    /**
     * Cache budget (everything is free, so the phone's storage is the limit): keep total bytes under
     * [maxBytes] by evicting, in order, entries farthest from the chapter being listened to, oldest
     * use first. The current chapter is never touched. Returns the keys to delete.
     */
    fun evict(entries: List<Entry>, maxBytes: Long, keepChapter: Int): List<String> {
        val total = entries.sumOf { it.bytes }
        if (total <= maxBytes) return emptyList()
        val droppable = entries.filter { it.chapter != keepChapter }
            .sortedWith(compareByDescending<Entry> { kotlin.math.abs(it.chapter - keepChapter) }.thenBy { it.lastUsed })
        val out = ArrayList<String>()
        var freed = 0L
        for (e in droppable) {
            if (total - freed <= maxBytes) break
            out.add(e.key); freed += e.bytes
        }
        return out
    }
}
