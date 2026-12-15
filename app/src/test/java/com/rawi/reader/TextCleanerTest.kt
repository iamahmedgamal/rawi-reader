package com.rawi.reader

import com.rawi.reader.data.model.Dialect
import com.rawi.reader.data.model.Language
import com.rawi.reader.data.model.Mood
import com.rawi.reader.data.model.READING_SPEEDS
import com.rawi.reader.data.model.VOICE_PROFILES
import com.rawi.reader.importer.TextCleaner
import com.rawi.reader.tts.MoodMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests on REAL texts (MSA / Egyptian / English).
 * These run on the JVM without a phone: ./gradlew testDebugUnitTest
 */
class TextCleanerTest {

    companion object {
        const val MSA_TEXT = "في صباحٍ هادئ، خرج الكاتبُ من بيته ومشى في " +
            "شوارع المدينة القديمة. كان الهواءُ باردًا، وكانت الشمسُ " +
            "تشرق ببطءٍ فوق المآذن. توقّف عند مكتبةٍ صغيرة، واشترى " +
            "كتابًا عن تاريخ الأندلس."

        const val EGYPTIAN_TEXT = "أنا صحيت بدري النهاردة، ونزلت أتمشى في " +
            "الشارع. الجو كان حلو أوي، والشمس طالعة. قابلت صاحبي محمد، " +
            "قالّي: تعالى نشرب قهوة! قلت له: ماشي، بس بسرعة عشان عندي شغل."

        const val ENGLISH_TEXT = "On a quiet morning, the writer left his house " +
            "and walked through the old city streets. The air was cool, and " +
            "the sun rose slowly above the minarets. He stopped at a small " +
            "bookshop and bought a book about the history of Andalusia."
    }

    @Test
    fun languageDetection_msa_isArabic() {
        assertEquals(Language.ARABIC, TextCleaner.detectLanguage(MSA_TEXT))
    }

    @Test
    fun languageDetection_egyptian_isArabic() {
        assertEquals(Language.ARABIC, TextCleaner.detectLanguage(EGYPTIAN_TEXT))
    }

    @Test
    fun languageDetection_english_isEnglish() {
        assertEquals(Language.ENGLISH, TextCleaner.detectLanguage(ENGLISH_TEXT))
    }

    @Test
    fun dialectDetection_msa() {
        assertEquals(
            Dialect.MSA,
            TextCleaner.detectDialect(MSA_TEXT, Language.ARABIC)
        )
    }

    @Test
    fun dialectDetection_egyptian() {
        assertEquals(
            Dialect.EGYPTIAN,
            TextCleaner.detectDialect(EGYPTIAN_TEXT, Language.ARABIC)
        )
    }

    @Test
    fun dialectDetection_english() {
        assertEquals(
            Dialect.ENGLISH,
            TextCleaner.detectDialect(ENGLISH_TEXT, Language.ENGLISH)
        )
    }

    @Test
    fun sentenceSplitting_msa_threeSentences() {
        val sentences = TextCleaner.process(MSA_TEXT)
        assertEquals(3, sentences.size)
        assertTrue(sentences.all { it.language == Language.ARABIC })
        assertTrue(sentences.all { it.dialect == Dialect.MSA })
        assertEquals(0, sentences[0].globalIndex)
        assertEquals(2, sentences[2].globalIndex)
    }

    @Test
    fun sentenceSplitting_egyptian_fourSentences() {
        val sentences = TextCleaner.process(EGYPTIAN_TEXT)
        assertEquals(4, sentences.size)
        assertTrue(sentences.all { it.dialect == Dialect.EGYPTIAN })
    }

    @Test
    fun sentenceSplitting_english_threeSentences() {
        val sentences = TextCleaner.process(ENGLISH_TEXT)
        assertEquals(3, sentences.size)
        assertTrue(sentences.all { it.language == Language.ENGLISH })
        assertTrue(sentences.all { it.dialect == Dialect.ENGLISH })
    }

    @Test
    fun mixedBook_keepsPerParagraphDialect() {
        val mixed = "$MSA_TEXT\n\n$EGYPTIAN_TEXT\n\n$ENGLISH_TEXT"
        val sentences = TextCleaner.process(mixed)
        assertEquals(3 + 4 + 3, sentences.size)
        assertEquals(Dialect.MSA, sentences[0].dialect)
        assertEquals(Dialect.EGYPTIAN, sentences[3].dialect)
        assertEquals(Dialect.ENGLISH, sentences[7].dialect)
    }

    @Test
    fun pauseNormalization_spacesAroundPunctuation() {
        val out = TextCleaner.normalizePauses("أهلا ، بكم . كيف حالك ؟")
        assertEquals("أهلا، بكم. كيف حالك؟", out)
    }

