package com.gogogo.appgo.ui.screens.record

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.GpxAnalytics
import com.gogogo.appgo.data.OfflineBasemapOption
import com.gogogo.appgo.data.OfflineMapEstimator
import com.gogogo.appgo.data.OfflineMapManager
import com.gogogo.appgo.domain.navigation.NavSessionStatus
import com.gogogo.appgo.domain.navigation.TurnType
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import com.gogogo.appgo.ui.common.azimuthDirection
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.screens.LiveStatCell
import com.gogogo.appgo.ui.theme.appSemanticColors
import java.time.LocalTime

@Composable
internal fun ReferenceRouteDrawer(
    uiState: AppUiState,
    expanded: Boolean,
    onToggle: () -> Unit,
    onToggleAlert: (Boolean) -> Unit,
    onClear: () -> Unit,
    onDownloadCorridor: () -> Unit = {},
    onOpenCompassNav: (() -> Unit)? = null,
) {
    val dist = uiState.offRouteDistanceMeters
    val tb = uiState.trackBackGuidance
    val subtitle = buildString {
        append(
            when {
                dist == null -> stringResource(R.string.rec_ref_wait_fix)
                uiState.isOffRoute -> stringResource(R.string.rec_ref_off_route, "%.1f".format(dist), uiState.offRouteThresholdMeters)
                else -> stringResource(R.string.rec_ref_on_route, "%.1f".format(dist))
            },
        )
        if (tb != null) {
            append(
                stringResource(
                    R.string.rec_ref_trackback,
                    formatDistance(tb.distanceToStartMeters, uiState.settings.unitSystem),
                    azimuthDirection(tb.bearingToStartDegrees),
                ),
            )
        }
        val prog = uiState.routeProgress
        if (prog != null) {
            append(
                stringResource(
                    R.string.rec_ref_remaining,
                    formatDistance(prog.remainingDistanceMeters, uiState.settings.unitSystem),
                ),
            )
        }
    }
    CollapsibleSectionCard(
        title = stringResource(R.string.rec_ref_title, uiState.referenceRouteFileName ?: ""),
        subtitle = subtitle,
        badgeText = stringResource(
            if (uiState.isOffRoute) R.string.rec_ref_badge_off else R.string.rec_ref_badge_nav,
        ),
        expanded = expanded,
        onToggle = onToggle,
    ) {
        uiState.navSnapshot?.let { nav ->
            if (nav.status != NavSessionStatus.IDLE) {
                val sem = appSemanticColors()
                val isOff = nav.status == NavSessionStatus.OFF_ROUTE
                val isArr = nav.status == NavSessionStatus.ARRIVED
                val bg = when {
                    isOff -> sem.dangerBg
                    isArr -> sem.safeBg
                    else -> MaterialTheme.colorScheme.primaryContainer
                }
                val fg = when {
                    isOff -> sem.danger
                    isArr -> sem.safe
                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                }
                val turnGlyph = when {
                    isOff -> "↺"
                    isArr -> "⚑"
                    else -> when (nav.nextManeuver?.type) {
                        TurnType.TURN_LEFT -> "↰"
                        TurnType.SHARP_LEFT -> "↺"
                        TurnType.SLIGHT_LEFT -> "↖"
                        TurnType.TURN_RIGHT -> "↱"
                        TurnType.SHARP_RIGHT -> "↻"
                        TurnType.SLIGHT_RIGHT -> "↗"
                        TurnType.U_TURN -> "↷"
                        TurnType.WAYPOINT -> "◆"
                        TurnType.ARRIVE -> "⚑"
                        else -> "↑"
                    }
                }
                val headline = when {
                    isOff -> stringResource(
                        R.string.nav_hud_off_route,
                        formatDistance(nav.offRouteDistanceMeters ?: 0.0, uiState.settings.unitSystem),
                        nav.bearingToTargetDeg?.let { azimuthDirection(it) } ?: "--",
                    )
                    isArr -> stringResource(R.string.nav_hud_arrived)
                    else -> stringResource(
                        R.string.nav_hud_next_turn,
                        formatDistance(nav.distanceToNextManeuverMeters ?: 0.0, uiState.settings.unitSystem),
                        nav.nextManeuver?.instruction ?: stringResource(R.string.nav_hud_continue),
                    )
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (onOpenCompassNav != null) Modifier.clickable { onOpenCompassNav() } else Modifier),
                    shape = RoundedCornerShape(10.dp),
                    color = bg,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(turnGlyph, style = MaterialTheme.typography.headlineSmall, color = fg, fontWeight = FontWeight.Bold)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(headline, style = MaterialTheme.typography.titleSmall, color = fg, fontWeight = FontWeight.Bold)
                            nav.bearingToTargetDeg?.let { brg ->
                                Text(
                                    stringResource(R.string.nav_hud_bearing, brg.toInt(), azimuthDirection(brg)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = fg.copy(alpha = 0.85f),
                                )
                            }
                        }
                        if (onOpenCompassNav != null) {
                            Text(
                                stringResource(R.string.nav_compass_open_chip),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = fg,
                            )
                        }
                    }
                }
            }
        }
        uiState.routeProgress?.let { prog ->
            val pct = (prog.progressFraction * 100f).toInt().coerceIn(0, 100)
            val etaText = prog.estimatedRemainingSeconds?.let { GpxAnalytics.formatCompactDuration(it) } ?: "--"
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                    progress = { prog.progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LiveStatCell(Modifier.weight(1f), stringResource(R.string.rec_ref_progress), "$pct%")
                    LiveStatCell(Modifier.weight(1f), stringResource(R.string.rec_ref_rem_dist), formatDistance(prog.remainingDistanceMeters, uiState.settings.unitSystem))
                    LiveStatCell(Modifier.weight(1f), stringResource(R.string.rec_ref_rem_gain), formatAltitude(prog.remainingElevationGainMeters, uiState.settings.unitSystem))
                    LiveStatCell(Modifier.weight(1f), stringResource(R.string.rec_ref_rem_eta), etaText)
                }
                val remSec = prog.estimatedRemainingSeconds
                val sunsetText = uiState.weather.sunsetTimeText
                if (remSec != null && remSec > 0L && sunsetText.contains(":")) {
                    val parts = sunsetText.split(":")
                    val sh = parts.getOrNull(0)?.trim()?.toIntOrNull()
                    val sm = parts.getOrNull(1)?.trim()?.toIntOrNull()
                    if (sh != null && sm != null && sh in 0..23 && sm in 0..59) {
                        val now = LocalTime.now()
                        val eta = now.plusSeconds(remSec)
                        val etaStr = "%02d:%02d".format(eta.hour, eta.minute)
                        val sunsetSec = LocalTime.of(sh, sm).toSecondOfDay().toLong()
                        val marginMin = ((sunsetSec - (now.toSecondOfDay().toLong() + remSec)) / 60L).toInt()
                        val sem = appSemanticColors()
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = if (marginMin >= 0) sem.safeBg else sem.warnBg,
                        ) {
                            Text(
                                text = if (marginMin >= 0) {
                                    stringResource(R.string.hike_plan_sunset_ok, etaStr, marginMin)
                                } else {
                                    stringResource(R.string.hike_plan_sunset_late, etaStr, -marginMin)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (marginMin >= 0) sem.safe else sem.warn,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.rec_ref_alert_toggle, uiState.offRouteThresholdMeters), style = MaterialTheme.typography.bodySmall)
            Switch(checked = uiState.offRouteAlertEnabled, onCheckedChange = onToggleAlert)
        }
        val corridorEstimate = remember(uiState.referenceRoutePoints) {
            val b = OfflineMapEstimator.boundsForTrack(uiState.referenceRoutePoints, paddingKm = 2.0)
                ?: return@remember null
            OfflineMapEstimator.estimateBounds(
                bounds = b,
                minZoom = 10,
                maxZoom = 15,
                basemap = OfflineBasemapOption.OPENTOPO_HIKING,
            )
        }
        if (corridorEstimate != null) {
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = uiState.offlineActiveDownloads.size < OfflineMapManager.MAX_CONCURRENT_DOWNLOADS,
                onClick = onDownloadCorridor,
            ) {
                Text(
                    stringResource(
                        R.string.record_corridor_cache_btn,
                        "%.1f".format(corridorEstimate.estimatedMb),
                    ),
                )
            }
            if (uiState.offlineMapStatus.isNotBlank()) {
                Text(
                    uiState.offlineMapStatus,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (uiState.offlineMapStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        }
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = onClear) {
            Text(stringResource(R.string.rec_ref_clear))
        }
    }
}
