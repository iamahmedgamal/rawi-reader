package com.iamahmedgamal.reader.tools

import com.iamahmedgamal.reader.extract.ArabicFix
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * PDF tools, all local: bytes in, bytes out, no uploads, no network. Every function works on the
 * shipped pdfbox-android engine and on the JVM PDFBox in the tests (see PdfEngine.kt).
 */
object PdfTools {

    class PdfError(message: String) : Exception(message)

    private fun open(pdf: ByteArray, password: String = ""): PdfDoc = try {
        if (password.isEmpty()) PdfDoc.load(pdf) else PdfDoc.load(pdf, password)
    } catch (e: Exception) {
        throw PdfError("cannot open this PDF" + if (password.isEmpty()) "" else " with this password")
    }

    private fun save(doc: PdfDoc): ByteArray {
        val out = ByteArrayOutputStream()
        doc.save(out)
        return out.toByteArray()
    }

    fun pageCount(pdf: ByteArray): Int = open(pdf).use { it.numberOfPages }

    /** One PDF out of many, in the order given. */
    fun merge(pdfs: List<ByteArray>): ByteArray {
        if (pdfs.isEmpty()) throw PdfError("nothing to merge")
        val target = PdfDoc()
        val sources = ArrayList<PdfDoc>()
        try {
            for (bytes in pdfs) {
                val src = open(bytes)
                sources.add(src)
                for (i in 0 until src.numberOfPages) target.importPage(src.getPage(i))
            }
            return save(target)
        } finally {
            target.close(); for (s in sources) s.close()
        }
    }

    /** "1-3, 5, 8-9" (either digit kind) into 1-based inclusive ranges, checked against [max]. */
    fun parseRanges(s: String, max: Int): List<IntRange> {
        val out = ArrayList<IntRange>()
        for (tok in TextTools.digitsToWestern(s).split(',', '،')) {
            val t = tok.trim(); if (t.isEmpty()) continue
            val dash = t.indexOf('-')
            val a: Int; val b: Int
            if (dash < 0) { a = t.toIntOrNull() ?: throw PdfError("bad pages: $t"); b = a }
            else {
                a = t.substring(0, dash).trim().toIntOrNull() ?: throw PdfError("bad pages: $t")
                b = t.substring(dash + 1).trim().toIntOrNull() ?: throw PdfError("bad pages: $t")
            }
            if (a < 1 || b > max || a > b) throw PdfError("range $t is outside 1..$max")
            out.add(a..b)
        }
        if (out.isEmpty()) throw PdfError("no pages given")
        return out
    }

    /**
     * Pulls page ranges out, one new PDF per range. Pages are 1-based, ranges inclusive:
     * split(pdf, listOf(1..3, 7..7)) gives a 3-page PDF and a one-page PDF (page 7).
     */
    fun split(pdf: ByteArray, ranges: List<IntRange>): List<ByteArray> {
        if (ranges.isEmpty()) throw PdfError("no ranges given")
        val src = open(pdf)
        try {
            val n = src.numberOfPages
            val out = ArrayList<ByteArray>()
            for (r in ranges) {
                if (r.first < 1 || r.last > n || r.first > r.last) throw PdfError("range $r is outside this PDF's $n pages")
                val part = PdfDoc()
                for (p in r) part.importPage(src.getPage(p - 1))
                out.add(save(part)); part.close()
            }
            return out
        } finally {
            src.close()
        }
    }

    /**
     * Removes the password/permission lock. Opens with [password] (the user password, or the owner
     * password) and saves a copy with no encryption. A PDF locked with an empty user password
     * (owner-restricted only) opens and unlocks with no password at all.
     */
    fun unlock(pdf: ByteArray, password: String = ""): ByteArray {
        val doc = open(pdf, password)
        doc.use {
            it.isAllSecurityToBeRemoved = true
            return save(it)
        }
    }

    /** The text layer of the whole PDF, visual-order Arabic repaired the way the reader does it. */
    fun extractText(pdf: ByteArray): String {
        val doc = open(pdf)
        doc.use {
            val stripper = PdfStripper().apply { sortByPosition = true }
            return ArabicFix.fix(stripper.getText(it))
        }
    }

    /** A4 in points. */
    private val A4 = PdfRectangle.A4

    /** Scale [w]x[h] to fit inside [maxW]x[maxH], keeping the aspect ratio. Returns w, h, x, y (centered). */
    fun fitInto(w: Float, h: Float, maxW: Float, maxH: Float): FloatArray {
        val s = minOf(maxW / w, maxH / h)
        val nw = w * s; val nh = h * s
        return floatArrayOf(nw, nh, (maxW - nw) / 2f, (maxH - nh) / 2f)
    }

    /** One A4 page per image (JPEG, PNG), the picture centered and scaled to fit. */
    fun imagesToPdf(images: List<ByteArray>): ByteArray {
        if (images.isEmpty()) throw PdfError("no images given")
        val doc = PdfDoc()
        doc.use {
            for ((i, bytes) in images.withIndex()) {
                val img = try { PdfImage.createFromByteArray(it, bytes, "img$i") }
                    catch (e: Exception) { throw PdfError("image ${i + 1} cannot be read") }
                val page = PdfPage(A4)
                it.addPage(page)
                val (w, h, x, y) = fitInto(img.width.toFloat(), img.height.toFloat(), A4.width, A4.height)
                PdfContentStream(it, page).use { cs -> cs.drawImage(img, x, y, w, h) }
            }
            return save(it)
        }
    }

    /**
     * Light compression, no quality loss: every page's content stream is rewritten deflate-compressed
     * (scanned-book PDFs often store it raw), and metadata, thumbnails and embedded files are dropped.
     * Images are not re-encoded, so a PDF that is mostly pictures barely shrinks; the screen says so.
     */
    fun compressLight(pdf: ByteArray): ByteArray {
        val doc = open(pdf)
        doc.use {
            for (page in it.pages) {
                val decoded = page.contents?.readBytes() ?: continue
                val packed = PdfStream(it, ByteArrayInputStream(decoded), PdfCosName.FLATE_DECODE)
                page.setContents(packed)
            }
            it.documentCatalog.metadata = null
            it.documentInformation = PdfDocInfo()
            return save(it)
        }
    }
}
