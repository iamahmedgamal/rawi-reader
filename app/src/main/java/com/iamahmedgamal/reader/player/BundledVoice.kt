package com.iamahmedgamal.reader.player

/**
 * What [PiperEngine] needs from a bundled model: a sample rate and a sentence to PCM.
 *
 * Two models are behind it now - the piper voice that was rejected on Ahmed's ear, and the tiny-voca
 * model that replaced it - so the engine takes this rather than a concrete class, and the reading
 * path never learns which one answered.
 */
interface BundledVoice {
    val sampleRate: Int

    /** One sentence of 16-bit mono audio at [sampleRate]; empty when the voice has nothing to say. */
    fun pcm(text: String): ShortArray
}
