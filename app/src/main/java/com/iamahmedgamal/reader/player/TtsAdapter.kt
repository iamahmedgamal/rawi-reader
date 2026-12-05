package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.Paragraphs
import java.io.File
import java.util.Locale

internal enum class TtsQueue { FLUSH, ADD }

internal interface TtsProgress {
    fun onStart(id: String)
    fun onDone(id: String)
    fun onRangeStart(id: String, start: Int, end: Int, frame: Int)
    fun onError(id: String)
}

/** The engine operations available to playback and voice previews. */
internal interface TtsBackend<V> {
    val defaultEngine: String?
    val voices: Set<V>?
    val voice: V?

    fun configureMediaSpeech()
    fun setSpeechRate(rate: Float)
    fun setLanguage(locale: Locale): Int
    fun selectVoice(voice: V)
    fun setProgressListener(listener: TtsProgress)
    fun synthesizeToFile(text: String, file: File, id: String): Boolean
    fun speak(text: String, queue: TtsQueue, id: String)
    fun stop()
    fun shutdown()
}

/** Keeps caller code on the same contract for playback, voice selection and previews. */
internal class TtsAdapter<V>(backend: TtsBackend<V>) : TtsBackend<V> by backend {
    companion object {
        /** Cached synthesis is independent of whether the Android engine has initialized. */
        fun fetchClips(
            baseUrl: String,
            voice: String,
            settings: String,
            root: File,
            clientId: String,
            book: String,
            page: Int,
            paragraphs: List<Paragraphs.Para>,
        ): List<ClipFetcher.Result> = ClipFetcher(
            baseUrl = baseUrl,
            voice = voice,
            settings = settings,
            transport = HttpTransport(baseUrl),
            write = { path, bytes -> File(root, path).apply { parentFile?.mkdirs() }.writeBytes(bytes) },
            rename = { from, to -> File(root, from).renameTo(File(root, to)) },
            exists = { path -> File(root, path).let { it.isFile && AudioFiles.usable(it.length()) } },
            provider = "inworld",
            clientId = clientId,
        ).fetch(book, page, paragraphs)
    }
}
