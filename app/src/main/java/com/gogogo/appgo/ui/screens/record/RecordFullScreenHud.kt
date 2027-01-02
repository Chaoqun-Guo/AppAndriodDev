package com.gogogo.appgo.ui.screens.record

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.gogogo.appgo.R
import com.gogogo.appgo.data.GpxParser
import com.gogogo.appgo.model.GpsLogMode
import com.gogogo.appgo.model.WaypointCategory
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.DaylightHudPill
import com.gogogo.appgo.ui.common.SafetyCheckInHudPill
import com.gogogo.appgo.service.SafetyCheckInScheduler
import com.gogogo.appgo.ui.common.MapLibreTrackView
import com.gogogo.appgo.ui.common.MapOverlayPalette
import com.gogogo.appgo.ui.common.MapToolsCollapsiblePanel
import com.gogogo.appgo.ui.common.TrackMapBasemap
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.common.formatDuration
import com.gogogo.appgo.ui.common.formatMps
import com.gogogo.appgo.ui.common.formatPace
import com.gogogo.appgo.ui.screens.AddWaypointDialog
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlin.math.roundToInt

/**
 * Edge-to-edge full-screen recording HUD matching NavigationFullScreenHud's visual language.
 * Opens automatically when auto or manual track recording starts so the map, live track,
 * core telemetry, waypoint capture, SOS, touch-lock, and OLED low-power mode are always in reach.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecordFullScreenHud(
    uiState: AppUiState,
    title: String,
    primaryText: String,
    initialBasemap: TrackMapBasemap,
    initialHeadingUp: Boolean,
    onBasemapChange: (TrackMapBasemap) -> Unit = {},
    onHeadingUpChange: (Boolean) -> Unit = {},
    onPrimary: () -> Unit,
    onAddWaypoint: (WaypointCategory, String, String, String?) -> Unit,
    onStartTrackBack: () -> Unit,
    onOpenSosDialog: () -> Unit,
    onEnablePowerSaving: () -> Unit,
    onClearReferenceRoute: () -> Unit,
    onFinish: () -> Unit,
    onMinimize: () -> Unit,
) {
    val sem = appSemanticColors()
    val context = androidx.compose.ui.platform.LocalContext.current
    val density = LocalDensity.current
    var bottomDockHeightDp by remember { mutableIntStateOf(210) }
    var topOverlayHeightDp by remember { mutableIntStateOf(152) }
    val unitSystem = uiState.settings.unitSystem
    var selectedBasemap by rememberSaveable { mutableStateOf(initialBasemap) }
    var headingUpEnabled by rememberSaveable { mutableStateOf(initialHeadingUp) }
    var recenterTrigger by remember { mutableIntStateOf(0) }
    var mapToolsExpanded by remember { mutableStateOf(false) }
    var hudToolsExpanded by remember { mutableStateOf(com.gogogo.appgo.data.MapOverlayPrefsStore.getRecordHudToolsExpanded(context)) }
    var keepScreenOn by remember { mutableStateOf(com.gogogo.appgo.data.MapOverlayPrefsStore.getRecordKeepScreenOn(context)) }
    var touchLocked by rememberSaveable { mutableStateOf(false) }
    var oledLowPower by remember { mutableStateOf(false) }
    var addWaypointVisible by remember { mutableStateOf(false) }
    var compassNavVisible by remember { mutableStateOf(false) }
    var finishConfirmVisible by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(selectedBasemap, headingUpEnabled, hudToolsExpanded, keepScreenOn) {
        onBasemapChange(selectedBasemap)
        onHeadingUpChange(headingUpEnabled)
        com.gogogo.appgo.data.MapOverlayPrefsStore.setRecordHudToolsExpanded(context, hudToolsExpanded)
        com.gogogo.appgo.data.MapOverlayPrefsStore.setRecordKeepScreenOn(context, keepScreenOn)
    }

    val pulseTransition = rememberInfiniteTransition(label = "rec_pulse")
    val liveDotAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "rec_dot_alpha",
    )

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
    val isLive = uiState.gpsLogMode == GpsLogMode.MANUAL || uiState.gpsLogAutoRunning
    val isOfflineOffRoute = uiState.isOffline && uiState.isOffRoute

    val shortAltSrc = when {
        uiState.altitudeSourceLabel.contains("GPS校准") -> stringResource(R.string.rec_alt_baro_gps)
        uiState.altitudeSourceLabel.contains("气象校准") -> stringResource(R.string.rec_alt_baro_wx)
        uiState.altitudeSourceLabel.contains("GPS") -> "GPS"
        else -> stringResource(R.string.rec_alt_baro)
    }

    Dialog(
        onDismissRequest = onMinimize,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        SideEffect {
            val win = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            val ctrl = WindowCompat.getInsetsController(win, view)
            ctrl.isAppearanceLightStatusBars = false
            ctrl.isAppearanceLightNavigationBars = false
        }
        Box(modifier = Modifier.fillMaxSize()) {
            if (oledLowPower) {
                // Ultra-low-power pitch-black OLED recording display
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
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(if (isLive) Color(0xFFEF4444) else Color(0xFFF59E0B)),
                            )
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                        Text(
                            text = if (liveStats.durationSeconds > 0L) formatDuration(liveStats.durationSeconds) else "00:00",
                            fontSize = 56.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            OledStat(stringResource(R.string.rec_stat_dist), formatDistance(liveStats.totalDistanceMeters, unitSystem))
                            OledStat(stringResource(R.string.rec_stat_gain), formatAltitude(liveStats.elevationGainMeters, unitSystem))
                            OledStat(
                                stringResource(R.string.rec_hud_pts_lbl),
                                "${uiState.gpsLogPointCount}",
                            )
                        }
                        Text(
                            text = stringResource(R.string.nav_oled_tap_exit),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.padding(top = 18.dp),
                        )
                    }
                }
            } else {
                // Full-bleed live recording map canvas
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
                    topOverlayInsetDp = topOverlayHeightDp,
                    bottomOverlayInsetDp = bottomDockHeightDp,
                    measureOverlayBottomDp = bottomDockHeightDp + 12,
                    fitTopPaddingDp = topOverlayHeightDp + 36,
                    fitBottomPaddingDp = bottomDockHeightDp + 24,
                    onOpenCompass = { compassNavVisible = true },
                    modifier = Modifier.fillMaxSize(),
                )

                // Subtle dark top scrim so white status-bar icons stay legible over bright street/topo maps
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.14f)),
                            )
                        ),
                )

                // Top floating status bar + alerts + collapsible map options
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            topOverlayHeightDp = with(density) { size.height.toDp().value.toInt() }
                        }
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = if (isOfflineOffRoute) sem.danger else Color(0xFF0F172A).copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, MapOverlayPalette.RimSubtle),
                        shadowElevation = 6.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // Minimize back to record tab (keeps background recording active)
                            Surface(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable { onMinimize() },
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.14f),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("←", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .graphicsLayer { alpha = if (isLive) liveDotAlpha else 1f }
                                            .clip(CircleShape)
                                            .background(if (isLive) Color(0xFFEF4444) else Color(0xFFF59E0B)),
                                    )
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color.White.copy(alpha = 0.18f),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.rec_hud_pts_badge, uiState.gpsLogPointCount),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                        )
                                    }
                                    if (uiState.isOffline) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = sem.danger.copy(alpha = 0.90f),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.rec_badge_offline),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = uiState.gpsLogCurrentFile ?: "--",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Surface(
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onOpenSosDialog() },
                                shape = RoundedCornerShape(999.dp),
                                color = sem.danger,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                    Text("SOS", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }
                    }

                    // Collapsible map tools toggle + offline daylight countdown + safety check-in pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .horizontalScroll(rememberScrollState())
                                .padding(end = 6.dp),
                        ) {
                            DaylightHudPill(
                                latLon = currentLatLon,
                                etaRemainingSeconds = uiState.routeProgress?.let { prog ->
                                    com.gogogo.appgo.domain.navigation.RouteProgressCalculator.estimateRemainingSeconds(
                                        prog.remainingDistanceMeters,
                                        prog.remainingElevationGainMeters,
                                    )
                                },
                            )
                            SafetyCheckInHudPill(onClick = onOpenSosDialog)
                        }
                        Surface(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { mapToolsExpanded = !mapToolsExpanded },
                            shape = RoundedCornerShape(999.dp),
                            color = if (mapToolsExpanded) MaterialTheme.colorScheme.primary else MapOverlayPalette.ContainerDark,
                            border = BorderStroke(
                                width = if (mapToolsExpanded) 1.25.dp else 1.dp,
                                color = if (mapToolsExpanded) MapOverlayPalette.RimActive else MapOverlayPalette.RimSubtle,
                            ),
                            shadowElevation = 4.dp,
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(
                                    text = if (mapToolsExpanded) "${stringResource(R.string.nav_map_options_close)} ▴"
                                    else "${stringResource(R.string.nav_map_options)} ▾",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = mapToolsExpanded) {
                        MapToolsCollapsiblePanel(
                            headingUpEnabled = headingUpEnabled,
                            selectedBasemap = selectedBasemap,
                            onToggleHeadingUp = { headingUpEnabled = !headingUpEnabled },
                            onRecenter = {
                                recenterTrigger += 1
                                mapToolsExpanded = false
                            },
                            onSelectBasemap = { bm ->
                                selectedBasemap = bm
                                mapToolsExpanded = false
                            },
                        )
                    }

                    // High-priority safety / battery / nearby waypoint hints
                    if (isOfflineOffRoute) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = sem.sosSurface,
                        ) {
                            Text(
                                text = stringResource(R.string.rec_offline_offroute_title),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                    if (uiState.nearbyWaypointHint.isNotBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = sem.safe.copy(alpha = 0.94f),
                        ) {
                            Text(
                                text = "📍 ${uiState.nearbyWaypointHint}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                    if (uiState.lowBatteryWarning) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = sem.danger.copy(alpha = 0.94f),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.rec_low_bat_title, uiState.batteryPercent?.toString() ?: "--"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = stringResource(R.string.rec_low_bat_btn),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFDE047),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onEnablePowerSaving() }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }

                // Bottom telemetry dock + collapsible quick tools + action buttons
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .onSizeChanged { size ->
                            bottomDockHeightDp = with(density) { size.height.toDp().value.toInt() }
                        },
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Collapsible utility chip strip above dock (Keep Screen On / OLED / Trackback / Compass)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnimatedVisibility(visible = hudToolsExpanded) {
                            Row(
                                modifier = Modifier.padding(end = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                HudMiniPill(
                                    label = stringResource(R.string.rec_hud_keep_on),
                                    active = keepScreenOn,
                                    onClick = { keepScreenOn = !keepScreenOn },
                                )
                                HudMiniPill(
                                    label = stringResource(R.string.nav_oled_chip),
                                    active = false,
                                    onClick = { oledLowPower = true },
                                )
                                if (uiState.gpsLogLivePoints.size >= 2) {
                                    HudMiniPill(
                                        label = stringResource(if (uiState.trackBackActive) R.string.rec_btn_trackback_upd else R.string.rec_btn_trackback),
                                        active = uiState.trackBackActive,
                                        onClick = onStartTrackBack,
                                    )
                                }
                                if (uiState.referenceRouteFileName != null) {
                                    HudMiniPill(
                                        label = stringResource(R.string.nav_compass_open_chip),
                                        active = false,
                                        onClick = { compassNavVisible = true },
                                    )
                                }
                            }
                        }
                        HudMiniPill(
                            label = stringResource(if (hudToolsExpanded) R.string.nav_hud_less else R.string.nav_hud_more),
                            active = hudToolsExpanded,
                            onClick = { hudToolsExpanded = !hudToolsExpanded },
                        )
                    }

                    // Bottom dark-frosted telemetry card + action controls
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF0F172A).copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, MapOverlayPalette.RimSubtle),
                        shadowElevation = 8.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                DockMetric(stringResource(R.string.rec_stat_dist), formatDistance(liveStats.totalDistanceMeters, unitSystem))
                                DockMetric(
                                    stringResource(R.string.rec_stat_dur),
                                    if (liveStats.durationSeconds > 0L) formatDuration(liveStats.durationSeconds) else "--",
                                )
                                DockMetric(stringResource(R.string.rec_stat_gain), formatAltitude(liveStats.elevationGainMeters, unitSystem))
                                DockMetric(
                                    stringResource(R.string.rec_stat_pace),
                                    liveStats.averagePaceSecondsPerKm?.let { formatPace(it, unitSystem) } ?: "--",
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val altTxt = if (uiState.hasAltitudeData) {
                                    "${formatAltitude(uiState.currentAltitude, unitSystem, decimals = 1)} ($shortAltSrc)"
                                } else "--"
                                val spdTxt = formatMps(uiState.currentSpeedMps, unitSystem)
                                val accTxt = uiState.locationAccuracyMeters?.let { "±${it.roundToInt()}m" } ?: "--"
                                Text(
                                    text = "$altTxt · $spdTxt · GPS $accTxt",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = Color.White.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (!touchLocked) {
                                    Text(
                                        text = "🔒 ${stringResource(R.string.rec_hud_lock_short)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF93C5FD),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                mapToolsExpanded = false
                                                hudToolsExpanded = false
                                                touchLocked = true
                                            }
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            if (touchLocked) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .combinedClickable(
                                            onClick = {},
                                            onLongClick = { touchLocked = false },
                                        ),
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White.copy(alpha = 0.12f),
                                    border = BorderStroke(1.25.dp, Color(0xFF60A5FA)),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = stringResource(R.string.rec_touch_locked),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.40f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        onClick = { addWaypointVisible = true },
                                    ) {
                                        Text(
                                            stringResource(R.string.rec_btn_waypoint, uiState.gpsLogLiveWaypoints.size),
                                            maxLines = 1,
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                    Button(
                                        modifier = Modifier
                                            .weight(1.35f)
                                            .height(46.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        onClick = onPrimary,
                                    ) {
                                        Text(primaryText, maxLines = 1, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                    }
                                    Button(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = sem.danger),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        onClick = {
                                            if (uiState.gpsLogPointCount > 0) finishConfirmVisible = true
                                            else onFinish()
                                        },
                                    ) {
                                        Text(
                                            stringResource(R.string.rec_btn_finish),
                                            maxLines = 1,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                            if (uiState.gpsLogStatus.isNotBlank()) {
                                Text(
                                    text = uiState.gpsLogStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.gpsLogStatusIsError) Color(0xFFFCA5A5) else Color(0xFF93C5FD),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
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
        NavCompassFullScreenDialog(
            uiState = uiState,
            onClearReferenceRoute = onClearReferenceRoute,
            onDismiss = { compassNavVisible = false },
        )
    }

    if (finishConfirmVisible) {
        val activeCheckIn = remember(finishConfirmVisible) { SafetyCheckInScheduler.load(context).active }
        var cancelCheckInOnFinish by remember(finishConfirmVisible) { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { finishConfirmVisible = false },
            title = { Text(stringResource(R.string.rec_finish_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(
                            R.string.rec_finish_confirm_body,
                            uiState.gpsLogPointCount,
                            formatDistance(liveStats.totalDistanceMeters, unitSystem),
                            if (liveStats.durationSeconds > 0L) formatDuration(liveStats.durationSeconds) else "--",
                        )
                    )
                    if (activeCheckIn) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { cancelCheckInOnFinish = !cancelCheckInOnFinish }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            androidx.compose.material3.Checkbox(
                                checked = cancelCheckInOnFinish,
                                onCheckedChange = { cancelCheckInOnFinish = it },
                            )
                            Text(
                                stringResource(R.string.checkin_cancel_on_finish),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = sem.danger),
                    onClick = {
                        if (activeCheckIn && cancelCheckInOnFinish) {
                            SafetyCheckInScheduler.cancel(context)
                        }
                        finishConfirmVisible = false
                        onFinish()
                    },
                ) {
                    Text(stringResource(R.string.rec_btn_finish), color = Color.White)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { finishConfirmVisible = false }) {
                    Text(stringResource(R.string.rec_finish_continue))
                }
            },
        )
    }
}

@Composable
private fun DockMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.68f),
            maxLines = 1,
        )
    }
}

@Composable
private fun OledStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.62f),
        )
    }
}

@Composable
private fun HudMiniPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(999.dp),
        color = if (active) MaterialTheme.colorScheme.primary else MapOverlayPalette.ContainerDark,
        border = BorderStroke(
            width = if (active) 1.25.dp else 1.dp,
            color = if (active) MapOverlayPalette.RimActive else MapOverlayPalette.RimSubtle,
        ),
        shadowElevation = 4.dp,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}
