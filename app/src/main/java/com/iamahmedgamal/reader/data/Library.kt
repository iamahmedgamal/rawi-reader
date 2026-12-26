package com.iamahmedgamal.reader.data

/** Pure library rules: ordering, "continue reading", folders and safe resume positions. */
object Library {

    /** Most recently opened first; never-opened books fall back to import time. */
    fun order(metas: List<DocMeta>, openedAt: (String) -> Long): List<DocMeta> =
        metas.sortedWith(compareByDescending<DocMeta> { maxOf(openedAt(it.id), 0L).takeIf { t -> t > 0 } ?: it.createdAt }
            .thenBy { it.id })

    /** The book to offer on the home screen: the last one opened, if it still exists. */
    fun continueReading(metas: List<DocMeta>, lastId: String?): DocMeta? = metas.firstOrNull { it.id == lastId }

    /** What the one button on a book should do, which is a rule and not a colour: tested, not guessed. */
    enum class Action { CONTINUE, START, START_OVER }

    fun action(finished: Boolean, started: Boolean): Action = when {
        finished -> Action.START_OVER
        started -> Action.CONTINUE
        else -> Action.START
    }

    /**
     * Which books get a cover rendered this launch.
     *
     * Only books with a scan and no cover, never one that already failed: a scan that cannot be rendered
     * would otherwise be retried on every launch for ever, four attempts at a time, and the shelf would
     * spend that work to arrive at the same drawn cover.
     */
    fun coversToRender(ids: List<String>, hasScan: (String) -> Boolean, hasCover: (String) -> Boolean,
                       failed: (String) -> Boolean, limit: Int): List<String> =
        ids.filter { hasScan(it) && !hasCover(it) && !failed(it) }.take(limit)

    /** How much listening a book needs before its pace is a measurement rather than a guess. */
    const val PACE_FLOOR_MS = 5 * 60 * 1000L

    /**
     * Minutes left in a book, or null when there is no measured pace to say it from.
     *
     * A number is only worth showing when it comes from this book's own listening: words he actually heard
     * against the time they took. Under the floor, or with too few words to divide, the answer is nothing
     * rather than "about 12 minutes", which can be wrong by an hour and reads as knowledge.
     */
    fun minutesLeft(wordsLeft: Int, wordsHeard: Int, listenedMs: Long,
                    floorMs: Long = PACE_FLOOR_MS): Int? {
        if (listenedMs < floorMs || wordsHeard < 40 || wordsLeft <= 0) return null
        val wordsPerMinute = wordsHeard * 60_000.0 / listenedMs
        if (wordsPerMinute <= 0.0) return null
        return (wordsLeft / wordsPerMinute).toInt().coerceAtLeast(1)
    }

    fun cleanFolder(name: String): String = name.trim().replace(Regex("\\s+"), " ").take(40)

    /** Folder name to its books, in [order] order; unfiled books come under "". */
    fun byFolder(metas: List<DocMeta>, folderOf: (String) -> String): Map<String, List<DocMeta>> =
        metas.groupBy { cleanFolder(folderOf(it.id)) }.toSortedMap(compareBy<String> { it.isEmpty() }.thenBy { it })

    /**
     * A saved position can outlive the text it points into (a book re-imported shorter, a chapter
     * re-read by OCR with fewer sentences). Pull it back to a real sentence instead of failing.
     */
    /** Why a saved position had to move, so the screen can say it once instead of moving people silently. */
    enum class Moved { NO, CHAPTER, SENTENCE }

    data class ClampResult(val progress: Progress, val moved: Moved, val from: Progress)

    fun clampWithReason(p: Progress, chapterCount: Int, sentenceCount: (Int) -> Int): ClampResult {
        val to = clamp(p, chapterCount, sentenceCount)
        return ClampResult(to, movement(p, to), p)
    }

    /** Compare the actual final cursor with the original, including an OCR remap before clamping. */
    fun movement(from: Progress, to: Progress, fromPage: Int = 0, toPage: Int = 0): Moved = when {
        to.chapter != from.chapter || (fromPage > 0 && toPage > 0 && fromPage != toPage) -> Moved.CHAPTER
        to == from -> Moved.NO
        else -> Moved.SENTENCE
    }

    /**
     * How far into the sentence a resume may start.
     *
     * The saved character offset belongs to the sentence it was saved in. If the place had to move - a
     * re-imported book, a chapter the OCR replaced - the offset points into words he never heard, and
     * resuming there would skip the beginning of a sentence he is about to hear for the first time. So the
     * offset survives only when nothing moved.
     */
    fun resumeChar(savedChar: Int, moved: Moved): Int =
        if (moved == Moved.NO) savedChar.coerceAtLeast(0) else 0

    fun clamp(p: Progress, chapterCount: Int, sentenceCount: (Int) -> Int): Progress {
        if (chapterCount <= 0) return Progress(0, 0)
        val c = p.chapter.coerceIn(0, chapterCount - 1)
        val n = sentenceCount(c)
        val s = if (c != p.chapter) 0 else p.sentence.coerceIn(0, (n - 1).coerceAtLeast(0))
        return Progress(c, s)
    }
}
