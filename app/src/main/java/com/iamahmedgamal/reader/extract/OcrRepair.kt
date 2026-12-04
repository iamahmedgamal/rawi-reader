package com.iamahmedgamal.reader.extract

import android.content.Context

/**
 * Best-effort repair of unclear OCR words. Only words Tesseract itself is unsure about are touched,
 * so valid Egyptian or MSA words are never "corrected". Nothing is ever dropped: if no candidate fits, the word stays.
 * Word list: FrequencyWords ar_50k (CC BY-SA 4.0), see docs/NOTICE.md.
 */
object OcrRepair {
    const val CONF_LIMIT = 75f
    private const val MIN_FREQ = 2000
    private const val AR = "ابتثجحخدذرزسشصضطظعغفقكلمنهويءأإآؤئىة"
    private val arWord = Regex("[\\u0621-\\u064A]+")
    @Volatile private var freq: Map<String, Int>? = null

    private fun dict(ctx: Context): Map<String, Int> = freq ?: synchronized(this) {
        freq ?: HashMap<String, Int>(50000).also { m ->
            ctx.assets.open("ar_freq.txt").bufferedReader().useLines { ls ->
                ls.forEach { l -> val i = l.lastIndexOf(' '); if (i > 0) l.substring(i + 1).toIntOrNull()?.let { m[l.substring(0, i)] = it } }
            }
            freq = m
        }
    }

    private fun candidates(w: String): Sequence<String> = sequence {
        for (i in 0..w.length) {
            val a = w.substring(0, i); val b = w.substring(i)
            if (b.isNotEmpty()) { yield(a + b.substring(1)); for (c in AR) yield(a + c + b.substring(1)) }
            for (c in AR) yield(a + c + b)
            if (b.length > 1) yield(a + b[1] + b[0] + b.substring(2))
        }
    }

    /** Returns the repaired word, or the same word when confident, valid or unfixable. */
    fun word(ctx: Context, w: String, conf: Float): String = word(w, conf, dict(ctx))

    /** Pure core, testable without Android: same rules, dictionary passed in. */
    fun word(w: String, conf: Float, d: Map<String, Int>): String {
        if (!arWord.matches(w) || w.length < 3) return w
        if (w in d) return w
        // Alif maqsura (ى) printed where ya (ي) belongs: mid-word it never occurs; at the end only fix when the ya form is a known word
        if (w.contains('\u0649')) {
            val mid = w.dropLast(1).replace('\u0649', '\u064A') + w.last()
            val fixed = if (mid.endsWith('\u0649') && mid !in d && mid.dropLast(1) + '\u064A' in d) mid.dropLast(1) + '\u064A' else mid
            if (fixed != w) return fixed
        }
        // "ء" printed where the Arabic comma belongs
        if (w.endsWith("ء") && w.length > 3 && w.dropLast(1) in d) return w.dropLast(1) + "،"
        if (conf >= CONF_LIMIT || w.length < 4) return w
        var best: String? = null; var bestF = MIN_FREQ
        for (c in candidates(w)) { val f = d[c] ?: continue; if (f > bestF) { best = c; bestF = f } }
        return best ?: w
    }
}
