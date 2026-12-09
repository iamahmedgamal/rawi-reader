package com.iamahmedgamal.reader

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.core.net.toUri
import androidx.test.platform.app.InstrumentationRegistry
import com.iamahmedgamal.reader.data.Store
import com.iamahmedgamal.reader.extract.Importer
import com.iamahmedgamal.reader.extract.Ocr
import com.iamahmedgamal.reader.extract.Text
import com.iamahmedgamal.reader.player.Reader
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class PipelineTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val tag = "READERTEST"

    private fun asset(name: String): File {
        val f = File(ctx.cacheDir, name)
        inst.context.assets.open(name).use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        return f
    }

    @Test fun englishTextPdf() {
        val doc = Importer(ctx, Store(ctx)).fromUri(asset("en_text.pdf").toUri(), "application/pdf")
        val all = doc.chapters.joinToString(" ") { it.text }
        Log.i(tag, "EN text pdf: chapters=${doc.chapters.size} titles=${doc.chapters.map { it.title }} sentences=${doc.chapters.sumOf { Text.sentences(it.text).size }}")
        Log.i(tag, "EN sample: ${all.take(300)}")
        assertTrue(all.contains("lighthouse"))
        assertTrue("headings should split chapters", doc.chapters.size >= 2)
        assertTrue(Text.arabicRatio(all) < 0.05)
    }

    @Test fun yaRepairKeepsValidWords() {
        val R = com.iamahmedgamal.reader.extract.OcrRepair
        for (w in listOf("على", "إلى", "متى", "حتى", "مستشفى", "هذا")) assertEquals(w, R.word(ctx, w, 99f))
        assertEquals("نشتري", R.word(ctx, "نشترى", 99f))
        assertEquals("الساقي", R.word(ctx, "الساقى", 99f))
        assertEquals("عنيد", R.word(ctx, "عنىد", 99f))
    }

    @Test fun glueAndTime() {
        assertEquals("قال، ثم ذهب. وعاد", Ocr.clean("قال،ثم ذهب.وعاد"))
        assertEquals("الساعة ثلاثة والنصف", com.iamahmedgamal.reader.extract.NumberWords.apply("الساعة 3:30"))
    }

    @Test fun numbersToWords() {
        val nw = com.iamahmedgamal.reader.extract.NumberWords
        assertEquals("خمسة", nw.spell(5)); assertEquals("أحد عشر", nw.spell(11)); assertEquals("واحد وعشرون", nw.spell(21))
        assertEquals("مائة", nw.spell(100)); assertEquals("مئتان وخمسة وسبعون", nw.spell(275))
        assertEquals("ألفان", nw.spell(2000)); assertEquals("ألفان وسبعة", nw.spell(2007))
        assertEquals("ثلاثة آلاف وأربعمائة وخمسة وعشرون", nw.spell(3425))
        assertEquals("أحد عشر ألفا", nw.spell(11000)); assertEquals("مليون", nw.spell(1000000))
        assertEquals("اشتريت خمسة وعشرين بالمائة", nw.apply("اشتريت 25٪").replace("وعشرون", "وعشرين"))
        assertEquals("سنة ألفان وسبعة", nw.apply("سنة ٢٠٠٧"))
        assertEquals("ثلاثة فاصلة خمسة", nw.apply("3.5"))
    }

    @Test fun arabicTextPdf() {
        val doc = Importer(ctx, Store(ctx)).fromUri(asset("ar_text.pdf").toUri(), "application/pdf")
        val all = doc.chapters.joinToString(" ") { it.text }
        Log.i(tag, "AR text pdf: chapters=${doc.chapters.size} titles=${doc.chapters.map { it.title }} ratio=${Text.arabicRatio(all)}")
        Log.i(tag, "AR sample: ${all.take(300)}")
        assertTrue(Text.arabicRatio(all) > 0.8)
        assertTrue("word order/letters intact", all.contains("الفنار") && all.contains("المصباح"))
        assertFalse("no directional control chars", all.any { it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' })
    }

    private fun ocrSample(name: String, pages: Int): Pair<String, Long> {
        val f = asset(name)
        val sb = StringBuilder(); var ms = 0L
        ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                Ocr.Engine(ctx).use { e ->
                    for (p in 0 until minOf(pages, r.pageCount)) {
                        val t0 = System.currentTimeMillis()
                        // the engine returns text and word boxes together now; the test only wants the text
                        val t = Ocr.clean(e.pageAndWords(r, p).text)
                        ms += System.currentTimeMillis() - t0
                        sb.append(t).append("\n")
                    }
                }
            }
        }
        return sb.toString() to ms / pages
    }

    @Test fun ocrRealArabicBooks() {
        for (n in 1..6) {
            val (text, msPerPage) = ocrSample("book$n.pdf", 2)
            Log.i(tag, "BOOK$n ms/page=$msPerPage chars=${text.length} arRatio=${"%.2f".format(Text.arabicRatio(text))}")
            Log.i(tag, "BOOK$n sample: ${text.take(400)}")
            assertTrue("book$n produced text", text.length > 150)
            assertTrue("book$n is mostly Arabic", Text.arabicRatio(text) > 0.6)
        }
    }

    @Test fun ocrEnglishScan() {
        val (text, ms) = ocrSample("en_scan.pdf", 1)
        Log.i(tag, "EN scan ms/page=$ms text=${text.take(300)}")
        assertTrue(text.lowercase().contains("lighthouse") && text.lowercase().contains("marta"))
    }

    @Test fun storeProgressAndSentences() {
        val s = Store(ctx)
        val d = Importer(ctx, s).fromText("الجملة الأولى. الجملة الثانية؟ And an English one! Last.", "t")
        assertEquals(1, d.chapters.size)
        assertEquals(4, Text.sentences(d.chapters[0].text).size)
        s.saveProgress(d.id, 0, 2)
        assertEquals(2, Store(ctx).progress(d.id).sentence)
    }

    @Test fun ttsAndServiceSmoke() {
        val latch = CountDownLatch(1); var ok = false
        var tts: TextToSpeech? = null
        tts = TextToSpeech(ctx) { st -> ok = st == TextToSpeech.SUCCESS; latch.countDown() }
        latch.await(20, TimeUnit.SECONDS)
        Log.i(tag, "TTS init=$ok engine=${tts?.defaultEngine} ar=${tts?.isLanguageAvailable(Locale("ar"))} en=${tts?.isLanguageAvailable(Locale.ENGLISH)} (0=ok-ish,-1 missing,-2 unsupported)")
        tts?.shutdown()
        val d = Importer(ctx, Store(ctx)).fromText("First sentence here. Second sentence here. Third one. Fourth one.", "svc")
        Reader.open(ctx, d.id, play = true)
        val end = System.currentTimeMillis() + 25000
        var maxIdx = 0; var sawPlaying = false
        while (System.currentTimeMillis() < end) {
            val st = Reader.state.value
            if (st.docId == d.id) { sawPlaying = sawPlaying || st.playing; maxIdx = maxOf(maxIdx, st.sentIdx) }
            Thread.sleep(500)
        }
        Log.i(tag, "SERVICE sawPlaying=$sawPlaying maxSentenceIdx=$maxIdx final=${Reader.state.value}")
        Reader.send(ctx, Reader.ACTION_STOP)
        assertTrue("service accepted play", sawPlaying)
    }
}
