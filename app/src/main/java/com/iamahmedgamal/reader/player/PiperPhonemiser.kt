package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.voice.ArabicG2P

/**
 * The two halves joined: the voice lane's ArabicG2P turns the sentence into IPA, and this turns the
 * IPA into the ids of the model that is actually installed. The map is handed in from the model's
 * .onnx.json, so nothing here knows any symbol.
 *
 * What it deliberately does not do: invent ids for Latin words, digits or links. ArabicG2P returns
 * nothing for them, so they come out as nothing here too, and the reader handles those runs itself
 * (numbers become Arabic words first; an English word or a link is spoken by another engine).
 */
class PiperPhonemiser(private val map: Map<String, IntArray>) : Phonemiser {
    override fun ids(text: String): LongArray = PhonemeIds.of(ArabicG2P.phonemize(text), map)

    /** True when the sentence produces no sound at all, which the reader must never do silently. */
    fun silent(text: String): Boolean = ids(text).size <= 2
}
