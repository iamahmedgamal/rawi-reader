package com.iamahmedgamal.reader

import com.iamahmedgamal.reader.extract.TextPrep
import com.iamahmedgamal.reader.player.CharacterCast
import com.iamahmedgamal.reader.player.EdgeTts
import org.junit.Assert.*
import org.junit.Test

/**
 * Verifies ReadVox's expressive multi-character audiobook engine:
 * - MSA vs Egyptian Arabic vs English dialect detection
 * - Book-wide consistent named character voice casting
 * - Same-voice Arabic+English code-switching (no dropped words, no jarring voice switches)
 * - Expressive prosody detection (questions, shouting, whispers, sadness, excitement)
 * - EdgeTts WordBoundary parsing and MP3 ID3 stripping
 */
class CharacterCastTest {

    @Test fun embeddedEnglishInArabicIsPreservedInSameVoice() {
        val sentence = "فتحت ملف PDF على الـ laptop وعملت update للـ API بسرعة."
        val cleaned = TextPrep.clean(sentence)
        assertTrue("PDF must not be stripped", cleaned.contains("PDF"))
        assertTrue("API must not be stripped", cleaned.contains("API"))
        assertTrue("laptop must not be stripped", cleaned.contains("laptop"))

        val cast = CharacterCast.BookCast(narratorVoice = CharacterCast.Voices.AUTO, multiCharacter = true, expressive = true)
        val segments = cast.plan(sentence)
        assertEquals("Mixed Arabic+English sentence stays in ONE continuous voice", 1, segments.size)
        assertTrue(segments[0].text.contains("PDF"))
        assertTrue(segments[0].text.contains("API"))
    }

    @Test fun msaAndEgyptianAndEnglishDialectsRouteAccurately() {
        assertEquals(TextPrep.Dialect.MSA, TextPrep.detectDialect("لقد ذهب الرجل إلى المكتبة صباحاً حيث قرأ كتاباً.", isSpeech = false))
        assertEquals(TextPrep.Dialect.EGY, TextPrep.detectDialect("إزيك يا عم، مش عايز تروح دلوقتي عشان الوقت اتأخر؟", isSpeech = true))
        assertEquals(TextPrep.Dialect.EN, TextPrep.detectDialect("The lantern flickered softly in the quiet harbor.", isSpeech = false))
    }

    @Test fun namedCharactersGetDistinctAndBookWideConsistentVoices() {
        val cast = CharacterCast.BookCast(narratorVoice = CharacterCast.Voices.AUTO, multiCharacter = true, expressive = true)
        val chapter1 = listOf(
            "قال أحمد: «إزيك يا مريم؟»",
            "ردت مريم: «الحمد لله، كنت بقرأ كتاب جديد!»",
            "قال خالد: «استنوني يا جماعة، أنا جاي معاكم.»",
            "قالت سارة: «ماشي يا خالد، إحنا مستنيينك.»",
        )
        cast.scan(chapter1)

        val ahmed1 = cast.plan("قال أحمد: «إزيك يا مريم؟»").first { it.isDialogue }
        val khaled1 = cast.plan("قال خالد: «استنوني يا جماعة، أنا جاي معاكم.»").first { it.isDialogue }
        val mariam1 = cast.plan("ردت مريم: «الحمد لله، كنت بقرأ كتاب جديد!»").first { it.isDialogue }
        val sara1 = cast.plan("قالت سارة: «ماشي يا خالد، إحنا مستنيينك.»").first { it.isDialogue }

        // Distinct voices/timbres for different male characters and different female characters
        assertNotEquals("Ahmed and Khaled must have distinct vocal profiles",
            ahmed1.voiceId to ahmed1.pitchHz, khaled1.voiceId to khaled1.pitchHz)
        assertNotEquals("Mariam and Sara must have distinct vocal profiles",
            mariam1.voiceId to mariam1.pitchHz, sara1.voiceId to sara1.pitchHz)
        assertNotEquals("Male and female characters must have different voices", ahmed1.voiceId, mariam1.voiceId)

        // Later in chapter 5, the SAME character (even with spelling variant احمد vs أحمد) gets the EXACT SAME voice
        val ahmedLater = cast.plan("قال احمد: «أهلا تاني يا جماعة.»").first { it.isDialogue }
        assertEquals(ahmed1.voiceId, ahmedLater.voiceId)
        assertEquals(ahmed1.speakerKey, ahmedLater.speakerKey)
    }

    @Test fun expressiveProsodyDetectsEmotionsCorrectly() {
        assertEquals(CharacterCast.Expression.SHOUTING,
            CharacterCast.detectExpression("ابتعد عن هنا!", "صرخ الحارس", isDialogue = true))
        assertEquals(CharacterCast.Expression.WHISPER,
            CharacterCast.detectExpression("لا تتحرك الآن.", "همست سارة", isDialogue = true))
        assertEquals(CharacterCast.Expression.QUESTION,
            CharacterCast.detectExpression("أين ذهب الكتاب؟", "سأل أحمد", isDialogue = true))
        assertEquals(CharacterCast.Expression.SAD,
            CharacterCast.detectExpression("لقد رحل الجميع…", "تنهدت الأم", isDialogue = true))
    }

    @Test fun edgeWordBoundaryMetadataParsesCorrectly() {
        val frame = "X-RequestId:123\r\nContent-Type:application/json\r\nPath:audio.metadata\r\n\r\n" +
            """{"Metadata":[{"Type":"WordBoundary","Data":{"Offset":1500000,"Duration":3200000,"text":{"Text":"مرحبا"}}},{"Type":"WordBoundary","Data":{"Offset":5000000,"Duration":2500000,"text":{"Text":"ReadVox"}}}]}"""
        val words = EdgeTts.parseWordBoundary(frame)
        assertNotNull(words)
        assertEquals(2, words!!.size)
        assertEquals("مرحبا", words[0].text)
        assertEquals(150, words[0].startMs)
        assertEquals(470, words[0].endMs)
        assertEquals("ReadVox", words[1].text)
        assertEquals(500, words[1].startMs)
        assertEquals(750, words[1].endMs)
    }

    @Test fun stripId3RemovesHeaderCleanly() {
        // ID3v2 header with syncsafe size = 4 bytes payload
        val id3 = byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0, 0, 0, 0, 4, 1, 2, 3, 4, 0xFF.toByte(), 0xFB.toByte())
        val stripped = EdgeTts.stripId3(id3)
        assertEquals(2, stripped.size)
        assertEquals(0xFF.toByte(), stripped[0])
        assertEquals(0xFB.toByte(), stripped[1])
    }
}
