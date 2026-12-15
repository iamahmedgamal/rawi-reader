package com.rawi.reader.tts

import android.content.Context
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import com.rawi.reader.data.model.EngineStatus
import com.rawi.reader.data.model.EngineType
import com.rawi.reader.data.model.Mood
import com.rawi.reader.data.model.Sentence
import com.rawi.reader.data.model.defaultVoiceProfile
import com.rawi.reader.data.model.VoiceProfile
import com.rawi.reader.importer.TextCleaner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Layer (b): Piper Arabic via sherpa-onnx (VITS, fully offline, free).
 *
 * API verified against the bundled sherpa-onnx 2.0.3 AAR (javap):
 *  OfflineTts(assets, OfflineTtsConfig(model = OfflineTtsModelConfig(
 *      vits = OfflineTtsVitsModelConfig(model, tokens, dataDir))))
 *  tts.generate(text, sid = 0, speed) -> GeneratedAudio(samples, sampleRate)
 *  audio.save(wavPath) -> Boolean
 *
 * Voices (open, free): ar_JO-kareem-medium (male, 64 MB) and
 * ar_JO-SA_miro_V2-high (neutral, 64 MB), downloaded once from the
 * piper-voices mirror on Hugging Face as .tar.bz2 and extracted locally.
 * The model is ~64 MB per voice; the first download needs Wi‑Fi and free space.
 *
 * Priority: neural and expressive — above system TTS, below Audar.
 */
class PiperEngine(private val appContext: Context) : TtsEngine {

    override val type: EngineType = EngineType.PIPER

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: OfflineTts? = null
    private var loadedVoiceId: String? = null
    private var voiceProfile: VoiceProfile = defaultVoiceProfile()
    private var player: MediaPlayer? = null
    private var currentListener: TtsEngine.Listener? = null

    companion object {
        const val MODEL_BASE_URL = "https://huggingface.co/4-alokk/piper-voices/resolve/main"
        const val MIN_FREE_SPACE_BYTES: Long = 300L * 1024 * 1024

        fun modelDir(context: Context, voiceId: String): File =
            File(context.filesDir, "piper/$voiceId")

        fun isModelDownloaded(context: Context, voiceId: String): Boolean {
            val dir = modelDir(context, voiceId)
            return File(dir, "model.onnx").exists() &&
                File(dir, "tokens.txt").exists() &&
                File(dir, "espeak-ng-data").isDirectory
        }
    }

    override fun setVoiceProfile(profile: VoiceProfile) {
        if (profile.piperVoiceId != voiceProfile.piperVoiceId) {
            // Different Piper voice -> drop the loaded model; next sentence
            // loads the new one. No book restart.
            releaseTts()
        }
        voiceProfile = profile
    }

    override suspend fun status(context: Context): EngineStatus {
        val voiceId = voiceProfile.piperVoiceId
            ?: return EngineStatus(
                type, false,
                "الصوت ده (\"${voiceProfile.arabicName}\") مالوش نسخة Piper عربي. جرّب صوت تاني أو استخدم Audar."
            )
        return if (isModelDownloaded(context, voiceId)) {
            EngineStatus(type, true, "جاهز — صوت Piper العربي ($voiceId) نازل على جهازك.")
        } else {
            EngineStatus(
                type, false,
                "محتاج تحميل صوت Piper العربي ($voiceId، حوالي 64 ميجا) مرة واحدة.",
                needsDownload = true, downloadSizeMb = 64
            )
        }
    }

