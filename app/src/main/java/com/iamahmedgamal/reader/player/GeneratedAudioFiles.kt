package com.iamahmedgamal.reader.player

import java.io.File

/** Derived local speech is not book data. Keep it in the evictable cache, scoped to each book,
 * never in an unbounded permanent global folder. Old research cache is not silently deleted. */
object GeneratedAudioFiles {
    const val BUDGET = 256L * 1024 * 1024
    fun root(cacheDir: File) = File(cacheDir, "reader-audio")
    fun book(cacheDir: File, id: String): File {
        require(id.matches(Regex("[a-zA-Z0-9_-]+")))
        return File(root(cacheDir), id)
    }
    private fun timings(wav: File) = File(wav.parentFile, wav.name + ".timings.json")

    /** Remove only generated WAV/timing pairs in this managed root. Keep the clip being returned
     * to the player; older material can be rendered again entirely offline. */
    fun prune(cacheDir: File, keep: File, budget: Long = BUDGET) {
        val root = root(cacheDir)
        if (!root.exists()) return
        val wavs = root.walkTopDown().filter { it.isFile && it.name.endsWith(".wav") }
            .sortedBy { it.lastModified() }.toList()
        val sizes = wavs.map { it.absolutePath to (it.length() + timings(it).length()) }
        val evict = AudioFiles.evict(sizes, budget, setOf(keep.absolutePath))
        for (path in evict) {
            val wav = File(path)
            if (wav.delete()) timings(wav).delete()
        }
    }
    fun deleteBook(cacheDir: File, id: String) { book(cacheDir, id).deleteRecursively() }
}
