package com.iamahmedgamal.reader.player

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow

data class PlayState(
    val docId: String? = null,
    val title: String = "",
    val chapterIdx: Int = 0,
    val chapterTitle: String = "",
    val chapterTitles: List<String> = emptyList(),
    val sentIdx: Int = 0,
    val sentCount: Int = 0,
    val sentence: String = "",
    val playing: Boolean = false,
    val timerEndsAt: Long = 0L,
    val rate: Float = 1f,
    val voiceMissing: Boolean = false,
    /** True when the voice that is selected is not Arabic at all, which is a different thing to say. */
    val voiceWrongLocale: Boolean = false,
    /**
     * True when the bundled voice could not speak and the phone's own voice is reading instead. The
     * screen says so in one sentence; the phone's voices are never offered as a choice.
     */
    val voiceFallback: Boolean = false,
    /**
     * The neural voice could not fetch this sentence: the network is down, the endpoint refused, or the
     * paragraph has already failed twice. The screen says so and offers the phone voice as a choice;
     * nothing is read in a voice the person did not pick.
     */
    val voiceNeedsNetwork: Boolean = false,
    /** Why the neural voice could not fetch: "offline", "refused", "rate" or "paragraph". */
    val voiceNeedsNetworkReason: String = "",
    /**
     * True when this book's text came out of a recogniser rather than a text layer. The words are real
     * Arabic; their order inside a line often is not, so the screen says so before the book is read.
     */
    val machineRead: Boolean = false,
    /** 1-based PDF page for the sentence being read; 0 when this book has no page view. */
    val page: Int = 0,
    /** Word of the current sentence being spoken, -1 when the engine gives no position. */
    val word: Int = -1,
    /**
     * The exact text handed to the engine, which may differ from [sentence] after numbers and replacements
     * are applied. The word index belongs to this text, not to the page.
     */
    val spoken: String = "",
    /** The voice this install reads with, null while the system default is still in use. */
    val voiceName: String? = null,
    /** True while this chapter is still being read from the scan: there is nothing to speak yet. */
    val preparing: Boolean = false,
    /** Pages done and pages total for the book being prepared, 0 when nothing is being prepared. */
    val preparingDone: Int = 0,
    val preparingTotal: Int = 0,
    /** An interrupted scan must not look like a permanently waiting reader or a finished book. */
    val ocrStoppedPage: Int? = null,
    val ocrRetryable: Boolean = false,
    val bookFinished: Boolean = false,
    val voiceLoading: Boolean = false,
)

/** Shared state the UI observes. The service owns playback and writes here. */
object Reader {
    val state = MutableStateFlow(PlayState())

    const val ACTION_OPEN = "reader.OPEN"
    const val ACTION_PLAY = "reader.PLAY"
    const val ACTION_PAUSE = "reader.PAUSE"
    const val ACTION_TOGGLE = "reader.TOGGLE"
    const val ACTION_NEXT = "reader.NEXT"
    const val ACTION_PREV = "reader.PREV"
    const val ACTION_CHAPTER = "reader.CHAPTER"
    const val ACTION_RATE = "reader.RATE"
    const val ACTION_TIMER = "reader.TIMER"
    const val ACTION_VOICE = "reader.VOICE"
    const val ACTION_STOP = "reader.STOP"
    const val ACTION_REFIX = "reader.REFIX"

    /** The person asked for the good voice again, so the wait the app set for itself is dropped. */
    const val ACTION_RETRY_VOICE = "reader.RETRY_VOICE"
    const val ACTION_MODEL_REFRESH = "reader.MODEL_REFRESH"

    fun send(ctx: Context, action: String, build: Intent.() -> Unit = {}) {
        val i = Intent(ctx, ReadingService::class.java).setAction(action).apply(build)
        ContextCompat.startForegroundService(ctx, i)
    }

    /**
     * [reload] re-reads a book the player already has open. Needed when its text changed under it, as the
     * tashkeel switch does: without it the service answers "already open" and keeps reading the old text.
     */
    fun open(ctx: Context, docId: String, play: Boolean = true, reload: Boolean = false) =
        send(ctx, ACTION_OPEN) { putExtra("id", docId); putExtra("play", play); putExtra("reload", reload) }
}
