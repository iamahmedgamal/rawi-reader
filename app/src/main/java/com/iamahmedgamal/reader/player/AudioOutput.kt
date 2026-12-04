package com.iamahmedgamal.reader.player

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors

/**
 * Plays PCM float samples on an AudioTrack (streaming mode). This is the output path for the on-device
 * engine, which returns samples rather than files; the cached online voice plays mp3s through
 * MediaPlayer instead.
 *
 * Kept deliberately small: one clip at a time, a completion callback, and stop() that is safe to call
 * from any thread. Failures surface as "not played" so the service can fall back to system TTS.
 */
class AudioOutput {

    private val worker = Executors.newSingleThreadExecutor()
    @Volatile private var track: AudioTrack? = null
    @Volatile private var generation = 0

    /** Plays [samples] at [sampleRate]; [onDone] runs on the worker thread when playback ends. */
    fun play(samples: FloatArray, sampleRate: Int, onDone: () -> Unit = {}): Boolean {
        if (samples.isEmpty() || sampleRate <= 0) return false
        val g = ++generation
        stopCurrent()
        worker.execute {
            var t: AudioTrack? = null
            try {
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT
                )
                val bytes = samples.size * 4
                t = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(maxOf(minBuf.coerceAtLeast(0), bytes.coerceAtMost(minBuf * 4)))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                track = t
                t.play()
                var written = 0
                while (written < samples.size && g == generation) {
                    val n = t.write(samples, written, samples.size - written, AudioTrack.WRITE_BLOCKING)
                    if (n <= 0) break
                    written += n
                }
                // let the buffer drain before reporting done, so the next sentence does not clip this one
                runCatching { t.stop() }
            } catch (e: Throwable) {
                // fall through: caller falls back to TTS
            } finally {
                runCatching { t?.release() }
                if (track === t) track = null
                if (g == generation) onDone()
            }
        }
        return true
    }

    /** Stops whatever is playing and invalidates any queued completion callback. */
    fun stop() {
        generation++
        stopCurrent()
    }

    private fun stopCurrent() {
        val t = track ?: return
        track = null
        runCatching { if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.pause() }
        runCatching { t.flush() }
        runCatching { t.stop() }
        runCatching { t.release() }
    }

    fun release() {
        stop()
        worker.shutdownNow()
    }
}
