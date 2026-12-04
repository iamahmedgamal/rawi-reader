package com.iamahmedgamal.reader.player

/**
 * Where downloaded paragraph audio lives on the device and when it is thrown away. Pure: the Android
 * side only supplies file sizes and deletes what this returns.
 *
 * Layout mirrors the Worker's paths (audio/{key[0:2]}/{key}.mp3) so a file can be found from a cache
 * key alone. Eviction is least-recently-used first, and the paragraphs of the chapter being read are
 * never evicted: deleting the audio of the sentence that is about to play would turn a cache hit into
 * a network round trip mid-chapter.
 */
object AudioFiles {

    fun path(key: String, ext: String = "mp3"): String = "audio/${key.take(2)}/$key.$ext"

    /** Word timings for a cached paragraph, stored beside its audio. */
    fun timingsPath(key: String): String = "audio/${key.take(2)}/$key.timings.json"

    /** Files to delete so the total fits [budget], oldest first. [sizes] is path -> bytes, oldest first. */
    fun evict(sizes: List<Pair<String, Long>>, budget: Long, keep: Set<String>): List<String> {
        var total = sizes.sumOf { it.second }
        if (total <= budget) return emptyList()
        val out = ArrayList<String>()
        for ((path, size) in sizes) { // callers pass oldest first
            if (total <= budget) break
            if (path in keep) continue
            out.add(path)
            total -= size
        }
        return out
    }

    /** True when a cached paragraph may be played: present on disk and not truncated by a killed download. */
    fun usable(sizeBytes: Long): Boolean = sizeBytes > 1024

    /** Where a partial download is written before it is renamed into place, so a kill never leaves a half file playable. */
    fun partialPath(key: String, ext: String = "mp3"): String = path(key, ext) + ".part"
}
