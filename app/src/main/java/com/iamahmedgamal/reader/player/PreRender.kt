package com.iamahmedgamal.reader.player

/**
 * Rendering a book's audio ahead of the reader, while the network is up.
 *
 * The point of it: a book that has been opened once should read on the metro in the voice the reader
 * chose, instead of falling back to the bundled voice. That makes the pass a background job over a
 * whole book, which is a different animal from the three-paragraph prefetch the player does today: it
 * has to stop when the service says stop, remember where it stopped, and never fill the phone.
 *
 * Pure on purpose: the cache presence check, the render and the byte count are injected, so the cursor,
 * the budget and the stop rules are tested without a phone, a network or a file system.
 *
 * Measured on 2026-12-13 with the app's own renderer (24 kHz mono, 48 kbps): one paragraph averages
 * 50 KB and 8.3 seconds of audio, which is 21.6 MB per hour of listening and about 106 MB for a
 * 300-page book. Rendering runs about nine times faster than real time when the service is healthy
 * (40 consecutive paragraphs in 43 seconds), so a whole book is a background half hour, not a minute.
 */
object PreRender {

    /** One paragraph's share of the cache, used to stop before the budget is spent rather than after. */
    const val AVG_PARAGRAPH_BYTES = 55_000L

    /** Paragraphs per pass. A chunk this size keeps a pass interruptible and gives the UI something to show. */
    const val CHUNK = 40

    enum class Stop { DONE, BUDGET, FLOOR, REFUSED, EMPTY, CHUNK_END }

    /**
     * How much free space the pass must leave untouched on the device. A reader that quietly eats the
     * last gigabyte someone needed for photos is a reader that gets uninstalled, so the pass stops while
     * there is still room to take a picture, not when Android refuses to write.
     */
    const val MIN_FREE_BYTES = 500L * 1024 * 1024

    /**
     * What a pass did, and where the next one starts.
     *
     * [cursor] is the first paragraph still missing audio, so a pass that stopped on a refusal retries
     * that same paragraph next time instead of skipping it. [rendered] counts only paragraphs that were
     * stored this pass; paragraphs that were already on disk are [skipped] and cost nothing.
     */
    data class Result(
        val cursor: Int,
        val rendered: Int,
        val skipped: Int,
        val stop: Stop,
        val bytesAdded: Long,
    )


    /**
     * What to render for a reader who is at [chapter]: that chapter and the one after it, and nothing
     * else. Rendering a whole book at import spends the same megabytes the reader would spend streaming
     * it later, on chapters they may never reach; a library of books nobody opens would spend it all for
     * nothing. Two chapters is roughly twenty minutes of listening, which covers a commute and a night.
     *
     * [starts] is the first paragraph index of each chapter, in reading order.
     */
    fun window(chapter: Int, starts: List<Int>, total: Int, ahead: Int = 1): IntRange {
        if (starts.isEmpty() || total <= 0) return IntRange.EMPTY
        val c = chapter.coerceIn(0, starts.size - 1)
        val from = starts[c].coerceIn(0, total)
        val lastWanted = minOf(c + ahead, starts.size - 1)
        val to = if (lastWanted + 1 < starts.size) starts[lastWanted + 1].coerceIn(0, total) else total
        return if (to <= from) IntRange.EMPTY else from until to
    }

    /**
     * Renders from [from] forward up to [until], at most [maxParagraphs], stopping at the first refusal or when the
     * next paragraph would take the cache past [budgetBytes].
     *
     * [render] returns true when the audio is on disk. It is asked for one paragraph at a time so a
     * refusal costs exactly one request, and it is never asked for a paragraph [present] already has.
     */
    fun run(
        total: Int,
        from: Int,
        until: Int = total,
        present: (Int) -> Boolean,
        render: (Int) -> Boolean,
        bytesUsed: () -> Long,
        budgetBytes: Long,
        maxParagraphs: Int = CHUNK,
        avgParagraphBytes: Long = AVG_PARAGRAPH_BYTES,
        freeSpaceBytes: () -> Long = { Long.MAX_VALUE },
        minFreeBytes: Long = MIN_FREE_BYTES,
    ): Result {
        if (total <= 0) return Result(0, 0, 0, Stop.EMPTY, 0)
        val end = until.coerceIn(0, total)
        var i = from.coerceIn(0, end)
        var rendered = 0
        var skipped = 0
        var added = 0L
        while (i < end) {
            if (present(i)) { skipped++; i++; continue }
            if (bytesUsed() + avgParagraphBytes > budgetBytes) return Result(i, rendered, skipped, Stop.BUDGET, added)
            // storage floor first: a full phone breaks everything, a missing paragraph costs one stream
            if (freeSpaceBytes() - avgParagraphBytes < minFreeBytes) return Result(i, rendered, skipped, Stop.FLOOR, added)
            if (rendered >= maxParagraphs) return Result(i, rendered, skipped, Stop.CHUNK_END, added)
            val before = bytesUsed()
            if (!render(i)) return Result(i, rendered, skipped, Stop.REFUSED, added)
            added += (bytesUsed() - before).coerceAtLeast(0)
            rendered++
            i++
        }
        return Result(i, rendered, skipped, Stop.DONE, added)
    }
}
