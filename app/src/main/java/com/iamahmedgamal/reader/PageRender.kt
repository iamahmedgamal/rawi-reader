package com.iamahmedgamal.reader

/**
 * The two decisions the page surface makes about a render that happens on another thread, kept here as
 * arithmetic so they are tested rather than eyeballed on a phone.
 *
 * Rendering a page off the UI thread means a finished render can arrive after it has been made pointless:
 * he turned two pages while the first was still drawing, or he left the reader and the view was closed.
 * Drawing that bitmap anyway would show the wrong page, so the answer is a generation number, and the
 * only thing that has to be right is the comparison.
 */
object PageRender {

    /**
     * Whether a page that is already shown makes this request unnecessary. Asking again for the page that
     * is on screen with a bitmap in hand does nothing; asking for the page already being rendered does not
     * queue the same work twice.
     */
    fun needed(index: Int, shown: Int, requested: Int, hasBitmap: Boolean): Boolean =
        !(index == shown && hasBitmap) && index != requested

    /**
     * Whether a finished render should be shown: only if no newer request or close has happened since it
     * started, and only while the book is still open. A stale bitmap is dropped, not drawn.
     */
    fun keep(finishedGen: Int, currentGen: Int, hasRenderer: Boolean): Boolean =
        hasRenderer && finishedGen == currentGen
}
