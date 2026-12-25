package com.iamahmedgamal.reader.player

import android.content.Context
import com.iamahmedgamal.reader.extract.Text
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/** Local candidate: Arabic/MSA and English. Not an Egyptian-accent or emotion model. */
class SupertonicEngine private constructor(private val tts: OfflineTts, private val preset: Int) : LocalRenderEngine {
    override val id = SupertonicPack.ID + "-preset-" + preset
    override val voices = SingleVoiceMap(id)
    override val queueAhead = false
    override val sampleRate get() = tts.sampleRate()
    override fun covers(lang: LangSplit2) = true
    override fun render(text: String): ShortArray {
        if (text.isBlank() || text.length > 4000) return shortArrayOf()
        val language = if (Text.arabicRatio(text) > .3) "ar" else "en"
        val config = GenerationConfig(sid = preset, speed = 1f, numSteps = 6, extra = mapOf("lang" to language))
        val audio = tts.generateWithConfigAndCallback(text, config) { if (Thread.currentThread().isInterrupted) 0 else 1 }
        if (audio.sampleRate != sampleRate || audio.samples.isEmpty() || audio.samples.any { !it.isFinite() }) return shortArrayOf()
        return ShortArray(audio.samples.size) { (audio.samples[it].coerceIn(-1f, 1f) * 32767).roundToInt().toShort() }
    }
    override fun wavOf(pcm: ShortArray, out: File): Boolean {
        if (pcm.isEmpty()) return false
        out.parentFile?.mkdirs()
        val part = File(out.parentFile, out.name + ".part")
        try {
            part.outputStream().buffered().use { stream ->
                val b = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
                b.put("RIFF".toByteArray(Charsets.US_ASCII)).putInt(36 + pcm.size * 2)
                b.put("WAVEfmt ".toByteArray(Charsets.US_ASCII)).putInt(16).putShort(1).putShort(1)
                b.putInt(sampleRate).putInt(sampleRate * 2).putShort(2).putShort(16)
                b.put("data".toByteArray(Charsets.US_ASCII)).putInt(pcm.size * 2)
                stream.write(b.array())
                val bytes = ByteArray(16384)
                var offset = 0
                while (offset < pcm.size) {
                    val n = minOf(bytes.size / 2, pcm.size - offset)
                    for (i in 0 until n) {
                        val v = pcm[offset + i].toInt()
                        bytes[2 * i] = v.toByte(); bytes[2 * i + 1] = (v shr 8).toByte()
                    }
                    stream.write(bytes, 0, n * 2)
                    offset += n
                }
            }
            return part.renameTo(out)
        } finally { part.delete() }
    }
    override fun close() { tts.release() }
    companion object {
        fun dir(context: Context) = File(File(context.filesDir, "voicepacks"), SupertonicPack.ID)
        fun installed(context: Context) = SupertonicPack.installed(dir(context))
        fun open(context: Context): SupertonicEngine? {
            val dir = dir(context)
            if (!SupertonicPack.installed(dir, deep = true)) return null
            fun path(name: String) = File(dir, name).absolutePath
            val config = OfflineTtsConfig(model = OfflineTtsModelConfig(
                supertonic = OfflineTtsSupertonicModelConfig(
                    durationPredictor = path("duration_predictor.int8.onnx"),
                    textEncoder = path("text_encoder.int8.onnx"),
                    vectorEstimator = path("vector_estimator.int8.onnx"),
                    vocoder = path("vocoder.int8.onnx"), ttsJson = path("tts.json"),
                    unicodeIndexer = path("unicode_indexer.bin"), voiceStyle = path("voice.bin")),
                numThreads = 2, debug = false))
            val tts = OfflineTts(config = config)
            if (tts.numSpeakers() != 10 || tts.sampleRate() != 44100) { tts.release(); return null }
            val preset = context.getSharedPreferences("supertonic_pack", Context.MODE_PRIVATE).getInt("preset", 0).coerceIn(0,9)
            return SupertonicEngine(tts, preset)
        }
    }
}
