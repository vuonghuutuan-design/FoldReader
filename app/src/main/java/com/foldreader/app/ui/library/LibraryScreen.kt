package com.foldreader.app.ui.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.foldreader.app.domain.model.BackupOptions
import com.foldreader.app.domain.model.Book
import com.foldreader.app.domain.model.BookFormat
import com.foldreader.app.domain.model.FoldState
import com.foldreader.app.domain.model.LibraryFilter
import com.foldreader.app.domain.model.LibrarySortOption
import com.foldreader.app.domain.model.ReaderTheme
import com.foldreader.app.domain.model.ReadingPreferences
import com.foldreader.app.domain.model.ReadingStatus
import com.foldreader.app.domain.model.Shelf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    foldState: FoldState,
    preferences: ReadingPreferences,
    onThemeChange: (ReaderTheme) -> Unit,
    onOpenBook: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showSortMenu by remember { mutableStateOf(false) }
    var showStatsDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var pendingBackupOptions by remember { mutableStateOf(BackupOptions()) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showShelvesSheet by remember { mutableStateOf(false) }
    var showTrashSheet by remember { mutableStateOf(false) }
    var showFoldersSheet by remember { mutableStateOf(false) }
    var showReplacementsSheet by remember { mutableStateOf(false) }
    var bookToRename by remember { mutableStateOf<Book?>(null) }
    var bookToAssign by remember { mutableStateOf<Book?>(null) }

    // Trigger gentle one-time auto-scan for watched folders on launch
    LaunchedEffect(Unit) {
        viewModel.triggerAutoScanIfNeeded()
    }

    // Include octet-stream so Samsung My Files never disables .azw3 files in the picker
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importBook(uri)
    }

    val addFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) viewModel.addWatchedFolder(treeUri)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportBackup(uri, pendingBackupOptions)
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importBackup(uri)
    }

    LaunchedEffect(state.message, state.undoTrashBookId) {
        val msg = state.message ?: return@LaunchedEffect
        val hasUndo = state.undoTrashBookId != null
        val result = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = if (hasUndo) "Hoàn tác" else null,
            duration = if (hasUndo) SnackbarDuration.Long else SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed && hasUndo) {
            viewModel.undoLastTrash()
        } else {
            viewModel.clearMessage()
        }
    }

    val shelfLookup = remember(state.shelves) { state.shelves.associateBy { it.id } }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Text(
                        text = "FoldReader",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = "Sắp xếp, lọc & giao diện"
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            MenuSectionHeader("Sắp xếp theo")
                            LibrarySortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    trailingIcon = {
                                        if (state.sortOption == option) {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                    },
                                    onClick = {
                                        viewModel.selectSortOption(option)
                                        showSortMenu = false
                                    }
                                )
                            }
                            HorizontalDivider()
                            MenuSectionHeader("Định dạng")
                            val formats = listOf<Pair<BookFormat?, String>>(
                                null to "Tất cả định dạng",
                                BookFormat.EPUB to "EPUB",
                                BookFormat.PDF to "PDF",
                                BookFormat.AZW3 to "AZW3"
                            )
                            formats.forEach { (fmt, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    trailingIcon = {
                                        if (state.selectedFormat == fmt) {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                    },
                                    onClick = {
                                        viewModel.selectFormat(fmt)
                                        showSortMenu = false
                                    }
                                )
                            }
                            HorizontalDivider()
                            MenuSectionHeader("Giao diện")
                            ReaderTheme.entries.forEach { theme ->
                                DropdownMenuItem(
                                    text = { Text(theme.label) },
                                    trailingIcon = {
                                        if (preferences.theme == theme) {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                    },
                                    onClick = {
                                        onThemeChange(theme)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }

                    IconButton(onClick = { showStatsDialog = true }) {
                        Icon(Icons.Default.BarChart, contentDescription = "Thống kê đọc sách")
                    }

                    IconButton(onClick = { showBackupDialog = true }) {
                        Icon(Icons.Default.CloudUpload, contentDescription = "Sao lưu dữ liệu")
                    }

                    IconButton(onClick = {
                        importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }) {
                        Icon(Icons.Default.CloudDownload, contentDescription = "Khôi phục dữ liệu")
                    }

                    IconButton(onClick = { showInfoDialog = true }) {
                        Icon(Icons.Default.Info, contentDescription = "Thông tin ứng dụng")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    openDocumentLauncher.launch(
                        arrayOf(
                            "application/epub+zip",
                            "application/pdf",
                            "application/vnd.amazon.ebook",
                            "application/x-mobipocket-ebook",
                            "application/octet-stream"
                        )
                    )
                },
                shape = RoundedCornerShape(18.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                if (state.isImporting) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Add, contentDescription = "Thêm sách")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "search_bar") {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::onSearchQueryChanged,
                    placeholder = { Text("Tìm tên sách hoặc tác giả...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Xóa tìm kiếm")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item(key = "status_chips") {
                StatusFilterRow(
                    selectedFilter = state.statusFilter,
                    selectedShelf = state.selectedShelfId?.let { shelfLookup[it] },
                    selectedFormat = state.selectedFormat,
                    onSelectFilter = viewModel::selectStatusFilter,
                    onClearShelf = { viewModel.selectShelf(null) },
                    onClearFormat = { viewModel.selectFormat(null) }
                )
            }

            item(key = "action_chips") {
                ActionChipsRow(
                    multiSelectActive = state.multiSelectMode,
                    shelfCount = state.shelves.size,
                    trashCount = state.trashBooks.size,
                    isScanning = state.isScanning,
                    onToggleMultiSelect = viewModel::toggleMultiSelect,
                    onOpenShelves = { showShelvesSheet = true },
                    onOpenTrash = { showTrashSheet = true },
                    onOpenFolders = { showFoldersSheet = true },
                    onOpenReplacements = { showReplacementsSheet = true }
                )
            }

            if (state.multiSelectMode) {
                item(key = "multi_select_bar") {
                    MultiSelectActionBar(
                        selectedCount = state.selectedBookIds.size,
                        totalVisible = state.books.size,
                        shelves = state.shelves,
                        onSelectAll = viewModel::selectAllVisible,
                        onClearSelection = viewModel::clearSelection,
                        onBulkShelf = viewModel::bulkAssignShelf,
                        onBulkStatus = viewModel::bulkSetStatus,
                        onBulkFavorite = { viewModel.bulkSetFavorite(true) },
                        onBulkTrash = viewModel::bulkMoveToTrash,
                        onDone = viewModel::exitMultiSelect
                    )
                }
            }

            if (state.books.isEmpty()) {
                item(key = "empty_state") {
                    EmptyLibraryState(
                        hasAnyBooks = state.allBooksCount > 0,
                        hasActiveFilters = state.searchQuery.isNotBlank() ||
                            state.statusFilter != LibraryFilter.ALL ||
                            state.selectedShelfId != null ||
                            state.selectedFormat != null
                    )
                }
            } else {
                items(items = state.books, key = { it.id }) { book ->
                    val bookShelves = remember(book.shelfIds, shelfLookup) {
                        book.shelfIds.mapNotNull { shelfLookup[it] }
                    }
                    HorizontalBookCard(
                        book = book,
                        shelves = bookShelves,
                        isDarkTheme = preferences.theme.isDark,
                        multiSelectMode = state.multiSelectMode,
                        isSelected = book.id in state.selectedBookIds,
                        onClick = {
                            if (state.multiSelectMode) {
                                viewModel.toggleBookSelection(book.id)
                            } else {
                                onOpenBook(book.id)
                            }
                        },
                        onToggleFavorite = { viewModel.toggleFavorite(book) },
                        onRename = { bookToRename = book },
                        onAssignShelfAndStatus = { bookToAssign = book },
                        onDelete = { viewModel.moveToTrash(book) }
                    )
                }
            }
        }
    }

    bookToRename?.let { target ->
        RenameBookDialog(
            book = target,
            onDismiss = { bookToRename = null },
            onSave = { title, author ->
                viewModel.renameBook(target.id, title, author)
                bookToRename = null
            }
        )
    }

    bookToAssign?.let { target ->
        AssignShelfAndStatusDialog(
            book = target,
            shelves = state.shelves,
            onDismiss = { bookToAssign = null },
            onSave = { status, shelfIds ->
                viewModel.setReadingStatus(target.id, status)
                viewModel.setBookShelves(target.id, shelfIds)
                bookToAssign = null
            },
            onCreateShelf = viewModel::createShelf
        )
    }

    if (showShelvesSheet) {
        ModalBottomSheet(onDismissRequest = { showShelvesSheet = false }) {
            ShelvesSheetContent(
                shelves = state.shelves,
                shelfCounts = state.shelfCounts,
                selectedShelfId = state.selectedShelfId,
                onSelectShelf = { id ->
                    viewModel.selectShelf(id)
                    showShelvesSheet = false
                },
                onCreateShelf = viewModel::createShelf,
                onRenameShelf = viewModel::renameShelf,
                onDeleteShelf = viewModel::deleteShelf
            )
        }
    }

    if (showTrashSheet) {
        ModalBottomSheet(onDismissRequest = { showTrashSheet = false }) {
            TrashSheetContent(
                trashBooks = state.trashBooks,
                onRestore = viewModel::restoreFromTrash,
                onDeletePermanently = viewModel::deleteBookPermanently,
                onEmptyTrash = viewModel::emptyTrash
            )
        }
    }

    if (showFoldersSheet) {
        ModalBottomSheet(onDismissRequest = { showFoldersSheet = false }) {
            WatchedFoldersSheetContent(
                folders = state.watchedFolders,
                isScanning = state.isScanning,
                onAddFolder = { addFolderLauncher.launch(null) },
                onRemoveFolder = viewModel::removeWatchedFolder,
                onScanNow = viewModel::scanWatchedFolders
            )
        }
    }

    if (showReplacementsSheet) {
        ModalBottomSheet(onDismissRequest = { showReplacementsSheet = false }) {
            TextReplacementsSheetContent(
                rules = state.textReplacements,
                onSaveRule = viewModel::saveTextReplacement,
                onToggleRule = viewModel::toggleTextReplacement,
                onDeleteRule = viewModel::deleteTextReplacement
            )
        }
    }

    if (showStatsDialog) {
        StatsDialog(
            stats = state.stats,
            onDismiss = { showStatsDialog = false }
        )
    }

    if (showBackupDialog) {
        BackupDialog(
            stats = state.stats,
            shelfCount = state.shelves.size,
            replacementCount = state.textReplacements.size,
            apiKeyCount = preferences.geminiApiKeys.size,
            onDismiss = { showBackupDialog = false },
            onChooseLocation = { options ->
                pendingBackupOptions = options
                showBackupDialog = false
                val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                exportBackupLauncher.launch("FoldReader-backup-$stamp.json")
            }
        )
    }

    if (showInfoDialog) {
        AppInfoDialog(
            foldState = foldState,
            onDismiss = { showInfoDialog = false }
        )
    }
}

@Composable
private fun MenuSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    )
}

