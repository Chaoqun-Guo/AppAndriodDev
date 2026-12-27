package com.gogogo.appgo.domain.replay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackReplayControllerTest {

    @Test
    fun nextSpeedCyclesThroughOptions() {
        assertEquals(2, TrackReplayController.nextSpeed(1))
        assertEquals(4, TrackReplayController.nextSpeed(2))
        assertEquals(8, TrackReplayController.nextSpeed(4))
        assertEquals(1, TrackReplayController.nextSpeed(8))
        assertEquals(1, TrackReplayController.nextSpeed(99))
    }

    @Test
    fun advanceFractionScalesBySpeedAndClampsAtEnd() {
        val (mid, done1) = TrackReplayController.advanceFraction(
            currentFraction = 0.0f,
            deltaMillis = 6_000L,
            speedMultiplier = 2,
            baseDurationMillis = 24_000L,
        )
        assertEquals(0.5f, mid, 0.001f)
        assertFalse(done1)

        val (end, done2) = TrackReplayController.advanceFraction(
            currentFraction = 0.9f,
            deltaMillis = 6_000L,
            speedMultiplier = 4,
            baseDurationMillis = 24_000L,
        )
        assertEquals(1.0f, end, 0.0001f)
        assertTrue(done2)
    }

    @Test
    fun zeroOrNegativeDeltaDoesNotMoveCursor() {
        val (pos, done) = TrackReplayController.advanceFraction(0.35f, 0L, 4)
        assertEquals(0.35f, pos, 0.0001f)
        assertFalse(done)
    }
}
