package com.iamahmedgamal.reader.extract

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.iamahmedgamal.reader.data.Chapter
import com.iamahmedgamal.reader.data.Doc
import com.iamahmedgamal.reader.data.Store
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import net.dankito.readability4j.Readability4J
import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.URL

/** Everything runs on the device. Call from a background thread. */
class Importer(private val ctx: Context, private val store: Store) {
    init { PDFBoxResourceLoader.init(ctx.applicationContext) }

    fun fromText(text: String, title: String?): Doc {
        ImportLimits.checkTextLength(text.length)
        // the book's own text decides whether its marks are the reading or noise on top of it
        val keep = Tashkeel.keep(text)
        val clean = ArabicFix.normalize(Text.clean(text), keep)
        if (clean.isBlank()) throw ImportException("empty text")
        val t = title?.takeIf { it.isNotBlank() } ?: clean.lineSequence().first { it.isNotBlank() }.trim().take(60)
        return store.add(t, Text.chapterize(clean, t)).also {
            store.setKind(it.id, "text")
            store.setKeepTashkeel(it.id, keep)
            store.saveRawText(it.id, text)
        }
    }

    fun fromUrl(url: String): Doc {
        if (!ImportKinds.classifyLink(url)) throw ImportException("unsupported file type (link)")
        val kind = ImportKinds.linkKind(url)
        if (kind != ImportKind.UNSUPPORTED) return fromFileLink(url, kind)
        val html = download(url)
        val article = Readability4J(url, html).parse()
        val body = article.articleContent?.let { el ->
            el.select("p, h1, h2, h3, li, blockquote").joinToString("\n\n") { it.text() }
        }.orEmpty()
        val text = if (body.isBlank()) article.textContent.orEmpty() else body
        ImportLimits.checkTextLength(text.length)
        if (text.length < 80) throw ImportException("no readable article text at this link")
        val title = article.title?.takeIf { it.isNotBlank() } ?: URL(url).host
        return store.add(title, Text.chapterize(ArabicFix.normalize(Text.clean(text)), title)).also { store.setKind(it.id, "link") }
    }

