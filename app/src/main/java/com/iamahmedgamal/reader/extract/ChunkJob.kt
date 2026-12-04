package com.iamahmedgamal.reader.extract

/**
 * Resumable chunked job state (background OCR, pre-render, long imports), own implementation of
 * @Voice's partial/complete chunk states. Pure; the worker persists encode() after every chunk so a
 * killed job resumes exactly where it stopped.
 */
data class ChunkJob(val total: Int, val done: Set<Int> = emptySet()) {
    val complete: Boolean get() = total > 0 && done.size >= total
    val partial: Boolean get() = done.isNotEmpty() && !complete

    /** Next chunk index to work on, lowest first; null when the job is complete (or empty). */
    fun next(): Int? = (0 until total).firstOrNull { it !in done }

    fun markDone(i: Int): ChunkJob = if (i in 0 until total) copy(done = done + i) else this

    /** "1,3,4/8" */
    fun encode(): String = "${done.sorted().joinToString(",")}/$total"

    companion object {
        fun decode(s: String): ChunkJob? {
            val i = s.lastIndexOf('/')
            if (i < 0) return null
            val total = s.substring(i + 1).toIntOrNull() ?: return null
            val done = s.substring(0, i).split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 0 until total }.toSet()
            return ChunkJob(total, done)
        }
    }
}
