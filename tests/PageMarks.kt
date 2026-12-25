import com.iamahmedgamal.reader.extract.PageText
import com.iamahmedgamal.reader.extract.Text
import java.io.File

/**
 * The guard's other half: what happens to a page once its band is decided.
 *
 * A page below the bottom line keeps its place in the text as a line of its own, the voice never reads
 * that line, a page in the middle band keeps its text and gains the approximate line, and the count that
 * goes to the reader is the number of pages with nothing to read. The pages are real fixture pages, so
 * the bands are decided by the same scorer the app uses rather than by a hand-written score.
 */
private var bad = 0
private fun check(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); bad++ }
}
private fun page(id: String) = File("tests/fixtures/books/$id.txt").readText()

fun main() {
    val dict = File("app/src/main/assets/ar_freq.txt").readLines()
        .flatMap { it.split(' ') }.filter { it.isNotBlank() }.toHashSet()

    val normal = page("Ar_MLDA")
    val approximate = page("allholalalsondasia02")
    val nothing = page("harris_073")

    check("a normal page passes through untouched",
        PageText.guardPage(normal, dict, 12) == normal)
    check("a normal page has no mark", PageText.guardPage(normal, dict, 12).lines().none { PageText.isMark(it) })

    val mid = PageText.guardPage(approximate, dict, 7)
    check("a doubtful page keeps its text", mid.contains(approximate.trim().take(40)))
    check("a doubtful page gains one mark", mid.lines().count { PageText.isMark(it) } == 1)
    val midMark = mid.lines().first { PageText.isMark(it) }
    check("the mark says which band", PageText.markKind(midMark) == PageText.Quality.APPROXIMATE)
    check("the mark keeps the page number", PageText.markPage(midMark) == 7, "page=${PageText.markPage(midMark)}")
    check("two digits survive the mark", PageText.markPage(PageText.markLine(123, PageText.Quality.NOT_TEXT)) == 123)

    val empty = PageText.guardPage(nothing, dict, 41)
    check("a page with nothing to read keeps only its line", empty.lines().count { it.isNotBlank() } == 1)
    check("that line is a not-text mark", PageText.markKind(empty.trim()) == PageText.Quality.NOT_TEXT)
    check("the page number is on it", PageText.markPage(empty.trim()) == 41)

    // the voice: a marked page is shown, never spoken
    val book = "الفصل الأول\n\n" + PageText.guardPage(nothing, dict, 2) + "\n\n" +
        "هذا كلام حقيقي يقرأه القارئ بصوت عال." + "\n\n" + PageText.guardPage(approximate, dict, 3)
    val spoken = Text.sentences(book)
    check("no sentence is a mark", spoken.none { s -> s.trim().let { it.isNotEmpty() && it[0] == '\u0001' } },
        "sentences=${spoken.size}")
    check("the real sentence is still there", spoken.any { it.contains("هذا كلام حقيقي") })
    // a word from the doubtful page itself, not the first twenty characters: a slice can end mid-word
    // or on a line break, and then the check fails for a reason that has nothing to do with the guard
    val sample = approximate.trim().split(Regex("\\s+")).first { it.length > 4 }
    check("the doubtful page's words are still spoken", spoken.any { it.contains(sample) }, "word=$sample")

    // what the reader sees where the page was
    val shown = PageText.withMarkNotices(book) { q, page -> if (q == PageText.Quality.APPROXIMATE) "تقريبي" else "غير واضح صفحة $page" }
    check("the notice replaces the mark", !shown.contains('\u0001') && shown.contains("تقريبي"))
    check("the notice carries the page number of the page it replaces", shown.contains("غير واضح صفحة 2"))
    check("text without marks is returned as it was", PageText.withMarkNotices(normal) { _, _ -> "x" } == normal)

    // the count the reader is told: pages with nothing to read, out of pages there are
    val pages = listOf(normal, approximate, nothing, normal, nothing)
    val run = PageText.guardPages(pages.map { PageText.Page(it) }, dict)
    check("the count is the pages with nothing to read", run.unreadable == 2, "count=${run.unreadable} of ${pages.size}")
    check("one guarded page per page in", run.pages.size == pages.size, "pages=${run.pages.size}")
    check("the joined text is the pages in order", run.pages.joinToString("\n\n") == run.text)
    check("the count matches the marks in the text",
        run.text.lines().count { PageText.isMark(it.trim()) } == run.unreadable + run.approximate,
        "marks=${run.text.lines().count { PageText.isMark(it.trim()) }} unreadable=${run.unreadable} approx=${run.approximate}")
    // a page whose font lost its alphabet scores well in the wrong script: it must not pass as readable
    val lost = PageText.guardPages(listOf(PageText.Page(nothing), PageText.Page(normal, alphabetLost = true)), dict)
    check("an alphabet-lost page counts as unreadable", lost.unreadable == 2, "unreadable=${lost.unreadable}")
    check("its line keeps the page number", lost.pages[1].trim().let { PageText.isMark(it) && PageText.markPage(it) == 2 },
        "line=${lost.pages[1].trim()}")
    check("it keeps no text of its own", !lost.pages[1].contains(normal.trim().take(30)))

    // A Latin text layer is real reading material, not a failed Arabic OCR score.
    val english = "This short book is written in English and every page should remain readable."
    val trusted = PageText.guardPages(listOf(PageText.Page(english, trustedTextLayer = true)), dict)
    check("an English PDF text layer survives unchanged", trusted.pages == listOf(english) && trusted.unreadable == 0)
    val uncertain = PageText.guardPages(listOf(PageText.Page(english)), dict)
    check("unverified Latin OCR is still subject to the original guard", uncertain.unreadable == 1)
    val lostLatin = PageText.guardPages(listOf(PageText.Page(english, alphabetLost = true, trustedTextLayer = true)), dict)
    check("a font that lost its alphabet is not rescued by the text-layer flag", lostLatin.unreadable == 1)
    val mixed = "Chapter 1. Welcome to the book. مرحبا"
    check("Latin-heavy bilingual text layer survives", PageText.guardPages(listOf(PageText.Page(mixed, trustedTextLayer = true)), dict).pages.single() == mixed)

    // a chapter keeps the mark where the page was, so the reader paints it in place
    val chapters = Text.chapterize(book, "كتاب")
    check("chaptering keeps the marks", chapters.any { c -> c.text.lines().any { PageText.isMark(it.trim()) } })
    check("no chapter is left empty", chapters.all { it.text.isNotBlank() })

    println(if (bad == 0) "ALL PASS" else "$bad FAILED")
    if (bad > 0) kotlin.system.exitProcess(1)
}
