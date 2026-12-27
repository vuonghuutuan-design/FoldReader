package com.foldreader.app.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.foldreader.app.domain.model.Highlight
import com.foldreader.app.domain.model.HighlightColor

/**
 * Right-half workspace for the Z Fold 7 "Đọc - Ghi song song" mode (never overlaps the book page
 * on the left half of the physical crease). Contains:
 * - Tab 0 ("Sổ tay"): quick inline note composer + chapter/book notes & highlights list
 * - Tab 1 ("Tra cứu AI"): context-aware Gemini 4 Hydrogen book Q&A, explanations & translation
 */
@Composable
internal fun SplitWorkspacePane(
    activeTab: Int,
    unitLabel: String,
    highlights: List<Highlight>,
    currentUnitIndex: Int,
    notebookQuote: String,
    pageExcerpt: String,
    hasGeminiKey: Boolean,
    aiMessages: List<AiLookupMessage>,
    isAiLoading: Boolean,
    onSelectTab: (Int) -> Unit,
    onClearQuote: () -> Unit,
    onSaveNote: (quote: String, note: String, color: HighlightColor) -> Unit,
    onSelectHighlight: (Highlight) -> Unit,
    onEditHighlight: (Highlight) -> Unit,
    onDeleteHighlight: (Long) -> Unit,
    onAskAi: (question: String, excerpt: String) -> Unit,
    onSaveAiToNote: (String) -> Unit,
    onClearAiChat: () -> Unit,
    onOpenTtsKeySettings: () -> Unit,
    onCloseSplit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Đọc - Ghi song song · $unitLabel",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onCloseSplit, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Đóng chế độ song song", modifier = Modifier.size(18.dp))
                }
            }

            TabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { onSelectTab(0) },
                    text = { Text("Sổ tay (${highlights.size})") }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { onSelectTab(1) },
                    text = { Text("Tra cứu AI") }
                )
            }

            when (activeTab) {
                0 -> NotebookWorkspaceTab(
                    highlights = highlights,
                    currentUnitIndex = currentUnitIndex,
                    notebookQuote = notebookQuote,
                    onClearQuote = onClearQuote,
                    onSaveNote = onSaveNote,
                    onSelectHighlight = onSelectHighlight,
                    onEditHighlight = onEditHighlight,
                    onDeleteHighlight = onDeleteHighlight
                )
                else -> AiLookupWorkspaceTab(
                    notebookQuote = notebookQuote,
                    pageExcerpt = pageExcerpt,
                    hasGeminiKey = hasGeminiKey,
                    messages = aiMessages,
                    isLoading = isAiLoading,
                    onAskAi = onAskAi,
                    onSaveAiToNote = onSaveAiToNote,
                    onClearChat = onClearAiChat,
                    onOpenTtsKeySettings = onOpenTtsKeySettings
                )
            }
        }
    }
}

