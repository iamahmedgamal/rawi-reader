package com.rawi.reader

import com.rawi.reader.data.model.Language
import com.rawi.reader.data.model.Mood
import com.rawi.reader.data.model.Sentence
import com.rawi.reader.data.model.VOICE_PROFILES
import com.rawi.reader.tts.EdgeTts
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Live check against the read-aloud service with the exact request the app builds.
 *
 * Off by default: it needs the network, and the service drops roughly one request in
 * three. CI runs it with RAWI_LIVE_TTS=1 so every build shows that the profile that
 * used to be silent now returns audio bytes.
 */
class LiveVoiceTest {

    private val text = "الولد فتح الباب بهدوء ودخل الحكاية من أولها."

    @Test
    fun youngManProfileReturnsAudioBytes() {
        assumeTrue("set RAWI_LIVE_TTS=1 to run the live check", System.getenv("RAWI_LIVE_TTS") == "1")
        val profile = VOICE_PROFILES.first { it.id == "young-man" }
        val sentence = Sentence(0, 0, 0, text, Language.ARABIC)
        val ssml = EdgeTts.buildSsml(text, profile, sentence, Mood.CALM, 1f)
        assertTrue("young-man must send its pitch in hertz: $ssml", ssml.contains("Hz'"))
        var got = 0
        for (attempt in 1..5) {
            got = fetchAudioBytes(ssml)
            println("live tts young-man attempt $attempt -> $got audio bytes")
            if (got > 0) break
            Thread.sleep(1_000)
        }
        assertTrue("the service returned no audio for young-man", got > 0)
    }

    private fun fetchAudioBytes(ssml: String): Int {
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
        val requestId = UUID.randomUUID().toString().replace("-", "")
        val url = EdgeTts.wssUrl(requestId, System.currentTimeMillis() / 1000)
        val done = CountDownLatch(1)
        var audio = 0
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(EdgeTts.configMessage(timestamp()))
                webSocket.send(EdgeTts.ssmlMessage(requestId, timestamp(), ssml))
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val data = bytes.toByteArray()
                if (data.size < 2) return
                val headerLength = ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)
                if (headerLength + 2 > data.size) return
                val header = String(data, 2, headerLength, Charsets.UTF_8)
                if (header.contains("Path:audio")) audio += data.size - 2 - headerLength
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text.contains("Path:turn.end")) done.countDown()
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                done.countDown()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                done.countDown()
            }
        }
        val builder = Request.Builder().url(url)
        EdgeTts.handshakeHeaders(UUID.randomUUID().toString().replace("-", "").uppercase())
            .forEach { (name, value) -> builder.header(name, value) }
        val socket = client.newWebSocket(builder.build(), listener)
        done.await(25, TimeUnit.SECONDS)
        runCatching { socket.cancel() }
        return audio
    }

    private fun timestamp(): String = java.text.SimpleDateFormat(
        "EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'",
        java.util.Locale.US,
    ).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date())
}
