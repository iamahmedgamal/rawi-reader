package com.rawi.reader.importer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.googlecode.tesseract.android.TessBaseAPI
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.rendering.PDFRenderer
import java.io.ByteArrayInputStream
import java.io.File

/**
 * Reads the text out of a scanned PDF page by page, on the device, with no network.
 *
 * The engine is Tesseract with the Arabic "fast" model, chosen after measuring it against the
 * "best" model on a real scanned page from the test book: both made 9 errors in 94 words, and the
 * best model took twice as long and made worse ones (dropped letters, mangled words). Resolution
 * matters more than the model: 120 dpi reads this book well, and 300 dpi lost a whole line.
 *
 * One instance is reused across pages because initialising Tesseract costs a few hundred
 * milliseconds; [close] must be called when the run is over.
 */
class PdfOcr(private val context: Context, private val dpi: Int = DEFAULT_DPI) : AutoCloseable {

    data class PageResult(
        val pageIndex: Int,
        val text: String,
        val meanConfidence: Int,
        val wordConfidences: IntArray,
        val millis: Long
    ) {
        val state: String get() = OcrQuality.stateFor(text, meanConfidence)
    }

    private var tess: TessBaseAPI? = null

    private fun engine(): TessBaseAPI {
        tess?.let { return it }
        val dataDir = ensureTrainedData(context)
        val api = TessBaseAPI()
        check(api.init(dataDir.absolutePath, LANGUAGE)) {
            "Tesseract could not load the $LANGUAGE model from $dataDir"
        }
        api.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
        tess = api
        return api
    }

    /** Page count of the document, so the reader can say "page 12 of 279". */
    fun pageCount(pdf: ByteArray): Int = open(pdf).use { it.numberOfPages }

    fun pageCount(file: File): Int = PDDocument.load(file).use { it.numberOfPages }

