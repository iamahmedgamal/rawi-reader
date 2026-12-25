package com.iamahmedgamal.reader.player

/** Resume a local rendered WAV from a conservative word boundary. Timing estimates are not exact
 * alignment; repeat the current/previous word rather than risk skipping text. If language/number
 * replacements changed token count or the timing file is malformed, restart this sentence safely. */
object ClipResume {
    private fun words(text: String) = Regex("\\S+").findAll(text).map { it.range }.toList()
    private fun valid(text: String, timings: List<WordTimings.Word>?): List<IntRange>? {
        val slots = words(text)
        if (timings.isNullOrEmpty() || timings.size != slots.size) return null
        if (timings.any { it.startMs < 0 || it.endMs < it.startMs } ||
            timings.zipWithNext().any { (a, b) -> b.startMs < a.startMs }) return null
        return slots
    }
    /** Current position in the original sentence, deliberately one word early when uncertain. */
    fun charAt(text: String, timings: List<WordTimings.Word>?, atMs: Int): Int? {
        val slots = valid(text, timings) ?: return null
        val index = WordTimings.indexAt(timings!!, atMs)
        if (index < 0) return 0
        return slots[(index - 1).coerceAtLeast(0)].first
    }
    fun seekMs(text: String, timings: List<WordTimings.Word>?, savedChar: Int): Int {
        val slots = valid(text, timings) ?: return 0
        if (savedChar <= 0 || savedChar >= text.length) return 0
        val index = slots.indexOfLast { it.first <= savedChar }.coerceAtLeast(0)
        return timings!![index].startMs.coerceAtLeast(0)
    }
}
