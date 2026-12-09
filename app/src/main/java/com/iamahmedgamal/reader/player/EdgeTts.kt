package com.iamahmedgamal.reader.player

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Reads a paragraph through Microsoft's Edge read-aloud endpoint, the same neural voices the phone's
 * assistant uses (Shakir, Hamed). No account, no key, no server in between: the token is computed on
 * the device by [EdgeToken] and the audio comes back as mp3 bytes over one WebSocket.
 *
 * This endpoint is unofficial. It can start refusing the token, throttling, or disappear, so every
 * outcome is reported instead of thrown, and a caller that hears [NeuralSynth.Failed.blocked] must stop asking
 * for a while rather than retry per sentence.
 */
class EdgeTts(
    private val clock: () -> Double = { System.currentTimeMillis() / 1000.0 },
    private val timeoutSeconds: Long = 20,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(timeoutSeconds, TimeUnit.SECONDS)
        .readTimeout(timeoutSeconds, TimeUnit.SECONDS)
        .build()

    fun synthesize(text: String, voice: String, ratePercent: Int = 0): NeuralSynth {
        val body = text.trim()
        if (body.isEmpty()) return NeuralSynth.Failed("empty text", false)
        val token = EdgeToken.token(clock())
        val url = "$WSS?TrustedClientToken=$TRUSTED" +
            "&Sec-MS-GEC=$token&Sec-MS-GEC-Version=$GEC_VERSION&ConnectionId=${UUID.randomUUID().toString().replace("-", "")}"

        val audio = java.io.ByteArrayOutputStream()
        val done = CountDownLatch(1)
        val failure = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val blocked = java.util.concurrent.atomic.AtomicBoolean(false)
        val kind = java.util.concurrent.atomic.AtomicReference("other")
        val retryAfter = java.util.concurrent.atomic.AtomicReference<Long?>(null)

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Origin", ORIGIN)
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .build()

        val socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(configFrame())
                webSocket.send(ssmlFrame(body, voice, ratePercent))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text.contains("Path:turn.end")) {
                    webSocket.close(1000, null)
                    done.countDown()
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val data = bytes.toByteArray()
                if (data.size <= 2) return
                val headerLen = ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)
                if (headerLen + 2 > data.size) return
                val header = String(data, 2, headerLen, Charsets.UTF_8)
                if (header.contains("Path:audio")) audio.write(data, 2 + headerLen, data.size - 2 - headerLen)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val code = response?.code ?: 0
                blocked.set(code == 401 || code == 403 || code == 429 || code >= 500)
                kind.set(
                    when {
                        code == 403 || code == 401 -> "refused"
                        code == 429 -> "rate"
                        else -> "other"
                    }
                )
                retryAfter.set(response?.header("Retry-After")?.trim()?.toLongOrNull())
                failure.set("http $code ${t.message ?: t::class.java.simpleName}")
                done.countDown()
            }
        })

        val finished = done.await(timeoutSeconds, TimeUnit.SECONDS)
        if (!finished) {
            socket.cancel()
            return NeuralSynth.Failed("timed out", false, "timeout")
        }
        val bytes = audio.toByteArray()
        if (bytes.isEmpty()) {
            return NeuralSynth.Failed(failure.get() ?: "no audio", blocked.get(), kind.get(), retryAfter.get())
        }
        return NeuralSynth.Ok(bytes)
    }

    private fun configFrame(): String =
        "X-Timestamp:${timestamp()}\r\n" +
            "Content-Type:application/json; charset=utf-8\r\n" +
            "Path:speech.config\r\n\r\n" +
            "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":" +
            "{\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"false\"}," +
            "\"outputFormat\":\"$OUTPUT_FORMAT\"}}}}"

    private fun ssmlFrame(text: String, voice: String, ratePercent: Int): String {
        val rate = if (ratePercent == 0) "+0%" else (if (ratePercent > 0) "+" else "") + "$ratePercent%"
        // xml:lang is a language tag, never the voice id. With the id there the service accepts the frame
        // and answers nothing at all: no audio, no turn.end, no error, just the socket going quiet until
        // the timeout. Measured against the endpoint on 2026-12-09: xml:lang="ar-EG-ShakirNeural" -> 0
        // bytes and no turn.end; xml:lang="ar-EG" -> 23,904 bytes and a clean turn.end.
        val lang = voice.split("-").take(2).joinToString("-").ifBlank { "ar-EG" }
        val ssml = "<speak version=\"1.0\" xmlns=\"http://www.w3.org/2001/10/synthesis\" xml:lang=\"$lang\">" +
            "<voice name=\"$voice\"><prosody rate=\"$rate\" pitch=\"+0Hz\">${escape(text)}</prosody></voice></speak>"
        return "X-RequestId:${UUID.randomUUID()}\r\n" +
            "Content-Type:application/ssml+xml\r\n" +
            "X-Timestamp:${timestamp()}Z\r\n" +
            "Path:ssml\r\n\r\n" + ssml
    }

    private fun timestamp(): String = TIME_FORMAT.format(java.util.Date())

    companion object {
        const val VOICE_SHAKIR = "ar-EG-ShakirNeural"
        const val VOICE_HAMED = "ar-SA-HamedNeural"

        private const val TRUSTED = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
        private const val GEC_VERSION = "2-143.0.3650.75"
        private const val WSS = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1"
        private const val ORIGIN = "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold"
        private const val OUTPUT_FORMAT = "audio-24khz-48kbitrate-mono-mp3"
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/143.0.0.0 Safari/537.36 Edg/143.0.0.0"
        private val TIME_FORMAT = java.text.SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }

        fun escape(text: String): String = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }
}
