package com.gogogo.appgo.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.safety.SafetyCheckInStatus
import com.gogogo.appgo.domain.safety.SafetyCheckInTimer
import com.gogogo.appgo.domain.weather.DaylightUrgency
import com.gogogo.appgo.domain.weather.DaylightWindow
import com.gogogo.appgo.domain.weather.DaylightWindowCalculator
import com.gogogo.appgo.service.SafetyCheckInScheduler
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId

/**
 * Compact dark frosted HUD pill displaying offline remaining daylight & sunset countdown.
 * Highlights amber when <= 60 min remain or route ETA finishes after sunset, and violet/red after dark.
 */
@Composable
fun DaylightHudPill(
    latLon: Pair<Double, Double>?,
    etaRemainingSeconds: Long? = null,
    nowMillis: Long = System.currentTimeMillis(),
) {
    if (latLon == null) return
    val status = remember(latLon.first.toInt(), latLon.second.toInt(), LocalDate.now(), nowMillis / 60_000L, etaRemainingSeconds?.div(60L)) {
        val win = DaylightWindowCalculator.compute(latLon.first, latLon.second)
        DaylightWindowCalculator.evaluateStatus(win, nowMillis, etaRemainingSeconds)
    } ?: return

    val (bgColor, borderColor, text) = when (status.urgency) {
        DaylightUrgency.BEFORE_SUNRISE -> Triple(
            MapOverlayPalette.ContainerDark,
            MapOverlayPalette.RimSubtle,
            stringResource(R.string.hud_daylight_before_sr, status.formatCompactDuration()),
        )
        DaylightUrgency.COMFORTABLE -> Triple(
            MapOverlayPalette.ContainerDark,
            MapOverlayPalette.RimSubtle,
            stringResource(R.string.hud_daylight_left, status.eventClockHHmm, status.formatCompactDuration()),
        )
        DaylightUrgency.APPROACHING_SUNSET -> {
            val base = if (status.etaMarginMinutes != null && status.etaMarginMinutes < 0) {
                stringResource(R.string.hud_daylight_after_dark_eta, status.eventClockHHmm, -status.etaMarginMinutes)
            } else {
                stringResource(R.string.hud_daylight_warn, status.eventClockHHmm, status.formatCompactDuration())
            }
            Triple(Color(0xE692400E), Color(0xFFF59E0B), base)
        }
        DaylightUrgency.AFTER_SUNSET -> Triple(
            Color(0xE64C1D95),
            Color(0xFFC4B5FD),
            stringResource(R.string.hud_daylight_dark),
        )
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 4.dp,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

/**
 * Horizontal sunrise -> solar noon -> golden hour -> sunset -> dusk timeline bar with live "now" marker.
 */
@Composable
fun DaylightTimelineBar(
    window: DaylightWindow,
    nowMillis: Long = System.currentTimeMillis(),
) {
    val zone = ZoneId.systemDefault()
    val dayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
    val daySpan = (24L * 3600L * 1000L).toFloat()
    fun frac(ms: Long?): Float = if (ms == null) -1f else ((ms - dayStart) / daySpan).coerceIn(0f, 1f)

    val dawnF = frac(window.civilDawnMillis).coerceAtLeast(0f)
    val riseF = frac(window.sunriseMillis).coerceAtLeast(dawnF)
    val setF = frac(window.sunsetMillis).coerceAtLeast(riseF)
    val duskF = frac(window.civilDuskMillis).coerceAtLeast(setF)
    val nowF = frac(nowMillis)

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp),
        ) {
            val barH = 7.dp.toPx()
            val y = (size.height - barH) / 2f
            val r = CornerRadius(barH / 2f, barH / 2f)
            drawRoundRect(
                color = Color(0xFF1E293B),
                topLeft = Offset(0f, y),
                size = Size(size.width, barH),
                cornerRadius = r,
            )
            // Twilight band
            if (duskF > dawnF) {
                drawRoundRect(
                    color = Color(0xFF6366F1).copy(alpha = 0.72f),
                    topLeft = Offset(size.width * dawnF, y),
                    size = Size(size.width * (duskF - dawnF), barH),
                    cornerRadius = r,
                )
            }
            // Golden daylight band
            if (setF > riseF) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color(0xFFF59E0B), Color(0xFFFDE047), Color(0xFFFB923C)),
                        startX = size.width * riseF,
                        endX = size.width * setF,
                    ),
                    topLeft = Offset(size.width * riseF, y),
                    size = Size(size.width * (setF - riseF), barH),
                    cornerRadius = r,
                )
            }
            // Current time marker dot
            if (nowF in 0f..1f) {
                val nx = size.width * nowF
                drawCircle(color = Color.White, radius = 6.dp.toPx(), center = Offset(nx, size.height / 2f))
                drawCircle(color = Color(0xFF2563EB), radius = 4.dp.toPx(), center = Offset(nx, size.height / 2f))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("00:00", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                window.formatClock(window.sunriseMillis, zone) + " – " + window.formatClock(window.sunsetMillis, zone),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("24:00", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Live HUD pill displaying the active offline safety check-in countdown.
 * Renders nothing when inactive, shifts to amber within 15 minutes, and turns red when overdue.
 * Tapping an overdue (or active) pill invokes [onClick] (e.g. opens SOS dialog).
 */
@Composable
fun SafetyCheckInHudPill(
    onClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(SafetyCheckInScheduler.load(context)) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(context) {
        while (true) {
            state = SafetyCheckInScheduler.load(context)
            nowMillis = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    if (!state.active) return
    val status = SafetyCheckInTimer.status(state, nowMillis)
    if (status == SafetyCheckInStatus.INACTIVE) return
    val remaining = SafetyCheckInTimer.remainingMillis(state, nowMillis)
    val countdown = SafetyCheckInTimer.formatCountdown(remaining)
    val (bgColor, borderColor, text) = when (status) {
        SafetyCheckInStatus.OVERDUE -> Triple(
            Color(0xE6991B1B),
            Color(0xFFFCA5A5),
            stringResource(R.string.hud_checkin_overdue, countdown),
        )
        SafetyCheckInStatus.WARNING -> Triple(
            Color(0xE692400E),
            Color(0xFFF59E0B),
            stringResource(R.string.hud_checkin_left, countdown),
        )
        else -> Triple(
            MapOverlayPalette.ContainerDark,
            MapOverlayPalette.RimSubtle,
            stringResource(R.string.hud_checkin_left, countdown),
        )
    }

    Surface(
        modifier = if (onClick != null) {
            Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable { onClick() }
        } else {
            Modifier
        },
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 4.dp,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}
