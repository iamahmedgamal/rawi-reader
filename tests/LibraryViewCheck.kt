import com.iamahmedgamal.reader.ui.LibraryView

/**
 * What a library row may say. Two rules are being protected here: a book whose type was never recorded
 * says nothing about its type, and a position is shown only when the install actually knows one.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    ck("a pdf is a pdf", LibraryView.kindOf("pdf") == LibraryView.Kind.PDF)
    ck("an epub is an epub", LibraryView.kindOf("epub") == LibraryView.Kind.EPUB)
    ck("a word file is word", LibraryView.kindOf("docx") == LibraryView.Kind.DOCX)
    ck("pasted text is text", LibraryView.kindOf("text") == LibraryView.Kind.TEXT)
    ck("an article link is a link", LibraryView.kindOf("link") == LibraryView.Kind.LINK)
    ck("a book imported before the type was recorded claims no type", LibraryView.kindOf("") == LibraryView.Kind.UNKNOWN)
    ck("an unrecognised type claims no type", LibraryView.kindOf("odt") == LibraryView.Kind.UNKNOWN)
    ck("case and spacing do not matter", LibraryView.kindOf(" PDF ") == LibraryView.Kind.PDF)

    ck("a book still being prepared says preparing", LibraryView.statusOf(started = false, scanning = true) == LibraryView.Status.SCANNING)
    ck("preparing wins over a position it already has", LibraryView.statusOf(started = true, scanning = true) == LibraryView.Status.SCANNING)
    ck("a book at its first sentence has not been started", LibraryView.statusOf(started = false, scanning = false) == LibraryView.Status.NEW)
    ck("a book with a position has been started", LibraryView.statusOf(started = true, scanning = false) == LibraryView.Status.READING)

    ck("a page is shown when the book has one", LibraryView.positionOf(20, 3) == "p20")
    ck("a chapter is shown when there is no page", LibraryView.positionOf(0, 2) == "c3")
    ck("nothing is shown when neither is known", LibraryView.positionOf(0, 0) == "")

    println(if (failed == 0) "ALL PASS" else "FAILED $failed")
    if (failed != 0) kotlin.system.exitProcess(1)
}