    @Test
    fun pauseNormalization_collapsesRepeatedMarks() {
        val out = TextCleaner.normalizePauses("مستحيل!!! بجد؟؟")
        assertEquals("مستحيل! بجد؟", out)
    }

    @Test
    fun digitNormalization_arabicIndicToWestern() {
        assertEquals("سنة 2026", TextCleaner.normalizeForSpeech("سنة ٢٠٢٦"))
        assertEquals("12/2/2026", TextCleaner.normalizeForSpeech("١٢/٢/٢٠٢٦"))
    }

    @Test
    fun prepareForSpeech_addsTerminalPause() {
        val out = TextCleaner.prepareForSpeech("مرحبا بالعالم")
        assertTrue(out.endsWith("."))
        assertFalse(TextCleaner.prepareForSpeech("مرحبا بالعالم.").endsWith(". ."))
    }

    @Test
    fun clean_dropsRepeatedHeadersAndPageNumbers() {
        val header = "راوي - الفصل الأول"
        val body = buildString {
            repeat(5) { i ->
                append(header).append("\n")
                append("هذه فقرة رقم $i من الكتاب وفيها كلام كثير للقراءة.")
                append("\n\n")
            }
            append("123\n")
        }
        val cleaned = TextCleaner.clean(body)
        assertFalse(cleaned.contains(header))
        assertFalse(cleaned.contains("\n123\n"))
        assertTrue(cleaned.contains("هذه فقرة رقم 4"))
    }

    @Test
    fun readingSpeeds_exactlySixSteps() {
        assertEquals(listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f), READING_SPEEDS)
    }

    @Test
    fun moodTags_horrorWhispers_excitedExcited() {
        assertEquals("[whispers]", MoodMapper.audarTags(Mood.HORROR))
        assertEquals("[excited]", MoodMapper.audarTags(Mood.EXCITED))
        assertEquals("", MoodMapper.audarTags(Mood.CALM))
        val (pitch, _) = MoodMapper.systemSpeechParams(Mood.HORROR)
        assertTrue(pitch < 1.0f) // horror is lower-pitched
    }

    @Test
    fun voiceProfiles_shakirDefaultPlusCategoriesAndAdultWoman() {
        // Shakir (default) + the 6 synthetic categories + adult woman (Salma).
        assertEquals(8, VOICE_PROFILES.size)
        assertEquals(VOICE_PROFILES.size, VOICE_PROFILES.map { it.id }.toSet().size)
        assertEquals("shakir", VOICE_PROFILES.first().id)
        val registryIds = setOf(
            "demo_male_1", "demo_male_2", "demo_male_3",
            "demo_female_1", "demo_female_2", "demo_female_3"
        )
        for (voice in VOICE_PROFILES) {
            assertTrue("pitch out of range: ${voice.id}", voice.pitch in 0.5f..2.0f)
            assertTrue("rate out of range: ${voice.id}", voice.rateFactor in 0.5f..2.0f)
            if (voice.audarVoiceId != null) {
                assertTrue(
                    "unknown Audar voice: ${voice.audarVoiceId}",
                    voice.audarVoiceId in registryIds
                )
            }
        }
        val categories = VOICE_PROFILES.map { it.category }.toSet()
        assertEquals(7, categories.size) // old man, calm, man, woman, young man, boy, girl
    }

    @Test
    fun pauseNormalization_keepsDecimalsAndTimesIntact() {
        assertEquals("السعر 3.5 جنيه والساعة 12:30 بالضبط.",
            TextCleaner.normalizePauses("السعر 3.5 جنيه والساعة 12:30 بالضبط."))
        assertEquals("انتهى الفصل 2026. بدأ فصل جديد.",
            TextCleaner.normalizePauses("انتهى الفصل 2026. بدأ فصل جديد."))
    }

    @Test
    fun unknownParagraph_inheritsPreviousDialect() {
        val text = EGYPTIAN_TEXT + "\n\n12345\n\n" + MSA_TEXT
        val sentences = TextCleaner.process(text)
        val numeric = sentences.first { it.text == "12345" }
        assertEquals(Dialect.EGYPTIAN, numeric.dialect)
    }

    @Test
    fun decodeTextBytes_windows1256Arabic_notMojibake() {
        val arabic = "في صباح هادئ خرج الكاتب من بيته ومشى في شوارع المدينة"
        val legacy = arabic.toByteArray(java.nio.charset.Charset.forName("windows-1256"))
        assertEquals(arabic, TextCleaner.decodeTextBytes(legacy))
        assertEquals(arabic, TextCleaner.decodeTextBytes(arabic.toByteArray(Charsets.UTF_8)))
    }
}
