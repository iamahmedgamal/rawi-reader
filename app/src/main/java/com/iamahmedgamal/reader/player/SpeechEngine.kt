package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.TextPrep

/**
 * Pluggable speech engine, type level only. ReadingService currently speaks through the Android
 * system TTS directly; when the voice agent's winner lands, an engine object implements this and the
 * service talks to the interface instead. The Egyptian engine (Audar Flash or whoever wins) drops in
 * as another implementation without touching playback, resume, cache or casting logic.
 *
 * Contract:
 * - [id] is part of every audio cache key (AudioPlan.keyOf), so swapping engines never replays
 *   another engine's files.
 * - [voices] maps roles and dialects to whatever voice id the engine understands; one-voice engines
 *   return SingleVoiceMap.
 * - [queueAhead] tells the service whether the engine can hold the next utterance while the current
 *   one plays (system TTS can; a pre-render engine serves from the cache instead).
 * - Nothing here returns audio: what an engine produces is its own business. The service only ever
 *   indexes utterances (see Utterance.kt) and positions.
 */
interface SpeechEngine {
    val id: String
    val voices: VoiceMap
    val queueAhead: Boolean

    /** Languages this engine can read well; the service falls back to system TTS for the rest. */
    fun covers(lang: LangSplit2): Boolean
}

/** Language tag without dragging the extractor in here: AR for Arabic, LATIN for English/Latin. */
enum class LangSplit2 { AR, LATIN }

/** Free, on-device rendered narration uses this contract; the service need not know its model family. */
interface LocalRenderEngine : SpeechEngine, AutoCloseable {
    override fun close() {}
    val sampleRate: Int
    fun render(text: String): ShortArray
    fun wavOf(pcm: ShortArray, out: java.io.File): Boolean
}
