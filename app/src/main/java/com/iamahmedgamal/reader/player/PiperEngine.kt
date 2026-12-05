package com.iamahmedgamal.reader.player

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import org.json.JSONObject
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * The on-device Arabic voice: ArabicG2P's IPA, mapped through the installed model's own phoneme ids,
 * run through onnxruntime, played as 22050 Hz mono PCM.
 *
 * Every failure is a state the reader can say out loud. There is no silent switch to the phone's voice:
 * that is how a build came back sounding wrong while every check looked fine.
 */
class PiperEngine(private val base: File) : SpeechEngine {
    override val id = "piper-ar-clartts-medium"
    override val voices: VoiceMap = SingleVoiceMap(id)
    /** It renders a whole sentence to PCM before playing, so it cannot hold the next one in the engine. */
    override val queueAhead = false

    override fun covers(lang: LangSplit2): Boolean = lang == LangSplit2.AR

    enum class State { READY, MISSING, FAILED }

    var state: State = State.MISSING
        private set
    var problem: String = ""
        private set

    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var ids: Map<String, IntArray> = emptyMap()
    private var inputNames: List<String> = emptyList()

    /** Reads the .json beside the model: the ids and the rate both come from there, never from code. */
    fun open(phonemiserAvailable: Boolean = true): State {
        val status = PiperModel.statusOf(base, phonemiserAvailable)
        if (status != PiperModel.Status.READY) {
            state = State.MISSING
            problem = when (status) {
                PiperModel.Status.NO_MODEL -> "voice model missing"
                PiperModel.Status.EMPTY_MODEL -> "voice model file is empty"
                PiperModel.Status.NO_CONFIG -> "voice model config missing"
                PiperModel.Status.NO_PHONEMISER -> "voice phonemiser missing"
                PiperModel.Status.READY -> ""
            }
            return state
        }
        return runCatching {
            val json = JSONObject(PiperModel.configFile(base).readText())
            val map = json.getJSONObject("phoneme_id_map")
            val parsed = HashMap<String, IntArray>(map.length())
            for (key in map.keys()) {
                val arr = map.getJSONArray(key)
                parsed[key] = IntArray(arr.length()) { arr.getInt(it) }
            }
            ids = parsed
            val e = OrtEnvironment.getEnvironment()
            val s = e.createSession(PiperModel.modelFile(base).absolutePath, OrtSession.SessionOptions())
            env = e
            session = s
            inputNames = s.inputNames.toList()
            state = State.READY
            problem = ""
            State.READY
        }.getOrElse { t ->
            state = State.FAILED
            problem = t.message ?: t::class.java.simpleName
            State.FAILED
        }
    }

    /** One sentence to 16-bit PCM at [PiperModel.SAMPLE_RATE], or null with [problem] set. */
    @Synchronized
    fun render(text: String): ShortArray? {
        if (state != State.READY) return null
        val s = session ?: return null
        val e = env ?: return null
        return runCatching {
            val phon = PiperPhonemiser(ids)
            if (phon.silent(text)) { problem = "nothing to say"; return null }
            val seq = phon.ids(text)
            val tensors = ArrayList<OnnxTensor>()
            val inputs = HashMap<String, OnnxTensor>()
            try {
                for (name in inputNames) {
                    val t = when {
                        name.contains("length", true) -> OnnxTensor.createTensor(
                            e, LongBuffer.wrap(longArrayOf(seq.size.toLong())), longArrayOf(1))
                        name.contains("scale", true) -> OnnxTensor.createTensor(
                            e, FloatBuffer.wrap(floatArrayOf(0.5f, 1.0f, 0.333f)), longArrayOf(3))
                        name.contains("sid", true) -> OnnxTensor.createTensor(
                            e, LongBuffer.wrap(longArrayOf(0L)), longArrayOf(1))
                        else -> OnnxTensor.createTensor(
                            e, LongBuffer.wrap(seq), longArrayOf(1, seq.size.toLong()))
                    }
                    tensors.add(t)
                    inputs[name] = t
                }
                val result = s.run(inputs)
                try {
                    val audio = result[0].value
                    val samples = (audio as Array<*>)[0] as FloatArray
                    toPcm(samples)
                } finally {
                    result.close()
                }
            } finally {
                tensors.forEach { runCatching { it.close() } }
            }
        }.getOrElse { t ->
            problem = t.message ?: t::class.java.simpleName
            null
        }
    }

    fun close() {
        runCatching { session?.close() }
        session = null
    }

    companion object {
        /** The model writes float32 in [-1, 1]; AudioTrack wants signed 16-bit. */
        fun toPcm(samples: FloatArray): ShortArray = ShortArray(samples.size) { i ->
            val v = samples[i]
            val clamped = if (v > 1f) 1f else if (v < -1f) -1f else v
            (clamped * 32767f).toInt().toShort()
        }

        /**
         * Plays PCM and hands the live track back, because pause has to be able to stop it: an
         * AudioTrack that nobody holds cannot be stopped from outside, and a reader whose pause button
         * does not stop the voice is worse than a robotic one. Writing happens off the caller's thread,
         * since a full sentence of PCM blocks until the buffer drains.
         *
         * The rate is the model's 22050 and nothing else: a wrong rate on AudioTrack is silent, with no
         * error to catch.
         */
        fun start(
            pcm: ShortArray,
            rate: Int = PiperModel.SAMPLE_RATE,
            startedAtMs: Long = 0L,
            onDone: () -> Unit = {}
        ): AudioTrack? {
            if (pcm.isEmpty()) { onDone(); return null }
            val min = AudioTrack.getMinBufferSize(
                rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(maxOf(pcm.size * 2, min))
                    .build()
            }.getOrNull() ?: run { onDone(); return null }
            runCatching { track.play() }
            Thread {
                var wrote = 0
                runCatching {
                    val chunk = (rate / 5).coerceAtLeast(1) // 200 ms at a time
                    while (wrote < pcm.size) {
                        val n = minOf(chunk, pcm.size - wrote)
                        val put = track.write(pcm, wrote, n)
                        if (put <= 0) break
                        if (wrote == 0 && startedAtMs > 0L) android.util.Log.i(
                            "RawiPiper",
                            "firstPcmMs=" + (android.os.SystemClock.elapsedRealtime() - startedAtMs) +
                                " samples=" + pcm.size + " rate=" + rate
                        )
                        wrote += put
                    }
                    // let the buffer drain: stopping the moment the last write returns cuts the tail
                    Thread.sleep(150)
                    runCatching { track.stop() }
                }
                runCatching { track.release() }
                onDone()
            }.apply { isDaemon = true }.start()
            return track
        }
    }
}
