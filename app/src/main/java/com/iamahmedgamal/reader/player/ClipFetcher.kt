package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.Paragraphs

/**
 * Fetches paragraph audio from the caching Worker and puts it where playback looks for it.
 *
 * Pure: the network side is [Transport] (already injected everywhere) and the disk side is two
 * lambdas, so the whole sequence is tested with a fake transport and a map pretending to be a
 * filesystem. A download is written under the ".part" name and only renamed when it is complete, so
 * a killed download can never leave a half file that playback would treat as usable.
 *
 * The Worker's paths and the app's local paths differ only by the voice directory, and the cache key
 * already contains the voice, so two voices reading the same text cannot collide.
 */
class ClipFetcher(
    private val baseUrl: String,
    private val voice: String,
    private val settings: String,
    private val transport: Transport,
    private val write: (String, ByteArray) -> Unit,
    private val rename: (String, String) -> Unit,
    private val exists: (String) -> Boolean,
    private val provider: String = "",
    /** Random install id so the Worker can count generation per user; never a name or account. */
    private val clientId: String = "",
) {
    /** What happened for one paragraph. [reason] is for logs and the UI, never for control flow. */
    data class Result(val paraId: String, val key: String, val ext: String, val stored: Boolean, val reason: String)

    /** The Worker handles five paragraphs per request; asking for more would silently drop the rest. */
    private val maxPerCall = 5

    fun fetch(book: String, page: Int, paras: List<Paragraphs.Para>): List<Result> {
        if (voice.isBlank()) return emptyList()
        val batch = paras.take(maxPerCall)
        if (batch.isEmpty()) return emptyList()
        val out = LinkedHashMap<String, Result>()
        val missing = ArrayList<Pair<Paragraphs.Para, String>>()

        for (p in batch) {
            val key = AudioCache.key(voice, settings, p.text)
            val have = listOf("ogg", "mp3").firstOrNull { exists(AudioFiles.path(key, it)) }
            if (have != null) out[p.id] = Result(p.id, key, have, true, "cached")
            else missing.add(p to key)
        }
        if (missing.isEmpty()) return out.values.toList()

        val asked = missing.map { (p, _) -> p.id to p.text }
        val results = ProxyClient.enqueue(transport, baseUrl, book, page, voice, settings, asked, provider, clientId)
            ?: run {
                for ((p, key) in missing) out[p.id] = Result(p.id, key, "", false, "worker unreachable")
                return out.values.toList()
            }

        for ((p, key) in missing) {
            val r = results.firstOrNull { it.id == p.id }
            if (r == null) { out[p.id] = Result(p.id, key, "", false, "no answer for this paragraph"); continue }
            if (r.status != "generated" && r.status != "cached") {
                out[p.id] = Result(p.id, key, r.ext, false, r.status); continue
            }
            val ext = if (r.ext.isBlank()) "ogg" else r.ext
            val url = ProxyClient.audioUrl(baseUrl, AudioCache.path(voice, key, ext))
            val bytes = transport.getBytes(url)
            if (bytes == null || !AudioFiles.usable(bytes.size.toLong())) {
                out[p.id] = Result(p.id, key, ext, false, "download failed"); continue
            }
            val partial = AudioFiles.partialPath(key, ext)
            write(partial, bytes)
            rename(partial, AudioFiles.path(key, ext))
            saveTimings(key)
            out[p.id] = Result(p.id, key, ext, true, r.status)
        }
        return out.values.toList()
    }

    /** Timings are a bonus: a paragraph without them plays, it just cannot highlight word by word. */
    private fun saveTimings(key: String) {
        val body = runCatching { transport.get(ProxyClient.timingsUrl(baseUrl, voice, key)) }.getOrNull() ?: return
        if (body.isBlank() || WordTimings.parse(body) == null) return
        write(AudioFiles.timingsPath(key), body.toByteArray(Charsets.UTF_8))
    }

    /**
     * Fetch a longer run of paragraphs in Worker-sized batches of [maxPerCall]. Stops at the first
     * batch where the Worker is unreachable or rate limiting, so a dead or spent endpoint costs one
     * request instead of one per batch. Results keep paragraph order.
     */
    fun fetchAhead(book: String, page: Int, paras: List<Paragraphs.Para>, maxParas: Int = 15): List<Result> {
        val out = ArrayList<Result>()
        for (batch in paras.take(maxParas).chunked(maxPerCall)) {
            val got = fetch(book, page, batch)
            out.addAll(got)
            if (got.isNotEmpty() && got.none { it.stored } && got.any { isBlocked(it.reason) }) break
        }
        return out
    }

    companion object {
        // word starts only: "generated" contains "rate" and must not count
        private val BLOCKED = Regex("""\b(rate|quota|throttl|429|user_capped)""")

        /** Reasons that mean "stop asking for now": unreachable, rate limited or quota spent. */
        fun isBlocked(reason: String): Boolean {
            val r = reason.lowercase()
            return r == "worker unreachable" || BLOCKED.containsMatchIn(r)
        }
    }
}
