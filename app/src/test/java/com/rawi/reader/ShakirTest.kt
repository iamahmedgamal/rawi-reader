package com.rawi.reader

import com.rawi.reader.data.model.DEFAULT_VOICE_PROFILE_ID
import com.rawi.reader.data.model.EngineType
import com.rawi.reader.data.model.Language
import com.rawi.reader.data.model.Mood
import com.rawi.reader.data.model.Sentence
import com.rawi.reader.data.model.READING_SPEEDS
import com.rawi.reader.data.model.VOICE_PROFILES
import com.rawi.reader.data.model.VoiceCategory
import com.rawi.reader.data.model.defaultVoiceProfile
import com.rawi.reader.tts.CachePolicy
import com.rawi.reader.tts.EdgeTts
import com.rawi.reader.tts.VoiceManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Shakir-default + offline behaviour, on the JVM (no phone, no network).
 * These prove the DECISIONS (default voice, no flat fallback, offline
 * message, SSML/cache correctness). They do NOT prove Microsoft's
 * service accepts this client — that needs a real phone online.
 */
class ShakirTest {

    private fun sentence(text: String, lang: Language = Language.ARABIC) =
        Sentence(0, 0, 0, text, lang)

    @Test
    fun defaultVoice_isShakirEgyptianNeural() {
        assertEquals("shakir", DEFAULT_VOICE_PROFILE_ID)
        val profile = defaultVoiceProfile()
        assertEquals("شاكر", profile.arabicName)
        assertEquals("ar-EG-ShakirNeural", profile.edgeVoiceId)
        assertEquals(profile, VOICE_PROFILES.first())
    }

    @Test
    fun defaultEngine_isShakir_andNeedsInternet() {
        assertEquals(EngineType.SHAKIR, VoiceManager.ENGINE_PRIORITY.first())
        assertTrue(EngineType.SHAKIR.needsInternet())
        assertFalse(EngineType.PIPER.needsInternet())
        assertFalse(EngineType.SYSTEM.needsInternet())
    }

    @Test
    fun offline_saysNeedsNet_neverFlatFallback() {
        assertTrue(EdgeTts.OFFLINE_MESSAGE.contains("محتاج نت"))
        assertTrue(EdgeTts.OFFLINE_MESSAGE.contains("أوفلاين"))
        assertTrue(VoiceManager.isNeedsInternetError(EdgeTts.OFFLINE_MESSAGE))
        // The core rule: no engine error auto-switches to another voice.
        for (engine in EngineType.values()) {
            assertFalse(
                "auto-fallback must stay off for $engine",
                VoiceManager.shouldAutoFallback(engine)
            )
        }
    }

    @Test
    fun shakir_englishUsesAnEnglishVoice_ofTheSameGender() {
        assertTrue(EdgeTts.keepsNarratorGenderAcrossLanguages(defaultVoiceProfile()))
        assertEquals(
            "en-US-AndrewNeural",
            EdgeTts.voiceFor(defaultVoiceProfile(), sentence("hello", Language.ENGLISH))
        )
        assertEquals(
            "ar-EG-ShakirNeural",
            EdgeTts.voiceFor(defaultVoiceProfile(), sentence("أهلاً", Language.ARABIC))
        )
    }

    @Test
    fun pitchIsSentInHertz_neverAsAPercent() {
        for (profile in VOICE_PROFILES) {
            for (mood in Mood.values()) {
                val hz = EdgeTts.pitchHz(profile, mood)
                assertTrue("${profile.id}/$mood -> $hz", Regex("^[+-]\\d+Hz$").matches(hz))
            }
        }
        // A mood that lifts the pitch still has to go out in hertz, never as a percentage.
        val shakir = VOICE_PROFILES.first { it.id == "shakir" }
        val lifted = EdgeTts.pitchHz(shakir, Mood.EXCITED)
        assertNotEquals("+0Hz", lifted)
        val ssml = EdgeTts.buildSsml("مرحبا", shakir, sentence("مرحبا"), Mood.EXCITED, 1f)
        assertTrue(ssml.contains("pitch='$lifted'"))
        assertFalse(ssml.contains("pitch='+11%'"))
    }

