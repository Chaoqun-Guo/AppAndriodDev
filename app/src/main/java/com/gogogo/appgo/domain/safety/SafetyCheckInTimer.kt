package com.gogogo.appgo.domain.safety

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

enum class SafetyCheckInStatus {
    INACTIVE,
    ACTIVE,
    WARNING,
    OVERDUE,
}

data class SafetyCheckInState(
    val active: Boolean = false,
    val startedEpochMillis: Long = 0L,
    val targetEpochMillis: Long = 0L,
    val note: String = "",
)

/**
 * Pure offline overdue-return safety check-in timer logic.
 * Zero network or Android framework dependencies so all transitions are JVM unit-tested.
 */
object SafetyCheckInTimer {
    const val MIN_DURATION_MINUTES = 15
    const val MAX_DURATION_MINUTES = 24 * 60
    const val WARNING_WINDOW_MILLIS = 15L * 60L * 1000L

    private val clockFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val nextDayFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.US)
    private val fullTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)

    fun start(
        nowMillis: Long,
        durationMinutes: Int,
        note: String = "",
    ): SafetyCheckInState {
        val clamped = durationMinutes.coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES)
        val durationMs = clamped.toLong() * 60L * 1000L
        return SafetyCheckInState(
            active = true,
            startedEpochMillis = nowMillis,
            targetEpochMillis = nowMillis + durationMs,
            note = note.trim().take(80),
        )
    }

    fun extend(
        state: SafetyCheckInState,
        nowMillis: Long,
        addMinutes: Int,
    ): SafetyCheckInState {
        if (!state.active || addMinutes <= 0) return state
        val baseMillis = maxOf(state.targetEpochMillis, nowMillis)
        val maxTarget = nowMillis + MAX_DURATION_MINUTES.toLong() * 60L * 1000L
        val nextTarget = (baseMillis + addMinutes.toLong() * 60L * 1000L).coerceAtMost(maxTarget)
        return state.copy(targetEpochMillis = nextTarget)
    }

    fun cancel(): SafetyCheckInState = SafetyCheckInState()

    fun remainingMillis(state: SafetyCheckInState, nowMillis: Long): Long {
        if (!state.active) return 0L
        return state.targetEpochMillis - nowMillis
    }

    fun status(state: SafetyCheckInState, nowMillis: Long): SafetyCheckInStatus {
        if (!state.active) return SafetyCheckInStatus.INACTIVE
        val rem = state.targetEpochMillis - nowMillis
        return when {
            rem <= 0L -> SafetyCheckInStatus.OVERDUE
            rem <= WARNING_WINDOW_MILLIS -> SafetyCheckInStatus.WARNING
            else -> SafetyCheckInStatus.ACTIVE
        }
    }

    fun progressFraction(state: SafetyCheckInState, nowMillis: Long): Float {
        if (!state.active) return 0f
        val total = (state.targetEpochMillis - state.startedEpochMillis).coerceAtLeast(1L)
        val elapsed = (nowMillis - state.startedEpochMillis).coerceIn(0L, total)
        return elapsed.toFloat() / total.toFloat()
    }

    fun formatCountdown(remainingMillis: Long): String {
        val overdue = remainingMillis < 0L
        val totalSeconds = abs(remainingMillis) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        val core = String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        return if (overdue) "+$core" else core
    }

    fun formatTargetClock(
        targetEpochMillis: Long,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val targetZdt = Instant.ofEpochMilli(targetEpochMillis).atZone(zoneId)
        val nowZdt = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        return if (targetZdt.toLocalDate() == nowZdt.toLocalDate()) {
            clockFormatter.format(targetZdt)
        } else {
            nextDayFormatter.format(targetZdt)
        }
    }

    fun formatSafeCheckInMessage(
        note: String,
        nowMillis: Long,
        isZh: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val timeText = fullTimeFormatter.format(Instant.ofEpochMilli(nowMillis).atZone(zoneId))
        val cleanNote = note.trim()
        return if (isZh) {
            if (cleanNote.isNotEmpty()) {
                "【AppGo 平安报备】我已安全返回（$cleanNote）。确认时间：$timeText"
            } else {
                "【AppGo 平安报备】我已安全返回。确认时间：$timeText"
            }
        } else {
            if (cleanNote.isNotEmpty()) {
                "[AppGo Safety Check-in] I'm back safely ($cleanNote). Confirmed at $timeText."
            } else {
                "[AppGo Safety Check-in] I'm back safely. Confirmed at $timeText."
            }
        }
    }
}
