package com.rawi.reader.tts

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.rawi.reader.data.model.EngineStatus
import com.rawi.reader.data.model.EngineType
import com.rawi.reader.data.model.Mood
import com.rawi.reader.data.model.Sentence
import com.rawi.reader.data.model.defaultVoiceProfile
import com.rawi.reader.data.model.VoiceProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL

/**
 * Layer (c): Audar-TTS-V1-Flash — the expressive Arabic-first model.
 *
 * Facts verified from the Audar repo + Hugging Face (2026-12-02):
 *  - Flash: 0.55B params, GGUF Q4_K_M / Q5_K_M / Q8_0, Q4 runs in < 0.5 GB.
 *  - License: AudarAI Open License v1.0 — free for commercial use.
 *  - 8 expression tags: laughs, curious, excited, sighs, exhales,
 *    mischievously, whispers, sarcastic.
 *  - 6 ready synthetic voices (voices/registry.json): demo_male_1
 *    (warm, confident), demo_male_2 (soft, intimate), demo_male_3
 *    (bright, curious), demo_female_1 (vibrant, joyful), demo_female_2
 *    (velvety, playful), demo_female_3 (airy, dreamy). They are
 *    interpolations of multiple speakers and resemble NO real individual.
 *  - NO diacritization step: "raw text in, no diacritization step to fail
 *    on diacritic-free input". Dialect coverage comes from data.
 *  - Voice cloning is for CONSENTED voices only. This app never clones a
 *    real person's voice — it only uses the 6 shipped synthetic profiles.
 *
 * v1 status — interface READY, runtime NOT YET BUNDLED:
 *  1. The GGUF file downloads on demand (see downloadModel).
 *  2. Inference needs libllama.so built for Android from llama.cpp — not
 *     bundled yet (see README § Audar). Until it is built, status() reports
 *     EXPERIMENTAL and playback falls back to Piper / system TTS.
 *  3. Each synthetic voice needs its reference clip + transcript as
 *     zero-shot conditioning; clips download from the registry, transcripts
 *     come from the Voice Gallery on the model card.
 *
 * Nothing here is faked: if Audar is not ready, the app says so and
 * stops — it does not silently read in a different voice.
 */
class AudarEngine(private val appContext: Context) : TtsEngine {

    override val type: EngineType = EngineType.AUDAR

    private var voiceProfile: VoiceProfile = defaultVoiceProfile()

    data class DeviceCheck(
        val capable: Boolean,
        val reasons: List<String>
    )

    data class BenchmarkResult(
        val ready: Boolean,
        val detail: String,
        val tokensPerSecond: Double? = null,
        val firstAudioMs: Long? = null
    )

    companion object {
        const val HF_REPO = "https://huggingface.co/audarai/Audar-TTS-V1-Flash/resolve/main"
        const val Q4_FILE = "Audar-TTS-V1-Flash-Q4_K_M.gguf" // < 0.5 GB
        const val Q8_FILE = "Audar-TTS-V1-Flash-Q8_0.gguf" // ~0.60 GB
        const val MIN_RAM_BYTES: Long = 4L * 1024 * 1024 * 1024
        const val MIN_FREE_SPACE_BYTES: Long = 1536L * 1024 * 1024

        /** The 6 synthetic voices from voices/registry.json (verified). */
        val REGISTRY_VOICES: Map<String, Pair<String, String>> = mapOf(
            "demo_male_1" to ("male" to "warm, confident"),
            "demo_male_2" to ("male" to "soft, intimate"),
            "demo_male_3" to ("male" to "bright, curious"),
            "demo_female_1" to ("female" to "vibrant, joyful"),
            "demo_female_2" to ("female" to "velvety, playful"),
            "demo_female_3" to ("female" to "airy, dreamy")
        )

        fun referenceClipUrl(voiceId: String): String =
            "$HF_REPO/samples/${voiceId}_source.wav"

        fun modelFile(context: Context, fileName: String): File =
            File(context.filesDir, "audar/$fileName")
    }

    override fun setVoiceProfile(profile: VoiceProfile) {
        voiceProfile = profile
    }

