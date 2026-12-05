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
    private val mark = Paint().apply { color = Color.argb(70, 255, 196, 0); style = Paint.Style.FILL }
    private val edge = Paint().apply {
        color = Color.argb(200, 200, 140, 0); style = Paint.Style.STROKE; strokeWidth = 3f
    }

    fun show(p: PageLayout.Page?, totalPages: Int, boxes: List<Rect>, d: Float) {
        page = p
        total = totalPages
        density = d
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
        body.textSize = BODY_SP * density
        number.textSize = 13f * density
        val lineH = if (p.lines.isEmpty()) 0f else p.lines.first().bottom - p.lines.first().top
        val fm = body.fontMetrics
        val baseline = -fm.ascent + (lineH - (fm.descent - fm.ascent)) / 2f
        for (l in p.lines) canvas.drawText(l.text, width - m, m + l.top + baseline, body)
        for (r in rects) {
            val box = RectF(r.left + m, r.top + m, r.right + m, r.bottom + m)
            canvas.drawRect(box, mark)
            canvas.drawRect(box, edge)
        }
        val digits = p.number.toString().map { if (it in '0'..'9') '٠' + (it - '0') else it }.joinToString("")
        canvas.drawText(digits, width / 2f, height - m * 0.55f, number)
    }

    companion object {
        /** Side margin of the column, in dp. A page needs margins to read as a page. */
        const val MARGIN_DP = 26f

        /** Reading size and leading of the body text, in sp/dp. */
        const val BODY_SP = 19f
        const val LINE_DP = 32f
    }
}
