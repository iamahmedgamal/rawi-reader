package com.rawi.reader.tts

/**
 * Shakir audio cache budget. A long book at several speeds/voices/moods
 * would otherwise grow forever. Pure logic, JVM-tested; ShakirEngine
 * applies the plan to real files.
 */
object CachePolicy {

    /** 512 MB of sentence audio (~48 kbps mp3: roughly 24 hours of voice). */
    const val MAX_CACHE_BYTES: Long = 512L * 1024 * 1024

    data class Entry(
        val name: String,
        val sizeBytes: Long,
        val lastModifiedMs: Long
    )

    /**
     * Names to delete, oldest first, until the total fits [capBytes].
     * [protectedNames] (e.g. the sentence about to play) are never
     * evicted, even if that leaves the cache above the cap.
     */
    fun planEviction(
        entries: List<Entry>,
        capBytes: Long = MAX_CACHE_BYTES,
        protectedNames: Set<String> = emptySet()
    ): List<String> {
        var total = entries.sumOf { it.sizeBytes }
        if (total <= capBytes) return emptyList()
        val evict = mutableListOf<String>()
        for (entry in entries.sortedBy { it.lastModifiedMs }) {
            if (total <= capBytes) break
            if (entry.name in protectedNames) continue
            evict += entry.name
            total -= entry.sizeBytes
        }
        return evict
    }
}