@Composable
internal fun NotebookWorkspaceTab(
    highlights: List<Highlight>,
    currentUnitIndex: Int,
    notebookQuote: String,
    onClearQuote: () -> Unit,
    onSaveNote: (quote: String, note: String, color: HighlightColor) -> Unit,
    onSelectHighlight: (Highlight) -> Unit,
    onEditHighlight: (Highlight) -> Unit,
    onDeleteHighlight: (Long) -> Unit
) {
    var draftNote by remember { mutableStateOf("") }
    var pickedColor by remember { mutableStateOf(HighlightColor.YELLOW) }
    var currentChapterOnly by remember { mutableStateOf(false) }

    val visibleHighlights = remember(highlights, currentUnitIndex, currentChapterOnly) {
        if (currentChapterOnly) highlights.filter { it.unitIndex == currentUnitIndex } else highlights
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (notebookQuote.isNotBlank()) {
            Surface(
                color = Color(android.graphics.Color.parseColor(pickedColor.hex)).copy(alpha = 0.45f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = notebookQuote,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF1C1B1A),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onClearQuote, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Bỏ trích dẫn", modifier = Modifier.size(14.dp), tint = Color(0xFF1C1B1A))
                    }
                }
            }
        }

        OutlinedTextField(
            value = draftNote,
            onValueChange = { draftNote = it },
            placeholder = { Text("Ghi chú nhanh suy nghĩ / ý chính trang này...") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HighlightColor.entries.forEach { c ->
                    val selected = c == pickedColor
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(android.graphics.Color.parseColor(c.hex)))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable { pickedColor = c }
                    )
                }
            }
            Button(
                enabled = draftNote.isNotBlank() || notebookQuote.isNotBlank(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                onClick = {
                    onSaveNote(notebookQuote, draftNote, pickedColor)
                    draftNote = ""
                }
            ) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Lưu ghi chú")
            }
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !currentChapterOnly,
                onClick = { currentChapterOnly = false },
                label = { Text("Cả sách (${highlights.size})") }
            )
            FilterChip(
                selected = currentChapterOnly,
                onClick = { currentChapterOnly = true },
                label = { Text("Mục này (${highlights.count { it.unitIndex == currentUnitIndex }})") }
            )
        }

        if (visibleHighlights.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Chạm giữ một đoạn văn bên trái hoặc viết ghi chú ở trên.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(visibleHighlights, key = { it.id }) { hl ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectHighlight(hl) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(android.graphics.Color.parseColor(hl.color.hex)))
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = hl.selectedText,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (hl.note.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = hl.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            IconButton(onClick = { onEditHighlight(hl) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.EditNote, contentDescription = "Sửa", modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { onDeleteHighlight(hl.id) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Xóa", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AiLookupWorkspaceTab(
    notebookQuote: String,
    pageExcerpt: String,
    hasGeminiKey: Boolean,
    messages: List<AiLookupMessage>,
    isLoading: Boolean,
    onAskAi: (question: String, excerpt: String) -> Unit,
    onSaveAiToNote: (String) -> Unit,
    onClearChat: () -> Unit,
    onOpenTtsKeySettings: () -> Unit
) {
    var question by remember { mutableStateOf("") }
    val activeExcerpt = notebookQuote.ifBlank { pageExcerpt }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!hasGeminiKey) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Cần gắn Gemini API Key (dùng chung với TTS) để tra cứu AI.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenTtsKeySettings) { Text("Gắn key") }
                }
            }
        }

        // Quick 1-tap reader prompts
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val quickPrompts = listOf(
                "Giải nghĩa từ/ý" to "Giải thích ngắn gọn các từ Hán Việt, ẩn dụ hoặc ý nghĩa đoạn đang đọc.",
                "Tóm tắt đoạn" to "Tóm tắt súc tích nội dung chính của trang/đoạn này.",
                "Nhân vật" to "Liệt kê và nhắc ngắn vai trò các nhân vật xuất hiện trong đoạn này.",
                "Dịch tiếng Việt" to "Dịch tự nhiên, trôi chảy đoạn trích sang tiếng Việt."
            )
            quickPrompts.forEach { (chipLabel, prompt) ->
                OutlinedButton(
                    enabled = !isLoading && activeExcerpt.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp),
                    onClick = { onAskAi(prompt, activeExcerpt) }
                ) {
                    Text(chipLabel, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Tra cứu Gemini 4 AI",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Bấm một nút gợi ý ở trên hoặc hỏi bất kỳ điều gì về trang sách bên trái.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                msg.isError -> MaterialTheme.colorScheme.errorContainer
                                msg.isUser -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (msg.isError) MaterialTheme.colorScheme.onErrorContainer
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                if (!msg.isUser && !msg.isError) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            onClick = { onSaveAiToNote(msg.text) }
                                        ) {
                                            Text("Lưu vào Sổ tay", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (isLoading) {
                        item(key = "loading") {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Gemini đang phân tích trang sách...", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                placeholder = { Text("Hỏi AI về trang đang đọc...") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            if (messages.isNotEmpty()) {
                IconButton(onClick = onClearChat, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Xóa hội thoại", modifier = Modifier.size(18.dp))
                }
            }
            IconButton(
                enabled = !isLoading && question.isNotBlank(),
                onClick = {
                    val q = question
                    question = ""
                    onAskAi(q, activeExcerpt)
                }
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gửi câu hỏi", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
