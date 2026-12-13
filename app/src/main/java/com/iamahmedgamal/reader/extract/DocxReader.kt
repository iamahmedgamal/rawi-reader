package com.iamahmedgamal.reader.extract

import com.iamahmedgamal.reader.data.Chapter
import org.jsoup.Jsoup

/**
 * Word text out of word/document.xml.
 *
 * A paragraph is taken once: Word puts a text box's paragraphs inside the paragraph that anchors
 * them, and walking every w:p collected that text twice. Tabs and line breaks become spaces so a
 * sentence is not cut in two.
 *
 * Word also knows which paragraphs are headings, and a manuscript uses that: [sections] reads the
 * Heading styles and gives the book real chapters, instead of guessing from the words in the text
 * (which is all [Text.chapterize] can do when nothing marks a heading).
 */
object DocxReader {

    class Para(val text: String, val heading: Boolean)

    fun text(xml: String): String = paragraphs(xml).joinToString("\n") { it.text }

    fun paragraphs(xml: String): List<Para> {
        val doc = Jsoup.parse(xml, "", org.jsoup.parser.Parser.xmlParser())
        val out = ArrayList<Para>()
        for (p in doc.select("w|p")) {
            // a paragraph inside another paragraph is a text box: its text is read with its anchor
            if (p.parents().any { it.tagName() == "w:p" }) continue
            val sb = StringBuilder()
            for (n in p.select("w|t, w|tab, w|br, w|cr")) {
                when (n.tagName()) {
                    "w:t" -> sb.append(n.wholeText())
                    else -> sb.append(' ')
                }
            }
            val style = p.selectFirst("w|pPr > w|pStyle")?.let { it.attr("w:val").ifEmpty { it.attr("val") } }.orEmpty()
            out.add(Para(sb.toString().trim(), isHeadingStyle(style)))
        }
        if (out.none { it.text.isNotBlank() }) throw ImportException("empty document")
        return out
    }

    private fun isHeadingStyle(style: String): Boolean {
        val s = style.lowercase()
        return s.startsWith("heading") || s == "title" || s == "subtitle" ||
            s.startsWith("عنوان") || s.startsWith("titre") || s.startsWith("berschrift")
    }

    /**
     * Chapters from the document's own heading styles. Null when the document has fewer than two
     * headings, which means it is a plain manuscript and the caller should fall back to splitting on
     * the text itself.
     */
    fun sections(
        xml: String,
        fallbackTitle: String,
        keepTashkeel: Boolean = false,
        raws: MutableList<String>? = null,
    ): List<Chapter>? {
        val paras = paragraphs(xml)
        val heads = paras.withIndex().filter { it.value.heading && it.value.text.isNotBlank() }
        if (heads.size < 2) return null
        val out = ArrayList<Chapter>()
        // one raw text per chapter, when the split stays one for one; a section long enough to be cut
        // into several chapters cannot give one, and then the caller falls back to the whole book's text
        var exact = true

        fun rawOf(from: Int, to: Int): String =
            Text.clean(paras.subList(from, to).joinToString("\n") { it.text }).trim()

        fun body(from: Int, to: Int): String = ArabicFix.normalize(rawOf(from, to), keepTashkeel).trim()

        val pre = body(0, heads.first().index)
        if (pre.length > 200) {
            out.add(Chapter(fallbackTitle, pre))
            raws?.add(rawOf(0, heads.first().index))
        }
        for ((n, h) in heads.withIndex()) {
            val end = heads.getOrNull(n + 1)?.index ?: paras.size
            val text = body(h.index + 1, end)
            if (text.isEmpty()) continue
            val name = h.value.text.take(120)
            if (text.length <= 12000) {
                out.add(Chapter(name, text))
                raws?.add(rawOf(h.index + 1, end))
            } else {
                out.addAll(Text.chapterize(text, name))
                exact = false
            }
        }
        if (!exact) raws?.clear()
        return if (out.isEmpty()) null else out
    }
}
