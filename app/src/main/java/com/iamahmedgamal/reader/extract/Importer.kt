package com.iamahmedgamal.reader.extract

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.iamahmedgamal.reader.data.Chapter
import com.iamahmedgamal.reader.data.Doc
import com.iamahmedgamal.reader.data.Store
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import net.dankito.readability4j.Readability4J
import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

class ImportException(msg: String) : Exception(msg)

/** Everything runs on the device. Call from a background thread. */
class Importer(private val ctx: Context, private val store: Store) {
    init { PDFBoxResourceLoader.init(ctx.applicationContext) }

    fun fromText(text: String, title: String?): Doc {
        val clean = ArabicFix.normalize(Text.clean(text))
        if (clean.isBlank()) throw ImportException("empty text")
        val t = title?.takeIf { it.isNotBlank() } ?: clean.lineSequence().first { it.isNotBlank() }.trim().take(60)
        return store.add(t, Text.chapterize(clean, t))
    }

    fun fromUrl(url: String): Doc {
        val html = download(url)
        val article = Readability4J(url, html).parse()
        val body = article.articleContent?.let { el ->
            el.select("p, h1, h2, h3, li, blockquote").joinToString("\n\n") { it.text() }
        }.orEmpty()
        val text = if (body.isBlank()) article.textContent.orEmpty() else body
        if (text.length < 80) throw ImportException("no readable article text at this link")
        val title = article.title?.takeIf { it.isNotBlank() } ?: URL(url).host
        return store.add(title, Text.chapterize(ArabicFix.normalize(Text.clean(text)), title))
    }

    fun fromUri(uri: Uri, mimeHint: String?): Doc {
        val name = displayName(uri)
        val mime = mimeHint ?: ctx.contentResolver.getType(uri) ?: ""
        val lower = name.lowercase()
        val title = name.substringBeforeLast('.').ifBlank { "Document" }
        return when {
            mime.contains("pdf") || lower.endsWith(".pdf") -> fromPdf(uri, title)
            mime.contains("epub") || lower.endsWith(".epub") -> fromEpub(uri, title)
            mime.contains("wordprocessingml") || lower.endsWith(".docx") -> fromDocx(uri, title)
            mime.startsWith("text/") || lower.endsWith(".txt") || lower.endsWith(".md") ->
                fromText(open(uri).readBytes().toString(Charsets.UTF_8), title)
            else -> throw ImportException("unsupported file type ($mime)")
        }
    }

    private fun open(uri: Uri) = ctx.contentResolver.openInputStream(uri) ?: throw ImportException("cannot open file")

