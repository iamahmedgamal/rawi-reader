package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.Json

/**
 * App side of the caching Worker. Pure: it builds request URLs/bodies, parses responses and takes a
 * [Transport] it never implements, so every rule is testable against a mock transport and the
 * Android HTTP implementation drops in later without touching this logic.
 *
 * Routes (worker/index.js): GET /manifest?book&page, POST /enqueue, GET /audio/{voice}/{k2}/{key}.{ext},
 * GET /timings?voice&key.
 */
interface Transport {
    fun get(url: String): String?
    fun post(url: String, body: String): String?

    /** Audio bytes for a cached paragraph; null when it cannot be fetched. */
    fun getBytes(url: String): ByteArray? = null
}

object ProxyClient {

    data class ParaStatus(val id: String, val present: Boolean)
    /** [key] and [ext] come back from the Worker so the app fetches exactly what was stored. */
    data class EnqueueResult(val id: String, val status: String, val key: String = "", val ext: String = "mp3")

    fun base(b: String): String = b.trimEnd('/')

    fun manifestUrl(baseUrl: String, book: String, page: Int): String =
        "${base(baseUrl)}/manifest?book=${urlEncode(book)}&page=$page"

    fun audioUrl(baseUrl: String, path: String): String = "${base(baseUrl)}/${path.trimStart('/')}"

    fun timingsUrl(baseUrl: String, voice: String, key: String): String =
        "${base(baseUrl)}/timings?voice=${urlEncode(voice)}&key=${urlEncode(key)}"

    /** Per-word timings for one cached paragraph, or null when the Worker has none for it. */
    fun timings(t: Transport, baseUrl: String, voice: String, key: String): List<WordTimings.Word>? {
        val body = t.get(timingsUrl(baseUrl, voice, key)) ?: return null
        return WordTimings.parse(body)
    }

    fun enqueueBody(book: String, page: Int, voice: String, settings: String, paragraphs: List<Pair<String, String>>, provider: String = "", client: String = ""): String {
        val items = paragraphs.joinToString(",") { (id, text) ->
            """{"id":"${Json.escape(id)}","text":"${Json.escape(text)}"}"""
        }
        val prov = if (provider.isBlank()) "" else """"provider":"${Json.escape(provider)}","""
        val who = if (client.isBlank()) "" else """"client":"${Json.escape(client)}","""
        return """{"book":"${Json.escape(book)}","page":$page,"voice":"${Json.escape(voice)}",$prov$who"settings":"${Json.escape(settings)}","paragraphs":[$items]}"""
    }

    /** Paragraph statuses for a page, or null when the Worker is unreachable or answers garbage. */
    fun manifest(t: Transport, baseUrl: String, book: String, page: Int): List<ParaStatus>? {
        val body = t.get(manifestUrl(baseUrl, book, page)) ?: return null
        val arr = Json.parse(body)?.obj()?.get("paragraphs")?.arr() ?: return null
        return arr.mapNotNull { v ->
            val o = v.obj() ?: return@mapNotNull null
            val id = o["id"]?.str() ?: return@mapNotNull null
            ParaStatus(id, (o["present"] as? Json.Value.Bool)?.v ?: false)
        }
    }

    /** Results of an enqueue call, or null when it failed. */
    fun enqueue(t: Transport, baseUrl: String, book: String, page: Int, voice: String, settings: String, paragraphs: List<Pair<String, String>>, provider: String = "", client: String = ""): List<EnqueueResult>? {
        val body = t.post("${base(baseUrl)}/enqueue", enqueueBody(book, page, voice, settings, paragraphs, provider, client)) ?: return null
        val arr = Json.parse(body)?.obj()?.get("results")?.arr() ?: return null
        return arr.mapNotNull { v ->
            val o = v.obj() ?: return@mapNotNull null
            val id = o["id"]?.str() ?: return@mapNotNull null
            EnqueueResult(id, o["status"]?.str() ?: "", o["key"]?.str() ?: "", o["ext"]?.str() ?: "mp3")
        }
    }

    /** Percent-encodes UTF-8 bytes; a book id or path with Arabic characters must still make a valid URL. */
    private fun urlEncode(s: String): String {
        val sb = StringBuilder(s.length)
        for (b in s.toByteArray(Charsets.UTF_8)) {
            val v = b.toInt() and 0xff
            val c = v.toChar()
            if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '-' || c == '_' || c == '.' || c == '~') sb.append(c)
            else sb.append('%').append(HEX[v ushr 4]).append(HEX[v and 0x0f])
        }
        return sb.toString()
    }

    private const val HEX = "0123456789ABCDEF"
}
