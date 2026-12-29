package com.iamahmedgamal.reader.extract

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition

/**
 * Word boxes for a PDF that has a real text layer, the same shape the OCR path produces.
 *
 * A scanned book gets its boxes from Tesseract. A book that was made as a PDF rather than scanned has
 * its words in the file already, with a position each, so nothing has to be recognised: the stripper
 * hands back one TextPosition per glyph and the words are the glyphs between spaces. Same coordinate
 * space as the OCR boxes (PDF page points), so the page view draws both without knowing which it got.
 *
 * Not used for scans: a text layer on a scan is usually a poor OCR from whoever made it, and the
 * words it claims are not where the ink is.
 */
object PdfWords {

    private class Collector : PDFTextStripper() {
        val segments = ArrayList<List<TextPosition>>()
        override fun writeString(text: String, textPositions: List<TextPosition>) {
            // PDFTextStripper's default writes the actual text. Overriding without
            // calling it made getText() whitespace-only, discarding every collected box.
            if (textPositions.isNotEmpty()) segments.add(textPositions.toList())
            super.writeString(text, textPositions)
        }
    }

    /** The words of one 1-based page, in reading order, in PDF page points. */
    fun words(doc: PDDocument, page: Int): List<PageAlign.Word> {
        val c = Collector().apply {
            sortByPosition = true
            startPage = page
            endPage = page
        }
        val text = runCatching { c.getText(doc) }.getOrNull() ?: return emptyList()
        if (text.isBlank() || c.segments.isEmpty()) return emptyList()
        val out = ArrayList<PageAlign.Word>()
        val sb = StringBuilder()
        var left = 0f; var right = 0f; var top = 0f; var bottom = 0f
        var lastRight = Float.NaN
        fun flush() {
            if (sb.isNotEmpty()) {
                out.add(PageAlign.Word(sb.toString(), left.toInt(), top.toInt(), right.toInt(), bottom.toInt()))
                sb.setLength(0)
            }
            lastRight = Float.NaN
        }
        for (segment in c.segments) {
        for (g in segment) {
            val u = g.unicode ?: ""
            if (u.isBlank()) { flush(); continue }
            val x = g.xDirAdj
            val y = g.yDirAdj
            val w = g.widthDirAdj
            val h = g.heightDir
            // a gap wider than a space means a new word even when the file has no space glyph
            if (sb.isNotEmpty() && !lastRight.isNaN() && x - lastRight > h * 0.35f) flush()
            if (sb.isEmpty()) { left = x; top = y - h; right = x + w; bottom = y } else {
                left = minOf(left, x); right = maxOf(right, x + w)
                top = minOf(top, y - h); bottom = maxOf(bottom, y)
            }
            sb.append(u)
            lastRight = x + w
        }
        // PDFBox emits word/line-separated runs. Never fuse across segments.
        flush()
        }
        return out
    }
}
