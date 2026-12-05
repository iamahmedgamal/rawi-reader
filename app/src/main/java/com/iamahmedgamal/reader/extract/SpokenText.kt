package com.iamahmedgamal.reader.extract

import com.iamahmedgamal.reader.data.ReplacementRules

/**
 * The single source of truth for what actually reaches the TTS engine. Playback and the
 * "show final spoken text" debug view both call this, so what the user hears and what the
 * debug view shows can never drift apart.
 *
 * Chain, in order:
 *   1. user replacement rules (written=>spoken, whole-word)
 *   2. pronunciation dictionary (plain text stays plain; entries alone add tashkeel —
 *      full-text vowelling is measurably worse: 6% WER plain vs 25% full, and slower)
 *   3. numbers/dates/times to Arabic words (the engine mangles Arabic digits; English
 *      digits are left alone because it reads them fine)
 */
object SpokenText {
    fun finalize(
        sentence: String,
        replacementRules: List<Pair<Regex, String>> = emptyList(),
        resolver: PronDict.Resolver? = null,
        dialect: PronDict.Dialect = PronDict.Dialect.MSA,
        egyNumbers: Boolean = false,
    ): String {
        var out = sentence
        if (replacementRules.isNotEmpty()) out = ReplacementRules.apply(replacementRules, out)
        if (resolver != null) out = resolver.resolve(out, dialect)
        if (NumberWords.shouldSpell(out)) out = NumberWords.apply(out, egyNumbers)
        return out
    }
}
