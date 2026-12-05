package com.iamahmedgamal.reader.player

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.io.File
import java.util.Locale

internal fun openAndroidTts(
    context: Context,
    engine: String? = null,
    onInit: (Boolean) -> Unit,
): TtsAdapter<Voice> {
    val listener = TextToSpeech.OnInitListener { onInit(it == TextToSpeech.SUCCESS) }
    return TtsAdapter(AndroidTtsBackend(TextToSpeech(context, listener, engine)))
}

private class AndroidTtsBackend(private val tts: TextToSpeech) : TtsBackend<Voice> {
    override val defaultEngine: String? get() = tts.defaultEngine
    override val voices: Set<Voice>? get() = tts.voices
    override val voice: Voice? get() = tts.voice

    override fun configureMediaSpeech() {
        tts.setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        )
    }

    override fun setSpeechRate(rate: Float) { tts.setSpeechRate(rate) }
    override fun setLanguage(locale: Locale): Int = tts.setLanguage(locale)
    override fun selectVoice(voice: Voice) { tts.setVoice(voice) }

    override fun setProgressListener(listener: TtsProgress) {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = listener.onStart(id)
            override fun onDone(id: String) = listener.onDone(id)
            override fun onRangeStart(id: String, start: Int, end: Int, frame: Int) =
                listener.onRangeStart(id, start, end, frame)
            @Deprecated("deprecated") override fun onError(id: String) = listener.onError(id)
        })
    }

    override fun synthesizeToFile(text: String, file: File, id: String): Boolean =
        tts.synthesizeToFile(text, Bundle(), file, id) == TextToSpeech.SUCCESS

    override fun speak(text: String, queue: TtsQueue, id: String) {
        val mode = when (queue) {
            TtsQueue.FLUSH -> TextToSpeech.QUEUE_FLUSH
            TtsQueue.ADD -> TextToSpeech.QUEUE_ADD
        }
        tts.speak(text, mode, null, id)
    }

    override fun stop() { tts.stop() }
    override fun shutdown() { tts.shutdown() }
}
