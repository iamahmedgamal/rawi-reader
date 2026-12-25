package com.iamahmedgamal.reader.extract

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

data class PageResult(val text: String, val words: List<PageAlign.Word>, val possibleMissingRows: Boolean = false)

data class OcrProgress(val docId: String? = null, val done: Int = 0, val total: Int = 0)

object Ocr {
    val progress = MutableStateFlow(OcrProgress())
    const val PAGES_PER_CHAPTER = 8
    /** Below this, a word is a speck of dust or a flourish: Tesseract is guessing. */
    const val NOISE_CONF = 25f
    /** A line of one or two words has to be this confident to count as real prose. */
    const val LINE_CONF = 50.0
    private val pageLine = Regex("^[-–—\\s]*(صفحة|ص|Page|page)?\\s*[\\d٠-٩]+(\\s*(من|of|/)\\s*[\\d٠-٩]+)?[-–—\\s]*$")

    /** Both assets arrive with the app; no OCR book or image ever leaves the device. */
    @Synchronized fun dataDir(ctx: Context): String {
        val root = File(ctx.filesDir, "ocr")
        for ((lang, bytes) in listOf("ara" to 1432056L, "eng" to 4113088L)) {
            val target = File(root, "tessdata/$lang.traineddata")
            if (target.isFile && target.length() == bytes) continue
            target.parentFile!!.mkdirs()
            val temp = File.createTempFile("$lang-", ".part", target.parentFile)
            try {
                ctx.assets.open("tessdata/$lang.traineddata").use { input ->
                    temp.outputStream().use { output -> input.copyTo(output) }
                }
                check(temp.length() == bytes && temp.renameTo(target)) { "OCR model could not be installed" }
            } finally { temp.delete() }
        }
        return root.absolutePath
    }