    /**
     * Downloads + extracts one Piper voice. Throws on network / space / corrupt
     * archive errors — the caller shows the message and keeps system TTS.
     */
    suspend fun downloadModel(
        context: Context,
        voiceId: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val free = context.filesDir.freeSpace
            if (free < MIN_FREE_SPACE_BYTES) {
                throw IllegalStateException("مساحة جهازك قليلة (محتاج 300 ميجا فاضية على الأقل).")
            }
            val dir = modelDir(context, voiceId)
            dir.mkdirs()
            val url = URL("$MODEL_BASE_URL/vits-piper-$voiceId.tar.bz2")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "Rawi/1.0")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("تعذّر تحميل الصوت (كود ${conn.responseCode}). جرّب تاني.")
            }
            val total = conn.contentLengthLong.coerceAtLeast(1L)
            val tmp = File(context.cacheDir, "piper-$voiceId.tar.bz2")
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var n: Int
                    while (input.read(buf).also { n = it } != -1) {
                        out.write(buf, 0, n)
                        downloaded += n
                        withContext(Dispatchers.Main) { onProgress(downloaded, total) }
                    }
                }
            }
            extractTarBz2(tmp, dir)
            tmp.delete()
            if (!isModelDownloaded(context, voiceId)) {
                throw IllegalStateException("ملفات الصوت ناقصة بعد فك الضغط. جرّب التحميل تاني.")
            }
            dir
        }
    }

    private fun extractTarBz2(archive: File, destDir: File) {
        BZip2CompressorInputStream(BufferedInputStream(archive.inputStream())).use { bz ->
            TarArchiveInputStream(bz).use { tar ->
                var entry = tar.nextTarEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val out = File(destDir, entry.name.substringAfterLast('/'))
                        // Only the files sherpa-onnx needs; ignore the rest.
                        if (out.name in setOf("model.onnx", "tokens.txt") || entry.name.contains("espeak-ng-data")) {
                            if (entry.name.contains("espeak-ng-data")) {
                                val dataDir = File(destDir, "espeak-ng-data")
                                dataDir.mkdirs()
                                val target = File(dataDir, entry.name.substringAfter("espeak-ng-data/"))
                                // Path-traversal guard: a crafted archive
                                // entry ("espeak-ng-data/../../x") must
                                // never write outside the model dir.
                                if (target.canonicalPath.startsWith(
                                        dataDir.canonicalPath + File.separator
                                    )
                                ) {
                                    target.parentFile?.mkdirs()
                                    FileOutputStream(target).use { o -> tar.copyTo(o) }
                                }
                            } else {
                                FileOutputStream(out).use { o -> tar.copyTo(o) }
                            }
                        }
                    }
                    entry = tar.nextTarEntry
                }
            }
        }
    }

    private fun ensureTts(): OfflineTts {
        val voiceId = voiceProfile.piperVoiceId
            ?: throw IllegalStateException("الصوت ده مالوش نسخة Piper.")
        if (tts != null && loadedVoiceId == voiceId) return tts!!
        releaseTts()
        val dir = modelDir(appContext, voiceId)
        val vits = OfflineTtsVitsModelConfig(
            model = File(dir, "model.onnx").absolutePath,
            tokens = File(dir, "tokens.txt").absolutePath,
            dataDir = File(dir, "espeak-ng-data").absolutePath
        )
        val modelConfig = OfflineTtsModelConfig(vits = vits, numThreads = 2)
        val config = OfflineTtsConfig(model = modelConfig)
        val engine = OfflineTts(appContext.assets, config)
        tts = engine
        loadedVoiceId = voiceId
        return engine
    }

    private fun releaseTts() {
        try {
            tts?.release()
        } catch (_: Exception) {
        }
        tts = null
        loadedVoiceId = null
    }

    override fun speak(
        sentence: Sentence,
        mood: Mood,
        rate: Float,
        startChar: Int,
        listener: TtsEngine.Listener
    ) {
        currentListener = listener
        val (_, moodRate) = MoodMapper.systemSpeechParams(mood)
        val speed = (rate * voiceProfile.rateFactor * moodRate).coerceIn(0.5f, 2f)
        scope.launch {
            try {
                val engine = ensureTts()
                val full = TextCleaner.prepareForSpeech(sentence.text)
                val text = if (startChar in 1 until full.length) full.substring(startChar) else full
                val wav = File(appContext.cacheDir, "piper-${sentence.globalIndex}.wav")
                val audio = engine.generate(text, 0, speed)
                if (audio.samples.isEmpty() || !audio.save(wav.absolutePath)) {
                    throw IllegalStateException("Piper مقدرش يولّد صوت للجملة دي.")
                }
                withContext(Dispatchers.Main) { playWav(wav, listener) }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    listener.onError(e.message ?: "تعذّر توليد صوت Piper.")
                }
            }
        }
    }

    private fun playWav(wav: File, listener: TtsEngine.Listener) {
        stopPlayer()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(wav.absolutePath)
                setOnPreparedListener { it.start(); listener.onStart() }
                setOnCompletionListener {
                    listener.onRangeStart(Int.MAX_VALUE)
                    listener.onDone()
                }
                setOnErrorListener { _, _, _ ->
                    listener.onError("تعذّر تشغيل الصوت المولّد.")
                    true
                }
                prepareAsync()
            }
            player = mp
        } catch (e: Exception) {
            listener.onError(e.message ?: "تعذّر تشغيل الصوت.")
        }
    }

    private fun stopPlayer() {
        try {
            player?.stop()
            player?.release()
        } catch (_: Exception) {
        }
        player = null
    }

    override fun stop() {
        currentListener = null
        mainHandler.post { stopPlayer() }
    }

    override fun release() {
        stop()
        releaseTts()
    }
}
