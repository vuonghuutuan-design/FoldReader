package com.foldreader.app

import android.app.Application
import com.foldreader.app.data.local.AppDatabase
import com.foldreader.app.data.preferences.ReadingPreferencesStore
import com.foldreader.app.data.repository.BookRepository

class FoldReaderApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val preferencesStore: ReadingPreferencesStore by lazy { ReadingPreferencesStore(this) }
    val bookRepository: BookRepository by lazy {
        BookRepository(
            context = this,
            bookDao = database.bookDao()
        )
    }
}
