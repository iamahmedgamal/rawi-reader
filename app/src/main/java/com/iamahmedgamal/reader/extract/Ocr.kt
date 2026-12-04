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
    private val pageLine = Regex("^[-–—\\s]*(صفحة|ص|Page|page)?\\s*[\\d٠-٩]+(\\s*(من|of|/)\\s*[\\d٠-٩]+)?[-–—\\s]*$")

    /** Copies the bundled Arabic model out of assets (Tesseract needs a real directory). Returns the parent of tessdata/. */
    fun dataDir(ctx: Context): String {
        val root = File(ctx.filesDir, "ocr")
        for (lang in listOf("ara", "eng")) {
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
            check(it.init(dataDir(ctx), "ara+eng")) { "OCR model failed to load" }
            it.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
        }

        fun page(r: PdfRenderer, index: Int): String {
            r.openPage(index).use { p ->
                val w = 1600
                val h = (w.toFloat() * p.height / p.width).toInt()
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                api.setImage(bmp)
                val plain = api.getUTF8Text().orEmpty()
                val t = try { repaired() ?: plain } catch (e: Throwable) { plain }
                api.clear(); bmp.recycle()
                return t
            }
        }

        /** One OCR pass that returns both the page text and the word boxes the page view highlights.
         *  Boxes are scaled to PDF page pixels so PageView can map them at any drawn width. */
        fun pageAndWords(r: PdfRenderer, index: Int): PageResult {
            r.openPage(index).use { p ->
                val renderW = 1600
                val renderH = (renderW.toFloat() * p.height / p.width).toInt()
                val bmp = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                api.setImage(bmp)
                val scale = p.width.toFloat() / renderW
                val sb = StringBuilder()
                val words = ArrayList<PageAlign.Word>()
                val it = api.resultIterator
                if (it != null) {
                    val LV = TessBaseAPI.PageIteratorLevel.RIL_WORD
                    val LL = TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
                    it.begin()
                    var first = true
                    do {
                        val raw = it.getUTF8Text(LV) ?: continue
                        val conf = it.confidence(LV)
                        val word = OcrRepair.word(ctx, raw.trim(), conf)
                        if (!first) sb.append(if (it.isAtBeginningOf(LL)) '\n' else ' ')
                        first = false
                        sb.append(word)
                        val box = runCatching { it.getBoundingRect(LV) }.getOrNull()
                        if (box != null && word.isNotBlank()) {
                            words.add(PageAlign.Word(word,
                                (box.left * scale).toInt(), (box.top * scale).toInt(),
                                (box.right * scale).toInt(), (box.bottom * scale).toInt(), conf))
                        }
                    } while (it.next(LV))
                    it.delete()
                }
                val text = if (sb.isBlank()) api.getUTF8Text().orEmpty() else sb.toString()
                api.clear(); bmp.recycle()
                return PageResult(text, words)
            }
        }

        /** Rebuilds the page text word by word, repairing low-confidence Arabic words. */
        private fun repaired(): String? {
            val it = api.resultIterator ?: return null
            val sb = StringBuilder()
            val W = TessBaseAPI.PageIteratorLevel.RIL_WORD
            val L = TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
            it.begin()
            var first = true
            do {
                val w = it.getUTF8Text(W) ?: continue
                if (!first) sb.append(if (it.isAtBeginningOf(L)) '\n' else ' ')
                first = false
                sb.append(OcrRepair.word(ctx, w.trim(), it.confidence(W)))
            } while (it.next(W))
            it.delete()
            return sb.toString()
        }

        override fun close() { api.recycle() }
    }

    /** Removes lines that are only a page number ("12", "صفحة ١٢", "Page 4 of 20"). */
    fun dropPageLines(page: String): String = page.lines().filter { !pageLine.matches(it.trim()) }.joinToString("\n")

    /** Drops running headers and footers: a first or last line (digits ignored) that repeats on 3+ pages of the chapter. */
    fun dropRepeatedEdges(pages: List<String>): List<String> {
        fun key(l: String) = l.filter { it.isLetter() }
        val counts = HashMap<String, Int>()
        val edges = pages.map { pg ->
            val ls = pg.lines().filter { it.isNotBlank() }
            (ls.take(2) + ls.takeLast(2)).map { key(it) }.filter { it.length >= 5 }.distinct()
        }
        edges.forEach { e -> e.forEach { counts[it] = (counts[it] ?: 0) + 1 } }
        val repeated = counts.filter { it.value >= 3 }.keys
        if (repeated.isEmpty()) return pages
        return pages.map { pg ->
            val ls = pg.lines().filter { it.isNotBlank() }
            val drop = (ls.take(2) + ls.takeLast(2)).filter { key(it) in repeated }.toSet()
            ls.filter { it !in drop }.joinToString("\n")
        }
    }

    /** Turn raw OCR output for a page range into clean reading text. */
    fun clean(raw: String): String {
        val noMarks = raw.replace("«", "").replace("»", "").replace("\u200F", "").replace("\u200E", "")
        val lines = noMarks.lines().map { it.trim() }.filter { l ->
            // drop page-number-only lines and stray symbols
            l.isNotEmpty() && !(l.length <= 4 && l.all { it.isDigit() || it in "٠١٢٣٤٥٦٧٨٩-–— " }) && !pageLine.matches(l) && l.any { it.isLetter() }
        }
        var joined = lines.joinToString(" ").replace("\uFFFD", " ")
        // Illustrations, headers and stamps make Tesseract invent short Latin junk inside Arabic pages. Drop it when the page is Arabic.
        if (Text.arabicRatio(joined) > 0.75) {
            joined = joined.split(" ").filter { tok -> tok.none { it in 'A'..'Z' || it in 'a'..'z' } && tok !in setOf("*", "+", "'", "|", "~", "_", "=") }.joinToString(" ")
        }
        joined = joined.replace(Regex("([،؛؟!.])(?=[\\u0621-\\u064A])"), "$1 ") // Tesseract glues punctuation to the next word
        return ArabicFix.normalize(joined.replace(Regex("\\s+"), " ").trim())
    }
}
