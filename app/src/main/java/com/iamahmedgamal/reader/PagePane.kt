package com.iamahmedgamal.reader

/**
 * What the page panel should show. The choice used to be a single `page > 0` in the composable, which
 * showed a blank surface when the scan was missing (a book imported before scans were kept, or one whose
 * scan the reader deleted on purpose). The three states are separate because they need three different
 * things on screen: the page, "nothing to show yet", and "the original page is gone, carry on from the
 * text". Pure, so the condition is tested rather than eyeballed.
 */
enum class PagePaneState { SHOW, NO_PAGE_YET, NO_FILE }

object PagePane {
    fun state(page: Int, fileExists: Boolean): PagePaneState = when {
        page <= 0 -> PagePaneState.NO_PAGE_YET
        !fileExists -> PagePaneState.NO_FILE
        else -> PagePaneState.SHOW
    }
}

/**
 * When the reader shows the preparing block. The old condition was `playing && sentCount == 0`, which
 * hid the whole thing while he was paused on an empty chapter, so the screen read as empty. The engine's
 * `preparing` flag is the only thing that decides; playing and the sentence count do not.
 */
object ReaderNotice {
    fun showPreparing(preparing: Boolean, playing: Boolean, sentCount: Int): Boolean = preparing
}
