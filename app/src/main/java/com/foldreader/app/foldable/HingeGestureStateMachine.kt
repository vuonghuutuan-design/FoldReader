package com.foldreader.app.foldable

/**
 * Pure-Kotlin state machine detecting deliberate quick "flex-and-open" hinge gestures
 * (from flat >= 162 deg, dipping below 150 deg, and snapping back >= 162 deg within 1.3s)
 * to flip pages hands-free without accidentally misfiring when stationary in Book Mode.
 */
class HingeGestureStateMachine(
    private val openThresholdDeg: Float = 162f,
    private val flexDipThresholdDeg: Float = 148f,
    private val maxGestureDurationMs: Long = 1300L,
    private val cooldownMs: Long = 900L
) {
    private var armed = false
    private var dipStartedAtMs = 0L
    private var sawDip = false
    private var lastTriggerAtMs = Long.MIN_VALUE / 2

    fun reset() {
        armed = false
        sawDip = false
        dipStartedAtMs = 0L
    }

    /**
     * Feed the current hinge angle (0..180 degrees) and monotonic timestamp (ms).
     * Returns true exactly once when a crisp flex-and-return page-turn gesture completes.
     */
    fun onAngleSample(angleDeg: Float, timestampMs: Long): Boolean {
        if (angleDeg.isNaN() || angleDeg < 0f || angleDeg > 180f) return false

        if (timestampMs - lastTriggerAtMs < cooldownMs) {
            return false
        }

        if (!armed) {
            if (angleDeg >= openThresholdDeg) {
                armed = true
                sawDip = false
            }
            return false
        }

        if (!sawDip) {
            if (angleDeg <= flexDipThresholdDeg) {
                sawDip = true
                dipStartedAtMs = timestampMs
            } else if (angleDeg < 90f) {
                // Closing the phone to cover screen cancels gesture
                armed = false
            }
            return false
        }

        // Currently in dip state: check timeout or fold shut
        if (timestampMs - dipStartedAtMs > maxGestureDurationMs || angleDeg < 85f) {
            // User settled into Book Mode or closed the cover screen -> disarm without misfire
            armed = false
            sawDip = false
            return false
        }

        if (angleDeg >= openThresholdDeg) {
            armed = true
            sawDip = false
            lastTriggerAtMs = timestampMs
            return true
        }

        return false
    }
}
