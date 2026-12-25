package com.iamahmedgamal.reader.extract

/** A conservative *warning*, not a second OCR engine or proof of completeness. A visual scan with
 * substantial separated ink rows that the engine did not recognise may have missing prose. A dark
 * illustration or a missed word inside an otherwise recognised line cannot be reliably classified;
 * the original PDF and all existing recognised text remain available even when this warns. */
object OcrCoverage {
    data class Band(val top: Int, val bottom: Int)

    data class Region(val left: Int, val top: Int, val right: Int, val bottom: Int)

    fun inkBands(px: IntArray, width: Int, height: Int): List<Band> = inkBands(px, width, height, 0, width)

    private fun inkBands(px: IntArray, width: Int, height: Int, left: Int, right: Int): List<Band> {
        if (right - left < 100 || height < 100 || px.size.toLong() != width.toLong() * height) return emptyList()
        val minInk = maxOf(12, ((right - left) * .012).toInt())
        val bands = ArrayList<Band>()
        var start = -1
        var last = -1
        fun finish() {
            if (start < 0) return
            val bottom = last + 1
            // Ignore specks and tall blocks (photos, charts, margins). The row tests alone never infer columns.
            if (bottom - start in 7..minOf(120, (height * .08).toInt())) bands.add(Band(start, bottom))
        }
        for (y in 0 until height) {
            var count = 0
            for (x in left until right) if (PageImage.luma(px[y * width + x]) < 175) count++
            if (count < minInk || count > (right - left) * .65) continue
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

    /** Strong blank-gutter evidence is enough to check each column independently for warnings.
     * Require a central strip with no dark ink, at least three rows each side, and at least two
     * shared row heights; never reorder or split a recognised page on this basis. */
    fun inkRegions(px: IntArray, width: Int, height: Int): List<Region> {
        val full = inkBands(px, width, height)
        fun whole() = full.map { Region(0, it.top, width, it.bottom) }
        if (full.size < 3) return whole()
        val lo = width / 4; val hi = width * 3 / 4
        val dark = BooleanArray(hi - lo)
        // Early-exit a column at the first ink pixel. A single ink crossing invalidates that x.
        for (x in lo until hi) for (y in 0 until height) {
            if (PageImage.luma(px[y * width + x]) < 175) { dark[x - lo] = true; break }
        }
        var bestLen = 0; var bestEnd = 0; var run = 0
        for (i in dark.indices) {
            run = if (dark[i]) 0 else run + 1
            if (run > bestLen) { bestLen = run; bestEnd = i + 1 }
        }
        if (bestLen < maxOf(30, width / 20)) return whole()
        val gutter = lo + bestEnd - bestLen / 2
        val left = inkBands(px, width, height, 0, gutter)
        val right = inkBands(px, width, height, gutter, width)
        if (left.size < 3 || right.size < 3) return whole()
        val paired = left.count { a -> right.any { b -> minOf(a.bottom,b.bottom) - maxOf(a.top,b.top) >= minOf(a.bottom-a.top,b.bottom-b.top)*.5 } }
        if (paired < 2) return whole()
        return left.map { Region(0,it.top,gutter,it.bottom) } + right.map { Region(gutter,it.top,width,it.bottom) }
    }

    fun possibleMissingRegions(ink: List<Region>, recognised: List<Region>): Boolean {
        if (ink.size < 3 || recognised.isEmpty()) return false
        fun covered(b: Region): Boolean = recognised.any { r ->
            minOf(b.right,r.right) > maxOf(b.left,r.left) &&
                minOf(b.bottom,r.bottom) - maxOf(b.top,r.top) >= (b.bottom-b.top)*.25
        }
        return ink.any(::covered) && ink.any { !covered(it) }
    }
}
