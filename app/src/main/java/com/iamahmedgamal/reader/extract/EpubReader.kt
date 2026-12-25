package com.iamahmedgamal.reader.extract

import com.iamahmedgamal.reader.data.Chapter
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * EPUB text out of its unzipped files (path to bytes). No Android, so it can be tested on a laptop.
 *
 * Three things a real Arabic book does that a naive spine walk gets wrong, all seen in files from
 * the Internet Archive's Arabic collection:
 *  - the book's front matter is a producer notice ("This book was produced in EPUB format by the
 *    Internet Archive…") that sits in the spine like a chapter, so it gets read aloud as page one;
 *  - a scan converted to EPUB is one XHTML file per page, so 1,637 pages became 1,637 chapters with
 *    no titles at all ("WAQ94636 (1)" … "WAQ94636 (1637)");
 *  - the title in the metadata can be the file's name ("pdf ارتياض العلوم…").
 * So: producer pages are dropped, spine files are grouped into chapters of a readable size, chapter
 * titles come from the book's own table of contents before its headings, and the title is cleaned.
 */
object EpubReader {
    private class Part(val title: String?, val text: String, val raw: String = "")

    class Book(
        val title: String,
        val chapters: List<Chapter>,
        val keepTashkeel: Boolean = false,
        /** The spine's text before normalisation, kept so the tashkeel switch can re-derive from it. */
        val raw: String = "",
        /** One raw text per chapter when the spine maps onto the chapter list one for one, else empty. */
        val chapterRaws: List<String> = emptyList(),
    )

    /** Same size Text.chapterize aims a chapter at; a chapter list of 1,600 entries is not navigable. */
    private const val CHAPTER_TARGET = 4000

    /** Below this a spine file carries no reading (a cover, a blank page, a one-word caption). */
    private const val MIN_TEXT = 40


    fun read(files: Map<String, ByteArray>, fallbackTitle: String): Book =
        read(object : EpubFiles {
            override val keys = files.keys
            override fun get(path: String) = files[path]
        }, fallbackTitle)

    fun read(files: EpubFiles, fallbackTitle: String): Book {
        val opfPath = packagePath(files) ?: throw ImportException("not a valid EPUB")
        val opfBytes = files[opfPath] ?: throw ImportException("EPUB package file is missing")
        val opf = Jsoup.parse(TextDecoding.decode(opfBytes), "", org.jsoup.parser.Parser.xmlParser())
        val opfDir = dirOf(opfPath)

        val manifest = LinkedHashMap<String, String>()
        for (item in opf.select("manifest > item")) {
            val id = item.attr("id"); val href = item.attr("href")
            if (id.isNotEmpty() && href.isNotEmpty()) manifest[id] = href
        }
        val title = cleanTitle(opf.selectFirst("metadata > dc|title, metadata > title")?.text(), fallbackTitle)
        val toc = tocLabels(files, opf, opfDir, manifest)

        // Read the spine's raw text first and only then normalise it: whether the book keeps its tashkeel
        // is a property of the whole book, and it has to be known before the first chapter is normalised.
        class RawPart(val label: String?, val heading: String?, val raw: String)
        val raws = ArrayList<RawPart>()
        var rawChars = 0L
        for (ref in opf.select("spine > itemref")) {
            val href = manifest[ref.attr("idref")] ?: continue
            val path = resolve(opfDir, href.substringBefore('#'))
            val bytes = files[path] ?: continue
            val doc = Jsoup.parse(TextDecoding.decode(bytes))
            val raw = HtmlText.of(doc)
            if (raw.trim().length < MIN_TEXT) continue
            if (Boilerplate.isProducerPage(raw)) continue
            rawChars += raw.length.toLong()
            if (rawChars > ImportLimits.MAX_TEXT_CHARS) ImportLimits.tooLarge()
            val heading = doc.selectFirst("h1, h2, h3")?.text()?.trim()?.takeIf { it.isNotEmpty() && it.length <= 120 }
            raws.add(RawPart(toc[path], heading, raw))
        }
        val keep = Tashkeel.keep(raws.joinToString("\n") { it.raw })
        val parts = ArrayList<Part>()
        for (r in raws) {
            val body = Boilerplate.clean(ArabicFix.normalize(Text.clean(r.raw), keep)).trim()
            if (body.length < MIN_TEXT) continue
            parts.add(Part(r.label ?: r.heading, body, Text.clean(r.raw).trim()))
        }
        if (parts.isEmpty()) throw ImportException("no readable text in EPUB")
        val chapterRaws = ArrayList<String>()
        val chapters = chaptersOf(title, parts, chapterRaws)
        return Book(title, chapters, keep, raws.joinToString("\n") { it.raw }, chapterRaws)
    }

