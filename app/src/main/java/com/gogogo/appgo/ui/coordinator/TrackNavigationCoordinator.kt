package com.gogogo.appgo.ui.coordinator

import android.app.Application
import android.content.Context
import android.location.Location
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.gogogo.appgo.data.GpsLogRepository
import com.gogogo.appgo.domain.navigation.NavigationStateEngine
import com.gogogo.appgo.domain.navigation.OffRouteDetector
import com.gogogo.appgo.domain.navigation.RouteProgress
import com.gogogo.appgo.domain.navigation.WaypointProximityDetector
import com.gogogo.appgo.domain.safety.SosHelper
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.service.GpsRecordingSession
import com.gogogo.appgo.service.VoiceMilestoneAnnouncer
import com.gogogo.appgo.ui.AppUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Coordinates reference-route loading, track-back guidance, off-route detection,
 * waypoint proximity alerts, and haptic/voice notifications.
 */
class TrackNavigationCoordinator(
    private val app: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<AppUiState>,
    private val gpsLogRepository: GpsLogRepository,
    private val latestLocationProvider: () -> Location?,
    private val persistSettings: () -> Unit,
    private val voiceAnnouncerProvider: () -> VoiceMilestoneAnnouncer,
) {
    private var alertedWaypointKeys: Set<String> = emptySet()
    private var lastOffRouteVibrateMillis: Long = 0L
    private var activeTravelMode: com.gogogo.appgo.domain.navigation.NavTravelMode =
        com.gogogo.appgo.domain.navigation.NavTravelMode.HIKE
    private var activeProfile: com.gogogo.appgo.data.BRouterProfile? = null
    private var offRouteSinceMillis: Long = 0L
    private var lastAutoRerouteMillis: Long = 0L
    private var reroutingInFlight: Boolean = false
    private val navEngine = NavigationStateEngine()

    fun startTrackBackFromCurrent() {
        val points = uiState.value.gpsLogLivePoints
        if (points.size < 2) {
            uiState.update {
                it.copy(
                    gpsLogStatus = "当前轨迹点不足（至少需 2 个点），无法原路返航",
                    gpsLogStatusIsError = true,
                )
            }
            return
        }
        val reversed = points.reversed()
        navEngine.start("原路返航（当前轨迹）", reversed)
        uiState.update {
            it.copy(
                referenceRouteFileName = "原路返航（当前轨迹）",
                referenceRoutePoints = reversed,
                navManeuvers = navEngine.activeManeuvers(),
                trackBackActive = true,
                offRouteAlertEnabled = true,
                gpsLogStatus = "已开启原路返航，橙色虚线为返回路径（终点即起点）",
                gpsLogStatusIsError = false,
            )
        }
        syncOffRouteSettingsToSession()
        latestLocationProvider()?.let {
            evaluateOffRoute(it)
            updateTrackBackGuidance(it)
        }
    }

    fun updateTrackBackGuidance(location: Location) {
        val state = uiState.value
        if (!state.trackBackActive || state.referenceRoutePoints.isEmpty()) return
        val start = state.referenceRoutePoints.last()
        val guidance = SosHelper.computeTrackBackGuidance(
            currentLat = location.latitude,
            currentLon = location.longitude,
            startLat = start.latitude,
            startLon = start.longitude,
            pointCount = state.referenceRoutePoints.size,
        )
        uiState.update { it.copy(trackBackGuidance = guidance) }
    }

    fun startAdHocNavigation(
        routeName: String,
        points: List<GpsTrackPoint>,
        travelMode: com.gogogo.appgo.domain.navigation.NavTravelMode = com.gogogo.appgo.domain.navigation.NavTravelMode.HIKE,
        profile: com.gogogo.appgo.data.BRouterProfile? = null,
    ) {
        if (points.size < 2) return
        alertedWaypointKeys = emptySet()
        activeTravelMode = travelMode
        activeProfile = profile
        offRouteSinceMillis = 0L
        navEngine.start(routeName = routeName, points = points, travelMode = travelMode)
        uiState.update {
            it.copy(
                referenceRouteFileName = routeName,
                referenceRoutePoints = points,
                referenceRouteWaypoints = emptyList(),
                navManeuvers = navEngine.activeManeuvers(),
                nearbyWaypointHint = "",
                trackBackActive = false,
                trackBackGuidance = null,
                gpsLogStatus = "已开始步道导航：$routeName（${points.size} 点）",
                gpsLogStatusIsError = false,
            )
        }
        syncOffRouteSettingsToSession()
        latestLocationProvider()?.let { evaluateOffRoute(it) }
    }

    fun setReferenceRoute(fileName: String) {
        scope.launch {
            gpsLogRepository.readFileDetail(fileName)
                .onSuccess { detail ->
                    alertedWaypointKeys = emptySet()
                    navEngine.start(
                        routeName = fileName,
                        points = detail.points,
                        waypoints = detail.waypoints,
                        segmentBreakIndices = detail.segmentBreakIndices,
                    )
                    uiState.update {
                        it.copy(
                            referenceRouteFileName = fileName,
                            referenceRoutePoints = detail.points,
                            referenceRouteWaypoints = detail.waypoints,
                            navManeuvers = navEngine.activeManeuvers(),
                            nearbyWaypointHint = "",
                            gpsLogDetail = null,
                            gpsLogStatus = "已加载参考导航轨迹：$fileName（${detail.points.size} 点，${detail.waypoints.size} 航点）",
                            gpsLogStatusIsError = false,
                        )
                    }
                    syncOffRouteSettingsToSession()
                    latestLocationProvider()?.let { evaluateOffRoute(it) }
                }
                .onFailure { err ->
                    uiState.update {
                        it.copy(
                            gpsLogStatus = "加载参考轨迹失败: ${err.message ?: "格式异常"}",
                            gpsLogStatusIsError = true,
                        )
                    }
                }
        }
    }

    fun clearReferenceRoute() {
        alertedWaypointKeys = emptySet()
        activeProfile = null
        activeTravelMode = com.gogogo.appgo.domain.navigation.NavTravelMode.HIKE
        offRouteSinceMillis = 0L
        navEngine.stop()
        uiState.update {
            it.copy(
                referenceRouteFileName = null,
                referenceRoutePoints = emptyList(),
                referenceRouteWaypoints = emptyList(),
                nearbyWaypointHint = "",
                offRouteDistanceMeters = null,
                routeProgress = null,
                navSnapshot = null,
                navManeuvers = emptyList(),
                isOffRoute = false,
                trackBackActive = false,
                trackBackGuidance = null,
                gpsLogStatus = "已清除参考导航轨迹",
                gpsLogStatusIsError = false,
            )
        }
        syncOffRouteSettingsToSession()
    }

    fun setOffRouteAlertEnabled(enabled: Boolean) {
        uiState.update {
            it.copy(
                offRouteAlertEnabled = enabled,
                settings = it.settings.copy(offRouteAlertEnabled = enabled),
            )
        }
        persistSettings()
        syncOffRouteSettingsToSession()
    }

    fun setOffRouteThresholdMeters(meters: Int) {
        val clamped = meters.coerceIn(10, 200)
        uiState.update {
            it.copy(
                offRouteThresholdMeters = clamped,
                settings = it.settings.copy(offRouteThresholdMeters = clamped),
            )
        }
        persistSettings()
        syncOffRouteSettingsToSession()
        latestLocationProvider()?.let { evaluateOffRoute(it) }
    }

    fun syncOffRouteSettingsToSession() {
        val state = uiState.value
        GpsRecordingSession.update {
            it.copy(
                referenceRouteFileName = state.referenceRouteFileName,
                referenceRoutePoints = state.referenceRoutePoints,
                offRouteThresholdMeters = state.offRouteThresholdMeters,
                offRouteAlertEnabled = state.offRouteAlertEnabled,
                offRouteDistanceMeters = if (state.referenceRoutePoints.isEmpty()) null else it.offRouteDistanceMeters,
                isOffRoute = if (state.referenceRoutePoints.isEmpty()) false else it.isOffRoute,
                navSummary = if (state.referenceRoutePoints.isEmpty()) null else it.navSummary,
                voiceMilestonesEnabled = state.settings.voiceMilestonesEnabled,
            )
        }
    }

    fun evaluateOffRoute(location: Location) {
        val state = uiState.value
        val refPoints = state.referenceRoutePoints
        if (refPoints.isEmpty()) return
        if (navEngine.currentStatus() == com.gogogo.appgo.domain.navigation.NavSessionStatus.IDLE && refPoints.size >= 2) {
            navEngine.start(
                routeName = state.referenceRouteFileName.orEmpty(),
                points = refPoints,
                waypoints = state.referenceRouteWaypoints,
            )
        }
        val now = System.currentTimeMillis()
        val snap = navEngine.update(
            latitude = location.latitude,
            longitude = location.longitude,
            thresholdMeters = state.offRouteThresholdMeters.toDouble(),
            nowMillis = now,
            currentSpeedMps = if (location.hasSpeed()) location.speed.toDouble() else null,
        )
        val totalDist = snap.routeTotalMeters
        val progress = RouteProgress(
            closestIndex = snap.matchedIndex,
            progressFraction = snap.progressFraction,
            completedDistanceMeters = snap.completedMeters,
            remainingDistanceMeters = snap.remainingMeters,
            remainingElevationGainMeters = snap.remainingGainMeters,
            estimatedRemainingSeconds = snap.etaSeconds,
        ).takeIf { totalDist > 0.0 }
        val isOff = snap.status == com.gogogo.appgo.domain.navigation.NavSessionStatus.OFF_ROUTE
        val navCue = when (snap.status) {
            com.gogogo.appgo.domain.navigation.NavSessionStatus.OFF_ROUTE ->
                "偏航 ${(snap.offRouteDistanceMeters ?: 0.0).roundToInt()}m"
            com.gogogo.appgo.domain.navigation.NavSessionStatus.ARRIVED -> "已到达终点"
            com.gogogo.appgo.domain.navigation.NavSessionStatus.FOLLOWING ->
                snap.nextManeuver?.let { m ->
                    val d = (snap.distanceToNextManeuverMeters ?: 0.0).roundToInt()
                    val rem = if (snap.remainingMeters >= 1000.0) {
                        "%.1fkm".format(snap.remainingMeters / 1000.0)
                    } else "${snap.remainingMeters.roundToInt()}m"
                    "${d}m后${m.instruction} · 剩$rem"
                }
            com.gogogo.appgo.domain.navigation.NavSessionStatus.IDLE -> null
        }
        GpsRecordingSession.update { it.copy(navSummary = navCue, isOffRoute = isOff, offRouteDistanceMeters = snap.offRouteDistanceMeters) }

        uiState.update {
            it.copy(
                offRouteDistanceMeters = snap.offRouteDistanceMeters,
                routeProgress = progress,
                navSnapshot = snap,
                isOffRoute = isOff,
            )
        }

        if (snap.shouldVibrate && state.offRouteAlertEnabled && (now - lastOffRouteVibrateMillis) >= 20_000L) {
            lastOffRouteVibrateMillis = now
            triggerOffRouteVibration()
        }
        val prompt = snap.voicePromptToSpeak
        if (!prompt.isNullOrBlank() && state.offRouteAlertEnabled && state.settings.voiceMilestonesEnabled) {
            runCatching { voiceAnnouncerProvider().speak(prompt) }
        }

        // Silent background auto-reroute after sustained off-route (>15s, 60s cooldown)
        // Works online via BRouter OR 100% offline via local .rd5 segments + LocalBRouterEngine
        if (isOff) {
            if (offRouteSinceMillis == 0L) offRouteSinceMillis = now
            val prof = activeProfile
            val dest = refPoints.lastOrNull()
            val origin = location.latitude to location.longitude
            val target = dest?.let { it.latitude to it.longitude }
            val canRerouteNow = target != null && (
                com.gogogo.appgo.data.MapLibreStyleRegistry.isOnlineForMaps(app) ||
                    com.gogogo.appgo.data.LocalBRouterEngine.hasCoveringSegments(app, listOf(origin, target))
                )
            if (prof != null && target != null && canRerouteNow && !reroutingInFlight &&
                state.offRouteAlertEnabled &&
                (now - offRouteSinceMillis) >= 15_000L &&
                (now - lastAutoRerouteMillis) >= 60_000L
            ) {
                reroutingInFlight = true
                lastAutoRerouteMillis = now
                val routeName = state.referenceRouteFileName.orEmpty()
                scope.launch {
                    val res = com.gogogo.appgo.data.OfflineRouteCache.fetchWithCache(app, listOf(origin, target), prof)
                    reroutingInFlight = false
                    res.onSuccess { fetched ->
                        if (uiState.value.referenceRouteFileName == routeName && fetched.points.size >= 2) {
                            offRouteSinceMillis = 0L
                            navEngine.start(routeName, fetched.points, travelMode = activeTravelMode)
                            val msg = if (fetched.fromLocalEngine) "已离线重新规划路线（本地 .rd5）" else "已自动为您重新规划路线"
                            uiState.update { cur ->
                                cur.copy(
                                    referenceRoutePoints = fetched.points,
                                    navManeuvers = navEngine.activeManeuvers(),
                                    isOffRoute = false,
                                    gpsLogStatus = msg,
                                    gpsLogStatusIsError = false,
                                )
                            }
                            if (uiState.value.settings.voiceMilestonesEnabled) {
                                runCatching { voiceAnnouncerProvider().speak(msg) }
                            }
                        }
                    }
                }
            }
        } else {
            offRouteSinceMillis = 0L
        }
    }

    fun evaluateWaypointProximity(location: Location) {
        val state = uiState.value
        val now = System.currentTimeMillis()
        val candidates = (state.referenceRouteWaypoints + state.gpsLogLiveWaypoints.filter {
            it.timestampMillis <= 0L || (now - it.timestampMillis) > 30_000L
        }).distinctBy { WaypointProximityDetector.waypointKey(it) }
        if (candidates.isEmpty()) return

        val check = WaypointProximityDetector.check(
            currentLat = location.latitude,
            currentLon = location.longitude,
            waypoints = candidates,
            alertedKeys = alertedWaypointKeys,
            alertRadiusMeters = 80.0,
        )
        alertedWaypointKeys = check.updatedAlertedKeys
        val hit = check.newlyEntered.firstOrNull() ?: return
        val msg = "前方约 ${hit.distanceMeters.roundToInt()}m 到达航点：${hit.waypoint.name}（${hit.waypoint.category.label}）"
        uiState.update { it.copy(nearbyWaypointHint = msg) }
        if (state.offRouteAlertEnabled) {
            triggerOffRouteVibration()
        }
        if (state.settings.voiceMilestonesEnabled) {
            runCatching { voiceAnnouncerProvider().speak(msg) }
        }
    }

    private fun triggerOffRouteVibration() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                app.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (vibrator.hasVibrator()) {
                vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 120, 250), -1))
            }
        }
    }
}
