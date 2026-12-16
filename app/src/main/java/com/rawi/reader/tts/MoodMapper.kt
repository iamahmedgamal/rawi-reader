package com.rawi.reader.tts

import com.rawi.reader.data.model.Mood

/**
 * One mood -> how each engine should sound.
 *
 * Audar tags are inline expression tokens the model understands natively.
 * System TTS has no tags, so the same mood is approximated with pitch and
 * rate. Nothing here is "AI magic": horror is slower + lower + whispered
 * tags, excited is faster + higher + [excited], and so on.
 */
object MoodMapper {

    /** Tags prepended to the sentence for Audar (space-separated, sparse). */
    fun audarTags(mood: Mood): String = when (mood) {
        Mood.CALM -> ""
        Mood.ROMANTIC -> "[sighs]"
        Mood.HORROR -> "[whispers]"
        Mood.EXCITED -> "[excited]"
        Mood.DOCUMENTARY -> ""
    }

    /** (pitch, rateFactor) for android.speech.tts.TextToSpeech. */
    fun systemSpeechParams(mood: Mood): Pair<Float, Float> = when (mood) {
        Mood.CALM -> 1.0f to 1.0f
        Mood.ROMANTIC -> 1.08f to 0.92f
        Mood.HORROR -> 0.82f to 0.85f
        Mood.EXCITED -> 1.25f to 1.12f
        Mood.DOCUMENTARY -> 0.98f to 1.0f
    }

    /** Tags applied to a sentence before handing it to Audar. */
    fun tagSentence(text: String, mood: Mood): String {
        val tags = audarTags(mood)
        return if (tags.isEmpty()) text else "$tags $text"
    }
}
