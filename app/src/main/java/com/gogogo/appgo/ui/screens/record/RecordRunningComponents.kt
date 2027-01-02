package com.gogogo.appgo.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.gogogo.appgo.R
import com.gogogo.appgo.data.GpxAnalytics
import com.gogogo.appgo.data.GpxParser
import com.gogogo.appgo.domain.navigation.GpxNamePreset
import com.gogogo.appgo.domain.navigation.GpxNameTemplate
import com.gogogo.appgo.domain.navigation.GpxNameToken
import com.gogogo.appgo.domain.navigation.GpxNameTokenType
import com.gogogo.appgo.domain.navigation.SavedGpxPreset
import com.gogogo.appgo.model.GpsLogMode
import com.gogogo.appgo.model.GpsRecordStep
import com.gogogo.appgo.model.WaypointCategory
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import com.gogogo.appgo.ui.common.MapLibreTrackView
import com.gogogo.appgo.ui.common.TrackMapBasemap
import com.gogogo.appgo.ui.common.localizedLabel
import com.gogogo.appgo.ui.common.azimuthDirection
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.common.formatDuration
import com.gogogo.appgo.ui.theme.appSemanticColors
import com.gogogo.appgo.ui.common.formatPace
import kotlin.math.roundToInt
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter


@Composable
internal fun LocationPermissionCard(onRequestLocationPermission: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_perm_title), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
                Text(
                    androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_perm_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Button(onClick = onRequestLocationPermission) { Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_perm_grant)) }
        }
    }
}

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
                dist == null -> androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_ref_wait_fix)
                uiState.isOffRoute -> androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_ref_off_route, "%.1f".format(dist), uiState.offRouteThresholdMeters)
                else -> androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_ref_on_route, "%.1f".format(dist))
            }
        )
        if (tb != null) {
            append(
                androidx.compose.ui.res.stringResource(
                    com.gogogo.appgo.R.string.rec_ref_trackback,
                    formatDistance(tb.distanceToStartMeters, uiState.settings.unitSystem),
                    azimuthDirection(tb.bearingToStartDegrees),
                )
            )
        }
        val prog = uiState.routeProgress
        if (prog != null) {
            append(
                androidx.compose.ui.res.stringResource(
                    com.gogogo.appgo.R.string.rec_ref_remaining,
                    formatDistance(prog.remainingDistanceMeters, uiState.settings.unitSystem),
                )
            )
        }
    }
    CollapsibleSectionCard(
        title = androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_ref_title, uiState.referenceRouteFileName ?: ""),
        subtitle = subtitle,
        badgeText = androidx.compose.ui.res.stringResource(
            if (uiState.isOffRoute) com.gogogo.appgo.R.string.rec_ref_badge_off else com.gogogo.appgo.R.string.rec_ref_badge_nav
        ),
        expanded = expanded,
        onToggle = onToggle,
    ) {
        uiState.navSnapshot?.let { nav ->
            if (nav.status != com.gogogo.appgo.domain.navigation.NavSessionStatus.IDLE) {
                val sem = appSemanticColors()
                val isOff = nav.status == com.gogogo.appgo.domain.navigation.NavSessionStatus.OFF_ROUTE
                val isArr = nav.status == com.gogogo.appgo.domain.navigation.NavSessionStatus.ARRIVED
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
                        com.gogogo.appgo.domain.navigation.TurnType.TURN_LEFT -> "↰"
                        com.gogogo.appgo.domain.navigation.TurnType.SHARP_LEFT -> "↺"
                        com.gogogo.appgo.domain.navigation.TurnType.SLIGHT_LEFT -> "↖"
                        com.gogogo.appgo.domain.navigation.TurnType.TURN_RIGHT -> "↱"
                        com.gogogo.appgo.domain.navigation.TurnType.SHARP_RIGHT -> "↻"
                        com.gogogo.appgo.domain.navigation.TurnType.SLIGHT_RIGHT -> "↗"
                        com.gogogo.appgo.domain.navigation.TurnType.U_TURN -> "↷"
                        com.gogogo.appgo.domain.navigation.TurnType.WAYPOINT -> "◆"
                        com.gogogo.appgo.domain.navigation.TurnType.ARRIVE -> "⚑"
                        else -> "↑"
                    }
                }
                val headline = when {
                    isOff -> androidx.compose.ui.res.stringResource(
                        com.gogogo.appgo.R.string.nav_hud_off_route,
                        formatDistance(nav.offRouteDistanceMeters ?: 0.0, uiState.settings.unitSystem),
                        nav.bearingToTargetDeg?.let { azimuthDirection(it) } ?: "--",
                    )
                    isArr -> androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.nav_hud_arrived)
                    else -> androidx.compose.ui.res.stringResource(
                        com.gogogo.appgo.R.string.nav_hud_next_turn,
                        formatDistance(nav.distanceToNextManeuverMeters ?: 0.0, uiState.settings.unitSystem),
                        nav.nextManeuver?.instruction ?: androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.nav_hud_continue),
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
                                    androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.nav_hud_bearing, brg.toInt(), azimuthDirection(brg)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = fg.copy(alpha = 0.85f),
                                )
                            }
                        }
                        if (onOpenCompassNav != null) {
                            Text(
                                androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.nav_compass_open_chip),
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
                    LiveStatCell(Modifier.weight(1f), androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_ref_progress), "$pct%")
                    LiveStatCell(Modifier.weight(1f), androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_ref_rem_dist), formatDistance(prog.remainingDistanceMeters, uiState.settings.unitSystem))
                    LiveStatCell(Modifier.weight(1f), androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_ref_rem_gain), com.gogogo.appgo.ui.common.formatAltitude(prog.remainingElevationGainMeters, uiState.settings.unitSystem))
                    LiveStatCell(Modifier.weight(1f), androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_ref_rem_eta), etaText)
                }
                val remSec = prog.estimatedRemainingSeconds
                val sunsetText = uiState.weather.sunsetTimeText
                if (remSec != null && remSec > 0L && sunsetText.contains(":")) {
                    val parts = sunsetText.split(":")
                    val sh = parts.getOrNull(0)?.trim()?.toIntOrNull()
                    val sm = parts.getOrNull(1)?.trim()?.toIntOrNull()
                    if (sh != null && sm != null && sh in 0..23 && sm in 0..59) {
                        val now = java.time.LocalTime.now()
                        val eta = now.plusSeconds(remSec)
                        val etaStr = "%02d:%02d".format(eta.hour, eta.minute)
                        val sunsetSec = java.time.LocalTime.of(sh, sm).toSecondOfDay().toLong()
                        val marginMin = ((sunsetSec - (now.toSecondOfDay().toLong() + remSec)) / 60L).toInt()
                        val sem = appSemanticColors()
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = if (marginMin >= 0) sem.safeBg else sem.warnBg,
                        ) {
                            Text(
                                text = if (marginMin >= 0) {
                                    androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.hike_plan_sunset_ok, etaStr, marginMin)
                                } else {
                                    androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.hike_plan_sunset_late, etaStr, -marginMin)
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
            Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_ref_alert_toggle, uiState.offRouteThresholdMeters), style = MaterialTheme.typography.bodySmall)
            Switch(checked = uiState.offRouteAlertEnabled, onCheckedChange = onToggleAlert)
        }
        // One-tap corridor offline map + DEM cache around the active reference GPX route
        val corridorEstimate = remember(uiState.referenceRoutePoints) {
            val b = com.gogogo.appgo.data.OfflineMapEstimator.boundsForTrack(uiState.referenceRoutePoints, paddingKm = 2.0)
                ?: return@remember null
            com.gogogo.appgo.data.OfflineMapEstimator.estimateBounds(
                bounds = b,
                minZoom = 10,
                maxZoom = 15,
                basemap = com.gogogo.appgo.data.OfflineBasemapOption.OPENTOPO_HIKING,
            )
        }
        if (corridorEstimate != null) {
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = uiState.offlineActiveDownloads.size < com.gogogo.appgo.data.OfflineMapManager.MAX_CONCURRENT_DOWNLOADS,
                onClick = onDownloadCorridor,
            ) {
                Text(
                    androidx.compose.ui.res.stringResource(
                        com.gogogo.appgo.R.string.record_corridor_cache_btn,
                        "%.1f".format(corridorEstimate.estimatedMb),
                    )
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
            Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_ref_clear))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RecordRunningLayout(
    modifier: Modifier = Modifier,
    title: String,
    uiState: AppUiState,
    primaryText: String,
    onRequestLocationPermission: () -> Unit,
    onPrimary: () -> Unit,
    onToggleOffRouteAlert: (Boolean) -> Unit,
    onClearReferenceRoute: () -> Unit,
    onDownloadRouteCorridor: () -> Unit = {},
    onStartTrackBack: () -> Unit,
    onOpenSosDialog: () -> Unit,
    onAddWaypoint: (WaypointCategory, String, String, String?) -> Unit,
    onEnablePowerSaving: () -> Unit,
    onFinish: () -> Unit,
    onBack: () -> Unit,
) {
    var mapExpanded by rememberSaveable { mutableStateOf(true) }
    var refExpanded by rememberSaveable { mutableStateOf(false) }
    var addWaypointVisible by remember { mutableStateOf(false) }
    var keepScreenOn by rememberSaveable { mutableStateOf(false) }
    var touchLocked by rememberSaveable { mutableStateOf(false) }
    val recContext = LocalContext.current
    var selectedBasemap by remember { mutableStateOf(com.gogogo.appgo.data.MapOverlayPrefsStore.getRecordBasemap(recContext)) }
    LaunchedEffect(selectedBasemap) {
        com.gogogo.appgo.data.MapOverlayPrefsStore.setRecordBasemap(recContext, selectedBasemap)
    }
    var recenterTrigger by remember { mutableIntStateOf(0) }
    var headingUpEnabled by rememberSaveable { mutableStateOf(false) }
    var compassNavVisible by remember { mutableStateOf(false) }

    val view = LocalView.current
    DisposableEffect(view, keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    val liveStats = remember(uiState.gpsLogLivePoints) {
        GpxParser.buildDetail("", "", uiState.gpsLogLivePoints)
    }

    val currentLatLon = if (uiState.currentLatitude != null && uiState.currentLongitude != null) {
        uiState.currentLatitude to uiState.currentLongitude
    } else null

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (uiState.isOffline) {
                    Surface(shape = RoundedCornerShape(8.dp), color = appSemanticColors().dangerBg) {
                        Text(
                            androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_badge_offline),
                            color = appSemanticColors().danger,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = onOpenSosDialog,
                border = BorderStroke(1.dp, appSemanticColors().danger),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.sos_button), color = appSemanticColors().danger, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }

        // Offline + Off-route high-contrast safety alert (FR-19)
        if (uiState.isOffline && uiState.isOffRoute) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = appSemanticColors().sosSurface),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_offline_offroute_title),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_offline_offroute_body),
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        if (!uiState.hasLocationPermission) {
            LocationPermissionCard(onRequestLocationPermission = onRequestLocationPermission)
        }

        if (uiState.nearbyWaypointHint.isNotBlank()) {
            val sem = appSemanticColors()
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.MD),
                colors = CardDefaults.cardColors(containerColor = sem.safeBg),
            ) {
                Text(
                    "📍 ${uiState.nearbyWaypointHint}",
                    color = sem.safe,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        if (uiState.lowBatteryWarning) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_low_bat_title, uiState.batteryPercent?.toString() ?: "--"), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
                        Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_low_bat_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                    OutlinedButton(onClick = onEnablePowerSaving) { Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_low_bat_btn)) }
                }
            }
        }

        // Compact Core Metrics Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.LG),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = com.gogogo.appgo.ui.theme.AppDimensions.TonalCard),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        uiState.gpsLogCurrentFile ?: "--",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_mode_points, uiState.gpsLogMode.label, uiState.gpsLogPointCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiveStatCell(Modifier.weight(1f), androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_stat_dist), formatDistance(liveStats.totalDistanceMeters, uiState.settings.unitSystem))
                    LiveStatCell(
                        Modifier.weight(1f),
                        androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_stat_dur),
                        if (liveStats.durationSeconds > 0L) formatDuration(liveStats.durationSeconds) else "--",
                    )
                    LiveStatCell(Modifier.weight(1f), androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_stat_gain), com.gogogo.appgo.ui.common.formatAltitude(liveStats.elevationGainMeters, uiState.settings.unitSystem))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiveStatCell(
                        Modifier.weight(1f),
                        androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_stat_pace),
                        liveStats.averagePaceSecondsPerKm?.let { formatPace(it, uiState.settings.unitSystem) } ?: "--",
                    )
                    val shortAltLabel = when {
                        uiState.altitudeSourceLabel.contains("GPS校准") -> androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_alt_baro_gps)
                        uiState.altitudeSourceLabel.contains("气象校准") -> androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_alt_baro_wx)
                        uiState.altitudeSourceLabel.contains("GPS") -> "GPS"
                        else -> androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_alt_baro)
                    }
                    LiveStatCell(
                        Modifier.weight(1f),
                        androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_stat_alt_lbl, shortAltLabel),
                        if (uiState.hasAltitudeData) com.gogogo.appgo.ui.common.formatAltitude(uiState.currentAltitude, uiState.settings.unitSystem, decimals = 1) else "--",
                    )
                    LiveStatCell(Modifier.weight(1f), androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_stat_speed), com.gogogo.appgo.ui.common.formatMps(uiState.currentSpeedMps, uiState.settings.unitSystem))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_keep_screen_on),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Switch(checked = keepScreenOn, onCheckedChange = { keepScreenOn = it })
                }
                Text(
                    androidx.compose.ui.res.stringResource(
                        com.gogogo.appgo.R.string.rec_coord_label,
                        uiState.currentLatitude?.let { "%.6f".format(it) } ?: "--",
                        uiState.currentLongitude?.let { "%.6f".format(it) } ?: "--",
                    ) +
                        (uiState.locationAccuracyMeters?.let { " · ±${"%.0f".format(it)}m" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (uiState.gpsLogStatus.isNotBlank()) {
                    Text(
                        uiState.gpsLogStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.gpsLogStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // DRAWER: Reference Route Status
        if (uiState.referenceRouteFileName != null) {
            ReferenceRouteDrawer(
                uiState = uiState,
                expanded = refExpanded,
                onToggle = { refExpanded = !refExpanded },
                onToggleAlert = onToggleOffRouteAlert,
                onClear = onClearReferenceRoute,
                onDownloadCorridor = onDownloadRouteCorridor,
                onOpenCompassNav = { compassNavVisible = true },
            )
        }

        // DRAWER: Live Map (default expanded with contours + hiking trails + tactical controls!)
        CollapsibleSectionCard(
            title = androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_live_map_title),
            subtitle = if (mapExpanded) {
                androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_live_map_sub_on, selectedBasemap.localizedLabel())
            } else {
                androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_live_map_sub_off)
            },
            expanded = mapExpanded,
            onToggle = { mapExpanded = !mapExpanded },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TrackMapBasemap.entries
                    .filter { it != TrackMapBasemap.OFFLINE_CANVAS }
                    .forEach { basemap ->
                        AssistChip(
                            onClick = { selectedBasemap = basemap },
                            label = { Text(basemap.localizedLabel()) },
                            border = if (selectedBasemap == basemap) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                    }
                AssistChip(onClick = { recenterTrigger += 1 }, label = { Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_map_recenter)) })
                AssistChip(
                    onClick = { headingUpEnabled = !headingUpEnabled },
                    label = {
                        Text(
                            androidx.compose.ui.res.stringResource(
                                if (headingUpEnabled) com.gogogo.appgo.R.string.rec_map_heading_up
                                else com.gogogo.appgo.R.string.rec_map_north_up
                            )
                        )
                    },
                    border = if (headingUpEnabled) {
                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    } else AssistChipDefaults.assistChipBorder(enabled = true),
                )
                if (uiState.referenceRouteFileName != null) {
                    AssistChip(
                        onClick = { compassNavVisible = true },
                        label = { Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.nav_compass_open_chip)) },
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                    )
                }
            }
            MapLibreTrackView(
                points = uiState.gpsLogLivePoints,
                basemap = selectedBasemap,
                referencePoints = uiState.referenceRoutePoints,
                waypoints = uiState.gpsLogLiveWaypoints,
                currentLocation = currentLatLon,
                autoFollowCamera = false,
                recenterTrigger = recenterTrigger,
                showControls = true,
                showOfflineContours = true,
                offlineRegionsKey = uiState.offlineRegions.map { it.id },
                rejoinPoint = uiState.navSnapshot?.rejoinPoint,
                headingDegrees = uiState.azimuthDegree,
                headingUpEnabled = headingUpEnabled,
                maneuvers = uiState.navManeuvers,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
            Text(
                androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_map_legend, uiState.gpsLogLiveWaypoints.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                modifier = Modifier.weight(1f),
                onClick = { addWaypointVisible = true },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_btn_waypoint, uiState.gpsLogLiveWaypoints.size))
            }
            OutlinedButton(
                modifier = Modifier.weight(1f),
                onClick = onStartTrackBack,
                enabled = uiState.gpsLogLivePoints.size >= 2,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Text(androidx.compose.ui.res.stringResource(if (uiState.trackBackActive) com.gogogo.appgo.R.string.rec_btn_trackback_upd else com.gogogo.appgo.R.string.rec_btn_trackback))
            }
            OutlinedButton(
                modifier = Modifier.weight(0.9f),
                onClick = onOpenSosDialog,
                border = BorderStroke(1.dp, appSemanticColors().danger),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Text("SOS", color = appSemanticColors().danger, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        if (touchLocked) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.MD))
                    .combinedClickable(
                        onClick = {},
                        onLongClick = { touchLocked = false },
                    ),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_touch_locked),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        } else {
            Button(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                onClick = onPrimary,
            ) {
                Text(primaryText)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    onClick = { touchLocked = true },
                ) {
                    Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_btn_lock))
                }
                OutlinedButton(
                    modifier = Modifier
                        .weight(0.9f)
                        .height(46.dp),
                    onClick = onBack,
                ) {
                    Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_btn_back))
                }
                Button(
                    modifier = Modifier
                        .weight(1.1f)
                        .height(46.dp),
                    onClick = onFinish,
                ) {
                    Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.rec_btn_finish))
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }

    if (addWaypointVisible) {
        AddWaypointDialog(
            latitude = uiState.currentLatitude,
            longitude = uiState.currentLongitude,
            altitude = if (uiState.hasAltitudeData) uiState.currentAltitude else null,
            onDismiss = { addWaypointVisible = false },
            onSave = { category, name, note, photoFileName ->
                onAddWaypoint(category, name, note, photoFileName)
                addWaypointVisible = false
            },
        )
    }

    if (compassNavVisible) {
        com.gogogo.appgo.ui.screens.record.NavCompassFullScreenDialog(
            uiState = uiState,
            onClearReferenceRoute = onClearReferenceRoute,
            onDismiss = { compassNavVisible = false },
        )
    }
}

