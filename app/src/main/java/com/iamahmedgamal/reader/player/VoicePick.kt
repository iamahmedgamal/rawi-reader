package com.iamahmedgamal.reader.player

/**
 * Which Arabic voice the app should read with on a fresh install, decided from the voices the phone's
 * engines actually report rather than from whatever the engine happens to default to. Google's Arabic
 * voice is the one worth having when Google Speech Services is installed; otherwise the best Arabic
 * voice from any installed engine; otherwise nothing, and the caller falls back to the engine default.
 * Pure, so the choice is testable without a phone.
 */
object VoicePick {
    data class Candidate(val engine: String, val name: String, val locale: String)

    const val GOOGLE_ENGINE = "com.google.android.tts"

    fun best(candidates: List<Candidate>, saved: String?): String? {
        if (!saved.isNullOrBlank() && candidates.any { it.name == saved }) return saved
        val arabic = candidates.filter { it.locale.startsWith("ar", ignoreCase = true) }
        if (arabic.isEmpty()) return null
        // Google's Arabic first, whatever variant it offers; then the Egyptian voice from any engine;
        // then the generic Arabic voice; then anything else Arabic
        val rank: (Candidate) -> Int = { c ->
            val loc = c.locale.lowercase()
            val byLocale = when {
                loc.startsWith("ar-eg") -> 0
                loc.startsWith("ar-xa") -> 1
                loc == "ar" -> 2
                else -> 3
            }
            (if (c.engine == GOOGLE_ENGINE) 0 else 4) + byLocale
        }
        return arabic.minByOrNull(rank)?.name
    }
}
