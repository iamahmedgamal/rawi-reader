package com.iamahmedgamal.reader

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import com.iamahmedgamal.reader.pager.PageLayout

/**
 * A page we lay out ourselves, for everything that has no page image to show: EPUB, Word, and a PDF
 * whose text is real rather than scanned.
 *
 * It is a page, not a paragraph: the column has margins, the lines are set at a reading size with
 * leading between them, and the page number sits at the foot. The marker is drawn from the same word
 * boxes the layout produced, so what the voice says and what the page shows come from one measurement.
 */
class TextPageView(context: Context) : View(context) {

    private var page: PageLayout.Page? = null
    private var total = 0
    private var density = 3f
    private var fontScale = 1f
    private var rtl = true
    private val rects = ArrayList<RectF>()

    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(32, 30, 27)
        typeface = Typeface.create("serif", Typeface.NORMAL)
        textAlign = Paint.Align.RIGHT
    }
    private val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(120, 112, 100)
        typeface = Typeface.create("serif", Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
    }
    // A rule under the word, not a box over it: a filled block behind Arabic letters costs them their
    // readability at small sizes and at large ones, and the word being spoken has to stay legible
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(215, 176, 96, 40); style = Paint.Style.FILL
    }

    fun show(p: PageLayout.Page?, totalPages: Int, boxes: List<Rect>, d: Float, fs: Float,
             rtl: Boolean, ink: Int, pageNumberInk: Int, accent: Int) {
        page = p
        this.rtl = rtl
        body.color = ink
        body.textAlign = if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT
        number.color = pageNumberInk
        mark.color = accent
        total = totalPages
        density = d
        fontScale = fs
        rects.clear()
        for (b in boxes) rects.add(RectF(b))
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val p = page ?: return
        val m = MARGIN_DP * density
        // the phone's text size is part of the reading size: the layout measured at this size, so the page
        // paints at this size, and the boxes it hands us are in the same pixels
        body.textSize = BODY_SP * density * fontScale
        number.textSize = 13f * density * fontScale
        val lineH = if (p.lines.isEmpty()) 0f else p.lines.first().bottom - p.lines.first().top
        val fm = body.fontMetrics
        val baseline = -fm.ascent + (lineH - (fm.descent - fm.ascent)) / 2f
        val lineStart = if (rtl) width - m else m
        for (l in p.lines) canvas.drawText(l.text, lineStart, m + l.top + baseline, body)
        for (r in rects) {
            val box = RectF(r.left + m, r.top + m, r.right + m, r.bottom + m)
            val h = 2.5f * density
            canvas.drawRoundRect(RectF(box.left, box.bottom - h * 1.6f, box.right, box.bottom - h * 0.6f),
                h / 2f, h / 2f, mark)
        }
        // This is the app's own page count, not a number printed in the book, so it is chrome and it
        // reads in the same digits as the chapter line and the speed chip: Latin. A printed mushaf page
        // number would be a different thing - that one belongs to the page, not to the app.
        canvas.drawText(p.number.toString(), width / 2f, height - m * 0.55f, number)
    }

    companion object {
        /** Side margin of the column, in dp. A page needs margins to read as a page. */
        const val MARGIN_DP = 26f

        /** Reading size and leading of the body text, in sp/dp. */
        const val BODY_SP = 19f
        const val LINE_DP = 32f
    }
}