@Composable
internal fun LiveStatCell(modifier: Modifier = Modifier, label: String, value: String) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
internal fun AddWaypointDialog(
    latitude: Double?,
    longitude: Double?,
    altitude: Double?,
    onDismiss: () -> Unit,
    onSave: (WaypointCategory, String, String, String?) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    var category by remember { mutableStateOf(WaypointCategory.WATER) }
    var name by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var pendingPhotoName by remember { mutableStateOf<String?>(null) }
    var capturedPhotoName by remember { mutableStateOf<String?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        if (success && pendingPhotoName != null) {
            capturedPhotoName = pendingPhotoName
        } else {
            pendingPhotoName?.let { File(File(context.filesDir, "waypoint_photos"), it).delete() }
            pendingPhotoName = null
        }
    }

    val launchCamera: () -> Unit = {
        runCatching {
            val dir = File(context.filesDir, "waypoint_photos").apply { mkdirs() }
            val fileName = "wpt_${System.currentTimeMillis()}.jpg"
            val photoFile = File(dir, fileName)
            pendingPhotoName = fileName
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile,
            )
            takePictureLauncher.launch(uri)
        }.onFailure {
            pendingPhotoName = null
            Toast.makeText(
                context,
                resources.getString(
                    com.gogogo.appgo.R.string.wp_cam_err,
                    it.message ?: resources.getString(com.gogogo.appgo.R.string.wp_cam_err_unknown),
                ),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            Toast.makeText(context, resources.getString(com.gogogo.appgo.R.string.wp_cam_no_perm), Toast.LENGTH_SHORT).show()
        }
    }
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotBlank()) {
                note = if (note.isBlank()) spoken else "$note $spoken"
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.wp_dialog_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    androidx.compose.ui.res.stringResource(
                        com.gogogo.appgo.R.string.wp_dialog_loc,
                        latitude?.let { "%.6f".format(it) } ?: "--",
                        longitude?.let { "%.6f".format(it) } ?: "--",
                    ) +
                        (altitude?.let { " · ${"%.0f".format(it)}m" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WaypointCategory.entries.forEach { cat ->
                        AssistChip(
                            onClick = { category = cat },
                            label = { Text(cat.label) },
                            border = if (category == cat) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.wp_dialog_name_lbl, category.label)) },
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                    label = { Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.wp_dialog_note_lbl)) },
                    placeholder = { Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.wp_dialog_note_ph)) },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                launchCamera()
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                    ) {
                        Text(androidx.compose.ui.res.stringResource(if (capturedPhotoName != null) com.gogogo.appgo.R.string.wp_dialog_photo_retake else com.gogogo.appgo.R.string.wp_dialog_photo_take))
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                                )
                                putExtra(
                                    android.speech.RecognizerIntent.EXTRA_PROMPT,
                                    resources.getString(com.gogogo.appgo.R.string.wp_voice_prompt),
                                )
                            }
                            runCatching { speechLauncher.launch(intent) }.onFailure {
                                Toast.makeText(
                                    context,
                                    resources.getString(com.gogogo.appgo.R.string.wp_voice_unavailable),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    ) {
                        Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.wp_voice_btn), maxLines = 1)
                    }
                    if (capturedPhotoName != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = appSemanticColors().safeBg,
                        ) {
                            Text(
                                androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.wp_dialog_photo_ok),
                                color = appSemanticColors().safe,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            capturedPhotoName?.let { File(File(context.filesDir, "waypoint_photos"), it).delete() }
                            onDismiss()
                        },
                    ) {
                        Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.action_cancel))
                    }
                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = latitude != null && longitude != null,
                        onClick = { onSave(category, name, note, capturedPhotoName) },
                    ) {
                        Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.wp_dialog_save))
                    }
                }
            }
        }
    }
}
