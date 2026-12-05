package com.iamahmedgamal.reader.player

/**
 * Whether the phone really has an Arabic voice, as opposed to one that says it does.
 *
 * setLanguage returning a non-negative value is necessary and not sufficient: an engine can report
 * LANG_AVAILABLE and then read Arabic letters with an English voice, and the API reports no error for
 * a voice that is installed and broken. So the check is three things: the return code, the locale of
 * the voice actually selected, and a probe synthesis whose file is long enough to be speech.
 *
 * Nothing here falls back to an English voice reading Arabic. If the voice is not there, the reader
 * says so and offers the system settings.
 */
object VoiceGuard {
    enum class State { OK, NO_ARABIC, MISSING_DATA, WRONG_LOCALE, BROKEN_PROBE }

    /** A spoken sentence at any normal rate is tens of kilobytes; this is a floor, not a target. */
    const val MIN_PROBE_BYTES = 4_000L

    fun fromLanguage(setLanguageResult: Int, voiceLanguage: String?): State = when {
        setLanguageResult == -2 -> State.NO_ARABIC
        setLanguageResult == -1 -> State.MISSING_DATA
        voiceLanguage == null || !voiceLanguage.equals("ar", true) -> State.WRONG_LOCALE
        else -> State.OK
    }

    /** The probe only matters when everything else said yes. */
    fun afterProbe(state: State, probeBytes: Long): State =
        if (state != State.OK) state else if (probeBytes < MIN_PROBE_BYTES) State.BROKEN_PROBE else State.OK

    fun blocksReading(state: State): Boolean = state != State.OK
}
