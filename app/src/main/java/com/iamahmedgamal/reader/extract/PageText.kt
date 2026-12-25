package com.iamahmedgamal.reader.extract

/**
 * Pure page-text logic: no Android, no Tesseract, fully testable with the standalone compiler.
 * Ocr and Importer delegate here; nothing in this file may gain an Android import.
 */
object PageText {
    val pageLine = Regex("^[-–—\\s]*(صفحة|ص|Page|page)?\\s*[\\d٠-٩]+(\\s*(من|of|/)\\s*[\\d٠-٩]+)?[-–—\\s]*$")

    /** True when a sample of pages has (almost) no text layer. */
    fun looksScanned(extractedSample: String, pagesSampled: Int) =
        extractedSample.count { !it.isWhitespace() } < 40 * pagesSampled.coerceAtLeast(1)

    /**
     * How much of a page is real Arabic: the share of its words that are three or more Arabic letters, no
     * digits, and present in the app's own word list.
     *
     * Measured against eighteen real books, this is the only measure that separated readable pages from
     * noise, and its ceiling on genuine publisher text is about 0.65 rather than 1.0, because a frequency
     * list has no names and no archaic spellings. It is a relative measure, and the bands below are set
     * from that distribution rather than from a perfect score.
     */
    fun readableScore(page: String, dict: Set<String>): Double {
        val text = ArabicFix.normalize(page)
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val good = words.filter { w -> w.count { isArabicLetter(it) } >= 3 && w.none { it.isDigit() } }
        if (good.isEmpty()) return 0.0
        val hit = good.count { it.trim { c -> c in PUNCT } in dict }
        return hit.toDouble() / good.size
    }

    private const val PUNCT = "\u060C\u061B:\u061F!.,\u00AB\u00BB"

    private fun isArabicLetter(c: Char): Boolean =
        c in '\u0600'..'\u06FF' || c in '\u0750'..'\u077F'

    /**
     * What to do with a page, decided by its [readableScore].
     *
     * A score exactly on a line belongs to the band above it: 0.45 is normal, because the comparison is
     * >= for that band. The score is a heuristic over imperfect scans, and a good page wrongly called
     * approximate is content the reader is told to distrust, while a page sitting on the line is by
     * definition the least obviously bad page in the book. No other threshold moves to make a book land
     * where a person expected it.
     */
    enum class Quality {
        /** Not text at all: excluded from playback, and the page says so. */
        NOT_TEXT,
        /** Plays, with one visible line saying the text is approximate. */
        APPROXIMATE,
        /** Normal: no note. */
        NORMAL,
    }

    fun quality(score: Double): Quality = when {
        score < 0.15 -> Quality.NOT_TEXT
        score < 0.45 -> Quality.APPROXIMATE
        else -> Quality.NORMAL
    }

    /**
     * A page the guard could not read is still a page of the book, so it keeps its place in the text as a
     * line of its own instead of vanishing: a missing page is a lie by omission, and a page that is
     * silently gone moves every sentence after it. The line carries the page number and the band and
     * nothing a person reads. The reader turns it into a sentence in the reader's language when it paints,
     * so the wording lives in one copy file and changing it is a change of one line.
     */
    private const val MARK = '\u0001'
    private const val APPROX = 'a'
    private const val NO_TEXT = 'n'

    fun markLine(page: Int, kind: Quality): String =
        "$MARK" + (if (kind == Quality.APPROXIMATE) APPROX else NO_TEXT) + page

    fun isMark(line: String): Boolean = line.isNotEmpty() && line[0] == MARK

    fun markKind(line: String): Quality = if (line.getOrNull(1) == APPROX) Quality.APPROXIMATE else Quality.NOT_TEXT

    fun markPage(line: String): Int = line.drop(2).filter { it.isDigit() }.toIntOrNull() ?: 0

    /**
     * One page through the guard. A page in the middle band keeps its text and gains a line saying the
     * reading is approximate; a page below the bottom line keeps only the line, because there is nothing
     * to play and pretending otherwise is the app speaking words the book does not contain.
     */
    fun guardPage(page: String, dict: Set<String>, pageNumber: Int): String =
        when (val q = quality(readableScore(page, dict))) {
            Quality.NORMAL -> page
            Quality.APPROXIMATE -> markLine(pageNumber, q) + "\n" + page
            Quality.NOT_TEXT -> markLine(pageNumber, q)
        }

