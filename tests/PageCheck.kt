import com.iamahmedgamal.reader.extract.PageAlign
import com.iamahmedgamal.reader.extract.PageTrim
import com.iamahmedgamal.reader.pager.PageLayout
import com.iamahmedgamal.reader.player.WordHighlight

var bad = 0
fun ck(name: String, c: Boolean, extra: String = "") { if (c) println("PASS $name $extra") else { println("FAIL $name $extra"); bad++ } }

fun main() {
    val measure: (String) -> Float = { s -> s.length * 10f }
    val spec = PageLayout.Spec(columnWidth = 300f, lineHeight = 40f, linesPerPage = 10, rtl = true)
    val text = (1..60).joinToString(" ") { "كلمة$it" }
    val pages = PageLayout.paginate(text, spec, measure)

    ck("no word is lost", pages.flatMap { it.lines }.flatMap { it.words }.map { it.text } == text.split(" "))
    ck("lines fit the column", pages.all { p -> p.lines.all { l -> l.words.maxOfOrNull { it.right } ?: 0 <= 300 } })
    ck("rtl line starts at the right edge", pages[0].lines[0].words.first().right == 300, "${pages[0].lines[0].words.first()}")
    ck("page numbers count from one", pages.map { it.number } == pages.indices.map { it + 1 })
    ck("a page holds at most its lines", pages.all { it.lines.size <= 10 })
    ck("long text makes more than one page", pages.size > 1, "${pages.size}")
    ck("boxes sit inside their line", pages.all { p -> p.lines.all { l -> l.words.all { it.top == l.top.toInt() && it.bottom == l.bottom.toInt() } } })
    ck("page of a sentence", PageLayout.pageOf(pages, pages[1].lines[0].text) == 2, "${PageLayout.pageOf(pages, pages[1].lines[0].text)}")
    ck("unknown sentence is page zero", PageLayout.pageOf(pages, "نص ليس في الصفحات") == 0)

    val ltr = PageLayout.paginate("hello world this is a line of latin text", PageLayout.Spec(200f, 20f, 5, false), measure)
    ck("ltr line starts at the left edge", ltr[0].lines[0].words.first().left == 0)

    val wide = PageLayout.paginate("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa bb", PageLayout.Spec(100f, 20f, 5, false), measure)
    ck("an over-wide word still appears", wide.flatMap { it.lines }.flatMap { it.words }.any { it.text.startsWith("aaa") })

    ck("empty text has no pages", PageLayout.paginate("   ", spec, measure).isEmpty())
    ck("rtl detection", PageLayout.isRtl("هذا نص عربي") && !PageLayout.isRtl("this is latin"))

    // the marker holds the nearest box when the spoken word has none: OCR loses words on a scan
    val words = listOf(PageAlign.Word("واحد", 0, 0, 50, 20), PageAlign.Word("ثلاثة", 60, 0, 110, 20))
    val sentence = "واحد اثنين ثلاثة"
    ck("marker holds the previous box", WordHighlight.hold(sentence, words, 1) == 0)
    ck("marker paints the held box", WordHighlight.pick(sentence, words, 1).map { it.text } == listOf("واحد"))
    ck("marker uses its own box when it has one", WordHighlight.pick(sentence, words, 2).map { it.text } == listOf("ثلاثة"))
    ck("nothing to hold before the first box", WordHighlight.hold("أ ب", listOf(PageAlign.Word("ب", 5, 0, 15, 20)), 0) == 0)

    // ---- the border trim: a scan's paper margin is what steals the screen
    val inkGrid = { x: Int, y: Int -> x in 20..79 && y in 30..129 }
    val b = PageTrim.bounds(100, 160, inkGrid)
    ck("trim finds the ink box", b != null && b[0] <= 20 && b[1] <= 30 && b[2] >= 79 && b[3] >= 129, b?.joinToString() ?: "null")
    ck("trim keeps a pad and stays inside the page", b != null && b[0] >= 0 && b[3] <= 159)
    ck("blank page is not trimmed", PageTrim.bounds(100, 160) { _, _ -> false } == null)
    ck("a speck is not a border", PageTrim.bounds(100, 160) { x, y -> x == 50 && y == 80 } == null)
    ck("an already tight page is left alone", PageTrim.bounds(100, 160) { _, _ -> true } == null)

    // a 300 dpi A4 scan at twice its width is 139 MB of bitmap: the cap is what stops the page view from
    // crashing on exactly the books that are scans
    val a4 = com.iamahmedgamal.reader.extract.PageTrim.fit(2480, 3508)
    ck("a big scan page is capped instead of blowing up the bitmap",
        a4[0].toLong() * a4[1] <= 8_000_000L)
    ck("the capped page keeps its aspect", Math.abs(a4[0].toDouble() / a4[1] - 2480.0 / 3508.0) < 0.02)
    val small = com.iamahmedgamal.reader.extract.PageTrim.fit(300, 400)
    ck("a small page is still rendered at twice its width", small[0] == 600)
    ck("a tiny page never goes below the readable width", com.iamahmedgamal.reader.extract.PageTrim.fit(100, 140)[0] >= 600)
    ck("a nonsense page size does not produce a zero bitmap",
        com.iamahmedgamal.reader.extract.PageTrim.fit(0, 0)[0] >= 1)

    // The phone's text size re-paginates the chapter. The reader must come back to the same sentence and
    // the same word, not to the same page number: at 200% the sentence is on another page, and the word the
    // voice is on still has a box on that page. This is the pair the reading frames are shot from.
    val longText = (1..200).joinToString(" ") { "كلمة$it" }
    val at100 = PageLayout.paginate(longText, PageLayout.Spec(300f, 40f, 10, true), measure)
    val at200 = PageLayout.paginate(longText, PageLayout.Spec(300f, 80f, 5, true)) { t -> t.length * 20f }
    val target = "كلمة120"
    val p100 = PageLayout.pageOf(at100, target)
    val p200 = PageLayout.pageOf(at200, target)
    ck("200% text needs more pages", at200.size > at100.size, "${at100.size} -> ${at200.size}")
    ck("the same sentence lands on a different page at 200%", p100 != p200 && p100 > 0 && p200 > 0, "$p100 -> $p200")
    ck("the same word still has a box on its page",
        at100[p100 - 1].lines.flatMap { it.words }.any { it.text == target } &&
            at200[p200 - 1].lines.flatMap { it.words }.any { it.text == target })

    println(if (bad == 0) "ALL PASS" else "$bad FAILED")
    if (bad > 0) kotlin.system.exitProcess(1)
}
