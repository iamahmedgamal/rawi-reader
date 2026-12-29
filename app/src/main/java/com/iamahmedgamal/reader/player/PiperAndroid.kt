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
 * onnxruntime-android behind [PiperVoice.Runner].
 *
 * The model is copied out of the APK into filesDir once, because a 60 MB asset is read through a
 * compressed stream and loading it as a byte array costs the same memory again on a phone. The copy
 * is keyed by the asset's length, so a replaced model is picked up without a version file to forget.
 *
 * One session per engine, and onnxruntime sessions are not thread safe: the caller renders one
 * sentence at a time.
 */
class OrtRunner(context: Context, assetPath: String, private val threads: Int = 2) :
    PiperVoice.Runner, AutoCloseable {

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session: OrtSession

    init {
        val dest = File(context.filesDir, "voice/" + assetPath.substringAfterLast('/'))
        // A compressed asset has no file descriptor, so openFd throws rather than lying. Fall back to
        // "any complete copy will do", which is what the length check is for in the uncompressed case.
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

    override fun infer(ids: LongArray, scales: FloatArray): FloatArray {
        val shape = longArrayOf(1L, ids.size.toLong())
        OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape).use { tIds ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(ids.size.toLong())), longArrayOf(1L))
                .use { tLen ->
                    OnnxTensor.createTensor(env, FloatBuffer.wrap(scales), longArrayOf(1L, 3L)).use { tScales ->
                        session.run(mapOf("input" to tIds, "input_lengths" to tLen, "scales" to tScales))
                            .use { out -> return flatten(out.get(0).value) }
                    }
                }
        }
    }

    /** The model returns [1, 1, samples]; walk whatever nesting it has and collect the floats. */
    private fun flatten(value: Any?): FloatArray {
        val sink = ArrayList<Float>(1 shl 16)
        fun walk(v: Any?) {
            when (v) {
                is FloatArray -> for (f in v) sink.add(f)
                is Array<*> -> for (e in v) walk(e)
                is Float -> sink.add(v)
            }
        }
        walk(value)
        return sink.toFloatArray()
    }

    override fun close() {
        runCatching { session.close() }
    }
}

/**
 * Which voice the app reads with. Today that is the bundled model, and the day a better one passes the
 * licence bar it is a new folder here plus a new [PiperEngine.id], not a change to playback.
 *
 * Null means no bundled voice is installed: the app then reads with whatever else it is allowed to use
 * (the system voice in a test build), which is exactly the behaviour before this existed.
 */
object VoiceCatalog {
    /**
     * Is a bundled voice in this APK at all? A cheap asset check, not an engine: the reading screen asks
     * this to decide whether a list of the phone's voices belongs on the screen.
     *
     * The piper voice that used to answer here is gone. It was 63 MB of a voice Ahmed rejected on his
     * ear, kept as the fallback for a build without the model, and a fallback that reads in a rejected
     * voice is worse than a screen that says there is no voice: it makes the app sound wrong and gives
     * nobody anything to act on.
     */
    fun installed(context: Context): Boolean = KemeToneEngine.installed(context) || SupertonicEngine.installed(context) || TinyVoca.installed(context)

    /** The voice that reads, or null when this build carries none. One place decides. */
    fun engine(context: Context): LocalRenderEngine? = KemeToneEngine.open(context) ?: SupertonicEngine.open(context) ?: TinyVoca.engine(context)
}

/**
 * The optional harakat model, loaded at most once per process and only when the download is
 * installed. First touched from a render rather than at startup, and a load that fails is not retried
 * until the next launch.
 */
internal class CattHolder {
    @Volatile private var tried = false
    @Volatile private var model: CattDiacritizer? = null

    fun get(context: android.content.Context): CattDiacritizer? {
        if (!tried) synchronized(this) {
            if (!tried) {
                tried = true
                model = runCatching {
                    val download = DiacritizerDownload(context)
                    if (download.status().state == Diacritizer.State.INSTALLED) {
                        CattDiacritizer.open(download.file(), File(context.filesDir, "diacritizer"))
                    } else null
                }.getOrNull()
            }
        }
        return model
    }
}
