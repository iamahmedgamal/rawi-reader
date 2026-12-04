package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.Paragraphs

/**
 * Which cached paragraph audio, if any, belongs to the sentence about to be spoken.
 *
 * The cache unit is a paragraph, not a sentence, so the lookup goes sentence -> paragraph -> cache key
 * -> file on disk. Pure: the caller supplies the "is this file there" test, which keeps every rule
 * testable without a device and without touching storage.
 */
object CachedAudio {

    /** A paragraph's audio as it sits on the device, with the timings file that goes beside it. */
    data class Clip(
        val paraId: String,
        val key: String,
        val ext: String,
        val path: String,
        val timingsPath: String,
    )

    /** Extensions in the order they are tried: the online voice returns OGG, older entries may be mp3. */
    private val EXTS = listOf("ogg", "mp3")

    /**
     * The clip for the paragraph holding [sentenceIndex], or null when nothing is cached for it.
     * [voiceId] and [settings] must be the ones the audio was generated with, or the key will not match.
     */
    fun clipFor(
        paras: List<Paragraphs.Para>,
        sentenceIndex: Int,
        voiceId: String,
        settings: String,
        exists: (String) -> Boolean,
    ): Clip? {
        val para = Paragraphs.paraOf(paras, sentenceIndex) ?: return null
        if (para.text.isBlank() || voiceId.isBlank()) return null
        val key = AudioCache.key(voiceId, settings, para.text)
        for (ext in EXTS) {
            val path = AudioFiles.path(key, ext)
            if (exists(path)) return Clip(para.id, key, ext, path, AudioFiles.timingsPath(key))
        }
        return null
    }
}
