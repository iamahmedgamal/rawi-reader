package com.rawi.reader

import com.rawi.reader.data.model.DEFAULT_VOICE_PROFILE_ID
import com.rawi.reader.data.model.Language
import com.rawi.reader.data.model.Sentence
import com.rawi.reader.data.model.VOICE_PROFILES
import com.rawi.reader.data.model.VoiceCategory
import com.rawi.reader.data.model.defaultVoiceProfile
import com.rawi.reader.tts.EdgeTts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The voice decision Muse made after hearing the six samples (2026-12-15), pinned so a later
 * change to the profile list cannot quietly move it:
 *   - Shakir is what a listener hears the first time.
 *   - Salma is the Arabic female alternative.
 *   - English is read by an English voice: Andrew for the male profiles, Ava for the female ones,
 *     never by an Arabic voice.
 */
class VoiceDecisionTest {

    private fun ar(text: String) = Sentence(0, 0, 0, text, Language.ARABIC)
    private fun en(text: String) = Sentence(0, 0, 0, text, Language.ENGLISH)

    @Test
    fun theFirstVoiceAnyoneHearsIsShakir() {
        assertEquals("shakir", DEFAULT_VOICE_PROFILE_ID)
        assertEquals("shakir", defaultVoiceProfile().id)
        assertEquals("ar-EG-ShakirNeural", defaultVoiceProfile().edgeVoiceId)
        // Shakir is first in the list, so a picker that shows the list in order opens on him.
        assertEquals("shakir", VOICE_PROFILES.first().id)
    }

    @Test
    fun salmaIsTheArabicFemaleVoice_andOnlyArabic() {
        val salma = VOICE_PROFILES.first { it.id == "salma" }
        assertEquals(VoiceCategory.WOMAN, salma.category)
        assertEquals("ar-EG-SalmaNeural", EdgeTts.voiceFor(salma, ar("أهلاً")))
        // She never reads English: that job belongs to an English voice.
        assertNotEquals("ar-EG-SalmaNeural", EdgeTts.voiceFor(salma, en("hello")))
        assertEquals("en-US-AvaNeural", EdgeTts.voiceFor(salma, en("hello")))
    }

    @Test
    fun everyArabicProfileReadsArabicInItsOwnVoice() {
        for (profile in VOICE_PROFILES) {
            val voice = EdgeTts.voiceFor(profile, ar("أهلاً بيك"))
            assertEquals(profile.id, profile.edgeVoiceId, voice)
            assertTrue("${profile.id} -> $voice", voice.startsWith("ar-"))
        }
    }

    @Test
    fun hamedIsTheSecondMaleVoice_andShakirStaysTheDefault() {
        val hamed = VOICE_PROFILES.first { it.id == "hamed" }
        assertEquals("ar-SA-HamedNeural", hamed.edgeVoiceId)
        assertEquals("ar-SA-HamedNeural", EdgeTts.voiceFor(hamed, ar("أهلاً")))
        // He is a Gulf voice, so English still goes to Andrew.
        assertEquals("en-US-AndrewNeural", EdgeTts.voiceFor(hamed, en("hello")))
        assertEquals("shakir", defaultVoiceProfile().id)
        // Hamed sits after Shakir in the list, so a picker still opens on Shakir.
        assertTrue(VOICE_PROFILES.indexOf(hamed) > VOICE_PROFILES.indexOf(defaultVoiceProfile()))
    }

    @Test
    fun englishIsReadByAndrewForMaleProfilesAndAvaForFemaleOnes() {
        for (profile in VOICE_PROFILES) {
            val voice = EdgeTts.voiceFor(profile, en("hello there"))
            val expected = when (profile.category) {
                VoiceCategory.WOMAN, VoiceCategory.GIRL -> "en-US-AvaNeural"
                else -> "en-US-AndrewNeural"
            }
            assertEquals("${profile.id} -> $voice", expected, voice)
            assertTrue("${profile.id} read English with an Arabic voice", !voice.startsWith("ar-"))
        }
    }
}
