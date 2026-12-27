package com.foldreader.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    // Books (active + trash)
    @Query("SELECT * FROM books WHERE deletedAt IS NULL ORDER BY COALESCE(lastReadAt, addedAt) DESC")
    fun observeAllBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrashBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books")
    suspend fun getAllBooksIncludingTrash(): List<BookEntity>

    @Query("SELECT * FROM books WHERE id = :id LIMIT 1")
    suspend fun getBookById(id: String): BookEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM books WHERE sourceFingerprint = :fingerprint)")
    suspend fun existsByFingerprint(fingerprint: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBook(book: BookEntity)

    @Query(
        """
        UPDATE books
        SET currentUnitIndex = :unitIndex,
            progressInUnit = :progressInUnit,
            overallProgress = :overallProgress,
            lastReadAt = :lastReadAt,
            readingStatus = CASE
                WHEN :overallProgress >= 0.99 THEN 'COMPLETED'
                WHEN readingStatus = 'WANT_TO_READ' AND :overallProgress > 0.0 THEN 'READING'
                ELSE readingStatus
            END
        WHERE id = :bookId
        """
    )
    suspend fun updateProgress(
        bookId: String,
        unitIndex: Int,
        progressInUnit: Float,
        overallProgress: Float,
        lastReadAt: Long
    )

    @Query("UPDATE books SET title = :title, author = :author WHERE id = :bookId")
    suspend fun renameBook(bookId: String, title: String, author: String)

    @Query("UPDATE books SET readingStatus = :status WHERE id = :bookId")
    suspend fun updateReadingStatus(bookId: String, status: String)

    @Query("UPDATE books SET isFavorite = :favorite WHERE id = :bookId")
    suspend fun updateFavorite(bookId: String, favorite: Boolean)

    @Query("UPDATE books SET deletedAt = :deletedAt WHERE id = :bookId")
    suspend fun setDeletedAt(bookId: String, deletedAt: Long?)

    @Query("UPDATE books SET readingTimeMs = readingTimeMs + :deltaMs WHERE id = :bookId")
    suspend fun addReadingTime(bookId: String, deltaMs: Long)

    @Query("UPDATE books SET readingTimeMs = CASE WHEN :readingTimeMs > readingTimeMs THEN :readingTimeMs ELSE readingTimeMs END WHERE id = :bookId")
    suspend fun restoreReadingTimeIfGreater(bookId: String, readingTimeMs: Long)

    @Query("DELETE FROM books WHERE id = :bookId")
    suspend fun deleteBookById(bookId: String)

    @Query("DELETE FROM books WHERE deletedAt IS NOT NULL")
    suspend fun deleteAllTrashBooks()

    // Bookmarks
    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY unitIndex ASC, progressInUnit ASC")
    fun observeBookmarks(bookId: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks")
    suspend fun getAllBookmarks(): List<BookmarkEntity>

    @Query("SELECT COUNT(*) FROM bookmarks")
    fun observeBookmarkCount(): Flow<Int>

    @Insert
    suspend fun insertBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :bookmarkId")
    suspend fun deleteBookmarkById(bookmarkId: Long)

    // Highlights
    @Query("SELECT * FROM highlights WHERE bookId = :bookId ORDER BY unitIndex ASC, progressInUnit ASC, createdAt DESC")
    fun observeHighlights(bookId: String): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights")
    suspend fun getAllHighlights(): List<HighlightEntity>

    @Query("SELECT COUNT(*) FROM highlights")
    fun observeHighlightCount(): Flow<Int>

    @Insert
    suspend fun insertHighlight(highlight: HighlightEntity): Long

    @Query("UPDATE highlights SET note = :note, colorName = :colorName WHERE id = :highlightId")
    suspend fun updateHighlight(highlightId: Long, note: String, colorName: String)

    @Query("DELETE FROM highlights WHERE id = :highlightId")
    suspend fun deleteHighlightById(highlightId: Long)

    // Shelves
    @Query("SELECT * FROM shelves ORDER BY name COLLATE NOCASE ASC")
    fun observeShelves(): Flow<List<ShelfEntity>>

    @Query("SELECT * FROM shelves")
    suspend fun getAllShelves(): List<ShelfEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShelf(shelf: ShelfEntity)

    @Query("UPDATE shelves SET name = :name WHERE id = :shelfId")
    suspend fun renameShelf(shelfId: String, name: String)

    @Query("DELETE FROM shelves WHERE id = :shelfId")
    suspend fun deleteShelfById(shelfId: String)

    @Query("SELECT * FROM book_shelf_cross_ref")
    fun observeBookShelfCrossRefs(): Flow<List<BookShelfCrossRef>>

    @Query("SELECT * FROM book_shelf_cross_ref")
    suspend fun getAllBookShelfCrossRefs(): List<BookShelfCrossRef>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBookShelfCrossRef(ref: BookShelfCrossRef)

    @Query("DELETE FROM book_shelf_cross_ref WHERE bookId = :bookId AND shelfId = :shelfId")
    suspend fun deleteBookShelfCrossRef(bookId: String, shelfId: String)

    @Query("DELETE FROM book_shelf_cross_ref WHERE bookId = :bookId")
    suspend fun clearBookShelves(bookId: String)

    // Watched auto-scan folders
    @Query("SELECT * FROM watched_folders ORDER BY displayName COLLATE NOCASE ASC")
    fun observeWatchedFolders(): Flow<List<WatchedFolderEntity>>

    @Query("SELECT * FROM watched_folders")
    suspend fun getAllWatchedFolders(): List<WatchedFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchedFolder(folder: WatchedFolderEntity)

    @Query("UPDATE watched_folders SET lastScannedAt = :timestamp WHERE uriString = :uriString")
    suspend fun updateFolderScannedAt(uriString: String, timestamp: Long)

    @Query("DELETE FROM watched_folders WHERE uriString = :uriString")
    suspend fun deleteWatchedFolder(uriString: String)

    // Text replacement dictionary
    @Query("SELECT * FROM text_replacements ORDER BY createdAt DESC")
    fun observeTextReplacements(): Flow<List<TextReplacementEntity>>

    @Query("SELECT * FROM text_replacements")
    suspend fun getAllTextReplacements(): List<TextReplacementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTextReplacement(rule: TextReplacementEntity): Long

    @Query("UPDATE text_replacements SET enabled = :enabled WHERE id = :id")
    suspend fun setReplacementEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM text_replacements WHERE id = :id")
    suspend fun deleteTextReplacementById(id: Long)

    // Offline Vietnamese translation cache
    @Query(
        "SELECT * FROM translation_cache " +
            "WHERE bookId = :bookId AND unitIndex = :unitIndex AND engineName = :engineName"
    )
    fun observeChapterTranslations(
        bookId: String,
        unitIndex: Int,
        engineName: String
    ): Flow<List<TranslationCacheEntity>>

    @Query(
        "SELECT * FROM translation_cache " +
            "WHERE bookId = :bookId AND unitIndex = :unitIndex AND engineName = :engineName"
    )
    suspend fun getChapterTranslations(
        bookId: String,
        unitIndex: Int,
        engineName: String
    ): List<TranslationCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTranslations(items: List<TranslationCacheEntity>)

    @Query("DELETE FROM translation_cache WHERE bookId = :bookId")
    suspend fun clearBookTranslations(bookId: String)

    @Query("SELECT COUNT(*) FROM translation_cache WHERE bookId = :bookId")
    suspend fun countBookTranslations(bookId: String): Int
}
