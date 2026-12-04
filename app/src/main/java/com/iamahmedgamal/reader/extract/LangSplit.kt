package com.iamahmedgamal.reader.extract

/**
 * Splits a mixed-language sentence into per-language runs, so playback can speak Arabic runs with
 * an Arabic voice and Latin runs with an English one instead of letting one voice mangle the other.
 * Pure logic; the Android side will feed each run to the engine in order.
 *
 * Rules: a run is a maximal span in one script. Spaces and punctuation attach to the run before
 * them, except a leading run of punctuation/spaces, which attaches to what follows. A Latin run of
 * one short token between Arabic runs (a brand, an abbreviation) stays separate — the caller may
 * still choose to read it with the Arabic voice if it is very short.
 */
object LangSplit {
    enum class Lang { AR, LATIN, OTHER }

    data class Run(val text: String, val lang: Lang)

    private fun kind(c: Char): Lang = when {
        c in '؀'..'ۿ' || c in 'ݐ'..'ݿ' -> Lang.AR
        c in 'A'..'Z' || c in 'a'..'z' -> Lang.LATIN
        else -> Lang.OTHER
    }

    fun runs(s: String): List<Run> {
        val out = ArrayList<Run>()
        var cur = StringBuilder()
        var curLang = Lang.OTHER
        var started = false
        fun flush() {
            if (cur.isNotEmpty()) { out.add(Run(cur.toString(), curLang)); cur = StringBuilder() }
        }
        for (c in s) {
            val k = kind(c)
            if (!started) {
                // leading punctuation/spaces/digits wait here and attach to the first real run
                cur.append(c)
                if (k != Lang.OTHER) { started = true; curLang = k }
                continue
            }
            if (k == Lang.OTHER) { cur.append(c); continue }
            if (k == curLang) cur.append(c)
            else { flush(); cur.append(c); curLang = k }
        }
        flush()
        return out.filter { it.text.isNotBlank() }
    }

    /** The dominant language of a sentence: the one with more letters. */
    fun dominant(s: String): Lang {
        var ar = 0; var lat = 0
        for (c in s) when (kind(c)) { Lang.AR -> ar++; Lang.LATIN -> lat++; Lang.OTHER -> {} }
        return if (ar >= lat) Lang.AR else Lang.LATIN
    }
}
