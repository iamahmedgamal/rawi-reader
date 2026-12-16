package com.rawi.reader

import com.rawi.reader.data.model.Language
import com.rawi.reader.data.model.Mood
import com.rawi.reader.data.model.Sentence
import com.rawi.reader.data.model.VOICE_PROFILES
import com.rawi.reader.playback.PlaybackState
import com.rawi.reader.tts.CachePolicy
import com.rawi.reader.tts.EdgeTts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two things a listener notices immediately: a cache that grows until the phone
 * is full, and a speed or voice change that throws them back to the start of the
 * page. Both are pure decisions and both are pinned here.
 */
class CacheAndSwitchTest {

    private val mb = 1024L * 1024L

    private fun entry(name: String, sizeMb: Long, at: Long) =
        CachePolicy.Entry(name, sizeMb * mb, at)

    @Test
    fun cacheUnderTheCapEvictsNothing() {
        val entries = listOf(entry("a", 100, 1), entry("b", 100, 2))
        assertTrue(CachePolicy.planEviction(entries).isEmpty())
        // Exactly at the cap is still fine: the budget is a ceiling, not a target.
        val full = listOf(entry("a", 256, 1), entry("b", 256, 2))
        assertTrue(CachePolicy.planEviction(full, capBytes = 512 * mb).isEmpty())
    }

    @Test
    fun cacheOverTheCapDropsOldestFirst() {
        val entries = listOf(
            entry("oldest", 300, 1_000),
            entry("middle", 300, 2_000),
            entry("newest", 300, 3_000),
        )
        val plan = CachePolicy.planEviction(entries, capBytes = 512 * mb)
        assertEquals(listOf("oldest", "middle"), plan)
    }

    @Test
    fun theSentenceAboutToPlayIsNeverEvicted() {
        val entries = listOf(
            entry("oldest", 300, 1_000),
            entry("playing", 300, 2_000),
            entry("newest", 300, 3_000),
        )
        val plan = CachePolicy.planEviction(entries, capBytes = 512 * mb, protectedNames = setOf("playing"))
        assertEquals(listOf("oldest", "newest"), plan)
    }

    @Test
    fun aProtectedSentenceKeepsTheCacheAboveTheCapRatherThanBeingDeleted() {
        val entries = listOf(entry("playing", 900, 1_000))
        assertTrue(CachePolicy.planEviction(entries, capBytes = 512 * mb, protectedNames = setOf("playing")).isEmpty())
    }

    @Test
    fun theDefaultBudgetIsHalfAGigabyte() {
        assertEquals(512L * 1024 * 1024, CachePolicy.MAX_CACHE_BYTES)
    }

    @Test
    fun changingSpeedOrVoiceMidReadingKeepsTheSamePosition() {
        val state = PlaybackState(
            bookId = 7, isPlaying = true, currentSentence = 42, currentCharOffset = 118,
            totalSentences = 900, rate = 1f, mood = Mood.CALM,
            voiceProfile = VOICE_PROFILES.first(),
        )
        val faster = state.withReadingSettings(rate = 1.5f)
        assertEquals(42, faster.currentSentence)
        assertEquals(118, faster.currentCharOffset)
        assertEquals(1.5f, faster.rate, 0.0001f)

        val otherVoice = state.withReadingSettings(profile = VOICE_PROFILES.first { it.id == "hamed" })
        assertEquals(42, otherVoice.currentSentence)
        assertEquals(118, otherVoice.currentCharOffset)
        assertEquals("hamed", otherVoice.voiceProfile.id)

        val scary = state.withReadingSettings(mood = Mood.HORROR)
        assertEquals(42, scary.currentSentence)
        assertEquals(Mood.HORROR, scary.mood)
    }

    @Test
    fun aSpeedOrVoiceChangeCannotReplayAudioMadeForTheOldSetting() {
        val text = "أهلاً بيك في راوي."
        val sentence = Sentence(0, 0, 0, text, Language.ARABIC)
        val shakir = VOICE_PROFILES.first { it.id == "shakir" }
        val hamed = VOICE_PROFILES.first { it.id == "hamed" }
        val atOne = EdgeTts.cacheKey(text, shakir, sentence, Mood.CALM, 1f)
        val atOneAndHalf = EdgeTts.cacheKey(text, shakir, sentence, Mood.CALM, 1.5f)
        val asHamed = EdgeTts.cacheKey(text, hamed, sentence, Mood.CALM, 1f)
        val asHorror = EdgeTts.cacheKey(text, shakir, sentence, Mood.HORROR, 1f)
        assertNotEquals(atOne, atOneAndHalf)
        assertNotEquals(atOne, asHamed)
        assertNotEquals(atOne, asHorror)
        // Same settings, same sentence: one file, generated once.
        assertEquals(atOne, EdgeTts.cacheKey(text, shakir, sentence, Mood.CALM, 1f))
    }
}
