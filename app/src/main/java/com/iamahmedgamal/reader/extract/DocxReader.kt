package com.iamahmedgamal.reader.extract

import org.jsoup.Jsoup

/** Word text out of word/document.xml: paragraphs in order, tabs and line breaks kept as spaces. */
object DocxReader {
    fun text(xml: String): String {
        val doc = Jsoup.parse(xml, "", org.jsoup.parser.Parser.xmlParser())
        val out = doc.select("w|p").joinToString("\n") { p ->
            val sb = StringBuilder()
            for (n in p.select("w|t, w|tab, w|br")) {
                when (n.tagName()) {
                    "w:t" -> sb.append(n.wholeText())
                    else -> sb.append(' ')
                }
            }
            sb.toString().trim()
        }
        if (out.isBlank()) throw ImportException("empty document")
        return out
    }
}
