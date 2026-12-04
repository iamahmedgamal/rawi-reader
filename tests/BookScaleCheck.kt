import com.iamahmedgamal.reader.extract.PageFlow
import com.iamahmedgamal.reader.extract.Paragraphs
import com.iamahmedgamal.reader.extract.Text
import java.io.File

/**
 * The chapter loop over a bigger book: 40 scanned pages, a cover, a scanned table of contents, one
 * blank page, five chapters, and four sentences cut at chapter boundaries. Same replica of
 * OcrService.work() as ChapterFlowCheck; pass the directory as arg[0] (default the clean big book).
 */
var bad = 0
fun check(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); bad++ }
}

fun main(args: Array<String>) {
    val dir = File(args.getOrElse(0) { "/tmp/big" })
    val pageCount = 40
    val pages = (1..pageCount).map { File(dir, "raw/page%02d.txt".format(it)).readText() }
    val perChapter = 8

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

    println("chapters: ${chapters.size}, lengths: ${chapters.map { it.length }}")
    check("one chapter per 8 pages", chapters.size == 5)
    val all = chapters.joinToString(" ")
    check("contents page never read", !all.contains("المحتويات"))
    check("no watermark anywhere", !all.contains("t.me") && !all.contains("AdamLibrary") && !all.contains("نانا"))
    check("no Latin anywhere", all.split(Regex("\\s+")).none { t -> t.any { it in 'A'..'Z' || it in 'a'..'z' } })
    val sentences = Text.sentences(all)
    check("no punctuation-only sentence", sentences.none { s -> s.none { it.isLetterOrDigit() } })
    check("no empty chapter", chapters.none { it.isBlank() || it == "." })

    // nothing of the book's own words may go missing on the way through; the cover and the
    // contents page are allowed to be skipped
    val kept = PageFlow.dropWatermarks(pages, Known.words).map { PageFlow.cleanOcr(it) }
    val sourceWords = kept.joinToString(" ").split(Regex("\\s+")).filter { it.isNotEmpty() }.toMutableList()
    for (w in all.split(Regex("\\s+")).filter { it.isNotEmpty() }) {
        val i = sourceWords.indexOf(w)
        if (i >= 0) sourceWords.removeAt(i)
    }
    val frontMatter = (PageFlow.cleanOcr(pages[0]) + " " + PageFlow.cleanOcr(pages[1]))
        .split(Regex("\\s+")).filter { it.isNotEmpty() }.toMutableList()
    val lost = ArrayList<String>()
    for (w in sourceWords) {
        val i = frontMatter.indexOf(w)
        if (i >= 0) frontMatter.removeAt(i) else lost.add(w)
    }
    println("words left after output and front matter: ${lost.size} ${lost.take(10)}")
    check("no word of the book lost", lost.isEmpty(), lost.take(10).toString())

    val sizes = ArrayList<Int>()
    for ((i, ch) in chapters.withIndex()) for (p in Paragraphs.split(i, ch)) sizes.add(p.text.length)
    println("paragraphs: ${sizes.size}, sizes ${sizes.sorted()}")
    // The provider-proven constraint is the upper cap (240-char requests measured good, 1204 failed).
    // Greedy packing on sentence boundaries lands many paragraphs just under TARGET_MIN; that is fine.
    // The real waste is a tiny request, and Paragraphs.split folds a short tail into the previous
    // paragraph when it fits, so at most one tiny paragraph per chapter should remain.
    check("paragraphs are sized for one request", sizes.all { it <= 280 } && sizes.count { it < 100 } <= chapters.size)
    check("every sentence is speakable", sentences.all { it.any { c -> c.isLetter() } })

    println(if (bad == 0) "ALL PASS" else "$bad FAILED")
    if (bad > 0) kotlin.system.exitProcess(1)
}
