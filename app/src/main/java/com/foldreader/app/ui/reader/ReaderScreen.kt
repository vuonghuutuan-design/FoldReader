package com.foldreader.app.ui.reader

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Toc
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.foldreader.app.domain.model.BookContent
import com.foldreader.app.domain.model.Bookmark
import com.foldreader.app.domain.model.FoldState
import com.foldreader.app.domain.model.Highlight
import com.foldreader.app.domain.model.HighlightColor
import com.foldreader.app.domain.model.ReadingPreferences
import com.foldreader.app.domain.model.SearchResult
import com.foldreader.app.domain.model.TextReplacement
import com.foldreader.app.domain.model.TocItem
import com.foldreader.app.domain.model.TranslationDisplayMode
import com.foldreader.app.domain.model.TtsSleepTimer
import com.foldreader.app.foldable.BookSpineGeometry
import com.foldreader.app.foldable.ObserveHingeFlexTurn
import com.foldreader.app.tts.GeminiApiKeyPool
import com.foldreader.app.tts.StoryTtsPlayer
import com.foldreader.app.tts.VolumeKeyBridge
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    foldState: FoldState,
    preferences: ReadingPreferences,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showTocSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showTtsSettingsSheet by remember { mutableStateOf(false) }
    var showTranslationSheet by remember { mutableStateOf(false) }
    var showBrightnessSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSleepMenu by remember { mutableStateOf(false) }
    var pendingNewNoteSelection by remember { mutableStateOf<TextSelection?>(null) }
    var showManualPageNoteDialog by remember { mutableStateOf(false) }

    var chapterPage1Based by remember { mutableIntStateOf(1) }
    var chapterTotalPages by remember { mutableIntStateOf(1) }
    var currentPageExcerpt by remember { mutableStateOf("") }
    var externalPageNavSeq by remember { mutableIntStateOf(0) }
    var externalPageNavDir by remember { mutableIntStateOf(1) }
    val triggerPageTurn: (Int) -> Unit = { dir ->
        externalPageNavDir = if (dir < 0) -1 else 1
        externalPageNavSeq += 1
    }
    val hasGeminiKey = remember(preferences.geminiApiKeys) {
        GeminiApiKeyPool.orderedKeys(preferences.geminiApiKeys).isNotEmpty()
    }
    var pendingAutoContinueTts by remember { mutableStateOf(false) }
    var latestUnitIndex by remember { mutableIntStateOf(0) }
    var latestTotalUnits by remember { mutableIntStateOf(1) }

    LaunchedEffect(state.currentUnitIndex, state.book?.totalUnits) {
        latestUnitIndex = state.currentUnitIndex
        latestTotalUnits = (state.book?.totalUnits ?: 1).coerceAtLeast(1)
        if (state.content is BookContent.Pdf) {
            currentPageExcerpt = ""
        }
    }

    val ttsPlayer = remember(context) {
        StoryTtsPlayer(
            context = context.applicationContext,
            onChapterFinished = {
                val nextChapter = latestUnitIndex + 1
                if (nextChapter < latestTotalUnits) {
                    pendingAutoContinueTts = true
                    viewModel.jumpToUnit(nextChapter, 0f)
                }
            }
        )
    }
    val ttsState by ttsPlayer.state.collectAsStateWithLifecycle()

    LaunchedEffect(preferences) {
        ttsPlayer.updatePreferences(preferences)
    }

    LaunchedEffect(ttsState.isPlaying, ttsState.isLoading) {
        VolumeKeyBridge.isTtsSpeaking = ttsState.isPlaying || ttsState.isLoading
    }

    DisposableEffect(ttsPlayer) {
        onDispose {
            VolumeKeyBridge.isTtsSpeaking = false
            ttsPlayer.release()
        }
    }

    val view = LocalView.current
    val anySheetOpen = showTocSheet || showSettingsSheet || showSearchSheet ||
        showTtsSettingsSheet || showTranslationSheet || showBrightnessSheet ||
        state.quickTranslationPopup != null
    val shouldHideSystemBars = preferences.immersiveMode &&
        !state.showChrome &&
        !foldState.isTableTopFlex &&
        !anySheetOpen

    ObserveHingeFlexTurn(
        enabled = preferences.hingeFlexTurnEnabled &&
            state.content != null &&
            !foldState.isTableTopFlex &&
            !anySheetOpen,
        onHingeFlexTurn = { triggerPageTurn(1) }
    )

    // True immersive full screen: hide system status/navigation bars while reading
    LaunchedEffect(shouldHideSystemBars, view) {
        val window = view.context.findActivity()?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (shouldHideSystemBars) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(view) {
        onDispose {
            val window = view.context.findActivity()?.window ?: return@onDispose
            WindowCompat.getInsetsController(window, view)
                .show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var segmentStartMs = SystemClock.elapsedRealtime()
            try {
                while (true) {
                    delay(15_000L)
                    val now = SystemClock.elapsedRealtime()
                    val delta = now - segmentStartMs
                    if (delta >= 1_000L) {
                        viewModel.recordReadingTime(delta)
                        segmentStartMs = now
                    }
                }
            } finally {
                val delta = SystemClock.elapsedRealtime() - segmentStartMs
                if (delta >= 1_000L) {
                    viewModel.recordReadingTime(delta)
                }
            }
        }
    }

    val contentInsets = if (preferences.immersiveMode && !foldState.isTableTopFlex) {
        WindowInsets.displayCutout.only(WindowInsetsSides.Top)
    } else {
        WindowInsets.displayCutout.union(WindowInsets.statusBars).union(WindowInsets.navigationBars)
    }
    val topOverlayInsets = WindowInsets.displayCutout.union(WindowInsets.statusBars)
        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    val bottomOverlayInsets = WindowInsets.navigationBars
        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when {
            state.isLoading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }

            state.error != null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = state.error.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(12.dp))
                    FilterChip(
                        selected = false,
                        onClick = onBack,
                        label = { Text("Quay lại thư viện") }
                    )
                }
            }

            state.content != null -> {
                val content = state.content!!
                val chapterHighlights = remember(state.highlights, state.currentUnitIndex) {
                    state.highlights.filter { it.unitIndex == state.currentUnitIndex }
                }
                val totalUnits = (state.book?.totalUnits ?: 1).coerceAtLeast(1)
                val currentUnitLabel = when (content) {
                    is BookContent.Pdf -> "Trang ${state.currentUnitIndex + 1}/$totalUnits"
                    is BookContent.Reflowable -> content.chapters.getOrNull(state.currentUnitIndex)?.title
                        ?: "Chương ${state.currentUnitIndex + 1}"
                }

                if (foldState.isTableTopFlex) {
                    val density = LocalDensity.current
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(contentInsets)
                    ) {
                        val splitMetrics = BookSpineGeometry.computeTabletopSplit(constraints.maxHeight, foldState)
                        val topHeightDp = with(density) { splitMetrics.topHeightPx.toDp() }
                        val creaseGapDp = with(density) { splitMetrics.creaseGapPx.toDp() }

                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(topHeightDp)
                            ) {
                                ReaderContentSurface(
                                    content = content,
                                    currentUnitIndex = state.currentUnitIndex,
                                    progressInUnit = state.progressInUnit,
                                    jumpSeq = state.jumpSeq,
                                    chapterHighlights = chapterHighlights,
                                    textReplacements = state.textReplacements,
                                    foldState = foldState,
                                    preferences = preferences,
                                    viewModel = viewModel,
                                    forceSinglePage = false,
                                    externalPageNavSeq = externalPageNavSeq,
                                    externalPageNavDir = externalPageNavDir,
                                    onChapterTextChunksReady = { chIdx, chunks ->
                                        if (chIdx == latestUnitIndex) {
                                            val auto = pendingAutoContinueTts
                                            pendingAutoContinueTts = false
                                            ttsPlayer.setChapterChunks(chunks, startIndex = 0, autoContinue = auto)
                                        }
                                    },
                                    onPageStatusChanged = { p, total ->
                                        chapterPage1Based = p
                                        chapterTotalPages = total
                                    },
                                    onCurrentPageExcerptChanged = { currentPageExcerpt = it },
                                    chapterTranslations = state.chapterTranslations,
                                    isTranslating = state.isTranslating,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (preferences.readingRulerEnabled) {
                                    ReadingRulerOverlay()
                                }
                                if (preferences.dimmerAlpha > 0.01f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = preferences.dimmerAlpha.coerceIn(0f, 0.60f)))
                                    )
                                }
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(creaseGapDp)
                            ) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            FlexModeControlPanel(
                                content = content,
                                unitLabel = currentUnitLabel,
                                chapterPage1Based = chapterPage1Based,
                                chapterTotalPages = chapterTotalPages,
                                totalUnits = totalUnits,
                                toc = content.tocItems(),
                                bookmarks = state.bookmarks,
                                highlights = state.highlights,
                                currentUnitIndex = state.currentUnitIndex,
                                preferences = preferences,
                                isTtsPlaying = ttsState.isPlaying,
                                isTtsLoading = ttsState.isLoading,
                                hasGeminiKey = hasGeminiKey,
                                notebookQuote = state.notebookQuote,
                                pageExcerpt = currentPageExcerpt,
                                aiMessages = state.aiMessages,
                                isAiLoading = state.isAiLoading,
                                onTurnPage = triggerPageTurn,
                                onToggleTts = {
                                    if (content is BookContent.Pdf) {
                                        ttsPlayer.showBar()
                                        showTtsSettingsSheet = true
                                    } else {
                                        ttsPlayer.togglePlayPause(preferences)
                                    }
                                },
                                onQuickSaveNote = { note ->
                                    viewModel.saveQuickNotebookEntry(currentUnitLabel, note, HighlightColor.YELLOW)
                                },
                                onAskAi = viewModel::askAi,
                                onSaveAiToNote = viewModel::saveAiAnswerToNotebook,
                                onClearAiChat = viewModel::clearAiConversation,
                                onOpenTtsKeySettings = { showTtsSettingsSheet = true },
                                onOpenSearch = { showSearchSheet = true },
                                onJumpTo = { idx, prog -> viewModel.jumpToUnit(idx, prog) },
                                onDeleteBookmark = viewModel::deleteBookmark,
                                onEditHighlight = viewModel::openHighlightEditor,
                                onDeleteHighlight = viewModel::deleteHighlight,
                                onUpdatePreferences = viewModel::updatePreferences,
                                onAddBookmark = viewModel::addCurrentBookmark,
                                onAddPageNote = { showManualPageNoteDialog = true },
                                onBack = onBack,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                    }
                } else {
                    val isSplitParallel = foldState.supportsDualPageSpread && state.splitModeEnabled
                    if (isSplitParallel) {
                        val density = LocalDensity.current
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(contentInsets)
                        ) {
                            val spreadMetrics = BookSpineGeometry.computeHorizontalSpread(
                                totalWidthPx = constraints.maxWidth,
                                marginXPx = 0,
                                minCenterGapPx = with(density) { 12.dp.roundToPx() },
                                extraSeparatingPx = with(density) { 8.dp.roundToPx() },
                                foldState = foldState,
                                enableDualPages = true
                            )
                            val leftPaneWidthDp = with(density) { spreadMetrics.leftPageWidthPx.toDp() }
                            val spineWidthDp = with(density) { spreadMetrics.spineGapPx.toDp() }

                            Row(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .width(leftPaneWidthDp)
                                        .fillMaxHeight()
                                ) {
                                    ReaderContentSurface(
                                        content = content,
                                        currentUnitIndex = state.currentUnitIndex,
                                        progressInUnit = state.progressInUnit,
                                        jumpSeq = state.jumpSeq,
                                        chapterHighlights = chapterHighlights,
                                        textReplacements = state.textReplacements,
                                        foldState = foldState,
                                        preferences = preferences,
                                        viewModel = viewModel,
                                        forceSinglePage = true,
                                        externalPageNavSeq = externalPageNavSeq,
                                        externalPageNavDir = externalPageNavDir,
                                        onChapterTextChunksReady = { chIdx, chunks ->
                                            if (chIdx == latestUnitIndex) {
                                                val auto = pendingAutoContinueTts
                                                pendingAutoContinueTts = false
                                                ttsPlayer.setChapterChunks(chunks, startIndex = 0, autoContinue = auto)
                                            }
                                        },
                                        onPageStatusChanged = { p, total ->
                                            chapterPage1Based = p
                                            chapterTotalPages = total
                                        },
                                        onCurrentPageExcerptChanged = { currentPageExcerpt = it },
                                        chapterTranslations = state.chapterTranslations,
                                        isTranslating = state.isTranslating,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (preferences.readingRulerEnabled) {
                                        ReadingRulerOverlay()
                                    }
                                    if (preferences.dimmerAlpha > 0.01f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = preferences.dimmerAlpha.coerceIn(0f, 0.60f)))
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .width(spineWidthDp)
                                        .fillMaxHeight()
                                        .background(
                                            Color(android.graphics.Color.parseColor(preferences.theme.gutterHex))
                                                .copy(alpha = 0.7f)
                                        )
                                ) {
                                    VerticalDivider(
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .fillMaxHeight(),
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                }

                                SplitWorkspacePane(
                                    activeTab = state.activeWorkspaceTab,
                                    unitLabel = currentUnitLabel,
                                    highlights = state.highlights,
                                    currentUnitIndex = state.currentUnitIndex,
                                    notebookQuote = state.notebookQuote,
                                    pageExcerpt = currentPageExcerpt,
                                    hasGeminiKey = hasGeminiKey,
                                    aiMessages = state.aiMessages,
                                    isAiLoading = state.isAiLoading,
                                    onSelectTab = viewModel::selectWorkspaceTab,
                                    onClearQuote = viewModel::clearNotebookQuote,
                                    onSaveNote = viewModel::saveQuickNotebookEntry,
                                    onSelectHighlight = { viewModel.jumpToUnit(it.unitIndex, it.progressInUnit) },
                                    onEditHighlight = viewModel::openHighlightEditor,
                                    onDeleteHighlight = viewModel::deleteHighlight,
                                    onAskAi = viewModel::askAi,
                                    onSaveAiToNote = viewModel::saveAiAnswerToNotebook,
                                    onClearAiChat = viewModel::clearAiConversation,
                                    onOpenTtsKeySettings = { showTtsSettingsSheet = true },
                                    onCloseSplit = viewModel::toggleSplitMode,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    } else {
                        ReaderContentSurface(
                            content = content,
                            currentUnitIndex = state.currentUnitIndex,
                            progressInUnit = state.progressInUnit,
                            jumpSeq = state.jumpSeq,
                            chapterHighlights = chapterHighlights,
                            textReplacements = state.textReplacements,
                            foldState = foldState,
                            preferences = preferences,
                            viewModel = viewModel,
                            forceSinglePage = false,
                            externalPageNavSeq = externalPageNavSeq,
                            externalPageNavDir = externalPageNavDir,
                            onChapterTextChunksReady = { chIdx, chunks ->
                                if (chIdx == latestUnitIndex) {
                                    val auto = pendingAutoContinueTts
                                    pendingAutoContinueTts = false
                                    ttsPlayer.setChapterChunks(chunks, startIndex = 0, autoContinue = auto)
                                }
                            },
                            onPageStatusChanged = { p, total ->
                                chapterPage1Based = p
                                chapterTotalPages = total
                            },
                            onCurrentPageExcerptChanged = { currentPageExcerpt = it },
                            chapterTranslations = state.chapterTranslations,
                            isTranslating = state.isTranslating,
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(contentInsets)
                        )

                        if (preferences.readingRulerEnabled) {
                            ReadingRulerOverlay()
                        }

                        if (preferences.dimmerAlpha > 0.01f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = preferences.dimmerAlpha.coerceIn(0f, 0.60f)))
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = state.isTranslating || state.translationStatusMessage != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .windowInsetsPadding(topOverlayInsets)
                            .padding(
                                top = if (state.showChrome) 70.dp else 10.dp,
                                start = 16.dp,
                                end = 16.dp
                            )
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.96f),
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (state.isTranslating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Translate,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                Text(
                                    text = state.translationStatusMessage
                                        ?: "Đang dịch sang tiếng Việt (${preferences.translationEngine.shortLabel})…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (!state.isTranslating) {
                                    TextButton(
                                        onClick = {
                                            viewModel.clearTranslationStatus()
                                            showTranslationSheet = true
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Text("Cài đặt", style = MaterialTheme.typography.labelMedium)
                                    }
                                    IconButton(
                                        onClick = viewModel::clearTranslationStatus,
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Đóng thông báo dịch",
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = state.showChrome,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.TopCenter)
                    ) {
                        val subtitleLabel = when (content) {
                            is BookContent.Pdf -> "Trang ${state.currentUnitIndex + 1} / ${(state.book?.totalUnits ?: 1).coerceAtLeast(1)}"
                            is BookContent.Reflowable -> content.chapters.getOrNull(state.currentUnitIndex)?.title
                                ?: "Chương ${state.currentUnitIndex + 1}"
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                            shadowElevation = 4.dp
                        ) {
                            TopAppBar(
                                modifier = Modifier.windowInsetsPadding(topOverlayInsets),
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = Color.Transparent
                                ),
                                navigationIcon = {
                                    IconButton(onClick = onBack) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                                    }
                                },
                                title = {
                                    Column {
                                        Text(
                                            text = state.book?.title.orEmpty(),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = subtitleLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                actions = {
                                    IconButton(onClick = { showSearchSheet = true }) {
                                        Icon(Icons.Default.Search, contentDescription = "Tìm trong sách")
                                    }
                                    IconButton(onClick = { showTranslationSheet = true }) {
                                        Icon(
                                            imageVector = Icons.Default.Translate,
                                            contentDescription = "Dịch sang tiếng Việt",
                                            tint = if (preferences.translationDisplayMode != TranslationDisplayMode.OFF) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                    IconButton(onClick = {
                                        if (content is BookContent.Pdf) {
                                            ttsPlayer.showBar()
                                            showTtsSettingsSheet = true
                                        } else {
                                            if (ttsState.isBarVisible) {
                                                ttsPlayer.hideBar()
                                            } else {
                                                ttsPlayer.showBar()
                                                ttsPlayer.togglePlayPause(preferences)
                                            }
                                        }
                                    }) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = "Đọc truyện Gemini TTS",
                                            tint = if (ttsState.isPlaying || ttsState.isBarVisible) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                    IconButton(onClick = viewModel::addCurrentBookmark) {
                                        Icon(Icons.Default.BookmarkAdd, contentDescription = "Đánh dấu trang")
                                    }
                                    if (foldState.supportsDualPageSpread) {
                                        IconButton(onClick = viewModel::toggleSplitMode) {
                                            Icon(
                                                imageVector = Icons.Default.VerticalSplit,
                                                contentDescription = if (state.splitModeEnabled) "Thoát Đọc - Ghi song song" else "Đọc - Ghi song song",
                                                tint = if (state.splitModeEnabled) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                        }
                                        if (!state.splitModeEnabled) {
                                            val isDual = preferences.forceDualPageOnInner
                                            IconButton(onClick = {
                                                viewModel.updatePreferences { it.copy(forceDualPageOnInner = !isDual) }
                                            }) {
                                                Icon(
                                                    imageVector = if (isDual) Icons.Outlined.Description else Icons.AutoMirrored.Filled.MenuBook,
                                                    contentDescription = if (isDual) "Chuyển sang 1 trang" else "Chuyển sang 2 trang"
                                                )
                                            }
                                        }
                                    }
                                    IconButton(onClick = { showTocSheet = true }) {
                                        Icon(Icons.AutoMirrored.Filled.Toc, contentDescription = "Mục lục & ghi chú")
                                    }
                                    IconButton(onClick = { showSettingsSheet = true }) {
                                        Icon(Icons.Default.Settings, contentDescription = "Cài đặt hiển thị")
                                    }
                                    Box {
                                        IconButton(onClick = { showOverflowMenu = true }) {
                                            Icon(Icons.Default.MoreVert, contentDescription = "Thêm tùy chọn")
                                        }
                                        DropdownMenu(
                                            expanded = showOverflowMenu,
                                            onDismissRequest = { showOverflowMenu = false }
                                        ) {
                                            if (content is BookContent.Pdf) {
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Default.EditNote, contentDescription = null) },
                                                    text = { Text("Ghi chú trang") },
                                                    onClick = {
                                                        showOverflowMenu = false
                                                        showManualPageNoteDialog = true
                                                    }
                                                )
                                            }
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null) },
                                                text = { Text("Dịch sang tiếng Việt (Google API)") },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    showTranslationSheet = true
                                                }
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                                                text = { Text("Cài đặt Gemini TTS & API Key") },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    showTtsSettingsSheet = true
                                                }
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Default.WbSunny, contentDescription = null) },
                                                text = { Text("Độ sáng & Dimmer") },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    showBrightnessSheet = true
                                                }
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = (state.showChrome || ttsState.isBarVisible) && state.activeSelection == null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        val totalUnits = (state.book?.totalUnits ?: 1).coerceAtLeast(1)
                        val overallPct = ((((state.currentUnitIndex + state.progressInUnit) / totalUnits.toFloat()) * 100f)
                            .coerceIn(0f, 100f))
                        val unitTitle = when (content) {
                            is BookContent.Pdf -> "Trang ${state.currentUnitIndex + 1}"
                            is BookContent.Reflowable -> content.chapters.getOrNull(state.currentUnitIndex)?.title
                                ?: "Chương ${state.currentUnitIndex + 1}"
                        }
                        val speedLabel = "%.2f".format(preferences.ttsSpeed).trimEnd('0').trimEnd('.')

                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                            shadowElevation = 8.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .windowInsetsPadding(bottomOverlayInsets)
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                // TTS Player Bar Row (matches screenshot 3)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                if (content is BookContent.Pdf) {
                                                    showTtsSettingsSheet = true
                                                } else {
                                                    ttsPlayer.togglePlayPause(preferences)
                                                }
                                            },
                                            modifier = Modifier.size(38.dp)
                                        ) {
                                            when {
                                                ttsState.isLoading -> CircularProgressIndicator(
                                                    modifier = Modifier.size(20.dp),
                                                    strokeWidth = 2.dp
                                                )
                                                ttsState.isPlaying -> Icon(
                                                    Icons.Default.Pause,
                                                    contentDescription = "Tạm dừng đọc"
                                                )
                                                else -> Icon(
                                                    Icons.Default.PlayArrow,
                                                    contentDescription = "Đọc to"
                                                )
                                            }
                                        }

                                        Box {
                                            IconButton(
                                                onClick = { showSleepMenu = true },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Timer,
                                                    contentDescription = "Hẹn giờ ngủ",
                                                    tint = if (ttsState.sleepTimer != TtsSleepTimer.OFF) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = showSleepMenu,
                                                onDismissRequest = { showSleepMenu = false }
                                            ) {
                                                TtsSleepTimer.entries.forEach { timer ->
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                if (ttsState.sleepTimer == timer && timer != TtsSleepTimer.OFF) {
                                                                    "✓ ${timer.label}"
                                                                } else timer.label
                                                            )
                                                        },
                                                        onClick = {
                                                            ttsPlayer.setSleepTimer(timer)
                                                            showSleepMenu = false
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        if (ttsState.remainingSleepSeconds > 0) {
                                            val m = ttsState.remainingSleepSeconds / 60
                                            val s = ttsState.remainingSleepSeconds % 60
                                            Text(
                                                text = "%d:%02d".format(m, s),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }

                                        IconButton(
                                            onClick = { showBrightnessSheet = true },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.WbSunny,
                                                contentDescription = "Độ sáng & Dimmer",
                                                tint = if (preferences.dimmerAlpha > 0.01f || preferences.brightnessOverride >= 0f) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = { showTtsSettingsSheet = true },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Settings,
                                                contentDescription = "Cài đặt TTS",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                        modifier = Modifier.clickable { showTtsSettingsSheet = true }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Headphones,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "${preferences.ttsEngine.shortLabel} · ${speedLabel}x",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }

                                ttsState.statusMessage?.let { msg ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = msg,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = ttsPlayer::clearStatusMessage,
                                                modifier = Modifier.size(22.dp)
                                            ) {
                                                Icon(Icons.Default.Close, contentDescription = "Đóng", modifier = Modifier.size(14.dp))
                                            }
                                        }
                                    }
                                }

                                if (state.showChrome) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = unitTitle,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "${state.currentUnitIndex + 1} / $totalUnits",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    if (totalUnits > 1) {
                                        Slider(
                                            value = state.currentUnitIndex.toFloat(),
                                            onValueChange = { value ->
                                                viewModel.jumpToUnit(value.roundToInt(), 0f)
                                            },
                                            valueRange = 0f..(totalUnits - 1).toFloat(),
                                            modifier = Modifier.height(28.dp)
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(
                                            enabled = state.currentUnitIndex > 0,
                                            onClick = { viewModel.jumpToUnit(state.currentUnitIndex - 1, 0f) }
                                        ) {
                                            Text("← Trước")
                                        }
                                        val centerMeta = if (content is BookContent.Reflowable) {
                                            "Trang $chapterPage1Based/$chapterTotalPages · ${"%.1f".format(overallPct)}%"
                                        } else {
                                            "Trang ${state.currentUnitIndex + 1}/$totalUnits · ${"%.1f".format(overallPct)}%"
                                        }
                                        Text(
                                            text = centerMeta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(
                                            enabled = state.currentUnitIndex + 1 < totalUnits,
                                            onClick = { viewModel.jumpToUnit(state.currentUnitIndex + 1, 0f) }
                                        ) {
                                            Text("Sau →")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Touch-first floating highlight/note bar (works reliably without S Pen on Z Fold 7)
                state.activeSelection?.let { selection ->
                    val canSplitWorkspace = foldState.supportsDualPageSpread && !foldState.isTableTopFlex
                    TouchHighlightBar(
                        onPickColor = { color -> viewModel.saveQuickHighlight(color) },
                        onAddNote = { pendingNewNoteSelection = selection },
                        onQuickTranslate = { viewModel.quickTranslateSelection(selection) },
                        onSendToNotebook = if (canSplitWorkspace) {
                            { viewModel.sendSelectionToNotebook(selection) }
                        } else null,
                        onAskAi = if (canSplitWorkspace) {
                            {
                                viewModel.sendSelectionToAi(
                                    selection = selection,
                                    prompt = "Giải thích ngắn gọn đoạn trích này.",
                                    pageExcerpt = currentPageExcerpt
                                )
                            }
                        } else null,
                        onDismiss = viewModel::clearSelection,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(bottomOverlayInsets)
                            .padding(bottom = 20.dp, start = 16.dp, end = 16.dp)
                    )
                }
            }
        }
    }

    if (showTocSheet && state.content != null) {
        ModalBottomSheet(onDismissRequest = { showTocSheet = false }) {
            TocBookmarksHighlightsSheet(
                toc = state.content!!.tocItems(),
                bookmarks = state.bookmarks,
                highlights = state.highlights,
                currentUnitIndex = state.currentUnitIndex,
                onSelectToc = { item ->
                    viewModel.jumpToUnit(item.unitIndex, 0f)
                    showTocSheet = false
                    viewModel.setChromeVisible(false)
                },
                onSelectBookmark = { bm ->
                    viewModel.jumpToUnit(bm.unitIndex, bm.progressInUnit)
                    showTocSheet = false
                    viewModel.setChromeVisible(false)
                },
                onDeleteBookmark = viewModel::deleteBookmark,
                onSelectHighlight = { hl ->
                    viewModel.jumpToUnit(hl.unitIndex, hl.progressInUnit)
                    showTocSheet = false
                    viewModel.setChromeVisible(false)
                },
                onEditHighlight = viewModel::openHighlightEditor,
                onDeleteHighlight = viewModel::deleteHighlight
            )
        }
    }

    if (showSearchSheet && state.content != null) {
        ModalBottomSheet(onDismissRequest = { showSearchSheet = false }) {
            SearchSheet(
                isPdf = state.content is BookContent.Pdf,
                query = state.searchQuery,
                results = state.searchResults,
                isSearching = state.isSearching,
                onQueryChange = viewModel::onSearchQueryChanged,
                onSelectResult = { res ->
                    viewModel.jumpToUnit(res.unitIndex, res.progressInUnit)
                    showSearchSheet = false
                    viewModel.setChromeVisible(false)
                }
            )
        }
    }

    if (showSettingsSheet) {
        ModalBottomSheet(onDismissRequest = { showSettingsSheet = false }) {
            DisplaySettingsSheet(
                preferences = preferences,
                isReflowable = state.content is BookContent.Reflowable,
                onUpdate = viewModel::updatePreferences,
                onOpenBrightnessDimmer = {
                    showSettingsSheet = false
                    showBrightnessSheet = true
                }
            )
        }
    }

    if (showTtsSettingsSheet) {
        ModalBottomSheet(onDismissRequest = { showTtsSettingsSheet = false }) {
            TtsSettingsSheet(
                preferences = preferences,
                activeSleepTimer = ttsState.sleepTimer,
                geminiClient = ttsPlayer.geminiClient,
                onUpdatePreferences = viewModel::updatePreferences,
                onSelectSleepTimer = ttsPlayer::setSleepTimer
            )
        }
    }

    if (showTranslationSheet) {
        ModalBottomSheet(onDismissRequest = { showTranslationSheet = false }) {
            TranslationSettingsSheet(
                preferences = preferences,
                isReflowable = state.content is BookContent.Reflowable,
                isTranslating = state.isTranslating,
                cachedParagraphCount = state.cachedTranslationCount,
                statusMessage = state.translationStatusMessage,
                onUpdatePreferences = viewModel::updatePreferences,
                onTranslateCurrentChapter = viewModel::translateCurrentChapterAll,
                onClearBookTranslationCache = viewModel::clearBookTranslations,
                onOpenGeminiKeysSettings = {
                    showTranslationSheet = false
                    showTtsSettingsSheet = true
                }
            )
        }
    }

    if (showBrightnessSheet) {
        ModalBottomSheet(onDismissRequest = { showBrightnessSheet = false }) {
            BrightnessDimmerSheet(
                preferences = preferences,
                onUpdatePreferences = viewModel::updatePreferences
            )
        }
    }

    state.quickTranslationPopup?.let { popup ->
        QuickTranslationDialog(
            popup = popup,
            onCopy = { translated ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("FoldReader Translation", translated))
                Toast.makeText(context, "Đã sao chép bản dịch tiếng Việt", Toast.LENGTH_SHORT).show()
            },
            onSaveToNotebook = { source, translated ->
                viewModel.saveQuickNotebookEntry(
                    quote = source,
                    note = "🇻🇳 $translated",
                    color = HighlightColor.BLUE
                )
                Toast.makeText(context, "Đã lưu bản dịch vào Sổ tay", Toast.LENGTH_SHORT).show()
                viewModel.dismissQuickTranslation()
            },
            onOpenSettings = {
                viewModel.dismissQuickTranslation()
                showTranslationSheet = true
            },
            onDismiss = viewModel::dismissQuickTranslation
        )
    }

    pendingNewNoteSelection?.let { sel ->
        HighlightNoteDialog(
            title = "Highlight & ghi chú",
            previewText = sel.text,
            initialNote = "",
            initialColor = HighlightColor.YELLOW,
            showDelete = false,
            onDismiss = { pendingNewNoteSelection = null },
            onSave = { note, color ->
                viewModel.saveQuickHighlight(color, note)
                pendingNewNoteSelection = null
            },
            onDelete = {}
        )
    }

    if (showManualPageNoteDialog) {
        HighlightNoteDialog(
            title = "Ghi chú trang ${state.currentUnitIndex + 1}",
            previewText = state.book?.title.orEmpty(),
            initialNote = "",
            initialColor = HighlightColor.YELLOW,
            showDelete = false,
            onDismiss = { showManualPageNoteDialog = false },
            onSave = { note, color ->
                viewModel.savePageNote(note, color)
                showManualPageNoteDialog = false
            },
            onDelete = {}
        )
    }

    state.editingHighlight?.let { target ->
        HighlightNoteDialog(
            title = "Chỉnh sửa ghi chú",
            previewText = target.selectedText,
            initialNote = target.note,
            initialColor = target.color,
            showDelete = true,
            onDismiss = viewModel::dismissHighlightEditor,
            onSave = { note, color -> viewModel.updateEditingHighlight(note, color) },
            onDelete = { viewModel.deleteHighlight(target.id) }
        )
    }
}

