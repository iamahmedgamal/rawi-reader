package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.Json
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
 * Synthesizes expressive neural speech via Microsoft's free Edge read-aloud WebSocket endpoint.
 *
 * Supports:
 * - Natural MSA, Egyptian Arabic, and English/Multilingual neural voices (zero API key, zero cost).
 * - Expressive prosody (rate, pitch, volume) per utterance/emotion.
 * - Real-time WordBoundary metadata parsed into [WordTimings.Word] for live word-by-word highlighting.
 * - Multi-character audiobook stitching ([synthesizeCast]): renders each narrator/character segment
 *   and seamlessly concatenates raw MPEG frames + offset word timings into a single continuous MP3.
 */
class EdgeTts(
    private val clock: () -> Double = { System.currentTimeMillis() / 1000.0 },
    private val timeoutSeconds: Long = 20,
    private val attempts: Int = 3,
    private val backoffMs: Long = 600,
    private val sleep: (Long) -> Unit = { Thread.sleep(it) },
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(timeoutSeconds, TimeUnit.SECONDS)
        .readTimeout(timeoutSeconds, TimeUnit.SECONDS)
        .build()

    fun synthesize(
        text: String,
        voice: String,
        ratePercent: Int = 0,
        pitchHz: Int = 0,
        volumePercent: Int = 0,
    ): NeuralSynth {
        val body = text.trim()
        if (body.isEmpty()) return NeuralSynth.Failed("empty text", false)
        var last: NeuralSynth.Failed? = null
        for (attempt in 0 until attempts.coerceAtLeast(1)) {
            if (attempt > 0) runCatching { sleep(backoffMs shl (attempt - 1)) }
            when (val r = once(body, voice, ratePercent, pitchHz, volumePercent)) {
                is NeuralSynth.Ok -> return r
                is NeuralSynth.Failed -> {
                    last = r
                    if (r.blocked || r.kind == KIND_REFUSED || r.kind == KIND_RATE || r.kind == KIND_NETWORK) return r
                }
            }
        }
        return last ?: NeuralSynth.Failed("no attempt", false)
    }

    /**
     * Synthesizes a multi-character / multi-expression cast plan into one seamless MP3 clip
     * with merged word-by-word timings across all character switches.
     */
    fun synthesizeCast(
        segments: List<CharacterCast.CastSegment>,
        baseRatePercent: Int = 0,
    ): NeuralSynth {
        val valid = segments.filter { it.text.isNotBlank() }
        if (valid.isEmpty()) return NeuralSynth.Failed("empty cast", false)
        if (valid.size == 1) {
            val s = valid[0]
            return synthesize(
                text = s.text,
                voice = s.voiceId,
                ratePercent = (baseRatePercent + s.rateOffsetPercent).coerceIn(-40, 50),
                pitchHz = s.pitchHz,
                volumePercent = s.volumeOffsetPercent,
            )
        }

        val combinedAudio = java.io.ByteArrayOutputStream()
        val combinedTimings = ArrayList<WordTimings.Word>()
        var timeOffsetMs = 0

        for ((index, seg) in valid.withIndex()) {
            if (index > 0) runCatching { sleep(120) }
            val res = synthesize(
                text = seg.text,
                voice = seg.voiceId,
                ratePercent = (baseRatePercent + seg.rateOffsetPercent).coerceIn(-40, 50),
                pitchHz = seg.pitchHz,
                volumePercent = seg.volumeOffsetPercent,
            )
            when (res) {
                is NeuralSynth.Failed -> return res
                is NeuralSynth.Ok -> {
                    val rawFrames = stripId3(res.mp3)
                    combinedAudio.write(rawFrames)
                    val segDurationMs = estimateMp3DurationMs(rawFrames, res.timings)
                    for (w in res.timings) {
                        combinedTimings.add(
                            WordTimings.Word(
                                text = w.text,
                                startMs = timeOffsetMs + w.startMs,
                                endMs = timeOffsetMs + w.endMs,
                            )
                        )
                    }
                    timeOffsetMs += segDurationMs
                }
            }
        }
        val bytes = combinedAudio.toByteArray()
        if (bytes.isEmpty()) return NeuralSynth.Failed("empty stitched audio", false, KIND_EMPTY)
        return NeuralSynth.Ok(bytes, combinedTimings)
    }

    private fun once(
        body: String,
        voice: String,
        ratePercent: Int,
        pitchHz: Int,
        volumePercent: Int,
    ): NeuralSynth {
        val token = EdgeToken.token(clock())
        val url = "$WSS?TrustedClientToken=$TRUSTED" +
            "&Sec-MS-GEC=$token&Sec-MS-GEC-Version=$GEC_VERSION&ConnectionId=${UUID.randomUUID().toString().replace("-", "")}"

        val audio = java.io.ByteArrayOutputStream()
        val timings = ArrayList<WordTimings.Word>()
        val done = CountDownLatch(1)
        val failure = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val blocked = java.util.concurrent.atomic.AtomicBoolean(false)
        val opened = java.util.concurrent.atomic.AtomicBoolean(false)
        val turnEnded = java.util.concurrent.atomic.AtomicBoolean(false)
        val kind = java.util.concurrent.atomic.AtomicReference("other")
        val retryAfter = java.util.concurrent.atomic.AtomicReference<Long?>(null)

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Origin", ORIGIN)
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Accept-Encoding", "gzip, deflate, br, zstd")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Accept", "*/*")
            .header("Cookie", "muid=" + MUID)
            .build()

        val socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                opened.set(true)
                webSocket.send(configFrame())
                webSocket.send(ssmlFrame(body, voice, ratePercent, pitchHz, volumePercent))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text.contains("Path:audio.metadata")) {
                    parseWordBoundary(text)?.let { synchronized(timings) { timings.addAll(it) } }
                } else if (text.contains("Path:turn.end")) {
                    turnEnded.set(true)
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

            // The empty answer arrives as a close, not as a failure. Without these two the request
            // sat on the read timeout for 20 seconds and then blamed the network.
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                if (!turnEnded.get()) {
                    if (failure.compareAndSet(null, "closed before audio ($code)")) {
                        kind.set(KIND_CLOSED)
                        done.countDown()
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!turnEnded.get()) {
                    if (failure.compareAndSet(null, "closed before audio ($code)")) {
                        kind.set(KIND_CLOSED)
                        done.countDown()
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val code = response?.code ?: 0
                blocked.set(code == 401 || code == 403 || code == 429)
                kind.set(
                    when {
                        code == 403 || code == 401 -> KIND_REFUSED
                        code == 429 -> KIND_RATE
                        // no HTTP answer at all: the socket never came up, or died mid-flight
                        response == null -> if (opened.get()) KIND_CLOSED else KIND_NETWORK
                        else -> KIND_SERVER
                    }
                )
                retryAfter.set(response?.header("Retry-After")?.trim()?.toLongOrNull())
                failure.compareAndSet(null, "http $code ${t.message ?: t::class.java.simpleName}")
                done.countDown()
            }
        })

        val finished = done.await(timeoutSeconds, TimeUnit.SECONDS)
        if (!finished) {
            socket.cancel()
            return NeuralSynth.Failed("timed out", false, KIND_TIMEOUT)
        }
        val bytes = audio.toByteArray()
        // Audio without turn.end is a truncated sentence: ask again rather than hand the player
        // half a paragraph.
        if (bytes.isEmpty() || !turnEnded.get()) {
            val why = failure.get() ?: if (bytes.isEmpty()) "no audio" else "truncated"
            val k = kind.get().let { if (it == "other") (if (bytes.isEmpty()) KIND_EMPTY else KIND_CLOSED) else it }
            return NeuralSynth.Failed(why, blocked.get(), k, retryAfter.get())
        }
        val finalTimings = synchronized(timings) { timings.toList() }
        return NeuralSynth.Ok(bytes, finalTimings)
    }

    private fun configFrame(): String =
        "X-Timestamp:${timestamp()}\r\n" +
            "Content-Type:application/json; charset=utf-8\r\n" +
            "Path:speech.config\r\n\r\n" +
            "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":" +
            "{\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"true\"}," +
            "\"outputFormat\":\"$OUTPUT_FORMAT\"}}}}"

    private fun ssmlFrame(
        text: String,
        voice: String,
        ratePercent: Int,
        pitchHz: Int = 0,
        volumePercent: Int = 0,
    ): String {
        val rate = formatSigned(ratePercent, "%")
        val pitch = formatSigned(pitchHz, "Hz")
        val volume = formatSigned(volumePercent, "%")
        // xml:lang is a language tag, never the voice id. With the id there the service accepts the frame
        // and answers nothing at all: no audio, no turn.end, no error, just the socket going quiet until
        // the timeout. Measured against the endpoint on 2026-12-09: xml:lang="ar-EG-ShakirNeural" -> 0
        // bytes and no turn.end; xml:lang="ar-EG" -> 23,904 bytes and a clean turn.end.
        val lang = voice.split("-").take(2).joinToString("-").ifBlank { "ar-EG" }
        val ssml = "<speak version=\"1.0\" xmlns=\"http://www.w3.org/2001/10/synthesis\" xml:lang=\"$lang\">" +
            "<voice name=\"$voice\"><prosody rate=\"$rate\" pitch=\"$pitch\" volume=\"$volume\">${escape(text)}</prosody></voice></speak>"
        return "X-RequestId:${UUID.randomUUID()}\r\n" +
            "Content-Type:application/ssml+xml\r\n" +
            "X-Timestamp:${timestamp()}Z\r\n" +
            "Path:ssml\r\n\r\n" + ssml
    }

    private fun timestamp(): String = TIME_FORMAT.format(java.util.Date())

    companion object {
        const val VOICE_AUTO = CharacterCast.Voices.AUTO
        const val VOICE_SHAKIR = CharacterCast.Voices.EGY_MALE_1
        const val VOICE_SALMA = CharacterCast.Voices.EGY_FEMALE_1
        const val VOICE_HAMED = CharacterCast.Voices.MSA_MALE_1
        const val VOICE_ZARIYAH = CharacterCast.Voices.MSA_FEMALE_1
        const val VOICE_ANDREW = CharacterCast.Voices.EN_MALE_1
        const val VOICE_AVA = CharacterCast.Voices.EN_FEMALE_1

        /** Kinds a caller can branch on. Only REFUSED and RATE mean "stop asking". */
        const val KIND_CLOSED = "closed"
        const val KIND_TIMEOUT = "timeout"
        const val KIND_EMPTY = "empty"
        const val KIND_NETWORK = "network"
        const val KIND_REFUSED = "refused"
        const val KIND_RATE = "rate"
        const val KIND_SERVER = "server"

        private val MUID = java.util.UUID.randomUUID().toString().replace("-", "").uppercase()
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

        fun formatSigned(value: Int, unit: String): String =
            if (value >= 0) "+$value$unit" else "$value$unit"

        fun escape(text: String): String = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

        /** Parses Edge TTS `Path:audio.metadata` WordBoundary frames into [WordTimings.Word] entries. */
        fun parseWordBoundary(frame: String): List<WordTimings.Word>? {
            val sep = frame.indexOf("\r\n\r\n")
            if (sep < 0) return null
            val jsonStr = frame.substring(sep + 4).trim()
            if (jsonStr.isEmpty()) return null
            val root = Json.parse(jsonStr)?.obj() ?: return null
            val meta = root["Metadata"]?.arr() ?: return null
            val out = ArrayList<WordTimings.Word>()
            for (item in meta) {
                val obj = item.obj() ?: continue
                if (obj["Type"]?.str() != "WordBoundary") continue
                val data = obj["Data"]?.obj() ?: continue
                val offsetTicks = (data["Offset"] as? Json.Value.Num)?.v?.toLong() ?: continue
                val durTicks = (data["Duration"] as? Json.Value.Num)?.v?.toLong() ?: 0L
                val wordText = data["text"]?.obj()?.get("Text")?.str()?.trim().orEmpty()
                if (wordText.isEmpty()) continue
                val startMs = (offsetTicks / 10_000L).toInt()
                val endMs = ((offsetTicks + durTicks) / 10_000L).toInt().coerceAtLeast(startMs)
                out.add(WordTimings.Word(wordText, startMs, endMs))
            }
            return out.ifEmpty { null }
        }

        /** Strips leading ID3v2 tag if present so raw MPEG frames concatenate cleanly. */
        fun stripId3(mp3: ByteArray): ByteArray {
            if (mp3.size < 10) return mp3
            if (mp3[0] == 'I'.code.toByte() && mp3[1] == 'D'.code.toByte() && mp3[2] == '3'.code.toByte()) {
                val size = ((mp3[6].toInt() and 0x7F) shl 21) or
                    ((mp3[7].toInt() and 0x7F) shl 14) or
                    ((mp3[8].toInt() and 0x7F) shl 7) or
                    (mp3[9].toInt() and 0x7F)
                val start = 10 + size
                if (start in 10 until mp3.size) return mp3.copyOfRange(start, mp3.size)
            }
            return mp3
        }

        /** Estimates duration of a 48 kbps mono MP3 segment in milliseconds (exact for CBR 48kbps = 6 bytes/ms). */
        fun estimateMp3DurationMs(mp3: ByteArray, timings: List<WordTimings.Word>): Int {
            val fromBitrate = (mp3.size.toLong() * 8L / 48L).toInt()
            val fromTimings = timings.maxOfOrNull { it.endMs } ?: 0
            return maxOf(fromBitrate, fromTimings)
        }
    }
}
