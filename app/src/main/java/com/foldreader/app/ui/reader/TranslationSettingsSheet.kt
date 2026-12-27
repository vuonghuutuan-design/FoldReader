package com.foldreader.app.ui.reader

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.foldreader.app.domain.model.ReadingPreferences
import com.foldreader.app.domain.model.TranslationDisplayMode
import com.foldreader.app.domain.model.TranslationEngine
import com.foldreader.app.domain.model.TranslationSourceLang
import com.foldreader.app.translate.BookTranslationClient
import com.foldreader.app.tts.TtsTextChunker
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TranslationSettingsSheet(
    preferences: ReadingPreferences,
    isReflowable: Boolean,
    isTranslating: Boolean,
    cachedParagraphCount: Int,
    statusMessage: String?,
    onUpdatePreferences: ((ReadingPreferences) -> ReadingPreferences) -> Unit,
    onTranslateCurrentChapter: () -> Unit,
    onClearBookTranslationCache: () -> Unit,
    onOpenGeminiKeysSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var googleKeyInput by remember(preferences.googleTranslateApiKey) {
        mutableStateOf(preferences.googleTranslateApiKey)
    }
    var showRawGoogleKey by remember { mutableStateOf(false) }
    var testKeyStatus by remember { mutableStateOf<String?>(null) }
    var isTestingGoogleKey by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 30.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Translate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column {
                Text(
                    text = "Dịch sang tiếng Việt",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Tối ưu song ngữ qua bản lề Z Fold 7 · Lưu offline tự động",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!isReflowable) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Tài liệu PDF dạng ảnh/trang cố định hiện hỗ trợ dịch đoạn trích trong khung Đọc – Ghi song song. Chế độ dịch toàn trang / song ngữ bản lề hỗ trợ trực tiếp cho EPUB và AZW3.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // 1. Display Mode
        Text("Chế độ hiển thị bản dịch", style = MaterialTheme.typography.labelLarge)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TranslationDisplayMode.entries.forEach { mode ->
                val selected = preferences.translationDisplayMode == mode
                Surface(
                    onClick = {
                        onUpdatePreferences { it.copy(translationDisplayMode = mode) }
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                            Text(
                                text = mode.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider()

        // 2. Engine selector (Google Cloud Translation API v2 + Gemini AI)
        Text("Bộ máy dịch (Google API)", style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TranslationEngine.entries.forEach { engine ->
                FilterChip(
                    selected = preferences.translationEngine == engine,
                    onClick = { onUpdatePreferences { it.copy(translationEngine = engine) } },
                    leadingIcon = {
                        Icon(
                            imageVector = if (engine == TranslationEngine.GOOGLE_CLOUD) {
                                Icons.Default.Translate
                            } else {
                                Icons.Default.AutoAwesome
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(engine.label) }
                )
            }
        }

        // 3. Source language
        Text("Ngôn ngữ sách gốc", style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TranslationSourceLang.entries.forEach { lang ->
                FilterChip(
                    selected = preferences.translationSourceLang == lang,
                    onClick = { onUpdatePreferences { it.copy(translationSourceLang = lang) } },
                    label = { Text(lang.label) }
                )
            }
        }

        HorizontalDivider()

        // 4. API Keys configuration (Both Google Cloud Translation API Key & Gemini API Keys)
        if (preferences.translationEngine == TranslationEngine.GOOGLE_CLOUD) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Google Cloud Translation API Key", style = MaterialTheme.typography.labelLarge)
                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://console.cloud.google.com/apis/library/translate.googleapis.com")
                                )
                            )
                        }
                    }
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bật Cloud Translate")
                }
            }

            OutlinedTextField(
                value = googleKeyInput,
                onValueChange = { googleKeyInput = it },
                label = { Text("Dán Google Cloud API Key (AIza...)") },
                singleLine = true,
                visualTransformation = if (showRawGoogleKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    Row {
                        IconButton(onClick = { showRawGoogleKey = !showRawGoogleKey }) {
                            Icon(Icons.Default.Key, contentDescription = "Hiện/ẩn key")
                        }
                        if (googleKeyInput.isNotEmpty()) {
                            IconButton(onClick = {
                                googleKeyInput = ""
                                onUpdatePreferences { it.copy(googleTranslateApiKey = "") }
                                testKeyStatus = "Đã xóa Google Cloud API Key."
                            }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Xóa key")
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val trimmed = googleKeyInput.trim()
                        onUpdatePreferences { it.copy(googleTranslateApiKey = trimmed) }
                        testKeyStatus = if (trimmed.isNotEmpty()) {
                            "Đã lưu Google Cloud API Key (${TtsTextChunker.maskApiKey(trimmed)})."
                        } else {
                            "Đã xóa API Key."
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Lưu API Key")
                }

                OutlinedButton(
                    enabled = !isTestingGoogleKey && googleKeyInput.trim().isNotEmpty(),
                    onClick = {
                        val candidate = googleKeyInput.trim()
                        onUpdatePreferences { it.copy(googleTranslateApiKey = candidate) }
                        isTestingGoogleKey = true
                        testKeyStatus = null
                        scope.launch {
                            BookTranslationClient.testGoogleTranslateApiKey(candidate)
                                .onSuccess { msg -> testKeyStatus = msg }
                                .onFailure { err -> testKeyStatus = "Lỗi: ${err.message}" }
                            isTestingGoogleKey = false
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    if (isTestingGoogleKey) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Kiểm tra Key")
                }
            }

            testKeyStatus?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (msg.startsWith("Lỗi")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (preferences.geminiApiKeys.isEmpty()) {
                            "Chưa có Gemini API Key nào được khai báo."
                        } else {
                            "Đang dùng chung ${preferences.geminiApiKeys.size} Gemini API Key (tự xoay vòng khi giới hạn lượt)."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(onClick = onOpenGeminiKeysSettings) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Quản lý Gemini API Key")
                    }
                }
            }
        }

        if (isReflowable) {
            HorizontalDivider()
            Text(
                text = "Bộ nhớ đệm dịch offline: $cachedParagraphCount đoạn đã lưu trong sách này",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    enabled = !isTranslating,
                    onClick = onTranslateCurrentChapter,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isTranslating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Đang dịch…")
                    } else {
                        Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Dịch cả chương")
                    }
                }

                OutlinedButton(
                    enabled = cachedParagraphCount > 0 && !isTranslating,
                    onClick = onClearBookTranslationCache
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Xóa cache")
                }
            }
        }

        statusMessage?.let { msg ->
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        Spacer(Modifier.height(4.dp))
    }
}
