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

    /**
     * The label itself, with the words passed in so the picker and the reader screen say the same thing
     * and no screen has to build its own version of the rule.
     */
    fun label(tag: String, localeDisplayName: String, fusha: String, regional: (String) -> String): String {
        val region = regionOf(tag)
        return when (kind(tag)) {
            Kind.FUSHA -> fusha
            Kind.REGIONAL -> if (region != null) regional(region) else localeDisplayName.ifBlank { tag }
            Kind.OTHER -> localeDisplayName.ifBlank { tag }
        }
    }

    /**
     * What else the engine declares about a voice, so two voices that share a label can still be told
     * apart: Google ships a male and a female ar-XA voice, and two rows reading "فصحى" with nothing else
     * are a choice nobody can make. Only what the engine itself says is used; an engine that declares
     * nothing gets no word rather than a guess.
     */
    fun detail(features: Collection<String>?, male: String, female: String): String {
        val f = features.orEmpty().map { it.trim().lowercase() }
        val isMale = f.any { it == "gender=male" || it == "male" }
        val isFemale = f.any { it == "gender=female" || it == "female" }
        return when {
            isMale && !isFemale -> male
            isFemale && !isMale -> female
            else -> ""
        }
    }

    /** The country the voice declares, or null when it declares none (which is what Fusha voices do). */
    fun regionOf(tag: String): String? = tag.replace('_', '-').split('-')
        .getOrNull(1)?.uppercase()
        ?.takeIf { it.length == 2 && it != "XA" }
}
