package com.rawi.reader.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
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

@Database(entities = [BookEntity::class, BookTextEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
}
