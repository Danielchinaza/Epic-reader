package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val author: String,
    val format: String,
    val coverPath: String?,
    val addedAt: Long,
    val lastReadAt: Long,
    val totalChapters: Int,
    val totalSentences: Int,
    val currentChapterIndex: Int = 0,
    val currentSentenceIndex: Int = 0,
    val completedSentencesEstimate: Int = 0
) {
    val progressFraction: Float
        get() = if (totalSentences <= 0) 0f
        else (completedSentencesEstimate.toFloat() / totalSentences.toFloat()).coerceIn(0f, 1f)
}