@Composable
private fun StatusFilterRow(
    selectedFilter: LibraryFilter,
    selectedShelf: Shelf?,
    selectedFormat: BookFormat?,
    onSelectFilter: (LibraryFilter) -> Unit,
    onClearShelf: () -> Unit,
    onClearFormat: () -> Unit
) {
    val statusItems = listOf(
        LibraryFilter.ALL to "Tất cả",
        LibraryFilter.READING to "Đang đọc",
        LibraryFilter.WANT_TO_READ to "Muốn đọc",
        LibraryFilter.COMPLETED to "Đã xong",
        LibraryFilter.FAVORITE to "Yêu thích"
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(statusItems) { (filter, label) ->
            FilterChip(
                selected = selectedFilter == filter,
                onClick = { onSelectFilter(filter) },
                label = { Text(label) }
            )
        }
        if (selectedShelf != null) {
            item(key = "active_shelf") {
                FilterChip(
                    selected = true,
                    onClick = onClearShelf,
                    label = { Text("Kệ: ${selectedShelf.name}") },
                    trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Bỏ lọc", modifier = Modifier.size(16.dp)) }
                )
            }
        }
        if (selectedFormat != null) {
            item(key = "active_format") {
                FilterChip(
                    selected = true,
                    onClick = onClearFormat,
                    label = { Text(selectedFormat.displayLabel) },
                    trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Bỏ lọc", modifier = Modifier.size(16.dp)) }
                )
            }
        }
    }
}