    /**
     * [password] is the password the reader typed for a locked PDF, and is only ever used for that: it is
     * not stored with the book, not kept on the document and not written to a log.
     */
    fun fromUri(uri: Uri, mimeHint: String?, nameHint: String? = null, password: String? = null): Doc {
        val name = nameHint ?: displayName(uri)
        val mime = mimeHint ?: ctx.contentResolver.getType(uri) ?: ""
        val title = name.substringBeforeLast('.').ifBlank { "Document" }
        return when (ImportKinds.classify(name, mime)) {
            ImportKind.PDF -> fromPdf(uri, title, password)
            ImportKind.EPUB -> fromEpub(uri, title)
            ImportKind.DOCX -> fromDocx(uri, title)
            ImportKind.TEXT -> fromText(TextDecoding.decode(open(uri).use { ImportLimits.read(it, ImportLimits.MAX_TEXT_BYTES) }), title)
            ImportKind.UNSUPPORTED -> {
                // Keep routing and its existing pure regression suite on the same code path.
                if (mime.contains("msword") || name.endsWith(".doc", ignoreCase = true))
                    throw ImportException("the old .doc format is not supported")
                throw ImportException("unsupported file type ($mime)")
            }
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

    private fun fromPdf(uri: Uri, title: String, password: String? = null): Doc {
        // Keep a private copy: share-intent URIs expire, and background OCR can outlive the activity.
        val id = java.util.UUID.randomUUID().toString().take(12)
        val copy = store.sourcePdf(id)
        open(uri).use { i -> ImportLimits.copyFile(i, copy, ImportLimits.diskLimit(copy.parentFile!!, ImportLimits.MAX_PDF_BYTES)) }
        // A locked PDF is not a broken one: "it has a password" tells the reader what to do, "we could not open
        // it" only tells him the app failed. PDFBox throws InvalidPasswordException for exactly that case.
        val pdf = try {
            // the empty string is not a password: PDFBox accepts it for a file that only has an owner
            // password, and passing it would look like the reader typed something
            val maxScratch = ImportLimits.diskLimit(ctx.cacheDir, ImportLimits.MAX_PDF_BYTES)
            if (maxScratch < 32L * 1024 * 1024) ImportLimits.tooLarge()
            val memory = MemoryUsageSetting.setupMixed(32L * 1024 * 1024, maxScratch).setTempDir(ctx.cacheDir)
            if (password.isNullOrEmpty()) PDDocument.load(copy, memory) else PDDocument.load(copy, password, memory)
        } catch (e: InvalidPasswordException) {
            copy.delete()
            // two sentences, not one: the first asks for a password, the second says the one given was
            // wrong. Telling a reader who just typed a password that the file "is locked" is a dead end.
            throw ImportException(
                if (password.isNullOrEmpty()) "this PDF is locked with a password" else "wrong password for this PDF"
            )
        } catch (e: ImportException) {
            copy.delete(); throw e
        } catch (e: Exception) {
            copy.delete(); throw ImportException("cannot open this PDF")
        }
        try { pdf.use { d ->
            val pages = d.numberOfPages
            if (pages > ImportLimits.MAX_PDF_PAGES) ImportLimits.tooLarge()
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            // Any content-bearing page with an unreliable layer must remain recoverable.
            // Check sampling only as an early exit; the full text loop checks every page.
            fun needsOcr(page: String, index: Int): Boolean =
                PageText.needsOcr(page, d.getPage(index - 1).hasContents())

            fun queueOcr(): Doc {
                // PdfRenderer on older Android versions cannot reopen a password-protected file. The
                // password is never saved: keep a readable copy only in the app's private storage.
                if (d.isEncrypted) {
                    val unlocked = java.io.File.createTempFile("$id-", ".pdf", copy.parentFile)
                    try {
                        d.setAllSecurityToBeRemoved(true)
                        val limit = ImportLimits.diskLimit(unlocked.parentFile!!, ImportLimits.MAX_PDF_BYTES)
                        ImportLimits.boundedOutput(unlocked.outputStream().buffered(), limit).use { d.save(it) }
                        if (!unlocked.renameTo(copy)) throw ImportException("cannot open this PDF")
                    } catch (e: ImportException) {
                        copy.delete(); throw e
                    } catch (e: Exception) {
                        copy.delete(); throw ImportException("cannot open this PDF")
                    } finally { unlocked.delete() }
                }
                // Scanned book: create empty chapters now, fill them by OCR in the background.
                val chapters = (0 until (pages + Ocr.PAGES_PER_CHAPTER - 1) / Ocr.PAGES_PER_CHAPTER).map { c ->
                    val from = c * Ocr.PAGES_PER_CHAPTER + 1
                    Chapter(ctx.getString(com.iamahmedgamal.reader.R.string.pages_range, from, minOf(from + Ocr.PAGES_PER_CHAPTER - 1, pages)), "")
                }
                val doc = store.add(title, chapters, id)
                store.setKind(id, "pdf")
                store.setOcrNext(id, 0)
                if (!OcrService.start(ctx)) store.setOcrNote(id, 1)
                return doc
            }
            val picks = (0 until minOf(pages, 5)).map { it * pages / minOf(pages, 5) + 1 }.distinct()
            if (picks.any { pg ->
                if (Thread.currentThread().isInterrupted) throw InterruptedException("import cancelled")
                stripper.startPage = pg; stripper.endPage = pg
                needsOcr(stripper.getText(d), pg)
            }) return queueOcr()
            val pageTexts = ArrayList<String>()
            var totalChars = 0L
            for (p in 1..pages) {
                if (Thread.currentThread().isInterrupted) throw InterruptedException("import cancelled")
                stripper.startPage = p; stripper.endPage = p
                val page = stripper.getText(d)
                if (needsOcr(page, p)) return queueOcr()
                totalChars += page.length.toLong()
                if (totalChars > ImportLimits.MAX_TEXT_CHARS) ImportLimits.tooLarge()
                pageTexts.add(page)
                // a real text layer already knows where its words are, so the page view can mark them
                // exactly as it does on a scan, with no recognition and no extra cost at read time
                val words = PdfWords.words(d, p)
                if (words.isNotEmpty()) store.saveBoxes(id, p, words)
            }
            // running headers/footers (first or last lines repeating on 3+ pages) and bare page-number lines
            // The guard runs page by page, before the pages are joined: after the join a page has no
            // identity left, and a page the guard drops has to keep its place in the text as a line.
            val dict = OcrRepair.dictionary(ctx).keys
            var readable = 0
            // measured on the raw text, before the page loop normalises anything
            val keepTashkeel = Tashkeel.keep(pageTexts.joinToString("\n"))
            val pageList = pageTexts.mapIndexed { index, t ->
                val page = PageText.joinWrappedLines(ArabicFix.fix(Text.clean(t), keepTashkeel = keepTashkeel))
                // a page whose font has no Unicode map comes out as another alphabet: reading it aloud is
                // worse than silence, but silence is not the same as absence, so it keeps its line
                val lost = ArabicFix.looksUnreadable(page)
                if (page.isNotBlank() && !lost) readable++
                PageText.Page(page, alphabetLost = lost, trustedTextLayer = true, confirmedBlank = !d.getPage(index).hasContents() && t.isBlank())
            }
            if (readable == 0) throw ImportException("this PDF has no readable text")
            // one run of pages through the shared guard: the text with its marks, and the count the reader is told
            val guarded = PageText.guardPages(pageList, dict)
            // The readability guard asks whether these are real Arabic words, and on a bad OCR text layer
            // they are: every fragment is a word, in the wrong order inside the line. This asks the other
            // question, over the same first pages, so the reader is told before the book is read aloud.
            val machineRead = MachineRead.looksMachineRead(pageTexts.take(40).joinToString("\n"))
            return store.add(title, Text.chapterize(guarded.text, title), id).also {
                store.setKind(id, "pdf")
                store.setUnreadable(id, guarded.unreadable, pages)
                store.setMachineRead(id, machineRead)
                store.setKeepTashkeel(id, keepTashkeel)
                store.saveRawText(id, pageTexts.joinToString("\n"))
                if (guarded.unreadable == 0 && guarded.approximate == 0) copy.delete()
            }
        } } catch(e: Exception) {
            // The UUID belongs to this import, never to a prior book. Remove any partial boxes, metadata
            // and copied PDF so retrying does not build up hidden files after a rejected import.
            store.delete(id)
            throw e
        }
    }

    private fun fromEpub(uri: Uri, title: String): Doc {
        val book = openZip(uri) { file -> BoundedZip(file).use { EpubReader.read(it, title) } }
        ImportLimits.checkTextLength(book.raw.length)
        val machineRead = MachineRead.looksMachineRead(book.chapters.take(40).joinToString("\n") { it.text })
        return store.add(book.title, book.chapters).also {
            store.setKind(it.id, "epub")
            store.setMachineRead(it.id, machineRead)
            store.setKeepTashkeel(it.id, book.keepTashkeel)
            store.saveRawText(it.id, book.raw)
            if (book.chapterRaws.size == book.chapters.size) store.saveRawChapters(it.id, book.chapterRaws)
        }
    }

    private fun fromDocx(uri: Uri, title: String): Doc {
        val doc = openZip(uri) { file ->
            BoundedZip(file, ImportLimits.MAX_TEXT_BYTES, ImportLimits.MAX_TEXT_BYTES).use { zip ->
                zip["word/document.xml"]?.let(TextDecoding::decode)
            }
        } ?: throw ImportException("not a valid Word file")
        // A manuscript marks its headings with Word's Heading styles; only when it does not are the
        // chapters guessed from the words in the text.
        // the Word file is where a vocalised book actually arrives, so the ratio is measured on its raw text
        val rawText = DocxReader.text(doc)
        ImportLimits.checkTextLength(rawText.length)
        val keep = Tashkeel.keep(rawText)
        val chapterRaws = ArrayList<String>()
        val sections = DocxReader.sections(doc, title, keep, chapterRaws)
        if (sections != null) return store.add(title, sections).also {
            store.setKind(it.id, "docx")
            store.setKeepTashkeel(it.id, keep)
            store.saveRawText(it.id, rawText)
            if (chapterRaws.size == sections.size) store.saveRawChapters(it.id, chapterRaws)
        }
        return store.add(title, Text.chapterize(ArabicFix.normalize(Text.clean(rawText), keep), title)).also {
            store.setKind(it.id, "docx")
            store.setKeepTashkeel(it.id, keep)
            store.saveRawText(it.id, rawText)
        }
    }

    private fun <T> openZip(uri: Uri, read: (java.io.File) -> T): T {
        val tmp = java.io.File.createTempFile("import-", ".zip", ctx.cacheDir)
        try {
            open(uri).use { input ->
                ImportLimits.copyFile(input, tmp, ImportLimits.diskLimit(ctx.cacheDir, ImportLimits.MAX_ZIP_BYTES))
            }
            return read(tmp)
        } finally { tmp.delete() }
    }

    private fun connect(url: String): HttpURLConnection {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000; readTimeout = 20000; instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Reader/0.1")
            setRequestProperty("Accept-Language", "ar,en;q=0.8")
        }
        try {
            val code = c.responseCode
            if (code !in 200..299) throw ImportException("server answered $code")
            return c
        } catch (e: Exception) {
            c.disconnect()
            throw e
        }
    }

    private fun download(url: String): String {
        val c = connect(url)
        try {
            val bytes = c.inputStream.use { ImportLimits.read(it, ImportLimits.MAX_ARTICLE_BYTES) }
            val cs = Regex("charset=([\\w-]+)", RegexOption.IGNORE_CASE).find(c.contentType.orEmpty())?.groupValues?.get(1)
                ?.let { runCatching { java.nio.charset.Charset.forName(it) }.getOrNull() }
            return if (cs != null) String(bytes, cs) else TextDecoding.decode(bytes)
        } finally { c.disconnect() }
    }

    /** A link straight to a PDF, EPUB or Word file: fetch it and import it like a picked file. */
    private fun fromFileLink(url: String, kind: ImportKind): Doc {
        val ext = when (kind) { ImportKind.PDF -> "pdf"; ImportKind.EPUB -> "epub"; ImportKind.DOCX -> "docx"; else -> "txt" }
        val name = java.net.URLDecoder.decode(url.substringBefore('#').substringBefore('?').substringAfterLast('/'), "UTF-8")
        val tmp = java.io.File(ctx.cacheDir, "link-${System.nanoTime()}.$ext")
        try {
            val c = connect(url)
            try {
                val limit = if (kind == ImportKind.PDF) ImportLimits.MAX_PDF_BYTES else ImportLimits.MAX_ZIP_BYTES
                c.inputStream.use { i -> ImportLimits.copyFile(i, tmp, ImportLimits.diskLimit(ctx.cacheDir, limit)) }
            }
            finally { c.disconnect() }
            // A misleading response file name must not override the already resolved link kind.
            return fromUri(Uri.fromFile(tmp), null, name.takeIf { it.endsWith(".$ext", ignoreCase = true) } ?: "link.$ext")
        } finally { tmp.delete() } // every importer keeps its own copy
    }
}
