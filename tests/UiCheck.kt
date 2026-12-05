import com.iamahmedgamal.reader.PagePane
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

    println(if (failed == 0) "ALL PASS" else "$failed FAILED")
    if (failed > 0) kotlin.system.exitProcess(1)
}
