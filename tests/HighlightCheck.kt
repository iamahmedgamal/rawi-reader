import com.iamahmedgamal.reader.extract.ChapterPages
import com.iamahmedgamal.reader.extract.PageAlign
import com.iamahmedgamal.reader.extract.PageBoxes
import com.iamahmedgamal.reader.extract.PageFlow
import com.iamahmedgamal.reader.extract.Text
import java.io.File

/**
 * The reader's word highlight against real OCR of the degraded sample book: builds the chapters the
 * same loop ChapterFlowCheck uses, loads the stored word boxes for each page, and asks for every
 * spoken sentence whether its words can be found on a page of its chapter. A sentence that runs over
 * a page break only needs its on-page part to match (that is how the view treats it), and a sentence
 * carried over the chapter boundary is looked for on the last page before the chapter too, which is
 * what WordHighlight.locate does in the view.
 */
var bad = 0
fun check(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); bad++ }
}

fun main(args: Array<String>) {
    val dir = File(args.getOrElse(0) { "tests/fixtures/degraded" })
    val pageCount = File(dir, "boxes").listFiles()?.count { it.name.startsWith("page") } ?: 12
    val pages = (1..pageCount).map { File(dir, "raw/page%02d.txt".format(it)).readText() }
    val boxes = (1..pageCount).map { PageBoxes.decode(File(dir, "boxes/page%02d.txt".format(it)).readText()) }
    val perChapter = 8

    // same chapter loop as ChapterFlowCheck / OcrService.work()
    val chapters = ArrayList<String>()
    var carry = ""
    var next = 0
    while (next < pages.size) {
        val end = minOf(next + perChapter, pages.size)
        var batch = PageFlow.dropWatermarks(pages.subList(next, end), Known.words)
        if (next == 0) batch = PageFlow.dropFrontMatter(batch)
        val text = PageFlow.joinPages(batch.map { PageFlow.cleanOcr(it) })
        val (done, rest) = PageFlow.splitTrailing(if (carry.isBlank()) text else "$carry $text")
        carry = rest
        chapters.add(done.ifBlank { "." })
        next = end
    }
    if (carry.isNotBlank()) chapters[chapters.size - 1] = (chapters.last() + " " + carry).trim()

    var total = 0
    var covered = 0
    val missed = ArrayList<String>()
    chapters.forEachIndexed { ch, text ->
        val range = ChapterPages.range(ch, pages.size, true) ?: return@forEachIndexed
        for (s in Text.sentences(text)) {
            if (PageAlign.tokens(s).size < 3) continue
            total++
            val from = if (range.first > 1) range.first - 1 else range.first   // WordHighlight.locate: the carried sentence
            val hit = (from..range.last).any { p -> PageAlign.boxesForSentence(s, boxes[p - 1]).isNotEmpty() }
            if (hit) covered++ else missed.add(s.take(60))
        }
    }
    val pct = if (total == 0) 0 else covered * 100 / total
    println("sentences: $total, highlighted on a page: $covered ($pct%)")
    missed.take(5).forEach { println("  missed: $it") }
    check("at least 90% of sentences highlight on a page", pct >= 90, "$pct%")
    if (bad > 0) { println("FAILED $bad"); kotlin.system.exitProcess(1) }
    println("ALL PASS")
}
