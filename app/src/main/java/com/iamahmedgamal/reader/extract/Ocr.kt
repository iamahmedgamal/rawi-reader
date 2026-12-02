package com.iamahmedgamal.reader.extract

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

data class OcrProgress(val docId: String? = null, val done: Int = 0, val total: Int = 0)

object Ocr {
    val progress = MutableStateFlow(OcrProgress())
    const val PAGES_PER_CHAPTER = 8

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

    class Engine(ctx: Context) : AutoCloseable {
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
                val t = api.getUTF8Text().orEmpty()
                api.clear(); bmp.recycle()
                return t
            }
        }

        override fun close() { api.recycle() }
    }

    /** Turn raw OCR output for a page range into clean reading text. */
    fun clean(raw: String): String {
        val noMarks = raw.replace("«", "").replace("»", "").replace("\u200F", "").replace("\u200E", "")
        val lines = noMarks.lines().map { it.trim() }.filter { l ->
            // drop page-number-only lines and stray symbols
            l.isNotEmpty() && !(l.length <= 4 && l.all { it.isDigit() || it in "٠١٢٣٤٥٦٧٨٩-–— " }) && l.any { it.isLetter() }
        }
        var joined = lines.joinToString(" ").replace("\uFFFD", " ")
        // Illustrations, headers and stamps make Tesseract invent short Latin junk inside Arabic pages. Drop it when the page is Arabic.
        if (Text.arabicRatio(joined) > 0.75) {
            joined = joined.split(" ").filter { tok -> tok.none { it in 'A'..'Z' || it in 'a'..'z' } && tok !in setOf("*", "+", "'", "|", "~", "_", "=") }.joinToString(" ")
        }
        return ArabicFix.normalize(joined.replace(Regex("\\s+"), " ").trim())
    }
}
