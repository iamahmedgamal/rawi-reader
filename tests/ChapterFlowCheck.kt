import com.iamahmedgamal.reader.extract.PageFlow
import com.iamahmedgamal.reader.extract.Paragraphs
import com.iamahmedgamal.reader.extract.Text
import java.io.File

/**
 * Runs the chapter loop over a whole scanned book: 12 page images OCR'd with the shipped Arabic model,
 * a cover page, a footer watermark on every page, and one sentence that runs over the page 8 / page 9
 * boundary, which is also the chapter boundary (8 pages per chapter).
 *
 * The loop below mirrors OcrService.work() step for step (batch of 8 pages, watermarks, clean, join,
 * carry the unfinished sentence). It is a replica because OcrService needs Android to run; if the two
 * ever drift, this file is wrong, so keep it next to the service.
 *
 * Pass a directory to run the same loop over the degraded book: `java -jar cf.jar tests/fixtures/degraded`
 * runs the phone-photo-quality OCR of the same twelve pages (lighting-corrected, line-ordered,
 * split words rejoined) and every check passes there too.
 */
var bad = 0
fun check(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); bad++ }
}

fun main(args: Array<String>) {
    // The fixture lives in the repo. It used to default to /tmp/book, a directory an earlier OCR run left on
    // one machine, so nothing fresh could run this suite and it therefore could not live in CI - which is
    // exactly how it rotted. Pass a directory to run one book; no argument runs both shipped qualities.
    val dirs = if (args.isNotEmpty()) listOf(File(args[0]))
    else listOf(File("tests/fixtures/clean"), File("tests/fixtures/degraded"))
    for (d in dirs) {
        println("== book: $d")
        book(d)
    }
    println(if (bad == 0) "ALL PASS" else "$bad FAILED")
    if (bad > 0) kotlin.system.exitProcess(1)
}

/** One book through the loop. The expected strings below belong to the twelve-page fixture in the repo. */
fun book(dir: File) {
    val pages = (1..12).map { File(dir, "raw/page%02d.txt".format(it)).readText() }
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
    check("one chapter per 8 pages", chapters.size == 2)
    check("carried sentence opens the next chapter", chapters[1].startsWith("وقال لنفسه إن هذه هي الكلمة التي سيكملها"))
    check("the carried sentence left the chapter before", !chapters[0].contains("سيكملها"))
    check("the chapter before still ends with its own last sentence", chapters[0].trimEnd().endsWith("قد تأخر."))
    check("the carried sentence is finished where it continues", chapters[1].contains("فكتبها على الورقة"))

    val all = chapters.joinToString(" ")
    check("no watermark anywhere", !all.contains("t.me") && !all.contains("AdamLibrary") && !all.contains("نانا"))
    check("no Latin anywhere", all.split(Regex("\\s+")).none { t -> t.any { it in 'A'..'Z' || it in 'a'..'z' } })
    val sentences = Text.sentences(all)
    check("no punctuation-only sentence", sentences.none { s -> s.none { it.isLetterOrDigit() } })
    check("no empty chapter", chapters.none { it.isBlank() || it == "." })

    // nothing of the book's own words may go missing on the way through
    val kept = PageFlow.dropWatermarks(pages, Known.words).map { PageFlow.cleanOcr(it) }
    val sourceWords = kept.joinToString(" ").split(Regex("\\s+")).filter { it.isNotEmpty() }.toMutableList()
    val outWords = all.split(Regex("\\s+")).filter { it.isNotEmpty() }
    var lost = 0
    val missing = ArrayList<String>()
    for (w in outWords) {
        val i = sourceWords.indexOf(w)
        if (i >= 0) sourceWords.removeAt(i) else missing.add(w)
    }
    val coverWords = "رواية تجريبية للاختبار صفحة الغلاف الطبعة الأولى".split(" ")
    lost = sourceWords.count { it !in coverWords }
    println("words in chapters: ${outWords.size}, source words left: ${sourceWords.size} (cover words: ${sourceWords.count { it in coverWords }}), unmatched in output: ${missing.size}")
    check("no word of the book lost", lost == 0, sourceWords.filter { it !in coverWords }.take(10).toString())

    // paragraphs are the unit the online voice caches, so they must land in the measured window
    val sizes = ArrayList<Int>()
    for ((i, ch) in chapters.withIndex()) for (p in Paragraphs.split(i, ch)) sizes.add(p.text.length)
    println("paragraphs: ${sizes.size}, sizes ${sizes.sorted()}")
    // The provider-proven constraint is the upper cap (240-char requests measured good, 1204 failed).
    // Greedy packing on sentence boundaries lands many paragraphs just under TARGET_MIN; that is fine.
    // The real waste is a tiny request, and Paragraphs.split folds a short tail into the previous
    // paragraph when it fits, so at most one tiny paragraph per chapter should remain.
    check("paragraphs are sized for one request", sizes.all { it <= 280 } && sizes.count { it < 100 } <= chapters.size)
    check("every sentence is speakable", sentences.all { it.any { c -> c.isLetter() } })

}
