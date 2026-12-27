package com.foldreader.app.ui.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.foldreader.app.domain.model.BookContent
import com.foldreader.app.domain.model.FoldState
import com.foldreader.app.domain.model.Highlight
import com.foldreader.app.domain.model.ReaderFontFamily
import com.foldreader.app.domain.model.ReadingMode
import com.foldreader.app.domain.model.ReadingPreferences
import com.foldreader.app.domain.model.TextAlignMode
import com.foldreader.app.domain.model.TextReplacement
import com.foldreader.app.domain.model.TranslationDisplayMode
import com.foldreader.app.foldable.BookSpineGeometry
import com.foldreader.app.parser.TextReplacer
import com.foldreader.app.parser.epub.ChapterBlock
import com.foldreader.app.parser.epub.ChapterBlockParser
import com.foldreader.app.parser.epub.SpanStyleType
import com.foldreader.app.parser.epub.TextSpan
import com.foldreader.app.translate.BookTranslationClient
import com.foldreader.app.translate.ChapterTranslationTransformer
import com.foldreader.app.tts.PageTurnSound
import com.foldreader.app.tts.TtsTextChunker
import com.foldreader.app.tts.VolumeKeyBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * 100% Native Jetpack Compose reader for EPUB and DRM-free AZW3 chapters.
 *
 * Replaces Android WebView completely to eliminate Samsung/Chromium WebView crashes while
 * delivering native 120Hz LTPO AMOLED rendering, exact line-boundary pagination, vertical scroll
 * mode, 1-page/2-page Z Fold 7 spreads aligned cleanly to the physical hinge spine, bilingual
 * hinge spread translation, 3D paper page-flip animation, character-offset continuity, inline
 * images, and touch-first highlights.
 */
