package com.foldreader.app.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.foldreader.app.data.preferences.ReadingPreferencesStore
import com.foldreader.app.data.repository.BookRepository
import com.foldreader.app.domain.model.BackupOptions
import com.foldreader.app.domain.model.Book
import com.foldreader.app.domain.model.BookFormat
import com.foldreader.app.domain.model.LibraryFilter
import com.foldreader.app.domain.model.LibrarySortOption
import com.foldreader.app.domain.model.ReaderTheme
import com.foldreader.app.domain.model.ReadingStats
import com.foldreader.app.domain.model.ReadingStatus
import com.foldreader.app.domain.model.Shelf
import com.foldreader.app.domain.model.TextReplacement
import com.foldreader.app.domain.model.WatchedFolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val allBooksCount: Int = 0,
    val books: List<Book> = emptyList(),
    val shelfCounts: Map<String, Int> = emptyMap(),
    val trashBooks: List<Book> = emptyList(),
    val shelves: List<Shelf> = emptyList(),
    val watchedFolders: List<WatchedFolder> = emptyList(),
    val textReplacements: List<TextReplacement> = emptyList(),
    val stats: ReadingStats = ReadingStats(0, 0, 0, 0, 0, 0, 0L, 0, 0),
    val searchQuery: String = "",
    val statusFilter: LibraryFilter = LibraryFilter.ALL,
    val selectedShelfId: String? = null,
    val selectedFormat: BookFormat? = null,
    val sortOption: LibrarySortOption = LibrarySortOption.RECENT,
    val multiSelectMode: Boolean = false,
    val selectedBookIds: Set<String> = emptySet(),
    val isImporting: Boolean = false,
    val isScanning: Boolean = false,
    val message: String? = null,
    val undoTrashBookId: String? = null
)

private data class FilterState(
    val searchQuery: String = "",
    val statusFilter: LibraryFilter = LibraryFilter.ALL,
    val selectedShelfId: String? = null,
    val selectedFormat: BookFormat? = null,
    val sortOption: LibrarySortOption = LibrarySortOption.RECENT
)

private data class SelectionState(
    val multiSelectMode: Boolean = false,
    val selectedBookIds: Set<String> = emptySet()
)

private data class FeedbackState(
    val isImporting: Boolean = false,
    val isScanning: Boolean = false,
    val message: String? = null,
    val undoTrashBookId: String? = null
)

