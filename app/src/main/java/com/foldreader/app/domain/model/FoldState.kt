package com.foldreader.app.domain.model

/**
 * Hardware posture derived from Jetpack WindowManager for Galaxy Z Fold 7:
 * - FOLDED_SINGLE: Cover screen (6.5", 21:9) or narrow split-screen window.
 * - FLAT_DUAL: Inner screen (8.0", ~1.11:1) opened flat — renders 2-page spread.
 * - BOOK_MODE: Half-opened vertically (hinge runs top-to-bottom like a physical book spine).
 * - TABLETOP_FLEX: Half-opened horizontally (top half content, bottom half controls/TOC).
 */
enum class FoldPosture {
    FOLDED_SINGLE,
    FLAT_DUAL,
    BOOK_MODE,
    TABLETOP_FLEX
}

data class FoldState(
    val posture: FoldPosture = FoldPosture.FOLDED_SINGLE,
    val screenWidthDp: Int = 412,
    val screenHeightDp: Int = 915,
    val hingeWidthPx: Int = 0,
    val hingeHeightPx: Int = 0,
    val hingeCenterXPx: Int = 0,
    val hingeCenterYPx: Int = 0,
    val isSeparating: Boolean = false
) {
    val isWideInnerDisplay: Boolean
        get() = posture == FoldPosture.FLAT_DUAL || posture == FoldPosture.BOOK_MODE

    val supportsDualPageSpread: Boolean
        get() = (posture == FoldPosture.FLAT_DUAL || posture == FoldPosture.BOOK_MODE) &&
            screenWidthDp >= 600

    val isTableTopFlex: Boolean
        get() = posture == FoldPosture.TABLETOP_FLEX
}
