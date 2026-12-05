package com.iamahmedgamal.reader.player

/**
 * The engine answers every utterance with onStart and onDone, and either one can simply never arrive: a
 * voice that is still loading answers nothing, and a lost done leaves the reading silent while the screen
 * still says it is playing. Both callbacks are now watched. An utterance that is never heard is issued once
 * more, and a second silence skips it, so one stuck sentence cannot freeze a whole book.
 *
 * The deadlines are here, as plain functions, because "how long is too long" is a decision worth testing
 * rather than a magic number buried in the service.
 */
object UtteranceWatch {
    /** What to do about an utterance that produced neither a start nor a done in time. */
    enum class Action { REISSUE, ADVANCE }

    /**
     * How long to wait for onStart. Generous on purpose: a voice loading for the first time can take a
     * couple of seconds, and a deadline that is too tight re-reads a sentence he already heard.
     */
    fun startTimeoutMs(chars: Int, rate: Float): Long {
        val r = if (rate.isFinite() && rate > 0f) rate.coerceIn(0.5f, 2.5f) else 1f
        val ms = 4_000L + (chars.coerceIn(0, 400).toLong() * 120L / r).toLong()
        return ms.coerceIn(4_000L, 30_000L)
    }

    /** How long a sentence that did start may run before its done is assumed lost. */
    fun doneTimeoutMs(chars: Int, rate: Float): Long = (startTimeoutMs(chars, rate) * 3).coerceAtMost(90_000L)

    /** A silent utterance gets one more try, then the chain moves on without it. */
    fun silent(reissued: Boolean): Action = if (reissued) Action.ADVANCE else Action.REISSUE
}
