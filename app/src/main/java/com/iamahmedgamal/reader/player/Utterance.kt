package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.DialogueCues
import com.iamahmedgamal.reader.extract.TextPrep

/**
 * The utterance seam. Rules this file exists to hold:
 *
 * - The player only ever indexes a flat list of utterances; it never reads text meaning.
 * - Saved progress stays chapter:sentenceIndex. Utterances are derived deterministically from the
 *   sentence text (this file), so a stored position always maps to the same audio. Sub-parts inside
 *   one sentence are allowed; resume lands on the sentence that contains them.
 * - Engines plug in through [VoiceMap]: voiceFor(role, dialect). A one-voice engine returns the same
 *   voice for everything ([SingleVoiceMap]); a multi-voice engine can cast per role.
 * - No casting is wired into playback yet: ReadingService still speaks plain sentences. This file is
 *   the seam the engine work will hang on.
 */

enum class Role { NARRATOR, MALE, FEMALE, UNKNOWN }

enum class UtteranceStyle { PLAIN, DIALOGUE, EMPHASIS }

/** One speakable unit: text plus everything an engine needs, and nothing it doesn't. */
data class Utterance(
    val text: String,
    val role: Role = Role.NARRATOR,
    val dialect: TextPrep.Dialect = TextPrep.Dialect.MSA,
    val pauseMs: Int = 300,
    val style: UtteranceStyle = UtteranceStyle.PLAIN,
)

/** Maps a role and dialect to an engine voice id. */
interface VoiceMap {
    fun voiceFor(role: Role, dialect: TextPrep.Dialect): String
}

/** One-voice engines: every role and dialect maps to the single voice. */
class SingleVoiceMap(private val voice: String = "default") : VoiceMap {
    override fun voiceFor(role: Role, dialect: TextPrep.Dialect) = voice
}

object Utterances {
    /**
     * Deterministic: the same sentence always yields the same utterance list, so a saved
     * chapter:sentenceIndex position survives restarts and app updates.
     * Segmentation (clean, split, dialect, pauses) is TextPrep's; speaker gender is DialogueCues'.
     * A quote keeps the role it opened with across its chunks; the next narration resets it.
     */
    fun forSentence(sentence: String): List<Utterance> {
        val out = ArrayList<Utterance>()
        var lastNarration = ""
        var openRole = Role.UNKNOWN
        for (seg in TextPrep.route(sentence)) {
            if (!seg.speech) {
                lastNarration = seg.text
                openRole = Role.UNKNOWN
                out.add(Utterance(seg.text, Role.NARRATOR, seg.dialect, seg.pauseMs, UtteranceStyle.PLAIN))
                continue
            }
            if (openRole == Role.UNKNOWN) {
                openRole = when (DialogueCues.speakerOf(seg.text, lastNarration)) {
                    DialogueCues.Gender.MALE -> Role.MALE
                    DialogueCues.Gender.FEMALE -> Role.FEMALE
                    DialogueCues.Gender.UNKNOWN -> Role.UNKNOWN
                }
            }
            out.add(Utterance(seg.text, openRole, seg.dialect, seg.pauseMs, UtteranceStyle.DIALOGUE))
        }
        return out
    }

    /** Whole chapter: one flat list per sentence index, so progress stays chapter:sentenceIndex. */
    fun forSentences(sentences: List<String>): List<List<Utterance>> = sentences.map { forSentence(it) }
}
