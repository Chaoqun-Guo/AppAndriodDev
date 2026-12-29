package com.gogogo.appgo.ui.screens.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.BRouterClient
import com.gogogo.appgo.data.BRouterProfile
import com.gogogo.appgo.data.GpxAnalytics
import com.gogogo.appgo.data.OfflineBasemapOption
import com.gogogo.appgo.data.OfflineMapEstimator
import com.gogogo.appgo.data.OfflineMapManager
import com.gogogo.appgo.data.TargetGuidanceStore
import com.gogogo.appgo.domain.navigation.NavSessionStatus
import com.gogogo.appgo.domain.navigation.NavTarget
import com.gogogo.appgo.domain.navigation.NavTravelMode
import com.gogogo.appgo.domain.navigation.NavigationStateEngine
import com.gogogo.appgo.domain.navigation.TargetGuidanceCalculator
import com.gogogo.appgo.domain.navigation.TurnType
import com.gogogo.appgo.domain.weather.OpenMeteoGeocodingClient
import com.gogogo.appgo.domain.weather.WeatherLocationResult
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.MapLibreTrackView
import com.gogogo.appgo.ui.common.TrackMapBasemap
import com.gogogo.appgo.ui.common.azimuthDirection
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.common.localizedLabel
import com.gogogo.appgo.ui.screens.record.NavCompassFullScreenDialog
import com.gogogo.appgo.ui.theme.AppDimensions
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * First-class outdoor navigation hub surfacing:
 * - Place name / coordinate / geo: search + map tap-to-navigate destination picker
 * - Turn-by-turn banner & full-screen compass-arrow HUD
 * - Heading-Up / North-Up MapLibre view with heading cone, DEM vector contours & BRouter trail-snap
 * - Off-route alerts, rejoin dashed line, progress/ETA, and one-tap route selection
 */
