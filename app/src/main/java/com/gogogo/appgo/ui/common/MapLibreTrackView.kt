package com.gogogo.appgo.ui.common

import android.annotation.SuppressLint
import android.view.MotionEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.mutableIntStateOf
import com.gogogo.appgo.data.ContourLabelPoint
import com.gogogo.appgo.data.ContourSegment
import org.maplibre.android.style.layers.PropertyFactory.visibility
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.gogogo.appgo.data.ElevationProfilePoint
import com.gogogo.appgo.data.MapLibreStyleRegistry
import com.gogogo.appgo.data.MapOverlayPrefsStore
import com.gogogo.appgo.data.OfflineDemGrid
import com.gogogo.appgo.data.OfflineElevationCache
import com.gogogo.appgo.data.OfflineMapManager
import com.gogogo.appgo.data.TerrariumElevationTileCache
import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.domain.weather.OpenMeteoElevationClient
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

enum class TrackMapBasemap(val label: String, val attribution: String) {
    OPENTOPO_HIKING(
        label = "等高线+步道",
        attribution = "© OpenTopoMap (CC-BY-SA 3.0) · © Waymarked Trails (CC-BY-SA 3.0 DE) · © OpenStreetMap (ODbL) · SRTM",
    ),
    OPENTOPO_HILLSHADE(
        label = "山体阴影",
        attribution = "© OpenTopoMap (CC-BY-SA 3.0) · Tilezen/Joerd Terrarium DEM · © Waymarked Trails · © OSM (ODbL)",
    ),
    OPENTOPO(
        label = "地形等高线",
        attribution = "© OpenTopoMap (CC-BY-SA 3.0) · © OpenStreetMap contributors (ODbL) · SRTM",
    ),
    OSM_STANDARD(
        label = "标准地图",
        attribution = "© OpenStreetMap contributors (ODbL)",
    ),
    OPENFREEMAP_VECTOR(
        label = "矢量地图",
        attribution = "OpenFreeMap © OpenMapTiles · © OpenStreetMap contributors (ODbL)",
    ),
    OFFLINE_CANVAS(
        label = "离线轨迹图",
        attribution = "Local equirectangular projection (offline)",
    ),
}

@androidx.compose.runtime.Composable
fun TrackMapBasemap.localizedLabel(): String = androidx.compose.ui.res.stringResource(
    when (this) {
        TrackMapBasemap.OPENTOPO_HIKING -> com.gogogo.appgo.R.string.basemap_hiking
        TrackMapBasemap.OPENTOPO_HILLSHADE -> com.gogogo.appgo.R.string.basemap_hillshade
        TrackMapBasemap.OPENTOPO -> com.gogogo.appgo.R.string.basemap_topo
        TrackMapBasemap.OSM_STANDARD -> com.gogogo.appgo.R.string.basemap_osm
        TrackMapBasemap.OPENFREEMAP_VECTOR -> com.gogogo.appgo.R.string.basemap_vector
        TrackMapBasemap.OFFLINE_CANVAS -> com.gogogo.appgo.R.string.basemap_canvas
    }
)


