package com.iamahmedgamal.reader.player

import java.io.File
import java.io.FileOutputStream

/**
 * The voice that ships: a bundled model behind [SpeechEngine], so playback asks the same question of
 * it as of any other engine and never learns which one answered.
 *
 * [id] is part of every cache key, so a sentence rendered by this engine can never be played back as
 * another engine's audio, and swapping in a better model later is a new id, not a new reading path.
 *
 * Rendering is synchronous and slow (a second or two for a sentence on a phone): callers run it off
 * the main thread.
 */
class PiperEngine(private val voice: BundledVoice, private val name: String,
    private val coverage: Set<LangSplit2> = setOf(LangSplit2.AR),
    override val id: String = "piper-$name-v1",
) : LocalRenderEngine {

    override val voices: VoiceMap = SingleVoiceMap(name)

    /** A pre-render engine serves from its own cache, so there is nothing to queue inside it. */
    override val queueAhead: Boolean = false

    /** Arabic only: this model would read English with Arabic phonology, so it does not cover it. */
    override fun covers(lang: LangSplit2): Boolean = lang in coverage

    override val sampleRate: Int get() = voice.sampleRate

    override fun render(text: String): ShortArray = voice.pcm(text)

    /**
     * Writes [text] as a 16-bit mono WAV at [out]. False when nothing could be said, which the caller
     * must treat as "no audio", never as an empty clip to play. Written under a .part name and renamed,
     * so a killed render cannot leave a half file that playback would accept.
     */
    fun wav(text: String, out: File): Boolean {
        val pcm = render(text)
        if (pcm.isEmpty()) return false
        return wavOf(pcm, out)
    }

    /** The same file, from samples already rendered: the caller keeps them for the word timings. */
    override fun wavOf(pcm: ShortArray, out: File): Boolean {
        if (pcm.isEmpty()) return false
        out.parentFile?.mkdirs()
        val part = File(out.parentFile, out.name + ".part")
        FileOutputStream(part).use { f ->
            f.write(header(pcm.size * 2, voice.sampleRate))
            val bytes = ByteArray(pcm.size * 2)
            for (i in pcm.indices) {
                val v = pcm[i].toInt()
                bytes[i * 2] = (v and 0xff).toByte()
                bytes[i * 2 + 1] = ((v shr 8) and 0xff).toByte()
            }
            f.write(bytes)
            f.flush()
        }
        return part.renameTo(out)
    }

    private fun header(dataBytes: Int, rate: Int): ByteArray {
        val b = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray(Charsets.US_ASCII))
        b.putInt(36 + dataBytes)
        b.put("WAVEfmt ".toByteArray(Charsets.US_ASCII))
        b.putInt(16)          // PCM header size
        b.putShort(1)         // PCM
        b.putShort(1)         // mono
        b.putInt(rate)
        b.putInt(rate * 2)    // byte rate
        b.putShort(2)         // block align
        b.putShort(16)        // bits
        b.put("data".toByteArray(Charsets.US_ASCII))
        b.putInt(dataBytes)
        return b.array()
    }
}
