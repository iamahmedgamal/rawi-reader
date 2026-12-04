package com.iamahmedgamal.reader.player

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Android implementation of [Transport] for the caching Worker. Thin on purpose: all decisions live
 * in ProxyClient (pure, tested); this only moves bytes. Any failure returns null, which ProxyClient
 * treats as "no answer" and the provider policy falls back from, so a dead network never crashes
 * playback or blocks the sentence being read.
 *
 * No key is ever sent from the app: the Worker holds the provider credentials.
 */
class HttpTransport(
    private val baseUrl: String = "",
    private val timeoutMs: Int = 8_000,
    private val userAgent: String = "Rawi/1",
) : Transport {

    override fun get(url: String): String? = request(url, "GET", null)

    override fun post(url: String, body: String): String? = request(url, "POST", body)

    override fun getBytes(url: String): ByteArray? {
        val target = if (url.startsWith("http")) url else ProxyClient.base(baseUrl) + "/" + url.trimStart('/')
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(target).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs * 3 // audio is bigger than a JSON answer
                setRequestProperty("user-agent", userAgent)
            }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.use { it.readBytes() }
        } catch (e: IOException) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun request(url: String, method: String, body: String?): String? {
        val target = if (url.startsWith("http")) url else ProxyClient.base(baseUrl) + "/" + url.trimStart('/')
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(target).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("user-agent", userAgent)
                if (body != null) {
                    doOutput = true
                    setRequestProperty("content-type", "application/json; charset=utf-8")
                }
            }
            if (body != null) conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
