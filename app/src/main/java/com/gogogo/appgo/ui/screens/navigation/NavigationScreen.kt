package com.gogogo.appgo.ui.screens.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.BRouterProfile
import com.gogogo.appgo.data.FavoritePlace
import com.gogogo.appgo.data.FavoritePlacesStore
import com.gogogo.appgo.data.GpsLogRepositoryProvider
import com.gogogo.appgo.data.OfflineRouteCache
import com.gogogo.appgo.data.RouteCandidate
import com.gogogo.appgo.data.RoutePlannerDraft
import com.gogogo.appgo.data.RoutePlannerDraftStore
import com.gogogo.appgo.data.TargetGuidanceStore
import com.gogogo.appgo.domain.navigation.NavSessionStatus
import com.gogogo.appgo.domain.navigation.NavTarget
import com.gogogo.appgo.domain.navigation.NavTravelMode
import com.gogogo.appgo.domain.navigation.NavigationStateEngine
import com.gogogo.appgo.domain.navigation.RouteDetourAnalyzer
import com.gogogo.appgo.domain.navigation.TargetGuidanceCalculator
import com.gogogo.appgo.domain.weather.OpenMeteoGeocodingClient
import com.gogogo.appgo.domain.weather.WeatherLocationResult
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.MapLibreTrackView
import com.gogogo.appgo.ui.common.PlannerPin
import com.gogogo.appgo.ui.common.PlannerPinRole
import com.gogogo.appgo.ui.common.TrackMapBasemap
import com.gogogo.appgo.ui.common.azimuthDirection
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.common.localizedLabel
import com.gogogo.appgo.ui.screens.record.NavCompassFullScreenDialog
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Map-first outdoor & multi-mode navigation screen:
 * - Full-bleed MapLibre canvas occupies the entire screen (selected route + dim grey alternatives)
 * - Slim floating top bar: Hike / Bike / Drive switcher, status pill, and quick map chips
 * - Expandable bottom sheet: Quick Nav, Multi-stop Planner, Candidate Route Picker,
 *   6h Weather Strip, grouped Favorites dialog, and active route `.rd5` coverage bar
 */
