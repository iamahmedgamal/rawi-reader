package com.rawi.reader.data

import android.content.Context
import android.net.Uri
import com.rawi.reader.data.db.AppDatabase
import com.rawi.reader.data.db.BookEntity
import com.rawi.reader.data.db.OcrPageEntity
import com.rawi.reader.data.model.Book
import com.rawi.reader.data.model.ImportError
import com.rawi.reader.data.model.ImportResult
import com.rawi.reader.data.model.Mood
import com.rawi.reader.data.model.Sentence
import com.rawi.reader.importer.ArticleExtractor
import com.rawi.reader.importer.FileImporter
import com.rawi.reader.importer.BookTitle
import com.rawi.reader.importer.OcrBookText
import com.rawi.reader.importer.OcrJobs
import com.rawi.reader.importer.OcrLines
import com.rawi.reader.importer.OcrQuality
import com.rawi.reader.importer.OcrService
import com.rawi.reader.importer.OcrWorker
import com.rawi.reader.importer.PdfOcr
import com.rawi.reader.importer.PendingImportStore
import com.rawi.reader.importer.TextCleaner
import com.rawi.reader.tts.ShakirEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The single place that turns an import into a persisted book.
 * FileImporter parses; this class saves. Deleting a book removes its row,
 * its text, its progress, and its cached Shakir audio — nothing lingers.
 */
class BookRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val ocrWorker: OcrWorker
) {
    private val dao = db.bookDao()
    private val ocrDao = db.ocrPageDao()

    val books: Flow<List<Book>> = dao.observeBooks().map { list -> list.map { it.toBook() } }

    fun searchBooks(query: String): Flow<List<Book>> =
        dao.searchBooks(query).map { list -> list.map { it.toBook() } }

    suspend fun getBook(id: Long): Book? = withContext(Dispatchers.IO) {
        dao.getBook(id)?.toBook()
    }

    /** Book + its sentences (re-derived deterministically from stored text). */
    suspend fun getBookWithSentences(id: Long): Pair<Book, List<Sentence>>? =
        withContext(Dispatchers.IO) {
            val entity = dao.getBook(id) ?: return@withContext null
            val text = dao.getText(id)?.text ?: return@withContext null
            entity.toBook() to TextCleaner.process(text)
        }

    suspend fun importFromUri(uri: Uri, displayNameHint: String? = null): ImportResult =
        withContext(Dispatchers.IO) {
            when (val result = FileImporter.importFromUri(context, uri, displayNameHint)) {
                is ImportResult.Success -> savePending(uri.toString())
                // A PDF with no text layer is not a dead end any more: read it with OCR.
                is ImportResult.Failure ->
                    if (result.error == ImportError.SCANNED_NO_TEXT) {
                        importScannedPdf(uri, displayNameHint)
                    } else {
                        result
                    }
            }
        }

    /** The scan a book was read from, kept so the remaining pages can be read later. */
    fun ocrPdfFile(bookId: Long): File? =
        File(ocrDir(), "$bookId.pdf").takeIf { it.isFile }

    /** The book's text as it grows while a scan is being read. */
    fun observeText(bookId: Long): Flow<String?> =
        dao.observeText(bookId).map { it?.text }

    fun isOcrRunning(bookId: Long): Boolean = ocrWorker.isRunning(bookId)

    /**
     * Picks up a scan that was interrupted — the app closed, or the phone died, in the middle of a
     * 279-page book. The worker resumes after the last stored page; nothing is read twice.
     */
    suspend fun resumeOcrIfNeeded(bookId: Long) = withContext(Dispatchers.IO) {
        val pdf = ocrPdfFile(bookId) ?: return@withContext
        if (ocrDao.pages(bookId).isEmpty()) return@withContext
        if (ocrWorker.isRunning(bookId)) return@withContext
        runCatching { OcrService.start(context, bookId) }
            .onFailure { ocrWorker.start(bookId, pdf) }
    }

    fun ocrProgress(bookId: Long): OcrJobs.Progress? = OcrJobs.of(bookId)

    private fun ocrDir(): File = File(context.filesDir, "ocr").apply { mkdirs() }

    /**
     * Imports a scanned PDF: recognises pages until the first readable one, saves the book with
     * that text so playback can start, then hands the rest of the pages to [OcrWorker].
     * The scan is copied into app storage because the pages are read over the next minutes and the
     * picker's URI is not guaranteed to stay readable that long.
     */
    private suspend fun importScannedPdf(uri: Uri, displayNameHint: String?): ImportResult {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return ImportResult.Failure(ImportError.IO_ERROR)
        val displayName = displayNameHint ?: FileImporter.displayNameFor(context, uri) ?: "كتاب"
        val title = BookTitle.clean(displayName).ifEmpty { "كتاب بدون عنوان" }
        val incoming = File(ocrDir(), "incoming-${System.currentTimeMillis()}.pdf")
        incoming.writeBytes(bytes)

        val firstPages = ArrayList<PdfOcr.PageResult>()
        var pageCount: Int
        PdfOcr(context).use { ocr ->
            pageCount = ocr.pageCount(incoming)
            var page = 0
            while (page < pageCount && page < FIRST_READ_AHEAD && firstPages.none {
                    OcrQuality.isReadable(it.state)
                }
            ) {
                firstPages += ocr.recognise(incoming, page)
                page++
            }
        }

        // A cover, a title page and an index can fill the first ten pages. That is not a reason to
        // refuse the book: it is saved with whatever text exists so far (possibly none yet) and the
        // worker keeps reading until it finds the first page with words in it.
        val readableText = OcrBookText.build(
            firstPages.map { OcrBookText.Page(it.pageIndex, it.text, it.state) }
        ).text
        val sentences = TextCleaner.process(readableText)
        val id = dao.insertBookWithText(
            BookEntity(
                title = title,
                sourceName = displayName,
                sourceUri = uri.toString(),
                format = FileImporter.Format.PDF.extension,
                totalSentences = sentences.size,
                totalChars = readableText.length,
                coverColor = coverColorFor(title)
            ),
            readableText
        )
        for (result in firstPages) {
            ocrDao.upsert(
                OcrPageEntity(
                    bookId = id,
                    pageIndex = result.pageIndex,
                    text = result.text,
                    meanConfidence = result.meanConfidence,
                    state = result.state,
                    linesJson = OcrLines.toJson(
                        OcrLines.build(result.text, result.wordConfidences)
                    )
                )
            )
        }
        val stored = File(ocrDir(), "$id.pdf")
        if (!incoming.renameTo(stored)) {
            incoming.copyTo(stored, overwrite = true)
            incoming.delete()
        }
        // Everything after the pages we already have is read in the background. The service keeps
        // the process alive when the app leaves the screen; if it cannot start, the worker still
        // runs in-process for as long as the app lives.
        runCatching { OcrService.start(context, id) }
            .onFailure { ocrWorker.start(id, stored) }
        return ImportResult.Success(id, title, sentences.size)
    }

    suspend fun importFromText(text: String, title: String): ImportResult =
        withContext(Dispatchers.IO) {
            when (val result = FileImporter.importFromText(text, title)) {
                is ImportResult.Success -> savePending(null)
                is ImportResult.Failure -> result
            }
        }

    suspend fun importFromUrl(url: String): ImportResult = withContext(Dispatchers.IO) {
        when (val result = ArticleExtractor.importFromUrl(url)) {
            is ImportResult.Success -> savePending(null)
            is ImportResult.Failure -> result
        }
    }

    private suspend fun savePending(sourceUri: String?): ImportResult {
        val pending = PendingImportStore.take()
            ?: return ImportResult.Failure(ImportError.IO_ERROR, "pending import lost")
        val sentences = TextCleaner.process(pending.cleanedText)
        if (sentences.isEmpty()) return ImportResult.Failure(ImportError.EMPTY)
        val entity = BookEntity(
            title = pending.title,
            sourceName = pending.displayName,
            sourceUri = sourceUri,
            format = pending.format.extension,
            totalSentences = sentences.size,
            totalChars = pending.cleanedText.length,
            coverColor = coverColorFor(pending.title)
        )
        val id = dao.insertBookWithText(entity, pending.cleanedText)
        return ImportResult.Success(id, pending.title, sentences.size)
    }

    suspend fun updateProgress(bookId: Long, sentence: Int, charOffset: Int) {
        withContext(Dispatchers.IO) {
            dao.updateProgress(bookId, sentence, charOffset, System.currentTimeMillis())
        }
    }

    suspend fun updatePreferences(bookId: Long, mood: Mood, voiceProfileId: String) {
        withContext(Dispatchers.IO) {
            dao.updatePreferences(bookId, mood.name, voiceProfileId)
        }
    }

    suspend fun deleteBook(bookId: Long) {
        withContext(Dispatchers.IO) {
            // The delete dialog promises "كل بياناته نهائياً" — that
            // includes the book's cached Shakir audio, whose cache key is
            // a sentence hash, not the book. Remove it before the row.
            val text = dao.getText(bookId)?.text
            if (text != null) {
                runCatching {
                    ShakirEngine.deleteCachedAudioForSentences(
                        context, TextCleaner.process(text)
                    )
                }
            }
            // Deleting a book also drops what OCR read out of it and the scan itself.
            OcrJobs.clear(bookId)
            ocrDao.deleteForBook(bookId)
            ocrPdfFile(bookId)?.delete()
            dao.deleteBookWithText(bookId)
        }
    }

    private fun coverColorFor(title: String): Int {
        val palette = listOf(
            0xFF6D4C41.toInt(), 0xFF5D4037.toInt(), 0xFF4E342E.toInt(), 0xFF33691E.toInt(),
            0xFF1B5E20.toInt(), 0xFF0D47A1.toInt(), 0xFF4A148C.toInt(), 0xFF880E4F.toInt(),
            0xFFBF360C.toInt(), 0xFF006064.toInt()
        )
        return palette[(title.hashCode() and Int.MAX_VALUE) % palette.size]
    }

    private companion object {
        /** Pages read before the book is saved: enough to get past a cover or an empty index. */
        const val FIRST_READ_AHEAD = 8
    }

    private fun BookEntity.toBook(): Book = Book(
        id = id,
        title = title,
        author = author,
        sourceName = sourceName,
        sourceUri = sourceUri,
        format = format,
        totalSentences = totalSentences,
        totalChars = totalChars,
        addedAt = addedAt,
        lastOpenedAt = lastOpenedAt,
        progressSentence = progressSentence,
        progressCharOffset = progressCharOffset,
        progressUpdatedAt = progressUpdatedAt,
        lastMood = runCatching { Mood.valueOf(lastMood) }.getOrDefault(Mood.CALM),
        coverColor = coverColor
    )
}
