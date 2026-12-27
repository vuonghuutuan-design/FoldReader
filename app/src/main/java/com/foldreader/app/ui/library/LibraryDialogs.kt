package com.foldreader.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.foldreader.app.domain.model.Book
import com.foldreader.app.domain.model.FoldPosture
import com.foldreader.app.domain.model.FoldState
import com.foldreader.app.domain.model.ReadingStats
import com.foldreader.app.domain.model.ReadingStatus
import com.foldreader.app.domain.model.Shelf
import com.foldreader.app.domain.model.TextReplacement
import com.foldreader.app.domain.model.WatchedFolder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun RenameBookDialog(
    book: Book,
    onDismiss: () -> Unit,
    onSave: (title: String, author: String) -> Unit
) {
    var title by remember(book.id, book.title) { mutableStateOf(book.title) }
    var author by remember(book.id, book.author) { mutableStateOf(book.author) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Đổi tên sách") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Tên sách") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text("Tác giả") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.trim().isNotEmpty(),
                onClick = { onSave(title.trim(), author.trim()) }
            ) {
                Text("Lưu")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
internal fun AssignShelfAndStatusDialog(
    book: Book,
    shelves: List<Shelf>,
    onDismiss: () -> Unit,
    onSave: (status: ReadingStatus, shelfIds: Set<String>) -> Unit,
    onCreateShelf: (String) -> Unit
) {
    var selectedStatus by remember(book.id, book.readingStatus) { mutableStateOf(book.readingStatus) }
    var selectedShelves by remember(book.id, book.shelfIds) { mutableStateOf(book.shelfIds) }
    var newShelfName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gắn kệ & Trạng thái đọc") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text("Trạng thái đọc", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReadingStatus.entries.forEach { st ->
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = st },
                            label = { Text(st.label, maxLines = 1) }
                        )
                    }
                }

                HorizontalDivider()
                Text("Kệ sách", style = MaterialTheme.typography.labelLarge)

                if (shelves.isEmpty()) {
                    Text(
                        text = "Chưa có kệ nào. Tạo kệ mới bên dưới:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 180.dp)) {
                        items(shelves, key = { it.id }) { shelf ->
                            val checked = shelf.id in selectedShelves
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedShelves = if (checked) {
                                            selectedShelves - shelf.id
                                        } else {
                                            selectedShelves + shelf.id
                                        }
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedShelves = if (it) {
                                            selectedShelves + shelf.id
                                        } else {
                                            selectedShelves - shelf.id
                                        }
                                    }
                                )
                                Text(shelf.name, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newShelfName,
                        onValueChange = { newShelfName = it },
                        placeholder = { Text("Tạo kệ mới...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        enabled = newShelfName.trim().isNotEmpty(),
                        onClick = {
                            onCreateShelf(newShelfName.trim())
                            newShelfName = ""
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Tạo kệ")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(selectedStatus, selectedShelves) }) {
                Text("Áp dụng")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
internal fun ShelvesSheetContent(
    shelves: List<Shelf>,
    shelfCounts: Map<String, Int>,
    selectedShelfId: String?,
    onSelectShelf: (String?) -> Unit,
    onCreateShelf: (String) -> Unit,
    onRenameShelf: (String, String) -> Unit,
    onDeleteShelf: (String) -> Unit
) {
    var newShelfName by remember { mutableStateOf("") }
    var editingShelf by remember { mutableStateOf<Shelf?>(null) }
    var editName by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Kệ sách (${shelves.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (selectedShelfId != null) {
                TextButton(onClick = { onSelectShelf(null) }) {
                    Text("Bỏ lọc kệ")
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = newShelfName,
                onValueChange = { newShelfName = it },
                placeholder = { Text("Tên kệ mới (vd: Trinh thám, Tiểu thuyết)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                enabled = newShelfName.trim().isNotEmpty(),
                onClick = {
                    onCreateShelf(newShelfName.trim())
                    newShelfName = ""
                }
            ) {
                Text("Tạo")
            }
        }

        if (shelves.isEmpty()) {
            Text(
                text = "Chưa có kệ sách nào. Tạo kệ để phân loại sách dễ dàng hơn.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(shelves, key = { it.id }) { shelf ->
                    val count = shelfCounts[shelf.id] ?: 0
                    val isSelected = selectedShelfId == shelf.id
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectShelf(if (isSelected) null else shelf.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CollectionsBookmark,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(shelf.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "$count sách",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(Icons.Default.Check, contentDescription = "Đang lọc", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = {
                                editingShelf = shelf
                                editName = shelf.name
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Đổi tên kệ", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteShelf(shelf.id) }) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Xóa kệ",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingShelf?.let { shelf ->
        AlertDialog(
            onDismissRequest = { editingShelf = null },
            title = { Text("Đổi tên kệ sách") },
            text = {
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it },
                    label = { Text("Tên kệ") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = editName.trim().isNotEmpty(),
                    onClick = {
                        onRenameShelf(shelf.id, editName.trim())
                        editingShelf = null
                    }
                ) { Text("Lưu") }
            },
            dismissButton = {
                TextButton(onClick = { editingShelf = null }) { Text("Hủy") }
            }
        )
    }
}

@Composable
internal fun TrashSheetContent(
    trashBooks: List<Book>,
    onRestore: (String) -> Unit,
    onDeletePermanently: (String) -> Unit,
    onEmptyTrash: () -> Unit
) {
    var confirmEmpty by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Thùng rác (${trashBooks.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (trashBooks.isNotEmpty()) {
                TextButton(onClick = { confirmEmpty = true }) {
                    Text("Dọn sạch", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (trashBooks.isEmpty()) {
            Text(
                text = "Thùng rác đang trống. Sách khi xóa sẽ nằm tạm ở đây để bạn khôi phục nếu cần.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 20.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(trashBooks, key = { it.id }) { book ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(book.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${book.author} · ${book.format.displayLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onRestore(book.id) }) {
                                Icon(Icons.Default.RestoreFromTrash, contentDescription = "Khôi phục")
                            }
                            IconButton(onClick = { onDeletePermanently(book.id) }) {
                                Icon(
                                    Icons.Default.DeleteForever,
                                    contentDescription = "Xóa vĩnh viễn",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("Dọn sạch thùng rác?") },
            text = { Text("Toàn bộ ${trashBooks.size} sách trong thùng rác sẽ bị xóa vĩnh viễn khỏi máy (file gốc trên thẻ/Downloads không bị xóa).") },
            confirmButton = {
                TextButton(onClick = {
                    confirmEmpty = false
                    onEmptyTrash()
                }) { Text("Xóa hết", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmpty = false }) { Text("Hủy") }
            }
        )
    }
}

@Composable
internal fun WatchedFoldersSheetContent(
    folders: List<WatchedFolder>,
    isScanning: Boolean,
    onAddFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    onScanNow: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Thư mục tự động quét", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            text = "Chọn các thư mục chứa EPUB, PDF hoặc AZW3. Ứng dụng sẽ tự phát hiện và thêm sách mới (bỏ qua sách đã có).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onAddFolder) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Thêm thư mục")
            }
            OutlinedButton(
                enabled = folders.isNotEmpty() && !isScanning,
                onClick = onScanNow
            ) {
                if (isScanning) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(if (isScanning) "Đang quét..." else "Quét ngay")
            }
        }

        if (folders.isEmpty()) {
            Text(
                text = "Chưa có thư mục nào được theo dõi.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(folders, key = { it.uriString }) { folder ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(folder.displayName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = folder.lastScannedAt?.let { "Quét lần cuối: ${dateFmt.format(Date(it))}" }
                                    ?: "Chưa quét"
                                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onRemoveFolder(folder.uriString) }) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Gỡ thư mục",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TextReplacementsSheetContent(
    rules: List<TextReplacement>,
    onSaveRule: (TextReplacement) -> Unit,
    onToggleRule: (Long, Boolean) -> Unit,
    onDeleteRule: (Long) -> Unit
) {
    var source by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf(0L) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Từ điển thay thế câu chữ", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            text = "Áp dụng trực tiếp khi đọc EPUB / AZW3 mà không làm thay đổi file sách gốc (hữu ích để sửa lỗi dịch, tên riêng).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = source,
                onValueChange = { source = it },
                label = { Text("Từ gốc") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = target,
                onValueChange = { target = it },
                label = { Text("Thay bằng") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { caseSensitive = !caseSensitive }
            ) {
                Checkbox(checked = caseSensitive, onCheckedChange = { caseSensitive = it })
                Text("Phân biệt hoa/thường", style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (editingId != 0L) {
                    TextButton(onClick = {
                        editingId = 0L
                        source = ""
                        target = ""
                        caseSensitive = false
                    }) { Text("Hủy sửa") }
                }
                Button(
                    enabled = source.isNotEmpty(),
                    onClick = {
                        onSaveRule(
                            TextReplacement(
                                id = editingId,
                                sourcePattern = source,
                                replacementText = target,
                                caseSensitive = caseSensitive,
                                enabled = true
                            )
                        )
                        editingId = 0L
                        source = ""
                        target = ""
                        caseSensitive = false
                    }
                ) {
                    Text(if (editingId != 0L) "Cập nhật" else "Thêm")
                }
            }
        }

        HorizontalDivider()

        if (rules.isEmpty()) {
            Text(
                text = "Chưa có quy tắc thay thế nào.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(rules, key = { it.id }) { rule ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        editingId = rule.id
                                        source = rule.sourcePattern
                                        target = rule.replacementText
                                        caseSensitive = rule.caseSensitive
                                    }
                            ) {
                                Text(
                                    text = "${rule.sourcePattern} → ${rule.replacementText.ifEmpty { "(xóa)" }}",
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (rule.caseSensitive) {
                                    Text(
                                        "Phân biệt hoa/thường",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { onToggleRule(rule.id, it) }
                            )
                            IconButton(onClick = { onDeleteRule(rule.id) }) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Xóa quy tắc",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StatsDialog(
    stats: ReadingStats,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thống kê đọc sách") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatRow("Tổng thời gian đọc", formatReadingDuration(stats.totalReadingTimeMs))
                HorizontalDivider()
                StatRow("Tổng số sách", "${stats.totalBooks}")
                StatRow("Đang đọc", "${stats.readingCount}")
                StatRow("Muốn đọc", "${stats.wantToReadCount}")
                StatRow("Đã xong", "${stats.completedCount}")
                StatRow("Yêu thích", "${stats.favoriteCount}")
                StatRow("Trong thùng rác", "${stats.trashCount}")
                HorizontalDivider()
                StatRow("Highlight & ghi chú", "${stats.totalHighlights}")
                StatRow("Dấu trang (Bookmark)", "${stats.totalBookmarks}")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

private fun formatReadingDuration(ms: Long): String {
    val totalMinutes = (ms / 60_000L).coerceAtLeast(0L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0 -> "${hours} giờ ${minutes} phút"
        totalMinutes > 0 -> "$totalMinutes phút"
        else -> "${(ms / 1_000L).coerceAtLeast(0L)} giây"
    }
}

@Composable
internal fun AppInfoDialog(
    foldState: FoldState,
    onDismiss: () -> Unit
) {
    val postureText = when (foldState.posture) {
        FoldPosture.FOLDED_SINGLE -> "Màn ngoài (1 trang)"
        FoldPosture.FLAT_DUAL -> "Màn trong mở phẳng (hỗ trợ 1/2 trang)"
        FoldPosture.BOOK_MODE -> "Book Mode (tách theo bản lề)"
        FoldPosture.TABLETOP_FLEX -> "Flex Mode (gập ngang)"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.AutoStories, contentDescription = null) },
        title = { Text("FoldReader v0.8.0") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Ứng dụng đọc sách cá nhân cho Samsung Galaxy Z Fold 7: biến máy gập thành cuốn sách giấy thực thụ với bản lề vật lý làm gáy sách (100% offline, không dùng WebView; chỉ dùng mạng khi bật Gemini TTS hoặc Tra cứu AI).",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text("Trạng thái hiện tại: $postureText", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(2.dp))
                Text(
                    "• Spread View căn đối xứng đúng nếp gấp bản lề khi mở rộng, tự thu về 1 trang liền mạch khi gập.\n" +
                        "• Đọc - Ghi song song: Nửa trái đọc sách sạch, nửa phải là Sổ tay ghi nhanh & Tra cứu AI (Gemini 4 Hydrogen).\n" +
                        "• Lật trang vật lý 3D, gập nhẹ bản lề để lật trang, và Bàn đọc Tabletop Flex Mode 5 tab.\n" +
                        "• EPUB, PDF, AZW3 (PalmDOC + HUFF/CDIC), đọc truyện Gemini 3.8 TTS & Sao lưu JSON v3.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}

@Composable
internal fun BackupDialog(
    stats: ReadingStats,
    shelfCount: Int,
    replacementCount: Int,
    apiKeyCount: Int,
    onDismiss: () -> Unit,
    onChooseLocation: (com.foldreader.app.domain.model.BackupOptions) -> Unit
) {
    var includePreferences by remember { mutableStateOf(true) }
    var includeReplacements by remember { mutableStateOf(true) }
    var includeTrash by remember { mutableStateOf(true) }
    var includeApiKeys by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                text = "Sao lưu lên Google Drive (v3)",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Medium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Sao lưu toàn bộ lịch sử đọc theo vân tay sách, dấu trang, highlight & ghi chú, kệ sách, thống kê thời gian đọc, từ điển thay thế câu chữ và cài đặt giao diện / giọng đọc.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${stats.totalBooks} sách · $shelfCount kệ · ${stats.totalBookmarks} dấu trang · ${stats.totalHighlights} highlight · $replacementCount quy tắc",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    BackupOptionRow(
                        label = "Bao gồm cài đặt giao diện & giọng đọc",
                        checked = includePreferences,
                        onCheckedChange = { includePreferences = it }
                    )
                    BackupOptionRow(
                        label = "Bao gồm từ điển thay thế câu chữ ($replacementCount)",
                        checked = includeReplacements,
                        onCheckedChange = { includeReplacements = it }
                    )
                    BackupOptionRow(
                        label = "Bao gồm sách trong thùng rác (${stats.trashCount})",
                        checked = includeTrash,
                        onCheckedChange = { includeTrash = it }
                    )
                    BackupOptionRow(
                        label = "Bao gồm danh sách Gemini API Key ($apiKeyCount)",
                        checked = includeApiKeys,
                        onCheckedChange = { includeApiKeys = it }
                    )
                }

                Text(
                    text = "Lưu ý: Khi đổi máy sẽ không cần dán lại từng key nếu bạn tích chọn API Key. Hãy giữ tệp sao lưu ở chế độ riêng tư trên Google Drive. File sách gốc (EPUB/PDF/AZW3) không nằm trong tệp JSON.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                shape = RoundedCornerShape(999.dp),
                onClick = {
                    onChooseLocation(
                        com.foldreader.app.domain.model.BackupOptions(
                            includePreferences = includePreferences,
                            includeReplacements = includeReplacements,
                            includeTrash = includeTrash,
                            includeApiKeys = includeApiKeys
                        )
                    )
                }
            ) {
                Text(
                    text = "Chọn nơi lưu",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}

@Composable
private fun BackupOptionRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
