package com.rawi.reader.importer

import android.content.Context
import com.rawi.reader.data.db.AppDatabase
import com.rawi.reader.data.db.OcrPageEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/**
 * Reads a scanned PDF page by page in the background, writing each page to the cache as soon as it
 * is done, and letting the book's text grow behind the voice.
 *
 * Two promises hold this together:
 *  - The first page is read before the book is saved, so the reader can start the audio right away
 *    while the rest of the scan is still being recognised.
 *  - Progress is stored per page, so a phone that closes the app in the middle of a 279-page book
 *    continues from the last stored page instead of starting over.
 */
class OcrWorker(
    private val context: Context,
    private val db: AppDatabase,
    private val scope: CoroutineScope
) {
    private val running = mutableSetOf<Long>()

    fun isRunning(bookId: Long): Boolean = synchronized(running) { bookId in running }

    /** Starts (or resumes) recognition for [bookId]. Safe to call twice: one run per book. */
    fun start(bookId: Long, pdf: File) {
        synchronized(running) {
            if (bookId in running) return
            running += bookId
        }
        scope.launch(Dispatchers.IO) { run(bookId, pdf) }
    }

    private suspend fun run(bookId: Long, pdf: File) {
        val dao = db.ocrPageDao()
        val bookDao = db.bookDao()
        var total = 0
        try {
            if (!pdf.isFile) return
            PdfOcr(context).use { ocr ->
                total = ocr.pageCount(pdf)
                val startPage = ((dao.lastPageIndex(bookId) ?: -1) + 1).coerceAtLeast(0)
                if (startPage >= total) {
                    // Already read end to end: nothing to do, and nothing to announce.
                    OcrJobs.set(bookId, total, total, running = false)
                    return
                }
                OcrJobs.set(bookId, startPage, total, running = true)
                for (page in startPage until total) {
                    // A page that cannot be rendered — most likely out of memory on a big scan —
                    // is marked unclear and the run moves on. One bad page must never close the app.
                    val result = try {
                        ocr.recognise(pdf, page)
                    } catch (e: OutOfMemoryError) {
                        null
                    } catch (e: IllegalStateException) {
                        null
                    }
                    if (result == null) {
                        dao.upsert(
                            OcrPageEntity(
                                bookId = bookId,
                                pageIndex = page,
                                text = "",
                                meanConfidence = 0,
                                state = OcrQuality.STATE_UNCLEAR
                            )
                        )
                        OcrJobs.set(bookId, page + 1, total, running = true)
                        continue
                    }
                    dao.upsert(
                        OcrPageEntity(
                            bookId = bookId,
                            pageIndex = page,
                            text = result.text,
                            meanConfidence = result.meanConfidence,
                            state = result.state,
                            linesJson = OcrLines.toJson(
                                OcrLines.build(result.text, result.wordConfidences)
                            )
                        )
                    )
                    // Rebuild the book text from the stored pages: what is in the cache is exactly
                    // what the voice reads, so a restart never duplicates or loses a page.
                    val built = OcrBookText.build(
                        dao.pages(bookId).map {
                            OcrBookText.Page(it.pageIndex, it.text, it.state)
                        }
                    )
                    val text = built.text
                    bookDao.setText(bookId, text)
                    val sentences = TextCleaner.process(text)
                    bookDao.updateTotals(bookId, sentences.size, text.length)
                    OcrJobs.set(bookId, page + 1, total, running = true)
                }
            }
        } finally {
            synchronized(running) { running -= bookId }
            OcrJobs.set(bookId, total, total, running = false)
        }
    }
}

/** What the reader shows while a scan is being read: "بيقرا الصفحة ١٢ من ٢٧٩". */
object OcrJobs {

    data class Progress(
        val bookId: Long,
        val page: Int,
        val pageCount: Int,
        val running: Boolean
    )

    private val _progress = MutableStateFlow<Map<Long, Progress>>(emptyMap())
    val progress: StateFlow<Map<Long, Progress>> = _progress.asStateFlow()

    fun set(bookId: Long, page: Int, pageCount: Int, running: Boolean) {
        _progress.update { it + (bookId to Progress(bookId, page, pageCount, running)) }
    }

    fun of(bookId: Long): Progress? = _progress.value[bookId]

    fun isRunning(bookId: Long): Boolean = _progress.value[bookId]?.running == true

    fun clear(bookId: Long) {
        _progress.update { it - bookId }
    }
}
