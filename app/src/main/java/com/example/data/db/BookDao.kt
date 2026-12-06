package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class ChapterSummary(
    val chapterIndex: Int,
    val title: String,
    val sentenceCount: Int
)

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY lastReadAt DESC, addedAt DESC")
    fun observeAllBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :bookId")
    fun observeBook(bookId: Long): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :bookId")
    suspend fun getBookById(bookId: Long): BookEntity?

    @Query("SELECT * FROM books ORDER BY lastReadAt DESC LIMIT 1")
    suspend fun getMostRecentBook(): BookEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBook(book: BookEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChapters(chapters: List<ChapterEntity>)

    @Query("SELECT * FROM chapters WHERE bookId = :bookId AND chapterIndex = :chapterIndex LIMIT 1")
    suspend fun getChapter(bookId: Long, chapterIndex: Int): ChapterEntity?

    @Query("SELECT chapterIndex, title, sentenceCount FROM chapters WHERE bookId = :bookId ORDER BY chapterIndex ASC")
    suspend fun getChapterSummaries(bookId: Long): List<ChapterSummary>

    @Query(
        "UPDATE books SET currentChapterIndex = :chapterIndex, currentSentenceIndex = :sentenceIndex, " +
            "completedSentencesEstimate = :completedSentences, lastReadAt = :lastReadAt WHERE id = :bookId"
    )
    suspend fun updateProgress(
        bookId: Long,
        chapterIndex: Int,
        sentenceIndex: Int,
        completedSentences: Int,
        lastReadAt: Long
    )

    @Query("DELETE FROM books WHERE id = :bookId")
    suspend fun deleteBookById(bookId: Long)
}
