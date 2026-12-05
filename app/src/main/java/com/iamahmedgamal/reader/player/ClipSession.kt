package com.iamahmedgamal.reader.player

/**
 * One sentence's audio: play the cached clip when it is on disk, otherwise hand the sentence to the
 * system voice. Word positions come from the clip's own timings, so the page view can follow the word
 * actually being spoken instead of the whole sentence.
 *
 * Every collaborator is injected (player, speaker, timings loader), so the whole sequence is unit
 * tested with fakes. The service supplies MediaPlayer and the speech adapter; the tests supply objects that
 * report whatever position they are told to, including failure.
 */
class ClipSession(
    private val speaker: Speaker,
    private val player: ClipPlayer,
    private val loadTimings: (String) -> List<WordTimings.Word>?,
    private val onWord: (Int) -> Unit = {},
    private val onFinished: () -> Unit = {},
) {
    interface Speaker {
        /** Hands the sentence to the system voice. False when the engine refuses it. */
        fun speak(text: String): Boolean
        fun stop()
    }

    interface ClipPlayer {
        /** Starts a clip; false when it cannot be played (missing, unreadable, wrong codec). */
        fun play(path: String): Boolean
        fun stop()
        fun positionMs(): Int
    }

    private var timings: List<WordTimings.Word>? = null
    private var lastWord = -1
    private var active = false
    private var finished = false

    /** True while a cached clip is playing rather than the system voice. */
    val usingClip: Boolean get() = active

    /** Word of the sentence the clip is on, -1 when unknown. */
    val wordIndex: Int get() = lastWord

    /**
     * Starts [text] for one sentence. [clip] is the cached audio when there is one. Returns true when
     * the clip took over, false when the system voice is speaking instead.
     */
    fun start(text: String, clip: CachedAudio.Clip?): Boolean {
        reset()
        if (clip != null && player.play(clip.path)) {
            active = true
            timings = loadTimings(clip.timingsPath)
            return true
        }
        active = false
        timings = null
        speaker.speak(text)
        return false
    }

    /** Called on a timer while a clip plays; reports the word the clip has reached. */
    fun tick(): Int {
        if (!active || finished) return lastWord
        val t = timings ?: return lastWord
        val w = WordHighlight.indexAtMs(t, player.positionMs())
        if (w != lastWord) {
            lastWord = w
            onWord(w)
        }
        return lastWord
    }

    /** The clip reached its end. Reported exactly once, whatever the player does afterwards. */
    fun clipDone() {
        if (!active || finished) return
        finished = true
        active = false
        onFinished()
    }

    /** Stops playback without reporting a finish. */
    fun stop() {
        reset()
        player.stop()
        speaker.stop()
    }

    private fun reset() {
        active = false
        finished = false
        timings = null
        lastWord = -1
    }
}
