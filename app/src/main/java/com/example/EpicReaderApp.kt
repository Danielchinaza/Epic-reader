package com.example

import android.app.Application
import com.example.audio.PlaybackController
import com.example.data.db.EpicReaderDatabase
import com.example.data.preferences.ReaderPreferences
import com.example.data.repository.BookRepository

class EpicReaderApp : Application() {

    lateinit var database: EpicReaderDatabase
        private set

    lateinit var preferences: ReaderPreferences
        private set

    lateinit var repository: BookRepository
        private set

    lateinit var playbackController: PlaybackController
        private set

    override fun onCreate() {
        super.onCreate()
        database = EpicReaderDatabase.getInstance(this)
        preferences = ReaderPreferences(this)
        repository = BookRepository(this, database.bookDao())
        playbackController = PlaybackController(this, repository, preferences)
    }
}
