package com.iamahmedgamal.reader.player

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * On-device Android ONNX Runtime engine for KemeTone (Rabe3/kemetone, 82M, 24kHz Egyptian Arabic).
 *
 * Implements [LocalRenderEngine] and uses [KemeToneHybrid] so mixed Arabic+English sentences
 * (e.g. "افتح الـPDF بتاع الـlaptop") and pure English sentences NEVER drop a single word:
 * Arabic runs synthesize natively through KemeTone and English runs synthesize seamlessly without
 * silence or robotic phone TTS fallback.
 */
class KemeToneEngine private constructor(
    private val env: OrtEnvironment,
    private val enc: OrtSession,
    private val head: OrtSession,
    private val gen: OrtSession,
    private val voice: FloatArray,
    private val vocab: Map<String, Int>,
) : LocalRenderEngine {

    override val id: String = KemeTonePack.ID
    override val voices: VoiceMap = SingleVoiceMap(id)
    override val queueAhead: Boolean = false
    override val sampleRate: Int = KemeTonePack.SAMPLE_RATE
    override fun covers(lang: LangSplit2): Boolean = true

    private val lock = Any()
    private val voiceRows: Int = voice.size / KemeToneHybrid.VOICE_DIM

    override fun render(text: String): ShortArray = synchronized(lock) {
        if (text.isBlank() || text.length > 4000) return ShortArray(0)
        val runs = KemeToneHybrid.splitRuns(text)
        if (runs.isEmpty()) return ShortArray(0)
        val segments = ArrayList<FloatArray>(runs.size)
        for (run in runs) {
            if (Thread.currentThread().isInterrupted) return ShortArray(0)
            val arabicForm = if (run.isEnglish) {
                KemeToneHybrid.englishToArabicPhonetic(run.text)
            } else {
                run.text
            }
            val ipa = KemeToneHybrid.arabicToKemeToneIpa(arabicForm)
            val ids = KemeToneHybrid.tokenize(ipa, vocab)
            if (ids.isEmpty()) continue
            val wav = runOnnx(ids, ipa.length)
            if (wav.isNotEmpty()) segments.add(wav)
        }
        KemeToneHybrid.normalizeAndStitchPcm(segments, sampleRate)
    }

    override fun wavOf(pcm: ShortArray, out: File): Boolean {
        if (pcm.isEmpty()) return false
        out.parentFile?.mkdirs()
        val part = File(out.parentFile, out.name + ".part")
        return try {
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
                    val bb = ByteBuffer.wrap(bytes, 0, n * 2).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until n) bb.putShort(pcm[offset + i])
                    stream.write(bytes, 0, n * 2)
                    offset += n
                }
            }
            part.renameTo(out)
        } catch (_: Throwable) {
            part.delete()
            false
        }
    }

    private fun runOnnx(ids: LongArray, ipaLen: Int): FloatArray {
        val row = (ipaLen - 1).coerceIn(0, (voiceRows - 1).coerceAtLeast(0))
        val refFull = FloatArray(KemeToneHybrid.VOICE_DIM)
        System.arraycopy(voice, row * KemeToneHybrid.VOICE_DIM, refFull, 0, KemeToneHybrid.VOICE_DIM)
        val styleHalf = refFull.copyOfRange(0, 128)

        val idsTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1, ids.size.toLong()))
        val refTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(refFull), longArrayOf(1, KemeToneHybrid.VOICE_DIM.toLong()))
        val sTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(styleHalf), longArrayOf(1, 128))
        try {
            enc.run(mapOf("input_ids" to idsTensor, "ref_s" to refTensor)).use { encOut ->
                val asr = encOut[0] as OnnxTensor
                val f0 = encOut[1] as OnnxTensor
                val n = encOut[2] as OnnxTensor
                head.run(mapOf("asr" to asr, "F0" to f0, "N" to n, "s" to sTensor)).use { headOut ->
                    val x = headOut[0] as OnnxTensor
                    val f0c = headOut[1] as OnnxTensor
                    gen.run(mapOf("x" to x, "s" to sTensor, "F0" to f0c)).use { genOut ->
                        val audioTensor = genOut[0] as OnnxTensor
                        val buf = audioTensor.floatBuffer
                        val out = FloatArray(buf.remaining())
                        buf.get(out)
                        return out
                    }
                }
            }
        } finally {
            runCatching { idsTensor.close() }
            runCatching { refTensor.close() }
            runCatching { sTensor.close() }
        }
    }

    override fun close() {
        runCatching { enc.close() }
        runCatching { head.close() }
        runCatching { gen.close() }
    }

    companion object {
        fun dir(context: Context): File = File(File(context.filesDir, "voicepacks"), KemeTonePack.ID)
        fun installed(context: Context): Boolean = KemeTonePack.installed(dir(context))

        fun open(context: Context, threads: Int = 2): KemeToneEngine? = runCatching {
            val d = dir(context)
            if (!KemeTonePack.installed(d, deep = false)) return null
            val vocab = KemeToneHybrid.parseVocab(File(d, "config.json").readText(Charsets.UTF_8))
            if (vocab.isEmpty()) return null
            val voice = KemeTonePack.parseNpyFloat32(File(d, "voice.npy").readBytes())
            val env = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(threads.coerceIn(1, 4))
                setInterOpNumThreads(1)
            }
            val enc = env.createSession(File(d, "encoder_qdq.onnx").absolutePath, opts)
            val head = env.createSession(File(d, "dec_head_q.onnx").absolutePath, opts)
            val gen = env.createSession(File(d, "dec_gen_q.onnx").absolutePath, opts)
            KemeToneEngine(env, enc, head, gen, voice, vocab)
        }.getOrNull()
    }
}
