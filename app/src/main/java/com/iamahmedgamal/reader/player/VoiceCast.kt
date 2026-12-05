package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.DialogueCues

/**
 * Who speaks each part of a sentence.
 *
 * One voice reading a novel reads a woman's line in a man's voice, which is the thing Ahmed asked to stop.
 * The text already carries the answer: `DialogueCues` finds the quoted spans and decides the speaker from the
 * narration around them. This turns that into playback shape - narration, then a quoted span, then narration
 * again - so the player can hand each part to its own voice.
 *
 * Pure and deterministic: the player must never read meaning, and the split must be the same every time the
 * same sentence is spoken, or a resume would change voices mid-sentence.
 */
object VoiceCast {

    /** A stretch of the sentence and who says it. Offsets are into the sentence, end exclusive. */
    data class Segment(val start: Int, val end: Int, val speaker: DialogueCues.Gender) {
        val isQuote: Boolean get() = speaker != DialogueCues.Gender.UNKNOWN || quoted
        /** Set by [segments] for a quoted span whose speaker could not be settled. */
        var quoted: Boolean = false
    }

    /**
     * The sentence split into narration and quotes, in order, covering it with no gaps.
     *
     * A quote with an unknown speaker is still a quote: it keeps its own span, and [castFor] sends it to the
     * narrator. Merging it into the narration instead would make the voice jump back and forth for nothing.
     */
    fun segments(sentence: String): List<Segment> {
        if (sentence.isEmpty()) return emptyList()
        val quotes = DialogueCues.quotes(sentence)
        if (quotes.isEmpty()) return listOf(Segment(0, sentence.length, DialogueCues.Gender.UNKNOWN))
        val out = ArrayList<Segment>()
        var at = 0
        for (q in quotes) {
            if (q.start > at) out.add(Segment(at, q.start, DialogueCues.Gender.UNKNOWN))
            out.add(Segment(q.start, q.end, q.speaker).also { it.quoted = true })
            at = q.end
        }
        if (at < sentence.length) out.add(Segment(at, sentence.length, DialogueCues.Gender.UNKNOWN))
        return out
    }

    /**
     * The voice for a segment: the character's when the speaker is known and a voice exists for it, the
     * narrator otherwise. An unknown speaker is never guessed into a character voice - a wrong voice is more
     * noticeable than a single narrator.
     */
    fun castFor(speaker: DialogueCues.Gender, narrator: String?, male: String?, female: String?): String? = when {
        narrator.isNullOrBlank() -> null
        speaker == DialogueCues.Gender.MALE && !male.isNullOrBlank() -> male
        speaker == DialogueCues.Gender.FEMALE && !female.isNullOrBlank() -> female
        else -> narrator
    }

    /** Whether any part of this sentence needs a voice other than the narrator. */
    fun needsCast(sentence: String, male: String?, female: String?): Boolean =
        segments(sentence).any { s -> s.quoted && castFor(s.speaker, "n", male, female) != "n" }
}
