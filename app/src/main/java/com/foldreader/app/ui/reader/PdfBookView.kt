package com.foldreader.app.ui.reader

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.foldreader.app.domain.model.BookContent
import com.foldreader.app.domain.model.FoldState
import com.foldreader.app.domain.model.PdfFitMode
import com.foldreader.app.domain.model.ReaderTheme
import com.foldreader.app.domain.model.ReadingPreferences
import com.foldreader.app.foldable.BookSpineGeometry
import com.foldreader.app.parser.pdf.PdfPageRenderer
import com.foldreader.app.tts.PageTurnSound
import com.foldreader.app.tts.VolumeKeyBridge
import kotlinx.coroutines.launch

/**
 * Native PDF reader built on Android [PdfRenderer]:
 * - Cover screen (6.5", 21:9) or Split Workspace: single page
 * - Inner screen (8.0", ~1.11:1): two-page spread aligned around [FoldState.hingeCenterXPx]
 *   with paper spine gradient and 3D physical page-flip motion
 * - Supports Fit Page / Fit Width, white-margin crop, zoom/pan, volume keys, and 7 eye-care themes
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PdfBookView(
    content: BookContent.Pdf,
    pageIndex: Int,
    foldState: FoldState,
    preferences: ReadingPreferences,
    onPageChanged: (Int) -> Unit,
    onCenterTap: () -> Unit,
    modifier: Modifier = Modifier,
    forceSinglePage: Boolean = false,
    externalPageNavSeq: Int = 0,
    externalPageNavDir: Int = 0
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val renderer = remember(content.filePath) { PdfPageRenderer(content.filePath) }
    DisposableEffect(renderer) {
        onDispose { renderer.close() }
    }

    val useDualPage = !forceSinglePage &&
        foldState.supportsDualPageSpread &&
        preferences.forceDualPageOnInner &&
        renderer.pageCount > 1
    val step = if (useDualPage) 2 else 1
    val leftPageIndex = if (useDualPage) {
        (pageIndex / 2) * 2
    } else {
        pageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
    }
    val rightPageIndex = if (useDualPage && leftPageIndex + 1 < renderer.pageCount) {
        leftPageIndex + 1
    } else {
        null
    }

    val isFitWidth = preferences.pdfFitMode == PdfFitMode.FIT_WIDTH
    val scrollState = rememberScrollState()
    LaunchedEffect(leftPageIndex, useDualPage, isFitWidth) {
        if (isFitWidth) scrollState.scrollTo(0)
    }

    var scale by remember(leftPageIndex, useDualPage, isFitWidth) { mutableFloatStateOf(1f) }
    var offset by remember(leftPageIndex, useDualPage, isFitWidth) { mutableStateOf(Offset.Zero) }
    var dragDeltaPx by remember { mutableFloatStateOf(0f) }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val newScale = (scale * zoomChange).coerceIn(1f, 3.5f)
        scale = newScale
        offset = if (newScale > 1.02f) offset + panChange else Offset.Zero
    }

    val latestOnPageChanged by rememberUpdatedState(onPageChanged)

    fun turnNext() {
        val next = leftPageIndex + step
        if (next < renderer.pageCount) {
            if (preferences.pageTurnSoundEnabled) {
                coroutineScope.launch { PageTurnSound.play(context, VolumeKeyBridge.isTtsSpeaking) }
            }
            latestOnPageChanged(next)
        }
    }

    fun turnPrev() {
        val prev = (leftPageIndex - step).coerceAtLeast(0)
        if (prev != leftPageIndex) {
            if (preferences.pageTurnSoundEnabled) {
                coroutineScope.launch { PageTurnSound.play(context, VolumeKeyBridge.isTtsSpeaking) }
            }
            latestOnPageChanged(prev)
        }
    }

    LaunchedEffect(externalPageNavSeq) {
        if (externalPageNavSeq > 0) {
            if (externalPageNavDir > 0) turnNext()
            else if (externalPageNavDir < 0) turnPrev()
        }
    }

    DisposableEffect(preferences.volumeKeysTurnPage, leftPageIndex, step, renderer.pageCount) {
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

    val density = LocalDensity.current
    val bgColor = Color(android.graphics.Color.parseColor(preferences.theme.backgroundHex))
    val gutterColor = Color(android.graphics.Color.parseColor(preferences.theme.gutterHex))
    val pageFilter = remember(preferences.theme) {
        when (preferences.theme) {
            ReaderTheme.LIGHT -> null
            ReaderTheme.EINK -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        0.93f, 0f, 0f, 0f, 6f,
                        0f, 0.93f, 0f, 0f, 6f,
                        0f, 0f, 0.90f, 0f, 6f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            ReaderTheme.SEPIA -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        0.96f, 0f, 0f, 0f, 0f,
                        0f, 0.91f, 0f, 0f, 0f,
                        0f, 0f, 0.80f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            ReaderTheme.MINT -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        0.86f, 0f, 0f, 0f, 0f,
                        0f, 0.92f, 0f, 0f, 0f,
                        0f, 0f, 0.84f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            ReaderTheme.TWILIGHT -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        -0.78f, 0f, 0f, 0f, 214f,
                        0f, -0.76f, 0f, 0f, 217f,
                        0f, 0f, -0.72f, 0f, 223f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            ReaderTheme.AMOLED_DARK -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        -0.88f, 0f, 0f, 0f, 224f,
                        0f, -0.86f, 0f, 0f, 220f,
                        0f, 0f, -0.82f, 0f, 212f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            ReaderTheme.WARM_NIGHT -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        -0.82f, 0f, 0f, 0f, 225f,
                        0f, -0.78f, 0f, 0f, 200f,
                        0f, 0f, -0.70f, 0f, 168f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .transformable(state = transformState, canPan = { scale > 1.02f })
            .pointerInput(leftPageIndex, step, renderer.pageCount) {
                detectTapGestures { tap ->
                    val ratio = tap.x / size.width.coerceAtLeast(1)
                    when {
                        ratio < 0.28f -> turnPrev()
                        ratio > 0.72f -> turnNext()
                        else -> onCenterTap()
                    }
                }
            }
            .pointerInput(leftPageIndex, step, renderer.pageCount, scale) {
                if (scale > 1.05f) return@pointerInput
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
        val horizontalEdge = if (preferences.immersiveMode) 0.dp else 4.dp
        val verticalEdge = if (preferences.immersiveMode) 0.dp else 6.dp
        val totalWidthPx = with(density) { maxWidth.toPx().toInt() }.coerceAtLeast(160)
        val edgePx = with(density) { horizontalEdge.toPx().toInt() }
        val spread = BookSpineGeometry.computeHorizontalSpread(
            totalWidthPx = totalWidthPx,
            marginXPx = edgePx,
            minCenterGapPx = with(density) { (if (preferences.immersiveMode) 8.dp else 14.dp).toPx().toInt() },
            extraSeparatingPx = with(density) { 12.dp.toPx().toInt() },
            foldState = foldState,
            enableDualPages = useDualPage
        )

        var leftBitmap by remember { mutableStateOf<Bitmap?>(null) }
        var rightBitmap by remember { mutableStateOf<Bitmap?>(null) }

        LaunchedEffect(leftPageIndex, rightPageIndex, spread.measurePageWidthPx, preferences.autoCropPdfMargins) {
            leftBitmap = renderer.renderPage(
                pageIndex = leftPageIndex,
                targetWidthPx = spread.leftPageWidthPx.coerceAtLeast(320),
                cropMargins = preferences.autoCropPdfMargins
            )
            rightBitmap = rightPageIndex?.let {
                renderer.renderPage(
                    pageIndex = it,
                    targetWidthPx = spread.rightPageWidthPx.coerceAtLeast(320),
                    cropMargins = preferences.autoCropPdfMargins
                )
            }
        }

        if (leftBitmap == null) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        } else {
            val dragFrac = (dragDeltaPx / totalWidthPx.toFloat().coerceAtLeast(1f)).coerceIn(-1f, 1f)
            val rowModifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isFitWidth) {
                        Modifier.verticalScroll(scrollState)
                    } else {
                        Modifier.fillMaxHeight()
                    }
                )
                .padding(horizontal = horizontalEdge, vertical = verticalEdge)
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )

            val scaleMode = if (isFitWidth) ContentScale.FillWidth else ContentScale.Fit

            PhysicalPageTurnContainer(
                pageKey = leftPageIndex,
                enabled = preferences.pageFlipAnimationEnabled && scale <= 1.05f,
                interactiveDragFraction = dragFrac,
                isDualSpread = useDualPage,
                modifier = Modifier.fillMaxSize()
            ) {
                Row(
                    modifier = rowModifier,
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = if (isFitWidth) Alignment.Top else Alignment.CenterVertically
                ) {
                    val leftImageModifier = if (useDualPage) {
                        Modifier.width(with(density) { spread.leftPageWidthPx.toDp() }).let {
                            if (isFitWidth) it else it.fillMaxHeight()
                        }
                    } else {
                        Modifier.weight(1f).let { if (isFitWidth) it else it.fillMaxHeight() }
                    }
                    Image(
                        bitmap = leftBitmap!!.asImageBitmap(),
                        contentDescription = "Trang ${leftPageIndex + 1}",
                        modifier = leftImageModifier,
                        contentScale = scaleMode,
                        colorFilter = pageFilter
                    )
                    if (useDualPage && rightBitmap != null) {
                        Spacer(Modifier.width(with(density) { spread.spineGapPx.toDp() }))
                        val rightImageModifier = Modifier
                            .width(with(density) { spread.rightPageWidthPx.toDp() })
                            .let { if (isFitWidth) it else it.fillMaxHeight() }
                        Image(
                            bitmap = rightBitmap!!.asImageBitmap(),
                            contentDescription = "Trang ${(rightPageIndex ?: leftPageIndex) + 1}",
                            modifier = rightImageModifier,
                            contentScale = scaleMode,
                            colorFilter = pageFilter
                        )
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
