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
        val moved = when {
            to == p -> Moved.NO
            to.chapter != p.chapter -> Moved.CHAPTER
            else -> Moved.SENTENCE
        }
        return ClampResult(to, moved, p)
    }

    fun clamp(p: Progress, chapterCount: Int, sentenceCount: (Int) -> Int): Progress {
        if (chapterCount <= 0) return Progress(0, 0)
        val c = p.chapter.coerceIn(0, chapterCount - 1)
        val n = sentenceCount(c)
        val s = if (c != p.chapter) 0 else p.sentence.coerceIn(0, (n - 1).coerceAtLeast(0))
        return Progress(c, s)
    }
}