class LibraryViewModel(
    private val repository: BookRepository,
    private val preferencesStore: ReadingPreferencesStore? = null
) : ViewModel() {

    private val filterState = MutableStateFlow(FilterState())
    private val selectionState = MutableStateFlow(SelectionState())
    private val feedbackState = MutableStateFlow(FeedbackState())
    private var didAutoScan = false

    private val dataFlow = combine(
        repository.observeLibrary(),
        repository.observeTrash(),
        repository.observeShelves(),
        repository.observeWatchedFolders(),
        repository.observeTextReplacements(),
        repository.observeStats()
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        LibraryDataSnapshot(
            activeBooks = values[0] as List<Book>,
            trashBooks = values[1] as List<Book>,
            shelves = values[2] as List<Shelf>,
            watchedFolders = values[3] as List<WatchedFolder>,
            textReplacements = values[4] as List<TextReplacement>,
            stats = values[5] as ReadingStats
        )
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        dataFlow,
        filterState,
        selectionState,
        feedbackState
    ) { data, filter, selection, feedback ->
        val validShelfId = filter.selectedShelfId?.takeIf { id ->
            data.shelves.any { it.id == id }
        }
        val query = filter.searchQuery.trim()
        val filtered = data.activeBooks.filter { book ->
            val matchFormat = filter.selectedFormat == null || book.format == filter.selectedFormat
            val matchShelf = validShelfId == null || validShelfId in book.shelfIds
            val matchStatus = when (filter.statusFilter) {
                LibraryFilter.ALL -> true
                LibraryFilter.READING -> book.readingStatus == ReadingStatus.READING
                LibraryFilter.WANT_TO_READ -> book.readingStatus == ReadingStatus.WANT_TO_READ
                LibraryFilter.COMPLETED -> book.readingStatus == ReadingStatus.COMPLETED
                LibraryFilter.FAVORITE -> book.isFavorite
            }
            val matchQuery = query.isEmpty() ||
                book.title.contains(query, ignoreCase = true) ||
                book.author.contains(query, ignoreCase = true)
            matchFormat && matchShelf && matchStatus && matchQuery
        }

        val sorted = when (filter.sortOption) {
            LibrarySortOption.RECENT -> filtered.sortedByDescending { it.lastReadAt ?: it.addedAt }
            LibrarySortOption.TITLE -> filtered.sortedBy { it.title.lowercase() }
            LibrarySortOption.AUTHOR -> filtered.sortedBy { it.author.lowercase() }
            LibrarySortOption.PROGRESS -> filtered.sortedByDescending { it.overallProgress }
        }

        val activeIds = data.activeBooks.mapTo(mutableSetOf()) { it.id }
        val cleanSelection = selection.selectedBookIds.intersect(activeIds)
        val shelfCounts = buildMap<String, Int> {
            for (book in data.activeBooks) {
                for (sid in book.shelfIds) {
                    put(sid, (get(sid) ?: 0) + 1)
                }
            }
        }

        LibraryUiState(
            allBooksCount = data.activeBooks.size,
            books = sorted,
            shelfCounts = shelfCounts,
            trashBooks = data.trashBooks,
            shelves = data.shelves,
            watchedFolders = data.watchedFolders,
            textReplacements = data.textReplacements,
            stats = data.stats,
            searchQuery = filter.searchQuery,
            statusFilter = filter.statusFilter,
            selectedShelfId = validShelfId,
            selectedFormat = filter.selectedFormat,
            sortOption = filter.sortOption,
            multiSelectMode = selection.multiSelectMode,
            selectedBookIds = cleanSelection,
            isImporting = feedback.isImporting,
            isScanning = feedback.isScanning,
            message = feedback.message,
            undoTrashBookId = feedback.undoTrashBookId
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState()
    )

    private data class LibraryDataSnapshot(
        val activeBooks: List<Book>,
        val trashBooks: List<Book>,
        val shelves: List<Shelf>,
        val watchedFolders: List<WatchedFolder>,
        val textReplacements: List<TextReplacement>,
        val stats: ReadingStats
    )

    // Filter / Search / Sort
    fun onSearchQueryChanged(query: String) {
        filterState.update { it.copy(searchQuery = query) }
    }

    fun selectStatusFilter(filter: LibraryFilter) {
        filterState.update { it.copy(statusFilter = filter) }
    }

    fun selectShelf(shelfId: String?) {
        filterState.update { it.copy(selectedShelfId = shelfId) }
    }

    fun selectFormat(format: BookFormat?) {
        filterState.update { it.copy(selectedFormat = format) }
    }

    fun selectSortOption(sort: LibrarySortOption) {
        filterState.update { it.copy(sortOption = sort) }
    }

    // Multi-select
    fun toggleMultiSelect() {
        selectionState.update { current ->
            if (current.multiSelectMode) SelectionState() else SelectionState(multiSelectMode = true)
        }
    }

    fun exitMultiSelect() {
        selectionState.value = SelectionState()
    }

    fun toggleBookSelection(bookId: String) {
        selectionState.update { current ->
            val next = if (bookId in current.selectedBookIds) {
                current.selectedBookIds - bookId
            } else {
                current.selectedBookIds + bookId
            }
            current.copy(multiSelectMode = true, selectedBookIds = next)
        }
    }

    fun selectAllVisible() {
        val visibleIds = uiState.value.books.mapTo(mutableSetOf()) { it.id }
        selectionState.update { it.copy(multiSelectMode = true, selectedBookIds = visibleIds) }
    }

    fun clearSelection() {
        selectionState.update { it.copy(selectedBookIds = emptySet()) }
    }

    // Book import & metadata
    fun importBook(uri: Uri) {
        viewModelScope.launch {
            feedbackState.update { it.copy(isImporting = true) }
            val result = repository.importBook(uri)
            feedbackState.update { it.copy(isImporting = false) }
            result.onSuccess { book ->
                showMessage("Đã thêm \"${book.title}\" (${book.format.displayLabel})")
            }.onFailure { error ->
                showMessage(error.message ?: "Không thể nhập sách")
            }
        }
    }

    suspend fun importAndGetBook(uri: Uri): Book? {
        feedbackState.update { it.copy(isImporting = true) }
        val result = repository.importBook(uri)
        feedbackState.update { it.copy(isImporting = false) }
        result.onFailure { error ->
            showMessage(error.message ?: "Không thể mở sách")
        }
        return result.getOrNull()
    }

    fun renameBook(bookId: String, title: String, author: String) {
        viewModelScope.launch {
            repository.renameBook(bookId, title, author)
            showMessage("Đã cập nhật tên sách")
        }
    }

    fun setReadingStatus(bookId: String, status: ReadingStatus) {
        viewModelScope.launch {
            repository.setReadingStatus(bookId, status)
        }
    }

    fun toggleFavorite(book: Book) {
        viewModelScope.launch {
            repository.setFavorite(book.id, !book.isFavorite)
        }
    }

    fun setBookShelves(bookId: String, shelfIds: Set<String>) {
        viewModelScope.launch {
            repository.setBookShelves(bookId, shelfIds)
        }
    }

    // Trash (soft delete / restore / permanent delete)
    fun moveToTrash(book: Book) {
        viewModelScope.launch {
            repository.moveToTrash(book.id)
            feedbackState.update {
                it.copy(
                    message = "Đã chuyển \"${book.title}\" vào thùng rác",
                    undoTrashBookId = book.id
                )
            }
        }
    }

    fun undoLastTrash() {
        val targetId = feedbackState.value.undoTrashBookId ?: return
        feedbackState.update { it.copy(undoTrashBookId = null, message = null) }
        viewModelScope.launch {
            repository.restoreFromTrash(targetId)
        }
    }

    fun restoreFromTrash(bookId: String) {
        viewModelScope.launch {
            repository.restoreFromTrash(bookId)
            showMessage("Đã khôi phục sách")
        }
    }

    fun deleteBookPermanently(bookId: String) {
        viewModelScope.launch {
            repository.deleteBookPermanently(bookId)
            showMessage("Đã xóa vĩnh viễn")
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            repository.emptyTrash()
            showMessage("Đã dọn sạch thùng rác")
        }
    }

    // Bulk actions
    fun bulkAssignShelf(shelfId: String) {
        val ids = selectionState.value.selectedBookIds
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.addBooksToShelf(ids, shelfId)
            val shelfName = uiState.value.shelves.firstOrNull { it.id == shelfId }?.name.orEmpty()
            exitMultiSelect()
            showMessage("Đã gắn ${ids.size} sách vào kệ \"$shelfName\"")
        }
    }

    fun bulkSetStatus(status: ReadingStatus) {
        val ids = selectionState.value.selectedBookIds
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { repository.setReadingStatus(it, status) }
            exitMultiSelect()
            showMessage("Đã đổi trạng thái ${ids.size} sách → ${status.label}")
        }
    }

    fun bulkSetFavorite(favorite: Boolean) {
        val ids = selectionState.value.selectedBookIds
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { repository.setFavorite(it, favorite) }
            exitMultiSelect()
            showMessage(
                if (favorite) "Đã thêm ${ids.size} sách vào Yêu thích"
                else "Đã bỏ Yêu thích ${ids.size} sách"
            )
        }
    }

    fun bulkMoveToTrash() {
        val ids = selectionState.value.selectedBookIds
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { repository.moveToTrash(it) }
            exitMultiSelect()
            showMessage("Đã chuyển ${ids.size} sách vào thùng rác")
        }
    }

    // Shelves CRUD
    fun createShelf(name: String) {
        viewModelScope.launch {
            val created = repository.createShelf(name)
            if (created != null) {
                showMessage("Đã tạo kệ \"${created.name}\"")
            }
        }
    }

    fun renameShelf(shelfId: String, name: String) {
        viewModelScope.launch {
            repository.renameShelf(shelfId, name)
        }
    }

    fun deleteShelf(shelfId: String) {
        viewModelScope.launch {
            repository.deleteShelf(shelfId)
            if (filterState.value.selectedShelfId == shelfId) {
                filterState.update { it.copy(selectedShelfId = null) }
            }
            showMessage("Đã xóa kệ sách")
        }
    }

    // Watched folders & auto-scan
    fun triggerAutoScanIfNeeded() {
        if (didAutoScan) return
        didAutoScan = true
        viewModelScope.launch {
            val folders = repository.observeWatchedFolders().first()
            if (folders.isNotEmpty()) {
                scanWatchedFoldersInternal(silentIfEmpty = true)
            }
        }
    }

    fun addWatchedFolder(treeUri: Uri) {
        viewModelScope.launch {
            val folder = repository.addWatchedFolder(treeUri)
            showMessage("Đã thêm thư mục \"${folder.displayName}\", đang quét...")
            scanWatchedFoldersInternal(silentIfEmpty = false)
        }
    }

    fun removeWatchedFolder(uriString: String) {
        viewModelScope.launch {
            repository.removeWatchedFolder(uriString)
            showMessage("Đã gỡ thư mục tự động quét")
        }
    }

    fun scanWatchedFolders() {
        viewModelScope.launch {
            scanWatchedFoldersInternal(silentIfEmpty = false)
        }
    }

    private suspend fun scanWatchedFoldersInternal(silentIfEmpty: Boolean) {
        if (feedbackState.value.isScanning) return
        feedbackState.update { it.copy(isScanning = true) }
        val count = runCatching { repository.scanWatchedFolders() }.getOrDefault(0)
        feedbackState.update { it.copy(isScanning = false) }
        if (count > 0) {
            showMessage("Đã tự động thêm $count sách mới")
        } else if (!silentIfEmpty) {
            showMessage("Không tìm thấy sách mới trong các thư mục đang theo dõi")
        }
    }

    // Text replacement dictionary
    fun saveTextReplacement(rule: TextReplacement) {
        if (rule.sourcePattern.isEmpty()) return
        viewModelScope.launch {
            repository.saveTextReplacement(rule)
            showMessage("Đã lưu quy tắc thay thế")
        }
    }

    fun toggleTextReplacement(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleTextReplacement(id, enabled)
        }
    }

    fun deleteTextReplacement(id: Long) {
        viewModelScope.launch {
            repository.deleteTextReplacement(id)
        }
    }

    // Offline JSON backup & restore v2
    fun exportBackup(targetUri: Uri, options: BackupOptions = BackupOptions()) {
        viewModelScope.launch {
            repository.exportBackup(targetUri, options, preferencesStore)
                .onSuccess { count ->
                    showMessage("Đã sao lưu dữ liệu của $count sách")
                }
                .onFailure { err ->
                    showMessage("Sao lưu thất bại: ${err.message ?: "Lỗi không xác định"}")
                }
        }
    }

    fun importBackup(sourceUri: Uri) {
        viewModelScope.launch {
            repository.importBackup(sourceUri, preferencesStore)
                .onSuccess { summary -> showMessage(summary) }
                .onFailure { err ->
                    showMessage("Khôi phục thất bại: ${err.message ?: "File không hợp lệ"}")
                }
        }
    }

    fun clearMessage() {
        feedbackState.update { it.copy(message = null, undoTrashBookId = null) }
    }

    fun updateTheme(store: ReadingPreferencesStore, theme: ReaderTheme) {
        viewModelScope.launch {
            store.update { it.copy(theme = theme) }
        }
    }

    private fun showMessage(text: String) {
        feedbackState.update { it.copy(message = text, undoTrashBookId = null) }
    }

    companion object {
        fun factory(
            repository: BookRepository,
            preferencesStore: ReadingPreferencesStore? = null
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return LibraryViewModel(repository, preferencesStore) as T
                }
            }
    }
}
