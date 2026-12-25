package com.iamahmedgamal.reader.extract

/** A conservative *warning*, not a second OCR engine or proof of completeness. A visual scan with
 * substantial separated ink rows that the engine did not recognise may have missing prose. A dark
 * illustration or a missed word inside an otherwise recognised line cannot be reliably classified;
 * the original PDF and all existing recognised text remain available even when this warns. */
object OcrCoverage {
    data class Band(val top: Int, val bottom: Int)

    fun inkBands(px: IntArray, width: Int, height: Int): List<Band> {
        if (width < 100 || height < 100 || px.size.toLong() != width.toLong() * height) return emptyList()
        val minInk = maxOf(12, (width * .012).toInt())
        val bands = ArrayList<Band>()
        var start = -1
        var last = -1
        fun finish() {
            if (start < 0) return
            val bottom = last + 1
            // Ignore specks and tall blocks (photos, charts, margins). Rows only: never infer columns.
            if (bottom - start in 7..minOf(120, (height * .08).toInt())) bands.add(Band(start, bottom))
        }
        for (y in 0 until height) {
            var count = 0
            for (x in 0 until width) if (PageImage.luma(px[y * width + x]) < 175) count++
            if (count < minInk || count > width * .65) continue
            if (start < 0 || y - last > 13) {
                finish()
                start = y
            }
            last = y
        }
        finish()
        return bands
    }

    /** Both sets use rendered-pixel coordinates. At least three separated ink rows and a recognised
     * row establish a candidate page of prose; an uncovered whole row is grounds for caution. */
    fun possibleMissingRows(ink: List<Band>, recognised: List<Band>): Boolean {
        if (ink.size < 3 || recognised.isEmpty()) return false
        fun covered(b: Band): Boolean = recognised.any { r ->
            minOf(b.bottom, r.bottom) - maxOf(b.top, r.top) >= (b.bottom - b.top) * .25
        }
        return ink.any(::covered) && ink.any { !covered(it) }
    }
}