    fun pageCount(pdf: File): Int =
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use { it.pageCount } }

    /** True when a sample of pages has (almost) no text layer. */
    fun looksScanned(extractedSample: String, pagesSampled: Int) =
        extractedSample.count { !it.isWhitespace() } < 40 * pagesSampled.coerceAtLeast(1)

    class Engine(private val ctx: Context, private val language: OcrLanguage.Language = OcrLanguage.Language.ARABIC) : AutoCloseable {
        private val api = TessBaseAPI().also {
            check(it.init(dataDir(ctx), language.code)) { "OCR model failed to load" }
            it.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
        }

        /** One OCR pass that returns both the page text and the word boxes the page view highlights.
         *  Boxes are scaled to PDF page pixels so PageView can map them at any drawn width.
         *
         *  Words and whole lines the engine was unsure about are dropped here rather than in the text
         *  filter: a stamp, a flourish or a spec of dust comes back as one or two low-confidence words
         *  on a line of their own, and left in it is read aloud as if it were part of the book. */
        fun pageAndWords(r: PdfRenderer, index: Int): PageResult {
            r.openPage(index).use { p ->
                // Keep the established 1600px width on normal pages, but bound a pathological page
                // aspect ratio so bitmap + lighting-array memory cannot grow without limit.
                val ratio = p.height.toDouble() / p.width.coerceAtLeast(1)
                require(ratio > 0.0 && ratio <= 5000.0) { "Invalid PDF page dimensions" }
                val renderW = minOf(1600, kotlin.math.sqrt(5_000_000.0 / ratio).toInt(), (5000.0 / ratio).toInt()).coerceAtLeast(1)
                val renderH = (renderW * ratio).toInt().coerceAtLeast(1)
                val bmp = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                try {
                bmp.eraseColor(Color.WHITE)
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val inkRegions = evenLight(bmp)
                api.setImage(bmp)
                val scale = p.width.toFloat() / renderW
                val words = ArrayList<PageAlign.Word>()
                val lineOf = ArrayList<Int>()
                val it = api.resultIterator
                if (it != null) {
                    val LV = TessBaseAPI.PageIteratorLevel.RIL_WORD
                    val LL = TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
                    it.begin()
                    var line = 0
                    var first = true
                    do {
                        val raw = it.getUTF8Text(LV) ?: continue
                        val conf = it.confidence(LV)
                        if (!first && it.isAtBeginningOf(LL)) line++
                        first = false
                        val word = if (language.rtl) OcrRepair.word(ctx, raw.trim(), conf) else raw.trim()
                        if (word.isBlank() || (conf in 0f..NOISE_CONF)) continue
                        val box = runCatching { it.getBoundingRect(LV) }.getOrNull() ?: continue
                        words.add(PageAlign.Word(word,
                            (box.left * scale).toInt(), (box.top * scale).toInt(),
                            (box.right * scale).toInt(), (box.bottom * scale).toInt(), conf))
                        lineOf.add(line)
                    } while (it.next(LV))
                    it.delete()
                }
                // a line of one or two words the engine was unsure about is page furniture, not prose
                val lines = words.indices.groupBy { lineOf[it] }
                val keep = lines.filter { (_, idx) -> idx.size > 2 || idx.map { words[it].conf }.average() >= LINE_CONF }.keys
                // lines come back in engine order; put them in reading order (blocks on an unevenly
                // lit page are read out of turn; a two-column page keeps right column first)
                val engineLines = lines.keys.sorted()
                val lineBoxes = engineLines.map { ln ->
                    val idx = lines.getValue(ln)
                    LineOrder.Line(
                        idx.minOf { words[it].top }, idx.maxOf { words[it].bottom },
                        idx.minOf { words[it].left }, idx.maxOf { words[it].right })
                }
                // Word boxes were already converted to source-page pixels; use that width here.
                val reading = LineOrder.order(lineBoxes, p.width, language.rtl)
                val dict = if (language.rtl) OcrRepair.dictionary(ctx) else emptyMap()
                val sb = StringBuilder()
                val kept = ArrayList<PageAlign.Word>()
                var firstLine = true
                for (li in reading) {
                    val ln = engineLines[li]
                    if (ln !in keep) continue
                    if (!firstLine) sb.append('\n')
                    firstLine = false
                    val lineWords = lines.getValue(ln).map { words[it] }
                    val joined = if (!language.rtl) lineWords else OcrRepair.joinSplit(lineWords, dict,
                        { it.text }, { it.conf },
                        { a, b, m -> PageAlign.Word(m, minOf(a.left, b.left), minOf(a.top, b.top),
                            maxOf(a.right, b.right), maxOf(a.bottom, b.bottom), minOf(a.conf, b.conf)) })
                    sb.append(joined.joinToString(" ") { it.text })
                    kept.addAll(joined)
                }
                val text = if (words.isEmpty()) api.getUTF8Text().orEmpty() else sb.toString()
                val recognised = kept.map { OcrCoverage.Region((it.left / scale).toInt(), (it.top / scale).toInt(), (it.right / scale).toInt(), (it.bottom / scale).toInt()) }
                return PageResult(text, kept, OcrCoverage.possibleMissingRegions(inkRegions, recognised))
                } finally { runCatching { api.clear() }; bmp.recycle() }
            }
        }

        /** Evens out the paper under the print before Tesseract reads it: a scanned page photographed
         *  with one side darker reads badly, and the words it loses are the ones in the dark. */
        private fun evenLight(bmp: Bitmap): List<OcrCoverage.Region> {
            val w = bmp.width
            val h = bmp.height
            if (w < 8 || h < 8) return emptyList()
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            PageImage.normalizeInPlace(px, w, h)
            bmp.setPixels(px, 0, w, 0, 0, w, h)
            return OcrCoverage.inkRegions(px, w, h)
        }

        override fun close() { api.recycle() }
    }

    /** Removes lines that are only a page number ("12", "صفحة ١٢", "Page 4 of 20"). */
    fun dropPageLines(page: String): String = page.lines().filter { !pageLine.matches(it.trim()) }.joinToString("\n")

    /** Drops running headers, footers and watermarks. See [PageFlow.dropWatermarks] for the rules. */
    fun dropWatermarks(pages: List<String>, knownWords: Set<String> = emptySet()): List<String> = PageFlow.dropWatermarks(pages, knownWords)

    /** Old name kept so call sites keep reading the same; it is the same rule. */
    fun dropRepeatedEdges(pages: List<String>, knownWords: Set<String> = emptySet()): List<String> = dropWatermarks(pages, knownWords)

    /** Joins the cleaned pages of one chapter into reading text, keeping sentences whole across page breaks. */
    fun joinPages(pages: List<String>): String = PageFlow.joinPages(pages)

    /** Turn raw OCR output for a page range into clean reading text. See [PageFlow.cleanOcr]. */
    fun clean(raw: String): String = PageFlow.cleanOcr(raw)
}
