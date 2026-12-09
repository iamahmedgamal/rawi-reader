package com.iamahmedgamal.reader.extract

/**
 * Turns the raw text of a scanned page into continuous reading text.
 *
 * Pure on purpose: no Android, no Tesseract, so every rule here runs in the local test harness
 * against real OCR output captured from a sample book.
 *
 * Four things go wrong on a scanned Arabic page, and each has one job here:
 *  - a site watermark ("t.me/AdamLibrary ©") stands on every page and gets read out as part of a sentence
 *        -> [dropWatermarks]
 *  - Tesseract's English model invents Latin words ("Gall") inside Arabic pages
 *        -> [dropLatinNoise] (and the engine now loads the Arabic model only)
 *  - a sentence runs over the bottom of a page, so splitting at the page end cuts it in half
 *        -> [joinPages]
 *  - leftover punctuation ("." alone on a line) becomes a fragment that is spoken as nothing
 *        -> [cleanOcr], [splitTrailing]
 */
object PageFlow {

    /** A link, a channel handle or a copyright mark: page furniture, never prose. */
    private val linkRx = Regex(
        "(?i)(t\\.me/|telegram|https?://|www\\.|wa\\.me/|bit\\.ly/|instagram\\.com|facebook\\.com|" +
            "twitter\\.com|x\\.com/|youtube\\.com|@[A-Za-z0-9_.]{3,})"
    )
    private val copyRx = Regex("(?i)(©|®|™|copyright|all rights reserved|جميع الحقوق|حقوق النشر|حقوق الطبع)")

    /** Longest line that can still be page furniture rather than a sentence of the book. */
    const val EDGE_MAX = 80

    /** Key for "is this the same line on another page": letters and digits only, diacritics dropped. */
    fun key(line: String): String =
        ArabicFix.normalize(line).filter { it.isLetterOrDigit() }.lowercase()

    /** A line that is page furniture on its own, without needing to repeat: a link, a handle, a copyright mark. */
    fun isWatermarkLine(line: String): Boolean {
        val t = line.trim()
        if (t.isEmpty() || t.length > EDGE_MAX) return false
        return linkRx.containsMatchIn(t) || copyRx.containsMatchIn(t)
    }

    /** The words of a line, each reduced to [key]: what survives OCR wobble. */
    fun lineTokens(line: String): List<String> =
        line.split(Regex("\\s+")).map { key(it) }.filter { it.isNotEmpty() }