@Composable
private fun ReadingRulerOverlay() {
    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val maxH = with(density) { maxHeight.toPx() }
        val bandH = with(density) { 46.dp.toPx() }
        var offsetY by remember { mutableFloatStateOf(maxH * 0.42f) }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(0, offsetY.roundToInt()) }
                .height(46.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                )
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(width = 24.dp, height = 46.dp)
                    .pointerInput(maxH) {
                        detectVerticalDragGestures { _, dragAmount ->
                            offsetY = (offsetY + dragAmount).coerceIn(0f, (maxH - bandH).coerceAtLeast(0f))
                        }
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("⋮", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun TouchHighlightBar(
    onPickColor: (HighlightColor) -> Unit,
    onAddNote: () -> Unit,
    onQuickTranslate: () -> Unit,
    onSendToNotebook: (() -> Unit)? = null,
    onAskAi: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
        tonalElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HighlightColor.entries.forEach { color ->
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(android.graphics.Color.parseColor(color.hex)))
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { onPickColor(color) }
                )
            }
            IconButton(onClick = onAddNote, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.EditNote, contentDescription = "Thêm ghi chú")
            }
            FilterChip(
                selected = false,
                onClick = onQuickTranslate,
                leadingIcon = {
                    Icon(
                        Icons.Default.Translate,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("Dịch Việt", maxLines = 1) }
            )
            onSendToNotebook?.let { onNote ->
                FilterChip(
                    selected = false,
                    onClick = onNote,
                    label = { Text("Sổ tay", maxLines = 1) }
                )
            }
            onAskAi?.let { ask ->
                FilterChip(
                    selected = false,
                    onClick = ask,
                    leadingIcon = {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Hỏi AI", maxLines = 1) }
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Đóng", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun QuickTranslationDialog(
    popup: QuickTranslationPopupState,
    onCopy: (String) -> Unit,
    onSaveToNotebook: (source: String, translated: String) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Translate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Column {
                Text("Dịch sang tiếng Việt", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = popup.engineLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = popup.sourceText,
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when {
                    popup.isLoading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Đang dịch bằng ${popup.engineLabel}…",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    popup.error != null -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = popup.error,
                                modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }

                    !popup.translatedText.isNullOrBlank() -> {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = popup.translatedText,
                                modifier = Modifier.padding(12.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onCopy(popup.translatedText) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sao chép", maxLines = 1)
                            }
                            Button(
                                onClick = { onSaveToNotebook(popup.sourceText, popup.translatedText) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Lưu Sổ tay", maxLines = 1)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Đóng")
            }
        },
        dismissButton = {
            TextButton(onClick = onOpenSettings) {
                Text("Cài đặt API")
            }
        }
    )
}

@Composable
private fun HighlightNoteDialog(
    title: String,
    previewText: String,
    initialNote: String,
    initialColor: HighlightColor,
    showDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (note: String, color: HighlightColor) -> Unit,
    onDelete: () -> Unit
) {
    var note by remember(initialNote) { mutableStateOf(initialNote) }
    var color by remember(initialColor) { mutableStateOf(initialColor) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    color = Color(android.graphics.Color.parseColor(color.hex)).copy(alpha = 0.45f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = previewText,
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF1C1B1A),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HighlightColor.entries.forEach { c ->
                        val selected = c == color
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(android.graphics.Color.parseColor(c.hex)))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable { color = c }
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Ghi chú (tùy chọn)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 5
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(note, color) }) {
                Text("Lưu")
            }
        },
        dismissButton = {
            Row {
                if (showDelete) {
                    TextButton(onClick = onDelete) {
                        Text("Xóa", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Hủy")
                }
            }
        }
    )
}

@Composable
private fun ReaderContentSurface(
    content: BookContent,
    currentUnitIndex: Int,
    progressInUnit: Float,
    jumpSeq: Long,
    chapterHighlights: List<Highlight>,
    textReplacements: List<TextReplacement>,
    foldState: FoldState,
    preferences: ReadingPreferences,
    viewModel: ReaderViewModel,
    forceSinglePage: Boolean = false,
    externalPageNavSeq: Int = 0,
    externalPageNavDir: Int = 0,
    onChapterTextChunksReady: (Int, List<String>) -> Unit = { _, _ -> },
    onPageStatusChanged: (Int, Int) -> Unit = { _, _ -> },
    onCurrentPageExcerptChanged: (String) -> Unit = {},
    chapterTranslations: Map<String, String> = emptyMap(),
    isTranslating: Boolean = false,
    modifier: Modifier = Modifier
) {
    when (content) {
        is BookContent.Reflowable -> {
            NativeReflowableBookView(
                content = content,
                chapterIndex = currentUnitIndex,
                initialProgressInChapter = progressInUnit,
                jumpSeq = jumpSeq,
                chapterHighlights = chapterHighlights,
                foldState = foldState,
                preferences = preferences,
                onProgressChanged = { chIdx, ratio -> viewModel.updateProgress(chIdx, ratio) },
                onNavigateChapter = { target, startAtEnd ->
                    viewModel.jumpToUnit(target, if (startAtEnd) 1f else 0f)
                },
                onSelectionChanged = viewModel::onTextSelected,
                onHighlightTapped = viewModel::openHighlightEditorById,
                onCenterTap = viewModel::toggleChrome,
                modifier = modifier,
                textReplacements = textReplacements,
                forceSinglePage = forceSinglePage,
                externalPageNavSeq = externalPageNavSeq,
                externalPageNavDir = externalPageNavDir,
                onChapterTextChunksReady = onChapterTextChunksReady,
                onPageStatusChanged = onPageStatusChanged,
                onCurrentPageExcerptChanged = onCurrentPageExcerptChanged,
                chapterTranslations = chapterTranslations,
                isTranslating = isTranslating,
                onChapterTranslatableTextsReady = viewModel::updateChapterTranslatableTexts,
                onRequestTranslateTexts = viewModel::requestTranslateVisibleTexts
            )
        }

        is BookContent.Pdf -> {
            PdfBookView(
                content = content,
                pageIndex = currentUnitIndex,
                foldState = foldState,
                preferences = preferences,
                onPageChanged = { newPage -> viewModel.updateProgress(newPage, 0f) },
                onCenterTap = viewModel::toggleChrome,
                modifier = modifier,
                forceSinglePage = forceSinglePage,
                externalPageNavSeq = externalPageNavSeq,
                externalPageNavDir = externalPageNavDir
            )
        }
    }
}

@Composable
private fun FlexModeControlPanel(
    content: BookContent,
    unitLabel: String,
    chapterPage1Based: Int,
    chapterTotalPages: Int,
    totalUnits: Int,
    toc: List<TocItem>,
    bookmarks: List<Bookmark>,
    highlights: List<Highlight>,
    currentUnitIndex: Int,
    preferences: ReadingPreferences,
    isTtsPlaying: Boolean,
    isTtsLoading: Boolean,
    hasGeminiKey: Boolean,
    notebookQuote: String,
    pageExcerpt: String,
    aiMessages: List<AiLookupMessage>,
    isAiLoading: Boolean,
    onTurnPage: (Int) -> Unit,
    onToggleTts: () -> Unit,
    onQuickSaveNote: (String) -> Unit,
    onAskAi: (question: String, excerpt: String) -> Unit,
    onSaveAiToNote: (String) -> Unit,
    onClearAiChat: () -> Unit,
    onOpenTtsKeySettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onJumpTo: (Int, Float) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onEditHighlight: (Highlight) -> Unit,
    onDeleteHighlight: (Long) -> Unit,
    onUpdatePreferences: ((ReadingPreferences) -> ReadingPreferences) -> Unit,
    onAddBookmark: () -> Unit,
    onAddPageNote: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tab by remember { mutableIntStateOf(0) }
    var deskNote by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface)
            .padding(top = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                }
                Text(
                    text = "Bàn đọc Flex · $unitLabel",
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Row {
                IconButton(onClick = onOpenSearch, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Search, contentDescription = "Tìm trong sách")
                }
                if (content is BookContent.Pdf) {
                    IconButton(onClick = onAddPageNote, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.EditNote, contentDescription = "Ghi chú trang")
                    }
                }
                IconButton(onClick = onAddBookmark, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = "Đánh dấu")
                }
            }
        }
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Đọc & Lật", maxLines = 1) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("AI", maxLines = 1) })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Mục lục", maxLines = 1) })
            Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("Sổ tay", maxLines = 1) })
            Tab(selected = tab == 4, onClick = { tab = 4 }, text = { Text("Hiển thị", maxLines = 1) })
        }
        when (tab) {
            0 -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { onTurnPage(-1) },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                    ) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Trang trước", maxLines = 1)
                    }
                    Button(
                        onClick = { onTurnPage(1) },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1.35f)
                            .height(54.dp)
                    ) {
                        Text("Trang sau", maxLines = 1)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Default.ChevronRight, contentDescription = null)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = isTtsPlaying || isTtsLoading,
                        onClick = onToggleTts,
                        leadingIcon = {
                            when {
                                isTtsLoading -> CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                isTtsPlaying -> Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                else -> Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        },
                        label = {
                            Text(
                                when {
                                    isTtsLoading -> "Đang tải giọng..."
                                    isTtsPlaying -> "Tạm dừng đọc"
                                    else -> "Đọc to (${preferences.ttsEngine.shortLabel})"
                                },
                                maxLines = 1
                            )
                        }
                    )
                    Text(
                        text = if (content is BookContent.Reflowable) {
                            "Trang $chapterPage1Based/$chapterTotalPages · Ch.${currentUnitIndex + 1}/$totalUnits"
                        } else {
                            "Trang ${currentUnitIndex + 1}/$totalUnits"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = deskNote,
                        onValueChange = { deskNote = it },
                        placeholder = { Text("Ghi chú nhanh khi đặt trên bàn...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = deskNote.isNotBlank(),
                        onClick = {
                            onQuickSaveNote(deskNote)
                            deskNote = ""
                        }
                    ) {
                        Text("Lưu")
                    }
                }
            }
            1 -> AiLookupWorkspaceTab(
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
            2 -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(toc) { item ->
                    TocRow(
                        item = item,
                        isCurrent = item.unitIndex == currentUnitIndex,
                        onClick = { onJumpTo(item.unitIndex, 0f) }
                    )
                }
            }
            3 -> HighlightList(
                highlights = highlights,
                bookmarks = bookmarks,
                onSelectHighlight = { onJumpTo(it.unitIndex, it.progressInUnit) },
                onEditHighlight = onEditHighlight,
                onDeleteHighlight = onDeleteHighlight,
                onSelectBookmark = { onJumpTo(it.unitIndex, it.progressInUnit) },
                onDeleteBookmark = onDeleteBookmark
            )
            4 -> DisplaySettingsSheet(
                preferences = preferences,
                isReflowable = content is BookContent.Reflowable,
                onUpdate = onUpdatePreferences
            )
        }
    }
}

