package com.gogogo.appgo.domain.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SafetyCheckInTimerTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val baseNow = ZonedDateTime.of(2026, 12, 27, 14, 0, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun startClampsDurationAndTrimsNote() {
        val tooShort = SafetyCheckInTimer.start(baseNow, durationMinutes = 5, note = "  Xiangshan loop  ")
        assertTrue(tooShort.active)
        assertEquals(baseNow + 15L * 60_000L, tooShort.targetEpochMillis)
        assertEquals("Xiangshan loop", tooShort.note)

        val tooLong = SafetyCheckInTimer.start(baseNow, durationMinutes = 5000)
        assertEquals(baseNow + 24L * 60L * 60_000L, tooLong.targetEpochMillis)
    }

    @Test
    fun statusTransitionsFromActiveToWarningToOverdue() {
        val state = SafetyCheckInTimer.start(baseNow, durationMinutes = 60)
        assertEquals(SafetyCheckInStatus.ACTIVE, SafetyCheckInTimer.status(state, baseNow + 30L * 60_000L))
        assertEquals(SafetyCheckInStatus.WARNING, SafetyCheckInTimer.status(state, baseNow + 45L * 60_000L))
        assertEquals(SafetyCheckInStatus.WARNING, SafetyCheckInTimer.status(state, baseNow + 59L * 60_000L))
        assertEquals(SafetyCheckInStatus.OVERDUE, SafetyCheckInTimer.status(state, baseNow + 60L * 60_000L))
        assertEquals(SafetyCheckInStatus.OVERDUE, SafetyCheckInTimer.status(state, baseNow + 70L * 60_000L))
        assertEquals(SafetyCheckInStatus.INACTIVE, SafetyCheckInTimer.status(SafetyCheckInTimer.cancel(), baseNow))
    }

    @Test
    fun extendAddsFromTargetWhenActiveAndFromNowWhenOverdue() {
        val state = SafetyCheckInTimer.start(baseNow, durationMinutes = 60)
        val extendedActive = SafetyCheckInTimer.extend(state, baseNow + 10L * 60_000L, addMinutes = 30)
        assertEquals(baseNow + 90L * 60_000L, extendedActive.targetEpochMillis)

        val overdueNow = baseNow + 80L * 60_000L
        val extendedOverdue = SafetyCheckInTimer.extend(state, overdueNow, addMinutes = 30)
        assertEquals(overdueNow + 30L * 60_000L, extendedOverdue.targetEpochMillis)
    }

    @Test
    fun formatCountdownHandlesPositiveAndOverdue() {
        assertEquals("02:05:09", SafetyCheckInTimer.formatCountdown((2 * 3600 + 5 * 60 + 9) * 1000L))
        assertEquals("+00:12:34", SafetyCheckInTimer.formatCountdown(-(12 * 60 + 34) * 1000L))
        assertEquals("00:00:00", SafetyCheckInTimer.formatCountdown(0L))
    }

    @Test
    fun formatTargetClockShowsDateOnlyWhenDifferentDay() {
        val sameDay = baseNow + 2L * 3600_000L
        assertEquals("16:00", SafetyCheckInTimer.formatTargetClock(sameDay, baseNow, zone))

        val nextDay = baseNow + 12L * 3600_000L
        assertEquals("12-28 02:00", SafetyCheckInTimer.formatTargetClock(nextDay, baseNow, zone))
    }

    @Test
    fun formatSafeCheckInMessageIncludesNoteAndLocale() {
        val zh = SafetyCheckInTimer.formatSafeCheckInMessage("香山环线", baseNow, isZh = true, zoneId = zone)
        assertTrue(zh.contains("平安报备"))
        assertTrue(zh.contains("香山环线"))
        assertTrue(zh.contains("2026-12-27 14:00"))

        val en = SafetyCheckInTimer.formatSafeCheckInMessage("Ridge Loop", baseNow, isZh = false, zoneId = zone)
        assertTrue(en.contains("Safety Check-in"))
        assertTrue(en.contains("Ridge Loop"))
        assertTrue(en.contains("2026-12-27 14:00"))

        val empty = SafetyCheckInTimer.cancel()
        assertFalse(empty.active)
    }
}
