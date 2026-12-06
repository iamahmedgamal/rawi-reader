/*
 * VoiceFallback - which voice reads when the bundled one cannot.
 * Copyright 2026 Ahmed Gamal. Licensed under the Apache License, Version 2.0.
 *
 * A reader that cannot read at all is worse than a reader with a plain voice, so the phone's own
 * TTS is the floor. Three conditions, from the product owner, and they are the whole of this file:
 *   - it is never the default: the bundled voice is asked first, every sentence;
 *   - it is never offered as a choice anywhere in the UI: there is no list of the phone's voices;
 *   - when it speaks, the reader is told in one plain sentence what happened, rather than the voice
 *     changing under them silently.
 *
 * Pure so the rules are checked without a device (tests/VoiceFallbackCheck.kt).
 */
package com.iamahmedgamal.reader.player

object VoiceFallback {

    /** What the bundled voice did for this sentence. */
    enum class Bundled {
        /** It spoke, or this sentence is not its language (Latin text), so nothing failed. */
        READY,

        /** This build carries no bundled voice at all. */
        ABSENT,

        /** It is installed but could not speak this sentence. */
        FAILED,
    }

    enum class Speaker { BUNDLED, SYSTEM, NONE }

    /** [announce] is true only on the first sentence the phone's voice reads in a run. */
    data class Plan(val speaker: Speaker, val announce: Boolean)

    fun plan(bundled: Bundled, systemReady: Boolean, alreadyAnnounced: Boolean): Plan = when {
        bundled == Bundled.READY -> Plan(Speaker.BUNDLED, announce = false)
        // nothing else can speak: the screen's own "no Arabic voice" message is the honest answer, and
        // there is nothing to announce
        !systemReady -> Plan(Speaker.NONE, announce = false)
        else -> Plan(Speaker.SYSTEM, announce = !alreadyAnnounced)
    }
}
