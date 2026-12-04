package com.iamahmedgamal.reader.extract

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

data class PageResult(val text: String, val words: List<PageAlign.Word>)

data class OcrProgress(val docId: String? = null, val done: Int = 0, val total: Int = 0)

object Ocr {
    val progress = MutableStateFlow(OcrProgress())
    const val PAGES_PER_CHAPTER = 8
    /** Below this, a word is a speck of dust or a flourish: Tesseract is guessing. */
    const val NOISE_CONF = 25f
    /** A line of one or two words has to be this confident to count as real prose. */
    const val LINE_CONF = 50.0
    private val pageLine = Regex("^[-–—\\s]*(صفحة|ص|Page|page)?\\s*[\\d٠-٩]+(\\s*(من|of|/)\\s*[\\d٠-٩]+)?[-–—\\s]*$")

    /** Copies the bundled Arabic model out of assets (Tesseract needs a real directory). Returns the parent of tessdata/. */
    fun dataDir(ctx: Context): String {
        val root = File(ctx.filesDir, "ocr")
        // Arabic only: with the English model loaded too, Tesseract reads flourishes, stamps and
        // illustration fragments as Latin words ("Gall") and drops the Arabic word they sat on.
        for (lang in listOf("ara")) {
            val f = File(root, "tessdata/$lang.traineddata")
            if (!f.exists()) {
                f.parentFile!!.mkdirs()
                ctx.assets.open("tessdata/$lang.traineddata").use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            }
        }
        return root.absolutePath
    }

