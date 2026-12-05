package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.TextPrep

/**
 * Capabilities for provider selection. Live synthesis goes through TtsAdapter.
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
