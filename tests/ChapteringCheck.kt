// Chaptering of a scan, as arithmetic: which pages open a chapter and where each chapter starts.
// No Android, no device, no 645-page OCR run.

import com.iamahmedgamal.reader.extract.Chaptering

var bad = 0
fun ck(name: String, c: Boolean, extra: String = "") { if (c) println("PASS $name $extra") else { println("FAIL $name $extra"); bad++ } }

fun rangeTitle(a: Int, b: Int) = if (a == b) "صفحة $a" else "صفحات $a-$b"

fun main() {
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

    // heading detection must not fire on ordinary sentences
    ck("a long sentence is not a heading", !Chaptering.isHeading("الفصل الذي تحدثنا عنه في الكتاب السابق كان طويلا جدا ومملا ولم ينته بعد إلى الآن"))
    ck("a sentence ending in a full stop is not a heading", !Chaptering.isHeading("الفصل الأول."))
    ck("a bare heading is a heading", Chaptering.isHeading("الفصل الأول"))
    ck("the word must stand alone", !Chaptering.isHeading("الفصلية كانت جميلة"))
    ck("an empty page is not a heading", !Chaptering.isHeading("   "))

    // empty book
    ck("no pages means no chapters", Chaptering.of(emptyList(), 8, ::rangeTitle).isEmpty())

    println(if (bad == 0) "ALL PASS" else "$bad FAILED")
}
