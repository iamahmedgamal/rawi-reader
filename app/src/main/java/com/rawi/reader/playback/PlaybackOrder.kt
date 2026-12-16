package com.rawi.reader.playback

/**
 * Which sentence comes next. Pulled out of the controller because the rule is the thing a listener
 * feels: a sentence that could not be generated must not stop the book, and must not be skipped for
 * good either. The book plays on, and the missed sentence is played at the end of the pass.
 */
object PlaybackOrder {

    /**
     * @param current index just finished or just failed
     * @param size number of sentences in the book
     * @param pending indices that still have no audio
     * @return the index to play next, or null when the pass is over
     */
    fun next(current: Int, size: Int, pending: Set<Int>): Int? {
        val forward = current + 1
        if (forward < size) return forward
        // End of the book: go back for anything that was missed, oldest first.
        return pending.filter { it != current && it in 0 until size }.minOrNull()
    }
}
