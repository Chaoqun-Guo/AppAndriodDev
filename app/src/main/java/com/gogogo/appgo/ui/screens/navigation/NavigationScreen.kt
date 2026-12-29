package com.gogogo.appgo.ui.screens.navigation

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
import com.gogogo.appgo.data.BRouterSegmentManager
import com.gogogo.appgo.data.FavoritePlace
import com.gogogo.appgo.data.FavoritePlaceCategory
import com.gogogo.appgo.data.FavoritePlacesStore
import com.gogogo.appgo.data.GpsLogRepositoryProvider
import com.gogogo.appgo.data.GpxAnalytics
import com.gogogo.appgo.data.LocalBRouterEngine
import com.gogogo.appgo.data.OfflineBasemapOption
import com.gogogo.appgo.data.OfflineMapEstimator
import com.gogogo.appgo.data.OfflineMapManager
import com.gogogo.appgo.data.OfflineRouteCache
import com.gogogo.appgo.data.RouteCandidate
import com.gogogo.appgo.data.TargetGuidanceStore
import com.gogogo.appgo.domain.navigation.NavSessionStatus
import com.gogogo.appgo.domain.navigation.NavTarget
import com.gogogo.appgo.domain.navigation.NavTravelMode
import com.gogogo.appgo.domain.navigation.NavigationStateEngine
import com.gogogo.appgo.domain.navigation.RouteProgressCalculator
import com.gogogo.appgo.domain.navigation.TargetGuidanceCalculator
import com.gogogo.appgo.domain.navigation.TurnType
import com.gogogo.appgo.domain.weather.OpenMeteoGeocodingClient
import com.gogogo.appgo.domain.weather.WeatherLocationResult
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.MapLibreTrackView
import com.gogogo.appgo.ui.common.PlannerPin
import com.gogogo.appgo.ui.common.PlannerPinRole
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
@OptIn(ExperimentalFoundationApi::class)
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
    androidx.compose.runtime.LaunchedEffect(context) { FavoritePlacesStore.load(context) }
    var cachedRouteCount by remember { mutableIntStateOf(OfflineRouteCache.countCached(context)) }
    var selectedBasemap by rememberSaveable { mutableStateOf(TrackMapBasemap.OPENTOPO_HIKING) }
    var selectedProfile by rememberSaveable { mutableStateOf(BRouterProfile.HIKING_MOUNTAIN) }
    var plannerMode by rememberSaveable { mutableStateOf(false) }
    var plannerStart by remember { mutableStateOf<NavTarget?>(null) }
    var plannerVias by remember { mutableStateOf<List<NavTarget?>>(emptyList()) }
    var plannerEnd by remember { mutableStateOf<NavTarget?>(null) }
    var plannerLoopEnabled by rememberSaveable { mutableStateOf(false) }
    var activePlannerPickSlot by remember { mutableStateOf<PlannerSlot?>(null) }
    var editingFavorite by remember { mutableStateOf<FavoritePlace?>(null) }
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
    var candidateRoutes by remember { mutableStateOf<List<RouteCandidate>>(emptyList()) }
    var selectedCandidateIdx by remember { mutableIntStateOf(0) }
    var pendingRouteName by remember { mutableStateOf("") }
    var pendingRouteProfile by remember { mutableStateOf(BRouterProfile.HIKING_MOUNTAIN) }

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
        fullScreenNavVisible = true
    }

    fun routeWaypoints(
        routeName: String,
        waypoints: List<Pair<Double, Double>>,
        fallbackTarget: NavTarget? = null,
    ) {
        val activeProfile = selectedProfile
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
                maxAlternatives = 3,
            )
            routingBusy = false
            cachedRouteCount = OfflineRouteCache.countCached(context)
            res.onSuccess { list ->
                fallbackTarget?.let { TargetGuidanceStore.save(context, it) }
                searchResults = emptyList()
                pendingRouteName = routeName
                pendingRouteProfile = activeProfile
                candidateRoutes = list
                selectedCandidateIdx = 0
                recenterTrigger += 1
                destStatus = context.getString(R.string.nav_cand_ready_hint, list.size, modeText)
                destStatusIsError = false
            }.onFailure { err ->
                fallbackTarget?.let { TargetGuidanceStore.save(context, it) }
                destStatus = context.getString(R.string.nav_dest_route_fallback, err.message ?: "")
                destStatusIsError = true
            }
        }
    }

    fun routeToTarget(target: NavTarget) {
        val origin = currentLatLon
        if (origin == null) {
            destStatus = context.getString(R.string.nav_dest_no_gps)
            destStatusIsError = true
            return
        }
        val name = target.name.ifBlank { context.getString(R.string.nav_target_pin_default) }
        routeWaypoints(
            routeName = name,
            waypoints = listOf(origin, target.latitude to target.longitude),
            fallbackTarget = target,
        )
    }

    fun runPlannerRoute() {
        val startCoord = plannerStart?.let { it.latitude to it.longitude } ?: currentLatLon
        val viasNonNull = plannerVias.filterNotNull()
        val endStop = if (plannerLoopEnabled) null else plannerEnd
        if (startCoord == null || (!plannerLoopEnabled && endStop == null) || (plannerLoopEnabled && viasNonNull.isEmpty())) {
            destStatus = context.getString(R.string.nav_dest_no_gps)
            destStatusIsError = true
            return
        }
        val ordered = buildList {
            add(startCoord)
            viasNonNull.forEach { add(it.latitude to it.longitude) }
            if (plannerLoopEnabled) add(startCoord) else add(endStop!!.latitude to endStop.longitude)
        }
        val label = if (plannerLoopEnabled) {
            context.getString(R.string.nav_plan_loop)
        } else {
            endStop!!.name.ifBlank { context.getString(R.string.nav_target_pin_default) }
        }
        routeWaypoints(routeName = label, waypoints = ordered, fallbackTarget = endStop ?: viasNonNull.last())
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

    fun saveActiveRouteAsGpx() {
        val pts = candidateRoutes.getOrNull(selectedCandidateIdx)?.points ?: uiState.referenceRoutePoints
        if (pts.size < 2) return
        scope.launch {
            val stamp = java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmm"))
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
                // Quick Nav vs Multi-stop Route Planner toggle + cache counter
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
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    plannerMode = isPlan
                                    if (!isPlan) activePlannerPickSlot = null
                                },
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Text(
                                text = stringResource(strRes),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(vertical = 6.dp)
                                    .fillMaxWidth(),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                    if (cachedRouteCount > 0) {
                        Text(
                            text = stringResource(R.string.nav_cache_count, cachedRouteCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Favorites quick strip (always visible when user has saved places)
                if (favorites.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        favorites.forEach { fav ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = "${fav.category.glyph} ${fav.name}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.combinedClickable(
                                            onClick = {
                                                val tgt = NavTarget(fav.name, fav.latitude, fav.longitude)
                                                if (plannerMode) {
                                                    if (!plannerLoopEnabled && plannerEnd == null) plannerEnd = tgt
                                                    else if (plannerVias.size < 5) plannerVias = plannerVias + tgt
                                                    else if (!plannerLoopEnabled) plannerEnd = tgt
                                                } else {
                                                    TargetGuidanceStore.save(context, tgt)
                                                    destStatus = context.getString(R.string.nav_dest_picked, fav.name)
                                                    destStatusIsError = false
                                                }
                                            },
                                            onLongClick = { editingFavorite = fav },
                                        ),
                                    )
                                    Text(
                                        text = "×",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { FavoritePlacesStore.remove(context, fav.id) }
                                            .padding(horizontal = 3.dp),
                                    )
                                }
                            }
                        }
                    }
                }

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
                        canSaveGpx = (candidateRoutes.getOrNull(selectedCandidateIdx)?.points ?: uiState.referenceRoutePoints).size >= 2,
                        plannedPoints = candidateRoutes.getOrNull(selectedCandidateIdx)?.points ?: uiState.referenceRoutePoints,
                        onSelectPickSlot = { slot ->
                            activePlannerPickSlot = slot
                            if (slot != null) targetPickEnabled = false
                        },
                        onUpdateStart = { plannerStart = it },
                        onUpdateVia = { idx, t ->
                            plannerVias = plannerVias.toMutableList().apply { if (idx in indices) set(idx, t) }
                        },
                        onMoveVia = { from, to ->
                            plannerVias = plannerVias.toMutableList().apply {
                                if (from in indices && to in indices) {
                                    val moved = removeAt(from)
                                    add(to, moved)
                                }
                            }
                        },
                        onAddVia = { if (plannerVias.size < 5) plannerVias = plannerVias + null },
                        onRemoveVia = { idx ->
                            plannerVias = plannerVias.toMutableList().apply { if (idx in indices) removeAt(idx) }
                        },
                        onReverseRoute = {
                            val oldStart = plannerStart
                            val oldEnd = plannerEnd
                            plannerStart = oldEnd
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
                                    modifier = Modifier.weight(1.3f),
                                    enabled = !routingBusy,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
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
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                                    onClick = { compassDialogVisible = true },
                                ) {
                                    Text(stringResource(R.string.nav_dest_btn_compass), maxLines = 1)
                                }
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

        // Candidate Route Selection Card (preview & confirm BEFORE entering full-screen nav!)
        if (candidateRoutes.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                elevation = CardDefaults.cardElevation(defaultElevation = AppDimensions.TonalCard),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(R.string.nav_cand_title, candidateRoutes.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        candidateRoutes.forEachIndexed { idx, cand ->
                            val selected = idx == selectedCandidateIdx
                            val label = if (idx == 0) stringResource(R.string.nav_cand_primary)
                            else stringResource(R.string.nav_cand_alt, idx)
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        selectedCandidateIdx = idx
                                        recenterTrigger += 1
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer,
                                border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = when {
                                            cand.fromLocalEngine -> "$label · ${stringResource(R.string.nav_cand_local_engine)}"
                                            cand.fromCache -> "$label · ${stringResource(R.string.nav_cand_cached)}"
                                            else -> label
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${formatDistance(cand.distanceMeters, unitSystem)} · ↑${formatAltitude(cand.elevationGainMeters, unitSystem)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = cand.etaSeconds?.let { GpxAnalytics.formatCompactDuration(it) } ?: "--",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { candidateRoutes = emptyList() },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(stringResource(R.string.nav_cand_cancel), maxLines = 1)
                        }
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = { confirmCandidateAndStart() },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(stringResource(R.string.nav_cand_confirm_go), maxLines = 1)
                        }
                    }
                }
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
                val previewPoints = candidateRoutes.getOrNull(selectedCandidateIdx)?.points ?: uiState.referenceRoutePoints
                MapLibreTrackView(
                    points = uiState.gpsLogLivePoints,
                    basemap = selectedBasemap,
                    referencePoints = previewPoints,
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
                    targetPickEnabled = targetPickEnabled || activePlannerPickSlot != null,
                    maneuvers = uiState.navManeuvers,
                    plannerPins = plannerPins,
                    autoZoomEnabled = autoZoomEnabled,
                    desiredZoomLevel = desiredZoomLevel,
                    onMapPickTarget = { lat, lon ->
                        val picked = NavTarget(
                            name = String.format(Locale.US, "%.4f, %.4f", lat, lon),
                            latitude = lat,
                            longitude = lon,
                        )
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
                            destStatus = context.getString(R.string.nav_dest_picked, picked.name)
                            destStatusIsError = false
                        } else {
                            TargetGuidanceStore.save(context, picked)
                            targetPickEnabled = false
                            destStatus = context.getString(R.string.nav_dest_picked, picked.name)
                            destStatusIsError = false
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(390.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
                Text(
                    stringResource(
                        if (targetPickEnabled || activePlannerPickSlot != null) R.string.nav_pick_map_hint
                        else R.string.nav_map_hint
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (targetPickEnabled || activePlannerPickSlot != null) sem.warn
                    else MaterialTheme.colorScheme.onSurfaceVariant,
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
                        val sunsetMargin = remember(prog.estimatedRemainingSeconds, uiState.weather.sunsetTimeText) {
                            RouteProgressCalculator.computeSunsetMargin(
                                remainingSeconds = prog.estimatedRemainingSeconds,
                                sunsetTimeText = uiState.weather.sunsetTimeText,
                                nowSecondOfDay = java.time.LocalTime.now().toSecondOfDay().toLong(),
                            )
                        }
                        sunsetMargin?.let { sm ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                color = if (sm.marginMinutes >= 0) sem.safeBg else sem.dangerBg,
                            ) {
                                Text(
                                    text = if (sm.marginMinutes >= 0) {
                                        stringResource(R.string.hike_plan_sunset_ok, sm.etaClockText, sm.marginMinutes)
                                    } else {
                                        stringResource(R.string.hike_plan_sunset_late, sm.etaClockText, -sm.marginMinutes)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (sm.marginMinutes >= 0) sem.safe else sem.danger,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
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
                    // Active route offline .rd5 graph coverage indicator + one-tap missing-tile fetch
                    var rd5Tick by remember { mutableIntStateOf(0) }
                    var rd5Downloading by remember { mutableStateOf(false) }
                    val missingRd5 = remember(uiState.referenceRoutePoints, rd5Tick) {
                        val pts = uiState.referenceRoutePoints
                        if (pts.size < 2) emptyList()
                        else LocalBRouterEngine.missingSegmentFiles(
                            context,
                            listOf(
                                pts.minOf { it.latitude } to pts.minOf { it.longitude },
                                pts.maxOf { it.latitude } to pts.maxOf { it.longitude },
                            ),
                        )
                    }
                    if (uiState.referenceRoutePoints.size >= 2) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = if (missingRd5.isEmpty()) sem.safeBg else MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (missingRd5.isEmpty()) stringResource(R.string.nav_rd5_ready)
                                    else stringResource(R.string.nav_rd5_missing, missingRd5.joinToString(", ")),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (missingRd5.isEmpty()) sem.safe else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                if (missingRd5.isNotEmpty()) {
                                    Text(
                                        text = if (rd5Downloading) "…" else stringResource(R.string.nav_rd5_dl_btn),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(enabled = !rd5Downloading) {
                                                rd5Downloading = true
                                                scope.launch {
                                                    val pts = uiState.referenceRoutePoints
                                                    val tiles = com.gogogo.appgo.domain.navigation.BRouterSegmentTileHelper
                                                        .tilesForBounds(
                                                            pts.minOf { it.latitude }, pts.minOf { it.longitude },
                                                            pts.maxOf { it.latitude }, pts.maxOf { it.longitude },
                                                        )
                                                        .filter { it.fileName in missingRd5 }
                                                    val cancel = java.util.concurrent.atomic.AtomicBoolean(false)
                                                    var okCount = 0
                                                    tiles.forEach { t ->
                                                        val r = BRouterSegmentManager.downloadTile(context, t, cancel) { _, _ -> }
                                                        if (r.isSuccess) okCount++
                                                    }
                                                    rd5Downloading = false
                                                    rd5Tick++
                                                    destStatus = if (okCount == tiles.size) {
                                                        context.getString(R.string.nav_rd5_ready)
                                                    } else {
                                                        context.getString(R.string.nav_rd5_missing, missingRd5.joinToString(", "))
                                                    }
                                                    destStatusIsError = okCount != tiles.size
                                                }
                                            }
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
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

    editingFavorite?.let { fav ->
        var editName by remember(fav.id) { mutableStateOf(fav.name) }
        var editCat by remember(fav.id) { mutableStateOf(fav.category) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { editingFavorite = null },
            title = { Text(stringResource(R.string.nav_fav_edit_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.nav_fav_name_label)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(stringResource(R.string.nav_fav_cat_label), style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FavoritePlaceCategory.entries.forEach { cat ->
                            val labelRes = when (cat) {
                                FavoritePlaceCategory.GENERAL -> R.string.nav_fav_cat_general
                                FavoritePlaceCategory.HOME -> R.string.nav_fav_cat_home
                                FavoritePlaceCategory.PEAK -> R.string.nav_fav_cat_peak
                                FavoritePlaceCategory.WATER -> R.string.nav_fav_cat_water
                                FavoritePlaceCategory.CAMP -> R.string.nav_fav_cat_camp
                                FavoritePlaceCategory.PARKING -> R.string.nav_fav_cat_parking
                            }
                            AssistChip(
                                onClick = { editCat = cat },
                                label = { Text("${cat.glyph} ${stringResource(labelRes)}") },
                                border = if (editCat == cat) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                else AssistChipDefaults.assistChipBorder(enabled = true),
                            )
                        }
                    }
                }
            },
            dismissButton = {
                OutlinedButton(onClick = {
                    FavoritePlacesStore.remove(context, fav.id)
                    editingFavorite = null
                }) {
                    Text(stringResource(R.string.nav_fav_delete))
                }
            },
            confirmButton = {
                Button(
                    enabled = editName.isNotBlank(),
                    onClick = {
                        FavoritePlacesStore.updateMeta(context, fav.id, editName, editCat)
                        editingFavorite = null
                    },
                ) {
                    Text(stringResource(R.string.nav_fav_save_btn))
                }
            },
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