    /**
     * Groups the spine into chapters. A file with its own title (table of contents entry or heading)
     * is a chapter on its own, so a book that is one file per chapter keeps exactly that structure.
     * Untitled files are joined until the chapter reaches [CHAPTER_TARGET]: a scan converted to EPUB
     * is one file per page, and 1,637 pages should not be 1,637 chapters.
     */
    private fun chaptersOf(bookTitle: String, parts: List<Part>, raws: MutableList<String>? = null): List<Chapter> {
        val out = ArrayList<Chapter>()
        val cur = StringBuilder()
        val curRaw = StringBuilder()
        var curTitle: String? = null
        // one raw text per chapter, when the split stays one for one
        var exact = true

        fun flush() {
            val text = cur.toString().trim()
            val raw = curRaw.toString().trim()
            cur.setLength(0)
            curRaw.setLength(0)
            val t = curTitle
            curTitle = null
            if (text.isEmpty()) return
            // an untitled chapter is numbered by its place in the book, so the list reads in order
            val name = t ?: "$bookTitle (${out.size + 1})"
            if (text.length <= CHAPTER_TARGET * 3) {
                out.add(Chapter(name, text))
                raws?.add(raw)
            } else {
                out.addAll(Text.chapterize(text, name))
                exact = false
            }
        }

        for (p in parts) {
            if (p.title != null) {
                flush()
                curTitle = p.title
                cur.append(p.text)
                curRaw.append(p.raw)
                flush()
                continue
            }
            if (cur.isNotEmpty()) { cur.append("\n\n"); curRaw.append("\n\n") }
            cur.append(p.text)
            curRaw.append(p.raw)
            if (cur.length >= CHAPTER_TARGET) flush()
        }
        flush()
        if (out.isEmpty()) throw ImportException("no readable text in EPUB")
        if (!exact) raws?.clear()
        return out
    }

    // ---- package, spine and table of contents ----

    /** The package document, from the container when it is there and from the file list when it is not. */
    private fun packagePath(files: EpubFiles): String? {
        files["META-INF/container.xml"]?.let { bytes ->
            Regex("full-path=\"([^\"]+)\"").find(TextDecoding.decode(bytes))?.let { return resolve("", it.groupValues[1]) }
        }
        return files.keys.firstOrNull { it.endsWith(".opf", ignoreCase = true) }
    }

    /** Where the book's own table of contents says each file starts, keyed by the file it points at. */
    private fun tocLabels(
        files: EpubFiles,
        opf: Document,
        opfDir: String,
        manifest: Map<String, String>,
    ): Map<String, String> {
        val labels = LinkedHashMap<String, String>()

        // EPUB 3: the manifest item marked as the navigation document
        val navHref = opf.select("manifest > item")
            .firstOrNull { it.attr("properties").split(Regex("\\s+")).contains("nav") }?.attr("href")
        if (navHref != null) {
            val navPath = resolve(opfDir, navHref.substringBefore('#'))
            files[navPath]?.let { bytes ->
                val nav = Jsoup.parse(TextDecoding.decode(bytes))
                val navDir = dirOf(navPath)
                val anchors = nav.select("nav a[href]").ifEmpty { nav.select("a[href]") }
                for (a in anchors) {
                    val label = a.text().trim()
                    if (label.isEmpty()) continue
                    labels.putIfAbsent(resolve(navDir, a.attr("href").substringBefore('#')), label)
                }
            }
        }

        // EPUB 2: the NCX
        val ncxPath = manifest.values.firstOrNull { it.endsWith(".ncx", ignoreCase = true) }
            ?.let { resolve(opfDir, it.substringBefore('#')) }
        if (ncxPath != null) {
            files[ncxPath]?.let { bytes ->
                val ncx = Jsoup.parse(TextDecoding.decode(bytes), "", org.jsoup.parser.Parser.xmlParser())
                val ncxDir = dirOf(ncxPath)
                for (point in ncx.select("navPoint")) {
                    val src = point.selectFirst("content")?.attr("src") ?: continue
                    val label = point.selectFirst("navLabel > text")?.text()?.trim() ?: continue
                    if (label.isEmpty()) continue
                    labels.putIfAbsent(resolve(ncxDir, src.substringBefore('#')), label)
                }
            }
        }
        return labels
    }

