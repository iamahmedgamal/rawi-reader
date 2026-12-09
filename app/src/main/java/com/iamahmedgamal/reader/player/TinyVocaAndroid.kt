package com.iamahmedgamal.reader.player

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import org.json.JSONObject
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * onnxruntime-android behind [TinyVocaVoice.Runner], and the builder that puts the bundled model behind
 * [PiperEngine].
 *
 * The model is 21 MB and is copied out of the APK into filesDir once, for the same reason the piper one
 * was: a compressed asset is read through a stream, and loading it as a byte array costs the memory
 * again. One session per engine; onnxruntime sessions are not thread safe, and the caller renders one
 * sentence at a time.
 *
 * Measured on a host CPU with one thread: session load 0.11 s, a 6.5 s sentence in 0.076 s of work.
 */
class TinyVocaOrtRunner(context: Context, assetPath: String, private val threads: Int = 2) :
    TinyVocaVoice.Runner, AutoCloseable {

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session: OrtSession

    init {
        val dest = File(context.filesDir, "voice/" + assetPath.substringAfterLast('/'))
        val assetLen = runCatching { context.assets.openFd(assetPath).use { it.length } }.getOrNull()
        val stale = if (assetLen != null) !dest.isFile || dest.length() != assetLen
                    else !dest.isFile || dest.length() < (1L shl 20)
        if (stale) {
            dest.parentFile?.mkdirs()
            val part = File(dest.parentFile, dest.name + ".part")
            context.assets.open(assetPath).use { input ->
                part.outputStream().use { out -> input.copyTo(out, 1 shl 16) }
            }
            part.renameTo(dest)
        }
        val opts = OrtSession.SessionOptions()
        runCatching { opts.setIntraOpNumThreads(threads) }
        session = env.createSession(dest.absolutePath, opts)
    }

    override fun infer(
        tokens: LongArray,
        stress: LongArray,
        voice: Int,
        speed: Float,
        pitchShift: Float,
        pitchRange: Float,
    ): FloatArray {
        val shape = longArrayOf(1L, tokens.size.toLong())
        OnnxTensor.createTensor(env, LongBuffer.wrap(tokens), shape).use { tTok ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(stress), shape).use { tStress ->
                OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(voice.toLong())), longArrayOf(1L))
                    .use { tVoice ->
                        OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(speed)), longArrayOf(1L))
                            .use { tSpeed ->
                                OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(pitchShift)), longArrayOf(1L))
                                    .use { tShift ->
                                        OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(pitchRange)), longArrayOf(1L))
                                            .use { tRange ->
                                                val feed = mapOf(
                                                    "tokens" to tTok,
                                                    "stress" to tStress,
                                                    "voice" to tVoice,
                                                    "speed" to tSpeed,
                                                    "pitch_shift" to tShift,
                                                    "pitch_range" to tRange,
                                                )
                                                session.run(feed).use { out -> return flatten(out.get(0).value) }
                                            }
                                    }
                            }
                    }
            }
        }
    }

    private fun flatten(value: Any?): FloatArray {
        val out = ArrayList<Float>(24000)
        fun walk(v: Any?) {
            when (v) {
                is FloatArray -> for (f in v) out.add(f)
                is Array<*> -> for (e in v) walk(e)
                else -> Unit
            }
        }
        walk(value)
        return out.toFloatArray()
    }

    override fun close() {
        runCatching { session.close() }
    }
}

/** The bundled tiny-voca model, as an engine the reading path can use. */
object TinyVoca {

    const val DIR = "voice/tinyvoca"
    const val MODEL = "model.onnx"
    const val CONFIG = "model.json"

    /**
     * Which voice design in the model reads. Named, not an index: v2.1 ships eight voices and their
     * order belongs to the model file, so an index would change the voice silently when the file does.
     * A model that does not carry this name falls back to its first voice.
     */
    const val VOICE = "7001"

    /** True when the model is in the APK. Cheap: no session is built to answer a menu question. */
    fun installed(context: Context): Boolean = runCatching {
        context.assets.list(DIR)?.contains(MODEL) == true
    }.getOrDefault(false)

    /**
     * The voice behind [PiperEngine], or null when the model is missing or will not load.
     *
     * The engine id carries the model name, and the id is part of every cache key, so audio rendered by
     * this voice can never be played back as the previous voice's.
     */
    fun engine(context: Context): PiperEngine? = runCatching {
        val cfg = JSONObject(context.assets.open("$DIR/$CONFIG").bufferedReader().use { it.readText() })
        val symbols = cfg.getJSONArray("symbols")
        val map = HashMap<String, Int>(symbols.length() * 2)
        for (i in 0 until symbols.length()) map[symbols.getString(i)] = i
        val rate = cfg.optInt("sample_rate", 24000)
        val voices = cfg.optJSONArray("voices")
        var voiceIndex = 0
        if (voices != null) {
            for (i in 0 until voices.length()) if (voices.optString(i) == VOICE) voiceIndex = i
        }

        // The harakat the book does not print: the word list first, the harakat model when installed.
        val lexicon = java.util.concurrent.atomic.AtomicReference<com.iamahmedgamal.reader.voice.ArabicLexicon?>(null)
        val catt = CattHolder()
        val voice = TinyVocaVoice(
            ids = map,
            sampleRate = rate,
            voiceIndex = voiceIndex,
            runner = TinyVocaOrtRunner(context, "$DIR/$MODEL"),
            vowelize = { text ->
                val rules = {
                    val lex = lexicon.get()
                        ?: com.iamahmedgamal.reader.voice.ArabicLexicon.load(context).also { lexicon.set(it) }
                    com.iamahmedgamal.reader.voice.ArabicVowelGuess.guess(text, lex::lookup)
                }
                val model = catt.get(context)
                if (model == null) rules() else runCatching { model.diacritize(text) }.getOrElse { rules() }
            },
        )
        PiperEngine(voice, "tinyvoca-$VOICE")
    }.getOrNull()
}
