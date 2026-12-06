/*
 * Diacritizer - the optional harakat model, as a state machine. No network code lives here.
 * Copyright 2026 Ahmed Gamal. Licensed under the Apache License, Version 2.0.
 *
 * The baseline reads without it: ArabicVowelGuess plus the word list, measured at about 90% of a
 * book's words on held-out prose. This is the last few points, for a reader who wants them, and the
 * rules are the product owner's:
 *   - it lives in settings and nowhere else: no first-launch prompt, no badge, no nag;
 *   - the line states the download size before the tap, and what it buys, and that the app works
 *     without it;
 *   - a failed download leaves the baseline working, says it did not finish, and never retries on
 *     its own;
 *   - a file that arrives but does not verify is a failure, not an install.
 *
 * Pure so every one of those rules is checked on a host (tests/DiacritizerCheck.kt). The download
 * itself is the caller's: this decides, it does not fetch.
 */
package com.iamahmedgamal.reader.player

object Diacritizer {

    /** The CATT encoder-decoder zip, published by its authors, not by us. */
    const val URL = "https://github.com/abjadai/catt/releases/download/v2/ed_model_onnx.zip"

    /** Measured with a HEAD request against that URL on 2026-12-06: 85,926,550 bytes. */
    const val BYTES = 85_926_550L

    /** What the settings line says, because it is what the reader pays in data. */
    const val SIZE_LABEL = "81.9 MB"

    enum class State { ABSENT, DOWNLOADING, INSTALLED, FAILED }

    enum class Reason { NETWORK, INTERRUPTED, BAD_FILE, STORAGE }

    data class Status(
        val state: State = State.ABSENT,
        val done: Long = 0L,
        val total: Long = BYTES,
        val reason: Reason? = null,
    ) {
        val fraction: Float get() = if (total <= 0L) 0f else (done.toFloat() / total).coerceIn(0f, 1f)
    }

    /**
     * A download starts only because the reader tapped the row. Tapping again while one is running,
     * or after it is installed, changes nothing: there is no second copy to fetch.
     */
    fun onTap(status: Status): Status = when (status.state) {
        State.INSTALLED, State.DOWNLOADING -> status
        State.ABSENT, State.FAILED -> Status(State.DOWNLOADING, 0L, BYTES)
    }

    fun onProgress(status: Status, done: Long): Status {
        if (status.state != State.DOWNLOADING) return status
        return status.copy(done = done.coerceIn(0L, status.total))
    }

    /**
     * The file arrived. [verified] means the bytes on disk match the published size and checksum;
     * a file that does not verify is a failure and the model is not installed from it.
     */
    fun onComplete(status: Status, verified: Boolean): Status =
        if (verified) Status(State.INSTALLED, BYTES, BYTES) else onFailure(status, Reason.BAD_FILE)

    /** The download did not finish. The baseline keeps reading; the row says so; nothing retries. */
    fun onFailure(status: Status, reason: Reason): Status = Status(State.FAILED, 0L, BYTES, reason)

    /** Never. A failed download waits for the reader to ask again, on whatever network they choose. */
    fun retriesOnItsOwn(): Boolean = false

    /** The reading path asks this and nothing else: absent or failed both mean the baseline reads. */
    fun modelAvailable(status: Status): Boolean = status.state == State.INSTALLED
}