    /**
     * True when two short lines are the same line seen twice. OCR reads a garbled watermark a little
     * differently on every page ("لآ لآلا اننا نان" vs "لا لآلا نانا نا نان"), so exact matching is
     * not enough: compare the words as a set and allow a couple to differ.
     */
    fun sameLine(a: List<String>, b: List<String>): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        val sa = a.toSet()
        val sb = b.toSet()
        if (Math.abs(sa.size - sb.size) > 2) return false
        val shared = sa.count { it in sb }
        val union = sa.size + sb.size - shared
        if (union > 12) return false
        return union > 0 && shared >= 2 && shared.toDouble() / union >= 0.45
    }

    /** Where a line sits on its page: a running footer keeps its place, real prose moves around. */
    fun positionClass(index: Int, count: Int): Int = when {
        index == 0 -> 0
        index >= count - 1 -> 3
        index == 1 -> 1
        index >= count - 2 -> 2
        else -> 4
    }

    /**
     * Removes running headers, footers and watermarks.
     *
     * Two rules, because a watermark shows up two ways:
     *  1. it looks like furniture (link, handle, copyright), wherever it sits on the page;
     *  2. it is short and recurs on at least three pages of the batch, or on 40% of a longer batch,
     *     even when OCR reads it slightly differently each time.
     *
     * Any position is considered, not only the first and last lines: a rotated watermark often lands
     * mid-page, and a footer sometimes sits above the last body line.
     *
     * The recurrence rule also fires on real content when a book repeats a short line (a footnote
     * with fixed wording, a refrain). When [knownWords] (a dictionary keyed like [key]) is given, a
     * recurring line at the bottom or middle of the page whose words are mostly known is kept: the
     * garbled footers this rule exists for read as non-words or junk. The top edge never rescues:
     * a short line repeated there is a running header.
     */
    fun dropWatermarks(pages: List<String>, knownWords: Set<String> = emptySet(), window: Int = 40): List<String> {
        if (pages.isEmpty()) return pages
        // Furniture is a property of a stretch of the book, not of the whole file: a book can change its
        // running head at a part boundary, and a set learned once over 800 pages would keep the first and
        // quietly drop the second. So it is learned per window and applied to that window. A batch smaller
        // than the window - every fixture, and one OCR chapter - is one window and behaves exactly as before.
        val out = ArrayList<String>(pages.size)
        var start = 0
        while (start < pages.size) {
            val end = minOf(start + window.coerceAtLeast(1), pages.size)
            out.addAll(dropWindow(pages.subList(start, end), knownWords))
            start = end
        }
        return out
    }

    /** The recurring lines a window would drop as furniture, so the rule can be inspected rather than trusted. */
    fun learnedFurniture(pages: List<String>, knownWords: Set<String> = emptySet()): List<String> {
        if (pages.isEmpty()) return emptyList()
        val (clusters, _) = analyse(pages, knownWords)
        val need = needFor(pages.size)
        return clusters.filter { it.pagesSeen.size >= need && !it.rescued(knownWords) }
            .map { c -> c.readings.firstOrNull()?.joinToString(" ") ?: "" }
            .filter { it.isNotEmpty() }
    }

    /** How many pages of a batch a line must recur on before it counts as furniture. */
    private fun needFor(size: Int): Int = maxOf(3, (size * 2 + 4) / 5)

    private class Cluster(val where: Int) {
        val readings = ArrayList<List<String>>(); val pagesSeen = HashSet<Int>()
        fun rescued(dict: Set<String>): Boolean =
            where >= 2 && dict.isNotEmpty() &&
                readings.any { toks ->
                    // junk footers are full of short dictionary hits (لا, نا); real lines have several real words of 3+ letters
                    // and junk repeats one fragment (نان نان نان), where real text has different words
                    val real = toks.filter { it.length >= 3 && it in dict }
                    real.toSet().size >= 3 && real.size * 2 >= toks.size
                }
    }

    private fun analyse(pages: List<String>, knownWords: Set<String>): Pair<ArrayList<Cluster>, ArrayList<MutableList<Cluster?>>> {
        val lines = pages.map { pg -> pg.lines().map { it.trim() }.filter { it.isNotEmpty() } }
        val clusters = ArrayList<Cluster>()
        val perPage = ArrayList<MutableList<Cluster?>>()
        for ((pi, ls) in lines.withIndex()) {
            val row = ArrayList<Cluster?>()
            for ((li, l) in ls.withIndex()) {
                val toks = if (l.length <= EDGE_MAX) lineTokens(l) else emptyList()
                if (toks.isEmpty()) { row.add(null); continue }
                val where = positionClass(li, ls.size)
                val hit = clusters.firstOrNull { c -> c.where == where && c.readings.any { sameLine(it, toks) } }
                    ?: Cluster(where).also { clusters.add(it) }
                if (hit.readings.size < 12) hit.readings.add(toks)
                hit.pagesSeen.add(pi)
                row.add(hit)
            }
            perPage.add(row)
        }
        return clusters to perPage
    }

    private fun dropWindow(pages: List<String>, knownWords: Set<String>): List<String> {
        if (pages.isEmpty()) return pages
        val lines = pages.map { pg -> pg.lines().map { it.trim() }.filter { it.isNotEmpty() } }
        val need = needFor(pages.size)
        val (clusters, perPage) = analyse(pages, knownWords)
        return lines.mapIndexed { pi, ls ->
            ls.filterIndexed { li, l ->
                val c = perPage[pi][li]
                !(isWatermarkLine(l) || (c != null && c.pagesSeen.size >= need && !c.rescued(knownWords)))
            }.joinToString("\n")
        }
    }

    private val endsWithNumber = Regex("(?<![0-9٠-٩])[0-9٠-٩]{1,4}\\s*$")
    private val leaderDots = Regex("\\.{2,}|…+|·{2,}|_{2,}")

    /**
     * True for a scanned table of contents: a run of short lines, most of them ending in a page
     * number, with almost no sentence punctuation. A page of prose that happens to hold dates or
     * numbers does not qualify, because its lines do not end in a bare number.
     */
    fun looksLikeContents(text: String): Boolean {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size < 6) return false
        val numbered = lines.count { endsWithNumber.containsMatchIn(it) }
        val leaders = lines.count { leaderDots.containsMatchIn(it) }
        val short = lines.count { it.length <= 60 }
        // Measured on real OCR of a scanned contents page: the engine often reads a dotted leader
        // as full stops and an Arabic-Indic page number as Latin digits, slashes or nothing at all,
        // so stops are counted after the leaders are stripped, and a page whose lines are mostly
        // chapter entries counts even when the numbers were lost.
        val stops = lines.sumOf { l -> l.replace(leaderDots, "").count { it == '.' || it == '؟' || it == '!' } }
        val chapter = lines.count { it.contains("الفصل") }
        val shortPct = short * 100 / lines.size
        if (shortPct < 70 || stops > 2) return false
        return (numbered * 100 / lines.size) >= 50 && (numbered + leaders) >= 4 ||
            (chapter * 100 / lines.size) >= 60 && (numbered + leaders) >= 1
    }

    /**
     * Drops the front matter a scanned book opens with: a cover, a title page, a copyright page, a
     * table of contents.
     * Only leading pages, and only while they hold next to no prose, so a book whose first page is
     * already chapter one is untouched, and a short first chapter is never thrown away.
     */
    fun dropFrontMatter(pages: List<String>, minLetters: Int = 120): List<String> {
        val start = frontMatterOffset(pages, minLetters)
        return if (start == 0 || start >= pages.size) pages else pages.subList(start, pages.size)
    }

    /**
     * How many leading pages [dropFrontMatter] would drop. The caller needs the number, not just the
     * shortened list: dropping pages without keeping their count renumbers everything after them, so the
     * text of page 3 was saved as page 1 and the page view showed the cover while the voice read page 3.
     */
    fun frontMatterOffset(pages: List<String>, minLetters: Int = 120): Int {
        var start = 0
        while (start < pages.size &&
            (pages[start].count { it.isLetter() } < minLetters || looksLikeContents(pages[start]))) start++
        return if (start >= pages.size) 0 else start
    }

    private val sentenceEnd = charArrayOf('.', '!', '?', '؟', '…', '۔')

    /**
     * Joins page texts into one flow. A page that stops mid-sentence continues on the next page
     * instead of starting a new sentence, which is what made the reader break sentences at the
     * bottom of a page.
     */
    fun joinPages(pages: List<String>): String {
        val sb = StringBuilder()
        for (raw in pages) {
            val t = raw.trim()
            if (t.isEmpty()) continue
            if (sb.isEmpty()) { sb.append(t); continue }
            val prev = sb.toString().trimEnd()
            val prevLast = prev.lastOrNull()
            val prevLine = prev.substringAfterLast('\n').trim()
            when {
                prevLast == null -> Unit
                prevLast in sentenceEnd -> sb.append('\n')
                Text.headingRx.matches(prevLine) -> sb.append('\n')
                else -> sb.append(' ')
            }
            sb.append(t)
        }
        return sb.toString()
    }

    /**
     * Splits off a trailing sentence that has not finished yet, so it can continue in the next
     * chapter instead of being cut at the chapter boundary. Leaves short batches alone: a batch
     * that is mostly this one sentence keeps it.
     */
    fun splitTrailing(text: String, minKeep: Int = 120, maxCarry: Int = 400): Pair<String, String> {
        val t = text.trim()
        val cut = t.indexOfLast { it in sentenceEnd }
        if (cut < 0 || cut == t.length - 1) return t to ""
        val head = t.substring(0, cut + 1).trim()
        val tail = t.substring(cut + 1).trim()
        if (tail.isEmpty() || tail.length > maxCarry || head.length < minKeep) return t to ""
        return head to tail
    }

    private val pageLine = Regex("^[-–—\\s]*(صفحة|ص|Page|page)?\\s*[\\d٠-٩]+(\\s*(من|of|/)\\s*[\\d٠-٩]+)?[-–—\\s]*$")
    private val spaceBeforePunct = Regex("\\s+([،؛؟!:.,])")
    private val glueAfterPunct = Regex("([،؛؟!.])(?=[\\u0621-\\u064A])")
    private val latLetter = Regex("[A-Za-z]")
    private val symbolToken = Regex("^[^\\p{L}\\p{N}]+$")
    private const val PUNCT_KEEP = "،؛:؟!…"

    /** True for a line that carries no words at all: a bare number, a page number, or symbols only. */
    fun isJunkLine(l: String): Boolean =
        l.isEmpty() ||
            (l.length <= 4 && l.all { it.isDigit() || it in "٠١٢٣٤٥٦٧٨٩-–— " }) ||
            pageLine.matches(l) ||
            l.none { it.isLetter() }

    /**
     * Cleans one page of OCR text into a single readable run:
     * drops page numbers and symbol lines, drops Latin letters that the English model invented
     * inside an Arabic page, drops tokens that are punctuation only, and puts the spaces back
     * where Tesseract lost or added them around punctuation.
     */
    fun cleanOcr(raw: String): String {
        val noMarks = raw.replace("«", "").replace("»", "").replace("\u200F", "").replace("\u200E", "")
        val lines = noMarks.lines().map { it.trim() }.filter { !isJunkLine(it) }
        var joined = lines.joinToString(" ").replace("\uFFFD", " ")
        val arabic = Text.arabicRatio(joined) > 0.5
        val out = ArrayList<String>()
        for (tok in joined.split(" ")) {
            var t = tok
            if (arabic && latLetter.containsMatchIn(t)) t = t.replace(latLetter, "")
            if (t.isEmpty()) continue
            if (symbolToken.matches(t)) {
                // a comma or a question mark that lost its word goes back on the word before it;
                // a dot standing on its own is a speck, not a full stop
                if (t.any { it in PUNCT_KEEP } && out.isNotEmpty()) out[out.size - 1] = out.last() + t
                continue
            }
            out.add(t)
        }
        joined = out.joinToString(" ")
        joined = glueAfterPunct.replace(joined, "$1 ") // Tesseract glues punctuation to the next word
        joined = spaceBeforePunct.replace(joined, "$1") // and sometimes leaves a gap before it: "أمام ."
        return ArabicFix.normalize(joined.replace(Regex("\\s+"), " ").trim())
    }
}