    /** One page as the extractor hands it over: its joined text, and whether its font lost the alphabet. */
    data class Page(
        val text: String,
        val alphabetLost: Boolean = false,
        /** The PDF text layer supplied this page; Arabic OCR dictionary scores do not measure English. */
        val trustedTextLayer: Boolean = false,
        /** Confidence band from the dedicated English OCR engine, not the Arabic dictionary. */
        val englishOcrQuality: Quality? = null,
        /** Visual evidence of an uncovered ink row; warn, never use it to discard recognised text. */
        val possibleMissingRows: Boolean = false,
    )

    private fun quality(page: Page, dict: Set<String>): Quality {
        if (page.alphabetLost || page.text.none { it.isLetter() }) return Quality.NOT_TEXT
        // A text-layer PDF containing English or Latin-heavy bilingual prose is not an Arabic OCR
        // sample. The Arabic dictionary would give every such page a zero and delete its words.
        // Only bypass the Arabic score for an actual text layer, never for raw OCR guesses.
        if (page.englishOcrQuality != null) return page.englishOcrQuality
        if (page.trustedTextLayer) {
            val latin = page.text.count { it.isLetter() && Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN }
            val letters = page.text.count { it.isLetter() }
            if (latin * 2 >= letters) return Quality.NORMAL
        }
        return quality(readableScore(page.text, dict))
    }

    /**
     * A run of pages after the guard: each page's guarded text, the same pages joined for the chapterer,
     * and how many pages the guard could not read. Both import paths count from here, so the number the
     * reader is shown cannot drift between the PDF text layer and the OCR pass.
     */
    data class Guarded(val pages: List<String>, val text: String, val unreadable: Int, val approximate: Int)

    /**
     * Every page through one guard, in page order. A page whose font lost its alphabet has no text to
     * score, and the scorer would call its other script readable: it keeps its line like any other page
     * the guard cannot read.
     */
    fun guardPages(pages: List<Page>, dict: Set<String>, firstPage: Int = 1): Guarded {
        var unreadable = 0
        var approximate = 0
        val out = pages.mapIndexed { i, p ->
            val n = firstPage + i
            val originalQuality = quality(p, dict)
            val guardedQuality = if (p.possibleMissingRows && originalQuality == Quality.NORMAL) Quality.APPROXIMATE else originalQuality
            when (val q = guardedQuality) {
                Quality.NORMAL -> p.text
                Quality.APPROXIMATE -> { approximate++; markLine(n, q) + "\n" + p.text }
                Quality.NOT_TEXT -> { unreadable++; markLine(n, q) }
            }
        }
        return Guarded(out, out.joinToString("\n\n"), unreadable, approximate)
    }

    /**
     * Replaces the guard's lines with the sentence a reader sees, in the reader's own language. The page
     * number goes with the band: a notice that only says the text is unclear leaves the reader wondering
     * which page went missing, and a book is long enough that they will not scroll back to find out.
     */
    fun withMarkNotices(text: String, notice: (Quality, Int) -> String): String {
        if (text.none { it == MARK }) return text
        return text.lines().joinToString("\n") { line ->
            val t = line.trim()
            if (isMark(t)) notice(markKind(t), markPage(t)) else line
        }
    }

    /** Removes lines that are only a page number ("12", "صفحة ١٢", "Page 4 of 20"). */
    fun dropPageLines(page: String): String = page.lines().filter { !pageLine.matches(it.trim()) }.joinToString("\n")

    /** Drops running headers, footers and watermarks. Delegates to [PageFlow]. */
    fun dropRepeatedEdges(pages: List<String>): List<String> = PageFlow.dropWatermarks(pages)

    /** PDF lines wrap mid-sentence; merge them back unless the line ends a sentence or is a heading. */
    fun joinWrappedLines(s: String): String {
        val sb = StringBuilder()
        for (line in s.lines()) {
            val t = line.trim()
            if (t.isEmpty()) { sb.append("\n\n"); continue }
            if (Text.headingRx.matches(t)) { if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append("\n"); sb.append(t).append("\n"); continue }
            if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append(' ')
            sb.append(t)
            if (Regex("[.!?؟:…]$").containsMatchIn(t) && t.length < 60) sb.append("\n")
        }
        return sb.toString()
    }

    /** Turn raw OCR output for a page range into clean reading text. Delegates to [PageFlow]. */
    fun cleanOcr(raw: String): String = PageFlow.cleanOcr(raw)
}
