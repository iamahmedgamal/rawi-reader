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

/**
 * The page surface: draws one PDF page and paints the boxes of the sentence being read.
 *
 * Plain Android View on purpose (no Compose, no extra dependency): the reader UI hosts it with
 * AndroidView. Rendering is cached one page at a time and released when the page changes, which is
 * what keeps a 300-page book from holding hundreds of bitmaps.
 *
 * Boxes come from extract/PageBoxes (stored at import) and are scaled from PDF page pixels to the
 * drawn bitmap, so highlighting works at any width. A page with no boxes still renders.
 */
class PageView(context: Context) : View(context) {

    private var pdf: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private var bitmap: Bitmap? = null
    private var pageIndex = -1
    private var openFile: File? = null
    private val rects = ArrayList<RectF>()
    private val highlight = Paint().apply {
        color = Color.argb(70, 255, 196, 0)
        style = Paint.Style.FILL
    }
    private val edge = Paint().apply {
        color = Color.argb(140, 200, 140, 0)
        style = Paint.Style.STROKE
        strokeWidth = 2f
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
        bitmap?.recycle(); bitmap = null
        runCatching { renderer?.close() }; renderer = null
        runCatching { pdf?.close() }; pdf = null
        pageIndex = -1
        openFile = null
        rects.clear()
    }

    /** Shows a 1-based page. Re-renders only when the page actually changes. */
    fun showPage(page: Int) {
        val r = renderer ?: return
        if (r.pageCount <= 0) return
        val index = (page - 1).coerceIn(0, r.pageCount - 1)
        if (index == pageIndex && bitmap != null) return
        runCatching {
            r.openPage(index).use { p ->
                val w = (p.width * 2).coerceAtLeast(600) // 2x for crisp text on high-density screens
                val h = (p.height.toFloat() * w / p.width).toInt()
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap?.recycle()
                bitmap = bmp
                pageIndex = index
                requestLayout()
                invalidate()
            }
        }
    }

    /** Boxes in PDF page pixels (as stored at import); scaled to the drawn bitmap when drawn. */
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
        if (bmp == null) { setMeasuredDimension(availW.toInt(), 1); return }
        val availH = MeasureSpec.getSize(heightMeasureSpec).toFloat()
        val scale = minOf(availW / bmp.width, if (availH > 1f) availH / bmp.height else Float.MAX_VALUE)
        setMeasuredDimension((bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1))
    }

    override fun onDraw(canvas: Canvas) {
        val bmp = bitmap ?: return
        canvas.drawBitmap(bmp, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), null)
        val sx = width.toFloat() / bmp.width
        val sy = height.toFloat() / bmp.height
        for (r in rects) {
            val scaled = RectF(r.left * sx, r.top * sy, r.right * sx, r.bottom * sy)
            canvas.drawRect(scaled, highlight)
            canvas.drawRect(scaled, edge)
        }
    }

    override fun onDetachedFromWindow() {
        close()
        super.onDetachedFromWindow()
    }
}
