package com.iamahmedgamal.reader.extract

/** Evidence-based choice between single-language engines. Never trusts Latin OCR solely by its script. */
object OcrLanguage {
    enum class Language(val code: String, val rtl: Boolean) { ARABIC("ara", true), ENGLISH("eng", false) }
    data class Evidence(val letters: Int, val confidence: Double, val score: Double)

    fun evidence(words: List<PageAlign.Word>, lang: Language): Evidence {
        var letters = 0
        var weighted = 0.0
        var score = 0.0
        words.forEach { w ->
            val count = w.text.count { c -> c.isLetter() && Character.UnicodeScript.of(c.code) ==
                if (lang == Language.ARABIC) Character.UnicodeScript.ARABIC else Character.UnicodeScript.LATIN }
            if (count <= 0) return@forEach
            val n = count.coerceAtMost(16)
            val conf = w.conf.toDouble().coerceIn(0.0, 100.0)
            letters += n
            weighted += conf * n
            score += n * (conf - 45).coerceAtLeast(0.0) / 55.0
        }
        return Evidence(letters, if (letters == 0) 0.0 else weighted / letters, score)
    }

    /** High-quality evidence helper; per-page engine comparison still needed for mixed-language books. */
    fun confident(e: Evidence): Boolean = e.letters >= 20 && e.confidence >= 80 && e.score >= 16

    /** Preserve the established Arabic OCR route on a close decision; switch only with real evidence. */
    fun choose(ar: Evidence, en: Evidence): Language = when {
        en.letters < 4 -> Language.ARABIC
        ar.letters < 4 -> Language.ENGLISH
        en.confidence >= 60 && (en.score > ar.score * 1.25 || (ar.confidence < 50 && en.score > ar.score)) -> Language.ENGLISH
        else -> Language.ARABIC
    }

    fun englishQuality(e: Evidence): PageText.Quality = confidenceQuality(e)

    /** Same existing word-evidence bands apply to either dedicated script engine. */
    fun confidenceQuality(e: Evidence): PageText.Quality = when {
        e.letters < 4 || e.confidence < 50 || e.score < 2 -> PageText.Quality.NOT_TEXT
        e.confidence < 75 -> PageText.Quality.APPROXIMATE
        else -> PageText.Quality.NORMAL
    }
}
