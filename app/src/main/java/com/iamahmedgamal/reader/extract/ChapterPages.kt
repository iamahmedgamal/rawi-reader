package com.iamahmedgamal.reader.extract

/**
 * Which PDF pages a chapter covers, for the page view of a scanned book. Scanned imports are read in
 * fixed blocks of [PAGES_PER_CHAPTER] pages, so the mapping is exact; a text-layer book has no
 * such blocks and returns null, which the reader treats as "no page view for this book".
 */
object ChapterPages {

    /** Scanned imports are read in fixed page blocks; this is the block size. */
    const val PAGES_PER_CHAPTER = 8

    /** 1-based page range for [chapter], or null when the book has no fixed page blocks. */
    fun range(chapter: Int, pageCount: Int, scanned: Boolean, perChapter: Int = PAGES_PER_CHAPTER): IntRange? {
        if (!scanned || pageCount <= 0 || chapter < 0) return null
        val first = chapter * perChapter + 1
        if (first > pageCount) return null
        val last = minOf(first + perChapter - 1, pageCount)
        return first..last
    }

    /** The chapter a page belongs to, 0-based; -1 when the page is out of range. */
    fun chapterOf(page: Int, pageCount: Int, scanned: Boolean, perChapter: Int = PAGES_PER_CHAPTER): Int {
        if (!scanned || pageCount <= 0 || page < 1 || page > pageCount) return -1
        return (page - 1) / perChapter
    }

    /**
     * The page a sentence sits on when chapters are not fixed blocks: [starts] holds the first page of
     * every chapter (1-based, 0 where unknown). The sentence's progress through its chapter picks the page
     * inside [start, nextStart-1]. Returns null when the chapter's own start is unknown, which the reader
     * shows as "no page for this sentence" instead of a wrong page.
     */
    fun pageFromStarts(starts: List<Int>, chapter: Int, sentenceIndex: Int, sentenceCount: Int, pageCount: Int): Int? {
        if (chapter < 0 || chapter >= starts.size) return null
        val start = starts[chapter]
        if (start <= 0 || pageCount <= 0) return null
        val next = starts.drop(chapter + 1).firstOrNull { it > start } ?: (pageCount + 1)
        val last = (next - 1).coerceAtMost(pageCount)
        if (last < start) return null
        val span = last - start + 1
        if (sentenceCount <= 0) return start
        val frac = sentenceIndex.toFloat() / sentenceCount
        val offset = (frac * span).toInt().coerceIn(0, span - 1)
        return (start + offset).coerceIn(start, last)
    }

    /** The page a sentence most likely sits on inside a chapter: proportional to progress in it. */
    fun pageInChapter(chapter: Int, sentenceIndex: Int, sentenceCount: Int, pageCount: Int, perChapter: Int = PAGES_PER_CHAPTER): Int? {
        val r = range(chapter, pageCount, true, perChapter) ?: return null
        if (sentenceCount <= 0) return r.first
        val frac = (sentenceIndex + 1f) / sentenceCount
        val offset = (frac * perChapter).toInt().coerceIn(0, perChapter - 1)
        return (r.first + offset).coerceIn(r.first, r.last)
    }
}
