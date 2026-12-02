package com.kazumaproject.markdownhelperkeyboard.ime_service.shake

import kotlin.math.sqrt

/** Acceleration above gravity, in m/s². Requires a sustained impulse, then a cooldown. */
internal class ShakeDetector {
    private var firstPeak: Long? = null
    private var lastShake: Long? = null
    private var lastSample: Long? = null

    fun reset() {
        firstPeak = null
        lastShake = null
        lastSample = null
    }

    fun sample(x: Float, y: Float, z: Float, timeNanos: Long, threshold: Int): Boolean {
        if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return false
        val previous = lastSample
        lastSample = timeNanos
        if (previous == null || timeNanos <= previous || timeNanos - previous > 250_000_000L) {
            firstPeak = null
            return false
        }
        if (lastShake?.let { timeNanos - it < 1_000_000_000L } == true) return false
        val acceleration = kotlin.math.abs(sqrt(x * x + y * y + z * z) - 9.80665f)
        if (acceleration < threshold) {
            firstPeak = null
            return false
        }
        val first = firstPeak
        if (first == null) {
            firstPeak = timeNanos
            return false
        }
        if (timeNanos - first < 40_000_000L) return false
        firstPeak = null
        lastShake = timeNanos
        return true
    }
}
