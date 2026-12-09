import com.iamahmedgamal.reader.extract.PageFlow

/**
 * Proves the per-window furniture learning does work a single pass over the file cannot do.
 *
 * The case: a book whose running head is one thing throughout, and whose last part carries a second
 * head of its own. Over the whole file that second head recurs on 25 percent of the pages, under the
 * 40 percent a whole-file pass needs, so a single pass keeps it in the text and the reader hears a
 * running head read aloud every page of part two. Learned per window, it recurs on every page of the
 * windows it lives in and is dropped.
 *
 * The fixture is synthetic and deterministic on purpose: the real books on hand do not have two heads,
 * and a check that needs a book nobody has is a check that never runs.
 */
private var bad = 0
private fun check(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); bad++ }
}

fun main() {
    val headA = "الجزء الأول من الكتاب"
    val headB = "الجزء الثاني من الكتاب"
    val body = listOf(
        "قال الراوي إن هذا الباب من أبواب الكتاب يطول الكلام فيه ويحتاج إلى صبر من القارئ",
        "وكان من أمر ذلك الرجل أنه خرج من بيته في أول النهار ولم يرجع حتى آخر الليل",
        "وفي الكتاب حكايات كثيرة تدور على اللسان وتصلح لأن يقرأها الناس في مجالسهم",
    )
    val pages = ArrayList<String>()
    for (p in 0 until 240) {
        val lines = ArrayList<String>()
        lines.add(headA)                                  // the book's head, on every page
        if (p >= 180) lines.add(headB)                    // part two's own head, on the last 60 pages
        for (k in 0 until 6) lines.add(body[(p + k) % body.size] + " " + (p * 7 + k))
        pages.add(lines.joinToString("\n"))
    }

    val windowed = PageFlow.dropWatermarks(pages, emptySet())                       // default window of 40
    val single = PageFlow.dropWatermarks(pages, emptySet(), window = 10_000)        // one pass over all 240

    check("windowed drops the book's head", windowed.none { it.contains(headA) })
    check("windowed drops part two's head", windowed.none { it.contains(headB) })
    check("single pass drops the book's head", single.none { it.contains(headA) })
    check("single pass keeps part two's head, which is the reason the window exists", single.any { it.contains(headB) })
    check("no body line was dropped", windowed.sumOf { it.lines().count { l -> l.isNotBlank() } } == pages.sumOf { p -> p.lines().count { it.isNotBlank() } - (if (pages.indexOf(p) >= 180) 2 else 1) })

    // Front matter still occupies pages. The count that was dropped has to be reported, because a caller
    // that only gets the shortened list saves the text of page 3 as page 1, and the page view then shows
    // the cover while the voice reads a later page. That is the bug this check exists for.
    val longPage = (body + body).joinToString("\n")
    val withFront = listOf("", "صورة الغلاف", longPage, longPage, longPage)
    val off = PageFlow.frontMatterOffset(withFront)
    check("front matter offset counts the dropped pages", off == 2, "off=$off")
    check("dropFrontMatter returns the pages after that offset", PageFlow.dropFrontMatter(withFront).size == withFront.size - off)
    check("a book with no front matter shifts by nothing", PageFlow.frontMatterOffset(listOf(longPage, longPage)) == 0)

    println(if (bad == 0) "ALL PASS" else "$bad FAILED")
    if (bad > 0) kotlin.system.exitProcess(1)
}
