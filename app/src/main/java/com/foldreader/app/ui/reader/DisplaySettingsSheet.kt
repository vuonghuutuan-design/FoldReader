package com.foldreader.app.ui.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FormatAlignJustify
import androidx.compose.material.icons.filled.ScreenLockLandscape
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.foldreader.app.domain.model.PdfFitMode
import com.foldreader.app.domain.model.ReaderFontFamily
import com.foldreader.app.domain.model.ReaderTheme
import com.foldreader.app.domain.model.ReadingMode
import com.foldreader.app.domain.model.ReadingPreferences
import com.foldreader.app.domain.model.ScreenOrientationLock
import com.foldreader.app.domain.model.TextAlignMode
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DisplaySettingsSheet(
    preferences: ReadingPreferences,
    isReflowable: Boolean,
    onUpdate: ((ReadingPreferences) -> ReadingPreferences) -> Unit,
    onOpenBrightnessDimmer: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Orientation lock
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Khóa xoay màn hình", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScreenOrientationLock.entries.forEach { lock ->
                    val selected = preferences.orientationLock == lock
                    val icon = when (lock) {
                        ScreenOrientationLock.AUTO -> Icons.Default.ScreenRotation
                        ScreenOrientationLock.PORTRAIT -> Icons.Default.ScreenLockPortrait
                        ScreenOrientationLock.LANDSCAPE -> Icons.Default.ScreenLockLandscape
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onUpdate { it.copy(orientationLock = lock) } }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = lock.label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 2. 7 Theme swatches
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Chế độ màu nền (${ReaderTheme.entries.size} giao diện)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(ReaderTheme.entries) { theme ->
                    val selected = preferences.theme == theme
                    val bg = Color(android.graphics.Color.parseColor(theme.backgroundHex))
                    val fg = Color(android.graphics.Color.parseColor(theme.textHex))
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(76.dp)
                            .clickable { onUpdate { it.copy(theme = theme) } }
                    ) {
                        Box(modifier = Modifier.size(width = 72.dp, height = 46.dp)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = bg,
                                border = BorderStroke(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier.matchParentSize()
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Aa",
                                        color = fg,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                            }
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = theme.label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            lineHeight = MaterialTheme.typography.labelSmall.fontSize * 1.15f,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 3. Reading mode (only for reflowable)
        if (isReflowable) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Chế độ đọc", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ReadingMode.entries.forEach { mode ->
                        val selected = preferences.readingMode == mode
                        val icon = if (mode == ReadingMode.VERTICAL_SCROLL) Icons.Default.ViewAgenda
                        else Icons.AutoMirrored.Filled.MenuBook
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onUpdate { it.copy(readingMode = mode) } }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(icon, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(mode.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider()

        // 4. Toggles
        SettingSwitchRow(
            title = "Hiệu ứng lật trang 3D",
            subtitle = "Mô phỏng độ cong và bóng đổ lật giấy vật lý khi vuốt hoặc bấm lật trang.",
            checked = preferences.pageFlipAnimationEnabled,
            onCheckedChange = { v -> onUpdate { it.copy(pageFlipAnimationEnabled = v) } }
        )

        SettingSwitchRow(
            title = "Gập nhẹ bản lề để lật trang",
            subtitle = "Gập nhẹ Z Fold rồi mở phẳng lại (< 1,3 giây) để lật sang trang kế tiếp không cần chạm màn hình.",
            checked = preferences.hingeFlexTurnEnabled,
            onCheckedChange = { v -> onUpdate { it.copy(hingeFlexTurnEnabled = v) } }
        )

        SettingSwitchRow(
            title = "Âm thanh lật giấy",
            subtitle = "Tiếng sột soạt nhẹ khi lật trang (tự im khi âm lượng Media = 0 hoặc TTS đang đọc).",
            checked = preferences.pageTurnSoundEnabled,
            onCheckedChange = { v -> onUpdate { it.copy(pageTurnSoundEnabled = v) } }
        )

        SettingSwitchRow(
            title = "Thước dẫn dòng (Reading Ruler)",
            subtitle = "Hiện dải sáng mờ kéo lên xuống để tập trung, không đọc nhầm dòng.",
            checked = preferences.readingRulerEnabled,
            onCheckedChange = { v -> onUpdate { it.copy(readingRulerEnabled = v) } }
        )

        SettingSwitchRow(
            title = "Đọc 2 cột khi mở rộng (≥ 600dp)",
            subtitle = "Tự động chia 2 trang song song kiểu sách mở trên màn trong 8.0\".",
            checked = preferences.forceDualPageOnInner,
            onCheckedChange = { v -> onUpdate { it.copy(forceDualPageOnInner = v) } }
        )

        if (isReflowable) {
            SettingSwitchRow(
                title = "Tự nối dòng bị ngắt giữa câu",
                subtitle = "Ghép liền các câu xuống dòng cứng trong truyện PRC / MOBI / AZW3 cũ.",
                checked = preferences.autoJoinBrokenLines,
                onCheckedChange = { v -> onUpdate { it.copy(autoJoinBrokenLines = v) } }
            )
        }

        SettingSwitchRow(
            title = "Toàn màn hình (Immersive)",
            subtitle = "Ẩn thanh trạng thái & điều hướng khi đọc (vuốt cạnh để hiện tạm).",
            checked = preferences.immersiveMode,
            onCheckedChange = { v -> onUpdate { it.copy(immersiveMode = v) } }
        )

        HorizontalDivider()

        if (isReflowable) {
            // Alignment
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Căn lề", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextAlignMode.entries.forEach { mode ->
                        FilterChip(
                            selected = preferences.textAlignMode == mode,
                            onClick = { onUpdate { it.copy(textAlignMode = mode) } },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (mode == TextAlignMode.LEFT) Icons.AutoMirrored.Filled.FormatAlignLeft
                                    else Icons.Default.FormatAlignJustify,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }

            SettingSliderRow(
                label = "Cỡ chữ: ${preferences.fontSizeSp} sp",
                value = preferences.fontSizeSp.toFloat(),
                range = 13f..30f,
                onValueChange = { v -> onUpdate { it.copy(fontSizeSp = v.roundToInt()) } }
            )
            SettingSliderRow(
                label = "Giãn cách dòng: ${"%.2f".format(preferences.lineHeight)}x",
                value = preferences.lineHeight,
                range = 1.2f..2.1f,
                onValueChange = { v -> onUpdate { it.copy(lineHeight = v) } }
            )
            SettingSliderRow(
                label = "Lề ngang: ${preferences.marginHorizontalDp} dp",
                value = preferences.marginHorizontalDp.toFloat(),
                range = 4f..48f,
                onValueChange = { v -> onUpdate { it.copy(marginHorizontalDp = v.roundToInt()) } }
            )
            SettingSliderRow(
                label = "Lề dọc (trên/dưới): ${preferences.marginVerticalDp} dp",
                value = preferences.marginVerticalDp.toFloat(),
                range = 4f..48f,
                onValueChange = { v -> onUpdate { it.copy(marginVerticalDp = v.roundToInt()) } }
            )
            SettingSliderRow(
                label = "Khoảng cách đoạn: ${preferences.paragraphSpacingDp} dp",
                value = preferences.paragraphSpacingDp.toFloat(),
                range = 2f..28f,
                onValueChange = { v -> onUpdate { it.copy(paragraphSpacingDp = v.roundToInt()) } }
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Phông chữ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReaderFontFamily.entries.forEach { font ->
                        FilterChip(
                            selected = preferences.fontFamily == font,
                            onClick = { onUpdate { it.copy(fontFamily = font) } },
                            label = { Text(font.label) }
                        )
                    }
                }
            }
        } else {
            Text("Chế độ hiển thị PDF", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PdfFitMode.entries.forEach { mode ->
                    FilterChip(
                        selected = preferences.pdfFitMode == mode,
                        onClick = { onUpdate { it.copy(pdfFitMode = mode) } },
                        label = { Text(mode.label) }
                    )
                }
            }
            SettingSwitchRow(
                title = "Tự cắt lề trắng (Auto-crop)",
                subtitle = "Phóng to vùng chữ PDF tối đa trên màn hình gập.",
                checked = preferences.autoCropPdfMargins,
                onCheckedChange = { enabled -> onUpdate { it.copy(autoCropPdfMargins = enabled) } }
            )
        }

        HorizontalDivider()

        SettingSwitchRow(
            title = "Dùng nút Âm lượng để lật trang / cuộn",
            subtitle = "Giảm âm lượng để đi tới, Tăng âm lượng để lùi lại. Tự nhả khi TTS đang phát.",
            checked = preferences.volumeKeysTurnPage,
            onCheckedChange = { v -> onUpdate { it.copy(volumeKeysTurnPage = v) } }
        )

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenBrightnessDimmer)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.WbSunny, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    val bText = if (preferences.brightnessOverride < 0f) "Mặc định hệ thống"
                    else "${(preferences.brightnessOverride * 100).toInt()}%"
                    Text("Độ sáng màn hình: $bText", fontWeight = FontWeight.Medium)
                    Text(
                        "Lớp tối Dimmer: ${(preferences.dimmerAlpha * 100).toInt()}% (chạm để chỉnh tới 60%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        SettingSwitchRow(
            title = "Mở thẳng sách đang đọc dở",
            subtitle = "Khởi động app vào thẳng sách đang đọc (vẫn bấm Back về Thư viện).",
            checked = preferences.autoOpenLastBook,
            onCheckedChange = { v -> onUpdate { it.copy(autoOpenLastBook = v) } }
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Tự đóng ứng dụng khi ở nền (không phát TTS)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val presets = listOf(0 to "Tắt", 5 to "5 phút", 10 to "10 phút", 30 to "30 phút")
                presets.forEach { (mins, label) ->
                    FilterChip(
                        selected = preferences.autoCloseBackgroundMinutes == mins,
                        onClick = { onUpdate { it.copy(autoCloseBackgroundMinutes = mins) } },
                        label = { Text(label) }
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}
