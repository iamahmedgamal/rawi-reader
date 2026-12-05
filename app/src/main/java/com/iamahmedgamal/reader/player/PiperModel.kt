package com.iamahmedgamal.reader.player

import java.io.File

/**
 * The on-device voice's two files and whether they can be used. Piper needs the model and its .json
 * side by side: the json carries the phoneme ids and the 22050 Hz rate, so a model without it cannot
 * produce a single sound.
 *
 * The rule this file exists for: never fall back to the phone's voice in silence. If the model is not
 * there, the reader says so. A quiet switch to another voice is exactly how a build came back sounding
 * wrong while everything looked fine.
 */
object PiperModel {
    const val DIR = "piper"
    const val MODEL = "ar_JO-clartts-medium.onnx"
    const val CONFIG = "ar_JO-clartts-medium.onnx.json"
    /** Not 16000, not 44100. A wrong rate on AudioTrack is silent, with no error. */
    const val SAMPLE_RATE = 22050

    enum class Status { READY, NO_MODEL, NO_CONFIG, EMPTY_MODEL, NO_PHONEMISER }

    fun modelFile(base: File): File = File(File(base, DIR), MODEL)
    fun configFile(base: File): File = File(File(base, DIR), CONFIG)

    /** What the reader may do with the voice, decided from the files and the phonemiser it was given. */
    fun statusOf(base: File, hasPhonemiser: Boolean): Status {
        val model = modelFile(base)
        if (!model.isFile) return Status.NO_MODEL
        if (model.length() <= 0L) return Status.EMPTY_MODEL
        if (!configFile(base).isFile) return Status.NO_CONFIG
        if (!hasPhonemiser) return Status.NO_PHONEMISER
        return Status.READY
    }

    /** True only when the voice can actually speak; everything else has to be said out loud in the UI. */
    fun ready(base: File, hasPhonemiser: Boolean): Boolean = statusOf(base, hasPhonemiser) == Status.READY
}

/**
 * Arabic text to the model's own phoneme ids. ArabicG2P supplies this; the engine never invents ids,
 * because the id alphabet is the model's (166 symbols in this one) and a wrong id is a wrong sound,
 * not an error.
 */
interface Phonemiser {
    /** int64 ids, because that is the tensor type the model takes. */
    fun ids(text: String): LongArray
}
