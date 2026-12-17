package com.rawi.reader.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val author: String? = null,
    val sourceName: String,
    val sourceUri: String? = null,
    val format: String,
    val totalSentences: Int,
    val totalChars: Int,
    val addedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val progressSentence: Int = 0,
    val progressCharOffset: Int = 0,
    val progressUpdatedAt: Long = System.currentTimeMillis(),
    val lastMood: String = "CALM",
    val voiceProfileId: String = "shakir",
    val coverColor: Int = 0
)

/** Full cleaned text of one book. Stored apart from the row so list queries
 *  stay cheap; sentences are re-derived deterministically on load. */
@Entity(tableName = "book_texts")
data class BookTextEntity(
    @PrimaryKey val bookId: Long,
    val text: String
)

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY lastOpenedAt DESC")
    fun observeBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun getBook(id: Long): BookEntity?

    @Query("SELECT * FROM book_texts WHERE bookId = :bookId")
    suspend fun getText(bookId: Long): BookTextEntity?

    /** The book's text as it grows while a scan is being read. */
    @Query("SELECT * FROM book_texts WHERE bookId = :bookId")
    fun observeText(bookId: Long): Flow<BookTextEntity?>

    @Query("UPDATE book_texts SET text = :text WHERE bookId = :bookId")
    suspend fun setText(bookId: Long, text: String)

    @Query("UPDATE books SET totalSentences = :sentences, totalChars = :chars WHERE id = :bookId")
    suspend fun updateTotals(bookId: Long, sentences: Int, chars: Int)

    @Query("SELECT * FROM books WHERE title LIKE '%' || :query || '%' ORDER BY lastOpenedAt DESC")
    fun searchBooks(query: String): Flow<List<BookEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBook(book: BookEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertText(text: BookTextEntity)

    @Transaction
    suspend fun insertBookWithText(book: BookEntity, text: String): Long {
        val id = insertBook(book)
        insertText(BookTextEntity(id, text))
        return id
    }

    @Query(
        "UPDATE books SET progressSentence = :sentence, progressCharOffset = :charOffset, " +
            "progressUpdatedAt = :updatedAt, lastOpenedAt = :updatedAt WHERE id = :bookId"
    )
    suspend fun updateProgress(bookId: Long, sentence: Int, charOffset: Int, updatedAt: Long)

    @Query("UPDATE books SET lastMood = :mood, voiceProfileId = :voiceProfileId WHERE id = :bookId")
    suspend fun updatePreferences(bookId: Long, mood: String, voiceProfileId: String)

    @Query("DELETE FROM books WHERE id = :bookId")
    suspend fun deleteBook(bookId: Long)

    @Query("DELETE FROM book_texts WHERE bookId = :bookId")
    suspend fun deleteText(bookId: Long)

    @Transaction
    suspend fun deleteBookWithText(bookId: Long) {
        deleteText(bookId)
        deleteBook(bookId)
    }
}

@Database(
    entities = [BookEntity::class, BookTextEntity::class, OcrPageEntity::class],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun ocrPageDao(): OcrPageDao

    companion object {
        /**
         * v2 -> v3 adds the per-line confidences to each stored page. Existing rows keep an empty
         * list: their pages were read before the column existed, and re-reading them would cost
         * minutes for a diagnostic.
         */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `ocr_pages` ADD COLUMN `linesJson` TEXT NOT NULL DEFAULT '[]'")
            }
        }

        /**
         * v1 -> v2 adds the per-page OCR table. This is a real migration, not a destructive one:
         * a phone that already holds a library must keep it when the app updates.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `ocr_pages` (" +
                        "`bookId` INTEGER NOT NULL, " +
                        "`pageIndex` INTEGER NOT NULL, " +
                        "`text` TEXT NOT NULL, " +
                        "`meanConfidence` INTEGER NOT NULL, " +
                        "`state` TEXT NOT NULL, " +
                        "`extractedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`bookId`, `pageIndex`))"
                )
            }
        }
    }
}

/**
 * Text pulled out of one page of a scanned PDF. One row per page, written as soon as that page is
 * read, so a book is never OCR'd twice and a 300-page scan does not have to fit in memory.
 *
 * [state] is "ok" for a page we can read aloud and "unclear" for a page whose recognition was too
 * poor to trust: that page is shown as unclear and skipped instead of being read aloud confidently.
 */
@Entity(tableName = "ocr_pages", primaryKeys = ["bookId", "pageIndex"])
data class OcrPageEntity(
    val bookId: Long,
    val pageIndex: Int,
    val text: String,
    val meanConfidence: Int,
    val state: String,
    val extractedAt: Long = System.currentTimeMillis(),
    /** Per-line confidences as JSON, for diagnosis only: no line is ever cut by these. */
    val linesJson: String = "[]"
)

/** Page text that has been read out of a scanned PDF so far. */
@Dao
interface OcrPageDao {
    @Query("SELECT * FROM ocr_pages WHERE bookId = :bookId ORDER BY pageIndex")
    suspend fun pages(bookId: Long): List<OcrPageEntity>

    @Query("SELECT * FROM ocr_pages WHERE bookId = :bookId AND pageIndex = :pageIndex")
    suspend fun page(bookId: Long, pageIndex: Int): OcrPageEntity?

    @Query("SELECT COUNT(*) FROM ocr_pages WHERE bookId = :bookId")
    fun observeDoneCount(bookId: Long): Flow<Int>

    /** Last page already read. The worker resumes from here, so a closed app never restarts a book. */
    @Query("SELECT MAX(pageIndex) FROM ocr_pages WHERE bookId = :bookId")
    suspend fun lastPageIndex(bookId: Long): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(page: OcrPageEntity)

    @Query("DELETE FROM ocr_pages WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)
}