    fun pageCount(pdf: File): Int =
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use { it.pageCount } }

    /** True when a sample of pages has (almost) no text layer. */
    fun looksScanned(extractedSample: String, pagesSampled: Int) =
        extractedSample.count { !it.isWhitespace() } < 40 * pagesSampled.coerceAtLeast(1)

    class Engine(private val ctx: Context) : AutoCloseable {
        private val api = TessBaseAPI().also {
            check(it.init(dataDir(ctx), "ara")) { "OCR model failed to load" }
            it.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
        }

        fun page(r: PdfRenderer, index: Int): String {
            r.openPage(index).use { p ->
                val w = 1600
                val h = (w.toFloat() * p.height / p.width).toInt()
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                evenLight(bmp)
                api.setImage(bmp)
                val plain = api.getUTF8Text().orEmpty()
                val t = try { repaired(w) ?: plain } catch (e: Throwable) { plain }
                api.clear(); bmp.recycle()
                return t
            }
        }

        /** One OCR pass that returns both the page text and the word boxes the page view highlights.
         *  Boxes are scaled to PDF page pixels so PageView can map them at any drawn width.
         *
         *  Words and whole lines the engine was unsure about are dropped here rather than in the text
         *  filter: a stamp, a flourish or a spec of dust comes back as one or two low-confidence words
         *  on a line of their own, and left in it is read aloud as if it were part of the book. */
        fun pageAndWords(r: PdfRenderer, index: Int): PageResult {
            r.openPage(index).use { p ->
                val renderW = 1600
                val renderH = (renderW.toFloat() * p.height / p.width).toInt()
                val bmp = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                evenLight(bmp)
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
                        val word = OcrRepair.word(ctx, raw.trim(), conf)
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
                val reading = LineOrder.order(lineBoxes, renderW)
                val dict = OcrRepair.dictionary(ctx)
                val sb = StringBuilder()
                val kept = ArrayList<PageAlign.Word>()
                var firstLine = true
                for (li in reading) {
                    val ln = engineLines[li]
                    if (ln !in keep) continue
                    if (!firstLine) sb.append('\n')
                    firstLine = false
                    val joined = OcrRepair.joinSplit(lines.getValue(ln).map { words[it] }, dict,
                        { it.text }, { it.conf },
                        { a, b, m -> PageAlign.Word(m, minOf(a.left, b.left), minOf(a.top, b.top),
                            maxOf(a.right, b.right), maxOf(a.bottom, b.bottom), minOf(a.conf, b.conf)) })
                    sb.append(joined.joinToString(" ") { it.text })
                    kept.addAll(joined)
                }
                val text = if (words.isEmpty()) api.getUTF8Text().orEmpty() else sb.toString()
                api.clear(); bmp.recycle()
                return PageResult(text, kept)
            }
        }

        /** Rebuilds the page text word by word, repairing low-confidence Arabic words. Lines are
         *  reordered into reading order first: on an unevenly lit page the engine reads whole
         *  blocks out of turn, and the sentence it serves next is from the wrong part of the page. */
        private fun repaired(renderW: Int): String? {
            val it = api.resultIterator ?: return null
            val W = TessBaseAPI.PageIteratorLevel.RIL_WORD
            val L = TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
            val words = ArrayList<Triple<Int, String, Float>>()   // engine line, word, confidence
            val boxes = HashMap<Int, IntArray>()           // engine line -> left, top, right, bottom
            var line = 0
            var first = true
            it.begin()
            do {
                val w = it.getUTF8Text(W) ?: continue
                if (!first && it.isAtBeginningOf(L)) line++
                first = false
                words.add(Triple(line, OcrRepair.word(ctx, w.trim(), it.confidence(W)), it.confidence(W)))
                val b = runCatching { it.getBoundingRect(W) }.getOrNull() ?: continue
                val u = boxes.getOrPut(line) { intArrayOf(b.left, b.top, b.right, b.bottom) }
                u[0] = minOf(u[0], b.left); u[1] = minOf(u[1], b.top)
                u[2] = maxOf(u[2], b.right); u[3] = maxOf(u[3], b.bottom)
            } while (it.next(W))
            it.delete()
            val lines = boxes.entries.sortedBy { it.key }
                .map { (k, u) -> k to LineOrder.Line(u[1], u[3], u[0], u[2]) }
            val reading = LineOrder.order(lines.map { it.second }, renderW)
            val dict = OcrRepair.dictionary(ctx)
            val sb = StringBuilder()
            var firstLine = true
            for (li in reading) {
                val engineLine = lines[li].first
                val lineWords = words.filter { it.first == engineLine }.map { it.second to it.third }
                if (lineWords.isEmpty()) continue
                val joined = OcrRepair.joinSplit(lineWords, dict, { it.first }, { it.second }, { a, b, m -> m to minOf(a.second, b.second) })
                if (!firstLine) sb.append('\n')
                firstLine = false
                sb.append(joined.joinToString(" ") { it.first })
            }
            return sb.toString()
        }

        /** Evens out the paper under the print before Tesseract reads it: a scanned page photographed
         *  with one side darker reads badly, and the words it loses are the ones in the dark. */
        private fun evenLight(bmp: Bitmap) {
            val w = bmp.width
            val h = bmp.height
            if (w < 8 || h < 8) return
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            PageImage.normalizeInPlace(px, w, h)
            bmp.setPixels(px, 0, w, 0, 0, w, h)
        }

        override fun close() { api.recycle() }
    }

    /** Removes lines that are only a page number ("12", "صفحة ١٢", "Page 4 of 20"). */
    fun dropPageLines(page: String): String = page.lines().filter { !pageLine.matches(it.trim()) }.joinToString("\n")

    /** Drops running headers, footers and watermarks. See [PageFlow.dropWatermarks] for the rules. */
    fun dropWatermarks(pages: List<String>): List<String> = PageFlow.dropWatermarks(pages)

    /** Old name kept so call sites keep reading the same; it is the same rule. */
    fun dropRepeatedEdges(pages: List<String>): List<String> = dropWatermarks(pages)

    /** Joins the cleaned pages of one chapter into reading text, keeping sentences whole across page breaks. */
    fun joinPages(pages: List<String>): String = PageFlow.joinPages(pages)

    /** Turn raw OCR output for a page range into clean reading text. See [PageFlow.cleanOcr]. */
    fun clean(raw: String): String = PageFlow.cleanOcr(raw)
}
