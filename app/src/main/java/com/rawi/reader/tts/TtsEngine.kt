package com.rawi.reader.tts

import android.content.Context
import com.rawi.reader.data.model.EngineStatus
import com.rawi.reader.data.model.EngineType
import com.rawi.reader.data.model.Mood
import com.rawi.reader.data.model.Sentence
import com.rawi.reader.data.model.VoiceProfile

/** One TTS engine behind a common interface. The playback controller only
 *  talks to this interface, so engines can be swapped or fall back without
 *  touching playback logic. */
interface TtsEngine {

    val type: EngineType

    /** Cheap availability check shown in Settings. Must not block. */
    suspend fun status(context: Context): EngineStatus

    /**
     * Speak one sentence.
     * @param startChar resume inside the sentence (exact character offset).
     * @param rate user speed 0.5f..2.0f, already combined with mood by caller
     *  for file engines; system engine applies mood itself.
     */
    /**
     * Active voice profile (one of the 6 synthetic voices). Called before
     * reading and whenever the user switches voice mid-reading. Engines
     * apply it on the next sentence — no restart of the book.
     */
    fun setVoiceProfile(profile: VoiceProfile) {}

    fun speak(
        sentence: Sentence,
        mood: Mood,
        rate: Float,
        startChar: Int,
        listener: Listener
    )

    /** Optional: generate/cache an upcoming sentence ahead of time.
     *  Must be silent on failure — never interrupt current playback. */
    fun prefetch(sentence: Sentence, mood: Mood, rate: Float) {}

    fun stop()
    fun release()

    interface Listener {
        fun onStart()
        /** Best-effort character offset while reading (exact on system TTS). */
        fun onRangeStart(charOffset: Int)
        fun onDone()
        fun onError(message: String)
    }
}