@Composable
private fun TocBookmarksHighlightsSheet(
    toc: List<TocItem>,
    bookmarks: List<Bookmark>,
    highlights: List<Highlight>,
    currentUnitIndex: Int,
    onSelectToc: (TocItem) -> Unit,
    onSelectBookmark: (Bookmark) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onSelectHighlight: (Highlight) -> Unit,
    onEditHighlight: (Highlight) -> Unit,
    onDeleteHighlight: (Long) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(440.dp)
    ) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Mục lục (${toc.size})") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Dấu trang (${bookmarks.size})") }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Highlight (${highlights.size})") }
            )
        }
        when (selectedTab) {
            0 -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(toc) { item ->
                    TocRow(
                        item = item,
                        isCurrent = item.unitIndex == currentUnitIndex,
                        onClick = { onSelectToc(item) }
                    )
                }
            }
            1 -> BookmarkList(
                bookmarks = bookmarks,
                onSelect = onSelectBookmark,
                onDelete = onDeleteBookmark
            )
            2 -> OnlyHighlightList(
                highlights = highlights,
                onSelect = onSelectHighlight,
                onEdit = onEditHighlight,
                onDelete = onDeleteHighlight
            )
        }
    }
}

@Composable
private fun SearchSheet(
    isPdf: Boolean,
    query: String,
    results: List<SearchResult>,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit,
    onSelectResult: (SearchResult) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(420.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        if (isPdf) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Tìm kiếm toàn văn PDF cần tích hợp thư viện PDFBox/MuPDF. Hiện đã hỗ trợ đầy đủ cho EPUB và AZW3.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Column
        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text("Tìm từ khóa trong sách...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Xóa từ khóa")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))

        when {
            isSearching -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            query.trim().length < 2 -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Nhập ít nhất 2 ký tự để tìm kiếm",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            results.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Không tìm thấy kết quả cho \"$query\"",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> {
                Text(
                    text = "Tìm thấy ${results.size} kết quả",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(results) { res ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectResult(res) }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(
                                text = "${res.chapterTitle} · ${(res.progressInUnit * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = res.snippet,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun TocRow(item: TocItem, isCurrent: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = "#${item.unitIndex + 1}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun BookmarkList(
    bookmarks: List<Bookmark>,
    onSelect: (Bookmark) -> Unit,
    onDelete: (Long) -> Unit
) {
    if (bookmarks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Chưa có dấu trang nào",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(bookmarks, key = { it.id }) { bm ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(bm) }
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(bm.label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "Mục ${bm.unitIndex + 1} · ${(bm.progressInUnit * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { onDelete(bm.id) }) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Xóa dấu trang")
                }
            }
        }
    }
}