@Composable
fun NavigationScreen(
    modifier: Modifier = Modifier,
    uiState: AppUiState,
    onSelectReferenceRoute: (String) -> Unit,
    onStartAdHocNavigation: (String, List<GpsTrackPoint>, NavTravelMode) -> Unit,
    onClearReferenceRoute: () -> Unit,
    onStartTrackBack: () -> Unit,
    onToggleOffRouteAlert: (Boolean) -> Unit,
    onToggleVoiceMilestones: (Boolean) -> Unit,
    onDownloadRouteCorridor: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sem = appSemanticColors()
    val unitSystem = uiState.settings.unitSystem
    val savedTarget by TargetGuidanceStore.targetFlow.collectAsState()
    var selectedBasemap by rememberSaveable { mutableStateOf(TrackMapBasemap.OPENTOPO_HIKING) }
    var selectedProfile by rememberSaveable { mutableStateOf(BRouterProfile.HIKING_MOUNTAIN) }
    var headingUpEnabled by rememberSaveable { mutableStateOf(false) }
    var autoZoomEnabled by rememberSaveable { mutableStateOf(true) }
    var targetPickEnabled by rememberSaveable { mutableStateOf(false) }
    var recenterTrigger by remember { mutableIntStateOf(0) }
    var fullScreenNavVisible by remember { mutableStateOf(false) }
    var compassDialogVisible by remember { mutableStateOf(false) }

    val primaryProfiles = remember {
        listOf(BRouterProfile.HIKING_MOUNTAIN, BRouterProfile.FASTBIKE, BRouterProfile.CAR_FAST)
    }
    val selectedModeLabel = when (selectedProfile) {
        BRouterProfile.CAR_FAST -> stringResource(R.string.nav_mode_drive)
        BRouterProfile.FASTBIKE -> stringResource(R.string.nav_mode_bike)
        else -> stringResource(R.string.nav_mode_hike)
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<WeatherLocationResult>>(emptyList()) }
    var destStatus by remember { mutableStateOf("") }
    var destStatusIsError by remember { mutableStateOf(false) }
    var routingBusy by remember { mutableStateOf(false) }

    val nav = uiState.navSnapshot
    val hasRoute = uiState.referenceRouteFileName != null
    val status = nav?.status ?: NavSessionStatus.IDLE
    val badgeText = when {
        status == NavSessionStatus.OFF_ROUTE -> stringResource(R.string.nav_compass_status_off)
        status == NavSessionStatus.ARRIVED -> stringResource(R.string.nav_compass_status_arrived)
        hasRoute || savedTarget != null -> stringResource(R.string.nav_compass_status_following)
        else -> stringResource(R.string.nav_screen_status_idle)
    }
    val badgeBg = when {
        status == NavSessionStatus.OFF_ROUTE -> sem.dangerBg
        status == NavSessionStatus.ARRIVED -> sem.safeBg
        hasRoute || savedTarget != null -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val badgeFg = when {
        status == NavSessionStatus.OFF_ROUTE -> sem.danger
        status == NavSessionStatus.ARRIVED -> sem.safe
        hasRoute || savedTarget != null -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val currentLatLon = if (uiState.currentLatitude != null && uiState.currentLongitude != null) {
        uiState.currentLatitude to uiState.currentLongitude
    } else null
    val desiredZoomLevel = remember(nav?.distanceToNextManeuverMeters, uiState.currentSpeedMps, selectedProfile) {
        NavigationStateEngine.computeAdaptiveZoom(
            distanceToNextManeuverMeters = nav?.distanceToNextManeuverMeters,
            speedMps = uiState.currentSpeedMps,
            isDriving = selectedProfile == BRouterProfile.CAR_FAST,
            isCycling = selectedProfile == BRouterProfile.FASTBIKE,
        )
    }

    fun routeToTarget(target: NavTarget) {
        val origin = currentLatLon
        if (origin == null) {
            destStatus = context.getString(R.string.nav_dest_no_gps)
            destStatusIsError = true
            return
        }
        val activeProfile = selectedProfile
        val modeText = when (activeProfile) {
            BRouterProfile.CAR_FAST -> context.getString(R.string.nav_mode_drive)
            BRouterProfile.FASTBIKE -> context.getString(R.string.nav_mode_bike)
            else -> context.getString(R.string.nav_mode_hike)
        }
        routingBusy = true
        destStatus = context.getString(R.string.map_snap_trail_loading)
        destStatusIsError = false
        scope.launch {
            val res = BRouterClient.fetchRoute(
                waypoints = listOf(origin, target.latitude to target.longitude),
                profile = activeProfile,
            )
            routingBusy = false
            res.onSuccess { pts ->
                val name = target.name.ifBlank { context.getString(R.string.nav_target_pin_default) }
                val travelMode = when (activeProfile) {
                    BRouterProfile.CAR_FAST -> NavTravelMode.DRIVE
                    BRouterProfile.FASTBIKE -> NavTravelMode.BIKE
                    else -> NavTravelMode.HIKE
                }
                onStartAdHocNavigation(name, pts, travelMode)
                searchResults = emptyList()
                destStatus = context.getString(R.string.nav_dest_routed_mode_ok, modeText, name, pts.size)
                destStatusIsError = false
                fullScreenNavVisible = true
            }.onFailure { err ->
                TargetGuidanceStore.save(context, target)
                destStatus = context.getString(R.string.nav_dest_route_fallback, err.message ?: "")
                destStatusIsError = true
            }
        }
    }

    fun runSearch() {
        val raw = searchQuery.trim()
        if (raw.isEmpty()) return
        val parsed = TargetGuidanceCalculator.parseCoordinateOrGeoUri(raw)
        if (parsed != null) {
            TargetGuidanceStore.save(context, parsed)
            searchResults = emptyList()
            destStatus = context.getString(
                R.string.nav_dest_picked,
                parsed.name.ifBlank { String.format(Locale.US, "%.4f, %.4f", parsed.latitude, parsed.longitude) },
            )
            destStatusIsError = false
            return
        }
        searching = true
        destStatus = ""
        destStatusIsError = false
        scope.launch {
            val res = OpenMeteoGeocodingClient.search(raw, limit = 6)
            searching = false
            res.onSuccess { list ->
                searchResults = list
                if (list.isEmpty()) {
                    destStatus = context.getString(R.string.nav_dest_not_found)
                    destStatusIsError = true
                }
            }.onFailure { err ->
                destStatus = err.message ?: context.getString(R.string.nav_dest_not_found)
                destStatusIsError = true
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.nav_screen_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    uiState.referenceRouteFileName?.removeSuffix(".gpx")
                        ?: savedTarget?.name?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.nav_screen_subtitle_idle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(shape = RoundedCornerShape(999.dp), color = badgeBg) {
                Text(
                    badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeFg,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        // Destination Search / Coordinate Navigation Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = AppDimensions.TonalCard),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Transport mode selector (Hike / Bike / Drive)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    primaryProfiles.forEach { profile ->
                        val active = selectedProfile == profile
                        val label = when (profile) {
                            BRouterProfile.CAR_FAST -> stringResource(R.string.nav_mode_drive)
                            BRouterProfile.FASTBIKE -> stringResource(R.string.nav_mode_bike)
                            else -> stringResource(R.string.nav_mode_hike)
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedProfile = profile },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(vertical = 8.dp)
                                    .fillMaxWidth(),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.nav_search_placeholder), style = MaterialTheme.typography.bodySmall) },
                    )
                    Button(
                        enabled = searchQuery.isNotBlank() && !searching,
                        onClick = { runSearch() },
                    ) {
                        Text(stringResource(if (searching) R.string.nav_search_busy else R.string.nav_search_btn))
                    }
                }
                if (searchResults.isNotEmpty()) {
                    searchResults.forEachIndexed { idx, loc ->
                        val tgt = NavTarget(loc.name, loc.latitude, loc.longitude)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    TargetGuidanceStore.save(context, tgt)
                                    searchResults = emptyList()
                                    destStatus = context.getString(R.string.nav_dest_picked, loc.name)
                                    destStatusIsError = false
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(loc.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(loc.displaySubtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(stringResource(R.string.nav_dest_select), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        if (idx < searchResults.lastIndex) {
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
                savedTarget?.let { tgt ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val label = tgt.name.ifBlank { String.format(Locale.US, "%.4f, %.4f", tgt.latitude, tgt.longitude) }
                            val distTxt = currentLatLon?.let { (lat, lon) ->
                                val g = TargetGuidanceCalculator.compute(lat, lon, tgt, uiState.currentSpeedMps)
                                " · ${formatDistance(g.distanceMeters, unitSystem)} · ${g.bearingDeg.toInt()}°${azimuthDirection(g.bearingDeg)}"
                            } ?: ""
                            Text(
                                "◆ $label$distTxt",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    modifier = Modifier.weight(1f),
                                    enabled = !routingBusy,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    onClick = { routeToTarget(tgt) },
                                ) {
                                    Text(
                                        stringResource(
                                            if (routingBusy) R.string.map_snap_trail_loading else R.string.nav_dest_btn_start_mode,
                                            selectedModeLabel,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    onClick = { compassDialogVisible = true },
                                ) {
                                    Text(stringResource(R.string.nav_dest_btn_compass), maxLines = 1)
                                }
                                OutlinedButton(
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    onClick = { TargetGuidanceStore.clear(context) },
                                ) {
                                    Text(stringResource(R.string.nav_dest_btn_clear), maxLines = 1)
                                }
                            }
                        }
                    }
                }
                if (destStatus.isNotBlank()) {
                    Text(
                        destStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (destStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // Turn-by-turn banner (always visible when navigating)
        if (hasRoute && nav != null && status != NavSessionStatus.IDLE) {
            val isOff = status == NavSessionStatus.OFF_ROUTE
            val isArr = status == NavSessionStatus.ARRIVED
            val bannerBg = when {
                isOff -> sem.dangerBg
                isArr -> sem.safeBg
                else -> MaterialTheme.colorScheme.primaryContainer
            }
            val bannerFg = when {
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
                    formatDistance(nav.offRouteDistanceMeters ?: 0.0, unitSystem),
                    nav.bearingToTargetDeg?.let { azimuthDirection(it) } ?: "--",
                )
                isArr -> stringResource(R.string.nav_hud_arrived)
                else -> stringResource(
                    R.string.nav_hud_next_turn,
                    formatDistance(nav.distanceToNextManeuverMeters ?: 0.0, unitSystem),
                    nav.nextManeuver?.instruction ?: stringResource(R.string.nav_hud_continue),
                )
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { fullScreenNavVisible = true },
                shape = RoundedCornerShape(14.dp),
                color = bannerBg,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(turnGlyph, style = MaterialTheme.typography.headlineMedium, color = bannerFg, fontWeight = FontWeight.Bold)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(headline, style = MaterialTheme.typography.titleSmall, color = bannerFg, fontWeight = FontWeight.Bold)
                        nav.bearingToTargetDeg?.let { brg ->
                            Text(
                                stringResource(R.string.nav_hud_bearing, brg.toInt(), azimuthDirection(brg)),
                                style = MaterialTheme.typography.labelSmall,
                                color = bannerFg.copy(alpha = 0.85f),
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.nav_open_fullscreen),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = bannerFg,
                    )
                }
            }
        }

        // Quick action row (always visible — 1 tap to full-screen nav, compass, or track-back)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (hasRoute) {
                Button(
                    modifier = Modifier.weight(1.2f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    onClick = { fullScreenNavVisible = true },
                ) {
                    Text(stringResource(R.string.nav_open_fullscreen), maxLines = 1)
                }
            }
            if (hasRoute) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    onClick = { compassDialogVisible = true },
                ) {
                    Text(stringResource(R.string.nav_compass_open_chip), maxLines = 1)
                }
            } else {
                Button(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    onClick = { compassDialogVisible = true },
                ) {
                    Text(stringResource(R.string.nav_compass_open_chip), maxLines = 1)
                }
            }
            OutlinedButton(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                enabled = uiState.gpsLogLivePoints.size >= 2,
                onClick = onStartTrackBack,
            ) {
                Text(stringResource(R.string.nav_action_trackback), maxLines = 1)
            }
        }

        // Always-expanded interactive Navigation Map (Heading cone + Heading-Up + Tap-to-pick + BRouter + DEM contours)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = AppDimensions.TonalCard),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AssistChip(
                        onClick = { targetPickEnabled = !targetPickEnabled },
                        label = { Text(stringResource(if (targetPickEnabled) R.string.nav_pick_map_on else R.string.nav_pick_map)) },
                        border = if (targetPickEnabled) BorderStroke(1.5.dp, sem.warn)
                        else AssistChipDefaults.assistChipBorder(enabled = true),
                    )
                    AssistChip(
                        onClick = { headingUpEnabled = !headingUpEnabled },
                        label = {
                            Text(
                                stringResource(
                                    if (headingUpEnabled) R.string.rec_map_heading_up else R.string.rec_map_north_up
                                )
                            )
                        },
                        border = if (headingUpEnabled) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        else AssistChipDefaults.assistChipBorder(enabled = true),
                    )
                    AssistChip(
                        onClick = { autoZoomEnabled = !autoZoomEnabled },
                        label = { Text(stringResource(if (autoZoomEnabled) R.string.nav_auto_zoom_on else R.string.nav_auto_zoom_off)) },
                        border = if (autoZoomEnabled) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        else AssistChipDefaults.assistChipBorder(enabled = true),
                    )
                    AssistChip(
                        onClick = { recenterTrigger += 1 },
                        label = { Text(stringResource(R.string.rec_map_recenter)) },
                    )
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
                }
                MapLibreTrackView(
                    points = uiState.gpsLogLivePoints,
                    basemap = selectedBasemap,
                    referencePoints = uiState.referenceRoutePoints,
                    waypoints = uiState.referenceRouteWaypoints.ifEmpty { uiState.gpsLogLiveWaypoints },
                    currentLocation = currentLatLon,
                    autoFollowCamera = false,
                    recenterTrigger = recenterTrigger,
                    showControls = true,
                    showOfflineContours = true,
                    offlineRegionsKey = uiState.offlineRegions.map { it.id },
                    rejoinPoint = nav?.rejoinPoint,
                    headingDegrees = uiState.azimuthDegree,
                    headingUpEnabled = headingUpEnabled,
                    targetPoint = savedTarget?.let { it.latitude to it.longitude },
                    targetPickEnabled = targetPickEnabled,
                    maneuvers = uiState.navManeuvers,
                    autoZoomEnabled = autoZoomEnabled,
                    desiredZoomLevel = desiredZoomLevel,
                    onMapPickTarget = { lat, lon ->
                        val picked = NavTarget(
                            name = String.format(Locale.US, "%.4f, %.4f", lat, lon),
                            latitude = lat,
                            longitude = lon,
                        )
                        TargetGuidanceStore.save(context, picked)
                        targetPickEnabled = false
                        destStatus = context.getString(R.string.nav_dest_picked, picked.name)
                        destStatusIsError = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(390.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
                Text(
                    stringResource(if (targetPickEnabled) R.string.nav_pick_map_hint else R.string.nav_map_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (targetPickEnabled) sem.warn else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Active route progress & off-route controls
        if (hasRoute) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                elevation = CardDefaults.cardElevation(defaultElevation = AppDimensions.TonalCard),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    uiState.routeProgress?.let { prog ->
                        val pct = (prog.progressFraction * 100f).toInt().coerceIn(0, 100)
                        LinearProgressIndicator(
                            progress = { prog.progressFraction.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            NavInfoStat(stringResource(R.string.rec_ref_progress), "$pct%")
                            NavInfoStat(stringResource(R.string.rec_ref_rem_dist), formatDistance(prog.remainingDistanceMeters, unitSystem))
                            NavInfoStat(stringResource(R.string.rec_ref_rem_gain), formatAltitude(prog.remainingElevationGainMeters, unitSystem))
                            NavInfoStat(
                                stringResource(R.string.rec_ref_rem_eta),
                                prog.estimatedRemainingSeconds?.let { GpxAnalytics.formatCompactDuration(it) } ?: "--",
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.rec_ref_alert_toggle, uiState.offRouteThresholdMeters),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Switch(checked = uiState.offRouteAlertEnabled, onCheckedChange = onToggleOffRouteAlert)
                    }
                    val corridorEst = remember(uiState.referenceRoutePoints) {
                        val b = OfflineMapEstimator.boundsForTrack(uiState.referenceRoutePoints, paddingKm = 2.0)
                            ?: return@remember null
                        OfflineMapEstimator.estimateBounds(b, 10, 15, OfflineBasemapOption.OPENTOPO_HIKING)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (corridorEst != null) {
                            Button(
                                modifier = Modifier.weight(1f),
                                enabled = uiState.offlineActiveDownloads.size < OfflineMapManager.MAX_CONCURRENT_DOWNLOADS,
                                onClick = onDownloadRouteCorridor,
                            ) {
                                Text(
                                    stringResource(R.string.nav_corridor_cache_short, "%.1f".format(corridorEst.estimatedMb)),
                                    maxLines = 1,
                                )
                            }
                        }
                        OutlinedButton(onClick = onClearReferenceRoute) {
                            Text(stringResource(R.string.nav_compass_stop), maxLines = 1)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
    }

    if (fullScreenNavVisible) {
        NavigationFullScreenHud(
            uiState = uiState,
            basemap = selectedBasemap,
            profile = selectedProfile,
            headingUpEnabled = headingUpEnabled,
            autoZoomEnabled = autoZoomEnabled,
            savedTarget = savedTarget,
            onToggleHeadingUp = { headingUpEnabled = !headingUpEnabled },
            onToggleAutoZoom = { autoZoomEnabled = !autoZoomEnabled },
            onToggleVoiceMilestones = onToggleVoiceMilestones,
            onOpenCompass = { compassDialogVisible = true },
            onStopNavigation = onClearReferenceRoute,
            onDismiss = { fullScreenNavVisible = false },
        )
    }

    if (compassDialogVisible) {
        NavCompassFullScreenDialog(
            uiState = uiState,
            onClearReferenceRoute = onClearReferenceRoute,
            onDismiss = { compassDialogVisible = false },
        )
    }
}

@Composable
private fun NavInfoStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
