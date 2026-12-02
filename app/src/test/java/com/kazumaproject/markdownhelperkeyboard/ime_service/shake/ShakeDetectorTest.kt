package com.kazumaproject.markdownhelperkeyboard.ime_service.shake

import org.junit.Assert.*
import org.junit.Test

class ShakeDetectorTest {
    @Test fun gravitySlowRotationAndSingleSpikesDoNotTrigger() {
        val detector = ShakeDetector()
        assertFalse(detector.sample(0f, 0f, 9.80665f, 0, 12))
        assertFalse(detector.sample(9.80665f, 0f, 0f, 20_000_000, 12))
        assertFalse(detector.sample(0f, 30f, 0f, 40_000_000, 12))
        assertFalse(detector.sample(0f, 9.80665f, 0f, 60_000_000, 12))
        assertFalse(detector.sample(0f, 30f, 0f, 80_000_000, 12))
    }

    @Test fun sustainedImpulseHasCooldownAndUsesCurrentThreshold() {
        val detector = ShakeDetector()
        assertFalse(detector.sample(0f, 0f, 9.8f, 0, 12))
        assertFalse(detector.sample(0f, 0f, 30f, 20_000_000, 12))
        assertTrue(detector.sample(0f, 0f, 30f, 60_000_000, 12))
        for (i in 1..9) assertFalse(detector.sample(30f, 0f, 0f, 60_000_000L + i * 100_000_000L, 12))
        assertFalse(detector.sample(30f, 0f, 0f, 1_060_000_000, 30))
        assertFalse(detector.sample(30f, 0f, 0f, 1_080_000_000, 12))
        assertTrue(detector.sample(30f, 0f, 0f, 1_120_000_000, 12))
    }

    @Test fun resetAndSamplingGapsDiscardOldImpulses() {
        val detector = ShakeDetector()
        detector.sample(0f, 0f, 9.8f, 0, 12)
        detector.sample(30f, 0f, 0f, 20_000_000, 12)
        assertFalse(detector.sample(30f, 0f, 0f, 500_000_000, 12))
        detector.reset()
        assertFalse(detector.sample(30f, 0f, 0f, 520_000_000, 12))
        assertFalse(detector.sample(Float.NaN, 0f, 0f, 540_000_000, 12))
    }
}
