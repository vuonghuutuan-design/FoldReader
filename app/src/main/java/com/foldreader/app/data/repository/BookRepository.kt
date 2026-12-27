package com.foldreader.app.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.foldreader.app.data.local.BookDao
import com.foldreader.app.data.local.BookEntity
import com.foldreader.app.data.local.BookShelfCrossRef
import com.foldreader.app.data.local.BookmarkEntity
import com.foldreader.app.data.local.HighlightEntity
import com.foldreader.app.data.local.ShelfEntity
import com.foldreader.app.data.local.TextReplacementEntity
import com.foldreader.app.data.local.WatchedFolderEntity
import com.foldreader.app.data.preferences.ReadingPreferencesStore
import com.foldreader.app.domain.model.Book
import com.foldreader.app.domain.model.BookContent
import com.foldreader.app.domain.model.BookFormat
import com.foldreader.app.domain.model.Bookmark
import com.foldreader.app.domain.model.Highlight
import com.foldreader.app.domain.model.HighlightColor
import com.foldreader.app.domain.model.PdfFitMode
import com.foldreader.app.domain.model.ReaderFontFamily
import com.foldreader.app.domain.model.ReaderTheme
import com.foldreader.app.domain.model.ReadingPreferences
import com.foldreader.app.domain.model.ReadingStats
import com.foldreader.app.domain.model.ReadingStatus
import com.foldreader.app.domain.model.ReflowableChapter
import com.foldreader.app.domain.model.Shelf
import com.foldreader.app.domain.model.SearchResult
import com.foldreader.app.domain.model.TextReplacement
import com.foldreader.app.domain.model.TocItem
import com.foldreader.app.domain.model.WatchedFolder
import com.foldreader.app.parser.BookParseException
import com.foldreader.app.parser.BookParser
import com.foldreader.app.parser.BookTextSearcher
import com.foldreader.app.parser.FormatDetector
import com.foldreader.app.parser.ParsedBook
import com.foldreader.app.parser.azw3.Azw3Parser
import com.foldreader.app.parser.epub.EpubParser
import com.foldreader.app.parser.pdf.PdfBookParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class BookRepository(
    private val context: Context,
    private val bookDao: BookDao,
    private val parsers: Map<BookFormat, BookParser> = mapOf(
        BookFormat.EPUB to EpubParser(),
        BookFormat.PDF to PdfBookParser(),
        BookFormat.AZW3 to Azw3Parser()
    )
) {
    private val booksRootDir: File
        get() = File(context.filesDir, "books").apply { mkdirs() }

    fun observeLibrary(): Flow<List<Book>> =
        combine(
            bookDao.observeAllBooks(),
            bookDao.observeBookShelfCrossRefs()
        ) { books, refs ->
            val shelfMap = refs.groupBy({ it.bookId }, { it.shelfId })
                .mapValues { it.value.toSet() }
            books.map { it.toDomain(shelfMap[it.id].orEmpty()) }
        }

    fun observeTrash(): Flow<List<Book>> =
        bookDao.observeTrashBooks().map { list -> list.map { it.toDomain() } }

    fun observeShelves(): Flow<List<Shelf>> =
        bookDao.observeShelves().map { list -> list.map { it.toDomain() } }

    fun observeWatchedFolders(): Flow<List<WatchedFolder>> =
        bookDao.observeWatchedFolders().map { list -> list.map { it.toDomain() } }

    fun observeTextReplacements(): Flow<List<TextReplacement>> =
        bookDao.observeTextReplacements().map { list -> list.map { it.toDomain() } }

    fun observeStats(): Flow<ReadingStats> =
        combine(
            bookDao.observeAllBooks(),
            bookDao.observeTrashBooks(),
            bookDao.observeHighlightCount(),
            bookDao.observeBookmarkCount()
        ) { active, trash, hlCount, bmCount ->
            ReadingStats(
                totalBooks = active.size,
                readingCount = active.count { ReadingStatus.fromName(it.readingStatus) == ReadingStatus.READING },
                wantToReadCount = active.count { ReadingStatus.fromName(it.readingStatus) == ReadingStatus.WANT_TO_READ },
                completedCount = active.count { ReadingStatus.fromName(it.readingStatus) == ReadingStatus.COMPLETED },
                favoriteCount = active.count { it.isFavorite },
                trashCount = trash.size,
                totalReadingTimeMs = active.sumOf { it.readingTimeMs } + trash.sumOf { it.readingTimeMs },
                totalHighlights = hlCount,
                totalBookmarks = bmCount
            )
        }

    suspend fun getBook(bookId: String): Book? = withContext(Dispatchers.IO) {
        bookDao.getBookById(bookId)?.toDomain()
    }

    fun observeBookmarks(bookId: String): Flow<List<Bookmark>> =
        bookDao.observeBookmarks(bookId).map { list -> list.map { it.toDomain() } }

    suspend fun importBook(uri: Uri, skipIfDuplicate: Boolean = false): Result<Book> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (displayName, fileSize) = queryDisplayNameAndSize(uri)
                val safeName = displayName ?: "book_${System.currentTimeMillis()}"
                val fingerprint = if (fileSize >= 0L) "$safeName|$fileSize" else null

                if (skipIfDuplicate && fingerprint != null && bookDao.existsByFingerprint(fingerprint)) {
                    throw DuplicateBookException("Sách đã có trong thư viện: $safeName")
                }

                val bookId = UUID.randomUUID().toString()
                val bookDir = File(booksRootDir, bookId).apply { mkdirs() }
                val tempFile = File(bookDir, "source.tmp")

                try {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            input.copyTo(output)
                        }
                    } ?: throw BookParseException.CorruptedFile("Không thể đọc dữ liệu từ file đã chọn")

                    val actualFingerprint = fingerprint ?: "$safeName|${tempFile.length()}"
                    if (skipIfDuplicate && bookDao.existsByFingerprint(actualFingerprint)) {
                        bookDir.deleteRecursively()
                        throw DuplicateBookException("Sách đã có trong thư viện: $safeName")
                    }

                    val headerBytes = tempFile.inputStream().use { input ->
                        val buf = ByteArray(128)
                        val read = input.read(buf)
                        if (read > 0) buf.copyOf(read) else ByteArray(0)
                    }

                    val format = FormatDetector.detect(safeName, headerBytes)
                        ?: throw BookParseException.UnsupportedFormat(
                            "Định dạng chưa được hỗ trợ. Chỉ nhận EPUB, PDF và AZW3."
                        )

                    val sourceFile = File(bookDir, "book.${format.extension}")
                    if (!tempFile.renameTo(sourceFile)) {
                        tempFile.copyTo(sourceFile, overwrite = true)
                        tempFile.delete()
                    }

                    val fallbackTitle = safeName.substringBeforeLast('.').ifBlank { "Sách chưa đặt tên" }
                    val extractedDir = File(bookDir, "content")
                    val parser = parsers[format]
                        ?: throw BookParseException.UnsupportedFormat("Thiếu parser cho ${format.displayLabel}")

                    val parsed = parser.parse(sourceFile, extractedDir, fallbackTitle)
                    saveManifestCache(bookDir, parsed)

                    val entity = BookEntity(
                        id = bookId,
                        title = parsed.title,
                        author = parsed.author,
                        format = parsed.format.extension,
                        localPath = sourceFile.absolutePath,
                        coverPath = parsed.coverPath,
                        extractedDir = parsed.extractedDir,
                        totalUnits = parsed.totalUnits,
                        currentUnitIndex = 0,
                        progressInUnit = 0f,
                        overallProgress = 0f,
                        addedAt = System.currentTimeMillis(),
                        lastReadAt = null,
                        readingStatus = ReadingStatus.WANT_TO_READ.name,
                        isFavorite = false,
                        deletedAt = null,
                        readingTimeMs = 0L,
                        sourceFingerprint = actualFingerprint
                    )
                    bookDao.upsertBook(entity)
                    entity.toDomain()
                } catch (e: Exception) {
                    bookDir.deleteRecursively()
                    throw e
                }
            }
        }

    suspend fun loadBookContent(book: Book): Result<BookContent> = withContext(Dispatchers.IO) {
        runCatching {
            val bookDir = File(booksRootDir, book.id)
            val cachedManifest = loadManifestCache(bookDir)
            when (book.format) {
                BookFormat.PDF -> {
                    val toc = cachedManifest?.toc.orEmpty().ifEmpty {
                        (0 until book.totalUnits).map { TocItem("Trang ${it + 1}", it) }
                    }
                    BookContent.Pdf(
                        bookId = book.id,
                        filePath = book.localPath,
                        pageCount = book.totalUnits,
                        toc = toc
                    )
                }

                BookFormat.EPUB, BookFormat.AZW3 -> {
                    val contentDir = book.extractedDir ?: File(bookDir, "content").absolutePath
                    if (cachedManifest != null && cachedManifest.chapters.isNotEmpty()) {
                        BookContent.Reflowable(
                            bookId = book.id,
                            baseDir = contentDir,
                            chapters = cachedManifest.chapters,
                            toc = cachedManifest.toc
                        )
                    } else {
                        val parser = parsers[book.format]
                            ?: throw BookParseException.UnsupportedFormat("Thiếu parser cho ${book.format}")
                        val reparsed = parser.parse(File(book.localPath), File(contentDir), book.title)
                        saveManifestCache(bookDir, reparsed)
                        BookContent.Reflowable(
                            bookId = book.id,
                            baseDir = contentDir,
                            chapters = reparsed.chapters,
                            toc = reparsed.toc
                        )
                    }
                }
            }
        }
    }

    suspend fun saveProgress(
        bookId: String,
        unitIndex: Int,
        progressInUnit: Float,
        totalUnits: Int
    ) = withContext(Dispatchers.IO) {
        val safeTotal = totalUnits.coerceAtLeast(1)
        val safeUnit = unitIndex.coerceIn(0, safeTotal - 1)
        val safeInUnit = progressInUnit.coerceIn(0f, 1f)
        val overall = ((safeUnit + safeInUnit) / safeTotal.toFloat()).coerceIn(0f, 1f)
        bookDao.updateProgress(
            bookId = bookId,
            unitIndex = safeUnit,
            progressInUnit = safeInUnit,
            overallProgress = overall,
            lastReadAt = System.currentTimeMillis()
        )
    }

    suspend fun addReadingTime(bookId: String, deltaMs: Long) = withContext(Dispatchers.IO) {
        if (deltaMs > 0L) {
            bookDao.addReadingTime(bookId, deltaMs)
        }
    }

    suspend fun renameBook(bookId: String, newTitle: String, newAuthor: String) =
        withContext(Dispatchers.IO) {
            val cleanTitle = newTitle.trim()
            val cleanAuthor = newAuthor.trim().ifBlank { "Không rõ tác giả" }
            if (cleanTitle.isNotEmpty()) {
                bookDao.renameBook(bookId, cleanTitle, cleanAuthor)
            }
        }

    suspend fun setReadingStatus(bookId: String, status: ReadingStatus) =
        withContext(Dispatchers.IO) {
            bookDao.updateReadingStatus(bookId, status.name)
        }

    suspend fun setFavorite(bookId: String, favorite: Boolean) =
        withContext(Dispatchers.IO) {
            bookDao.updateFavorite(bookId, favorite)
        }

    // Soft delete (Trash) & permanent deletion
    suspend fun moveToTrash(bookId: String) = withContext(Dispatchers.IO) {
        bookDao.setDeletedAt(bookId, System.currentTimeMillis())
    }

    suspend fun restoreFromTrash(bookId: String) = withContext(Dispatchers.IO) {
        bookDao.setDeletedAt(bookId, null)
    }

    suspend fun deleteBookPermanently(bookId: String) = withContext(Dispatchers.IO) {
        bookDao.deleteBookById(bookId)
        File(booksRootDir, bookId).deleteRecursively()
    }

    suspend fun emptyTrash() = withContext(Dispatchers.IO) {
        val trashIds = bookDao.getAllBooksIncludingTrash()
            .filter { it.deletedAt != null }
            .map { it.id }
        bookDao.deleteAllTrashBooks()
        trashIds.forEach { File(booksRootDir, it).deleteRecursively() }
    }

    // Shelves
    suspend fun createShelf(name: String): Shelf? = withContext(Dispatchers.IO) {
        val clean = name.trim()
        if (clean.isEmpty()) return@withContext null
        val entity = ShelfEntity(
            id = UUID.randomUUID().toString(),
            name = clean,
            createdAt = System.currentTimeMillis()
        )
        bookDao.upsertShelf(entity)
        entity.toDomain()
    }

    suspend fun renameShelf(shelfId: String, name: String) = withContext(Dispatchers.IO) {
        val clean = name.trim()
        if (clean.isNotEmpty()) bookDao.renameShelf(shelfId, clean)
    }

    suspend fun deleteShelf(shelfId: String) = withContext(Dispatchers.IO) {
        bookDao.deleteShelfById(shelfId)
    }

    suspend fun setBookShelves(bookId: String, shelfIds: Set<String>) = withContext(Dispatchers.IO) {
        bookDao.clearBookShelves(bookId)
        shelfIds.forEach { shelfId ->
            bookDao.insertBookShelfCrossRef(BookShelfCrossRef(bookId = bookId, shelfId = shelfId))
        }
    }

    suspend fun addBooksToShelf(bookIds: Collection<String>, shelfId: String) =
        withContext(Dispatchers.IO) {
            bookIds.forEach { bookId ->
                bookDao.insertBookShelfCrossRef(BookShelfCrossRef(bookId = bookId, shelfId = shelfId))
            }
        }

    // Watched folders (auto-scan via SAF OpenDocumentTree + DocumentsContract)
    suspend fun addWatchedFolder(treeUri: Uri): WatchedFolder = withContext(Dispatchers.IO) {
        runCatching {
            val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, takeFlags)
        }
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val displayName = docId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Thư mục sách" }
        val entity = WatchedFolderEntity(
            uriString = treeUri.toString(),
            displayName = displayName,
            lastScannedAt = null
        )
        bookDao.upsertWatchedFolder(entity)
        entity.toDomain()
    }

    suspend fun removeWatchedFolder(uriString: String) = withContext(Dispatchers.IO) {
        bookDao.deleteWatchedFolder(uriString)
    }

    suspend fun scanWatchedFolders(): Int = withContext(Dispatchers.IO) {
        val folders = bookDao.getAllWatchedFolders()
        var importedCount = 0
        for (folder in folders) {
            val treeUri = runCatching { Uri.parse(folder.uriString) }.getOrNull() ?: continue
            val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: continue
            val bookUris = collectSupportedBookUris(treeUri, rootDocId, maxDepth = 3)
            for (fileUri in bookUris) {
                val res = importBook(fileUri, skipIfDuplicate = true)
                if (res.isSuccess) importedCount++
            }
            bookDao.updateFolderScannedAt(folder.uriString, System.currentTimeMillis())
        }
        importedCount
    }

    private fun collectSupportedBookUris(
        treeUri: Uri,
        parentDocId: String,
        maxDepth: Int
    ): List<Uri> {
        if (maxDepth < 0) return emptyList()
        val results = mutableListOf<Uri>()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(0) ?: continue
                    val name = cursor.getString(1).orEmpty()
                    val mime = cursor.getString(2).orEmpty()
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        results += collectSupportedBookUris(treeUri, docId, maxDepth - 1)
                    } else {
                        val ext = name.substringAfterLast('.', "").lowercase()
                        if (ext == "epub" || ext == "pdf" || ext == "azw3") {
                            results += DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        }
                    }
                }
            }
        }
        return results
    }

    // Text replacement dictionary
    suspend fun saveTextReplacement(rule: TextReplacement): Long = withContext(Dispatchers.IO) {
        bookDao.upsertTextReplacement(
            TextReplacementEntity(
                id = rule.id,
                sourcePattern = rule.sourcePattern,
                replacementText = rule.replacementText,
                caseSensitive = rule.caseSensitive,
                enabled = rule.enabled,
                createdAt = rule.createdAt
            )
        )
    }

    suspend fun toggleTextReplacement(id: Long, enabled: Boolean) = withContext(Dispatchers.IO) {
        bookDao.setReplacementEnabled(id, enabled)
    }

    suspend fun deleteTextReplacement(id: Long) = withContext(Dispatchers.IO) {
        bookDao.deleteTextReplacementById(id)
    }

    // Bookmarks & Highlights
    suspend fun addBookmark(bookId: String, unitIndex: Int, progressInUnit: Float, label: String) =
        withContext(Dispatchers.IO) {
            bookDao.insertBookmark(
                BookmarkEntity(
                    bookId = bookId,
                    unitIndex = unitIndex,
                    progressInUnit = progressInUnit,
                    label = label,
                    createdAt = System.currentTimeMillis()
                )
            )
        }

    suspend fun deleteBookmark(bookmarkId: Long) = withContext(Dispatchers.IO) {
        bookDao.deleteBookmarkById(bookmarkId)
    }

    fun observeHighlights(bookId: String): Flow<List<Highlight>> =
        bookDao.observeHighlights(bookId).map { list -> list.map { it.toDomain() } }

    suspend fun addHighlight(
        bookId: String,
        unitIndex: Int,
        progressInUnit: Float,
        selectedText: String,
        note: String,
        color: HighlightColor
    ): Long = withContext(Dispatchers.IO) {
        bookDao.insertHighlight(
            HighlightEntity(
                bookId = bookId,
                unitIndex = unitIndex,
                progressInUnit = progressInUnit.coerceIn(0f, 1f),
                selectedText = selectedText.trim(),
                note = note.trim(),
                colorName = color.name,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateHighlight(highlightId: Long, note: String, color: HighlightColor) =
        withContext(Dispatchers.IO) {
            bookDao.updateHighlight(
                highlightId = highlightId,
                note = note.trim(),
                colorName = color.name
            )
        }

    suspend fun deleteHighlight(highlightId: Long) = withContext(Dispatchers.IO) {
        bookDao.deleteHighlightById(highlightId)
    }

    suspend fun searchInBook(content: BookContent, query: String): List<SearchResult> =
        withContext(Dispatchers.IO) {
            when (content) {
                is BookContent.Reflowable -> BookTextSearcher.searchReflowable(
                    baseDir = File(content.baseDir),
                    chapters = content.chapters,
                    query = query
                )
                is BookContent.Pdf -> emptyList()
            }
        }

    // Offline JSON backup & restore v3 (metadata, progress, readingTimeMs, shelves, highlights, bookmarks, dictionary, preferences, optional API keys)
    suspend fun exportBackup(
        targetUri: Uri,
        options: com.foldreader.app.domain.model.BackupOptions = com.foldreader.app.domain.model.BackupOptions(),
        preferencesStore: ReadingPreferencesStore? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val allBooks = bookDao.getAllBooksIncludingTrash()
            val books = if (options.includeTrash) allBooks else allBooks.filter { it.deletedAt == null }
            val includedIds = books.mapTo(mutableSetOf()) { it.id }

            val shelves = bookDao.getAllShelves()
            val refs = bookDao.getAllBookShelfCrossRefs().filter { it.bookId in includedIds }
            val bookmarks = bookDao.getAllBookmarks().filter { it.bookId in includedIds }
            val highlights = bookDao.getAllHighlights().filter { it.bookId in includedIds }
            val replacements = if (options.includeReplacements) bookDao.getAllTextReplacements() else emptyList()
            val needsPrefs = (options.includePreferences || options.includeApiKeys) && preferencesStore != null
            val preferences = if (needsPrefs) preferencesStore!!.preferencesFlow.first() else null

            val root = JSONObject().apply {
                put("backupVersion", 3)
                put("appVersion", "0.7.0")
                put("exportedAt", System.currentTimeMillis())
                put("options", JSONObject().apply {
                    put("includePreferences", options.includePreferences)
                    put("includeReplacements", options.includeReplacements)
                    put("includeTrash", options.includeTrash)
                    put("includeApiKeys", options.includeApiKeys)
                })
                put("shelves", JSONArray().apply {
                    shelves.forEach { s ->
                        put(JSONObject().apply {
                            put("id", s.id)
                            put("name", s.name)
                            put("createdAt", s.createdAt)
                        })
                    }
                })
                if (options.includeReplacements) {
                    put("replacements", JSONArray().apply {
                        replacements.forEach { r ->
                            put(JSONObject().apply {
                                put("sourcePattern", r.sourcePattern)
                                put("replacementText", r.replacementText)
                                put("caseSensitive", r.caseSensitive)
                                put("enabled", r.enabled)
                                put("createdAt", r.createdAt)
                            })
                        }
                    })
                }
                if (options.includePreferences && preferences != null) {
                    put("preferences", JSONObject().apply {
                        put("theme", preferences.theme.name)
                        put("fontSizeSp", preferences.fontSizeSp)
                        put("lineHeight", preferences.lineHeight.toDouble())
                        put("fontFamily", preferences.fontFamily.name)
                        put("forceDualPageOnInner", preferences.forceDualPageOnInner)
                        put("marginHorizontalDp", preferences.marginHorizontalDp)
                        put("marginVerticalDp", preferences.marginVerticalDp)
                        put("paragraphSpacingDp", preferences.paragraphSpacingDp)
                        put("immersiveMode", preferences.immersiveMode)
                        put("pdfFitMode", preferences.pdfFitMode.name)
                        put("autoCropPdfMargins", preferences.autoCropPdfMargins)
                        put("orientationLock", preferences.orientationLock.name)
                        put("readingMode", preferences.readingMode.name)
                        put("pageTurnSoundEnabled", preferences.pageTurnSoundEnabled)
                        put("readingRulerEnabled", preferences.readingRulerEnabled)
                        put("autoJoinBrokenLines", preferences.autoJoinBrokenLines)
                        put("textAlignMode", preferences.textAlignMode.name)
                        put("volumeKeysTurnPage", preferences.volumeKeysTurnPage)
                        put("brightnessOverride", preferences.brightnessOverride.toDouble())
                        put("dimmerAlpha", preferences.dimmerAlpha.toDouble())
                        put("autoOpenLastBook", preferences.autoOpenLastBook)
                        put("autoCloseBackgroundMinutes", preferences.autoCloseBackgroundMinutes)
                        put("pageFlipAnimationEnabled", preferences.pageFlipAnimationEnabled)
                        put("hingeFlexTurnEnabled", preferences.hingeFlexTurnEnabled)
                        put("ttsEngine", preferences.ttsEngine.name)
                        put("ttsVoice", preferences.ttsVoice)
                        put("ttsStyle", preferences.ttsStyle)
                        put("ttsSpeed", preferences.ttsSpeed.toDouble())
                        put("translationEngine", preferences.translationEngine.name)
                        put("translationDisplayMode", preferences.translationDisplayMode.name)
                        put("translationSourceLang", preferences.translationSourceLang.name)
                    })
                }
                if (options.includeApiKeys && preferences != null) {
                    if (preferences.geminiApiKeys.isNotEmpty()) {
                        put("geminiApiKeys", JSONArray().apply {
                            preferences.geminiApiKeys.forEach { put(it) }
                        })
                    }
                    if (preferences.googleTranslateApiKey.isNotBlank()) {
                        put("googleTranslateApiKey", preferences.googleTranslateApiKey)
                    }
                }
                put("books", JSONArray().apply {
                    books.forEach { b ->
                        put(JSONObject().apply {
                            put("id", b.id)
                            put("title", b.title)
                            put("author", b.author)
                            put("sourceFingerprint", b.sourceFingerprint)
                            put("currentUnitIndex", b.currentUnitIndex)
                            put("progressInUnit", b.progressInUnit.toDouble())
                            put("overallProgress", b.overallProgress.toDouble())
                            put("readingStatus", b.readingStatus)
                            put("isFavorite", b.isFavorite)
                            put("readingTimeMs", b.readingTimeMs)
                            if (b.lastReadAt != null) put("lastReadAt", b.lastReadAt)
                            if (b.deletedAt != null) put("deletedAt", b.deletedAt)
                        })
                    }
                })
                put("bookShelves", JSONArray().apply {
                    refs.forEach { ref ->
                        put(JSONObject().apply {
                            put("bookId", ref.bookId)
                            put("shelfId", ref.shelfId)
                        })
                    }
                })
                put("bookmarks", JSONArray().apply {
                    bookmarks.forEach { bm ->
                        put(JSONObject().apply {
                            put("bookId", bm.bookId)
                            put("unitIndex", bm.unitIndex)
                            put("progressInUnit", bm.progressInUnit.toDouble())
                            put("label", bm.label)
                            put("createdAt", bm.createdAt)
                        })
                    }
                })
                put("highlights", JSONArray().apply {
                    highlights.forEach { hl ->
                        put(JSONObject().apply {
                            put("bookId", hl.bookId)
                            put("unitIndex", hl.unitIndex)
                            put("progressInUnit", hl.progressInUnit.toDouble())
                            put("selectedText", hl.selectedText)
                            put("note", hl.note)
                            put("colorName", hl.colorName)
                            put("createdAt", hl.createdAt)
                        })
                    }
                })
            }

            context.contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
                out.write(root.toString(2).toByteArray(Charsets.UTF_8))
            } ?: throw IllegalStateException("Không thể ghi file sao lưu")
            books.size
        }
    }

    suspend fun importBackup(
        sourceUri: Uri,
        preferencesStore: ReadingPreferencesStore? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(sourceUri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            } ?: throw IllegalStateException("Không đọc được file sao lưu")
            val root = JSONObject(raw)

            var shelfRestored = 0
            root.optJSONArray("shelves")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    bookDao.upsertShelf(
                        ShelfEntity(
                            id = o.getString("id"),
                            name = o.getString("name"),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                    shelfRestored++
                }
            }

            var ruleRestored = 0
            val existingRules = bookDao.getAllTextReplacements()
                .map { "${it.sourcePattern}|${it.replacementText}" }
                .toMutableSet()
            root.optJSONArray("replacements")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val src = o.getString("sourcePattern")
                    val dst = o.getString("replacementText")
                    if (existingRules.add("$src|$dst")) {
                        bookDao.upsertTextReplacement(
                            TextReplacementEntity(
                                sourcePattern = src,
                                replacementText = dst,
                                caseSensitive = o.optBoolean("caseSensitive", false),
                                enabled = o.optBoolean("enabled", true),
                                createdAt = o.optLong("createdAt", System.currentTimeMillis())
                            )
                        )
                        ruleRestored++
                    }
                }
            }

            var prefsRestored = false
            root.optJSONObject("preferences")?.let { p ->
                if (preferencesStore != null) {
                    preferencesStore.update { current ->
                        ReadingPreferences(
                            theme = p.optString("theme").let { name ->
                                ReaderTheme.entries.firstOrNull { it.name == name } ?: current.theme
                            },
                            fontSizeSp = p.optInt("fontSizeSp", current.fontSizeSp).coerceIn(13, 30),
                            lineHeight = p.optDouble("lineHeight", current.lineHeight.toDouble()).toFloat().coerceIn(1.2f, 2.1f),
                            fontFamily = p.optString("fontFamily").let { name ->
                                ReaderFontFamily.entries.firstOrNull { it.name == name } ?: current.fontFamily
                            },
                            forceDualPageOnInner = p.optBoolean("forceDualPageOnInner", current.forceDualPageOnInner),
                            marginHorizontalDp = p.optInt("marginHorizontalDp", current.marginHorizontalDp).coerceIn(4, 48),
                            marginVerticalDp = p.optInt("marginVerticalDp", current.marginVerticalDp).coerceIn(4, 48),
                            paragraphSpacingDp = p.optInt("paragraphSpacingDp", current.paragraphSpacingDp).coerceIn(2, 28),
                            immersiveMode = p.optBoolean("immersiveMode", current.immersiveMode),
                            pdfFitMode = p.optString("pdfFitMode").let { name ->
                                PdfFitMode.entries.firstOrNull { it.name == name } ?: current.pdfFitMode
                            },
                            autoCropPdfMargins = p.optBoolean("autoCropPdfMargins", current.autoCropPdfMargins),
                            orientationLock = p.optString("orientationLock").let { name ->
                                com.foldreader.app.domain.model.ScreenOrientationLock.entries.firstOrNull { it.name == name } ?: current.orientationLock
                            },
                            readingMode = p.optString("readingMode").let { name ->
                                com.foldreader.app.domain.model.ReadingMode.entries.firstOrNull { it.name == name } ?: current.readingMode
                            },
                            pageTurnSoundEnabled = p.optBoolean("pageTurnSoundEnabled", current.pageTurnSoundEnabled),
                            readingRulerEnabled = p.optBoolean("readingRulerEnabled", current.readingRulerEnabled),
                            autoJoinBrokenLines = p.optBoolean("autoJoinBrokenLines", current.autoJoinBrokenLines),
                            textAlignMode = p.optString("textAlignMode").let { name ->
                                com.foldreader.app.domain.model.TextAlignMode.entries.firstOrNull { it.name == name } ?: current.textAlignMode
                            },
                            volumeKeysTurnPage = p.optBoolean("volumeKeysTurnPage", current.volumeKeysTurnPage),
                            brightnessOverride = p.optDouble("brightnessOverride", current.brightnessOverride.toDouble()).toFloat(),
                            dimmerAlpha = p.optDouble("dimmerAlpha", current.dimmerAlpha.toDouble()).toFloat().coerceIn(0f, 0.60f),
                            autoOpenLastBook = p.optBoolean("autoOpenLastBook", current.autoOpenLastBook),
                            autoCloseBackgroundMinutes = p.optInt("autoCloseBackgroundMinutes", current.autoCloseBackgroundMinutes).coerceIn(0, 60),
                            pageFlipAnimationEnabled = p.optBoolean("pageFlipAnimationEnabled", current.pageFlipAnimationEnabled),
                            hingeFlexTurnEnabled = p.optBoolean("hingeFlexTurnEnabled", current.hingeFlexTurnEnabled),
                            ttsEngine = p.optString("ttsEngine").let { name ->
                                com.foldreader.app.domain.model.TtsEngine.entries.firstOrNull { it.name == name } ?: current.ttsEngine
                            },
                            geminiApiKeys = current.geminiApiKeys,
                            ttsVoice = p.optString("ttsVoice").takeIf { it.isNotBlank() } ?: current.ttsVoice,
                            ttsStyle = if (p.has("ttsStyle")) p.optString("ttsStyle") else current.ttsStyle,
                            ttsSpeed = p.optDouble("ttsSpeed", current.ttsSpeed.toDouble()).toFloat().coerceIn(0.75f, 2.0f),
                            translationEngine = p.optString("translationEngine").let { name ->
                                com.foldreader.app.domain.model.TranslationEngine.entries.firstOrNull { it.name == name }
                                    ?: current.translationEngine
                            },
                            googleTranslateApiKey = current.googleTranslateApiKey,
                            translationDisplayMode = p.optString("translationDisplayMode").let { name ->
                                com.foldreader.app.domain.model.TranslationDisplayMode.entries.firstOrNull { it.name == name }
                                    ?: current.translationDisplayMode
                            },
                            translationSourceLang = p.optString("translationSourceLang").let { name ->
                                com.foldreader.app.domain.model.TranslationSourceLang.entries.firstOrNull { it.name == name }
                                    ?: current.translationSourceLang
                            }
                        )
                    }
                    prefsRestored = true
                }
            }

            root.optJSONArray("geminiApiKeys")?.let { arr ->
                if (preferencesStore != null) {
                    val importedKeys = buildList {
                        for (i in 0 until arr.length()) {
                            val k = arr.optString(i).trim()
                            if (k.isNotEmpty()) add(k)
                        }
                    }
                    if (importedKeys.isNotEmpty()) {
                        preferencesStore.update { current ->
                            current.copy(geminiApiKeys = (current.geminiApiKeys + importedKeys).distinct())
                        }
                    }
                }
            }

            root.optString("googleTranslateApiKey").trim().takeIf { it.isNotEmpty() }?.let { importedKey ->
                if (preferencesStore != null) {
                    preferencesStore.update { current ->
                        if (current.googleTranslateApiKey.isBlank()) {
                            current.copy(googleTranslateApiKey = importedKey)
                        } else {
                            current
                        }
                    }
                }
            }

            val localBooks = bookDao.getAllBooksIncludingTrash()
            val byId = localBooks.associateBy { it.id }
            val byFingerprint = localBooks.filter { !it.sourceFingerprint.isNullOrBlank() }
                .associateBy { it.sourceFingerprint!! }
            val byTitleAuthor = localBooks.associateBy { "${it.title.lowercase()}|${it.author.lowercase()}" }
            val idMap = mutableMapOf<String, String>()
            var matchedBooks = 0

            root.optJSONArray("books")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val oldId = o.getString("id")
                    val fp = o.optString("sourceFingerprint").takeIf { it.isNotBlank() }
                    val key = "${o.optString("title").lowercase()}|${o.optString("author").lowercase()}"
                    val target = byId[oldId] ?: fp?.let { byFingerprint[it] } ?: byTitleAuthor[key]
                    if (target != null) {
                        idMap[oldId] = target.id
                        bookDao.renameBook(target.id, o.optString("title", target.title), o.optString("author", target.author))
                        bookDao.updateProgress(
                            bookId = target.id,
                            unitIndex = o.optInt("currentUnitIndex", target.currentUnitIndex),
                            progressInUnit = o.optDouble("progressInUnit", target.progressInUnit.toDouble()).toFloat(),
                            overallProgress = o.optDouble("overallProgress", target.overallProgress.toDouble()).toFloat(),
                            lastReadAt = o.optLong("lastReadAt", target.lastReadAt ?: System.currentTimeMillis())
                        )
                        bookDao.updateReadingStatus(target.id, o.optString("readingStatus", target.readingStatus))
                        bookDao.updateFavorite(target.id, o.optBoolean("isFavorite", target.isFavorite))
                        val restoredTimeMs = o.optLong("readingTimeMs", 0L)
                        if (restoredTimeMs > 0L) {
                            bookDao.restoreReadingTimeIfGreater(target.id, restoredTimeMs)
                        }
                        matchedBooks++
                    }
                }
            }

            root.optJSONArray("bookShelves")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val mappedBookId = idMap[o.getString("bookId")] ?: continue
                    bookDao.insertBookShelfCrossRef(BookShelfCrossRef(mappedBookId, o.getString("shelfId")))
                }
            }

            var bookmarkRestored = 0
            val existingBm = bookDao.getAllBookmarks().map { "${it.bookId}|${it.unitIndex}|${it.label}" }.toMutableSet()
            root.optJSONArray("bookmarks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val mappedBookId = idMap[o.getString("bookId")] ?: continue
                    val unit = o.optInt("unitIndex", 0)
                    val label = o.optString("label", "")
                    if (existingBm.add("$mappedBookId|$unit|$label")) {
                        bookDao.insertBookmark(
                            BookmarkEntity(
                                bookId = mappedBookId,
                                unitIndex = unit,
                                progressInUnit = o.optDouble("progressInUnit", 0.0).toFloat(),
                                label = label,
                                createdAt = o.optLong("createdAt", System.currentTimeMillis())
                            )
                        )
                        bookmarkRestored++
                    }
                }
            }

            var highlightRestored = 0
            val existingHl = bookDao.getAllHighlights().map { "${it.bookId}|${it.unitIndex}|${it.selectedText}" }.toMutableSet()
            root.optJSONArray("highlights")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val mappedBookId = idMap[o.getString("bookId")] ?: continue
                    val unit = o.optInt("unitIndex", 0)
                    val selected = o.optString("selectedText", "")
                    if (existingHl.add("$mappedBookId|$unit|$selected")) {
                        bookDao.insertHighlight(
                            HighlightEntity(
                                bookId = mappedBookId,
                                unitIndex = unit,
                                progressInUnit = o.optDouble("progressInUnit", 0.0).toFloat(),
                                selectedText = selected,
                                note = o.optString("note", ""),
                                colorName = o.optString("colorName", HighlightColor.YELLOW.name),
                                createdAt = o.optLong("createdAt", System.currentTimeMillis())
                            )
                        )
                        highlightRestored++
                    }
                }
            }

            val prefsNote = if (prefsRestored) ", đã áp dụng cài đặt đọc" else ""
            "Đã khôi phục: $matchedBooks sách, $shelfRestored kệ, $bookmarkRestored dấu trang, $highlightRestored highlight, $ruleRestored quy tắc$prefsNote"
        }
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String?, Long> {
        var name: String? = null
        var size = -1L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    if (!cursor.isNull(0)) name = cursor.getString(0)
                    if (!cursor.isNull(1)) size = cursor.getLong(1)
                }
            }
        }
        return (name ?: uri.lastPathSegment?.substringAfterLast('/')) to size
    }

    private fun saveManifestCache(bookDir: File, parsed: ParsedBook) {
        val root = JSONObject().apply {
            put("chapters", JSONArray().apply {
                parsed.chapters.forEach { ch ->
                    put(JSONObject().apply {
                        put("index", ch.index)
                        put("title", ch.title)
                        put("href", ch.href)
                        put("relativePath", ch.relativePath)
                    })
                }
            })
            put("toc", JSONArray().apply {
                parsed.toc.forEach { item ->
                    put(JSONObject().apply {
                        put("title", item.title)
                        put("unitIndex", item.unitIndex)
                        if (item.href != null) put("href", item.href)
                    })
                }
            })
        }
        File(bookDir, MANIFEST_CACHE_FILE).writeText(root.toString(), Charsets.UTF_8)
    }

    private fun loadManifestCache(bookDir: File): CachedManifest? {
        val file = File(bookDir, MANIFEST_CACHE_FILE)
        if (!file.exists()) return null
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val chaptersArr = root.optJSONArray("chapters") ?: JSONArray()
            val chapters = buildList {
                for (i in 0 until chaptersArr.length()) {
                    val obj = chaptersArr.getJSONObject(i)
                    add(
                        ReflowableChapter(
                            index = obj.getInt("index"),
                            title = obj.getString("title"),
                            href = obj.getString("href"),
                            relativePath = obj.getString("relativePath")
                        )
                    )
                }
            }
            val tocArr = root.optJSONArray("toc") ?: JSONArray()
            val toc = buildList {
                for (i in 0 until tocArr.length()) {
                    val obj = tocArr.getJSONObject(i)
                    add(
                        TocItem(
                            title = obj.getString("title"),
                            unitIndex = obj.getInt("unitIndex"),
                            href = obj.optString("href").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
            CachedManifest(chapters = chapters, toc = toc)
        }.getOrNull()
    }

    fun observeChapterTranslations(
        bookId: String,
        unitIndex: Int,
        engineName: String
    ): Flow<Map<String, String>> = bookDao
        .observeChapterTranslations(bookId, unitIndex, engineName)
        .map { list -> list.associate { it.sourceHash to it.translatedText } }

    suspend fun getChapterTranslations(
        bookId: String,
        unitIndex: Int,
        engineName: String
    ): Map<String, String> = withContext(Dispatchers.IO) {
        bookDao.getChapterTranslations(bookId, unitIndex, engineName)
            .associate { it.sourceHash to it.translatedText }
    }

    suspend fun saveChapterTranslations(
        bookId: String,
        unitIndex: Int,
        engineName: String,
        translationsByHash: Map<String, String>
    ) = withContext(Dispatchers.IO) {
        if (translationsByHash.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        val entities = translationsByHash.map { (hash, translated) ->
            com.foldreader.app.data.local.TranslationCacheEntity(
                bookId = bookId,
                unitIndex = unitIndex,
                sourceHash = hash,
                engineName = engineName,
                translatedText = translated,
                createdAt = now
            )
        }
        bookDao.upsertTranslations(entities)
    }

    suspend fun clearBookTranslations(bookId: String) = withContext(Dispatchers.IO) {
        bookDao.clearBookTranslations(bookId)
    }

    suspend fun countBookTranslations(bookId: String): Int = withContext(Dispatchers.IO) {
        bookDao.countBookTranslations(bookId)
    }

    private data class CachedManifest(
        val chapters: List<ReflowableChapter>,
        val toc: List<TocItem>
    )

    private class DuplicateBookException(message: String) : Exception(message)

    private companion object {
        const val MANIFEST_CACHE_FILE = "manifest.json"
    }
}