@SuppressLint("ClickableViewAccessibility")
@Composable
fun MapLibreTrackView(
    points: List<GpsTrackPoint>,
    basemap: TrackMapBasemap,
    modifier: Modifier = Modifier,
    referencePoints: List<GpsTrackPoint> = emptyList(),
    alternativePoints: List<List<GpsTrackPoint>> = emptyList(),
    multiCompareTracks: List<Pair<List<GpsTrackPoint>, String>> = emptyList(),
    waypoints: List<GpsWaypoint> = emptyList(),
    highlightPoint: GpsTrackPoint? = null,
    currentLocation: Pair<Double, Double>? = null,
    autoFollowCamera: Boolean = true,
    recenterTrigger: Int = 0,
    showControls: Boolean = false,
    showOfflineContours: Boolean = false,
    offlineRegionsKey: List<Long> = emptyList(),
    segmentBreakIndices: Set<Int> = emptySet(),
    rejoinPoint: Pair<Double, Double>? = null,
    headingDegrees: Float? = null,
    headingUpEnabled: Boolean = false,
    targetPoint: Pair<Double, Double>? = null,
    targetPickEnabled: Boolean = false,
    onMapPickTarget: ((Double, Double) -> Unit)? = null,
    maneuvers: List<com.gogogo.appgo.domain.navigation.NavManeuver> = emptyList(),
    plannerPins: List<PlannerPin> = emptyList(),
    autoZoomEnabled: Boolean = false,
    desiredZoomLevel: Double? = null,
    topOverlayInsetDp: Int = 0,
    bottomOverlayInsetDp: Int = 0,
    measureOverlayBottomDp: Int = 8,
    fallbackCenter: Pair<Double, Double>? = null,
    fitTopPaddingDp: Int = 36,
    fitBottomPaddingDp: Int = 36,
    onOpenCompass: (() -> Unit)? = null,
    onNavigateDrawnLine: ((List<GpsTrackPoint>) -> Unit)? = null,
    trackColorMode: com.gogogo.appgo.domain.navigation.TrackColorMode = com.gogogo.appgo.domain.navigation.TrackColorMode.SOLID,
    referenceColorMode: com.gogogo.appgo.domain.navigation.TrackColorMode = com.gogogo.appgo.domain.navigation.TrackColorMode.SOLID,
    maxHrBpm: Int = 192,
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    remember(context) { MapOverlayPrefsStore.ensureContoursLoaded(context); true }
    val contoursPref by MapOverlayPrefsStore.contoursVisibleFlow.collectAsState()
    val contoursVisible = showOfflineContours && contoursPref
    var cameraTick by remember { mutableIntStateOf(0) }
    val cachedDemGrids = remember(showOfflineContours, recenterTrigger, offlineRegionsKey) {
        if (showOfflineContours) OfflineElevationCache.loadAllGrids(context) else emptyList()
    }
    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var liveContourPayload by remember {
        mutableStateOf<Triple<List<ContourSegment>, List<ContourSegment>, List<ContourLabelPoint>>?>(null)
    }
    // Debounced high-res vector contour generation from locally cached Terrarium Z12 DEM tiles
    LaunchedEffect(contoursVisible, mapInstance, cameraTick) {
        if (!contoursVisible) {
            liveContourPayload = null
            return@LaunchedEffect
        }
        val map = mapInstance ?: return@LaunchedEffect
        kotlinx.coroutines.delay(250L)
        val vis = map.projection.visibleRegion.latLngBounds
        val bounds = com.gogogo.appgo.data.OfflineMapEstimator.normalizeBounds(
            vis.latitudeNorth, vis.longitudeEast, vis.latitudeSouth, vis.longitudeWest,
        )
        // Skip generating dense local contours when zoomed way out (raster contours cover Z10-Z12 cleanly)
        if (map.cameraPosition.zoom < 13.0) {
            liveContourPayload = null
            return@LaunchedEffect
        }
        val computed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val grid = TerrariumElevationTileCache.sampleLocalGridForBounds(context, bounds, rows = 25, cols = 25)
                ?: return@withContext null
            val interval = grid.autoContourIntervalMeters()
            val majorStep = (interval * 2).coerceAtLeast(1)
            val segs = grid.generateContourSegments(interval)
            val minor = ArrayList<ContourSegment>()
            val major = ArrayList<ContourSegment>()
            segs.forEach { s -> if (s.levelMeters % majorStep == 0) major.add(s) else minor.add(s) }
            val labels = grid.generateContourLabelPoints(segs, interval)
            Triple(minor, major, labels)
        }
        if (computed != null) liveContourPayload = computed
    }
    val cachedContourPayload = remember(cachedDemGrids, liveContourPayload) {
        liveContourPayload ?: run {
            val minor = ArrayList<ContourSegment>()
            val major = ArrayList<ContourSegment>()
            val labels = ArrayList<ContourLabelPoint>()
            cachedDemGrids.forEach { grid ->
                val interval = grid.autoContourIntervalMeters()
                val majorStep = (interval * 2).coerceAtLeast(1)
                val segs = grid.generateContourSegments(interval)
                segs.forEach { s ->
                    if (s.levelMeters % majorStep == 0) major.add(s) else minor.add(s)
                }
                labels.addAll(grid.generateContourLabelPoints(segs, interval))
            }
            Triple(minor, major, labels)
        }
    }
    var drawMode by remember { mutableStateOf(false) }
    var drawnPoints by remember { mutableStateOf<List<Pair<Double, Double>>>(emptyList()) }
    var lastTapElevation by remember { mutableStateOf<Double?>(null) }
    var lastTapSource by remember { mutableStateOf("") }
    var elevationLoading by remember { mutableStateOf(false) }
    var drawnProfile by remember { mutableStateOf<List<ElevationProfilePoint>>(emptyList()) }
    var drawnProfileLoading by remember { mutableStateOf(false) }
    var snappingTrail by remember { mutableStateOf(false) }
    var isOnlineMap by remember { mutableStateOf(MapLibreStyleRegistry.isOnlineForMaps(context)) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    // Track real-time network state so MapLibre prefers online tiles and falls back cleanly when offline
    DisposableEffect(context) {
        val cm = context.applicationContext.getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
            as? android.net.ConnectivityManager
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                isOnlineMap = MapLibreStyleRegistry.isOnlineForMaps(context)
            }
            override fun onLost(network: android.net.Network) {
                isOnlineMap = MapLibreStyleRegistry.isOnlineForMaps(context)
            }
            override fun onCapabilitiesChanged(
                network: android.net.Network,
                caps: android.net.NetworkCapabilities,
            ) {
                isOnlineMap = caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }
        }
        runCatching { cm?.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { cm?.unregisterNetworkCallback(callback) } }
    }
    LaunchedEffect(isOnlineMap) {
        runCatching { MapLibre.setConnected(isOnlineMap) }
    }

    val mapView = rememberManagedMapView()
    var loadedStyle by remember { mutableStateOf<Style?>(null) }
    var hasFittedInitialCamera by remember { mutableStateOf(false) }
    var hasAppliedFallbackCamera by remember { mutableStateOf(false) }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->
            map.uiSettings.isCompassEnabled = !(showControls && headingDegrees != null)
            map.uiSettings.isAttributionEnabled = true
            map.uiSettings.attributionGravity = android.view.Gravity.BOTTOM or android.view.Gravity.START
            map.uiSettings.setAttributionMargins(16, 0, 0, 16)
            map.uiSettings.isLogoEnabled = false
            var lastMoveEmit = 0L
            map.addOnCameraMoveListener {
                val now = System.currentTimeMillis()
                if (now - lastMoveEmit >= 80L) {
                    lastMoveEmit = now
                    cameraTick++
                }
            }
            map.addOnCameraIdleListener { cameraTick++ }
            mapInstance = map
        }
    }

    // Load style ONLY when basemap changes (avoids flickering/reloading tiles on every GPS point).
    LaunchedEffect(mapInstance, basemap) {
        val map = mapInstance ?: return@LaunchedEffect
        val styleUri = when (basemap) {
            TrackMapBasemap.OPENTOPO_HIKING -> MapLibreStyleRegistry.OPENTOPO_HIKING_ASSET_URI
            TrackMapBasemap.OPENTOPO_HILLSHADE -> MapLibreStyleRegistry.OPENTOPO_HILLSHADE_URL
            TrackMapBasemap.OPENTOPO -> MapLibreStyleRegistry.OPENTOPO_ASSET_URI
            TrackMapBasemap.OSM_STANDARD -> MapLibreStyleRegistry.OSM_ASSET_URI
            TrackMapBasemap.OPENFREEMAP_VECTOR -> MapLibreStyleRegistry.OPENFREEMAP_VECTOR_URL
            TrackMapBasemap.OFFLINE_CANVAS -> return@LaunchedEffect
        }
        loadedStyle = null
        map.setStyle(Style.Builder().fromUri(styleUri)) { style ->
            ensureOverlayLayers(style)
            loadedStyle = style
        }
    }

    val density = LocalDensity.current
    var inspectedWaypoint by remember { mutableStateOf<GpsWaypoint?>(null) }
    val wptHitPx = with(density) { 22.dp.toPx() }
    // Listen for map taps: target-pick mode sets navigation destination; draw/measure adds vertices;
    // tapping a waypoint opens its preview bubble (note + photo thumbnail); otherwise fetches elevation!
    DisposableEffect(mapInstance, drawMode, showControls, targetPickEnabled, onMapPickTarget, waypoints) {
        val map = mapInstance ?: return@DisposableEffect onDispose {}
        val clickListener = MapLibreMap.OnMapClickListener { latLng ->
            if (targetPickEnabled && onMapPickTarget != null) {
                onMapPickTarget(latLng.latitude, latLng.longitude)
                return@OnMapClickListener true
            }
            if (!drawMode && waypoints.isNotEmpty()) {
                val screenPt = map.projection.toScreenLocation(latLng)
                val hitRect = android.graphics.RectF(
                    screenPt.x - wptHitPx,
                    screenPt.y - wptHitPx,
                    screenPt.x + wptHitPx,
                    screenPt.y + wptHitPx,
                )
                val hits = runCatching { map.queryRenderedFeatures(hitRect, WPT_LAYER_ID) }.getOrDefault(emptyList())
                val hitIdx = hits.firstOrNull()
                    ?.takeIf { it.hasProperty("idx") }
                    ?.getNumberProperty("idx")
                    ?.toInt()
                val matchedWpt = hitIdx?.let { waypoints.getOrNull(it) }
                if (matchedWpt != null) {
                    inspectedWaypoint = matchedWpt
                    return@OnMapClickListener true
                }
            }
            if (drawMode) {
                drawnPoints = drawnPoints + (latLng.latitude to latLng.longitude)
            }
            if (drawMode || showControls) {
                elevationLoading = true
                scope.launch {
                    val terrarium = TerrariumElevationTileCache.lookupElevation(
                        context = context,
                        latitude = latLng.latitude,
                        longitude = latLng.longitude,
                    )
                    if (terrarium != null) {
                        lastTapElevation = terrarium.meters
                        lastTapSource = terrarium.sourceLabel
                    } else {
                        val remote = OpenMeteoElevationClient.fetchElevationMeters(latLng.latitude, latLng.longitude)
                        if (remote != null) {
                            lastTapElevation = remote
                            lastTapSource = "DEM"
                        } else {
                            val offline = OfflineElevationCache.findCoveringElevation(context, latLng.latitude, latLng.longitude)
                            lastTapElevation = offline
                            lastTapSource = if (offline != null) resources.getString(com.gogogo.appgo.R.string.map_ele_source_offline_dem) else ""
                        }
                    }
                    elevationLoading = false
                }
            }
            drawMode
        }
        map.addOnMapClickListener(clickListener)
        onDispose { map.removeOnMapClickListener(clickListener) }
    }

    // Keep permanent offline-region contours synced to loaded style
    LaunchedEffect(loadedStyle, cachedContourPayload, contoursVisible) {
        val style = loadedStyle ?: return@LaunchedEffect
        val (minorSegs, majorSegs, _) = cachedContourPayload
        val vis = if (contoursVisible && (minorSegs.isNotEmpty() || majorSegs.isNotEmpty())) {
            Property.VISIBLE
        } else Property.NONE

        style.getSourceAs<GeoJsonSource>(OFFLINE_CONTOUR_MINOR_SOURCE_ID)?.setGeoJson(
            FeatureCollection.fromFeatures(
                if (contoursVisible) minorSegs.map { seg ->
                    Feature.fromGeometry(
                        LineString.fromLngLats(
                            listOf(Point.fromLngLat(seg.lon1, seg.lat1), Point.fromLngLat(seg.lon2, seg.lat2))
                        )
                    )
                } else emptyList()
            )
        )
        style.getSourceAs<GeoJsonSource>(OFFLINE_CONTOUR_MAJOR_SOURCE_ID)?.setGeoJson(
            FeatureCollection.fromFeatures(
                if (contoursVisible) majorSegs.map { seg ->
                    Feature.fromGeometry(
                        LineString.fromLngLats(
                            listOf(Point.fromLngLat(seg.lon1, seg.lat1), Point.fromLngLat(seg.lon2, seg.lat2))
                        )
                    )
                } else emptyList()
            )
        )
        style.getLayer(OFFLINE_CONTOUR_MINOR_LAYER_ID)?.setProperties(visibility(vis))
        style.getLayer(OFFLINE_CONTOUR_MAJOR_LAYER_ID)?.setProperties(visibility(vis))
    }

    // Update drawn/measured line overlay smoothly & compute elevation trend profile along it
    LaunchedEffect(loadedStyle, drawnPoints) {
        val style = loadedStyle ?: return@LaunchedEffect
        val lineGeo = drawnPoints.map { Point.fromLngLat(it.second, it.first) }
        style.getSourceAs<GeoJsonSource>(MEASURE_LINE_SOURCE_ID)?.setGeoJson(
            if (lineGeo.size >= 2) {
                FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(lineGeo)))
            } else {
                FeatureCollection.fromFeatures(emptyArray())
            }
        )
        style.getSourceAs<GeoJsonSource>(MEASURE_PTS_SOURCE_ID)?.setGeoJson(
            FeatureCollection.fromFeatures(lineGeo.map { Feature.fromGeometry(it) })
        )
    }

    LaunchedEffect(drawnPoints) {
        if (drawnPoints.size < 2) {
            drawnProfile = emptyList()
            drawnProfileLoading = false
            return@LaunchedEffect
        }
        val samples = OfflineDemGrid.buildPolylineSamples(drawnPoints, samples = 20)
        if (samples.size < 2) {
            drawnProfile = emptyList()
            return@LaunchedEffect
        }
        drawnProfileLoading = true
        val remote = OpenMeteoElevationClient.fetchElevationsMeters(samples.map { it.first to it.second })
        val resolved = samples.mapIndexedNotNull { idx, (lat, lon, dist) ->
            val ele = TerrariumElevationTileCache.lookupCachedOnly(context, lat, lon)
                ?: remote.getOrNull(idx)
                ?: OfflineElevationCache.findCoveringElevation(context, lat, lon)
            ele?.let { ElevationProfilePoint(dist, it, lat, lon) }
        }
        drawnProfile = resolved
        drawnProfileLoading = false
    }

    val padLeftPx = with(density) { 36.dp.toPx().roundToInt() }
    val padRightPx = with(density) { 56.dp.toPx().roundToInt() }
    val padTopPx = with(density) { (fitTopPaddingDp + 24).dp.toPx().roundToInt() }
    val padBottomPx = with(density) { (fitBottomPaddingDp + 24).dp.toPx().roundToInt() }

    // Update GeoJSON sources smoothly in-place whenever track points or current location change.
    LaunchedEffect(loadedStyle, points, referencePoints, alternativePoints, multiCompareTracks, waypoints, highlightPoint, currentLocation, segmentBreakIndices, rejoinPoint, targetPoint, headingDegrees, cameraTick, trackColorMode, referenceColorMode, maxHrBpm) {
        val style = loadedStyle ?: return@LaunchedEffect
        val map = mapInstance ?: return@LaunchedEffect
        val curZoom = map.cameraPosition.zoom
        updateOverlayData(
            style = style,
            points = points,
            referencePoints = referencePoints,
            alternativePoints = alternativePoints,
            multiCompareTracks = multiCompareTracks,
            waypoints = waypoints,
            highlightPoint = highlightPoint,
            currentLocation = currentLocation,
            segmentBreakIndices = segmentBreakIndices,
            rejoinPoint = rejoinPoint,
            targetPoint = targetPoint,
            headingDegrees = headingDegrees,
            zoomLevel = curZoom,
            trackColorMode = trackColorMode,
            referenceColorMode = referenceColorMode,
            maxHrBpm = maxHrBpm,
        )
        if (!hasFittedInitialCamera && (points.isNotEmpty() || referencePoints.isNotEmpty() || alternativePoints.isNotEmpty() || multiCompareTracks.isNotEmpty() || waypoints.isNotEmpty() || targetPoint != null || plannerPins.isNotEmpty() || currentLocation != null)) {
            fitCamera(
                map = map,
                points = points,
                referencePoints = referencePoints,
                alternativePoints = alternativePoints,
                multiCompareTracks = multiCompareTracks,
                targetPoint = targetPoint,
                plannerPins = plannerPins,
                currentLocation = currentLocation,
                padLeft = padLeftPx,
                padTop = padTopPx,
                padRight = padRightPx,
                padBottom = padBottomPx,
                animate = false,
            )
            hasFittedInitialCamera = true
        } else if (!hasFittedInitialCamera && !hasAppliedFallbackCamera && fallbackCenter != null) {
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(fallbackCenter.first, fallbackCenter.second), 11.5))
            hasAppliedFallbackCamera = true
        } else if (autoFollowCamera && currentLocation != null && points.size <= 1 && referencePoints.isEmpty() && alternativePoints.isEmpty()) {
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(currentLocation.first, currentLocation.second), 15.5))
        }
    }

    LaunchedEffect(recenterTrigger, loadedStyle) {
        if (recenterTrigger > 0 && loadedStyle != null) {
            val map = mapInstance ?: return@LaunchedEffect
            fitCamera(
                map = map,
                points = points,
                referencePoints = referencePoints,
                alternativePoints = alternativePoints,
                targetPoint = targetPoint,
                plannerPins = plannerPins,
                currentLocation = currentLocation,
                padLeft = padLeftPx,
                padTop = padTopPx,
                padRight = padRightPx,
                padBottom = padBottomPx,
                animate = true,
            )
        }
    }

    LaunchedEffect(mapInstance, autoZoomEnabled, desiredZoomLevel, currentLocation) {
        val map = mapInstance ?: return@LaunchedEffect
        val targetZoom = desiredZoomLevel?.takeIf { it.isFinite() } ?: return@LaunchedEffect
        if (!autoZoomEnabled) return@LaunchedEffect
        if (kotlin.math.abs(map.cameraPosition.zoom - targetZoom) < 0.45) return@LaunchedEffect
        val builder = org.maplibre.android.camera.CameraPosition.Builder(map.cameraPosition)
            .zoom(targetZoom)
        currentLocation?.let { (lat, lon) ->
            builder.target(LatLng(lat, lon))
        }
        map.animateCamera(CameraUpdateFactory.newCameraPosition(builder.build()), 450)
    }

    var lastAppliedBearing by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(mapInstance, headingUpEnabled, headingDegrees) {
        val map = mapInstance ?: return@LaunchedEffect
        if (!headingUpEnabled) {
            if (lastAppliedBearing != null && lastAppliedBearing != 0f) {
                lastAppliedBearing = 0f
                val target = org.maplibre.android.camera.CameraPosition.Builder(map.cameraPosition)
                    .bearing(0.0)
                    .build()
                map.animateCamera(CameraUpdateFactory.newCameraPosition(target), 220)
            }
            return@LaunchedEffect
        }
        val heading = headingDegrees ?: return@LaunchedEffect
        val prev = lastAppliedBearing
        if (prev != null) {
            var diff = (heading - prev) % 360f
            if (diff > 180f) diff -= 360f
            if (diff < -180f) diff += 360f
            if (kotlin.math.abs(diff) < 1.5f) return@LaunchedEffect
        }
        lastAppliedBearing = heading
        val builder = org.maplibre.android.camera.CameraPosition.Builder(map.cameraPosition)
            .bearing(heading.toDouble())
        currentLocation?.let { (lat, lon) ->
            builder.target(LatLng(lat, lon))
        }
        map.animateCamera(CameraUpdateFactory.newCameraPosition(builder.build()), 120)
    }

    val drawnDistanceMeters = remember(drawnPoints) {
        if (drawnPoints.size < 2) 0.0
        else (1 until drawnPoints.size).sumOf { i ->
            ReplayDomain.haversineMeters(
                drawnPoints[i - 1].first,
                drawnPoints[i - 1].second,
                drawnPoints[i].first,
                drawnPoints[i].second,
            )
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
        )
        // Projected numeric elevation labels along offline-region contour lines (throttled & capped)
        val mapForLabels = mapInstance
        if (contoursVisible && mapForLabels != null) {
            ContourLabelOverlay(
                map = mapForLabels,
                mapView = mapView,
                labels = cachedContourPayload.third,
                cameraTick = cameraTick,
                maxLabels = 24,
                minSpacingDp = 42f,
            )
        }
        if (maneuvers.isNotEmpty() && mapForLabels != null) {
            ManeuverLabelOverlay(
                map = mapForLabels,
                mapView = mapView,
                maneuvers = maneuvers,
                cameraTick = cameraTick,
                maxLabels = 12,
                minSpacingDp = 56f,
            )
        }
        if (plannerPins.isNotEmpty() && mapForLabels != null) {
            PlannerPinOverlay(
                map = mapForLabels,
                mapView = mapView,
                pins = plannerPins,
                cameraTick = cameraTick,
            )
        }
        if (showControls) {
            // Unified right-side vertical dock: live mini compass (opens full-screen compass),
            // online/offline badge, zoom, recenter, draw-line, and offline contours.
            // Keeps the entire left side of the map completely clear.
            var liveMapBearing by remember { mutableStateOf(0f) }
            androidx.compose.runtime.DisposableEffect(mapInstance) {
                val map = mapInstance
                if (map == null) return@DisposableEffect onDispose {}
                liveMapBearing = map.cameraPosition.bearing.toFloat()
                val listener = MapLibreMap.OnCameraMoveListener {
                    val b = map.cameraPosition.bearing.toFloat()
                    if (kotlin.math.abs(b - liveMapBearing) >= 0.8f) {
                        liveMapBearing = b
                    }
                }
                map.addOnCameraMoveListener(listener)
                onDispose { map.removeOnCameraMoveListener(listener) }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(
                        end = 6.dp,
                        top = (8 + topOverlayInsetDp).coerceAtLeast(0).dp,
                        bottom = (bottomOverlayInsetDp + 8).coerceAtLeast(0).dp,
                    )
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if ((headingDegrees != null && headingDegrees.isFinite()) || onOpenCompass != null) {
                    MiniMapCompassBadge(
                        headingDegrees = headingDegrees,
                        mapBearingDegrees = liveMapBearing,
                        onClick = onOpenCompass,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MapOverlayPalette.ContainerDark,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MapOverlayPalette.RimSubtle),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .padding(top = 2.dp, bottom = 2.dp)
                        .width(44.dp),
                ) {
                    Text(
                        text = androidx.compose.ui.res.stringResource(
                            if (isOnlineMap) com.gogogo.appgo.R.string.map_source_online
                            else com.gogogo.appgo.R.string.map_source_offline
                        ),
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isOnlineMap) MapOverlayPalette.OnlineAccent else MapOverlayPalette.OfflineAccent,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 3.dp),
                    )
                }
                MapControlCircleButton(label = "+", contentDescription = androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.map_cd_zoom_in)) {
                    mapInstance?.animateCamera(CameraUpdateFactory.zoomIn())
                }
                MapControlCircleButton(label = "−", contentDescription = androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.map_cd_zoom_out)) {
                    mapInstance?.animateCamera(CameraUpdateFactory.zoomOut())
                }
                MapControlCircleButton(label = "⌖", contentDescription = androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.map_cd_center)) {
                    val map = mapInstance ?: return@MapControlCircleButton
                    if (currentLocation != null) {
                        map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(currentLocation.first, currentLocation.second), 15.5))
                    } else {
                        fitCamera(
                            map = map,
                            points = points,
                            referencePoints = referencePoints,
                            alternativePoints = alternativePoints,
                            multiCompareTracks = multiCompareTracks,
                            targetPoint = targetPoint,
                            plannerPins = plannerPins,
                            currentLocation = currentLocation,
                            padLeft = padLeftPx,
                            padTop = padTopPx,
                            padRight = padRightPx,
                            padBottom = padBottomPx,
                            animate = true,
                        )
                    }
                }
                MapControlCircleButton(
                    label = "✎",
                    contentDescription = androidx.compose.ui.res.stringResource(
                        if (drawMode) com.gogogo.appgo.R.string.map_cd_draw_exit else com.gogogo.appgo.R.string.map_cd_draw_enter,
                    ),
                    active = drawMode,
                ) {
                    drawMode = !drawMode
                }
                if (showOfflineContours && (cachedDemGrids.isNotEmpty() || liveContourPayload != null || !contoursPref)) {
                    MapControlCircleButton(
                        label = "等",
                        contentDescription = androidx.compose.ui.res.stringResource(
                            if (contoursVisible) com.gogogo.appgo.R.string.map_cd_contours_hide else com.gogogo.appgo.R.string.map_cd_contours_show,
                        ),
                        active = contoursVisible,
                    ) {
                        MapOverlayPrefsStore.setContoursVisible(context, !contoursPref)
                    }
                }
            }
            if (drawMode || drawnPoints.isNotEmpty() || lastTapElevation != null || elevationLoading) {
                val safeBottomDp = measureOverlayBottomDp.coerceAtLeast(8)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = safeBottomDp.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (drawnPoints.size >= 2 && (drawnProfile.size >= 2 || drawnProfileLoading)) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                            shadowElevation = 6.dp,
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                if (drawnProfile.size >= 2) {
                                    ElevationTrendChart(
                                        profile = drawnProfile,
                                        chartHeight = 64.dp,
                                        title = androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.map_draw_ele_chart),
                                    )
                                } else {
                                    Text(
                                        androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.map_draw_ele_loading),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 6.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val tapEle = lastTapElevation
                            val eleText = when {
                                elevationLoading -> androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.map_ele_loading)
                                tapEle != null -> androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.map_ele_value, tapEle.roundToInt()) +
                                    if (lastTapSource.isNotBlank()) "($lastTapSource)" else ""
                                else -> ""
                            }
                            val distLabel = if (drawnDistanceMeters >= 1000.0) {
                                "${"%.2f".format(drawnDistanceMeters / 1000.0)} km"
                            } else {
                                "${drawnDistanceMeters.toInt()} m"
                            }
                            val infoText = buildString {
                                if (drawMode || drawnPoints.isNotEmpty()) {
                                    if (drawnPoints.isEmpty()) {
                                        append(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.map_draw_tap_hint))
                                    } else {
                                        append(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.map_draw_pts_dist, drawnPoints.size, distLabel))
                                    }
                                }
                                if (eleText.isNotBlank()) {
                                    if (isNotEmpty()) append(" · ")
                                    append(eleText)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = infoText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "×",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            drawnPoints = emptyList()
                                            drawnProfile = emptyList()
                                            drawnProfileLoading = false
                                            lastTapElevation = null
                                            lastTapSource = ""
                                            drawMode = false
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            if (drawMode || drawnPoints.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (drawnPoints.isNotEmpty()) {
                                        MeasureActionChip(
                                            label = androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.map_draw_undo),
                                            color = MaterialTheme.colorScheme.primary,
                                        ) {
                                            drawnPoints = drawnPoints.dropLast(1)
                                        }
                                        MeasureActionChip(
                                            label = androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.map_draw_clear),
                                            color = MaterialTheme.colorScheme.error,
                                        ) {
                                            drawnPoints = emptyList()
                                            drawnProfile = emptyList()
                                            drawnProfileLoading = false
                                            lastTapElevation = null
                                            lastTapSource = ""
                                            drawMode = false
                                        }
                                    }
                                    MeasureActionChip(
                                        label = androidx.compose.ui.res.stringResource(
                                            if (drawMode) com.gogogo.appgo.R.string.map_draw_done
                                            else com.gogogo.appgo.R.string.map_draw_continue
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        filled = drawMode,
                                    ) {
                                        drawMode = !drawMode
                                    }
                                    if (drawnPoints.size >= 2) {
                                        MeasureActionChip(
                                            label = androidx.compose.ui.res.stringResource(
                                                if (snappingTrail) com.gogogo.appgo.R.string.map_snap_trail_loading
                                                else com.gogogo.appgo.R.string.map_snap_trail
                                            ),
                                            color = MaterialTheme.colorScheme.secondary,
                                            enabled = !snappingTrail,
                                        ) {
                                            val snapshotPts = drawnPoints.toList()
                                            snappingTrail = true
                                            scope.launch {
                                                val res = com.gogogo.appgo.data.BRouterClient.fetchRoute(
                                                    waypoints = snapshotPts,
                                                    profile = com.gogogo.appgo.data.BRouterProfile.HIKING_MOUNTAIN,
                                                )
                                                snappingTrail = false
                                                res.onSuccess { routePts ->
                                                    drawnPoints = routePts.map { it.latitude to it.longitude }
                                                    android.widget.Toast.makeText(
                                                        context,
                                                        resources.getString(com.gogogo.appgo.R.string.map_snap_trail_ok, routePts.size),
                                                        android.widget.Toast.LENGTH_SHORT,
                                                    ).show()
                                                }.onFailure { err ->
                                                    android.widget.Toast.makeText(
                                                        context,
                                                        err.message ?: "BRouter failed",
                                                        android.widget.Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            }
                                        }
                                        MeasureActionChip(
                                            label = androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.map_set_draw_end_target),
                                            color = MaterialTheme.colorScheme.primary,
                                        ) {
                                            val endPt = drawnPoints.last()
                                            val tgtName = resources.getString(com.gogogo.appgo.R.string.map_draw_end_target_name)
                                            com.gogogo.appgo.data.TargetGuidanceStore.save(
                                                context,
                                                com.gogogo.appgo.domain.navigation.NavTarget(tgtName, endPt.first, endPt.second),
                                            )
                                            android.widget.Toast.makeText(
                                                context,
                                                resources.getString(com.gogogo.appgo.R.string.nav_dest_picked, tgtName),
                                                android.widget.Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                        if (onNavigateDrawnLine != null) {
                                            MeasureActionChip(
                                                label = androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.map_navigate_drawn_line),
                                                color = MaterialTheme.colorScheme.tertiary,
                                            ) {
                                                val snapshotPts = drawnPoints.toList()
                                                val profilePts = drawnProfile.toList()
                                                val nowMs = System.currentTimeMillis()
                                                val gpxPts = snapshotPts.mapIndexed { idx, (lat, lon) ->
                                                    val matchedAlt = profilePts.getOrNull(idx)?.elevationMeters
                                                        ?: com.gogogo.appgo.data.OfflineElevationCache.findCoveringElevation(context, lat, lon)
                                                    GpsTrackPoint(
                                                        latitude = lat,
                                                        longitude = lon,
                                                        altitudeMeters = matchedAlt,
                                                        timestampMillis = nowMs + idx * 1000L,
                                                        speedMps = null,
                                                    )
                                                }
                                                onNavigateDrawnLine(gpxPts)
                                            }
                                        }
                                        MeasureActionChip(
                                            label = androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.map_save_planned_gpx),
                                            color = com.gogogo.appgo.ui.theme.appSemanticColors().safe,
                                        ) {
                                            val snapshotPts = drawnPoints.toList()
                                            val profilePts = drawnProfile.toList()
                                            scope.launch {
                                                val nowMs = System.currentTimeMillis()
                                                val gpxPts = snapshotPts.mapIndexed { idx, (lat, lon) ->
                                                    val matchedAlt = profilePts.getOrNull(idx)?.elevationMeters
                                                        ?: com.gogogo.appgo.data.OfflineElevationCache.findCoveringElevation(context, lat, lon)
                                                    GpsTrackPoint(
                                                        latitude = lat,
                                                        longitude = lon,
                                                        altitudeMeters = matchedAlt,
                                                        timestampMillis = nowMs + idx * 1000L,
                                                        speedMps = null,
                                                    )
                                                }
                                                val stamp = java.time.LocalDateTime.now()
                                                    .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmm"))
                                                val name = resources.getString(com.gogogo.appgo.R.string.map_planned_route_prefix, stamp)
                                                val res = com.gogogo.appgo.data.GpsLogRepositoryProvider.get(context)
                                                    .saveTrackAsNewFile(
                                                        desiredName = name,
                                                        trackName = name,
                                                        points = gpxPts,
                                                        waypoints = emptyList(),
                                                    )
                                                res.onSuccess {
                                                    android.widget.Toast.makeText(
                                                        context,
                                                        resources.getString(com.gogogo.appgo.R.string.map_saved_planned_gpx, it),
                                                        android.widget.Toast.LENGTH_SHORT,
                                                    ).show()
                                                }.onFailure { err ->
                                                    android.widget.Toast.makeText(
                                                        context,
                                                        err.message ?: resources.getString(com.gogogo.appgo.R.string.nav_save_failed),
                                                        android.widget.Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    inspectedWaypoint?.let { wpt ->
        val photoBitmap = remember(wpt.photoFileName) {
            val safeName = wpt.photoFileName?.takeIf { it.isNotBlank() }?.let { java.io.File(it).name }
                ?: return@remember null
            val f = java.io.File(java.io.File(context.filesDir, "waypoint_photos"), safeName)
            if (!f.exists() || !f.isFile) return@remember null
            runCatching {
                val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(f.absolutePath, opts)
                var sample = 1
                while (opts.outWidth / sample > 960 || opts.outHeight / sample > 960) sample *= 2
                android.graphics.BitmapFactory.decodeFile(
                    f.absolutePath,
                    android.graphics.BitmapFactory.Options().apply { inSampleSize = sample },
                )
            }.getOrNull()
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { inspectedWaypoint = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val dotColor = runCatching {
                        androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(wpt.category.colorHex))
                    }.getOrDefault(MaterialTheme.colorScheme.primary)
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Text(
                        text = wpt.name.ifBlank { wpt.category.label },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (photoBitmap != null) {
                        androidx.compose.foundation.Image(
                            bitmap = photoBitmap.asImageBitmap(),
                            contentDescription = wpt.name,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    }
                    Text(
                        text = wpt.category.label + (wpt.altitudeMeters?.let { " · ${"%.0f".format(it)} m" } ?: ""),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "${"%.6f".format(wpt.latitude)}, ${"%.6f".format(wpt.longitude)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (wpt.note.isNotBlank()) {
                        Text(
                            text = wpt.note,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { inspectedWaypoint = null }) {
                    Text(androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.det_close))
                }
            },
        )
    }
}

@Composable
private fun MeasureActionChip(
    label: String,
    color: androidx.compose.ui.graphics.Color,
    filled: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = when {
            filled -> color
            else -> color.copy(alpha = 0.12f)
        },
        border = if (filled) null else BorderStroke(0.75.dp, color.copy(alpha = 0.45f)),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (filled) androidx.compose.ui.graphics.Color.White else color.copy(alpha = if (enabled) 1f else 0.45f),
                maxLines = 1,
            )
        }
    }
}

