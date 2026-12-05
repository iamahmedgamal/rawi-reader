package com.iamahmedgamal.reader.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File

/**
 * A book's cover is the first page of the scan, rendered once and kept.
 *
 * It goes in the app's own files directory, never the cache: Android clears caches whenever it wants
 * storage, and a shelf that quietly loses its covers a month later is worse than one that never had them.
 *
 * Rendering happens off the main thread and after the import has already finished, because import speed is
 * what made him distrust the app in the first place. Until a cover lands the shelf shows the drawn one.
 */
object Covers {

    /** How many covers one launch renders. The rest wait for the next launch rather than a long first run. */
    const val PER_LAUNCH = 4

    /** The books that have a scan and no cover yet, in shelf order, capped at [limit]. */
    fun missing(ids: List<String>, hasScan: (String) -> Boolean, hasCover: (String) -> Boolean,
                failed: (String) -> Boolean = { false }, limit: Int = PER_LAUNCH): List<String> =
        Library.coversToRender(ids, hasScan, hasCover, failed, limit)

    /**
     * How much paper a page is, 0..255, from a coarse sample of its pixels.
     *
     * A page 1 is often a title page: mostly paper with the title low or centred. Cropped to a shelf cell
     * that is a white rectangle, which looks exactly like a cover that failed to load. The tone is what
     * lets the shelf keep the drawn title over the image instead of showing blank margin.
     */
    fun tone(samples: IntArray): Double {
        if (samples.isEmpty()) return 255.0
        var sum = 0.0
        for (px in samples) {
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            sum += 0.2126 * r + 0.7152 * g + 0.0722 * b
        }
        return sum / samples.size
    }

    /** What the shelf should do with a rendered page, decided by how much ink is on it. */
    enum class Style {
        /** Enough ink to stand on its own as a cover. */
        IMAGE,
        /** A title page: the page shows, with the drawn title over the bottom of it. */
        IMAGE_WITH_TITLE,
        /** Almost pure paper. A white page is not a cover at all, so the drawn one is the honest answer. */
        DRAWN,
    }

    /** A page with almost no ink on it: the title has to be drawn over it, or the cell is an empty box. */
    fun mostlyPaper(tone: Double): Boolean = tone >= 216.0

    /**
     * Which of the three the shelf shows for a page of this tone.
     *
     * Near pure white the page is not a cover: a white rectangle with a hairline reads as a failed load
     * however the title is drawn on it, while the drawn cover reads as a book. So that case keeps the
     * drawn cover and drops the image rather than layering one on the other.
     */
    fun style(tone: Double): Style = when {
        tone >= 250.0 -> Style.DRAWN
        tone >= 216.0 -> Style.IMAGE_WITH_TITLE
        else -> Style.IMAGE
    }

    /** Render page 1 of [pdf] into [out]. Returns the written file, or null if it could not be rendered. */
    fun render(pdf: File, out: File, width: Int = 480): File? = runCatching {
        if (out.isFile) return out
        if (!pdf.isFile || !pdf.canRead()) return null
        out.parentFile?.mkdirs()
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                if (r.pageCount <= 0) return null
                r.openPage(0).use { page ->
                    if (page.width <= 0 || page.height <= 0) return null
                    val h = (width.toFloat() * page.height / page.width).toInt().coerceIn(1, 4 * width)
                    val bmp = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888)
                    // a PDF page renders onto transparency where it is blank, which saves as black
                    Canvas(bmp).drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }
                    bmp.recycle()
                }
            }
        }
        out.takeIf { it.isFile }
    }.getOrNull()
}
