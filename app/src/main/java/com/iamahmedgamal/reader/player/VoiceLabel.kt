package com.iamahmedgamal.reader.player

/**
 * What a voice is called on screen.
 *
 * An engine's voice id ("ar-xa-x-arc-local") tells a person nothing, so it is never shown. The label is
 * built from the locale the voice itself declares: whether it declares a country is the only honest
 * thing we can say about it, so a voice with no country is called Fusha and one with a country is called
 * Arabic (that country). Nothing claims a voice is "natural" or "better".
 */
object VoiceLabel {
    enum class Kind { FUSHA, REGIONAL, OTHER }

    fun kind(tag: String): Kind {
        val parts = tag.replace('_', '-').split('-')
        if (!parts.firstOrNull().orEmpty().equals("ar", true)) return Kind.OTHER
        return if (regionOf(tag) == null) Kind.FUSHA else Kind.REGIONAL
    }

    fun isFusha(tag: String): Boolean = kind(tag) == Kind.FUSHA

    /** The country the voice declares, or null when it declares none (which is what Fusha voices do). */
    fun regionOf(tag: String): String? = tag.replace('_', '-').split('-')
        .getOrNull(1)?.uppercase()
        ?.takeIf { it.length == 2 && it != "XA" }
}