@Composable
fun NativeReflowableBookView(
    content: BookContent.Reflowable,
    chapterIndex: Int,
    initialProgressInChapter: Float,
    jumpSeq: Long,
    chapterHighlights: List<Highlight>,
    foldState: FoldState,
    preferences: ReadingPreferences,
    onProgressChanged: (chapterIndex: Int, progressInChapter: Float) -> Unit,
    onNavigateChapter: (targetChapterIndex: Int, startAtEnd: Boolean) -> Unit,
    onSelectionChanged: (text: String, progressInChapter: Float) -> Unit,
    onHighlightTapped: (Long) -> Unit,
    onCenterTap: () -> Unit,
    modifier: Modifier = Modifier,
    textReplacements: List<TextReplacement> = emptyList(),
    forceSinglePage: Boolean = false,
    externalPageNavSeq: Int = 0,
    externalPageNavDir: Int = 0,
    onChapterTextChunksReady: (chapterIndex: Int, chunks: List<String>) -> Unit = { _, _ -> },
    onPageStatusChanged: (page1Based: Int, totalPages: Int) -> Unit = { _, _ -> },
    onCurrentPageExcerptChanged: (String) -> Unit = {},
    chapterTranslations: Map<String, String> = emptyMap(),
    isTranslating: Boolean = false,
    onChapterTranslatableTextsReady: (chapterIndex: Int, texts: List<String>) -> Unit = { _, _ -> },
    onRequestTranslateTexts: (chapterIndex: Int, visibleTexts: List<String>) -> Unit = { _, _ -> }
) {
    val safeChapterIndex = chapterIndex.coerceIn(0, (content.chapters.size - 1).coerceAtLeast(0))
    val chapter = content.chapters.getOrNull(safeChapterIndex) ?: return
    val baseDir = remember(content.baseDir) { File(content.baseDir).canonicalFile }

    val loadState by produceState<NativeChapterLoadState>(
        initialValue = NativeChapterLoadState.Loading,
        baseDir.path,
        chapter.relativePath
    ) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val chapterFile = File(baseDir, chapter.relativePath).canonicalFile
                val basePrefix = baseDir.path + File.separator
                if (!chapterFile.path.startsWith(basePrefix) || !chapterFile.exists() || chapterFile.isDirectory) {
                    NativeChapterLoadState.Error("Không tìm thấy file chương: ${chapter.relativePath}")
                } else {
                    val blocks = ChapterBlockParser.parseFile(baseDir, chapter.relativePath)
                    if (blocks.isEmpty()) {
                        NativeChapterLoadState.Ready(
                            listOf(
                                ChapterBlock.Paragraph(
                                    text = "(Chương này không có nội dung văn bản hiển thị)",
                                    spans = emptyList(),
                                    startChar = 0,
                                    endChar = 1
                                )
                            )
                        )
                    } else {
                        NativeChapterLoadState.Ready(blocks)
                    }
                }
            }.getOrElse { err ->
                NativeChapterLoadState.Error(err.message ?: "Không đọc được nội dung chương")
            }
        }
    }

    val bgColor = remember(preferences.theme) {
        Color(android.graphics.Color.parseColor(preferences.theme.backgroundHex))
    }
    val fgColor = remember(preferences.theme) {
        Color(android.graphics.Color.parseColor(preferences.theme.textHex))
    }
    val secondaryColor = remember(preferences.theme) {
        Color(android.graphics.Color.parseColor(preferences.theme.secondaryTextHex))
    }
    val gutterColor = remember(preferences.theme) {
        Color(android.graphics.Color.parseColor(preferences.theme.gutterHex))
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        when (val state = loadState) {
            is NativeChapterLoadState.Loading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }

            is NativeChapterLoadState.Error -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Không hiển thị được chương",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryColor
                    )
                }
            }

            is NativeChapterLoadState.Ready -> {
                val context = LocalContext.current
                val density = LocalDensity.current
                val coroutineScope = rememberCoroutineScope()
                val isBilingualSpreadActive = !forceSinglePage &&
                    foldState.supportsDualPageSpread &&
                    preferences.readingMode == ReadingMode.PAGED &&
                    preferences.translationDisplayMode == TranslationDisplayMode.BILINGUAL_SPREAD
                val useDualPage = isBilingualSpreadActive || (
                    !forceSinglePage &&
                        foldState.supportsDualPageSpread &&
                        preferences.forceDualPageOnInner &&
                        preferences.readingMode == ReadingMode.PAGED
                    )

                val marginX = preferences.marginHorizontalDp.dp
                val marginY = preferences.marginVerticalDp.dp
                val footerHeight = 22.dp

                val totalWidthPx = with(density) { maxWidth.toPx().toInt() }.coerceAtLeast(160)
                val totalHeightPx = with(density) { maxHeight.toPx().toInt() }.coerceAtLeast(120)
                val marginXPx = with(density) { marginX.toPx().toInt() }
                val marginYPx = with(density) { marginY.toPx().toInt() }
                val footerPx = with(density) { footerHeight.toPx().toInt() }

                val spread = remember(totalWidthPx, marginXPx, foldState, useDualPage, density) {
                    BookSpineGeometry.computeHorizontalSpread(
                        totalWidthPx = totalWidthPx,
                        marginXPx = marginXPx,
                        minCenterGapPx = with(density) { 28.dp.toPx().toInt() },
                        extraSeparatingPx = with(density) { 24.dp.toPx().toInt() },
                        foldState = foldState,
                        enableDualPages = useDualPage
                    )
                }
                val pageWidthPx = spread.measurePageWidthPx
                val pageHeightPx = (totalHeightPx - marginYPx * 2 - footerPx).coerceAtLeast(120)

                val fontFamily = remember(preferences.fontFamily) {
                    when (preferences.fontFamily) {
                        ReaderFontFamily.SERIF -> FontFamily.Serif
                        ReaderFontFamily.SANS -> FontFamily.SansSerif
                        ReaderFontFamily.MONO -> FontFamily.Monospace
                    }
                }
                val resolvedTextAlign = remember(preferences.textAlignMode) {
                    when (preferences.textAlignMode) {
                        TextAlignMode.LEFT -> TextAlign.Start
                        TextAlignMode.JUSTIFY -> TextAlign.Justify
                    }
                }
                val bodyStyle = remember(
                    fontFamily,
                    preferences.fontSizeSp,
                    preferences.lineHeight,
                    fgColor,
                    resolvedTextAlign
                ) {
                    TextStyle(
                        fontFamily = fontFamily,
                        fontSize = preferences.fontSizeSp.sp,
                        lineHeight = (preferences.fontSizeSp * preferences.lineHeight).sp,
                        color = fgColor,
                        textAlign = resolvedTextAlign
                    )
                }
                val textMeasurer = rememberTextMeasurer(cacheSize = 64)
                val blockSpacingPx = with(density) { preferences.paragraphSpacingDp.dp.toPx().toInt() }

                val sourceBlocks = remember(state.blocks, textReplacements, preferences.autoJoinBrokenLines) {
                    val hasActiveRule = textReplacements.any { it.enabled && it.sourcePattern.isNotEmpty() }
                    val needsJoin = preferences.autoJoinBrokenLines && state.blocks.any {
                        it is ChapterBlock.Paragraph && (it.text.contains('\n') || it.text.contains('\r'))
                    }
                    if (!hasActiveRule && !needsJoin) {
                        state.blocks
                    } else {
                        var offset = 0
                        state.blocks.map { block ->
                            when (block) {
                                is ChapterBlock.Heading -> {
                                    val replaced = if (hasActiveRule) {
                                        TextReplacer.apply(block.text, textReplacements)
                                    } else {
                                        block.text
                                    }
                                    val len = replaced.length.coerceAtLeast(1)
                                    block.copy(
                                        text = replaced,
                                        startChar = offset,
                                        endChar = offset + len
                                    ).also { offset += len + 1 }
                                }
                                is ChapterBlock.Paragraph -> {
                                    val baseText = if (preferences.autoJoinBrokenLines &&
                                        (block.text.contains('\n') || block.text.contains('\r'))
                                    ) {
                                        TtsTextChunker.joinBrokenLines(block.text)
                                    } else {
                                        block.text
                                    }
                                    val baseSpans = if (baseText.length != block.text.length) emptyList() else block.spans
                                    val (replacedText, replacedSpans) = if (hasActiveRule) {
                                        TextReplacer.applyWithSpans(baseText, baseSpans, textReplacements)
                                    } else {
                                        baseText to baseSpans
                                    }
                                    val len = replacedText.length.coerceAtLeast(1)
                                    block.copy(
                                        text = replacedText,
                                        spans = replacedSpans,
                                        startChar = offset,
                                        endChar = offset + len
                                    ).also { offset += len + 1 }
                                }
                                is ChapterBlock.Image -> {
                                    block.copy(startChar = offset, endChar = offset + 1)
                                        .also { offset += 2 }
                                }
                                is ChapterBlock.Divider -> {
                                    block.copy(startChar = offset, endChar = offset + 1)
                                        .also { offset += 2 }
                                }
                            }
                        }
                    }
                }

                val displayBlocks = remember(
                    sourceBlocks,
                    preferences.translationDisplayMode,
                    isBilingualSpreadActive,
                    chapterTranslations
                ) {
                    ChapterTranslationTransformer.applyInlineOrReplaceMode(
                        blocks = sourceBlocks,
                        mode = preferences.translationDisplayMode,
                        isBilingualSpreadActive = isBilingualSpreadActive,
                        translationsByHash = chapterTranslations
                    )
                }

                val latestOnChunks by rememberUpdatedState(onChapterTextChunksReady)
                val latestOnPageStatus by rememberUpdatedState(onPageStatusChanged)
                val latestOnExcerpt by rememberUpdatedState(onCurrentPageExcerptChanged)
                val latestOnProgress by rememberUpdatedState(onProgressChanged)
                val latestOnChapter by rememberUpdatedState(onNavigateChapter)
                val latestOnSelection by rememberUpdatedState(onSelectionChanged)
                val latestOnHighlightTap by rememberUpdatedState(onHighlightTapped)
                val latestOnCenterTap by rememberUpdatedState(onCenterTap)
                val latestOnTranslatableTexts by rememberUpdatedState(onChapterTranslatableTextsReady)
                val latestOnRequestTranslate by rememberUpdatedState(onRequestTranslateTexts)

                LaunchedEffect(safeChapterIndex, sourceBlocks) {
                    val translatable = withContext(Dispatchers.Default) {
                        ChapterTranslationTransformer.extractTranslatableTexts(sourceBlocks)
                    }
                    latestOnTranslatableTexts(safeChapterIndex, translatable)
                }

                // Emit clean sentence-bounded chunks whenever chapter, replacements, or Vietnamese-only mode changes
                LaunchedEffect(safeChapterIndex, displayBlocks, preferences.translationDisplayMode) {
                    val ttsSource = if (preferences.translationDisplayMode == TranslationDisplayMode.VIETNAMESE_ONLY) {
                        displayBlocks
                    } else {
                        sourceBlocks
                    }
                    val chunks = withContext(Dispatchers.Default) {
                        val texts = ttsSource.mapNotNull { block ->
                            when (block) {
                                is ChapterBlock.Heading -> block.text
                                is ChapterBlock.Paragraph -> block.text
                                is ChapterBlock.Image, is ChapterBlock.Divider -> null
                            }
                        }
                        TtsTextChunker.chunkTexts(texts)
                    }
                    latestOnChunks(safeChapterIndex, chunks)
                }

                val totalChars = remember(sourceBlocks) {
                    (sourceBlocks.lastOrNull()?.endChar ?: 1).coerceAtLeast(1)
                }

                if (preferences.readingMode == ReadingMode.VERTICAL_SCROLL) {
                    val listState = rememberLazyListState()
                    val scrollInitialized = remember(safeChapterIndex) {
                        androidx.compose.runtime.mutableStateOf(false)
                    }

                    LaunchedEffect(
                        safeChapterIndex,
                        sourceBlocks,
                        preferences.translationDisplayMode,
                        preferences.translationEngine,
                        preferences.translationSourceLang
                    ) {
                        if (preferences.translationDisplayMode != TranslationDisplayMode.OFF) {
                            val batch = ChapterTranslationTransformer
                                .extractTranslatableTexts(sourceBlocks)
                                .take(24)
                            if (batch.isNotEmpty()) {
                                latestOnRequestTranslate(safeChapterIndex, batch)
                            }
                        }
                    }

                    LaunchedEffect(safeChapterIndex, displayBlocks.size) {
                        if (!scrollInitialized.value && displayBlocks.isNotEmpty()) {
                            scrollInitialized.value = true
                            val targetIdx = (initialProgressInChapter * (displayBlocks.size - 1))
                                .toInt()
                                .coerceIn(0, displayBlocks.lastIndex)
                            listState.scrollToItem(targetIdx)
                        }
                    }

                    LaunchedEffect(jumpSeq) {
                        if (jumpSeq > 0L && displayBlocks.isNotEmpty()) {
                            val targetIdx = (initialProgressInChapter * (displayBlocks.size - 1))
                                .toInt()
                                .coerceIn(0, displayBlocks.lastIndex)
                            listState.scrollToItem(targetIdx)
                        }
                    }

                    LaunchedEffect(externalPageNavSeq) {
                        if (externalPageNavSeq > 0 && externalPageNavDir != 0) {
                            val delta = if (externalPageNavDir > 0) (totalHeightPx * 0.72f) else -(totalHeightPx * 0.72f)
                            listState.animateScrollBy(delta)
                        }
                    }

                    LaunchedEffect(listState, safeChapterIndex, displayBlocks) {
                        snapshotFlow {
                            val total = displayBlocks.size.coerceAtLeast(1)
                            val first = listState.firstVisibleItemIndex.coerceIn(0, total - 1)
                            first
                        }
                            .distinctUntilChanged()
                            .collect { firstIdx ->
                                val total = displayBlocks.size.coerceAtLeast(1)
                                val ratio = if (total <= 1) 0f else firstIdx.toFloat() / (total - 1).toFloat()
                                latestOnProgress(safeChapterIndex, ratio.coerceIn(0f, 1f))
                                latestOnPageStatus(firstIdx + 1, total)
                                val excerpt = displayBlocks
                                    .subList(firstIdx, (firstIdx + 5).coerceAtMost(displayBlocks.size))
                                    .mapNotNull { b ->
                                        when (b) {
                                            is ChapterBlock.Heading -> b.text
                                            is ChapterBlock.Paragraph -> b.text
                                            else -> null
                                        }
                                    }
                                    .joinToString("\n\n")
                                latestOnExcerpt(excerpt)
                            }
                    }

                    DisposableEffect(preferences.volumeKeysTurnPage, listState, safeChapterIndex) {
                        if (preferences.volumeKeysTurnPage) {
                            VolumeKeyBridge.onVolumeKey = { isNext ->
                                coroutineScope.launch {
                                    val delta = if (isNext) (totalHeightPx * 0.72f).toInt() else -(totalHeightPx * 0.72f).toInt()
                                    listState.animateScrollBy(delta.toFloat())
                                }
                                true
                            }
                        } else {
                            VolumeKeyBridge.onVolumeKey = null
                        }
                        onDispose { VolumeKeyBridge.onVolumeKey = null }
                    }

                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = marginX, vertical = marginY),
                        verticalArrangement = Arrangement.spacedBy(preferences.paragraphSpacingDp.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures(onTap = { latestOnCenterTap() })
                            }
                    ) {
                        itemsIndexed(displayBlocks) { _, block ->
                            when (block) {
                                is ChapterBlock.Divider -> HorizontalDivider(
                                    color = gutterColor,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                                is ChapterBlock.Image -> {
                                    val bitmap by produceState<Bitmap?>(
                                        initialValue = null,
                                        baseDir.path,
                                        block.relativePath,
                                        pageWidthPx
                                    ) {
                                        value = withContext(Dispatchers.IO) {
                                            EpubImageCache.load(baseDir, block.relativePath, pageWidthPx)
                                        }
                                    }
                                    if (bitmap != null) {
                                        Image(
                                            bitmap = bitmap!!.asImageBitmap(),
                                            contentDescription = block.alt,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(with(density) { (pageHeightPx * 0.55f).toDp() })
                                                .padding(vertical = 4.dp)
                                        )
                                    }
                                }
                                is ChapterBlock.Heading -> {
                                    val scale = when (block.level) {
                                        1 -> 1.42f
                                        2 -> 1.26f
                                        3 -> 1.14f
                                        else -> 1.06f
                                    }
                                    val headingStyle = bodyStyle.copy(
                                        fontSize = (bodyStyle.fontSize.value * scale).sp,
                                        lineHeight = (bodyStyle.fontSize.value * scale * 1.28f).sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Start
                                    )
                                    Text(
                                        text = block.text,
                                        style = headingStyle,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                is ChapterBlock.Paragraph -> {
                                    val displayText = if (block.isListItem) "• ${block.text}" else block.text
                                    val shift = if (block.isListItem) 2 else 0
                                    val shiftedSpans = if (shift == 0) block.spans
                                    else block.spans.map { it.copy(start = it.start + shift, end = it.end + shift) }
                                    val (annotated, primaryHl) = buildStyledText(
                                        raw = displayText,
                                        spans = shiftedSpans,
                                        isQuote = block.isQuote,
                                        highlights = chapterHighlights,
                                        fgColor = fgColor,
                                        gutterColor = gutterColor
                                    )
                                    val paraStyle = if (block.isQuote) {
                                        bodyStyle.copy(fontStyle = FontStyle.Italic, textAlign = TextAlign.Start)
                                    } else bodyStyle
                                    val startIndent = if (block.isQuote) 12.dp else if (block.isListItem) 10.dp else 0.dp
                                    Text(
                                        text = annotated,
                                        style = paraStyle,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = startIndent)
                                            .pointerInput(block.startChar, primaryHl) {
                                                detectTapGestures(
                                                    onTap = {
                                                        if (primaryHl != null) latestOnHighlightTap(primaryHl)
                                                        else latestOnCenterTap()
                                                    },
                                                    onLongPress = {
                                                        if (annotated.text.isNotBlank()) {
                                                            if (primaryHl != null) latestOnHighlightTap(primaryHl)
                                                            else {
                                                                val ratio = (block.startChar.toFloat() / totalChars.toFloat()).coerceIn(0f, 1f)
                                                                latestOnSelection(annotated.text.take(400), ratio)
                                                            }
                                                        }
                                                    }
                                                )
                                            }
                                    )
                                }
                            }
                        }
                        if (safeChapterIndex + 1 < content.chapters.size) {
                            item(key = "next_chapter_footer") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Chuyển sang chương tiếp theo →",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.pointerInput(safeChapterIndex) {
                                            detectTapGestures { latestOnChapter(safeChapterIndex + 1, false) }
                                        }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val pages = remember(
                        displayBlocks,
                        pageWidthPx,
                        pageHeightPx,
                        bodyStyle,
                        chapterHighlights,
                        blockSpacingPx,
                        preferences.paragraphSpacingDp
                    ) {
                        paginateBlocks(
                            blocks = displayBlocks,
                            textMeasurer = textMeasurer,
                            bodyStyle = bodyStyle,
                            fgColor = fgColor,
                            gutterColor = gutterColor,
                            highlights = chapterHighlights,
                            pageWidthPx = pageWidthPx,
                            pageHeightPx = pageHeightPx,
                            blockSpacingPx = blockSpacingPx,
                            paragraphSpacingDp = preferences.paragraphSpacingDp
                        )
                    }

                    var currentPageIndex by remember(safeChapterIndex) {
                        mutableIntStateOf(
                            findPageForRatio(pages, totalChars, initialProgressInChapter)
                        )
                    }

                    val isPairedDualPages = useDualPage && !isBilingualSpreadActive

                    // Keep exact character position when folding/unfolding, toggling 1/2 page, split mode, or font size
                    var anchorChar by remember(safeChapterIndex) {
                        mutableIntStateOf((initialProgressInChapter * totalChars).toInt().coerceIn(0, totalChars))
                    }
                    LaunchedEffect(pages, isPairedDualPages) {
                        val mapped = findPageForChar(pages, anchorChar)
                        currentPageIndex = if (isPairedDualPages) (mapped / 2) * 2 else mapped
                    }

                    // Explicit jump within the same chapter (TOC, search, bookmark, highlight)
                    LaunchedEffect(jumpSeq) {
                        if (jumpSeq > 0L) {
                            val targetChar = (initialProgressInChapter * totalChars).toInt().coerceIn(0, totalChars)
                            anchorChar = targetChar
                            val mapped = findPageForChar(pages, targetChar)
                            currentPageIndex = if (isPairedDualPages) (mapped / 2) * 2 else mapped
                        }
                    }

                    val step = if (isPairedDualPages) 2 else 1
                    val leftIndex = if (isPairedDualPages) {
                        ((currentPageIndex / 2) * 2).coerceIn(0, (pages.size - 1).coerceAtLeast(0))
                    } else {
                        currentPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
                    }
                    val rightIndex = if (isPairedDualPages && leftIndex + 1 < pages.size) leftIndex + 1 else null

                    LaunchedEffect(
                        safeChapterIndex,
                        leftIndex,
                        rightIndex,
                        pages,
                        sourceBlocks,
                        preferences.translationDisplayMode,
                        preferences.translationEngine,
                        preferences.translationSourceLang
                    ) {
                        if (preferences.translationDisplayMode != TranslationDisplayMode.OFF) {
                            val leftPage = pages.getOrNull(leftIndex)
                            val rightPage = rightIndex?.let { pages.getOrNull(it) }
                            if (leftPage != null) {
                                val visStart = leftPage.startChar
                                val visEnd = (rightPage ?: leftPage).endChar
                                val visibleOriginals = sourceBlocks.mapNotNull { block ->
                                    if (block.endChar >= visStart && block.startChar <= visEnd) {
                                        when (block) {
                                            is ChapterBlock.Heading -> block.text.takeIf { it.isNotBlank() }
                                            is ChapterBlock.Paragraph -> block.text.takeIf { it.isNotBlank() }
                                            is ChapterBlock.Image, is ChapterBlock.Divider -> null
                                        }
                                    } else {
                                        null
                                    }
                                }
                                if (visibleOriginals.isNotEmpty()) {
                                    latestOnRequestTranslate(safeChapterIndex, visibleOriginals)
                                }
                            }
                        }
                    }

                    LaunchedEffect(leftIndex, rightIndex, pages) {
                        latestOnPageStatus(leftIndex + 1, pages.size.coerceAtLeast(1))
                        val leftTxt = pages.getOrNull(leftIndex)?.slices
                            ?.filterIsInstance<PageSlice.Text>()
                            ?.joinToString("\n") { it.annotated.text }
                            .orEmpty()
                        val rightTxt = rightIndex?.let { ri ->
                            pages.getOrNull(ri)?.slices
                                ?.filterIsInstance<PageSlice.Text>()
                                ?.joinToString("\n") { it.annotated.text }
                                .orEmpty()
                        }.orEmpty()
                        val combined = listOf(leftTxt, rightTxt).filter { it.isNotBlank() }.joinToString("\n\n")
                        latestOnExcerpt(combined)
                    }

                    fun goToPage(newIndex: Int) {
                        val clamped = newIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
                        val aligned = if (isPairedDualPages) (clamped / 2) * 2 else clamped
                        if (aligned != currentPageIndex && preferences.pageTurnSoundEnabled) {
                            coroutineScope.launch {
                                PageTurnSound.play(context, VolumeKeyBridge.isTtsSpeaking)
                            }
                        }
                        currentPageIndex = aligned
                        val page = pages.getOrNull(aligned)
                        if (page != null) {
                            anchorChar = page.startChar
                            val ratio = if (pages.size <= 1) 0f else aligned.toFloat() / (pages.size - 1).toFloat()
                            latestOnProgress(safeChapterIndex, ratio.coerceIn(0f, 1f))
                        }
                    }

                    fun turnNext() {
                        if (leftIndex + step < pages.size) {
                            goToPage(leftIndex + step)
                        } else if (safeChapterIndex + 1 < content.chapters.size) {
                            if (preferences.pageTurnSoundEnabled) {
                                coroutineScope.launch { PageTurnSound.play(context, VolumeKeyBridge.isTtsSpeaking) }
                            }
                            latestOnChapter(safeChapterIndex + 1, false)
                        }
                    }

                    fun turnPrev() {
                        if (leftIndex > 0) {
                            goToPage(leftIndex - step)
                        } else if (safeChapterIndex > 0) {
                            if (preferences.pageTurnSoundEnabled) {
                                coroutineScope.launch { PageTurnSound.play(context, VolumeKeyBridge.isTtsSpeaking) }
                            }
                            latestOnChapter(safeChapterIndex - 1, true)
                        }
                    }

                    LaunchedEffect(externalPageNavSeq) {
                        if (externalPageNavSeq > 0) {
                            if (externalPageNavDir > 0) turnNext()
                            else if (externalPageNavDir < 0) turnPrev()
                        }
                    }

                    DisposableEffect(preferences.volumeKeysTurnPage, leftIndex, step, pages.size, safeChapterIndex) {
                        VolumeKeyBridge.onVolumeKey = if (preferences.volumeKeysTurnPage) {
                            { isNext ->
                                if (isNext) turnNext() else turnPrev()
                                true
                            }
                        } else {
                            null
                        }
                        onDispose { VolumeKeyBridge.onVolumeKey = null }
                    }

                    var dragDeltaPx by remember { mutableFloatStateOf(0f) }
                    val dragFrac = (dragDeltaPx / totalWidthPx.toFloat().coerceAtLeast(1f)).coerceIn(-1f, 1f)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(leftIndex, step, pages.size, safeChapterIndex, content.chapters.size) {
                                detectTapGestures { tap ->
                                    val ratioX = tap.x / size.width.coerceAtLeast(1)
                                    when {
                                        ratioX < 0.28f -> turnPrev()
                                        ratioX > 0.72f -> turnNext()
                                        else -> latestOnCenterTap()
                                    }
                                }
                            }
                            .pointerInput(leftIndex, step, pages.size, safeChapterIndex, content.chapters.size) {
                                detectHorizontalDragGestures(
                                    onDragStart = { dragDeltaPx = 0f },
                                    onHorizontalDrag = { _, dragAmount -> dragDeltaPx += dragAmount },
                                    onDragCancel = { dragDeltaPx = 0f },
                                    onDragEnd = {
                                        val threshold = size.width * 0.14f
                                        when {
                                            dragDeltaPx < -threshold -> turnNext()
                                            dragDeltaPx > threshold -> turnPrev()
                                        }
                                        dragDeltaPx = 0f
                                    }
                                )
                            }
                    ) {
                        PhysicalPageTurnContainer(
                            pageKey = safeChapterIndex * 10_000 + leftIndex,
                            enabled = preferences.pageFlipAnimationEnabled,
                            interactiveDragFraction = dragFrac,
                            isDualSpread = useDualPage,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            val leftWidthDp = with(density) { spread.leftPageWidthPx.toDp() }
                            val rightWidthDp = with(density) { spread.rightPageWidthPx.toDp() }
                            val spineGapDp = with(density) { spread.spineGapPx.toDp() }
                            val rightStartXPx = marginXPx + spread.leftPageWidthPx + spread.spineGapPx

                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = marginX, vertical = marginY)
                            ) {
                                val handleRootTap: (Float, Long?) -> Unit = { rootX, hlId ->
                                    val ratioX = rootX / totalWidthPx.toFloat().coerceAtLeast(1f)
                                    when {
                                        ratioX < 0.28f -> turnPrev()
                                        ratioX > 0.72f -> turnNext()
                                        hlId != null -> latestOnHighlightTap(hlId)
                                        else -> latestOnCenterTap()
                                    }
                                }

                                NativePageColumn(
                                    page = pages.getOrNull(leftIndex),
                                    pageLabel = if (isBilingualSpreadActive) {
                                        "Nguyên bản · ${leftIndex + 1} / ${pages.size}"
                                    } else {
                                        "${leftIndex + 1} / ${pages.size}"
                                    },
                                    baseDir = baseDir,
                                    columnStartXPx = marginXPx,
                                    pageWidthPx = pageWidthPx,
                                    pageHeightPx = pageHeightPx,
                                    secondaryColor = secondaryColor,
                                    gutterColor = gutterColor,
                                    onTapText = handleRootTap,
                                    onLongPressText = { text, charOffset ->
                                        val ratio = (charOffset.toFloat() / totalChars.toFloat()).coerceIn(0f, 1f)
                                        latestOnSelection(text, ratio)
                                    },
                                    onHighlightTap = { hlId -> latestOnHighlightTap(hlId) },
                                    modifier = if (useDualPage) {
                                        Modifier
                                            .width(leftWidthDp)
                                            .fillMaxHeight()
                                    } else {
                                        Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    }
                                )

                                if (useDualPage) {
                                    Spacer(Modifier.width(spineGapDp))
                                    if (isBilingualSpreadActive) {
                                        BilingualVietnamesePageColumn(
                                            leftPage = pages.getOrNull(leftIndex),
                                            sourceBlocks = sourceBlocks,
                                            chapterTranslations = chapterTranslations,
                                            isTranslating = isTranslating,
                                            engineShortLabel = preferences.translationEngine.shortLabel,
                                            bodyStyle = bodyStyle,
                                            fgColor = fgColor,
                                            secondaryColor = secondaryColor,
                                            gutterColor = gutterColor,
                                            paragraphSpacingDp = preferences.paragraphSpacingDp,
                                            columnStartXPx = rightStartXPx,
                                            onTapText = handleRootTap,
                                            onLongPressText = { text, charOffset ->
                                                val ratio = (charOffset.toFloat() / totalChars.toFloat()).coerceIn(0f, 1f)
                                                latestOnSelection(text, ratio)
                                            },
                                            modifier = Modifier
                                                .width(rightWidthDp)
                                                .fillMaxHeight()
                                        )
                                    } else {
                                        NativePageColumn(
                                            page = rightIndex?.let { pages.getOrNull(it) },
                                            pageLabel = rightIndex?.let { "${it + 1} / ${pages.size}" }.orEmpty(),
                                            baseDir = baseDir,
                                            columnStartXPx = rightStartXPx,
                                            pageWidthPx = pageWidthPx,
                                            pageHeightPx = pageHeightPx,
                                            secondaryColor = secondaryColor,
                                            gutterColor = gutterColor,
                                            onTapText = handleRootTap,
                                            onLongPressText = { text, charOffset ->
                                                val ratio = (charOffset.toFloat() / totalChars.toFloat()).coerceIn(0f, 1f)
                                                latestOnSelection(text, ratio)
                                            },
                                            onHighlightTap = { hlId -> latestOnHighlightTap(hlId) },
                                            modifier = Modifier
                                                .width(rightWidthDp)
                                                .fillMaxHeight()
                                        )
                                    }
                                }
                            }

                            if (useDualPage) {
                                PaperBookSpineOverlay(
                                    spineCenterXPx = spread.spineCenterXPx,
                                    spineGapPx = spread.spineGapPx,
                                    foldState = foldState,
                                    isDarkTheme = preferences.theme.isDark,
                                    gutterColor = gutterColor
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
private fun BilingualVietnamesePageColumn(
    leftPage: ReaderPage?,
    sourceBlocks: List<ChapterBlock>,
    chapterTranslations: Map<String, String>,
    isTranslating: Boolean,
    engineShortLabel: String,
    bodyStyle: TextStyle,
    fgColor: Color,
    secondaryColor: Color,
    gutterColor: Color,
    paragraphSpacingDp: Int,
    columnStartXPx: Int,
    onTapText: (rootX: Float, highlightId: Long?) -> Unit,
    onLongPressText: (text: String, charOffset: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    LaunchedEffect(leftPage?.startChar) {
        scrollState.scrollTo(0)
    }

    val matchedBlocks = remember(leftPage, sourceBlocks) {
        if (leftPage == null) {
            emptyList()
        } else {
            sourceBlocks.filter { block ->
                block.endChar >= leftPage.startChar &&
                    block.startChar <= leftPage.endChar &&
                    block !is ChapterBlock.Image
            }
        }
    }
    val hasAnyTranslation = remember(matchedBlocks, chapterTranslations) {
        matchedBlocks.any { block ->
            val txt = when (block) {
                is ChapterBlock.Heading -> block.text
                is ChapterBlock.Paragraph -> block.text
                else -> ""
            }
            txt.isNotBlank() && !chapterTranslations[BookTranslationClient.computeSourceHash(txt)].isNullOrBlank()
        }
    }

    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
        ) {
            if (matchedBlocks.isNotEmpty() && !hasAnyTranslation) {
                Surface(
                    color = gutterColor.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isTranslating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "Đang dịch trang này sang tiếng Việt ($engineShortLabel)…",
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryColor
                            )
                        } else {
                            Text(
                                text = "Chưa có bản dịch cho trang này. Chạm giữa màn hình → biểu tượng Dịch để khai báo Google API Key hoặc Gemini Key.",
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryColor
                            )
                        }
                    }
                }
            }

            matchedBlocks.forEach { block ->
                when (block) {
                    is ChapterBlock.Divider -> {
                        HorizontalDivider(
                            color = gutterColor,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }

                    is ChapterBlock.Heading -> {
                        val hash = BookTranslationClient.computeSourceHash(block.text)
                        val translated = chapterTranslations[hash]
                        val scale = when (block.level) {
                            1 -> 1.32f
                            2 -> 1.18f
                            else -> 1.08f
                        }
                        val style = bodyStyle.copy(
                            fontSize = (bodyStyle.fontSize.value * scale).sp,
                            lineHeight = (bodyStyle.fontSize.value * scale * 1.28f).sp,
                            fontWeight = FontWeight.Bold,
                            color = if (translated != null) fgColor else secondaryColor.copy(alpha = 0.65f)
                        )
                        val display = translated ?: if (isTranslating) "…" else block.text
                        Text(
                            text = display,
                            style = style,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = (paragraphSpacingDp + 4).dp)
                                .pointerInput(block.startChar, columnStartXPx, display) {
                                    detectTapGestures(
                                        onTap = { local -> onTapText(columnStartXPx + local.x, null) },
                                        onLongPress = {
                                            if (display.isNotBlank() && display != "…") {
                                                onLongPressText(display.take(400), block.startChar)
                                            }
                                        }
                                    )
                                }
                        )
                    }

                    is ChapterBlock.Paragraph -> {
                        val hash = BookTranslationClient.computeSourceHash(block.text)
                        val translated = chapterTranslations[hash]
                        val startIndentDp = if (block.isQuote) 12.dp else if (block.isListItem) 10.dp else 0.dp
                        val startIndentPx = with(density) { startIndentDp.toPx() }
                        val display = translated ?: if (isTranslating) "Đang dịch…" else ""
                        if (display.isNotEmpty()) {
                            val style = if (translated != null) {
                                bodyStyle.copy(
                                    color = if (block.isQuote) secondaryColor else fgColor,
                                    fontStyle = if (block.isQuote) FontStyle.Italic else FontStyle.Normal
                                )
                            } else {
                                bodyStyle.copy(
                                    color = secondaryColor.copy(alpha = 0.55f),
                                    fontStyle = FontStyle.Italic
                                )
                            }
                            Text(
                                text = display,
                                style = style,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = startIndentDp, bottom = paragraphSpacingDp.dp)
                                    .pointerInput(block.startChar, columnStartXPx, display) {
                                        detectTapGestures(
                                            onTap = { local ->
                                                onTapText(columnStartXPx + startIndentPx + local.x, null)
                                            },
                                            onLongPress = {
                                                if (translated != null && translated.isNotBlank()) {
                                                    onLongPressText(translated.take(400), block.startChar)
                                                }
                                            }
                                        )
                                    }
                            )
                        }
                    }

                    is ChapterBlock.Image -> Unit
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (isTranslating) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(11.dp),
                        strokeWidth = 1.5.dp
                    )
                    Text(
                        text = "Đang dịch…",
                        fontSize = 10.sp,
                        color = secondaryColor.copy(alpha = 0.72f)
                    )
                }
            } else {
                Spacer(Modifier.width(1.dp))
            }
            Text(
                text = "Tiếng Việt · $engineShortLabel",
                fontSize = 11.sp,
                color = secondaryColor.copy(alpha = 0.72f)
            )
        }
    }
}

