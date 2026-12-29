package com.iamahmedgamal.reader

import com.iamahmedgamal.reader.player.KemeToneHybrid
import com.iamahmedgamal.reader.player.KemeTonePack
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Verifies KemeTone's on-demand pack specification and hybrid Arabic+English synthesis router,
 * including Ahmed's exact real-book mixed sentence: "افتح الـPDF بتاع الـlaptop".
 */
class KemeToneHybridTest {

    @Test fun ahmedRealMixedSentencePreservesEverySingleWord() {
        val sentence = "افتح الـPDF بتاع الـlaptop"
        val runs = KemeToneHybrid.splitRuns(sentence)

        assertEquals(4, runs.size)
        assertEquals(KemeToneHybrid.Run("افتح ال", isEnglish = false), runs[0])
        assertEquals(KemeToneHybrid.Run("PDF", isEnglish = true), runs[1])
        assertEquals(KemeToneHybrid.Run("بتاع ال", isEnglish = false), runs[2])
        assertEquals(KemeToneHybrid.Run("laptop", isEnglish = true), runs[3])

        // Offline phonetic bridge guarantees ZERO dropped words even without internet
        val pdfAr = KemeToneHybrid.englishToArabicPhonetic("PDF")
        val laptopAr = KemeToneHybrid.englishToArabicPhonetic("laptop")
        assertTrue("PDF phonetic must not be empty", pdfAr.isNotBlank())
        assertTrue("laptop phonetic must not be empty", laptopAr.isNotBlank())

        for (run in runs) {
            val text = if (run.isEnglish) KemeToneHybrid.englishToArabicPhonetic(run.text) else run.text
            val ipa = KemeToneHybrid.arabicToKemeToneIpa(text)
            assertTrue("IPA must never be empty for run ${run.text}", ipa.isNotBlank())
        }
    }

    @Test fun caireneConsonantRulesAndLearnedExceptionsWork() {
        val egy = KemeToneHybrid.arabicToKemeToneIpa("جميل دلوقتي")
        assertTrue("ج shifts to ɡ in Cairene", egy.contains("ɡ"))
        assertTrue("ق shifts to ʔ in Cairene", egy.contains("ʔ"))

        val quran = KemeToneHybrid.arabicToKemeToneIpa("القرآن")
        assertTrue("القرآن keeps /q/", quran.contains("q"))
    }

    @Test fun tokenizeWrapsWithBosAndEosZeros() {
        val vocab = mapOf("ɡ" to 49, "a" to 43, "m" to 55, "i" to 51, "l" to 54, "ʕ" to 7, "ħ" to 8)
        val ids = KemeToneHybrid.tokenize("ɡamilʕħ", vocab)
        assertEquals(9, ids.size)
        assertEquals(0L, ids.first())
        assertEquals(0L, ids.last())
        assertTrue(ids.contains(7L))
        assertTrue(ids.contains(8L))
    }

    @Test fun npyFloat32ParserReadsLittleEndianPayload() {
        val header = "{'descr': '<f4', 'fortran_order': False, 'shape': (2,), }  \n".toByteArray(Charsets.US_ASCII)
        val buf = ByteBuffer.allocate(10 + header.size + 8).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(0x93.toByte()).put("NUMPY".toByteArray(Charsets.US_ASCII))
        buf.put(1.toByte()).put(0.toByte())
        buf.putShort(header.size.toShort())
        buf.put(header)
        buf.putFloat(0.25f)
        buf.putFloat(-0.75f)
        val floats = KemeTonePack.parseNpyFloat32(buf.array())
        assertEquals(2, floats.size)
        assertEquals(0.25f, floats[0], 1e-6f)
        assertEquals(-0.75f, floats[1], 1e-6f)
    }

    @Test fun normalizeAndStitchPcmProducesBalanced24kAudio() {
        val seg1 = FloatArray(2400) { if (it % 2 == 0) 0.02f else -0.02f }
        val seg2 = FloatArray(2400) { if (it % 2 == 0) 0.50f else -0.50f }
        val stitched = KemeToneHybrid.normalizeAndStitchPcm(listOf(seg1, seg2), sampleRate = 24000, pauseMs = 50)
        // 2400 + 1200 (50ms pause) + 2400 = 6000 samples
        assertEquals(6000, stitched.size)
        assertTrue("Quiet segment boosted cleanly", kotlin.math.abs(stitched[0].toInt()) > 1500)
        assertTrue("Loud segment balanced cleanly", kotlin.math.abs(stitched[5999].toInt()) < 4000)
    }
}