    private fun dirOf(path: String): String = if ('/' in path) path.substringBeforeLast('/') else ""

    /**
     * Resolves an href against the directory of the file that holds it. Percent-escapes are decoded
     * (a real book had "ch%201.xhtml") and ".." segments are folded, since the path is used as a key
     * into the zip.
     */
    private fun resolve(baseDir: String, href: String): String {
        val decoded = runCatching { java.net.URLDecoder.decode(href.replace("+", "%2B"), "UTF-8") }.getOrDefault(href)
        val raw = when {
            decoded.startsWith("/") -> decoded.trimStart('/')
            baseDir.isEmpty() -> decoded
            else -> "$baseDir/$decoded"
        }
        val out = ArrayList<String>()
        for (seg in raw.split('/')) when (seg) {
            "", "." -> {}
            ".." -> if (out.isNotEmpty()) out.removeAt(out.size - 1)
            else -> out.add(seg)
        }
        return out.joinToString("/")
    }

    /**
     * The metadata title, minus the file name it often is. "pdf ارتياض العلوم - مشاري الشثري" and
     * "كتاب.epub" are file names, not titles, and the reader shows this on the shelf.
     */
    private fun cleanTitle(raw: String?, fallback: String): String {
        var t = raw?.trim().orEmpty()
        if (t.isEmpty()) t = fallback
        t = t.removeSuffix(".epub").removeSuffix(".EPUB").removeSuffix(".Epub")
        t = t.replace(Regex("(?i)^pdf[\\s_-]+"), "").replace(Regex("(?i)[\\s_-]+pdf$"), "")
        t = t.replace(Regex("\\s+"), " ").trim()
        return t.ifEmpty { fallback }.take(120)
    }
}

/**
 * Reading order text out of one XHTML file.
 *
 * Only the outermost block is taken: a <p> inside a <blockquote>, or a <p> inside a list item, used to
 * be collected twice, which repeats a paragraph in the book and in the voice. Files whose text sits in
 * bare <div>s with <br> line breaks (common in old converters) have no block elements at all, so that
 * layout is read as a fallback instead of losing the chapter.
 */
object HtmlText {
    private const val BLOCKS = "p, h1, h2, h3, h4, h5, h6, li, blockquote, dd, dt, pre, figcaption, td"

    fun of(doc: Document): String {
        val body = doc.body() ?: return ""
        body.select("script, style, head, title").remove()
        val matched = body.select(BLOCKS)
        val kept = ArrayList<Element>(matched.size)
        val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Element, Boolean>())
        seen.addAll(matched)
        for (el in matched) if (el.parents().none { it in seen }) kept.add(el)
        var text = kept.joinToString("\n") { it.text().trim() }.trim()
        if (text.length >= 40) return text

        // no block elements: take the innermost divs that hold text
        val leaves = body.select("div").toList().filter { it.select("div, p").isEmpty() && it.text().isNotBlank() }
        text = leaves.joinToString("\n") { it.text().trim() }.trim()
        if (text.length >= 40) return text
        return body.text().trim()
    }
}
