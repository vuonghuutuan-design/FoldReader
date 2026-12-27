package com.foldreader.app.foldable

import android.app.Activity
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowLayoutInfo
import androidx.window.layout.WindowMetricsCalculator
import com.foldreader.app.domain.model.FoldPosture
import com.foldreader.app.domain.model.FoldState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Translates Jetpack WindowManager [WindowLayoutInfo] into [FoldState] tailored for Z Fold 7:
 * - Cover screen (6.5", 21:9, < 600dp wide) -> [FoldPosture.FOLDED_SINGLE]
 * - Inner screen (8.0", ~1.11:1, >= 600dp wide, flat) -> [FoldPosture.FLAT_DUAL]
 * - Half-opened vertical hinge -> [FoldPosture.BOOK_MODE]
 * - Half-opened horizontal hinge -> [FoldPosture.TABLETOP_FLEX]
 */
object FoldableStateObserver {

    fun observe(activity: Activity): Flow<FoldState> {
        return WindowInfoTracker.getOrCreate(activity)
            .windowLayoutInfo(activity)
            .map { layoutInfo ->
                mapToFoldState(activity, layoutInfo)
            }
    }

    private fun mapToFoldState(activity: Activity, layoutInfo: WindowLayoutInfo): FoldState {
        val bounds = WindowMetricsCalculator.getOrCreate()
            .computeCurrentWindowMetrics(activity)
            .bounds
        val density = activity.resources.displayMetrics.density.coerceAtLeast(1f)
        val widthDp = (bounds.width() / density).toInt()
        val heightDp = (bounds.height() / density).toInt()

        val foldingFeature = layoutInfo.displayFeatures
            .filterIsInstance<FoldingFeature>()
            .firstOrNull()

        if (foldingFeature == null) {
            val posture = if (widthDp >= 600) FoldPosture.FLAT_DUAL else FoldPosture.FOLDED_SINGLE
            return FoldState(
                posture = posture,
                screenWidthDp = widthDp,
                screenHeightDp = heightDp
            )
        }

        val foldBounds = foldingFeature.bounds
        val isVertical = foldingFeature.orientation == FoldingFeature.Orientation.VERTICAL
        val isHalfOpened = foldingFeature.state == FoldingFeature.State.HALF_OPENED

        val posture = when {
            isHalfOpened && isVertical -> FoldPosture.BOOK_MODE
            isHalfOpened && !isVertical -> FoldPosture.TABLETOP_FLEX
            widthDp >= 600 -> FoldPosture.FLAT_DUAL
            else -> FoldPosture.FOLDED_SINGLE
        }

        return FoldState(
            posture = posture,
            screenWidthDp = widthDp,
            screenHeightDp = heightDp,
            hingeWidthPx = foldBounds.width(),
            hingeHeightPx = foldBounds.height(),
            hingeCenterXPx = foldBounds.centerX(),
            hingeCenterYPx = foldBounds.centerY(),
            isSeparating = foldingFeature.isSeparating
        )
    }
}
