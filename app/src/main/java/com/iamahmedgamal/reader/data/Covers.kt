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
                limit: Int = PER_LAUNCH): List<String> = ids.filter { hasScan(it) && !hasCover(it) }.take(limit)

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
