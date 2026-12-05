package com.iamahmedgamal.reader.player

/**
 * Whether a restart after the system killed the process should start reading again.
 *
 * The document only ever lived in memory, so the service comes back with nothing. The saved document and
 * the saved sentence are enough to put the reading back where it was, and that is the behaviour he asked
 * for: "it stopped on its own" is the complaint, whatever caused it, and a phone that kills a background
 * app mid-book is one of the causes.
 *
 * It resumes only when it was actually reading. A pause, a stop, or a book he never started stays stopped.
 * And it does not fight a phone that kills it over and over: one resume, and if it dies again within a
 * minute it stays stopped, because retrying against an aggressive battery manager only makes it worse.
 */
object Restart {
    const val MIN_GAP_MS = 60_000L

    fun decide(
        wasPlaying: Boolean,
        hasSavedDoc: Boolean,
        lastAutoResumeAt: Long,
        now: Long,
        minGapMs: Long = MIN_GAP_MS,
    ): Boolean {
        if (!wasPlaying || !hasSavedDoc) return false
        if (lastAutoResumeAt <= 0L) return true
        // a clock that went backwards must not look like "long ago": that would resume in a loop
        if (now < lastAutoResumeAt) return false
        return now - lastAutoResumeAt >= minGapMs
    }
}
