// Chaptering of a scan, as arithmetic: which pages open a chapter and where each chapter starts.
// No Android, no device, no 645-page OCR run.

import com.iamahmedgamal.reader.extract.Chaptering

var bad = 0
fun ck(name: String, c: Boolean, extra: String = "") { if (c) println("PASS $name $extra") else { println("FAIL $name $extra"); bad++ } }

fun rangeTitle(a: Int, b: Int) = if (a == b) "صفحة $a" else "صفحات $a-$b"

fun main(args: Array<String>) {
    if (args.isNotEmpty()) { realBook(java.io.File(args[0])); println(if (bad == 0) "ALL PASS" else "$bad FAILED"); return }
    // a book with two real headings
    val pages = listOf(
        "الفصل الأول\nكان الجار يجلس على كرسيه القديم ويفكر في كل ما مضى من أيامه الطويلة.",
        "ومضت الليلة على غير ما كان يظن، ثم نام ولم يستيقظ إلا على صوت المؤذن.",
        "الفصل الثاني\nجاء الصباح ببرده، وخرج الصياد إلى البحر قبل أن يستيقظ أحد في القرية.",
        "وعاد عند الغروب بصيد قليل، وقال إن البحر لا يعطي كل يوم مثل ما أعطى أمس."
    )
    val two = Chaptering.of(pages, 8, ::rangeTitle)
    ck("two headings give two chapters", two.size == 2, "got ${two.size}")
    ck("the first chapter is titled by its heading", two[0].title == "الفصل الأول", two[0].title)
    ck("the first chapter starts on page 1", two[0].pageStart == 1)
    ck("the second chapter starts on the page of its heading", two[1].pageStart == 3, "got ${two[1].pageStart}")
    ck("the second chapter is titled by its heading", two[1].title == "الفصل الثاني")
    ck("no page is lost", two.sumOf { p -> p.text.split("\n").count { it.isNotBlank() } } == pages.sumOf { p -> p.split("\n").count { it.isNotBlank() } })
    ck("each chapter carries only its own pages", two[0].text.contains("الليلة") && !two[0].text.contains("الصياد"))

    // a scan with no headings at all falls back to fixed blocks
    val flat = (1..20).map { "صفحة رقم $it فيها كلام كثير من الكتاب الأصلي ولا عنوان فيها على الإطلاق." }
    val blocks = Chaptering.of(flat, 8, ::rangeTitle)
    ck("no headings falls back to 8-page blocks", blocks.size == 3, "got ${blocks.size}")
    ck("the first block starts on page 1", blocks[0].pageStart == 1)
    ck("the last block starts on page 17", blocks.last().pageStart == 17, "got ${blocks.last().pageStart}")
    ck("fallback blocks are titled by their page range", blocks[0].title == "صفحات 1-8", blocks[0].title)

    // a heading on the first page only
    val one = Chaptering.of(listOf("الباب الأول\nنص الباب الأول.", "تكملة الباب الأول.", "تكملة أخرى."), 8, ::rangeTitle)
    ck("a heading on page 1 keeps one chapter", one.size == 1)
    ck("that chapter is titled by its heading", one[0].title == "الباب الأول")

    // a heading that arrives late: the pages before it still form a chapter
    val late = Chaptering.of(listOf("مقدمة الناشر وكلام طويل عن الكتاب.", "الجزء الأول\nيبدأ الجزء الأول هنا.", "ويستمر."), 8, ::rangeTitle)
    ck("pages before the first heading are their own chapter", late.size == 2, "got ${late.size}")
    ck("that chapter starts on page 1", late[0].pageStart == 1)
    ck("the heading chapter starts on page 2", late[1].pageStart == 2)

    // A guard notice is shown on its own line, never spoken and never allowed to swallow a later page.
    val brokenPage = "\u0001n2"
    val approximatePage = "\u0001a3\nThe third page is still readable."
    val guarded = Chaptering.of(listOf("A sentence before the missing page", brokenPage, approximatePage, "The fourth page is readable."), 8, ::rangeTitle).single()
    ck("guard notices stay standalone in a chapter", guarded.text.lines().containsAll(listOf(brokenPage, "\u0001a3")))
    val spokenGuarded = com.iamahmedgamal.reader.extract.Text.sentences(guarded.text)
    ck("later pages remain speakable after guard notices", spokenGuarded.any { it.contains("third page") } && spokenGuarded.any { it.contains("fourth page") })

    // heading detection must not fire on ordinary sentences
    ck("a long sentence is not a heading", !Chaptering.isHeading("الفصل الذي تحدثنا عنه في الكتاب السابق كان طويلا جدا ومملا ولم ينته بعد إلى الآن"))
    ck("a sentence ending in a full stop is not a heading", !Chaptering.isHeading("الفصل الأول."))
    ck("a bare heading is a heading", Chaptering.isHeading("الفصل الأول"))
    ck("the word must stand alone", !Chaptering.isHeading("الفصلية كانت جميلة"))
    ck("an empty page is not a heading", !Chaptering.isHeading("   "))
    // OCR leaves punctuation and quotes on heading lines; the chapter title must not carry them
    val noisy = Chaptering.of(listOf("الفصل السابع '\nنص الفصل.", "تكملة."), 8, ::rangeTitle)
    ck("a heading title is cleaned of OCR punctuation", noisy[0].title == "الفصل السابع", "[${noisy[0].title}]")

    // empty book
    ck("no pages means no chapters", Chaptering.of(emptyList(), 8, ::rangeTitle).isEmpty())


    // ---- the page view after a heading split ----
    // chapters start on pages 1, 9 and 21 of a 40-page book
    val starts = listOf(1, 9, 21)
    val p1 = com.iamahmedgamal.reader.extract.ChapterPages.pageFromStarts(starts, 0, 0, 10, 40)
    ck("first sentence of the first chapter is on its first page", p1 == 1, "got $p1")
    val pLast = com.iamahmedgamal.reader.extract.ChapterPages.pageFromStarts(starts, 0, 9, 10, 40)
    ck("last sentence of the first chapter stays inside it", pLast == 8, "got $pLast")
    val p2 = com.iamahmedgamal.reader.extract.ChapterPages.pageFromStarts(starts, 1, 0, 5, 40)
    ck("second chapter starts on page 9", p2 == 9, "got $p2")
    val p3 = com.iamahmedgamal.reader.extract.ChapterPages.pageFromStarts(starts, 2, 0, 4, 40)
    ck("last chapter starts on page 21", p3 == 21, "got $p3")
    val p3end = com.iamahmedgamal.reader.extract.ChapterPages.pageFromStarts(starts, 2, 3, 4, 40)
    ck("last chapter ends near the end of the book", p3end != null && p3end >= 36 && p3end <= 40, "got $p3end")
    ck("an unknown chapter start gives no page", com.iamahmedgamal.reader.extract.ChapterPages.pageFromStarts(listOf(0, 0), 0, 0, 4, 40) == null)
    ck("a chapter index past the end gives no page", com.iamahmedgamal.reader.extract.ChapterPages.pageFromStarts(starts, 5, 0, 4, 40) == null)


    // ---- a sentence cut by the page break must not be cut in the text ----
    val cut = Chaptering.of(listOf("وقال إن البحر لا يعطي كل يوم", "مثل ما أعطى أمس، ثم صمت."), 8, ::rangeTitle)
    ck("a page ending mid-sentence continues on the next page", cut[0].text.contains("كل يوم مثل"), cut[0].text.take(60))
    ck("no line break where the sentence runs on", !cut[0].text.contains("يوم\nمثل"))
    val done = Chaptering.of(listOf("انتهى الكلام هنا.", "ثم بدأ كلام جديد."), 8, ::rangeTitle)
    ck("a finished sentence keeps the page break", done[0].text.contains("هنا.\nثم"), done[0].text.take(60))

    println(if (bad == 0) "ALL PASS" else "$bad FAILED")
}

/** Chaptering over real OCR pages: how many chapters the headings give, against the fixed blocks. */
fun realBook(dir: java.io.File) {
    val pages = (dir.listFiles() ?: return).filter { it.name.endsWith(".txt") }
        .sortedBy { it.name.replace(Regex("[^0-9]"), "").toIntOrNull() ?: 0 }
        .map { it.readText() }
    if (pages.isEmpty()) return
    val splits = Chaptering.of(pages, 8, ::rangeTitle)
    val blocks = (pages.indices step 8).count()
    println("$dir.name: ${pages.size} pages -> ${splits.size} chapters from headings, $blocks fixed 8-page blocks")
    splits.take(6).forEach { println("  page ${it.pageStart}: ${it.title}") }
}
