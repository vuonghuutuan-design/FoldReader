package com.foldreader.app.ui.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.foldreader.app.domain.model.FoldPosture
import com.foldreader.app.domain.model.FoldState

/**
 * Draws realistic paper book-spine gutter shading directly centered on the Z Fold 7 crease
 * ([spineCenterXPx]). Deepens slightly in [FoldPosture.BOOK_MODE] when physically curved like a book.
 */
@Composable
internal fun PaperBookSpineOverlay(
    spineCenterXPx: Int,
    spineGapPx: Int,
    foldState: FoldState,
    isDarkTheme: Boolean,
    gutterColor: Color,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val shadowWidthDp = with(density) { (spineGapPx.coerceAtLeast(18) + 28).toDp() }
    val shadowWidthPx = with(density) { shadowWidthDp.toPx().toInt() }
    val startOffsetPx = (spineCenterXPx - shadowWidthPx / 2).coerceAtLeast(0)

    val depthBoost = if (foldState.posture == FoldPosture.BOOK_MODE) 1.45f else 1.0f
    val maxAlpha = (if (isDarkTheme) 0.34f else 0.14f) * depthBoost
    val midAlpha = maxAlpha * 0.55f
    val tint = if (isDarkTheme) Color.Black else Color(0xFF2B1D0E)

    Box(
        modifier = modifier
            .offset { IntOffset(startOffsetPx, 0) }
            .width(shadowWidthDp)
            .fillMaxHeight()
            .background(
                Brush.horizontalGradient(
                    0.00f to Color.Transparent,
                    0.26f to tint.copy(alpha = midAlpha * 0.35f),
                    0.44f to tint.copy(alpha = midAlpha),
                    0.50f to tint.copy(alpha = maxAlpha),
                    0.56f to tint.copy(alpha = midAlpha),
                    0.74f to tint.copy(alpha = midAlpha * 0.35f),
                    1.00f to Color.Transparent
                )
            )
    ) {
        Box(
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.Center)
                .fillMaxHeight()
                .width(1.dp)
                .background(gutterColor.copy(alpha = 0.85f))
        )
    }
}

/**
 * Wraps the current page / spread content with subtle 3D perspective page-flip motion and
 * dynamic fold shadow on turn + real-time interactive drag tilt.
 */
@Composable
internal fun PhysicalPageTurnContainer(
    pageKey: Int,
    enabled: Boolean,
    interactiveDragFraction: Float, // -1f..1f while user drags horizontally
    isDualSpread: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current.density
    var previousKey by remember { mutableIntStateOf(pageKey) }
    var flipSign by remember { mutableIntStateOf(1) } // +1 next page, -1 prev page
    val anim = remember { Animatable(1f) }

    LaunchedEffect(pageKey, enabled) {
        if (!enabled) {
            previousKey = pageKey
            anim.snapTo(1f)
            return@LaunchedEffect
        }
        if (pageKey != previousKey) {
            flipSign = if (pageKey > previousKey) 1 else -1
            previousKey = pageKey
            anim.snapTo(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
            )
        }
    }

    val dragRot = if (enabled) (interactiveDragFraction * 20f).coerceIn(-22f, 22f) else 0f
    val animProgress = anim.value
    val turnRot = if (enabled && animProgress < 1f) {
        val baseAngle = if (isDualSpread) 16f else 22f
        val eased = (1f - animProgress)
        if (flipSign > 0) eased * baseAngle else -eased * baseAngle
    } else 0f

    val totalRotation = dragRot + turnRot
    val foldShadowAlpha = ((kotlin.math.abs(totalRotation) / 24f) * 0.18f).coerceIn(0f, 0.22f)
    val pivot = when {
        isDualSpread -> TransformOrigin(0.5f, 0.5f)
        totalRotation < 0f -> TransformOrigin(0f, 0.5f)
        else -> TransformOrigin(1f, 0.5f)
    }

    Box(
        modifier = modifier.graphicsLayer {
            cameraDistance = 16f * density
            rotationY = totalRotation
            transformOrigin = pivot
        }
    ) {
        content()
        if (foldShadowAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = foldShadowAlpha))
            )
        }
    }
}
