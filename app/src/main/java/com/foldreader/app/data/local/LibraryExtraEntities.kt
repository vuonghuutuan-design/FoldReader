package com.foldreader.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.foldreader.app.domain.model.Shelf
import com.foldreader.app.domain.model.TextReplacement
import com.foldreader.app.domain.model.WatchedFolder

@Entity(tableName = "shelves")
data class ShelfEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long
) {
    fun toDomain(): Shelf = Shelf(id = id, name = name, createdAt = createdAt)
}

@Entity(
    tableName = "book_shelf_cross_ref",
    primaryKeys = ["bookId", "shelfId"],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ShelfEntity::class,
            parentColumns = ["id"],
            childColumns = ["shelfId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId"), Index("shelfId")]
)
data class BookShelfCrossRef(
    val bookId: String,
    val shelfId: String
)

@Entity(tableName = "watched_folders")
data class WatchedFolderEntity(
    @PrimaryKey val uriString: String,
    val displayName: String,
    val lastScannedAt: Long?
) {
    fun toDomain(): WatchedFolder = WatchedFolder(
        uriString = uriString,
        displayName = displayName,
        lastScannedAt = lastScannedAt
    )
}

@Entity(tableName = "text_replacements")
data class TextReplacementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourcePattern: String,
    val replacementText: String,
    val caseSensitive: Boolean = false,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toDomain(): TextReplacement = TextReplacement(
        id = id,
        sourcePattern = sourcePattern,
        replacementText = replacementText,
        caseSensitive = caseSensitive,
        enabled = enabled,
        createdAt = createdAt
    )
}

@Entity(
    tableName = "translation_cache",
    primaryKeys = ["bookId", "unitIndex", "sourceHash", "engineName"],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["bookId", "unitIndex"])]
)
data class TranslationCacheEntity(
    val bookId: String,
    val unitIndex: Int,
    val sourceHash: String,
    val engineName: String,
    val translatedText: String,
    val createdAt: Long = System.currentTimeMillis()
)