    /**
     * Same as [recognise], reading straight from the file the book was imported from. The worker
     * uses this: a 279-page scan is opened once per page instead of being held in memory.
     */
    fun recognise(file: File, pageIndex: Int): PageResult {
        val started = System.currentTimeMillis()
        val bitmap = render(file, pageIndex)
        try {
            val api = engine()
            api.setImage(bitmap)
            val text = api.utF8Text ?: ""
            val confidences = api.wordConfidences() ?: IntArray(0)
            return PageResult(
                pageIndex = pageIndex,
                text = text,
                meanConfidence = OcrQuality.meanOf(confidences),
                wordConfidences = confidences,
                millis = System.currentTimeMillis() - started
            )
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Recognises one page. The text is what the page says; [PageResult.meanConfidence] is what
     * decides whether the page is read aloud at all (see [OcrQuality]).
     */
    fun recognise(pdf: ByteArray, pageIndex: Int): PageResult {
        val started = System.currentTimeMillis()
        val bitmap = render(pdf, pageIndex)
        try {
            val api = engine()
            api.setImage(bitmap)
            val text = api.utF8Text ?: ""
            val confidences = api.wordConfidences() ?: IntArray(0)
            return PageResult(
                pageIndex = pageIndex,
                text = text,
                meanConfidence = OcrQuality.meanOf(confidences),
                wordConfidences = confidences,
                millis = System.currentTimeMillis() - started
            )
        } finally {
            // One page in memory at a time: Tesseract drops its reference, the bitmap is freed.
            // A 279-page scan on a phone must never hold two page images.
            runCatching { tess?.clear() }
            bitmap.recycle()
        }
    }

    private fun render(pdf: ByteArray, pageIndex: Int): Bitmap {
        PDFBoxResourceLoader.init(context.applicationContext)
        open(pdf).use { doc -> return renderPage(doc, pageIndex) }
    }

    private fun render(file: File, pageIndex: Int): Bitmap {
        PDFBoxResourceLoader.init(context.applicationContext)
        PDDocument.load(file).use { doc -> return renderPage(doc, pageIndex) }
    }

    private fun renderPage(doc: PDDocument, pageIndex: Int): Bitmap {
        val renderer = PDFRenderer(doc)
        // PDF units are 72 per inch; the scale turns that into the dpi we measured with.
        val bitmap = renderer.renderImage(pageIndex, dpi / 72f)
        val straightened = straighten(bitmap)
        maskDecorations(straightened)
        return straightened
    }

    /**
     * Rotates a tilted page straight. A page already within a degree is returned untouched — the
     * test book's pages measure 0° to ±0.5°, so this only ever acts on a scan that needs it.
     */
    private fun straighten(bitmap: Bitmap): Bitmap {
        val targetWidth = 400
        val scale = targetWidth.toFloat() / bitmap.width
        val w = targetWidth
        val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
        if (h < 8) return bitmap
        val small = Bitmap.createScaledBitmap(bitmap, w, h, false)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== bitmap) small.recycle()
        val ink = BooleanArray(w * h) { i ->
            val c = pixels[i]
            val lum = ((c shr 16 and 0xFF) * 299 + (c shr 8 and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
            lum < 128
        }
        val angle = SkewCorrector.estimate(ink, w, h)
        if (angle == 0f) return bitmap
        val matrix = android.graphics.Matrix().apply { postRotate(-angle) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    /**
     * Paints the page's decorative stamp (the publisher's logo and its link) out of the image before
     * OCR sees it, so it is never read as text. A body page has no such band and nothing is masked.
     */
    private fun maskDecorations(bitmap: Bitmap) {
        val targetWidth = 500
        val scale = targetWidth.toFloat() / bitmap.width
        val w = targetWidth
        val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
        if (h < 8) return
        val small = Bitmap.createScaledBitmap(bitmap, w, h, false)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== bitmap) small.recycle()
        val ink = BooleanArray(w * h) { i ->
            val c = pixels[i]
            val lum = ((c shr 16 and 0xFF) * 299 + (c shr 8 and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
            lum < 128
        }
        val regions = DecorationMask.regions(ink, w, h)
        if (regions.isEmpty()) return
        val canvas = Canvas(bitmap)
        val paint = Paint().apply { color = android.graphics.Color.WHITE; style = Paint.Style.FILL }
        for (region in regions) {
            val top = (region.first / scale).toInt()
            val bottom = (region.last / scale).toInt()
            canvas.drawRect(0f, top.toFloat(), bitmap.width.toFloat(), bottom.toFloat(), paint)
        }
    }

    private fun open(pdf: ByteArray): PDDocument = PDDocument.load(ByteArrayInputStream(pdf))

    override fun close() {
        tess?.recycle()
        tess = null
    }

    companion object {
        /**
         * Measured on page 5 of the test book (CER against a hand transcript, after the punctuation
         * repair): 120 dpi 3.7%, 240 dpi 2.8%, 300 dpi 12.5% (the layout analysis falls apart),
         * 400 dpi 2.4% but the page bitmap becomes 59 MB. 240 dpi is the best trade: a quarter fewer
         * errors than 120, and 21 MB per page instead of 59 — an out-of-memory on the phone is a far
         * worse failure than a fraction of a point.
         */
        const val DEFAULT_DPI = 240
        const val LANGUAGE = "ara"

        /**
         * Tesseract reads its model from a directory on disk, so the asset is copied out once per
         * install. Returns the directory that holds `tessdata/ara.traineddata`.
         */
        fun ensureTrainedData(context: Context): File {
            val root = File(context.filesDir, "tesseract")
            val model = File(root, "tessdata/$LANGUAGE.traineddata")
            if (model.isFile && model.length() > 0) return root
            model.parentFile?.mkdirs()
            context.assets.open("tessdata/$LANGUAGE.traineddata").use { input ->
                model.outputStream().use { output -> input.copyTo(output) }
            }
            return root
        }
    }
}
