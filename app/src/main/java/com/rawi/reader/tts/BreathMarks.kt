package com.rawi.reader.tts

/**
 * Gives a long unpunctuated sentence somewhere to breathe.
 *
 * Scanned books — and our own extraction — lose their commas. A 300-character sentence with no
 * punctuation is read in one breath: the engine either rushes it or stops somewhere that has nothing
 * to do with the meaning, which is a large part of why the reading sounds mechanical.
 *
 * A spoken comma is placed before a connector ("ثم", "لكن", "حيث", "بينما", "لذلك" …) or before a
 * relative pronoun, and only when the sentence is long enough and has no punctuation of its own.
 * The displayed text is never touched, nothing is guessed at, and when there is no clear boundary the
 * sentence is left exactly as it is.
 */
object BreathMarks {

    /** Below this, a sentence is short enough to read in one breath. */
    const val MIN_CHARS = 130

    /** A breath may not leave less than this on either side of it. */
    const val MIN_SIDE_CHARS = 40

    /** Words that open a new clause rather than continuing one. */
    private val connectors = listOf(
        "ثم ", "لكن ", "لكنّ ", "حيث ", "بينما ", "لذلك ", "إذ ", "عندما ", "حين ", "بعد أن ",
        "قبل أن ", "كما أن ", "غير أن ", "ومع ذلك ", "في حين ", "التي ", "الذي ", "الذين ",
        "والتي ", "والذي "
    )

    /** Any of these already gives the sentence its own breathing. */
    private val existingPunctuation = Regex("[،؛:…\\-–—,.!؟?]")

    /** The spoken copy of [text], with at most one added comma. */
    fun spoken(text: String): String {
        val trimmed = text.trim()
        if (trimmed.length < MIN_CHARS) return text
        if (existingPunctuation.containsMatchIn(trimmed)) return text
        val at = boundaryIn(trimmed) ?: return text
        return trimmed.substring(0, at).trimEnd() + "، " + trimmed.substring(at).trimStart()
    }

    /** Index in [text] where a comma would go, or null when no boundary is clear enough. */
    private fun boundaryIn(text: String): Int? {
        var best: Int? = null
        for (connector in connectors) {
            var from = 0
            while (true) {
                val idx = text.indexOf(" $connector", from)
                if (idx < 0) break
                val at = idx + 1
                // Leave real words on both sides, and prefer the middle of the sentence.
                if (at >= MIN_SIDE_CHARS && text.length - at >= MIN_SIDE_CHARS) {
                    if (best == null || Math.abs(at - text.length / 2) < Math.abs(best - text.length / 2)) {
                        best = at
                    }
                }
                from = idx + 1
            }
        }
        return best
    }
}