@Composable
fun NavigationScreen(
    modifier: Modifier = Modifier,
    uiState: AppUiState,
    onSelectReferenceRoute: (String) -> Unit,
    onStartAdHocNavigation: (String, List<GpsTrackPoint>, NavTravelMode, BRouterProfile?) -> Unit,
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
    val favorites by FavoritePlacesStore.placesFlow.collectAsState()
    LaunchedEffect(context) { FavoritePlacesStore.load(context) }

    val initialDraft = remember(context) { RoutePlannerDraftStore.load(context) }
    var cachedRouteCount by remember { mutableIntStateOf(OfflineRouteCache.countCached(context)) }
    var selectedBasemap by rememberSaveable { mutableStateOf(TrackMapBasemap.OPENTOPO_HIKING) }
    var selectedProfile by rememberSaveable { mutableStateOf(initialDraft.profile) }
    var sheetExpanded by rememberSaveable { mutableStateOf(false) }
    var plannerMode by rememberSaveable { mutableStateOf(initialDraft.plannerMode) }
    var plannerStart by remember { mutableStateOf<NavTarget?>(initialDraft.start) }
    var plannerVias by remember { mutableStateOf<List<NavTarget?>>(initialDraft.vias) }
    var plannerEnd by remember { mutableStateOf<NavTarget?>(initialDraft.end) }
    var plannerLoopEnabled by rememberSaveable { mutableStateOf(initialDraft.loopEnabled) }

    // Persist planner draft whenever user changes mode, profile, or stops
    LaunchedEffect(plannerMode, selectedProfile, plannerStart, plannerVias, plannerEnd, plannerLoopEnabled) {
        RoutePlannerDraftStore.save(
            context,
            RoutePlannerDraft(
                plannerMode = plannerMode,
                profile = selectedProfile,
                start = plannerStart,
                vias = plannerVias,
                end = plannerEnd,
                loopEnabled = plannerLoopEnabled,
            ),
        )
    }
    var activePlannerPickSlot by remember { mutableStateOf<PlannerSlot?>(null) }
    var headingUpEnabled by rememberSaveable { mutableStateOf(false) }
    var autoZoomEnabled by rememberSaveable { mutableStateOf(true) }
    var targetPickEnabled by rememberSaveable { mutableStateOf(false) }
    var mapToolsExpanded by rememberSaveable { mutableStateOf(false) }
    var recenterTrigger by remember { mutableIntStateOf(0) }
    var fullScreenNavVisible by remember { mutableStateOf(false) }
    var compassDialogVisible by remember { mutableStateOf(false) }
    var favoritesSheetVisible by remember { mutableStateOf(false) }
    var editingFavorite by remember { mutableStateOf<FavoritePlace?>(null) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<WeatherLocationResult>>(emptyList()) }
    var destStatus by remember { mutableStateOf("") }
    var destStatusIsError by remember { mutableStateOf(false) }
    var routingBusy by remember { mutableStateOf(false) }
    var candidateRoutes by remember { mutableStateOf<List<RouteCandidate>>(emptyList()) }
    var selectedCandidateIdx by remember { mutableIntStateOf(0) }
    var pendingRouteName by remember { mutableStateOf("") }
    var pendingRouteProfile by remember { mutableStateOf(BRouterProfile.HIKING_MOUNTAIN) }
    var lastRoutedWaypoints by remember { mutableStateOf<List<Pair<Double, Double>>>(emptyList()) }
    var lastRoutedName by remember { mutableStateOf("") }
    var lastRoutedFallbackTarget by remember { mutableStateOf<NavTarget?>(null) }
    var routeRequestSeq by remember { mutableIntStateOf(0) }

    val primaryProfiles = remember {
        listOf(BRouterProfile.HIKING_MOUNTAIN, BRouterProfile.FASTBIKE, BRouterProfile.CAR_FAST)
    }
    val selectedModeLabel = when (selectedProfile) {
        BRouterProfile.CAR_FAST -> stringResource(R.string.nav_mode_drive)
        BRouterProfile.FASTBIKE -> stringResource(R.string.nav_mode_bike)
        else -> stringResource(R.string.nav_mode_hike)
    }

    val nav = uiState.navSnapshot
    val hasRoute = uiState.referenceRouteFileName != null
    val status = nav?.status ?: NavSessionStatus.IDLE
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

    fun confirmCandidateAndStart() {
        val chosen = candidateRoutes.getOrNull(selectedCandidateIdx) ?: return
        val prof = pendingRouteProfile
        val travelMode = when (prof) {
            BRouterProfile.CAR_FAST -> NavTravelMode.DRIVE
            BRouterProfile.FASTBIKE -> NavTravelMode.BIKE
            else -> NavTravelMode.HIKE
        }
        val modeText = when (prof) {
            BRouterProfile.CAR_FAST -> context.getString(R.string.nav_mode_drive)
            BRouterProfile.FASTBIKE -> context.getString(R.string.nav_mode_bike)
            else -> context.getString(R.string.nav_mode_hike)
        }
        val rName = pendingRouteName.ifBlank { context.getString(R.string.nav_target_pin_default) }
        onStartAdHocNavigation(rName, chosen.points, travelMode, prof)
        destStatus = when {
            chosen.fromLocalEngine -> context.getString(R.string.nav_dest_routed_local_ok, modeText, rName, chosen.points.size)
            chosen.fromCache -> context.getString(R.string.nav_dest_routed_cache_ok, modeText, rName, chosen.points.size)
            else -> context.getString(R.string.nav_dest_routed_mode_ok, modeText, rName, chosen.points.size)
        }
        destStatusIsError = false
        candidateRoutes = emptyList()
        sheetExpanded = false
        fullScreenNavVisible = true
    }

    fun routeWaypoints(
        routeName: String,
        waypoints: List<Pair<Double, Double>>,
        fallbackTarget: NavTarget? = null,
        profileOverride: BRouterProfile = selectedProfile,
        autoConfirmInPlace: Boolean = false,
    ) {
        val activeProfile = profileOverride
        val reqId = ++routeRequestSeq
        lastRoutedWaypoints = waypoints
        lastRoutedName = routeName
        lastRoutedFallbackTarget = fallbackTarget
        val travelMode = when (activeProfile) {
            BRouterProfile.CAR_FAST -> NavTravelMode.DRIVE
            BRouterProfile.FASTBIKE -> NavTravelMode.BIKE
            else -> NavTravelMode.HIKE
        }
        val modeText = when (activeProfile) {
            BRouterProfile.CAR_FAST -> context.getString(R.string.nav_mode_drive)
            BRouterProfile.FASTBIKE -> context.getString(R.string.nav_mode_bike)
            else -> context.getString(R.string.nav_mode_hike)
        }
        routingBusy = true
        destStatus = context.getString(R.string.map_snap_trail_loading)
        destStatusIsError = false
        scope.launch {
            val res = OfflineRouteCache.fetchCandidatesWithCache(
                context = context,
                waypoints = waypoints,
                profile = activeProfile,
                travelMode = travelMode,
                maxAlternatives = if (autoConfirmInPlace) 1 else 3,
            )
            // Ignore stale responses if the user quickly switched transport modes again
            if (reqId != routeRequestSeq) return@launch
            routingBusy = false
            cachedRouteCount = OfflineRouteCache.countCached(context)
            res.onSuccess { list ->
                fallbackTarget?.let { TargetGuidanceStore.save(context, it) }
                searchResults = emptyList()
                pendingRouteName = routeName
                pendingRouteProfile = activeProfile
                if (autoConfirmInPlace && list.isNotEmpty()) {
                    val chosen = list.first()
                    onStartAdHocNavigation(routeName, chosen.points, travelMode, activeProfile)
                    candidateRoutes = emptyList()
                    destStatus = when {
                        chosen.fromLocalEngine -> context.getString(R.string.nav_dest_routed_local_ok, modeText, routeName, chosen.points.size)
                        chosen.fromCache -> context.getString(R.string.nav_dest_routed_cache_ok, modeText, routeName, chosen.points.size)
                        else -> context.getString(R.string.nav_dest_routed_mode_ok, modeText, routeName, chosen.points.size)
                    }
                    destStatusIsError = false
                } else {
                    candidateRoutes = list
                    selectedCandidateIdx = 0
                    sheetExpanded = true
                    recenterTrigger += 1
                    destStatus = context.getString(R.string.nav_cand_ready_hint, list.size, modeText)
                    destStatusIsError = false
                }
            }.onFailure { err ->
                fallbackTarget?.let { TargetGuidanceStore.save(context, it) }
                destStatus = context.getString(R.string.nav_dest_route_fallback, err.message ?: "")
                destStatusIsError = true
                if (!autoConfirmInPlace) sheetExpanded = true
            }
        }
    }

    fun switchTransportProfile(profile: BRouterProfile, inPlace: Boolean = false) {
        if (profile == selectedProfile && !inPlace) return
        selectedProfile = profile
        // Determine active waypoints: prefer exact last routed waypoints (keeps multi-stop vias!)
        val wpts = when {
            lastRoutedWaypoints.size >= 2 && (candidateRoutes.isNotEmpty() || hasRoute) -> {
                if (currentLatLon != null && hasRoute && candidateRoutes.isEmpty()) {
                    listOf(currentLatLon) + lastRoutedWaypoints.drop(1)
                } else lastRoutedWaypoints
            }
            hasRoute && uiState.referenceRoutePoints.size >= 2 -> {
                val orig = currentLatLon ?: (uiState.referenceRoutePoints.first().latitude to uiState.referenceRoutePoints.first().longitude)
                val dest = uiState.referenceRoutePoints.last().let { it.latitude to it.longitude }
                listOf(orig, dest)
            }
            savedTarget != null && currentLatLon != null && (candidateRoutes.isNotEmpty() || hasRoute) -> {
                listOf(currentLatLon, savedTarget!!.latitude to savedTarget!!.longitude)
            }
            else -> emptyList()
        }
        if (wpts.size >= 2) {
            val rName = lastRoutedName.ifBlank {
                uiState.referenceRouteFileName?.removeSuffix(".gpx")
                    ?: savedTarget?.name
                    ?: context.getString(R.string.nav_target_pin_default)
            }
            routeWaypoints(
                routeName = rName,
                waypoints = wpts,
                fallbackTarget = lastRoutedFallbackTarget ?: savedTarget,
                profileOverride = profile,
                autoConfirmInPlace = inPlace,
            )
        }
    }

    fun clearRouteAndRoutingState() {
        lastRoutedWaypoints = emptyList()
        lastRoutedName = ""
        lastRoutedFallbackTarget = null
        candidateRoutes = emptyList()
        routeRequestSeq++
        onClearReferenceRoute()
    }

    fun routeToTarget(target: NavTarget) {
        val origin = currentLatLon
        if (origin == null) {
            destStatus = context.getString(R.string.nav_dest_no_gps)
            destStatusIsError = true
            return
        }
        routeWaypoints(
            routeName = target.name.ifBlank { context.getString(R.string.nav_target_pin_default) },
            waypoints = listOf(origin, target.latitude to target.longitude),
            fallbackTarget = target,
        )
    }

    fun runPlannerRoute() {
        val startCoord = plannerStart?.let { it.latitude to it.longitude } ?: currentLatLon
        val viasNonNull = plannerVias.filterNotNull()
        val endStop = if (plannerLoopEnabled) null else plannerEnd
        if (startCoord == null) {
            destStatus = context.getString(R.string.nav_dest_no_gps)
            destStatusIsError = true
            return
        }
        if ((!plannerLoopEnabled && endStop == null) || (plannerLoopEnabled && viasNonNull.isEmpty())) {
            destStatus = context.getString(R.string.nav_plan_need_end)
            destStatusIsError = true
            return
        }
        val ordered = buildList {
            add(startCoord)
            viasNonNull.forEach { add(it.latitude to it.longitude) }
            if (plannerLoopEnabled) add(startCoord) else add(endStop!!.latitude to endStop.longitude)
        }
        val label = if (plannerLoopEnabled) context.getString(R.string.nav_plan_loop)
        else endStop!!.name.ifBlank { context.getString(R.string.nav_target_pin_default) }
        routeWaypoints(routeName = label, waypoints = ordered, fallbackTarget = endStop ?: viasNonNull.last())
    }

    fun runSearch() {
        val raw = searchQuery.trim()
        if (raw.isEmpty()) return
        val parsed = TargetGuidanceCalculator.parseCoordinateOrGeoUri(raw)
        if (parsed != null) {
            TargetGuidanceStore.save(context, parsed)
            searchResults = emptyList()
            recenterTrigger += 1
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

    fun saveActiveRouteAsGpx() {
        val pts = candidateRoutes.getOrNull(selectedCandidateIdx)?.points ?: uiState.referenceRoutePoints
        if (pts.size < 2) return
        scope.launch {
            val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmm"))
            val rawName = uiState.referenceRouteFileName?.removeSuffix(".gpx")?.take(16).orEmpty().ifBlank { "规划路线" }
            val fileName = "${rawName}_$stamp"
            val nowMs = System.currentTimeMillis()
            val stamped = pts.mapIndexed { idx, p -> p.copy(timestampMillis = nowMs + idx * 1000L) }
            GpsLogRepositoryProvider.get(context).saveTrackAsNewFile(
                desiredName = fileName,
                trackName = fileName,
                points = stamped,
                waypoints = emptyList(),
            ).onSuccess { saved ->
                destStatus = context.getString(R.string.map_saved_planned_gpx, saved)
                destStatusIsError = false
            }.onFailure { err ->
                destStatus = err.message ?: "Save failed"
                destStatusIsError = true
            }
        }
    }

    val plannerPins = remember(plannerMode, plannerStart, plannerVias, plannerEnd) {
        if (!plannerMode) emptyList()
        else buildList {
            plannerStart?.let { add(PlannerPin("起", it.latitude, it.longitude, PlannerPinRole.START)) }
            plannerVias.forEachIndexed { idx, v ->
                if (v != null) add(PlannerPin("经${idx + 1}", v.latitude, v.longitude, PlannerPinRole.VIA))
            }
            plannerEnd?.let { add(PlannerPin("终", it.latitude, it.longitude, PlannerPinRole.END)) }
        }
    }

    val previewPoints = candidateRoutes.getOrNull(selectedCandidateIdx)?.points ?: uiState.referenceRoutePoints
    val altPoints = remember(candidateRoutes, selectedCandidateIdx) {
        if (candidateRoutes.size <= 1) emptyList()
        else candidateRoutes.filterIndexed { idx, _ -> idx != selectedCandidateIdx }.map { it.points }
    }
    val sheetIsOpen = sheetExpanded
    val pickingNow = targetPickEnabled || activePlannerPickSlot != null

    // Automatically re-frame the map when loading a reference route (e.g. from History -> 导航),
    // switching candidate routes, or collapsing/expanding the sheet while previewing a route
    LaunchedEffect(uiState.referenceRouteFileName, candidateRoutes.size, sheetExpanded) {
        if (uiState.referenceRoutePoints.isNotEmpty() || candidateRoutes.isNotEmpty()) {
            recenterTrigger += 1
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Full-bleed interactive MapLibre canvas
        MapLibreTrackView(
            points = uiState.gpsLogLivePoints,
            basemap = selectedBasemap,
            referencePoints = previewPoints,
            alternativePoints = altPoints,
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
            targetPoint = if (plannerMode) null else savedTarget?.let { it.latitude to it.longitude },
            targetPickEnabled = pickingNow,
            maneuvers = uiState.navManeuvers,
            plannerPins = plannerPins,
            // Never let auto-zoom fight route comparison, sheet browsing, or manual recenter
            autoZoomEnabled = autoZoomEnabled && hasRoute && candidateRoutes.isEmpty() && !sheetIsOpen,
            desiredZoomLevel = desiredZoomLevel,
            topOverlayInsetDp = if (hasRoute && nav != null && status != NavSessionStatus.IDLE && !sheetIsOpen) 144 else 52,
            fitTopPaddingDp = if (hasRoute && !sheetIsOpen) 148 else 64,
            fitBottomPaddingDp = if (sheetIsOpen) 340 else 86,
            onOpenCompass = { compassDialogVisible = true },
            onMapPickTarget = { lat, lon ->
                val picked = NavTarget(String.format(Locale.US, "%.4f, %.4f", lat, lon), lat, lon)
                val slot = activePlannerPickSlot
                if (slot != null) {
                    when (slot) {
                        PlannerSlot.Start -> plannerStart = picked
                        is PlannerSlot.Via -> {
                            plannerVias = plannerVias.toMutableList().apply {
                                if (slot.index in indices) set(slot.index, picked)
                            }
                        }
                        PlannerSlot.End -> plannerEnd = picked
                    }
                    activePlannerPickSlot = null
                    sheetExpanded = true
                } else {
                    TargetGuidanceStore.save(context, picked)
                    targetPickEnabled = false
                    sheetExpanded = true
                }
                destStatus = context.getString(R.string.nav_dest_picked, picked.name)
                destStatusIsError = false
            },
            modifier = Modifier.fillMaxSize(),
        )

        // 2. Slim floating top controls (mode switcher + status + quick map chips)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.93f),
                shadowElevation = 4.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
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
                                .clickable { switchTransportProfile(profile, inPlace = false) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 6.dp),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    if (cachedRouteCount > 0) {
                        Text(
                            text = stringResource(R.string.nav_cache_count, cachedRouteCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }

            // Collapsible top-right toggle aligned on the same row as the top-left compass badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val toggleBg = when {
                    pickingNow -> sem.warn
                    mapToolsExpanded -> MaterialTheme.colorScheme.primary
                    else -> com.gogogo.appgo.ui.common.MapOverlayPalette.ContainerDark
                }
                val toggleRim = if (pickingNow || mapToolsExpanded) {
                    com.gogogo.appgo.ui.common.MapOverlayPalette.RimActive
                } else {
                    com.gogogo.appgo.ui.common.MapOverlayPalette.RimSubtle
                }
                val toggleText = when {
                    pickingNow -> "${stringResource(R.string.nav_pick_map_on)} ▾"
                    mapToolsExpanded -> "${stringResource(R.string.nav_map_options_close)} ▴"
                    else -> "${stringResource(R.string.nav_map_options)} ▾"
                }
                Surface(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            if (pickingNow && !mapToolsExpanded) {
                                targetPickEnabled = false
                                activePlannerPickSlot = null
                            } else {
                                mapToolsExpanded = !mapToolsExpanded
                            }
                        },
                    shape = RoundedCornerShape(999.dp),
                    color = toggleBg,
                    border = BorderStroke(if (pickingNow || mapToolsExpanded) 1.25.dp else 1.dp, toggleRim),
                    shadowElevation = 4.dp,
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(
                            text = toggleText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = com.gogogo.appgo.ui.common.MapOverlayPalette.ForegroundLight,
                            maxLines = 1,
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = mapToolsExpanded,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                MapToolsCollapsiblePanel(
                    pickingNow = pickingNow,
                    headingUpEnabled = headingUpEnabled,
                    autoZoomEnabled = autoZoomEnabled,
                    selectedBasemap = selectedBasemap,
                    warnColor = sem.warn,
                    onTogglePick = {
                        if (pickingNow) {
                            targetPickEnabled = false
                            activePlannerPickSlot = null
                        } else {
                            targetPickEnabled = true
                            sheetExpanded = false
                            mapToolsExpanded = false
                        }
                    },
                    onToggleHeadingUp = { headingUpEnabled = !headingUpEnabled },
                    onToggleAutoZoom = { autoZoomEnabled = !autoZoomEnabled },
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

            // Slim floating alert strip when navigating (1 tap into full-screen HUD)
            if (hasRoute && nav != null && status != NavSessionStatus.IDLE && !sheetIsOpen) {
                val isOff = status == NavSessionStatus.OFF_ROUTE
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { fullScreenNavVisible = true },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isOff) sem.dangerBg.copy(alpha = 0.95f)
                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
                    shadowElevation = 4.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isOff) {
                                stringResource(
                                    R.string.nav_hud_off_route,
                                    formatDistance(nav.offRouteDistanceMeters ?: 0.0, unitSystem),
                                    nav.bearingToTargetDeg?.let { azimuthDirection(it) } ?: "--",
                                )
                            } else {
                                stringResource(
                                    R.string.nav_hud_next_turn,
                                    formatDistance(nav.distanceToNextManeuverMeters ?: 0.0, unitSystem),
                                    nav.nextManeuver?.instruction ?: stringResource(R.string.nav_hud_continue),
                                )
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isOff) sem.danger else MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(R.string.nav_open_fullscreen),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isOff) sem.danger else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
            if (pickingNow) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = sem.warnBg.copy(alpha = 0.95f),
                    shadowElevation = 3.dp,
                ) {
                    Text(
                        stringResource(R.string.nav_pick_map_hint),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = sem.warn,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }
        }

        // 3. Clean Plan-1 Bottom Sheet (uniform 44dp controls, zero duplicate buttons)
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            shadowElevation = 10.dp,
            tonalElevation = 4.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Drag-handle / collapse toggle header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { sheetExpanded = !sheetExpanded }
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                }

                // Collapsed state: single uniform 44dp row (Search pill OR Active Nav + ★ Favorites/Detail)
                if (!sheetIsOpen) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (hasRoute) {
                            val remLabel = uiState.routeProgress?.let {
                                " · ${formatDistance(it.remainingDistanceMeters, unitSystem)}"
                            }.orEmpty()
                            Button(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                onClick = { fullScreenNavVisible = true },
                            ) {
                                Text(
                                    stringResource(R.string.nav_active_cta, remLabel),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                modifier = Modifier
                                    .width(88.dp)
                                    .height(44.dp),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                onClick = { sheetExpanded = true },
                            ) {
                                Text(stringResource(R.string.nav_detail_cta), maxLines = 1)
                            }
                        } else {
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { sheetExpanded = true },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = if (candidateRoutes.isNotEmpty()) {
                                            stringResource(R.string.nav_cand_title, candidateRoutes.size)
                                        } else {
                                            stringResource(R.string.nav_search_bar_cta)
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (candidateRoutes.isNotEmpty()) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            OutlinedButton(
                                modifier = Modifier
                                    .width(88.dp)
                                    .height(44.dp),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                onClick = { favoritesSheetVisible = true },
                            ) {
                                Text(
                                    if (favorites.isNotEmpty()) "★ ${favorites.size}" else "★",
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                // Expanded body (single clean switcher, zero redundant top pills!)
                AnimatedVisibility(visible = sheetIsOpen) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 390.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (candidateRoutes.isNotEmpty()) {
                            Weather6hTripStrip(hourly = uiState.weatherHourly24h)
                            val activeCand = candidateRoutes.getOrNull(selectedCandidateIdx.coerceIn(0, candidateRoutes.lastIndex))
                            val detour = remember(lastRoutedWaypoints, activeCand?.distanceMeters) {
                                activeCand?.let { RouteDetourAnalyzer.analyze(lastRoutedWaypoints, it.distanceMeters) }
                            }
                            CandidateRoutePickerCard(
                                candidates = candidateRoutes,
                                selectedIdx = selectedCandidateIdx,
                                unitSystem = unitSystem,
                                detourRatio = detour?.takeIf { it.isSevereDetour }?.ratio,
                                showRoadCompare = pendingRouteProfile != BRouterProfile.CAR_FAST && lastRoutedWaypoints.size >= 2,
                                onAdjustPin = {
                                    candidateRoutes = emptyList()
                                    if (plannerMode && !plannerLoopEnabled) {
                                        activePlannerPickSlot = PlannerSlot.End
                                        sheetExpanded = true
                                    } else {
                                        plannerMode = false
                                        activePlannerPickSlot = null
                                        targetPickEnabled = true
                                        sheetExpanded = false
                                    }
                                    destStatus = context.getString(R.string.nav_detour_pick_hint)
                                    destStatusIsError = false
                                },
                                onCompareRoadRoute = {
                                    switchTransportProfile(BRouterProfile.CAR_FAST, inPlace = false)
                                },
                                onSelect = {
                                    selectedCandidateIdx = it
                                    recenterTrigger += 1
                                },
                                onCancel = {
                                    candidateRoutes = emptyList()
                                    recenterTrigger += 1
                                },
                                onConfirmStart = { confirmCandidateAndStart() },
                            )
                        } else {
                            // Single uniform 50/50 Quick vs Multi-stop segmented bar + ★ icon
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                listOf(false to R.string.nav_tab_quick, true to R.string.nav_tab_planner).forEach { (isPlan, strRes) ->
                                    val active = plannerMode == isPlan
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .clickable {
                                                plannerMode = isPlan
                                                if (!isPlan) activePlannerPickSlot = null
                                            },
                                        shape = RoundedCornerShape(11.dp),
                                        color = if (active) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainer,
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = stringResource(strRes),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    modifier = Modifier
                                        .width(56.dp)
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .clickable { favoritesSheetVisible = true },
                                    shape = RoundedCornerShape(11.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = if (favorites.isNotEmpty()) "★${favorites.size}" else "★",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            Weather6hTripStrip(hourly = uiState.weatherHourly24h)

                            if (plannerMode) {
                                RoutePlannerCard(
                                    start = plannerStart,
                                    vias = plannerVias,
                                    end = plannerEnd,
                                    loopEnabled = plannerLoopEnabled,
                                    activePickSlot = activePlannerPickSlot,
                                    currentLatLon = currentLatLon,
                                    selectedModeLabel = selectedModeLabel,
                                    routingBusy = routingBusy,
                                    canSaveGpx = previewPoints.size >= 2,
                                    plannedPoints = previewPoints,
                                    onSelectPickSlot = { slot ->
                                        activePlannerPickSlot = slot
                                        if (slot != null) {
                                            targetPickEnabled = false
                                            sheetExpanded = false
                                        }
                                    },
                                    onUpdateStart = { plannerStart = it },
                                    onUpdateVia = { idx, t ->
                                        plannerVias = plannerVias.toMutableList().apply { if (idx in indices) set(idx, t) }
                                    },
                                    onMoveVia = { from, to ->
                                        plannerVias = plannerVias.toMutableList().apply {
                                            if (from in indices && to in indices) {
                                                add(to, removeAt(from))
                                            }
                                        }
                                    },
                                    onAddVia = { if (plannerVias.size < 5) plannerVias = plannerVias + null },
                                    onRemoveVia = { idx ->
                                        plannerVias = plannerVias.toMutableList().apply { if (idx in indices) removeAt(idx) }
                                    },
                                    onReverseRoute = {
                                        val oldStart = plannerStart
                                        plannerStart = plannerEnd
                                        plannerEnd = oldStart
                                        plannerVias = plannerVias.reversed()
                                    },
                                    onToggleLoop = {
                                        plannerLoopEnabled = !plannerLoopEnabled
                                        if (plannerLoopEnabled && activePlannerPickSlot == PlannerSlot.End) {
                                            activePlannerPickSlot = null
                                        }
                                    },
                                    onGenerateRoute = { runPlannerRoute() },
                                    onSavePlannedGpx = { saveActiveRouteAsGpx() },
                                    onUpdateEnd = { plannerEnd = it },
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                                        placeholder = {
                                            Text(stringResource(R.string.nav_search_placeholder), style = MaterialTheme.typography.bodySmall)
                                        },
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
                                                    recenterTrigger += 1
                                                    destStatus = context.getString(R.string.nav_dest_picked, loc.name)
                                                    destStatusIsError = false
                                                }
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(loc.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                                Text(loc.displaySubtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Text(stringResource(R.string.nav_dest_select), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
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
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text(
                                                    "◆ $label$distTxt",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Text(
                                                    text = "★ ${stringResource(R.string.nav_fav_save_btn)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = sem.warn,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .clickable {
                                                            FavoritePlacesStore.addOrUpdate(context, label, tgt.latitude, tgt.longitude)
                                                            destStatus = context.getString(R.string.nav_fav_saved, label)
                                                            destStatusIsError = false
                                                        }
                                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                                Text(
                                                    text = stringResource(R.string.nav_dest_btn_clear),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .clickable { TargetGuidanceStore.clear(context) }
                                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(44.dp),
                                                    shape = RoundedCornerShape(12.dp),
                                                    enabled = !routingBusy,
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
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
                                                if (uiState.gpsLogLivePoints.size >= 2) {
                                                    OutlinedButton(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(44.dp),
                                                        shape = RoundedCornerShape(12.dp),
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                                        onClick = onStartTrackBack,
                                                    ) {
                                                        Text(stringResource(R.string.nav_action_trackback), maxLines = 1)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (hasRoute) {
                                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                ActiveRouteProgressPanel(
                                    context = context,
                                    scope = scope,
                                    uiState = uiState,
                                    onToggleOffRouteAlert = onToggleOffRouteAlert,
                                    onDownloadRouteCorridor = onDownloadRouteCorridor,
                                    onClearReferenceRoute = { clearRouteAndRoutingState() },
                                    onStatusMessage = { msg, isErr ->
                                        destStatus = msg
                                        destStatusIsError = isErr
                                    },
                                )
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
            }
        }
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
            onSwitchProfile = { next -> switchTransportProfile(next, inPlace = true) },
            onOpenCompass = { compassDialogVisible = true },
            onStopNavigation = { clearRouteAndRoutingState() },
            onDismiss = {
                fullScreenNavVisible = false
                targetPickEnabled = false
                activePlannerPickSlot = null
            },
        )
    }

    if (compassDialogVisible) {
        NavCompassFullScreenDialog(
            uiState = uiState,
            onClearReferenceRoute = { clearRouteAndRoutingState() },
            onDismiss = { compassDialogVisible = false },
        )
    }

    if (favoritesSheetVisible) {
        FavoritePlacesSheetDialog(
            favorites = favorites,
            onPick = { fav ->
                val tgt = NavTarget(fav.name, fav.latitude, fav.longitude)
                if (plannerMode) {
                    if (!plannerLoopEnabled && plannerEnd == null) plannerEnd = tgt
                    else if (plannerVias.size < 5) plannerVias = plannerVias + tgt
                    else if (!plannerLoopEnabled) plannerEnd = tgt
                } else {
                    TargetGuidanceStore.save(context, tgt)
                }
                favoritesSheetVisible = false
                sheetExpanded = true
                recenterTrigger += 1
                destStatus = context.getString(R.string.nav_dest_picked, fav.name)
                destStatusIsError = false
            },
            onEdit = { fav ->
                favoritesSheetVisible = false
                editingFavorite = fav
            },
            onDismiss = { favoritesSheetVisible = false },
        )
    }

    editingFavorite?.let { fav ->
        FavoritePlaceEditDialog(
            context = context,
            fav = fav,
            onDismiss = { editingFavorite = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MapToolsCollapsiblePanel(
    pickingNow: Boolean,
    headingUpEnabled: Boolean,
    autoZoomEnabled: Boolean,
    selectedBasemap: TrackMapBasemap,
    warnColor: androidx.compose.ui.graphics.Color,
    onTogglePick: () -> Unit,
    onToggleHeadingUp: () -> Unit,
    onToggleAutoZoom: () -> Unit,
    onRecenter: () -> Unit,
    onSelectBasemap: (TrackMapBasemap) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = com.gogogo.appgo.ui.common.MapOverlayPalette.ContainerDark.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, com.gogogo.appgo.ui.common.MapOverlayPalette.RimSubtle),
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.nav_map_group_tools),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.72f),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FloatingMapChip(
                        label = stringResource(if (pickingNow) R.string.nav_pick_map_on else R.string.nav_pick_map),
                        active = pickingNow,
                        activeColor = warnColor,
                        onClick = onTogglePick,
                    )
                    FloatingMapChip(
                        label = stringResource(if (headingUpEnabled) R.string.rec_map_heading_up else R.string.rec_map_north_up),
                        active = headingUpEnabled,
                        onClick = onToggleHeadingUp,
                    )
                    FloatingMapChip(
                        label = stringResource(if (autoZoomEnabled) R.string.nav_auto_zoom_on else R.string.nav_auto_zoom_off),
                        active = autoZoomEnabled,
                        onClick = onToggleAutoZoom,
                    )
                    FloatingMapChip(
                        label = stringResource(R.string.rec_map_recenter),
                        active = false,
                        onClick = onRecenter,
                    )
                }
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.16f),
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.nav_map_group_basemap),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.72f),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TrackMapBasemap.entries
                        .filter { it != TrackMapBasemap.OFFLINE_CANVAS }
                        .forEach { bm ->
                            FloatingMapChip(
                                label = bm.localizedLabel(),
                                active = selectedBasemap == bm,
                                onClick = { onSelectBasemap(bm) },
                            )
                        }
                }
            }
        }
    }
}

@Composable
private fun FloatingMapChip(
    label: String,
    active: Boolean,
    activeColor: androidx.compose.ui.graphics.Color? = null,
    onClick: () -> Unit,
) {
    val bg = when {
        active && activeColor != null -> activeColor
        active -> MaterialTheme.colorScheme.primary
        else -> com.gogogo.appgo.ui.common.MapOverlayPalette.ContainerDark
    }
    val rim = if (active) com.gogogo.appgo.ui.common.MapOverlayPalette.RimActive
    else com.gogogo.appgo.ui.common.MapOverlayPalette.RimSubtle
    Surface(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(999.dp),
        color = bg,
        shadowElevation = 4.dp,
        border = BorderStroke(if (active) 1.25.dp else 1.dp, rim),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                color = com.gogogo.appgo.ui.common.MapOverlayPalette.ForegroundLight,
                maxLines = 1,
            )
        }
    }
}
