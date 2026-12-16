package com.rawi.reader.data

import android.content.Context
import android.net.Uri
import com.rawi.reader.data.db.AppDatabase
import com.rawi.reader.data.db.BookEntity
import com.rawi.reader.data.model.Book
import com.rawi.reader.data.model.ImportError
import com.rawi.reader.data.model.ImportResult
import com.rawi.reader.data.model.Mood
import com.rawi.reader.data.model.Sentence
import com.rawi.reader.importer.ArticleExtractor
import com.rawi.reader.importer.FileImporter
import com.rawi.reader.importer.PendingImportStore
import com.rawi.reader.importer.TextCleaner
import com.rawi.reader.tts.ShakirEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * The single place that turns an import into a persisted book.
 * FileImporter parses; this class saves. Deleting a book removes its row,
 * its text, its progress, and its cached Shakir audio — nothing lingers.
 */
class BookRepository(
    private val context: Context,
    private val db: AppDatabase
) {
    private val dao = db.bookDao()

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
                is ImportResult.Failure -> result
            }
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
