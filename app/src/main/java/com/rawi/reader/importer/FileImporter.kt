package com.rawi.reader.importer

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.rawi.reader.data.model.ImportError
import com.rawi.reader.data.model.ImportResult
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.jsoup.Jsoup
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

/**
 * Imports a book from a SAF Uri (Storage Access Framework) or from pasted
 * text. Supported: PDF, EPUB, TXT, Markdown, DOCX.
 *
 * All work is local. Nothing is uploaded anywhere.
 */
object FileImporter {

    const val MAX_FILE_BYTES: Long = 50L * 1024 * 1024
    const val MAX_CHARS: Int = 2_000_000

    /** pdfbox-android reads its fonts from assets; it has to be told the context once per process. */
    @Volatile private var pdfBoxReady = false

    fun importFromUri(context: Context, uri: Uri, displayNameHint: String? = null): ImportResult {
        if (!pdfBoxReady) {
            synchronized(this) {
                if (!pdfBoxReady) {
                    runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
                    pdfBoxReady = true
                }
            }
        }
        return try {
            val resolver = context.contentResolver
            val displayName = displayNameHint ?: queryDisplayName(resolver, uri) ?: "كتاب"
            val mime = resolver.getType(uri) ?: ""
            val format = detectFormat(displayName, mime)
                ?: return ImportResult.Failure(ImportError.UNSUPPORTED, "name=$displayName mime=$mime")
            val size = querySize(resolver, uri)
            if (size != null && size > MAX_FILE_BYTES) {
                return ImportResult.Failure(ImportError.TOO_LARGE)
            }
            // Capped read: querySize can lie or be missing, and an
            // unbounded readBytes() of a huge file OOMs before the
            // size check below ever runs.
            val bytes = resolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n == -1) break
                    total += n
                    if (total > MAX_FILE_BYTES) {
                        return ImportResult.Failure(ImportError.TOO_LARGE)
                    }
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            } ?: return ImportResult.Failure(ImportError.IO_ERROR)
            importFromBytes(bytes, format, displayName)
        } catch (e: SecurityException) {
            ImportResult.Failure(ImportError.IO_ERROR, e.message)
        } catch (e: Exception) {
            ImportResult.Failure(ImportError.CORRUPT, e.message)
        }
    }

    fun importFromBytes(bytes: ByteArray, format: Format, displayName: String): ImportResult {
        return try {
            val rawText = when (format) {
                Format.TXT, Format.MARKDOWN -> TextCleaner.decodeTextBytes(bytes)
                Format.PDF -> extractPdf(bytes)
                Format.EPUB -> extractEpub(bytes)
                Format.DOCX -> extractDocx(bytes)
            }
            finishImport(rawText, format, displayName)
        } catch (e: ScannedPdfException) {
            ImportResult.Failure(ImportError.SCANNED_NO_TEXT)
        } catch (e: TooLargeException) {
            ImportResult.Failure(ImportError.TOO_LARGE, e.message)
        } catch (e: Exception) {
            ImportResult.Failure(ImportError.CORRUPT, e.message)
        }
    }

    /** Direct import of text the user pasted or shared as plain text. */
    fun importFromText(text: String, title: String): ImportResult {
        return finishImport(text, Format.TXT, title)
    }

    private fun finishImport(rawText: String, format: Format, displayName: String): ImportResult {
        val cleaned = TextCleaner.clean(rawText)
        if (cleaned.length < 20) {
            return ImportResult.Failure(ImportError.EMPTY)
        }
        if (cleaned.length > MAX_CHARS) {
            return ImportResult.Failure(ImportError.TOO_LARGE)
        }
        val sentences = TextCleaner.process(cleaned)
        if (sentences.isEmpty()) return ImportResult.Failure(ImportError.EMPTY)
        val title = titleFrom(displayName, cleaned)
        // The caller persists the book + text; we return the payload through
        // the repository layer (see BookRepository.import*).
        return ImportResult.Success(-1L, title, sentences.size)
            .also { PendingImportStore.put(displayName, format, cleaned, title) }
    }

    enum class Format(val extension: String) {
        PDF("pdf"), EPUB("epub"), TXT("txt"), MARKDOWN("md"), DOCX("docx")
    }

    class ScannedPdfException : Exception("PDF has no extractable text")

    class TooLargeException(message: String) : Exception(message)

    fun detectFormat(displayName: String, mime: String): Format? {
        val lower = displayName.lowercase()
        return when {
            lower.endsWith(".pdf") || mime == "application/pdf" -> Format.PDF
            lower.endsWith(".epub") || mime == "application/epub+zip" -> Format.EPUB
            lower.endsWith(".docx") ||
                mime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> Format.DOCX
            lower.endsWith(".md") || lower.endsWith(".markdown") -> Format.MARKDOWN
            lower.endsWith(".txt") || mime.startsWith("text/") -> Format.TXT
            else -> null
        }
    }

    /** The file's own name, for callers that need it before deciding how to import. */
    fun displayNameFor(context: Context, uri: Uri): String? =
        queryDisplayName(context.contentResolver, uri)

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
        return try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun querySize(resolver: ContentResolver, uri: Uri): Long? {
        return try {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getLong(0).takeIf { it >= 0 } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun titleFrom(displayName: String, cleaned: String): String {
        // The file's name carries the download site and the download id; the library shows the book.
        val base = BookTitle.clean(displayName)
        if (base.isNotEmpty() && base.length <= 120) return base
        // Fall back to the first non-empty line of the text.
        return cleaned.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(80)
            ?: "كتاب بدون عنوان"
    }

    // ---- PDF ----

    private fun extractPdf(bytes: ByteArray): String {
        ByteArrayInputStream(bytes).use { input ->
            PDDocument.load(input).use { doc ->
                val stripper = PDFTextStripper()
                stripper.sortByPosition = false
                val text = stripper.getText(doc)
                if (text.isBlank() || text.trim().length < 50) {
                    throw ScannedPdfException()
                }
                return text
            }
        }
    }

    // ---- EPUB ----

    private fun extractEpub(bytes: ByteArray): String {
        val entries = readZip(bytes)
        val container = entries["META-INF/container.xml"]
            ?: throw IllegalArgumentException("EPUB: container.xml missing")
        val opfPath = parseContainerRootfile(container)
        val opfDir = opfPath.substringBeforeLast('/', "")
        val opf = entries[opfPath] ?: throw IllegalArgumentException("EPUB: OPF missing")
        val (manifest, spine) = parseOpf(opf)
        val out = StringBuilder()
        for (idref in spine) {
            val rawHref = manifest[idref] ?: continue
            // Spine hrefs are URIs: drop the fragment and percent-decode
            // (Arabic/space chapter file names) before matching entries.
            val href = runCatching {
                java.net.URLDecoder.decode(
                    rawHref.substringBefore('#').replace("+", "%2B"), "UTF-8"
                )
            }.getOrDefault(rawHref.substringBefore('#'))
            val path = if (opfDir.isEmpty()) href else "$opfDir/$href"
            val html = entries[normalizePath(path)] ?: continue
            val text = Jsoup.parse(String(html, Charsets.UTF_8)).body()
                ?.wholeText() ?: continue
            if (text.isNotBlank()) {
                if (out.isNotEmpty()) out.append("\n\n")
                out.append(text.trim())
            }
        }
        return out.toString()
    }

    private fun parseContainerRootfile(containerXml: ByteArray): String {
        val text = String(containerXml, Charsets.UTF_8)
        val m = Regex("""full-path\s*=\s*["']([^"']+)["']""").find(text)
            ?: throw IllegalArgumentException("EPUB: rootfile not found")
        return m.groupValues[1]
    }

    private fun parseOpf(opfXml: ByteArray): Pair<Map<String, String>, List<String>> {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(opfXml), "UTF-8")
        val manifest = LinkedHashMap<String, String>()
        val spine = ArrayList<String>()
        var inManifest = false
        var inSpine = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "manifest" -> inManifest = true
                    "spine" -> inSpine = true
                    "item" -> if (inManifest) {
                        val id = parser.getAttributeValue(null, "id")
                        val href = parser.getAttributeValue(null, "href")
                        if (id != null && href != null) manifest[id] = href
                    }
                    "itemref" -> if (inSpine) {
                        parser.getAttributeValue(null, "idref")?.let { spine += it }
                    }
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "manifest" -> inManifest = false
                    "spine" -> inSpine = false
                }
            }
            event = parser.next()
        }
        return manifest to spine
    }

    // ---- DOCX ----

    private fun extractDocx(bytes: ByteArray): String {
        val entries = readZip(bytes)
        val xml = entries["word/document.xml"]
            ?: throw IllegalArgumentException("DOCX: document.xml missing")
        var text = String(xml, Charsets.UTF_8)
        text = text.replace("</w:p>", "\n")
        text = text.replace("<w:tab/>", " ")
        text = text.replace(Regex("<w:t[^>]*>(.*?)</w:t>", RegexOption.DOT_MATCHES_ALL)) {
            unescapeXml(it.groupValues[1])
        }
        text = text.replace(Regex("<[^>]+>"), "")
        return unescapeXml(text)
    }

    private fun unescapeXml(s: String): String = s
        .replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&apos;", "'")
        .replace("&amp;", "&")

    // ---- ZIP helper ----

    // A 50 MB EPUB/DOCX can expand to gigabytes (zip bomb). Cap the
    // total uncompressed size and entry count while reading.
    private const val MAX_UNCOMPRESSED_BYTES: Long = 120L * 1024 * 1024
    private const val MAX_ZIP_ENTRIES: Int = 10_000

    private fun readZip(bytes: ByteArray): Map<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        var totalUncompressed = 0L
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (map.size >= MAX_ZIP_ENTRIES) {
                    throw TooLargeException("zip entries > $MAX_ZIP_ENTRIES")
                }
                if (!entry.isDirectory) {
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var n: Int
                    while (zip.read(buf).also { n = it } != -1) {
                        totalUncompressed += n
                        if (totalUncompressed > MAX_UNCOMPRESSED_BYTES) {
                            throw TooLargeException(
                                "uncompressed > ${MAX_UNCOMPRESSED_BYTES / 1024 / 1024}MB"
                            )
                        }
                        out.write(buf, 0, n)
                    }
                    map[entry.name] = out.toByteArray()
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return map
    }

    private fun normalizePath(path: String): String {
        // Resolve "./" and "a/../b" segments.
        val parts = ArrayList<String>()
        for (seg in path.split('/')) {
            when (seg) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts += seg
            }
        }
        return parts.joinToString("/")
    }
}

/**
 * Holds the cleaned text of the most recent import until the repository
 * persists it. Import is a two-step flow (parse -> save) so the UI can show
 * the result before writing to the database.
 */
object PendingImportStore {
    @Volatile
    var pending: PendingImport? = null
        private set

    data class PendingImport(
        val displayName: String,
        val format: FileImporter.Format,
        val cleanedText: String,
        val title: String
    )

    fun put(displayName: String, format: FileImporter.Format, cleanedText: String, title: String) {
        pending = PendingImport(displayName, format, cleanedText, title)
    }

    fun take(): PendingImport? {
        val p = pending
        pending = null
        return p
    }
}
