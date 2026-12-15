package com.rawi.reader.tts

/**
 * Diacritization (تشكيل) before synthesis.
 *
 * Which engines need it:
 *  - Audar: NO — verified from the Audar README: "raw text in, no
 *    diacritization step to fail on diacritic-free input". Dialect coverage
 *    comes from data, not from tashkeel.
 *  - Piper Arabic: RECOMMENDED — VITS Arabic voices pronounce better with
 *    tashkeel, but still speak without it.
 *  - System TTS: NO — the platform engine does its own text processing.
 *  - SILMA / Nabra (future engines): REQUIRED — they expect tashkeel'd input.
 *
 * v1 ships a NoOp implementation and reports that honestly in Settings:
 * the text is read as written. A future on-device diacritizer (open-source
 * model, e.g. a CATT diacritizer via a newer sherpa-onnx, or CAMeL Tools
 * offline) plugs in here behind this same interface — no other code changes.
 */
interface Diacritizer {
    val name: String
    val available: Boolean
    val detail: String
    suspend fun diacritize(text: String): String
}

object NoOpDiacritizer : Diacritizer {
    override val name: String = "بدون تشكيل تلقائي"
    override val available: Boolean = false
    override val detail: String =
        "التشكيل التلقائي مش متاح في النسخة دي. النص بيتقرأ زي ما هو مكتوب. " +
            "شاكر وAudar مش محتاجين تشكيل أصلاً، وPiper بيشتغل من غيره بس النطق أدق بيه."
    override suspend fun diacritize(text: String): String = text
}

object DiacritizerPolicy {
    /** Does this engine need tashkeel for correct pronunciation? */
    fun needsDiacritics(engine: com.rawi.reader.data.model.EngineType): Boolean =
        when (engine) {
            com.rawi.reader.data.model.EngineType.SHAKIR -> false // neural, reads raw text
            com.rawi.reader.data.model.EngineType.SYSTEM -> false
            com.rawi.reader.data.model.EngineType.PIPER -> true // recommended, not fatal
            com.rawi.reader.data.model.EngineType.AUDAR -> false
        }
}
