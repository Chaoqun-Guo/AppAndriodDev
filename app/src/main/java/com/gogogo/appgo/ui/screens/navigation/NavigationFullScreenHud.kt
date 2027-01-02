package com.gogogo.appgo.ui.screens.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gogogo.appgo.R
import com.gogogo.appgo.data.BRouterProfile
import com.gogogo.appgo.data.GpxAnalytics
import com.gogogo.appgo.domain.navigation.NavSessionStatus
import com.gogogo.appgo.domain.navigation.NavTarget
import com.gogogo.appgo.domain.navigation.NavigationStateEngine
import com.gogogo.appgo.domain.navigation.RouteProgressCalculator
import com.gogogo.appgo.domain.navigation.TurnType
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.MapLibreTrackView
import com.gogogo.appgo.ui.common.TrackMapBasemap
import com.gogogo.appgo.ui.common.azimuthDirection
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlin.math.roundToInt

/**
 * Edge-to-edge full-screen map navigation HUD with floating turn banner, adaptive auto-zoom,
 * projected maneuver callout labels, speed/heading badge, quick controls, and bottom telemetry dock.
 */
@Composable
fun NavigationFullScreenHud(
    uiState: AppUiState,
    basemap: TrackMapBasemap,
    profile: BRouterProfile,
    headingUpEnabled: Boolean,
    autoZoomEnabled: Boolean,
    savedTarget: NavTarget?,
    onToggleHeadingUp: () -> Unit,
    onToggleAutoZoom: () -> Unit,
    onToggleVoiceMilestones: (Boolean) -> Unit,
    onSwitchProfile: (BRouterProfile) -> Unit,
    onOpenCompass: () -> Unit,
    onOpenSosDialog: () -> Unit = {},
    onStopNavigation: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sem = appSemanticColors()
    val unitSystem = uiState.settings.unitSystem
    val nav = uiState.navSnapshot
    val status = nav?.status ?: NavSessionStatus.IDLE
    val isOff = status == NavSessionStatus.OFF_ROUTE
    val isArr = status == NavSessionStatus.ARRIVED
    val context = androidx.compose.ui.platform.LocalContext.current
    var recenterTrigger by remember { mutableIntStateOf(0) }
    var oledLowPower by remember { mutableStateOf(false) }
    var hudToolsExpanded by remember { mutableStateOf(com.gogogo.appgo.data.MapOverlayPrefsStore.getNavHudToolsExpanded(context)) }
    var keepScreenOn by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val localView = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(localView, keepScreenOn) {
        val prev = localView.keepScreenOn
        localView.keepScreenOn = keepScreenOn
        onDispose { localView.keepScreenOn = prev }
    }
    androidx.compose.runtime.LaunchedEffect(hudToolsExpanded) {
        com.gogogo.appgo.data.MapOverlayPrefsStore.setNavHudToolsExpanded(context, hudToolsExpanded)
    }

    val sunsetMargin = remember(uiState.routeProgress?.estimatedRemainingSeconds, uiState.weather.sunsetTimeText) {
        RouteProgressCalculator.computeSunsetMargin(
            remainingSeconds = uiState.routeProgress?.estimatedRemainingSeconds,
            sunsetTimeText = uiState.weather.sunsetTimeText,
            nowSecondOfDay = java.time.LocalTime.now().toSecondOfDay().toLong(),
        )
    }

    val currentLatLon = if (uiState.currentLatitude != null && uiState.currentLongitude != null) {
        uiState.currentLatitude to uiState.currentLongitude
    } else null

    val isDriving = profile == BRouterProfile.CAR_FAST
    val isCycling = profile == BRouterProfile.FASTBIKE
    val desiredZoom = remember(nav?.distanceToNextManeuverMeters, uiState.currentSpeedMps, profile) {
        NavigationStateEngine.computeAdaptiveZoom(
            distanceToNextManeuverMeters = nav?.distanceToNextManeuverMeters,
            speedMps = uiState.currentSpeedMps,
            isDriving = isDriving,
            isCycling = isCycling,
        )
    }

    val bannerBg = when {
        isOff -> sem.danger
        isArr -> sem.safe
        else -> Color(0xFF0F172A).copy(alpha = 0.94f)
    }
    val turnGlyph = when {
        isOff -> "↺"
        isArr -> "⚑"
        else -> when (nav?.nextManeuver?.type) {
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
    val modeLabel = when (profile) {
        BRouterProfile.CAR_FAST -> stringResource(R.string.nav_mode_drive)
        BRouterProfile.FASTBIKE -> stringResource(R.string.nav_mode_bike)
        else -> stringResource(R.string.nav_mode_hike)
    }
    val headline = when {
        isOff -> stringResource(
            R.string.nav_hud_off_route,
            formatDistance(nav?.offRouteDistanceMeters ?: 0.0, unitSystem),
            nav?.bearingToTargetDeg?.let { azimuthDirection(it) } ?: "--",
        )
        isArr -> stringResource(R.string.nav_hud_arrived)
        nav != null && nav.status != NavSessionStatus.IDLE -> stringResource(
            R.string.nav_hud_next_turn,
            formatDistance(nav.distanceToNextManeuverMeters ?: 0.0, unitSystem),
            nav.nextManeuver?.instruction ?: stringResource(R.string.nav_hud_continue),
        )
        savedTarget != null -> savedTarget.name.ifBlank { stringResource(R.string.nav_target_pin_default) }
        else -> stringResource(R.string.nav_screen_title)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val view = LocalView.current
        SideEffect {
            val win = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            val ctrl = WindowCompat.getInsetsController(win, view)
            ctrl.isAppearanceLightStatusBars = false
            ctrl.isAppearanceLightNavigationBars = false
        }
        Box(modifier = Modifier.fillMaxSize()) {
            if (oledLowPower) {
                // Ultra-low-power OLED navigation screen (pitch black + high-contrast arrow & telemetry)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .clickable { oledLowPower = false }
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(24.dp),
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            text = turnGlyph,
                            fontSize = 112.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isOff) sem.danger else Color.White,
                        )
                        Text(
                            text = headline,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        uiState.routeProgress?.let { prog ->
                            Text(
                                text = "${formatDistance(prog.remainingDistanceMeters, unitSystem)} · ${prog.estimatedRemainingSeconds?.let { GpxAnalytics.formatCompactDuration(it) } ?: "--"}",
                                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                color = Color.White.copy(alpha = 0.78f),
                            )
                        }
                        sunsetMargin?.takeIf { it.marginMinutes <= 45 }?.let { sm ->
                            Text(
                                text = if (sm.marginMinutes >= 0) {
                                    stringResource(R.string.hike_plan_sunset_ok, sm.etaClockText, sm.marginMinutes)
                                } else {
                                    stringResource(R.string.hike_plan_sunset_late, sm.etaClockText, -sm.marginMinutes)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (sm.marginMinutes >= 0) sem.warn else sem.danger,
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.nav_oled_tap_exit),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            } else {
            // Edge-to-edge live MapLibre surface
            MapLibreTrackView(
                points = uiState.gpsLogLivePoints,
                basemap = basemap,
                referencePoints = uiState.referenceRoutePoints,
                waypoints = uiState.referenceRouteWaypoints.ifEmpty { uiState.gpsLogLiveWaypoints },
                currentLocation = currentLatLon,
                autoFollowCamera = true,
                recenterTrigger = recenterTrigger,
                showControls = false,
                showOfflineContours = true,
                offlineRegionsKey = uiState.offlineRegions.map { it.id },
                rejoinPoint = nav?.rejoinPoint,
                headingDegrees = uiState.azimuthDegree,
                headingUpEnabled = headingUpEnabled,
                targetPoint = savedTarget?.let { it.latitude to it.longitude },
                maneuvers = uiState.navManeuvers,
                autoZoomEnabled = autoZoomEnabled,
                desiredZoomLevel = desiredZoom,
                fitTopPaddingDp = 128,
                fitBottomPaddingDp = 176,
                modifier = Modifier.fillMaxSize(),
            )

            // Subtle top scrim so white status bar icons remain legible over both bright & dark map tiles
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.14f)),
                        )
                    )
            )

            // Floating Top Turn-by-Turn Banner + live heading/speed pill
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = bannerBg,
                    shadowElevation = 6.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable { onDismiss() },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.16f),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("←", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = turnGlyph,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.White.copy(alpha = 0.24f),
                                    modifier = Modifier.clickable {
                                        val next = when (profile) {
                                            BRouterProfile.HIKING_MOUNTAIN -> BRouterProfile.FASTBIKE
                                            BRouterProfile.FASTBIKE -> BRouterProfile.CAR_FAST
                                            else -> BRouterProfile.HIKING_MOUNTAIN
                                        }
                                        onSwitchProfile(next)
                                    },
                                ) {
                                    Text(
                                        text = "$modeLabel ▾",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                                if (autoZoomEnabled) {
                                    Text(
                                        text = "Z${"%.1f".format(desiredZoom)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = Color.White.copy(alpha = 0.78f),
                                    )
                                }
                            }
                            Text(
                                text = headline,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val following = nav?.followingManeuver
                            val followDist = nav?.distanceToFollowingManeuverMeters
                            if (status == NavSessionStatus.FOLLOWING && following != null && followDist != null) {
                                Text(
                                    text = stringResource(
                                        R.string.nav_hud_then_turn,
                                        formatDistance(followDist, unitSystem),
                                        following.instruction,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.80f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // Compact live telemetry pill (heading + daylight + safety check-in + speed + sunset)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    uiState.azimuthDegree?.takeIf { it.isFinite() }?.let { deg ->
                        val norm = ((deg % 360f) + 360f) % 360f
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = com.gogogo.appgo.ui.common.MapOverlayPalette.ContainerDark,
                            border = BorderStroke(1.dp, com.gogogo.appgo.ui.common.MapOverlayPalette.RimSubtle),
                            shadowElevation = 4.dp,
                        ) {
                            Text(
                                text = "${norm.roundToInt()}° ${azimuthDirection(norm)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = com.gogogo.appgo.ui.common.MapOverlayPalette.ForegroundLight,
                                maxLines = 1,
                                softWrap = false,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier
                                    .width(74.dp)
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                            )
                        }
                    }
                    com.gogogo.appgo.ui.common.DaylightHudPill(
                        latLon = currentLatLon,
                        etaRemainingSeconds = uiState.routeProgress?.let { prog ->
                            com.gogogo.appgo.domain.navigation.RouteProgressCalculator.estimateRemainingSeconds(
                                prog.remainingDistanceMeters,
                                prog.remainingElevationGainMeters,
                            )
                        },
                    )
                    com.gogogo.appgo.ui.common.SafetyCheckInHudPill(onClick = onOpenSosDialog)
                    uiState.currentSpeedMps?.takeIf { it.isFinite() && it >= 0.0 }?.let { spd ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = com.gogogo.appgo.ui.common.MapOverlayPalette.ContainerDark,
                            border = BorderStroke(1.dp, com.gogogo.appgo.ui.common.MapOverlayPalette.RimSubtle),
                            shadowElevation = 4.dp,
                        ) {
                            Text(
                                text = "${"%.1f".format(spd * 3.6)} km/h",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = com.gogogo.appgo.ui.common.MapOverlayPalette.ForegroundLight,
                                maxLines = 1,
                                softWrap = false,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier
                                    .width(78.dp)
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            // Floating Right Quick Controls
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End,
            ) {
                HudQuickChip(
                    label = stringResource(if (headingUpEnabled) R.string.rec_map_heading_up else R.string.rec_map_north_up),
                    active = headingUpEnabled,
                    onClick = onToggleHeadingUp,
                )
                HudQuickChip(
                    label = stringResource(if (autoZoomEnabled) R.string.nav_auto_zoom_on else R.string.nav_auto_zoom_off),
                    active = autoZoomEnabled,
                    onClick = onToggleAutoZoom,
                )
                HudQuickChip(
                    label = stringResource(
                        if (uiState.settings.voiceMilestonesEnabled) R.string.nav_voice_on
                        else R.string.nav_voice_off
                    ),
                    active = uiState.settings.voiceMilestonesEnabled,
                    onClick = { onToggleVoiceMilestones(!uiState.settings.voiceMilestonesEnabled) },
                )
                HudQuickChip(
                    label = stringResource(if (hudToolsExpanded) R.string.nav_hud_less else R.string.nav_hud_more),
                    active = hudToolsExpanded,
                    onClick = { hudToolsExpanded = !hudToolsExpanded },
                )
                if (hudToolsExpanded) {
                    HudQuickChip(
                        label = stringResource(R.string.rec_map_recenter),
                        active = false,
                        onClick = { recenterTrigger += 1 },
                    )
                    HudQuickChip(
                        label = stringResource(R.string.nav_dest_btn_compass),
                        active = false,
                        onClick = onOpenCompass,
                    )
                    HudQuickChip(
                        label = stringResource(R.string.hud_keep_screen_on),
                        active = keepScreenOn,
                        onClick = { keepScreenOn = !keepScreenOn },
                    )
                    HudQuickChip(
                        label = stringResource(R.string.nav_oled_chip),
                        active = false,
                        onClick = { oledLowPower = true },
                    )
                }
            }

            // Floating Bottom Glass Telemetry Dock
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shadowElevation = 8.dp,
                tonalElevation = 4.dp,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val prog = uiState.routeProgress
                    if (prog != null) {
                        LinearProgressIndicator(
                            progress = { prog.progressFraction.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            HudMetric(
                                label = stringResource(R.string.rec_ref_rem_dist),
                                value = formatDistance(prog.remainingDistanceMeters, unitSystem),
                            )
                            if (!isDriving) {
                                HudMetric(
                                    label = stringResource(R.string.rec_ref_rem_gain),
                                    value = formatAltitude(prog.remainingElevationGainMeters, unitSystem),
                                )
                            } else {
                                HudMetric(
                                    label = stringResource(R.string.rec_ref_progress),
                                    value = "${(prog.progressFraction * 100f).toInt().coerceIn(0, 100)}%",
                                )
                            }
                            HudMetric(
                                label = stringResource(R.string.rec_ref_rem_eta),
                                value = prog.estimatedRemainingSeconds?.let { GpxAnalytics.formatCompactDuration(it) } ?: "--",
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(vertical = 0.dp),
                            onClick = onDismiss,
                        ) {
                            Text(stringResource(R.string.nav_exit_fullscreen), maxLines = 1)
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        Button(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = sem.danger),
                            onClick = {
                                onStopNavigation()
                                onDismiss()
                            },
                        ) {
                            Text(stringResource(R.string.nav_compass_stop), color = Color.White, maxLines = 1)
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun HudQuickChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.clickable { onClick() },
        shape = RoundedCornerShape(999.dp),
        color = if (active) MaterialTheme.colorScheme.primary else com.gogogo.appgo.ui.common.MapOverlayPalette.ContainerDark,
        border = BorderStroke(
            width = if (active) 1.25.dp else 1.dp,
            color = if (active) com.gogogo.appgo.ui.common.MapOverlayPalette.RimActive
            else com.gogogo.appgo.ui.common.MapOverlayPalette.RimSubtle,
        ),
        shadowElevation = 4.dp,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = com.gogogo.appgo.ui.common.MapOverlayPalette.ForegroundLight,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun HudMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
