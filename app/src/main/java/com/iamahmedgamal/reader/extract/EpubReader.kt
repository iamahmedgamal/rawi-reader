package com.iamahmedgamal.reader.extract

import com.iamahmedgamal.reader.data.Chapter
import org.jsoup.Jsoup

/** EPUB text out of its unzipped files (path to bytes). No Android, so it can be tested on a laptop. */
object EpubReader {
    class Book(val title: String, val chapters: List<Chapter>)

    fun read(files: Map<String, ByteArray>, fallbackTitle: String): Book {
        val container = files["META-INF/container.xml"]?.toString(Charsets.UTF_8) ?: throw ImportException("not a valid EPUB")
        val opfPath = Regex("full-path=\"([^\"]+)\"").find(container)?.groupValues?.get(1)
            ?: throw ImportException("EPUB has no package file")
        val opfBytes = files[opfPath] ?: throw ImportException("EPUB package file is missing")
        val opf = Jsoup.parse(opfBytes.toString(Charsets.UTF_8), "", org.jsoup.parser.Parser.xmlParser())
        val base = opfPath.substringBeforeLast('/', "")
        val manifest = opf.select("manifest > item").associate { it.attr("id") to it.attr("href") }
        val title = opf.selectFirst("metadata > dc|title, metadata > title")?.text()?.takeIf { it.isNotBlank() } ?: fallbackTitle
        val chapters = ArrayList<Chapter>()
        for (ref in opf.select("spine > itemref")) {
            val href = manifest[ref.attr("idref")] ?: continue
            val clean = href.substringBefore('#')
            val path = java.net.URLDecoder.decode(if (base.isEmpty()) clean else "$base/$clean", "UTF-8")
            val bytes = files[path] ?: continue
            val doc = Jsoup.parse(bytes.toString(Charsets.UTF_8))
            val text = doc.select("p, h1, h2, h3, h4, li, blockquote").joinToString("\n") { it.text() }
            if (text.trim().length < 40) continue
            val h = doc.selectFirst("h1, h2")?.text()?.takeIf { it.isNotBlank() } ?: "$title (${chapters.size + 1})"
            val body = ArabicFix.normalize(Text.clean(text))
            chapters.addAll(if (body.length <= 12000) listOf(Chapter(h, body)) else Text.chapterize(body, h))
        }
        if (chapters.isEmpty()) throw ImportException("no readable text in EPUB")
        return Book(title, chapters)
    }
}
