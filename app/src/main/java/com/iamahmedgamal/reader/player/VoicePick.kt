package com.iamahmedgamal.reader.player

/**
 * Which Arabic voice the app should read with on a fresh install, decided from the voices the phone's
 * engine actually reports rather than from whatever it happens to default to.
 *
 * The reader speaks with the phone's own text-to-speech engine and nothing else: there is no bundled
 * voice, no download, and no second engine behind a flag (2026-12-05 decision, from the licence work).
 * So the choice is about locale, not about which engine is better: Egyptian Arabic first, because that
 * is the Arabic this reader was built for, then any other installed Arabic voice, then nothing, and the
 * caller falls back to the engine default. Which engine a voice belongs to does not rank it: a phone
 * with two engines installed has one voice list, and the best Arabic in it wins.
 * Pure, so the choice is testable without a phone.
 */
object VoicePick {
    data class Candidate(val engine: String, val name: String, val locale: String)

    const val GOOGLE_ENGINE = "com.google.android.tts"

    fun best(candidates: List<Candidate>, saved: String?): String? {
        if (!saved.isNullOrBlank() && candidates.any { it.name == saved }) return saved
        val arabic = candidates.filter { it.locale.startsWith("ar", ignoreCase = true) }
        if (arabic.isEmpty()) return null
        // Egyptian Arabic first, then the generic Arabic voice, then any other Arabic variant. The
        // engine a voice belongs to is deliberately not part of the ranking: there is one engine, and
        // preferring one vendor's Arabic over the phone's own is how the reader ended up reading with a
        // voice the user did not choose.
        val rank: (Candidate) -> Int = { c ->
            val loc = c.locale.lowercase()
            when {
                loc.startsWith("ar-eg") -> 0
                loc == "ar" -> 1
                else -> 2
            }
        }
        return arabic.minByOrNull(rank)?.name
    }
}
