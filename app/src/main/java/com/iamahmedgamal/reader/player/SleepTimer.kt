package com.iamahmedgamal.reader.player

/**
 * The sleep timer as plain state, so it can be tested without a phone: either "stop in N minutes" or
 * "stop when this chapter ends". The service owns one, asks it on every sentence start, and shows
 * [remainingMs] in the UI. The clock is passed in, never read here.
 */
class SleepTimer {
    private var endsAt = 0L
    private var chapter = -1

    val active: Boolean get() = endsAt > 0L || chapter >= 0
    val endOfChapter: Boolean get() = chapter >= 0

    /** Minutes <= 0 turns the timer off. Replaces any earlier mode. */
    fun setMinutes(minutes: Int, now: Long) {
        chapter = -1
        endsAt = if (minutes > 0) now + minutes * 60_000L else 0L
    }

    /** Stop once reading moves past [currentChapter]. */
    fun setEndOfChapter(currentChapter: Int) {
        endsAt = 0L
        chapter = currentChapter.coerceAtLeast(0)
    }

    fun cancel() { endsAt = 0L; chapter = -1 }

    /**
     * Put back a timer whose deadline was saved before the process died. The deadline is wall-clock time,
     * not a duration, so the remaining minutes are however many are left, not however many he chose.
     */
    fun restoreDeadline(endsAt: Long) { chapter = -1; this.endsAt = endsAt.coerceAtLeast(0L) }

    /** Time left on a minutes timer; 0 for off or end-of-chapter. */
    fun remainingMs(now: Long): Long = if (endsAt > 0L) (endsAt - now).coerceAtLeast(0L) else 0L

    /**
     * The deadline the screen shows: -1 while the timer is end-of-chapter (there is no clock time to show),
     * 0 when there is no timer, and the wall-clock moment otherwise. Kept here so the state the reader
     * screen reads is arithmetic with a test, not a one-line expression inside the service.
     */
    fun deadlineFor(endOfChapter: Boolean, remainingMs: Long, now: Long): Long = when {
        endOfChapter -> -1L
        remainingMs <= 0L -> 0L
        else -> now + remainingMs
    }

    /** True when a minutes timer has run out. Clears itself, so it fires once. */
    fun expired(now: Long): Boolean {
        if (endsAt > 0L && now >= endsAt) { endsAt = 0L; return true }
        return false
    }

    /** Call when a sentence is about to start. True means stop instead of reading it. Fires once. */
    fun shouldStopBefore(sentenceChapter: Int, now: Long): Boolean {
        if (expired(now)) return true
        if (chapter >= 0 && sentenceChapter > chapter) { chapter = -1; return true }
        return false
    }
}