    fun checkDevice(context: Context): DeviceCheck {
        val reasons = ArrayList<String>()
        if (!Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }) {
            reasons += "الجهاز مش arm64 — Audar محتاج معالج 64-bit."
        }
        val mem = (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager)
            .let { am ->
                val info = ActivityManager.MemoryInfo()
                am.getMemoryInfo(info)
                info.totalMem
            }
        if (mem < MIN_RAM_BYTES) {
            reasons += "الرام أقل من 4 جيجا — Audar ممكن يبقى بطيء أو يفصل."
        }
        if (context.filesDir.freeSpace < MIN_FREE_SPACE_BYTES) {
            reasons += "المساحة الفاضية أقل من 1.5 جيجا — فضّي مساحة الأول."
        }
        return DeviceCheck(reasons.isEmpty(), reasons)
    }

    override suspend fun status(context: Context): EngineStatus {
        val device = checkDevice(context)
        if (!device.capable) {
            return EngineStatus(
                type, false,
                "Audar مش مناسب للجهاز ده: " + device.reasons.joinToString(" ")
            )
        }
        val model = modelFile(context, Q4_FILE)
        if (!model.exists()) {
            return EngineStatus(
                type, false,
                "Audar تجريبي: حمّل موديل Flash Q4 (أقل من 0.5 جيجا) مرة واحدة، وبعدها لازم مكتبة llama.cpp — شوف README.",
                needsDownload = true, downloadSizeMb = 500
            )
        }
        return if (LlamaCppBridge.isNativeLibAvailable()) {
            EngineStatus(type, true, "جاهز — موديل Audar Flash نازل ومكتبة llama.cpp موجودة.")
        } else {
            EngineStatus(
                type, false,
                "الموديل نازل بس مكتبة llama.cpp لسه مش مبنية للأندرويد، فالصوت ده مش هيقرأ دلوقتي. اختار شاكر أو Piper من الإعدادات."
            )
        }
    }

    /**
     * Resumable download (HTTP Range) with progress. Interrupted downloads
     * resume instead of restarting. Throws with an Arabic message on failure.
     */
    suspend fun downloadModel(
        context: Context,
        fileName: String = Q4_FILE,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dest = modelFile(context, fileName)
            dest.parentFile?.mkdirs()
            if (context.filesDir.freeSpace < MIN_FREE_SPACE_BYTES) {
                throw IllegalStateException("مساحة جهازك قليلة (محتاج 1.5 جيجا فاضية).")
            }
            val url = URL("$HF_REPO/$fileName")
            var downloaded = if (dest.exists()) dest.length() else 0L
            while (true) {
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000
                    readTimeout = 60_000
                    setRequestProperty("User-Agent", "Rawi/1.0")
                    if (downloaded > 0) setRequestProperty("Range", "bytes=$downloaded-")
                }
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    throw IllegalStateException("رابط الموديل اتغيّر على Hugging Face. حدّث الرابط من README.")
                }
                if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                    throw IllegalStateException("تعذّر تحميل الموديل (كود $code). جرّب تاني.")
                }
                if (code == HttpURLConnection.HTTP_OK) downloaded = 0L // server ignored Range
                val total = (conn.getHeaderFieldLong("Content-Length", -1) + downloaded)
                    .coerceAtLeast(1L)
                RandomAccessFile(dest, "rw").use { raf ->
                    raf.seek(downloaded)
                    conn.inputStream.use { input ->
                        val buf = ByteArray(64 * 1024)
                        var n: Int
                        while (input.read(buf).also { n = it } != -1) {
                            raf.write(buf, 0, n)
                            downloaded += n
                            withContext(Dispatchers.Main) { onProgress(downloaded, total) }
                        }
                    }
                }
                conn.disconnect()
                if (downloaded >= total) break
            }
            dest
        }
    }

    /** Downloads a synthetic voice's reference clip (5–15 s, 16 kHz). */
    suspend fun downloadVoiceReference(context: Context, voiceId: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dest = File(context.filesDir, "audar/voices/$voiceId.wav")
                if (dest.exists()) return@runCatching dest
                dest.parentFile?.mkdirs()
                val conn = (URL(referenceClipUrl(voiceId)).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000
                    readTimeout = 30_000
                }
                if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException("تعذّر تحميل عينة الصوت $voiceId.")
                }
                conn.inputStream.use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out) }
                }
                dest
            }
        }

    /**
     * Benchmark: measures tokens/sec + time-to-first-audio on THIS phone.
     * Returns not-ready until the native library exists — no fake numbers.
     */
    suspend fun benchmark(context: Context): BenchmarkResult = withContext(Dispatchers.Default) {
        if (!LlamaCppBridge.isNativeLibAvailable()) {
            return@withContext BenchmarkResult(
                ready = false,
                detail = "الاختبار مش متاح — مكتبة llama.cpp لسه مش مبنية. بعد البناء، الاختبار هيقيس سرعة التوليد وزمن أول صوت على موبايلك."
            )
        }
        // Native path (implemented once libllama.so ships — see LlamaCppBridge).
        BenchmarkResult(
            ready = false,
            detail = "مكتبة llama.cpp موجودة بس واجهة القياس لسه تحت التنفيذ."
        )
    }

    override fun speak(
        sentence: Sentence,
        mood: Mood,
        rate: Float,
        startChar: Int,
        listener: TtsEngine.Listener
    ) {
        // Guard: the controller never selects Audar while status() is false,
        // but speak() must still fail loudly instead of silently doing nothing.
        listener.onError(
            "صوت Audar لسه مش جاهز على جهازك (محتاج مكتبة llama.cpp). " +
                "اختار شاكر أو Piper من الإعدادات عشان تكمل القراءة."
        )
    }

    override fun stop() {}
    override fun release() {}
}

/**
 * JNI bridge to llama.cpp. The native library (libllama.so, arm64) is NOT
 * bundled in v1 — it must be built from llama.cpp with the Android NDK
 * (see README § Audar). isNativeLibAvailable() probes safely: a missing
 * library returns false, it never crashes the app.
 */
object LlamaCppBridge {
    @Volatile
    private var probed: Boolean? = null

    fun isNativeLibAvailable(): Boolean {
        probed?.let { return it }
        val ok = try {
            System.loadLibrary("llama")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        } catch (_: Exception) {
            false
        }
        probed = ok
        return ok
    }

    /**
     * Implemented once libllama.so ships. Signature (planned):
     *  external fun generateAudio(modelPath: String, voiceRefWav: String,
     *      refText: String, targetText: String, temperature: Float): FloatArray
     * The Kotlin side will then decode the returned samples with audar-codec
     * (also via llama.cpp) and play them like Piper does.
     */
}