@Composable
private fun NativePageColumn(
    page: ReaderPage?,
    pageLabel: String,
    baseDir: File,
    columnStartXPx: Int,
    pageWidthPx: Int,
    pageHeightPx: Int,
    secondaryColor: Color,
    gutterColor: Color,
    onTapText: (rootX: Float, highlightId: Long?) -> Unit,
    onLongPressText: (text: String, charOffset: Int) -> Unit,
    onHighlightTap: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            page?.slices?.forEach { slice ->
                when (slice) {
                    is PageSlice.Text -> {
                        val plain = slice.annotated.text
                        val startIndentDp = if (slice.isQuote) 12.dp else if (slice.isListItem) 10.dp else 0.dp
                        val startIndentPx = with(density) { startIndentDp.toPx() }
                        Text(
                            text = slice.annotated,
                            style = slice.style,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = startIndentDp,
                                    bottom = slice.bottomGapDp.dp
                                )
                                .pointerInput(slice.startChar, slice.primaryHighlightId, columnStartXPx) {
                                    detectTapGestures(
                                        onTap = { local ->
                                            onTapText(columnStartXPx + startIndentPx + local.x, slice.primaryHighlightId)
                                        },
                                        onLongPress = {
                                            if (plain.isNotBlank()) {
                                                if (slice.primaryHighlightId != null) {
                                                    onHighlightTap(slice.primaryHighlightId)
                                                } else {
                                                    onLongPressText(plain.take(400), slice.startChar)
                                                }
                                            }
                                        }
                                    )
                                }
                        )
                    }

                    is PageSlice.Divider -> {
                        HorizontalDivider(
                            color = gutterColor,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }

                    is PageSlice.Image -> {
                        val bitmap by produceState<Bitmap?>(
                            initialValue = null,
                            baseDir.path,
                            slice.relativePath,
                            pageWidthPx
                        ) {
                            value = withContext(Dispatchers.IO) {
                                EpubImageCache.load(baseDir, slice.relativePath, pageWidthPx)
                            }
                        }
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap!!.asImageBitmap(),
                                contentDescription = slice.alt,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(with(LocalDensity.current) {
                                        (pageHeightPx * 0.55f).toDp()
                                    })
                                    .padding(vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        if (pageLabel.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    text = pageLabel,
                    fontSize = 11.sp,
                    color = secondaryColor.copy(alpha = 0.72f)
                )
            }
        }
    }
}

private sealed interface NativeChapterLoadState {
    data object Loading : NativeChapterLoadState
    data class Ready(val blocks: List<ChapterBlock>) : NativeChapterLoadState
    data class Error(val message: String) : NativeChapterLoadState
}

private data class ReaderPage(
    val slices: List<PageSlice>,
    val startChar: Int,
    val endChar: Int
)

private sealed interface PageSlice {
    val startChar: Int

    data class Text(
        val annotated: AnnotatedString,
        val style: TextStyle,
        val bottomGapDp: Int,
        val isQuote: Boolean,
        val isListItem: Boolean,
        val primaryHighlightId: Long?,
        override val startChar: Int
    ) : PageSlice

    data class Image(
        val relativePath: String,
        val alt: String,
        override val startChar: Int
    ) : PageSlice

    data class Divider(
        override val startChar: Int
    ) : PageSlice
}

private fun paginateBlocks(
    blocks: List<ChapterBlock>,
    textMeasurer: TextMeasurer,
    bodyStyle: TextStyle,
    fgColor: Color,
    gutterColor: Color,
    highlights: List<Highlight>,
    pageWidthPx: Int,
    pageHeightPx: Int,
    blockSpacingPx: Int,
    paragraphSpacingDp: Int = 12
): List<ReaderPage> {
    val pages = mutableListOf<ReaderPage>()
    val currentSlices = mutableListOf<PageSlice>()
    var usedHeight = 0
    var pageStartChar = blocks.firstOrNull()?.startChar ?: 0
    var pageEndChar = pageStartChar

    fun flushPage() {
        if (currentSlices.isNotEmpty()) {
            pages += ReaderPage(
                slices = currentSlices.toList(),
                startChar = pageStartChar,
                endChar = pageEndChar
            )
            currentSlices.clear()
        }
        usedHeight = 0
    }

    for (block in blocks) {
        when (block) {
            is ChapterBlock.Divider -> {
                val needed = blockSpacingPx * 2 + 4
                if (currentSlices.isNotEmpty() && usedHeight + needed > pageHeightPx) {
                    flushPage()
                    pageStartChar = block.startChar
                }
                if (currentSlices.isEmpty()) pageStartChar = block.startChar
                currentSlices += PageSlice.Divider(startChar = block.startChar)
                usedHeight += needed
                pageEndChar = block.endChar
            }

            is ChapterBlock.Image -> {
                val estHeight = (pageHeightPx * 0.56f).toInt().coerceAtLeast(160)
                if (currentSlices.isNotEmpty() && usedHeight + estHeight > pageHeightPx) {
                    flushPage()
                }
                if (currentSlices.isEmpty()) pageStartChar = block.startChar
                currentSlices += PageSlice.Image(
                    relativePath = block.relativePath,
                    alt = block.alt,
                    startChar = block.startChar
                )
                usedHeight += estHeight + blockSpacingPx
                pageEndChar = block.endChar
            }

            is ChapterBlock.Heading -> {
                val scale = when (block.level) {
                    1 -> 1.42f
                    2 -> 1.26f
                    3 -> 1.14f
                    else -> 1.06f
                }
                val headingStyle = bodyStyle.copy(
                    fontSize = (bodyStyle.fontSize.value * scale).sp,
                    lineHeight = (bodyStyle.fontSize.value * scale * 1.28f).sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Start
                )
                val (annotated, primaryHl) = buildStyledText(
                    raw = block.text,
                    spans = emptyList(),
                    isQuote = false,
                    highlights = highlights,
                    fgColor = fgColor,
                    gutterColor = gutterColor
                )
                val layout = textMeasurer.measure(
                    text = annotated,
                    style = headingStyle,
                    constraints = Constraints(maxWidth = pageWidthPx)
                )
                val needed = layout.size.height + blockSpacingPx
                if (currentSlices.isNotEmpty() && usedHeight + needed > pageHeightPx) {
                    flushPage()
                }
                if (currentSlices.isEmpty()) pageStartChar = block.startChar
                currentSlices += PageSlice.Text(
                    annotated = annotated,
                    style = headingStyle,
                    bottomGapDp = paragraphSpacingDp.coerceAtLeast(6),
                    isQuote = false,
                    isListItem = false,
                    primaryHighlightId = primaryHl,
                    startChar = block.startChar
                )
                usedHeight += needed
                pageEndChar = block.endChar
            }

            is ChapterBlock.Paragraph -> {
                val displayText = if (block.isListItem) "• ${block.text}" else block.text
                val shift = if (block.isListItem) 2 else 0
                val shiftedSpans = if (shift == 0) {
                    block.spans
                } else {
                    block.spans.map { it.copy(start = it.start + shift, end = it.end + shift) }
                }
                val paraStyle = if (block.isQuote) {
                    bodyStyle.copy(fontStyle = FontStyle.Italic, textAlign = TextAlign.Start)
                } else {
                    bodyStyle
                }

                var remainingStart = 0
                val totalLen = displayText.length
                while (remainingStart < totalLen) {
                    val subText = displayText.substring(remainingStart)
                    val subSpans = shiftedSpans.mapNotNull { sp ->
                        val s = (sp.start - remainingStart).coerceAtLeast(0)
                        val e = (sp.end - remainingStart).coerceAtMost(subText.length)
                        if (e > s) TextSpan(s, e, sp.type) else null
                    }
                    val (annotated, primaryHl) = buildStyledText(
                        raw = subText,
                        spans = subSpans,
                        isQuote = block.isQuote,
                        highlights = highlights,
                        fgColor = fgColor,
                        gutterColor = gutterColor
                    )
                    val maxW = if (block.isQuote || block.isListItem) {
                        (pageWidthPx - 24).coerceAtLeast(100)
                    } else {
                        pageWidthPx
                    }
                    val layout = textMeasurer.measure(
                        text = annotated,
                        style = paraStyle,
                        constraints = Constraints(maxWidth = maxW)
                    )
                    val available = pageHeightPx - usedHeight
                    val fullH = layout.size.height

                    if (fullH <= available) {
                        if (currentSlices.isEmpty()) pageStartChar = block.startChar + remainingStart
                        currentSlices += PageSlice.Text(
                            annotated = annotated,
                            style = paraStyle,
                            bottomGapDp = paragraphSpacingDp,
                            isQuote = block.isQuote,
                            isListItem = block.isListItem,
                            primaryHighlightId = primaryHl,
                            startChar = block.startChar + remainingStart
                        )
                        usedHeight += fullH + blockSpacingPx
                        pageEndChar = block.endChar
                        break
                    }

                    // Find last line fitting cleanly inside the remaining height
                    var lastFitLine = -1
                    for (line in 0 until layout.lineCount) {
                        if (layout.getLineBottom(line) <= available) {
                            lastFitLine = line
                        } else {
                            break
                        }
                    }

                    if (lastFitLine >= 0) {
                        val splitEnd = layout.getLineEnd(lastFitLine, visibleEnd = true)
                            .coerceIn(1, subText.length)
                        val headAnnotated = annotated.subSequence(0, splitEnd)
                        if (currentSlices.isEmpty()) pageStartChar = block.startChar + remainingStart
                        currentSlices += PageSlice.Text(
                            annotated = headAnnotated,
                            style = paraStyle,
                            bottomGapDp = 0,
                            isQuote = block.isQuote,
                            isListItem = block.isListItem,
                            primaryHighlightId = primaryHl,
                            startChar = block.startChar + remainingStart
                        )
                        pageEndChar = block.startChar + remainingStart + splitEnd
                        flushPage()
                        remainingStart += splitEnd
                        while (remainingStart < totalLen && displayText[remainingStart].isWhitespace()) {
                            remainingStart++
                        }
                    } else if (currentSlices.isNotEmpty()) {
                        flushPage()
                    } else {
                        // Guard against infinite loop when even 1 line exceeds a tiny pane
                        val splitEnd = layout.getLineEnd(0, visibleEnd = true).coerceIn(1, subText.length)
                        pageStartChar = block.startChar + remainingStart
                        currentSlices += PageSlice.Text(
                            annotated = annotated.subSequence(0, splitEnd),
                            style = paraStyle,
                            bottomGapDp = 0,
                            isQuote = block.isQuote,
                            isListItem = block.isListItem,
                            primaryHighlightId = primaryHl,
                            startChar = block.startChar + remainingStart
                        )
                        pageEndChar = block.startChar + remainingStart + splitEnd
                        flushPage()
                        remainingStart += splitEnd
                    }
                }
            }
        }
    }

    flushPage()
    if (pages.isEmpty()) {
        pages += ReaderPage(emptyList(), 0, 1)
    }
    return pages
}

private fun buildStyledText(
    raw: String,
    spans: List<TextSpan>,
    isQuote: Boolean,
    highlights: List<Highlight>,
    fgColor: Color,
    gutterColor: Color
): Pair<AnnotatedString, Long?> {
    var matchedHighlightId: Long? = null
    val annotated = buildAnnotatedString {
        append(raw)
        if (isQuote) {
            addStyle(SpanStyle(color = fgColor.copy(alpha = 0.9f), background = gutterColor.copy(alpha = 0.2f)), 0, raw.length)
        }
        for (sp in spans) {
            val s = sp.start.coerceIn(0, raw.length)
            val e = sp.end.coerceIn(s, raw.length)
            if (e > s) {
                when (sp.type) {
                    SpanStyleType.BOLD -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), s, e)
                    SpanStyleType.ITALIC -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), s, e)
                }
            }
        }
        for (hl in highlights) {
            val needle = hl.selectedText.trim()
            if (needle.length < 2) continue
            val idx = raw.indexOf(needle, ignoreCase = false).takeIf { it >= 0 }
                ?: raw.indexOf(needle, ignoreCase = true)
            if (idx >= 0) {
                val end = (idx + needle.length).coerceAtMost(raw.length)
                addStyle(
                    SpanStyle(
                        background = Color(android.graphics.Color.parseColor(hl.color.hex)),
                        color = Color(0xFF1C1B1A)
                    ),
                    idx,
                    end
                )
                if (matchedHighlightId == null) matchedHighlightId = hl.id
            }
        }
    }
    return annotated to matchedHighlightId
}