@Composable
private fun ActionChipsRow(
    multiSelectActive: Boolean,
    shelfCount: Int,
    trashCount: Int,
    isScanning: Boolean,
    onToggleMultiSelect: () -> Unit,
    onOpenShelves: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenFolders: () -> Unit,
    onOpenReplacements: () -> Unit
) {
    val trashLabel = if (trashCount > 0) "Thùng rác ($trashCount)" else "Thùng rác"
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "multi_select") {
            ActionChipButton(
                label = "Chọn nhiều",
                icon = Icons.Default.Checklist,
                active = multiSelectActive,
                onClick = onToggleMultiSelect
            )
        }
        item(key = "shelves") {
            ActionChipButton(
                label = "Kệ sách ($shelfCount)",
                icon = Icons.Outlined.Bookmarks,
                onClick = onOpenShelves
            )
        }
        item(key = "trash") {
            ActionChipButton(
                label = trashLabel,
                icon = Icons.Outlined.Delete,
                onClick = onOpenTrash
            )
        }
        item(key = "folders") {
            ActionChipButton(
                label = if (isScanning) "Đang quét thư mục..." else "Thư mục tự động quét",
                icon = Icons.Outlined.FolderOpen,
                showSpinner = isScanning,
                onClick = onOpenFolders
            )
        }
        item(key = "replacements") {
            ActionChipButton(
                label = "Từ điển thay thế câu chữ",
                icon = Icons.Default.Spellcheck,
                onClick = onOpenReplacements
            )
        }
    }
}

