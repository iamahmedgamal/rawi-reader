package com.iamahmedgamal.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.view.View
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * The page surface: draws one PDF page and paints the box of the word being read.
 *
 * Plain Android View on purpose (no Compose, no extra dependency): the reader UI hosts it with
 * AndroidView. Rendering is cached one page at a time and released when the page changes, which is
 * what keeps a 300-page book from holding hundreds of bitmaps.
 *
 * Two things the page owes the reader, both learned from his own scans:
 *  - it fills the reading area. The page keeps its aspect and takes the largest size that fits, so on
 *    a phone it fills the height and takes the width it needs. Filling the width instead letterboxed
 *    it into the middle of the screen.
 *  - the scan's own white border is trimmed off. A scanned page carries a wide paper margin around
 *    the ink; left in, it is what actually steals the screen. The boxes are moved by the same crop,
 *    so the marker stays on the word.
 *
 * Boxes come from extract/PageBoxes, in PDF page points, whether they were recognised (OCR) or read
 * from a text layer, so both draw the same way. A page with no boxes still renders.
 *
 * Rendering happens on one background thread, not on the UI thread. A 300 dpi page is up to 8,000,000
 * pixels: drawing it and then walking every pixel to find the ink border took the UI thread for the
 * length of a page turn, which is a visible stall on a scan. The render thread owns the PdfRenderer
 * (it is not thread safe, and one thread means renders and the close are ordered), and a generation
 * number drops a render that a newer page request has already made pointless. What is drawn is
 * unchanged: same bitmap, same trim, same marker.
 */
class PageView(context: Context) : View(context) {

    private var pdf: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private var bitmap: Bitmap? = null
    private var pageIndex = -1
    private var openFile: File? = null
    private val rects = ArrayList<RectF>()

    /** Width and height of the drawn page in PDF points, after the border trim. */
    private var pageW = 0f
    private var pageH = 0f

    /** Where the trim started, in PDF points: boxes are relative to the full page. */
    private var cropX = 0f
    private var cropY = 0f

    /** The page being rendered right now, so a repeat request does not queue the same work twice. */
    private var requested = -1

    /** Bumped on every new request and on close: a finished render older than this is thrown away. */
    private var gen = 0

    private var worker: ExecutorService? = null

    private val highlight = Paint().apply {
        color = Color.argb(70, 255, 196, 0)
        style = Paint.Style.FILL
    }
    private val edge = Paint().apply {
        color = Color.argb(140, 200, 140, 0)
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    /** The one background thread that touches the PdfRenderer: renders and closes are ordered on it. */
    private fun worker(): ExecutorService = synchronized(this) {
        worker ?: Executors.newSingleThreadExecutor { r -> Thread(r, "page-render").apply { isDaemon = true } }
            .also { worker = it }
    }

    /** Opens the book's PDF once; call with null when leaving the reader. */
    fun open(pdfFile: File?) {
        if (pdfFile != null && pdfFile == openFile && renderer != null) return
        close()
        if (pdfFile == null || !pdfFile.exists()) return
        runCatching {
            val fd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            pdf = fd
            renderer = PdfRenderer(fd)
            openFile = pdfFile
        }
    }

    fun close() {
        val oldRenderer: PdfRenderer?
        val oldPdf: ParcelFileDescriptor?
        val w: ExecutorService?
        synchronized(this) {
            gen++
            requested = -1
            oldRenderer = renderer
            oldPdf = pdf
            renderer = null
            pdf = null
            openFile = null
            w = worker
            worker = null
        }
        bitmap?.recycle(); bitmap = null
        pageIndex = -1
        pageW = 0f; pageH = 0f; cropX = 0f; cropY = 0f
        rects.clear()
        // the native page and the file descriptor are closed on the render thread, after any render
        // already in flight there: closing them on the UI thread would wait for that render instead
        if (w != null) {
            w.execute {
                runCatching { oldRenderer?.close() }
                runCatching { oldPdf?.close() }
            }
            w.shutdown()
        }
    }

    /** Shows a 1-based page. Re-renders only when the page actually changes. */
    fun showPage(page: Int) {
        val index: Int
        val g: Int
        synchronized(this) {
            val r = renderer ?: return
            if (r.pageCount <= 0) return
            index = (page - 1).coerceIn(0, r.pageCount - 1)
            if (!PageRender.needed(index, pageIndex, requested, bitmap != null)) return
            requested = index
            gen++
            g = gen
        }
        worker().execute {
            val out = runCatching { renderPage(index) }.getOrNull()
            post { publish(g, out) }
        }
    }

    /** Everything one render produces, handed back to the UI thread as a finished value. */
    private class Rendered(val bmp: Bitmap, val index: Int, val pageW: Float, val pageH: Float, val cropX: Float, val cropY: Float)

    /** Runs on the render thread. Returns null when the view was closed or the page could not be drawn. */
    private fun renderPage(index: Int): Rendered? {
        val r = synchronized(this) { renderer } ?: return null
        return r.openPage(index).use { p ->
            // 2x for crisp text, but capped: a 300 dpi A4 page at 2x is 139 MB of bitmap and would
            // crash the app on the one book most likely to be a scan
            val size = com.iamahmedgamal.reader.extract.PageTrim.fit(p.width, p.height)
            val w = size[0]
            val h = size[1]
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE)
            p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            val scale = w.toFloat() / p.width
            val ink = inkBounds(bmp)
            val shown = if (ink != null) Bitmap.createBitmap(bmp, ink[0], ink[1], ink[2] - ink[0], ink[3] - ink[1]) else bmp
            if (shown !== bmp) bmp.recycle()
            Rendered(
                bmp = shown,
                index = index,
                pageW = shown.width / scale,
                pageH = shown.height / scale,
                cropX = (ink?.get(0) ?: 0) / scale,
                cropY = (ink?.get(1) ?: 0) / scale,
            )
        }
    }

