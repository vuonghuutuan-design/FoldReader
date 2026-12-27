package com.foldreader.app.foldable

import com.foldreader.app.domain.model.FoldState
import kotlin.math.min

/**
 * Pure-Kotlin physical book-spine geometry calculator for foldable displays (Galaxy Z Fold 7).
 *
 * Aligns left/right spread pages symmetrically around the device's physical crease
 * ([FoldState.hingeCenterXPx]) when unfolded, and separates upper/lower panes cleanly
 * around [FoldState.hingeCenterYPx] in Tabletop Flex mode.
 */
object BookSpineGeometry {

    data class HorizontalSpreadMetrics(
        val isDualSpread: Boolean,
        val leftPageWidthPx: Int,
        val rightPageWidthPx: Int,
        val measurePageWidthPx: Int,
        val spineGapPx: Int,
        val spineCenterXPx: Int
    )

    data class VerticalSplitMetrics(
        val topHeightPx: Int,
        val bottomHeightPx: Int,
        val creaseGapPx: Int
    )

    fun computeHorizontalSpread(
        totalWidthPx: Int,
        marginXPx: Int,
        minCenterGapPx: Int,
        extraSeparatingPx: Int,
        foldState: FoldState,
        enableDualPages: Boolean
    ): HorizontalSpreadMetrics {
        val safeTotal = totalWidthPx.coerceAtLeast(160)
        if (!enableDualPages) {
            val singleW = (safeTotal - marginXPx * 2).coerceAtLeast(120)
            return HorizontalSpreadMetrics(
                isDualSpread = false,
                leftPageWidthPx = singleW,
                rightPageWidthPx = 0,
                measurePageWidthPx = singleW,
                spineGapPx = 0,
                spineCenterXPx = safeTotal / 2
            )
        }

        val effectiveGap = maxOf(
            minCenterGapPx,
            if (foldState.isSeparating) foldState.hingeWidthPx + extraSeparatingPx else foldState.hingeWidthPx
        ).coerceIn(16, safeTotal / 3)

        val validHingeCenter = foldState.hingeCenterXPx in (marginXPx + 120)..(safeTotal - marginXPx - 120)
        val spineCenter = if (validHingeCenter) foldState.hingeCenterXPx else safeTotal / 2

        val leftW = (spineCenter - effectiveGap / 2 - marginXPx).coerceAtLeast(120)
        val rightW = (safeTotal - marginXPx - (spineCenter + effectiveGap / 2)).coerceAtLeast(120)
        val uniformMeasureW = min(leftW, rightW)

        return HorizontalSpreadMetrics(
            isDualSpread = true,
            leftPageWidthPx = leftW,
            rightPageWidthPx = rightW,
            measurePageWidthPx = uniformMeasureW,
            spineGapPx = effectiveGap,
            spineCenterXPx = spineCenter
        )
    }

    fun computeTabletopSplit(
        totalHeightPx: Int,
        foldState: FoldState
    ): VerticalSplitMetrics {
        val safeTotal = totalHeightPx.coerceAtLeast(240)
        val creaseGap = if (foldState.isSeparating) foldState.hingeHeightPx.coerceAtLeast(12) else 12
        val validY = foldState.hingeCenterYPx in 120..(safeTotal - 120)
        val centerY = if (validY) foldState.hingeCenterYPx else safeTotal / 2
        val topH = (centerY - creaseGap / 2).coerceAtLeast(100)
        val bottomH = (safeTotal - (centerY + creaseGap / 2)).coerceAtLeast(100)
        return VerticalSplitMetrics(
            topHeightPx = topH,
            bottomHeightPx = bottomH,
            creaseGapPx = creaseGap
        )
    }
}
