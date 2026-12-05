package com.iamahmedgamal.reader.ui

/**
 * Which interface language a stored tag means. Kept apart from [LocaleChoice] so the rule is a plain
 * function that the JVM harness can check without Android.
 */
object LangTag {
    const val AR = "ar"
    const val EN = "en"

    /** Anything unrecognised means Arabic: the app must not fall back to the phone's own locale. */
    fun normalise(tag: String?): String =
        if (tag?.trim()?.lowercase()?.startsWith(EN) == true) EN else AR

    /**
     * No stored choice means the phone decides: an Arabic phone opens in Arabic, anything else in
     * English. He asked for both languages carried, neither one forced.
     */
    fun deviceDefault(language: String?): String =
        if (language?.trim()?.lowercase()?.startsWith(AR) == true) AR else EN

    fun other(tag: String): String = if (normalise(tag) == AR) EN else AR
}
