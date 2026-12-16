package com.rawi.reader

import com.rawi.reader.playback.PlaybackOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A sentence the service refused must not stop the book and must not be lost: the pass moves on and
 * comes back to it at the end. This is the rule a listener feels, so it is pinned here.
 */
class PlaybackOrderTest {

    @Test
    fun theNextSentenceIsSimplyTheNextOne() {
        assertEquals(1, PlaybackOrder.next(0, 10, emptySet()))
        assertEquals(5, PlaybackOrder.next(4, 10, setOf(1)))
    }

    @Test
    fun thePassEndsWhenNothingIsLeft() {
        assertNull(PlaybackOrder.next(9, 10, emptySet()))
    }

    @Test
    fun aMissedSentenceIsPlayedAtTheEndOfThePass() {
        assertEquals(3, PlaybackOrder.next(9, 10, setOf(3, 5)))
    }

    @Test
    fun aSentenceThatIsStillPendingIsNotReplayedAsItsOwnNext() {
        assertEquals(6, PlaybackOrder.next(5, 10, setOf(5)))
        assertNull(PlaybackOrder.next(9, 10, setOf(9)))
    }

    @Test
    fun anEmptyBookHasNoNextSentence() {
        assertNull(PlaybackOrder.next(0, 0, emptySet()))
    }
}
