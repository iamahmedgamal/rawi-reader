package com.iamahmedgamal.reader.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.googlecode.tesseract.android.TessBaseAPI
import com.iamahmedgamal.reader.extract.LineOrder
import com.iamahmedgamal.reader.extract.Ocr
import com.iamahmedgamal.reader.extract.OcrRepair
import com.iamahmedgamal.reader.extract.PageAlign
import com.iamahmedgamal.reader.extract.PageFlow
import com.iamahmedgamal.reader.extract.PageImage
import java.io.ByteArrayInputStream
import java.io.File

/**
 * Standalone Arabic OCR: an image or a PDF in, plain text out, all on the device.
 * Reuses the reader's pure OCR parts (lighting, line order, split-word repair, watermark and
 * page-number rules); reader files are not modified.
 */
object OcrTool {

    class OcrError(message: String) : Exception(message)

    /** A photo or scan (JPEG, PNG) as Arabic text, at a size the phone can hold. */
    fun image(ctx: Context, bytes: ByteArray): String {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) throw OcrError("cannot read this image")
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1600) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw OcrError("cannot read this image")
        val upright = upright(bytes, decoded)
        val text = bitmap(ctx, upright)
        if (upright !== decoded) decoded.recycle()
        upright.recycle()
        return finish(ctx, listOf(text))
    }

    /** A phone photo carries its rotation in EXIF; a sideways page reads as garbage, so apply it. */
    private fun upright(bytes: ByteArray, bmp: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            else -> return bmp
        }
        return runCatching { Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true) }.getOrDefault(bmp)
    }

    /** Up to [maxPages] pages of a PDF, rendered at reading resolution. */
    fun pdf(ctx: Context, bytes: ByteArray, maxPages: Int = 20): String {
        val f = File.createTempFile("rawi-ocr", ".pdf", ctx.cacheDir)
        try {
            f.writeBytes(bytes)
            val pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            val pages = ArrayList<String>()
            Ocr.Engine(ctx).use { eng ->
                for (i in 0 until minOf(renderer.pageCount, maxPages)) pages.add(eng.pageAndWords(renderer, i).text)
            }
            renderer.close(); pfd.close()
            return finish(ctx, pages)
        } finally {
            f.delete()
        }
    }

    /** The same single-pass word loop Ocr.Engine runs on a PDF page, here on a decoded image. */
    private fun bitmap(ctx: Context, src: Bitmap): String {
        val renderW = 1600
        val renderH = (renderW.toFloat() * src.height / src.width).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createScaledBitmap(src, renderW, renderH, true)
        val px = IntArray(renderW * renderH)
        bmp.getPixels(px, 0, renderW, 0, 0, renderW, renderH)
        PageImage.normalizeInPlace(px, renderW, renderH)
        bmp.setPixels(px, 0, renderW, 0, 0, renderW, renderH)

        val api = TessBaseAPI()
        check(api.init(Ocr.dataDir(ctx), "ara")) { throw OcrError("OCR model failed to load") }
        api.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
        api.setImage(bmp)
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
                if (word.isBlank() || (conf in 0f..Ocr.NOISE_CONF)) continue
                val box = runCatching { it.getBoundingRect(LV) }.getOrNull() ?: continue
                words.add(PageAlign.Word(word, box.left, box.top, box.right, box.bottom, conf))
                lineOf.add(line)
            } while (it.next(LV))
            it.delete()
        }
        val lines = words.indices.groupBy { lineOf[it] }
        val keep = lines.filter { (_, idx) -> idx.size > 2 || idx.map { words[it].conf }.average() >= Ocr.LINE_CONF }.keys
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
        }
        val text = if (words.isEmpty()) api.getUTF8Text().orEmpty() else sb.toString()
        api.recycle()
        bmp.recycle()
        return text
    }

    /** The reader's page rules over the tool's output: running watermarks, page numbers, OCR noise. */
    private fun finish(ctx: Context, pages: List<String>): String {
        val known = OcrRepair.dictionary(ctx).keys.mapTo(HashSet()) { PageFlow.key(it) }
        val cleaned = Ocr.dropWatermarks(pages, known).map { Ocr.clean(Ocr.dropPageLines(it)) }
        return cleaned.filter { it.isNotBlank() }.joinToString("\n\n")
    }
}
