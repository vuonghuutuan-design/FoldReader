package com.foldreader.app

import com.foldreader.app.domain.model.FoldPosture
import com.foldreader.app.domain.model.FoldState
import com.foldreader.app.foldable.BookSpineGeometry
import com.foldreader.app.foldable.HingeGestureStateMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoldableReadingTest {

    @Test
    fun `horizontal spread collapses cleanly to single page when disabled`() {
        val metrics = BookSpineGeometry.computeHorizontalSpread(
            totalWidthPx = 1080,
            marginXPx = 32,
            minCenterGapPx = 40,
            extraSeparatingPx = 20,
            foldState = FoldState(posture = FoldPosture.FOLDED_SINGLE),
            enableDualPages = false
        )

        assertFalse(metrics.isDualSpread)
        assertEquals(1080 - 64, metrics.leftPageWidthPx)
        assertEquals(0, metrics.rightPageWidthPx)
        assertEquals(0, metrics.spineGapPx)
    }

    @Test
    fun `horizontal spread aligns left and right pages to physical hinge center`() {
        val fold = FoldState(
            posture = FoldPosture.BOOK_MODE,
            isSeparating = true,
            hingeWidthPx = 44,
            hingeCenterXPx = 1092 // Slightly off-center hinge inside 2184px panel
        )
        val metrics = BookSpineGeometry.computeHorizontalSpread(
            totalWidthPx = 2184,
            marginXPx = 36,
            minCenterGapPx = 36,
            extraSeparatingPx = 16,
            foldState = fold,
            enableDualPages = true
        )

        assertTrue(metrics.isDualSpread)
        assertEquals(60, metrics.spineGapPx)
        assertEquals(1092, metrics.spineCenterXPx)
        assertEquals(1092 - 30 - 36, metrics.leftPageWidthPx)
        assertEquals(2184 - 36 - (1092 + 30), metrics.rightPageWidthPx)
        assertEquals(minOf(metrics.leftPageWidthPx, metrics.rightPageWidthPx), metrics.measurePageWidthPx)
    }

    @Test
    fun `horizontal spread handles asymmetric hinge offset and picks minimum safe measure width`() {
        val fold = FoldState(
            posture = FoldPosture.FLAT_DUAL,
            isSeparating = false,
            hingeWidthPx = 0,
            hingeCenterXPx = 950
        )
        val metrics = BookSpineGeometry.computeHorizontalSpread(
            totalWidthPx = 2000,
            marginXPx = 24,
            minCenterGapPx = 40,
            extraSeparatingPx = 16,
            foldState = fold,
            enableDualPages = true
        )

        assertTrue(metrics.isDualSpread)
        assertEquals(950 - 20 - 24, metrics.leftPageWidthPx)
        assertEquals(2000 - 24 - (950 + 20), metrics.rightPageWidthPx)
        assertTrue(metrics.leftPageWidthPx < metrics.rightPageWidthPx)
        assertEquals(metrics.leftPageWidthPx, metrics.measurePageWidthPx)
    }

    @Test
    fun `tabletop vertical split separates top display and lower desk along horizontal crease`() {
        val fold = FoldState(
            posture = FoldPosture.TABLETOP_FLEX,
            isSeparating = true,
            hingeHeightPx = 32,
            hingeCenterYPx = 920
        )
        val split = BookSpineGeometry.computeTabletopSplit(
            totalHeightPx = 1968,
            foldState = fold
        )

        assertEquals(32, split.creaseGapPx)
        assertEquals(920 - 16, split.topHeightPx)
        assertEquals(1968 - (920 + 16), split.bottomHeightPx)
    }

    @Test
    fun `hinge gesture triggers exactly once on crisp flex-and-open motion`() {
        val sm = HingeGestureStateMachine()

        assertFalse(sm.onAngleSample(176f, 0L))
        assertFalse(sm.onAngleSample(158f, 120L))
        assertFalse(sm.onAngleSample(142f, 260L))
        assertFalse(sm.onAngleSample(152f, 450L))
        assertTrue(sm.onAngleSample(171f, 620L))

        // Immediate follow-up jitter within 900ms cooldown must be ignored
        assertFalse(sm.onAngleSample(140f, 900L))
        assertFalse(sm.onAngleSample(175f, 1100L))
    }

    @Test
    fun `hinge gesture never misfires when resting stationary in Book Mode`() {
        val sm = HingeGestureStateMachine()

        assertFalse(sm.onAngleSample(175f, 0L))
        assertFalse(sm.onAngleSample(132f, 200L))
        // User holds half-folded Book Mode for > 1.3s then later flattens out
        assertFalse(sm.onAngleSample(135f, 1800L))
        assertFalse(sm.onAngleSample(174f, 2000L))
    }

    @Test
    fun `hinge gesture disarms cleanly when device folds shut`() {
        val sm = HingeGestureStateMachine()

        assertFalse(sm.onAngleSample(178f, 0L))
        assertFalse(sm.onAngleSample(140f, 200L))
        assertFalse(sm.onAngleSample(45f, 420L)) // Closed toward cover screen
        assertFalse(sm.onAngleSample(176f, 800L))
    }
}
