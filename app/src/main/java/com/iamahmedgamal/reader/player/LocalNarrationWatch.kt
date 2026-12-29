package com.iamahmedgamal.reader.player

/**
 * A bounded local operation, independent of the UI and the native engine. A timed-out native call may
 * still be running; do not queue another request behind it until it actually returns. Newer requests
 * supersede old queued requests, and a stale or late completion must never start audio.
 */
class LocalNarrationWatch {
    private var sequence = 0L
    private var active: Long? = null
    private var timedOut = false

    @Synchronized fun begin(): Long? {
        if (timedOut) return null
        return (++sequence).also { active = it }
    }

    @Synchronized fun shouldStart(ticket: Long): Boolean = active == ticket && !timedOut

    @Synchronized fun timeout(ticket: Long): Boolean {
        if (active != ticket || timedOut) return false
        timedOut = true
        return true
    }

    /** Retire the matching operation and permit retry; return true only for an on-time completion. */
    @Synchronized fun finish(ticket: Long): Boolean {
        if (active != ticket) return false
        val accepted = !timedOut
        active = null
        timedOut = false
        return accepted
    }

    companion object {
        const val LOAD_TIMEOUT_MS = 30_000L
        const val RENDER_TIMEOUT_MS = 45_000L
    }
}
