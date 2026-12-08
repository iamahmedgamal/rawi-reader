package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.voice.ArabicG2P

/**
 * The bundled voice, as code: Arabic text -> the phoneme ids the voice model was trained on -> PCM.
 *
 * Nothing here is Android. The ONNX session is a [Runner], so id building and sample conversion are
 * checked on a desktop JVM against the ids the piper library itself produced for the same phonemes
 * (tests/PiperCheck.kt); the phone supplies a runner backed by onnxruntime-android.
 *
 * The id order is piper's, and it is not cosmetic: BOS, PAD, then every phoneme followed by a PAD,
 * then EOS. A missing PAD, or EOS in the wrong place, asks the model for audio it has never seen.
 * Phonemes the map does not know are dropped, which is what the library does too.
 */
class PiperVoice(
    private val idMap: Map<String, Int>,
    override val sampleRate: Int,
    private val noiseScale: Float,
    private val lengthScale: Float,
    private val noiseW: Float,
    private val runner: Runner,
    /**
     * Adds the harakat a book does not print, before the phonemes are built. Defaults to identity so a
     * check can feed exact phonemes; the app passes [com.iamahmedgamal.reader.voice.ArabicVowelGuess]
     * with the word list behind it.
     */
    private val vowelize: (String) -> String = { it },
) : BundledVoice {
    /** The model, wrapped. Returns raw float audio in [-1, 1]. */
    interface Runner {
        fun infer(ids: LongArray, scales: FloatArray): FloatArray
    }

    fun ids(text: String): LongArray = idsForPhonemes(ArabicG2P.phonemize(vowelize(text)))

    /** Phoneme string to ids. Public so a check can feed it the library's own phoneme list. */
    fun idsForPhonemes(phonemes: String): LongArray {
        val bos = idMap[BOS] ?: return LongArray(0)
        val pad = idMap[PAD] ?: return LongArray(0)
        val eos = idMap[EOS] ?: return LongArray(0)
        val out = ArrayList<Long>(phonemes.length * 2 + 3)
        out.add(bos.toLong())
        out.add(pad.toLong())
        var i = 0
        while (i < phonemes.length) {
            // the map has two-character phonemes (diphthongs) beside one-character ones
            val two = if (i + 1 < phonemes.length) phonemes.substring(i, i + 2) else ""
            val key = when {
                two.isNotEmpty() && idMap.containsKey(two) -> two
                idMap.containsKey(phonemes[i].toString()) -> phonemes[i].toString()
                else -> ""
            }
            if (key.isEmpty()) {
                i++
            } else {
                out.add(idMap.getValue(key).toLong())
                out.add(pad.toLong())
                i += key.length
            }
        }
        out.add(eos.toLong())
        return out.toLongArray()
    }

    /** One sentence of 16-bit mono audio at [sampleRate]. Empty when the voice has nothing to say. */
    override fun pcm(text: String): ShortArray = pcmForIds(ids(text))

    fun pcmForIds(ids: LongArray): ShortArray {
        if (ids.size < 3) return ShortArray(0)
        val audio = runner.infer(ids, floatArrayOf(noiseScale, lengthScale, noiseW))
        if (audio.isEmpty()) return ShortArray(0)
        var peak = 0f
        for (v in audio) {
            val a = if (v < 0f) -v else v
            if (a > peak) peak = a
        }
        if (peak < 1e-8f) return ShortArray(0) // a silent render is a failure, not audio
        // the library scales the whole utterance to full scale before writing 16-bit samples
        val gain = 1f / peak
        val out = ShortArray(audio.size)
        for (i in audio.indices) {
            var s = audio[i] * gain
            if (s > 1f) s = 1f
            if (s < -1f) s = -1f
            out[i] = (s * 32767f).toInt().toShort()
        }
        return out
    }

    companion object {
        const val BOS = "^"
        const val PAD = "_"
        const val EOS = "$"
    }
}