    @Test
    fun ssml_escapesXml_andCarriesVoiceAndProsody() {
        val ssml = EdgeTts.buildSsml(
            "قال <أهلاً> & \"سلام\"",
            defaultVoiceProfile(),
            sentence("قال أهلاً"),
            Mood.CALM,
            1f
        )
        assertTrue(ssml.contains("ar-EG-ShakirNeural"))
        assertTrue(ssml.contains("xml:lang='ar-EG'"))
        assertTrue(ssml.contains("&lt;أهلاً&gt;"))
        assertTrue(ssml.contains("&amp;"))
        assertFalse(ssml.contains("<أهلاً>"))
        // Shakir runs at 0.92 of the chosen speed, so the default speed sends -8%.
        assertTrue(ssml.contains("rate='-8%'"))
    }

    @Test
    fun prosody_rateScalesWithUserSpeed() {
        val profile = defaultVoiceProfile()
        assertEquals("-8%", EdgeTts.ratePercent(1f, profile, Mood.CALM))
        assertEquals("+84%", EdgeTts.ratePercent(2f, profile, Mood.CALM))
        // 0.5 x 0.92 falls under the service floor of 0.5, so it clamps there.
        assertEquals("-50%", EdgeTts.ratePercent(0.5f, profile, Mood.CALM))
    }

    @Test
    fun cacheKey_stableForSameSentence_changesWithRateOrText() {
        val profile = defaultVoiceProfile()
        val s = sentence("أهلاً بيك في راوي.")
        val a = EdgeTts.cacheKey("أهلاً بيك في راوي.", profile, s, Mood.CALM, 1f)
        val b = EdgeTts.cacheKey("أهلاً بيك في راوي.", profile, s, Mood.CALM, 1f)
        val faster = EdgeTts.cacheKey("أهلاً بيك في راوي.", profile, s, Mood.CALM, 1.5f)
        val other = EdgeTts.cacheKey("جملة تانية خالص.", profile, s, Mood.CALM, 1f)
        assertEquals(a, b)
        assertNotEquals(a, faster)
        assertNotEquals(a, other)
        assertEquals(64, a.length) // sha-256 hex
    }

    @Test
    fun secMsGec_isV2Token_andStableWithinFiveMinutes() {
        val t = 1_700_000_100L
        val token = EdgeTts.secMsGec(t)
        assertEquals(81, token.length) // 16 hex + "-" + 64 hex
        assertEquals('-', token[16])
        assertTrue(token.replace("-", "").all { it in '0'..'9' || it in 'A'..'F' })
        assertEquals(token, EdgeTts.secMsGec(t + 60)) // same 5-min window
        assertNotEquals(token, EdgeTts.secMsGec(t + 3600))
        val url = EdgeTts.wssUrl("abc123", t)
        assertTrue(url.startsWith("wss://speech.platform.bing.com/"))
        assertTrue(url.contains("ConnectionId=abc123"))
        assertTrue(url.contains("Sec-MS-GEC=$token"))
        assertTrue(url.contains("Sec-MS-GEC-Version=2-143.0.3650.75"))
    }

    @Test
    fun wordBoundaries_parseAndMapToCharOffsets() {
        val json = """
            {"Metadata":[
              {"Type":"WordBoundary","Data":{"Offset":1000000,"Duration":2000000,
               "text":{"Text":"أهلاً","Length":5,"BoundaryType":"WordBoundary"}}},
              {"Type":"WordBoundary","Data":{"Offset":3000000,"Duration":2000000,
               "text":{"Text":"بيك","Length":3,"BoundaryType":"WordBoundary"}}}
            ]}
        """.trimIndent()
        val boundaries = EdgeTts.parseWordBoundaries(json)
        assertEquals(2, boundaries.size)
        assertEquals("أهلاً", boundaries[0].word)
        val offsets = EdgeTts.boundaryCharOffsets(boundaries, "أهلاً بيك في راوي.")
        assertEquals(listOf(100L to 0, 300L to 6), offsets)
        assertTrue(EdgeTts.parseWordBoundaries("not json").isEmpty())
        assertTrue(EdgeTts.parseWordBoundaries("").isEmpty())
    }

