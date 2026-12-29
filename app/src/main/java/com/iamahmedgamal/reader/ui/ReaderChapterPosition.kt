package com.iamahmedgamal.reader.ui

/** Resume cursor within a chapter; seeking is not evidence that a sentence was heard. */
internal class ReaderChapterPosition private constructor(val before: Int, val count: Int) {
    val percent: Int get() = (before.toLong() * 100 / count).toInt()
    val fraction: Float get() = before.toFloat() / count

    companion object {
        fun from(sentenceIndex: Int, sentenceCount: Int, chapterIndex: Int,
                 chapterCount: Int, bookFinished: Boolean): ReaderChapterPosition? {
            if (sentenceCount <= 0) return null
            val completedHere = bookFinished && chapterCount > 0 &&
                chapterIndex == chapterCount - 1 && sentenceIndex >= sentenceCount - 1
            val before = if (completedHere) sentenceCount else sentenceIndex.coerceIn(0, sentenceCount)
            return ReaderChapterPosition(before, sentenceCount)
        }
    }
}