@Composable
private fun ActionChipButton(
    label: String,
    icon: ImageVector,
    active: Boolean = false,
    showSpinner: Boolean = false,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = Modifier.height(38.dp)
    ) {
        if (showSpinner) {
            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiSelectActionBar(
    selectedCount: Int,
    totalVisible: Int,
    shelves: List<Shelf>,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onBulkShelf: (String) -> Unit,
    onBulkStatus: (ReadingStatus) -> Unit,
    onBulkFavorite: () -> Unit,
    onBulkTrash: () -> Unit,
    onDone: () -> Unit
) {
    var showShelfMenu by remember { mutableStateOf(false) }
    var showStatusMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Đã chọn $selectedCount / $totalVisible sách",
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Row {
                    TextButton(
                        onClick = { if (selectedCount == totalVisible && totalVisible > 0) onClearSelection() else onSelectAll() }
                    ) {
                        Text(if (selectedCount == totalVisible && totalVisible > 0) "Bỏ chọn" else "Chọn hết")
                    }
                    TextButton(onClick = onDone) { Text("Xong") }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box {
                    TextButton(
                        enabled = selectedCount > 0 && shelves.isNotEmpty(),
                        onClick = { showShelfMenu = true }
                    ) { Text("Gắn kệ") }
                    DropdownMenu(expanded = showShelfMenu, onDismissRequest = { showShelfMenu = false }) {
                        shelves.forEach { shelf ->
                            DropdownMenuItem(
                                text = { Text(shelf.name) },
                                onClick = {
                                    showShelfMenu = false
                                    onBulkShelf(shelf.id)
                                }
                            )
                        }
                    }
                }
                Box {
                    TextButton(
                        enabled = selectedCount > 0,
                        onClick = { showStatusMenu = true }
                    ) { Text("Trạng thái") }
                    DropdownMenu(expanded = showStatusMenu, onDismissRequest = { showStatusMenu = false }) {
                        ReadingStatus.entries.forEach { st ->
                            DropdownMenuItem(
                                text = { Text(st.label) },
                                onClick = {
                                    showStatusMenu = false
                                    onBulkStatus(st)
                                }
                            )
                        }
                    }
                }
                TextButton(enabled = selectedCount > 0, onClick = onBulkFavorite) { Text("Yêu thích") }
                TextButton(enabled = selectedCount > 0, onClick = onBulkTrash) {
                    Text("Thùng rác", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HorizontalBookCard(
    book: Book,
    shelves: List<Shelf>,
    isDarkTheme: Boolean,
    multiSelectMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onAssignShelfAndStatus: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val progressPct = (book.overallProgress * 100).toInt().coerceIn(0, 100)

    val (badgeBg, badgeFg) = statusBadgeColors(book.readingStatus, isDarkTheme)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        border = if (multiSelectMode && isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                BookCoverThumbnail(
                    book = book,
                    modifier = Modifier
                        .width(74.dp)
                        .height(106.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                if (multiSelectMode) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                    ) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onClick() },
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = book.author,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(color = badgeBg, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = book.readingStatus.label,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = badgeFg
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = book.format.displayLabel,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            shelves.take(2).forEach { shelf ->
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = shelf.name,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (!multiSelectMode) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = onToggleFavorite,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (book.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = if (book.isFavorite) "Bỏ yêu thích" else "Yêu thích",
                                    tint = if (book.isFavorite) Color(0xFFD32F2F) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            IconButton(
                                onClick = onRename,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Đổi tên sách",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LinearProgressIndicator(
                        progress = { book.overallProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        strokeCap = StrokeCap.Round
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "$progressPct%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!multiSelectMode) {
                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Thêm tùy chọn",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    text = { Text("Đổi tên sách") },
                                    onClick = {
                                        menuExpanded = false
                                        onRename()
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Default.CollectionsBookmark, contentDescription = null) },
                                    text = { Text("Gắn kệ & Trạng thái đọc") },
                                    onClick = {
                                        menuExpanded = false
                                        onAssignShelfAndStatus()
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null) },
                                    text = { Text("Xóa sách") },
                                    onClick = {
                                        menuExpanded = false
                                        onDelete()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun statusBadgeColors(status: ReadingStatus, isDark: Boolean): Pair<Color, Color> =
    if (isDark) {
        when (status) {
            ReadingStatus.READING -> Color(0xFF1A3A52) to Color(0xFF90CAF9)
            ReadingStatus.WANT_TO_READ -> Color(0xFF3E3321) to Color(0xFFFFD54F)
            ReadingStatus.COMPLETED -> Color(0xFF1B3B2B) to Color(0xFFA5D6A7)
        }
    } else {
        when (status) {
            ReadingStatus.READING -> Color(0xFFD6EAF8) to Color(0xFF1A5276)
            ReadingStatus.WANT_TO_READ -> Color(0xFFEDE2CC) to Color(0xFF6B4E1B)
            ReadingStatus.COMPLETED -> Color(0xFFD5F5E3) to Color(0xFF1E6B40)
        }
    }

@Composable
private fun BookCoverThumbnail(
    book: Book,
    modifier: Modifier = Modifier
) {
    val coverBitmap by produceState<Bitmap?>(initialValue = null, book.coverPath) {
        value = withContext(Dispatchers.IO) {
            val path = book.coverPath ?: return@withContext null
            val file = File(path)
            if (!file.exists()) return@withContext null
            runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
        }
    }

    if (coverBitmap != null) {
        Image(
            bitmap = coverBitmap!!.asImageBitmap(),
            contentDescription = book.title,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = modifier
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.AutoStories,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EmptyLibraryState(
    hasAnyBooks: Boolean,
    hasActiveFilters: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 64.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.AutoStories,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = when {
                hasAnyBooks && hasActiveFilters -> "Không tìm thấy sách phù hợp"
                else -> "Chưa có sách nào trong thư viện"
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = when {
                hasAnyBooks && hasActiveFilters -> "Thử xóa từ khóa tìm kiếm hoặc chọn bộ lọc khác."
                else -> "Nhấn nút + ở góc dưới phải để thêm file EPUB, PDF hoặc AZW3 (không DRM), hoặc gắn \"Thư mục tự động quét\"."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
