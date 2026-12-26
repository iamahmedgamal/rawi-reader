import com.iamahmedgamal.reader.ui.LibraryView
import com.iamahmedgamal.reader.data.Library
import com.iamahmedgamal.reader.data.Progress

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

    // time left: a number only when this book has a measured pace behind it
    val fiveMin = 5L * 60_000
    ck("no pace yet means no number", Library.minutesLeft(10_000, 900, fiveMin - 1) == null)
    ck("too few words heard means no number", Library.minutesLeft(10_000, 39, fiveMin) == null)
    ck("nothing left means no number", Library.minutesLeft(0, 900, fiveMin) == null)
    // 900 words in five minutes is 180 wpm, so 9,000 left is 50 minutes
    ck("words left at the measured pace", Library.minutesLeft(9_000, 900, fiveMin) == 50)
    ck("a slower pace takes longer", Library.minutesLeft(9_000, 450, fiveMin) == 100)
    ck("a book with a minute left still says one", Library.minutesLeft(180, 900, fiveMin) == 1)
    ck("the floor is the five minute default", Library.PACE_FLOOR_MS == fiveMin)

    // a resume offset belongs to the sentence it was saved in
    ck("nothing moved keeps the offset", Library.resumeChar(140, Library.Moved.NO) == 140)
    ck("a moved chapter drops the offset", Library.resumeChar(140, Library.Moved.CHAPTER) == 0)
    ck("a moved sentence drops the offset", Library.resumeChar(140, Library.Moved.SENTENCE) == 0)
    ck("a negative offset is not a position", Library.resumeChar(-5, Library.Moved.NO) == 0)
    val original = Progress(5, 2)
    val remapped = Progress(1, 0)
    val localClamp = Library.clampWithReason(remapped, 2) { 4 }
    ck("post-remap clamp alone cannot detect movement", localClamp.moved == Library.Moved.NO)
    ck("original cursor compared to final remap drops stale char and reports chapter move",
        Library.movement(original, localClamp.progress) == Library.Moved.CHAPTER &&
        Library.resumeChar(12, Library.movement(original, localClamp.progress)) == 0)
    ck("same chapter with different sentence drops old char",
        Library.resumeChar(12, Library.movement(Progress(1, 2), Progress(1, 0))) == 0)
    ck("unchanged final cursor keeps char",
        Library.resumeChar(12, Library.movement(original, original)) == 12)
    ck("same numeric cursor with a changed physical chapter anchor drops old char",
        Library.resumeChar(12, Library.movement(original, original, 17, 12)) == 0)
    ck("missing page evidence does not invent movement",
        Library.movement(original, original, 0, 12) == Library.Moved.NO)

    // which books get a cover rendered: a scan, no cover, and not one that already failed
    val ids = listOf("a", "b", "c", "d")
    val scans = setOf("a", "b", "c")
    val covers = setOf("b")
    val failedCovers = setOf("c")
    val todo = Library.coversToRender(ids, { it in scans }, { it in covers }, { it in failedCovers }, 4)
    ck("only a book with a scan and no cover", todo == listOf("a"))
    ck("a scan that failed is not retried", "c" !in todo)
    ck("the limit is respected", Library.coversToRender(ids, { true }, { false }, { false }, 2).size == 2)

    // One status per book: the cell line is chosen by one state machine, so a book can never show two
    // states at once (the frame that started this read «...الصفحة ٤٢ خلصته») and never shows none.
    ck("a finished book says finished even with a note and a page",
        LibraryView.cellOf(true, LibraryView.Status.READING, true, "p42") == LibraryView.Cell.FINISHED)
    ck("a note beats the bare position",
        LibraryView.cellOf(false, LibraryView.Status.READING, true, "p42") == LibraryView.Cell.NOTE)
    ck("a scanning book says preparing",
        LibraryView.cellOf(false, LibraryView.Status.SCANNING, false, "p12") == LibraryView.Cell.SCANNING)
    ck("a page position shows the page",
        LibraryView.cellOf(false, LibraryView.Status.READING, false, "p42") == LibraryView.Cell.PAGE)
    ck("a chapter position shows the chapter",
        LibraryView.cellOf(false, LibraryView.Status.READING, false, "c3") == LibraryView.Cell.CHAPTER)
    ck("a new book says not started",
        LibraryView.cellOf(false, LibraryView.Status.NEW, false, "") == LibraryView.Cell.NEW)
    ck("a started book with no position still says something",
        LibraryView.cellOf(false, LibraryView.Status.READING, false, "") == LibraryView.Cell.READING)
    // every combination of the four inputs lands on exactly one cell, and a finished book never shows a
    // place: the two states that contradicted each other in the frame cannot be produced together
    var combos = 0
    var bad = 0
    for (fin in listOf(true, false)) for (st in LibraryView.Status.values())
        for (note in listOf(true, false)) for (pos in listOf("", "p1", "c2", "x")) {
            val c = LibraryView.cellOf(fin, st, note, pos)
            combos++
            if (fin && c != LibraryView.Cell.FINISHED) bad++
            if (!fin && c == LibraryView.Cell.FINISHED) bad++
        }
    ck("a finished book is never given a place, over all $combos combinations", bad == 0)

    println(if (failed == 0) "ALL PASS" else "FAILED $failed")
    if (failed != 0) kotlin.system.exitProcess(1)
}