private fun findPageForRatio(pages: List<ReaderPage>, totalChars: Int, ratio: Float): Int {
    if (pages.isEmpty()) return 0
    if (ratio >= 0.99f) return pages.size - 1
    if (ratio <= 0.01f) return 0
    val targetChar = (ratio.coerceIn(0f, 1f) * totalChars).toInt()
    return findPageForChar(pages, targetChar)
}

private fun findPageForChar(pages: List<ReaderPage>, charOffset: Int): Int {
    if (pages.isEmpty()) return 0
    val idx = pages.indexOfFirst { charOffset <= it.endChar }
    return if (idx >= 0) idx else pages.lastIndex
}

private object EpubImageCache {
    private val cache = object : LruCache<String, Bitmap>(max(8 * 1024, (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt())) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun load(baseDir: File, relativePath: String, maxWidthPx: Int): Bitmap? {
        val key = "${baseDir.path}/$relativePath@$maxWidthPx"
        cache.get(key)?.let { if (!it.isRecycled) return it }

        val candidate = runCatching { File(baseDir, relativePath).canonicalFile }.getOrNull() ?: return null
        val prefix = baseDir.path + File.separator
        if (!candidate.path.startsWith(prefix) || !candidate.exists() || candidate.isDirectory) return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(candidate.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxWidthPx.coerceAtLeast(320)) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = runCatching { BitmapFactory.decodeFile(candidate.absolutePath, decodeOpts) }.getOrNull() ?: return null
        cache.put(key, bmp)
        return bmp
    }
}