@Composable
private fun OnlyHighlightList(
    highlights: List<Highlight>,
    onSelect: (Highlight) -> Unit,
    onEdit: (Highlight) -> Unit,
    onDelete: (Long) -> Unit
) {
    if (highlights.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Chạm giữ để bôi đen đoạn văn và tạo highlight / ghi chú",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp)
            )
        }
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(highlights, key = { it.id }) { hl ->
            HighlightRow(hl = hl, onSelect = { onSelect(hl) }, onEdit = { onEdit(hl) }, onDelete = { onDelete(hl.id) })
        }
    }
}

@Composable
private fun HighlightList(
    highlights: List<Highlight>,
    bookmarks: List<Bookmark>,
    onSelectHighlight: (Highlight) -> Unit,
    onEditHighlight: (Highlight) -> Unit,
    onDeleteHighlight: (Long) -> Unit,
    onSelectBookmark: (Bookmark) -> Unit,
    onDeleteBookmark: (Long) -> Unit
) {
    if (highlights.isEmpty() && bookmarks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Chưa có highlight hoặc dấu trang", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(highlights, key = { "hl_${it.id}" }) { hl ->
            HighlightRow(hl = hl, onSelect = { onSelectHighlight(hl) }, onEdit = { onEditHighlight(hl) }, onDelete = { onDeleteHighlight(hl.id) })
        }
        items(bookmarks, key = { "bm_${it.id}" }) { bm ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectBookmark(bm) }
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(bm.label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "Dấu trang · Mục ${bm.unitIndex + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Xóa dấu trang")
                }
            }
        }
    }
}

@Composable
private fun HighlightRow(
    hl: Highlight,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .size(12.dp)
                .clip(CircleShape)
                .background(Color(android.graphics.Color.parseColor(hl.color.hex)))
                .border(0.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = hl.selectedText,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (hl.note.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "Ghi chú: ${hl.note}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "Mục ${hl.unitIndex + 1} · ${(hl.progressInUnit * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.EditNote, contentDescription = "Sửa ghi chú", modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.DeleteOutline, contentDescription = "Xóa highlight", modifier = Modifier.size(18.dp))
        }
    }
}

private fun BookContent.tocItems(): List<TocItem> = when (this) {
    is BookContent.Reflowable -> toc
    is BookContent.Pdf -> toc
}
