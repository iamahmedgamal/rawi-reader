package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.LangSplit
import com.iamahmedgamal.reader.extract.TextPrep
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import java.io.File

/**
 * On-device engine: Supertonic 3 int8 through sherpa-onnx. Since the 2026-12-04 01:45 verdict this is
 * the OFFLINE FALLBACK, not the main voice; the main voice is the cached online provider.
 *
 * Written against the documented sherpa-onnx Java API (k2-fsa.github.io/sherpa/onnx/java-api,
 * maven-tts page: OfflineTtsConfig.builder().setModel(...), GenerationConfig, generateWithConfigAndCallback,
 * GeneratedAudio.getSamples/getSampleRate, release). Model file names inside the release tarball are
 * NOT hardcoded: [ModelFiles.resolve] finds them by pattern, and if any is missing [load] returns false
 * so the provider policy quietly keeps using system TTS instead of crashing or reading nothing.
 *
 * UNCOMPILED until the JitPack dependency exists at batch day; the sherpa-onnx API surface used here is
 * exactly the documented one, so the review risk is limited to the Supertonic config setter names.
 */
class SupertonicTts(
    private val modelDir: File,
    private val voiceStyle: String = "F1",
    private val threads: Int = 2,
) : SpeechEngine {

    override val id: String = "supertonic3-int8"
    override val voices: VoiceMap = SingleVoiceMap(voiceStyle)
    /** Pre-render engine: audio is produced ahead and served from the cache, not queued inside the engine. */
    override val queueAhead: Boolean = false
    override fun covers(lang: LangSplit.Lang): Boolean = lang != LangSplit.Lang.OTHER

    @Volatile private var tts: OfflineTts? = null
    var sampleRate: Int = 24_000
        private set
    val isReady: Boolean get() = tts != null

    /** Which files the loaded model needs; resolved by name so a tarball layout change cannot break us. */
    data class ModelFiles(
        val durationPredictor: String,
        val textEncoder: String,
        val vectorEstimator: String,
        val vocoder: String,
        val ttsJson: String,
        val unicodeIndexer: String,
        val voiceStyle: String,
    ) {
        companion object {
            fun resolve(dir: File, voiceStyle: String): ModelFiles? {
                val files = dir.listFiles()?.filter { it.isFile } ?: return null
                fun onnx(vararg parts: String): String? =
                    files.filter { it.name.endsWith(".onnx") && parts.all { p -> it.name.contains(p, true) } }
                        .minByOrNull { it.name.length }?.absolutePath
                fun any(vararg parts: String, ext: String): String? =
                    files.filter { it.name.endsWith(ext, true) && parts.all { p -> it.name.contains(p, true) } }
                        .minByOrNull { it.name.length }?.absolutePath
                val dur = onnx("duration") ?: return null
                val enc = onnx("text", "encoder") ?: onnx("text_encoder") ?: return null
                val vec = onnx("vector") ?: return null
                val voc = onnx("vocoder") ?: return null
                val json = any("tts", ext = ".json") ?: any("tts", ext = ".json", "supertonic") ?: return null
                val idx = any("unicode", ext = ".bin") ?: any("indexer", ext = ".bin") ?: return null
                val style = files.firstOrNull { it.name.startsWith(voiceStyle) }
                    ?: any("voice", ext = ".bin") ?: files.firstOrNull { it.name.endsWith(".bin") && !it.name.contains("indexer", true) }
                    ?: return null
                return ModelFiles(dur, enc, vec, voc, json, idx, style.absolutePath)
            }
        }
    }

    /** Loads the model once; false means "not usable here", never an exception into playback. */
    fun load(): Boolean {
        if (tts != null) return true
        val files = ModelFiles.resolve(modelDir, voiceStyle) ?: return false
        return runCatching {
            val supertonic = OfflineTtsSupertonicModelConfig.builder()
                .setDurationPredictor(files.durationPredictor)
                .setTextEncoder(files.textEncoder)
                .setVectorEstimator(files.vectorEstimator)
                .setVocoder(files.vocoder)
                .setTtsJson(files.ttsJson)
                .setUnicodeIndexer(files.unicodeIndexer)
                .setVoiceStyle(files.voiceStyle)
                .build()
            val modelConfig = OfflineTtsModelConfig.builder()
                .setSupertonic(supertonic)
                .setNumThreads(threads)
                .setDebug(false)
                .build()
            val config = OfflineTtsConfig.builder().setModel(modelConfig).build()
            val engine = OfflineTts(config)
            tts = engine
            isReady
        }.getOrDefault(false)
    }

    /**
     * Synthesizes one utterance. [speed] is the user's rate already translated per language
     * (PickedEngineDefaults.effectiveRate); steps and silence come from the measured knobs.
     */
    fun synthesize(text: String, speed: Float, sid: Int = 0): FloatArray? {
        val engine = tts ?: return null
        return runCatching {
            val gen = GenerationConfig()
            gen.setSid(sid)
            gen.setSpeed(speed)
            gen.setSilenceScale(PickedEngineDefaults.SILENCE_MS / 1000f)
            gen.setNumSteps(PickedEngineDefaults.TOTAL_STEPS)
            val audio = engine.generateWithConfigAndCallback(text, gen) { 1 }
            sampleRate = audio.sampleRate
            audio.samples
        }.getOrNull()
    }

    fun release() {
        runCatching { tts?.release() }
        tts = null
    }
}
