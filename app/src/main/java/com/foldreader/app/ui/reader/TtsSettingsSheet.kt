package com.foldreader.app.ui.reader

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.material3.Slider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.foldreader.app.domain.model.GeminiVoiceOption
import com.foldreader.app.domain.model.ReadingPreferences
import com.foldreader.app.domain.model.TtsEngine
import com.foldreader.app.domain.model.TtsSleepTimer
import com.foldreader.app.domain.model.TtsStylePreset
import com.foldreader.app.tts.GeminiTtsClient
import com.foldreader.app.tts.TtsTextChunker
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TtsSettingsSheet(
    preferences: ReadingPreferences,
    activeSleepTimer: TtsSleepTimer,
    geminiClient: GeminiTtsClient,
    onUpdatePreferences: ((ReadingPreferences) -> ReadingPreferences) -> Unit,
    onSelectSleepTimer: (TtsSleepTimer) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var keyInput by remember { mutableStateOf("") }
    var keyStatusMsg by remember { mutableStateOf<String?>(null) }
    var isTestingKey by remember { mutableStateOf(false) }

    var voices by remember { mutableStateOf(GeminiVoiceOption.PREBUILT_DEFAULTS) }
    var isFetchingVoices by remember { mutableStateOf(false) }
    var customVoiceId by remember(preferences.ttsVoice) { mutableStateOf(preferences.ttsVoice) }
    var voiceStatusMsg by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Đọc truyện (Gemini TTS & Giọng máy)",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        // Engine selector
        Text("Bộ đọc giọng nói", style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TtsEngine.entries.forEach { engine ->
                FilterChip(
                    selected = preferences.ttsEngine == engine,
                    onClick = { onUpdatePreferences { it.copy(ttsEngine = engine) } },
                    label = { Text(engine.label) }
                )
            }
        }

        // Speed slider
        Column {
            Text(
                text = "Tốc độ đọc: ${"%.2f".format(preferences.ttsSpeed)}x",
                style = MaterialTheme.typography.labelLarge
            )
            Slider(
                value = preferences.ttsSpeed,
                onValueChange = { v ->
                    val snapped = ((v * 20f).toInt() / 20f).coerceIn(0.75f, 2.0f)
                    onUpdatePreferences { it.copy(ttsSpeed = snapped) }
                },
                valueRange = 0.75f..2.0f
            )
        }

        // Sleep timer
        Text("Hẹn giờ ngủ", style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TtsSleepTimer.entries.forEach { timer ->
                FilterChip(
                    selected = activeSleepTimer == timer,
                    onClick = { onSelectSleepTimer(timer) },
                    label = { Text(timer.label) }
                )
            }
        }

        if (preferences.ttsEngine != TtsEngine.ANDROID_LOCAL) {
            HorizontalDivider()

            // API Keys management
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Gemini API Key (${preferences.geminiApiKeys.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))
                        )
                    }
                }) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Lấy key AI Studio")
                }
            }

            Text(
                text = "Bạn có thể dán 1 hoặc nhiều Gemini API Key (mỗi dòng 1 key). App sẽ tự xoay vòng khi một key chạm giới hạn lượt (HTTP 429).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = keyInput,
                onValueChange = { keyInput = it },
                placeholder = { Text("Dán Gemini API Key (AIza...)") },
                leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                minLines = 1,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = keyInput.isNotBlank(),
                    onClick = {
                        val added = TtsTextChunker.parseApiKeys(keyInput)
                        if (added.isNotEmpty()) {
                            onUpdatePreferences { cur ->
                                cur.copy(geminiApiKeys = (cur.geminiApiKeys + added).distinct())
                            }
                            keyInput = ""
                            keyStatusMsg = "Đã thêm ${added.size} API key."
                        }
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Gán key")
                }

                OutlinedButton(
                    enabled = !isTestingKey && (keyInput.isNotBlank() || preferences.geminiApiKeys.isNotEmpty()),
                    onClick = {
                        val candidate = TtsTextChunker.parseApiKeys(keyInput).firstOrNull()
                            ?: preferences.geminiApiKeys.firstOrNull()
                            ?: return@OutlinedButton
                        isTestingKey = true
                        keyStatusMsg = "Đang kiểm tra kết nối..."
                        scope.launch {
                            geminiClient.testApiKey(candidate)
                                .onSuccess { msg -> keyStatusMsg = msg }
                                .onFailure { err -> keyStatusMsg = "Lỗi key: ${err.message}" }
                            isTestingKey = false
                        }
                    }
                ) {
                    if (isTestingKey) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text("Kiểm tra")
                }
            }

            keyStatusMsg?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (preferences.geminiApiKeys.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    preferences.geminiApiKeys.forEachIndexed { idx, key ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "#${idx + 1} · ${TtsTextChunker.maskApiKey(key)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        onUpdatePreferences { cur ->
                                            cur.copy(geminiApiKeys = cur.geminiApiKeys.filterNot { it == key })
                                        }
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Xóa key",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // Voice selector + live Extended Voice Library fetch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Giọng đọc (${preferences.ttsVoice})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(
                    enabled = !isFetchingVoices && preferences.geminiApiKeys.isNotEmpty(),
                    onClick = {
                        isFetchingVoices = true
                        voiceStatusMsg = "Đang tải giọng từ Gemini..."
                        scope.launch {
                            geminiClient.fetchVoices(preferences.geminiApiKeys)
                                .onSuccess { fetched ->
                                    voices = fetched
                                    voiceStatusMsg = "Đã tải ${fetched.size} giọng từ Gemini."
                                }
                                .onFailure { err ->
                                    voiceStatusMsg = "Không tải được danh sách giọng: ${err.message}"
                                }
                            isFetchingVoices = false
                        }
                    }
                ) {
                    if (isFetchingVoices) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text("Tải từ Gemini")
                }
            }

            voiceStatusMsg?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customVoiceId,
                    onValueChange = { customVoiceId = it },
                    label = { Text("Tên / ID giọng tùy chỉnh (vd: Sulafat, voice_...)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    enabled = customVoiceId.isNotBlank(),
                    onClick = {
                        onUpdatePreferences { it.copy(ttsVoice = customVoiceId.trim()) }
                    }
                ) {
                    Text("Áp dụng")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(voices, key = { it.id }) { voice ->
                    val selected = preferences.ttsVoice.equals(voice.id, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                customVoiceId = voice.id
                                onUpdatePreferences { it.copy(ttsVoice = voice.id) }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = voice.displayName,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (voice.description.isNotBlank()) {
                                    Text(
                                        text = voice.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // Narration style presets
            Text("Phong cách kể chuyện", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TtsStylePreset.DEFAULTS.forEach { preset ->
                    FilterChip(
                        selected = preferences.ttsStyle == preset.prompt,
                        onClick = { onUpdatePreferences { it.copy(ttsStyle = preset.prompt) } },
                        label = { Text(preset.label) }
                    )
                }
            }
            OutlinedTextField(
                value = preferences.ttsStyle,
                onValueChange = { text -> onUpdatePreferences { it.copy(ttsStyle = text) } },
                label = { Text("Mô tả giọng đọc tùy chỉnh (tùy chọn)") },
                placeholder = { Text("vd: warm, calm audiobook narrator") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Đang dùng giọng đọc TTS có sẵn trên máy (hoạt động offline, không tốn API Key). Chuyển sang Gemini 3.8 Flash TTS bên trên nếu muốn giọng kể truyện tự nhiên hơn.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

@Composable
internal fun BrightnessDimmerSheet(
    preferences: ReadingPreferences,
    onUpdatePreferences: ((ReadingPreferences) -> ReadingPreferences) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Độ sáng & Lớp tối Dimmer", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (preferences.brightnessOverride < 0f) {
                    "Độ sáng màn hình: Mặc định hệ thống"
                } else {
                    "Độ sáng màn hình: ${(preferences.brightnessOverride * 100).toInt()}%"
                },
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = { onUpdatePreferences { it.copy(brightnessOverride = -1f) } }) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Hệ thống")
            }
        }
        Slider(
            value = if (preferences.brightnessOverride < 0f) 0.5f else preferences.brightnessOverride,
            onValueChange = { v -> onUpdatePreferences { it.copy(brightnessOverride = v.coerceIn(0.02f, 1f)) } },
            valueRange = 0.02f..1f
        )

        Spacer(Modifier.height(4.dp))

        Text(
            text = "Lớp tối Dimmer đọc đêm: ${(preferences.dimmerAlpha * 100).toInt()}%",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = "Phủ lớp làm dịu sáng tối đa 60% giúp đọc ban đêm trên Z Fold 7 không chói mắt.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = preferences.dimmerAlpha,
            onValueChange = { v -> onUpdatePreferences { it.copy(dimmerAlpha = v.coerceIn(0f, 0.60f)) } },
            valueRange = 0f..0.60f
        )
    }
}