    @Test
    fun everyProfileIsARealVoice_notAPitchShiftedReskin() {
        // The pitch-shifted categories (old man, calm, man, young man, boy, girl) were the device
        // voice with a multiplier, which is the robotic sound the reader rejected. A profile must
        // be a voice of its own: three neural voices, three distinct ids, no duplicates.
        assertEquals(3, VOICE_PROFILES.size)
        assertEquals(3, VOICE_PROFILES.map { it.edgeVoiceId }.toSet().size)
        for (profile in VOICE_PROFILES) {
            assertTrue("${profile.id} must name a neural voice", profile.edgeVoiceId.isNotBlank())
            assertEquals("${profile.id} must not shift a real voice's pitch", 1.0f, profile.pitch)
        }
        assertEquals(setOf("shakir", "salma", "hamed"), VOICE_PROFILES.map { it.id }.toSet())
    }

    @Test
    fun aStoredProfileThatNoLongerExistsFallsBackToTheDefault() {
        // A phone that stored "boy" before the flat profiles were removed must still read.
        val stored = "boy"
        val resolved = VOICE_PROFILES.firstOrNull { it.id == stored } ?: defaultVoiceProfile()
        assertEquals("shakir", resolved.id)
    }

    @Test
    fun wordBoundaries_unicodeEscapedArabic_stillMaps() {
        // Service may send Arabic words as \uXXXX escapes.
        val json = "{\"Metadata\":[{\"Type\":\"WordBoundary\"," +
            "\"Data\":{\"Offset\":1000000,\"Duration\":2000000," +
            "\"text\":{\"Text\":\"\\u0623\\u0647\\u0644\\u0627\\u064b\"," +
            "\"Length\":5,\"BoundaryType\":\"WordBoundary\"}}}]}"
        val boundaries = EdgeTts.parseWordBoundaries(json)
        assertEquals(1, boundaries.size)
        assertEquals("أهلاً", boundaries[0].word)
        assertEquals(listOf(100L to 0),
            EdgeTts.boundaryCharOffsets(boundaries, "أهلاً بيك."))
    }

    @Test
    fun adultWomanVoice_exists_andManDiffersFromShakir() {
        val salma = VOICE_PROFILES.first { it.id == "salma" }
        assertEquals(VoiceCategory.WOMAN, salma.category)
        assertEquals("ar-EG-SalmaNeural", salma.edgeVoiceId)
        assertEquals(1.0f, salma.pitch)
        val hamed = VOICE_PROFILES.first { it.id == "hamed" }
        assertEquals("ar-SA-HamedNeural", hamed.edgeVoiceId)
        assertNotEquals(salma.edgeVoiceId, hamed.edgeVoiceId)
    }

    @Test
    fun allCacheKeys_coversEveryProfileMoodSpeed() {
        val s = sentence("جملة للاختبار.")
        val keys = EdgeTts.allCacheKeys(s.text, s)
        for (profile in VOICE_PROFILES) {
            for (mood in Mood.values()) {
                for (rate in READING_SPEEDS) {
                    assertTrue(
                        EdgeTts.cacheKey(s.text, profile, s, mood, rate) in keys
                    )
                }
            }
        }
        // A different sentence shares no keys with this one.
        val other = sentence("جملة تانية خالص.")
        assertTrue(EdgeTts.allCacheKeys(other.text, other).intersect(keys).isEmpty())
    }

    @Test
    fun cacheEviction_oldestFirst_respectsCapAndProtection() {
        val mb = 1024L * 1024
        val entries = listOf(
            CachePolicy.Entry("a.mp3", 300 * mb, 1_000),
            CachePolicy.Entry("b.mp3", 300 * mb, 2_000),
            CachePolicy.Entry("c.mp3", 300 * mb, 3_000)
        )
        // 900MB over a 512MB cap: evict oldest two, keep newest.
        assertEquals(
            listOf("a.mp3", "b.mp3"),
            CachePolicy.planEviction(entries)
        )
        // Protected oldest survives; the next oldest goes instead.
        assertEquals(
            listOf("b.mp3", "c.mp3"),
            CachePolicy.planEviction(entries, protectedNames = setOf("a.mp3"))
        )
        // Under the cap: nothing evicted.
        assertTrue(CachePolicy.planEviction(entries.take(1)).isEmpty())
        assertEquals(512L * 1024 * 1024, CachePolicy.MAX_CACHE_BYTES)
    }
}