    /** Back on the UI thread: keep the finished page unless a newer request or a close came first. */
    private fun publish(g: Int, out: Rendered?) {
        val keep: Boolean
        synchronized(this) {
            keep = out != null && PageRender.keep(g, gen, renderer != null)
            if (!keep) requested = -1
        }
        if (!keep) { out?.bmp?.recycle(); return }
        bitmap?.recycle()
        bitmap = out!!.bmp
        pageIndex = out.index
        pageW = out.pageW
        pageH = out.pageH
        cropX = out.cropX
        cropY = out.cropY
        synchronized(this) { requested = -1 }
        requestLayout()
        invalidate()
    }

    /** Boxes in PDF page points (as stored at import), moved by the trim and scaled to the drawn page. */
    fun setHighlight(boxes: List<Rect>) {
        rects.clear()
        for (b in boxes) rects.add(RectF(b))
        invalidate()
    }

    /**
     * The page takes the largest size that fits, keeping its aspect: on a phone that is the full
     * height with the width the page needs. Filling the width instead left the page letterboxed into
     * the middle of the screen, which is not a reading surface.
     */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val bmp = bitmap
        val availW = MeasureSpec.getSize(widthMeasureSpec).toFloat()
        val availH = MeasureSpec.getSize(heightMeasureSpec).toFloat()
        // nothing rendered yet (the first page of a book, or a page still on the render thread): take the
        // whole reading area, which is where the page will sit anyway. Collapsing to a line here made the
        // panel jump when the page arrived.
        if (bmp == null) { setMeasuredDimension(availW.toInt(), if (availH > 1f) availH.toInt() else 1); return }
        val scale = minOf(availW / bmp.width, if (availH > 1f) availH / bmp.height else Float.MAX_VALUE)
        setMeasuredDimension((bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1))
    }

    override fun onDraw(canvas: Canvas) {
        val bmp = bitmap ?: return
        canvas.drawBitmap(bmp, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), null)
        if (pageW <= 0f || pageH <= 0f) return
        val sx = width / pageW
        val sy = height / pageH
        for (r in rects) {
            val scaled = RectF((r.left - cropX) * sx, (r.top - cropY) * sy, (r.right - cropX) * sx, (r.bottom - cropY) * sy)
            canvas.drawRect(scaled, highlight)
            canvas.drawRect(scaled, edge)
        }
    }

    override fun onDetachedFromWindow() {
        close()
        super.onDetachedFromWindow()
    }

    companion object {
        /** Paper brightness below this counts as ink for the border trim. */
        private const val INK_LEVEL = 235

        /** Kept around the ink so ascenders and descenders are never clipped. */
        private const val PAD = 6

        /** The ink's bounding box in bitmap pixels, or null when the page should be left alone. */
        fun inkBounds(bmp: Bitmap): IntArray? {
            val w = bmp.width
            val h = bmp.height
            if (w < 8 || h < 8) return null
            val row = IntArray(w)
            return com.iamahmedgamal.reader.extract.PageTrim.bounds(w, h) { x, y ->
                if (x == 0) bmp.getPixels(row, 0, w, 0, y, w, 1)
                val c = row[x]
                ((((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8) <
                    com.iamahmedgamal.reader.extract.PageTrim.INK_LEVEL
            }
        }
    }
}