    private fun displayName(uri: Uri): String =
        runCatching {
            ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (c.moveToFirst() && i >= 0) c.getString(i) else null
            }
        }.getOrNull() ?: (uri.lastPathSegment ?: "Document")

    private fun fromPdf(uri: Uri, title: String): Doc {
        // Keep a private copy: share-intent URIs expire, and background OCR can outlive the activity.
        val id = java.util.UUID.randomUUID().toString().take(12)
        val copy = store.sourcePdf(id)
        open(uri).use { i -> copy.outputStream().use { o -> i.copyTo(o) } }
        val pdf = try { PDDocument.load(copy) } catch (e: Exception) { copy.delete(); throw ImportException("cannot open this PDF") }
        pdf.use { d ->
            val pages = d.numberOfPages
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            // Sample 5 pages spread over the book (a text title page in front of a scanned body is common).
            val picks = (0 until minOf(pages, 5)).map { it * pages / minOf(pages, 5) + 1 }.distinct()
            val scannedPages = picks.count { pg ->
                stripper.startPage = pg; stripper.endPage = pg
                Ocr.looksScanned(stripper.getText(d), 1)
            }
            // When most sampled pages are scans the book goes to the page-by-page path, which reads the text layer where a page has one and OCR where it has none.
            if (scannedPages * 2 > picks.size) {
                // Scanned book: create empty chapters now, fill them by OCR in the background.
                val chapters = (0 until (pages + Ocr.PAGES_PER_CHAPTER - 1) / Ocr.PAGES_PER_CHAPTER).map { c ->
                    val from = c * Ocr.PAGES_PER_CHAPTER + 1
                    Chapter(ctx.getString(com.iamahmedgamal.reader.R.string.pages_range, from, minOf(from + Ocr.PAGES_PER_CHAPTER - 1, pages)), "")
                }
                val doc = store.add(title, chapters, id)
                store.setOcrNext(id, 0)
                OcrService.start(ctx)
                return doc
            }
            copy.delete()
            val pageTexts = ArrayList<String>()
            for (p in 1..pages) {
                stripper.startPage = p; stripper.endPage = p
                pageTexts.add(stripper.getText(d))
            }
            // running headers/footers (first or last lines repeating on 3+ pages) and bare page-number lines
            val raw = StringBuilder()
            for (t in Ocr.dropRepeatedEdges(pageTexts)) raw.append(Ocr.dropPageLines(t)).append("\n\n")
            val fixed = ArabicFix.fix(Text.clean(raw.toString()))
            return store.add(title, Text.chapterize(joinWrappedLines(fixed), title), id)
        }
    }

    /** PDF lines wrap mid-sentence; merge them back unless the line ends a sentence. */
    private fun joinWrappedLines(s: String): String {
        val sb = StringBuilder()
        for (line in s.lines()) {
            val t = line.trim()
            if (t.isEmpty()) { sb.append("\n\n"); continue }
            if (Text.headingRx.matches(t)) { if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append("\n"); sb.append(t).append("\n"); continue }
            if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append(' ')
            sb.append(t)
            if (Regex("[.!?؟:…]$").containsMatchIn(t) && t.length < 60) sb.append("\n")
        }
        return sb.toString()
    }

    private fun fromEpub(uri: Uri, title: String): Doc {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(open(uri)).use { z ->
            var e = z.nextEntry
            while (e != null) { if (!e.isDirectory) files[e.name] = z.readBytes(); e = z.nextEntry }
        }
        val container = files["META-INF/container.xml"]?.toString(Charsets.UTF_8)
            ?: throw ImportException("not a valid EPUB")
        val opfPath = Regex("full-path=\"([^\"]+)\"").find(container)?.groupValues?.get(1)
            ?: throw ImportException("EPUB has no package file")
        val opf = Jsoup.parse(files[opfPath]!!.toString(Charsets.UTF_8), "", org.jsoup.parser.Parser.xmlParser())
        val base = opfPath.substringBeforeLast('/', "")
        val manifest = opf.select("manifest > item").associate { it.attr("id") to it.attr("href") }
        val bookTitle = opf.selectFirst("metadata > dc|title, metadata > title")?.text()?.takeIf { it.isNotBlank() } ?: title
        val chapters = ArrayList<Chapter>()
        for (ref in opf.select("spine > itemref")) {
            val href = manifest[ref.attr("idref")] ?: continue
            val path = java.net.URLDecoder.decode(if (base.isEmpty()) href else "$base/$href", "UTF-8")
            val bytes = files[path] ?: continue
            val doc = Jsoup.parse(bytes.toString(Charsets.UTF_8))
            val text = doc.select("p, h1, h2, h3, h4, li, blockquote").joinToString("\n") { it.text() }
            if (text.trim().length < 40) continue
            val h = doc.selectFirst("h1, h2")?.text()?.takeIf { it.isNotBlank() }
                ?: "${bookTitle} (${chapters.size + 1})"
            chapters.addAll(chunkLong(h, ArabicFix.normalize(Text.clean(text))))
        }
        if (chapters.isEmpty()) throw ImportException("no readable text in EPUB")
        return store.add(bookTitle, chapters)
    }

    private fun chunkLong(title: String, text: String): List<Chapter> =
        if (text.length <= 12000) listOf(Chapter(title, text)) else Text.chapterize(text, title)

    private fun fromDocx(uri: Uri, title: String): Doc {
        var xml: String? = null
        ZipInputStream(open(uri)).use { z ->
            var e = z.nextEntry
            while (e != null) { if (e.name == "word/document.xml") { xml = z.readBytes().toString(Charsets.UTF_8); break }; e = z.nextEntry }
        }
        val x = xml ?: throw ImportException("not a valid Word file")
        val doc = Jsoup.parse(x, "", org.jsoup.parser.Parser.xmlParser())
        val text = doc.select("w|p").joinToString("\n") { p -> p.select("w|t").joinToString("") { it.text() } }
        if (text.isBlank()) throw ImportException("empty document")
        return store.add(title, Text.chapterize(ArabicFix.normalize(Text.clean(text)), title))
    }

    private fun download(url: String): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000; readTimeout = 20000; instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Reader/0.1")
            setRequestProperty("Accept-Language", "ar,en;q=0.8")
        }
        if (c.responseCode !in 200..299) throw ImportException("server answered ${c.responseCode}")
        return c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
    }
}
