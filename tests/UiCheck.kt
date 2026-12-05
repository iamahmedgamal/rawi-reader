import com.iamahmedgamal.reader.ui.ReadingWindow
import com.iamahmedgamal.reader.PagePane
import com.iamahmedgamal.reader.PageRender
import com.iamahmedgamal.reader.PagePaneState
import com.iamahmedgamal.reader.ReaderNotice

/**
 * The page panel's choice, tested as a condition. The mutation guard is deliberate: each check fails if
 * someone collapses the three states back into one `if`, which is exactly how the blank panel came back
 * before.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    ck("a page with its file shows the page", PagePane.state(7, true) == PagePaneState.SHOW)
    ck("a page whose file is gone does not show a blank panel",
        PagePane.state(7, false) == PagePaneState.NO_FILE)
    ck("no page yet is its own state, not the missing-file one",
        PagePane.state(0, true) == PagePaneState.NO_PAGE_YET)
    ck("no page and no file still reads as no page yet",
        PagePane.state(0, false) == PagePaneState.NO_PAGE_YET)
    ck("a negative page cannot ask for a file", PagePane.state(-3, false) == PagePaneState.NO_PAGE_YET)
    ck("mutation guard: missing file never resolves to SHOW",
        (1..50).none { PagePane.state(it, false) == PagePaneState.SHOW })
    ck("mutation guard: a ready page with a file is never the gone-file state",
        (1..50).none { PagePane.state(it, true) == PagePaneState.NO_FILE })

    // the preparing block: it must show whether he is playing or paused on an empty chapter
    ck("preparing shows while paused on an empty chapter", ReaderNotice.showPreparing(preparing = true, playing = false, sentCount = 0))
    ck("preparing shows while playing an empty chapter", ReaderNotice.showPreparing(preparing = true, playing = true, sentCount = 0))
    ck("preparing shows while playing a chapter that has text so far", ReaderNotice.showPreparing(preparing = true, playing = true, sentCount = 3))
    ck("no preparing block once the engine says the chapter is ready", !ReaderNotice.showPreparing(preparing = false, playing = true, sentCount = 40))
    ck("mutation guard: paused never hides a preparing chapter",
        (0..5).none { !ReaderNotice.showPreparing(preparing = true, playing = false, sentCount = it) })

    // the page render runs on its own thread now: a finished render must not draw a page he has left
    ck("the page on screen with a bitmap is not rendered again", !PageRender.needed(index = 4, shown = 4, requested = -1, hasBitmap = true))
    ck("the page on screen with no bitmap is rendered", PageRender.needed(index = 4, shown = 4, requested = -1, hasBitmap = false))
    ck("a page already being rendered is not queued twice", !PageRender.needed(index = 5, shown = 4, requested = 5, hasBitmap = true))
    ck("a new page while another renders is requested", PageRender.needed(index = 6, shown = 4, requested = 5, hasBitmap = true))
    ck("a finished render from the current request is kept", PageRender.keep(finishedGen = 7, currentGen = 7, hasRenderer = true))
    ck("a render superseded by a newer page is dropped", !PageRender.keep(finishedGen = 6, currentGen = 7, hasRenderer = true))
    ck("a render finished after the reader closed is dropped", !PageRender.keep(finishedGen = 7, currentGen = 7, hasRenderer = false))
    ck("mutation guard: no superseded generation is ever kept",
        (1..20).none { PageRender.keep(finishedGen = it, currentGen = it + 1, hasRenderer = true) })
    ck("mutation guard: no closed view ever keeps a render",
        (0..20).none { PageRender.keep(finishedGen = it, currentGen = it, hasRenderer = false) })


    // the reading window (ReadingWindow): two sentences above the current one, and never the wrong ones
    val five = listOf("a", "b", "c", "d", "e")
    ck("the first sentence has nothing above it", ReadingWindow.previous(five, 0).isEmpty())
    ck("the second sentence has one above it", ReadingWindow.previous(five, 1) == listOf("a"))
    ck("the third has two", ReadingWindow.previous(five, 2) == listOf("a", "b"))
    ck("the fifth still has only two", ReadingWindow.previous(five, 4) == listOf("c", "d"))
    ck("an index past the end shows nothing", ReadingWindow.previous(five, 9).isEmpty())
    ck("a sentence is found where it is", ReadingWindow.indexOf(five, "c") == 2)
    ck("a sentence with stray spaces is still found", ReadingWindow.indexOf(listOf("a  b"), "a b") == 0)
    ck("a sentence that is not there is -1", ReadingWindow.indexOf(five, "zz") == -1)
    ck("an empty sentence is -1", ReadingWindow.indexOf(five, "  ") == -1)

    println(if (failed == 0) "ALL PASS" else "$failed FAILED")
    if (failed > 0) kotlin.system.exitProcess(1)
}
