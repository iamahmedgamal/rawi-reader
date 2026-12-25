package com.iamahmedgamal.reader.pager

import com.iamahmedgamal.reader.extract.PageAlign
import com.iamahmedgamal.reader.extract.Text

/** Exact generated-page cursor. It never guesses a repeated phrase or word by spelling. */
object GeneratedPageCursor {
    data class Span(val sentence: String, val range: IntRange)
    data class Presentation(val shown: String, val sentences: List<Span>)
    data class Position(val page: PageLayout.Page, val boxes: List<PageAlign.Word>)

    /**
     * Build the rendered chapter and a parallel offset for every sentence in the service's sentence
     * order. Guard notice lines are visible, but never counted as spoken sentences. Newline is already
     * a sentence delimiter in Text.sentences; splitting line by line retains its exact ordering.
     */
    fun present(text: String, notice: (String) -> String?): Presentation {
        val shown = StringBuilder(text.length)
        val spans = ArrayList<Span>()
        text.lineSequence().forEachIndexed { i, line ->
            if (i > 0) shown.append('\n')
            val base = shown.length
            val replacement = notice(line)
            if (replacement != null) shown.append(replacement)
            else {
                shown.append(line)
                var next = 0
                for (sentence in Text.sentences(line)) {
                    val start = line.indexOf(sentence, next)
                    // Fail closed: if a source anchor cannot be matched, keep the index but no box.
                    val range = if (start < 0) IntRange.EMPTY else
                        (base + start) until (base + start + sentence.length)
                    spans.add(Span(sentence, range))
                    if (start >= 0) next = start + sentence.length
                }
            }
        }
        return Presentation(shown.toString(), spans)
    }

    /**
     * A production cursor always supplies its exact sentence index. For standalone previews with no
     * cursor, permit a unique complete sentence only; never arbitrarily pick the first duplicate.
     */
    fun locate(pages: List<PageLayout.Page>, presentation: Presentation, sentenceIndex: Int?,
               sentence: String, wordIndex: Int): Position? {
        val spans = presentation.sentences
        val span = if (sentenceIndex != null) spans.getOrNull(sentenceIndex)?.takeIf { it.sentence == sentence }
        else spans.singleOrNull { it.sentence == sentence }
        if (span == null || span.range.isEmpty()) return null
        // Match WordHighlight.indexAt's UTF-16/letter-or-digit definition exactly, including
        // punctuation and harakat boundaries; don't reinterpret a word as a whitespace token.
        var localWord = -1
        var wordRange: IntRange? = null
        var at = 0
        while (wordIndex >= 0 && at < span.sentence.length) {
            if (!span.sentence[at].isLetterOrDigit()) { at++; continue }
            val first = at
            while (at < span.sentence.length && span.sentence[at].isLetterOrDigit()) at++
            if (++localWord == wordIndex) {
                wordRange = (span.range.first + first) until (span.range.first + at)
                break
            }
        }
        fun boxes(page: PageLayout.Page, range: IntRange): List<PageAlign.Word> =
            page.lines.flatMap { line ->
                line.words.zip(line.ranges).filter { (_, at) ->
                    at.first <= range.last && range.first <= at.last
                }.map { it.first }
            }
        // If a sentence straddles pages, follow the timed word onto its own page. If timing/text
        // cannot be aligned, highlight the first exact visible portion of that sentence instead.
        val exactWordRange = wordRange
        if (exactWordRange != null) for (p in pages) {
            val found = boxes(p, exactWordRange)
            if (found.isNotEmpty()) return Position(p, found)
        }
        for (p in pages) {
            val found = boxes(p, span.range)
            if (found.isNotEmpty()) return Position(p, found)
        }
        return null
    }
}
