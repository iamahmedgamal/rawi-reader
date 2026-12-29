package com.iamahmedgamal.reader.player

/**
 * Whether the bundled voice may read a sentence, as a rule that can be checked without a phone.
 *
 * It exists because the three-state voice screen makes a promise: the button that says "read with the
 * phone voice" produces the phone's voice. The bundled engine sits earlier in the chain than the
 * system one, so without this rule the button would play the bundled voice and the label would lie.
 *
 * Deliberately takes a plain boolean rather than the provider enum, so the rule is testable on its own
 * without dragging the whole provider graph into the harness.
 */
object VoiceChoice {
    /** A stale preference must never unlock the rejected platform fallback in a disabled build. */
    fun phoneFallbackAllowed(deviceVoiceEnabled: Boolean, wasExplicitlyChosen: Boolean): Boolean =
        deviceVoiceEnabled && wasExplicitlyChosen

    /**
     * An installed local candidate permits an explicit test request, not a claim of quality or runtime
     * readiness. A missing candidate leaves document reading available with no listening action.
     */
    fun canRequestListening(
        localCandidateInstalled: Boolean,
        deviceVoiceEnabled: Boolean,
        phoneVoiceChosen: Boolean,
        neuralEnabled: Boolean = false,
    ): Boolean = neuralEnabled || localCandidateInstalled || phoneFallbackAllowed(deviceVoiceEnabled, phoneVoiceChosen)


    /**
     * [onDeviceChosen] is true when the provider policy picked the bundled engine for this sentence,
     * [skippedThisSentence] is true when that engine already failed on it (so it must not be tried
     * twice), and [phoneVoiceChosen] is true only when the person pressed the button that names the
     * phone's voice.
     */
    fun useBundled(
        onDeviceChosen: Boolean,
        skippedThisSentence: Boolean,
        phoneVoiceChosen: Boolean,
    ): Boolean = onDeviceChosen && !skippedThisSentence && !phoneVoiceChosen
}
