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
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Writes real audio through the exact request the app sends: EdgeTts.buildSsml with the profile and
 * the sentence language, EdgeTts.wssUrl, EdgeTts.handshakeHeaders, EdgeTts.configMessage and
 * EdgeTts.ssmlMessage, over the same websocket. Off unless RAWI_SAMPLES_DIR is set.
 *
 * This proves the service returns audio for each case. It does NOT prove Android's MediaPlayer
 * plays it — that needs a device or an emulator.
 */
class VoiceSampleTest {

    private val msa = "في صباح هادئ، جلس الكاتب إلى مكتبه القديم يقرأ صفحات لم يقرأها من سنوات. " +
        "كانت الكلمات تصل إليه بصوت خافت، كأنها تعود من مكان بعيد."
    private val egyptian = "قعد على القهوة اللي على الناصية، طلب شاي وفضل يتفرج على الناس. " +
        "حد جاله وقاله: إيه الأخبار؟ ضحك وقال: الدنيا ماشية، والحمد لله."
    private val english = "On a quiet morning the writer sat at his old desk and read pages he had " +
        "not opened in years. The words reached him in a low voice, as if coming back from far away."

    // 100+ words with numbers, a comma list and parentheses: the shape that exposes bad pauses,
    // mis-read numbers and repeated clauses.
    private val longText = "في سنة 1948، وبعد ثلاث سنوات من الحرب (التي انتهت في 1945)، " +
        "قرر الكاتب أن يكتب عن مدينته التي غادرها وهو في الثانية والعشرين من عمره. " +
        "قال: عدت بعد 17 عامًا، ووجدت الشارع نفسه، والباب نفسه، والنافذة نفسها، " +
        "لكن الناس كانوا قد تغيروا. جلس على المقهى القديم، وطلب شايًا وقهوة، " +
        "ثم فتح دفتره وكتب: لا شيء يعود كما كان، ولا شيء يذهب تمامًا. " +
        "في تلك الليلة قرأ 40 صفحة، وكتب 12 سطرًا، ولم ينم إلا ساعتين. " +
        "وفي الصباح، حين فتح النافذة على الميدان، أدرك أن الحكاية لم تبدأ بعد، " +
        "وأن كل ما كتبه حتى الآن لم يكن إلا مقدمة لشيء أكبر، شيء لم يعرف له اسمًا بعد."

    @Test
    fun writeLongSentenceSamples() {
        val dir = System.getenv("RAWI_SAMPLES_DIR")
        assumeTrue("set RAWI_SAMPLES_DIR to write the samples", !dir.isNullOrBlank())
        val out = File(dir!!).apply { mkdirs() }
        val cases = listOf(
            "rawi-long-shakir" to VOICE_PROFILES.first { it.id == "shakir" },
            "rawi-long-hamed" to VOICE_PROFILES.first { it.id == "hamed" },
        )
        for ((name, profile) in cases) {
            if (File(out, "$name.mp3").exists() && File(out, "$name.mp3").length() > 5000) {
                println("$name already written, skipping")
                continue
            }
            val sentence = Sentence(0, 0, 0, longText, Language.ARABIC)
            val ssml = EdgeTts.buildSsml(longText, profile, sentence, Mood.CALM, 1f)
            var bytes: ByteArray? = null
            for (attempt in 1..10) {
                bytes = fetch(ssml)
                if (bytes != null && bytes.isNotEmpty()) {
                    println("$name attempt $attempt -> ${bytes.size} bytes")
                    break
                }
                Thread.sleep(1_000)
            }
            assertTrue("$name: no audio", bytes != null && bytes.isNotEmpty())
            File(out, "$name.mp3").writeBytes(bytes!!)
        }
    }

    @Test
    fun writeSixSamples() {
        val dir = System.getenv("RAWI_SAMPLES_DIR")
        assumeTrue("set RAWI_SAMPLES_DIR to write the samples", !dir.isNullOrBlank())
        val out = File(dir!!).apply { mkdirs() }
        val shakir = VOICE_PROFILES.first { it.id == "shakir" }
        val salma = VOICE_PROFILES.first { it.id == "salma" }
        val cases = listOf(
            Triple("rawi-shakir-msa", shakir, msa to Language.ARABIC),
            Triple("rawi-shakir-egyptian", shakir, egyptian to Language.ARABIC),
            Triple("rawi-shakir-english", shakir, english to Language.ENGLISH),
            Triple("rawi-salma-msa", salma, msa to Language.ARABIC),
            Triple("rawi-salma-egyptian", salma, egyptian to Language.ARABIC),
            Triple("rawi-salma-english", salma, english to Language.ENGLISH),
        )
        for ((name, profile, textAndLang) in cases) {
            if (File(out, "$name.mp3").exists() && File(out, "$name.mp3").length() > 5000) {
                println("$name already written, skipping")
                continue
            }
            val (text, language) = textAndLang
            val sentence = Sentence(0, 0, 0, text, language)
            val ssml = EdgeTts.buildSsml(text, profile, sentence, Mood.CALM, 1f)
            val voice = EdgeTts.voiceFor(profile, sentence)
            println("$name voice=$voice pitch=${EdgeTts.pitchHz(profile, Mood.CALM, voice)}")
            var bytes: ByteArray? = null
            for (attempt in 1..10) {
                bytes = fetch(ssml)
                if (bytes != null && bytes.isNotEmpty()) {
                    println("$name attempt $attempt -> ${bytes.size} bytes")
                    break
                }
                println("$name attempt $attempt -> nothing, retrying")
                Thread.sleep(1_000)
            }
            assertTrue("$name: the service returned no audio", bytes != null && bytes.isNotEmpty())
            File(out, "$name.mp3").writeBytes(bytes!!)
        }
        assertTrue(out.listFiles()!!.size >= 6)
    }

    private fun fetch(ssml: String): ByteArray? {
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .build()
        val requestId = UUID.randomUUID().toString().replace("-", "")
        val url = EdgeTts.wssUrl(requestId, System.currentTimeMillis() / 1000)
        val done = CountDownLatch(1)
        val audio = java.io.ByteArrayOutputStream()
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
                if (String(data, 2, headerLength, Charsets.UTF_8).contains("Path:audio")) {
                    audio.write(data, 2 + headerLength, data.size - 2 - headerLength)
                }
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
        done.await(40, TimeUnit.SECONDS)
        runCatching { socket.cancel() }
        return audio.toByteArray().takeIf { it.isNotEmpty() }
    }

    private fun timestamp(): String = java.text.SimpleDateFormat(
        "EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'",
        java.util.Locale.US,
    ).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date())
}
