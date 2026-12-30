package com.gogogo.appgo.ui.common

import android.annotation.SuppressLint
import android.view.MotionEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
        attribution = "© OpenTopoMap · © Waymarked Trails · © OpenStreetMap",
    ),
    OPENTOPO_HILLSHADE(
        label = "山体阴影",
        attribution = "© OpenTopoMap · © AWS Terrarium DEM · © Waymarked Trails",
    ),
    OPENTOPO(
        label = "地形等高线",
        attribution = "© OpenTopoMap (CC-BY-SA) · © OpenStreetMap contributors",
    ),
    OSM_STANDARD(
        label = "标准地图",
        attribution = "© OpenStreetMap contributors",
    ),
    OPENFREEMAP_VECTOR(
        label = "矢量地图",
        attribution = "© OpenFreeMap · © OpenMapTiles · © OpenStreetMap contributors",
    ),
    OFFLINE_CANVAS(
        label = "离线轨迹图",
        attribution = "纯本地等比例投影（无网络可用）",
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

private const val ALT_REF_SOURCE_ID = "appgo-gpx-alt-ref-source"
private const val ALT_REF_LAYER_ID = "appgo-gpx-alt-ref-layer"
private const val REF_SOURCE_ID = "appgo-gpx-ref-source"
private const val REF_LAYER_ID = "appgo-gpx-ref-layer"
private const val TRACK_SOURCE_ID = "appgo-gpx-track-source"
private const val TRACK_LAYER_ID = "appgo-gpx-track-layer"
private const val START_SOURCE_ID = "appgo-gpx-start-source"
private const val START_LAYER_ID = "appgo-gpx-start-layer"
private const val END_SOURCE_ID = "appgo-gpx-end-source"
private const val END_LAYER_ID = "appgo-gpx-end-layer"
private const val CURRENT_SOURCE_ID = "appgo-gpx-current-source"
private const val CURRENT_LAYER_ID = "appgo-gpx-current-layer"
private const val WPT_SOURCE_ID = "appgo-gpx-wpt-source"
private const val WPT_LAYER_ID = "appgo-gpx-wpt-layer"
private const val HIGHLIGHT_SOURCE_ID = "appgo-gpx-highlight-source"
private const val HIGHLIGHT_LAYER_ID = "appgo-gpx-highlight-layer"
private const val MEASURE_LINE_SOURCE_ID = "appgo-gpx-measure-line-source"
private const val MEASURE_LINE_LAYER_ID = "appgo-gpx-measure-line-layer"
private const val MEASURE_PTS_SOURCE_ID = "appgo-gpx-measure-pts-source"
private const val MEASURE_PTS_LAYER_ID = "appgo-gpx-measure-pts-layer"
private const val OFFLINE_CONTOUR_MINOR_SOURCE_ID = "appgo-offline-contour-minor-source"
private const val OFFLINE_CONTOUR_MINOR_LAYER_ID = "appgo-offline-contour-minor-layer"
private const val OFFLINE_CONTOUR_MAJOR_SOURCE_ID = "appgo-offline-contour-major-source"
private const val OFFLINE_CONTOUR_MAJOR_LAYER_ID = "appgo-offline-contour-major-layer"
private const val REJOIN_LINE_SOURCE_ID = "appgo-gpx-rejoin-line-source"
private const val REJOIN_LINE_LAYER_ID = "appgo-gpx-rejoin-line-layer"
private const val HEADING_CONE_SOURCE_ID = "appgo-gpx-heading-cone-source"
private const val HEADING_CONE_LAYER_ID = "appgo-gpx-heading-cone-layer"
private const val TARGET_LINE_SOURCE_ID = "appgo-gpx-target-line-source"
private const val TARGET_LINE_LAYER_ID = "appgo-gpx-target-line-layer"
private const val TARGET_PIN_SOURCE_ID = "appgo-gpx-target-pin-source"
private const val TARGET_PIN_LAYER_ID = "appgo-gpx-target-pin-layer"

@SuppressLint("ClickableViewAccessibility")
@Composable
fun MapLibreTrackView(
    points: List<GpsTrackPoint>,
    basemap: TrackMapBasemap,
    modifier: Modifier = Modifier,
    referencePoints: List<GpsTrackPoint> = emptyList(),
    alternativePoints: List<List<GpsTrackPoint>> = emptyList(),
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
) {
    val context = LocalContext.current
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

    // Listen for map taps: target-pick mode sets navigation destination; draw/measure adds vertices;
    // normal tap when showControls=true also fetches ground elevation at that spot!
    DisposableEffect(mapInstance, drawMode, showControls, targetPickEnabled, onMapPickTarget) {
        val map = mapInstance ?: return@DisposableEffect onDispose {}
        val clickListener = MapLibreMap.OnMapClickListener { latLng ->
            if (targetPickEnabled && onMapPickTarget != null) {
                onMapPickTarget(latLng.latitude, latLng.longitude)
                return@OnMapClickListener true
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
                            lastTapSource = if (offline != null) "离线DEM" else ""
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

    val density = LocalDensity.current
    val padLeftPx = with(density) { 36.dp.toPx().roundToInt() }
    val padRightPx = with(density) { 56.dp.toPx().roundToInt() }
    val padTopPx = with(density) { (fitTopPaddingDp + 24).dp.toPx().roundToInt() }
    val padBottomPx = with(density) { (fitBottomPaddingDp + 24).dp.toPx().roundToInt() }

    // Update GeoJSON sources smoothly in-place whenever track points or current location change.
    LaunchedEffect(loadedStyle, points, referencePoints, alternativePoints, waypoints, highlightPoint, currentLocation, segmentBreakIndices, rejoinPoint, targetPoint, headingDegrees, cameraTick) {
        val style = loadedStyle ?: return@LaunchedEffect
        val map = mapInstance ?: return@LaunchedEffect
        val curZoom = map.cameraPosition.zoom
        updateOverlayData(
            style = style,
            points = points,
            referencePoints = referencePoints,
            alternativePoints = alternativePoints,
            waypoints = waypoints,
            highlightPoint = highlightPoint,
            currentLocation = currentLocation,
            segmentBreakIndices = segmentBreakIndices,
            rejoinPoint = rejoinPoint,
            targetPoint = targetPoint,
            headingDegrees = headingDegrees,
            zoomLevel = curZoom,
        )
        if (!hasFittedInitialCamera && (points.isNotEmpty() || referencePoints.isNotEmpty() || alternativePoints.isNotEmpty() || waypoints.isNotEmpty() || targetPoint != null || plannerPins.isNotEmpty() || currentLocation != null)) {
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
            if (kotlin.math.abs(diff) < 4f) return@LaunchedEffect
        }
        lastAppliedBearing = heading
        val builder = org.maplibre.android.camera.CameraPosition.Builder(map.cameraPosition)
            .bearing(heading.toDouble())
        currentLocation?.let { (lat, lon) ->
            builder.target(LatLng(lat, lon))
        }
        map.animateCamera(CameraUpdateFactory.newCameraPosition(builder.build()), 200)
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
            // Top-left live mini compass + online/offline tile source badge
            val mapBearing = mapInstance?.cameraPosition?.bearing?.toFloat() ?: 0f
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 8.dp, top = (8 + topOverlayInsetDp).dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (headingDegrees != null && headingDegrees.isFinite()) {
                    MiniMapCompassBadge(
                        headingDegrees = headingDegrees,
                        mapBearingDegrees = mapBearing,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MapOverlayPalette.ContainerDark,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MapOverlayPalette.RimSubtle),
                    shadowElevation = 4.dp,
                ) {
                    Text(
                        text = androidx.compose.ui.res.stringResource(
                            if (isOnlineMap) com.gogogo.appgo.R.string.map_source_online
                            else com.gogogo.appgo.R.string.map_source_offline
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isOnlineMap) MapOverlayPalette.OnlineAccent else MapOverlayPalette.OfflineAccent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(
                        end = 8.dp,
                        top = (topOverlayInsetDp / 2).coerceAtLeast(0).dp,
                        bottom = bottomOverlayInsetDp.coerceAtLeast(0).dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                MapControlCircleButton(label = "+", contentDescription = "放大地图") {
                    mapInstance?.animateCamera(CameraUpdateFactory.zoomIn())
                }
                MapControlCircleButton(label = "−", contentDescription = "缩小地图") {
                    mapInstance?.animateCamera(CameraUpdateFactory.zoomOut())
                }
                MapControlCircleButton(label = "⌖", contentDescription = "定位并居中地图") {
                    val map = mapInstance ?: return@MapControlCircleButton
                    if (currentLocation != null) {
                        map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(currentLocation.first, currentLocation.second), 15.5))
                    } else {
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
                MapControlCircleButton(
                    label = "✎",
                    contentDescription = if (drawMode) "退出划线测距" else "开启划线测距",
                    active = drawMode,
                ) {
                    drawMode = !drawMode
                }
                if (showOfflineContours && (cachedDemGrids.isNotEmpty() || liveContourPayload != null || !contoursPref)) {
                    MapControlCircleButton(
                        label = "等",
                        contentDescription = if (contoursVisible) "隐藏离线等高线" else "显示离线等高线",
                        active = contoursVisible,
                    ) {
                        MapOverlayPrefsStore.setContoursVisible(context, !contoursPref)
                    }
                }
                if (onOpenCompass != null) {
                    Box(
                        modifier = Modifier
                            .size(com.gogogo.appgo.ui.theme.AppDimensions.MinTouchTarget)
                            .clip(CircleShape)
                            .clickable { onOpenCompass() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            modifier = Modifier.size(com.gogogo.appgo.ui.theme.AppDimensions.MapControlVisualSize),
                            shape = CircleShape,
                            color = MapOverlayPalette.ContainerDark,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MapOverlayPalette.RimSubtle),
                            shadowElevation = 4.dp,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                androidx.compose.foundation.Canvas(modifier = Modifier.size(18.dp)) {
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val north = androidx.compose.ui.graphics.Path().apply {
                                        moveTo(cx, 0f)
                                        lineTo(cx + 4.5f, cy)
                                        lineTo(cx - 4.5f, cy)
                                        close()
                                    }
                                    val south = androidx.compose.ui.graphics.Path().apply {
                                        moveTo(cx, size.height)
                                        lineTo(cx + 4.5f, cy)
                                        lineTo(cx - 4.5f, cy)
                                        close()
                                    }
                                    drawPath(north, color = MapOverlayPalette.NeedleNorth)
                                    drawPath(south, color = MapOverlayPalette.NeedleSouth)
                                }
                            }
                        }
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
                            val eleText = when {
                                elevationLoading -> "查询海拔…"
                                lastTapElevation != null -> "海拔 ${lastTapElevation!!.roundToInt()}m" +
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
                                                        context.getString(com.gogogo.appgo.R.string.map_snap_trail_ok, routePts.size),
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
                                                val name = "规划路线_$stamp"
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
                                                        context.getString(com.gogogo.appgo.R.string.map_saved_planned_gpx, it),
                                                        android.widget.Toast.LENGTH_SHORT,
                                                    ).show()
                                                }.onFailure { err ->
                                                    android.widget.Toast.makeText(
                                                        context,
                                                        err.message ?: context.getString(com.gogogo.appgo.R.string.nav_save_failed),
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

private fun ensureOverlayLayers(style: Style) {
    if (style.getSource(OFFLINE_CONTOUR_MINOR_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(OFFLINE_CONTOUR_MINOR_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(OFFLINE_CONTOUR_MINOR_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(OFFLINE_CONTOUR_MINOR_LAYER_ID, OFFLINE_CONTOUR_MINOR_SOURCE_ID).withProperties(
                lineColor(MapOverlayPalette.ContourMinorLine),
                lineWidth(1.2f),
                lineOpacity(0.68f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
            )
        )
    }
    if (style.getSource(OFFLINE_CONTOUR_MAJOR_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(OFFLINE_CONTOUR_MAJOR_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(OFFLINE_CONTOUR_MAJOR_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(OFFLINE_CONTOUR_MAJOR_LAYER_ID, OFFLINE_CONTOUR_MAJOR_SOURCE_ID).withProperties(
                lineColor(MapOverlayPalette.ContourMajorLine),
                lineWidth(2.2f),
                lineOpacity(0.90f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
            )
        )
    }
    if (style.getSource(ALT_REF_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(ALT_REF_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(ALT_REF_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(ALT_REF_LAYER_ID, ALT_REF_SOURCE_ID).withProperties(
                lineColor("#64748B"),
                lineWidth(3.5f),
                lineOpacity(0.65f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
            )
        )
    }
    if (style.getSource(REF_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(REF_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(REF_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(REF_LAYER_ID, REF_SOURCE_ID).withProperties(
                lineColor("#EF6C00"),
                lineWidth(4.0f),
                lineOpacity(0.85f),
                lineDasharray(arrayOf(2.0f, 1.5f)),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
            )
        )
    }

    if (style.getSource(TRACK_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(TRACK_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(TRACK_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(TRACK_LAYER_ID, TRACK_SOURCE_ID).withProperties(
                lineColor("#1565C0"),
                lineWidth(4.5f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
            )
        )
    }

    if (style.getSource(START_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(START_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(START_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(START_LAYER_ID, START_SOURCE_ID).withProperties(
                circleRadius(6.5f),
                circleColor("#2E7D32"),
                circleStrokeColor("#FFFFFF"),
                circleStrokeWidth(2f),
            )
        )
    }

    if (style.getSource(END_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(END_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(END_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(END_LAYER_ID, END_SOURCE_ID).withProperties(
                circleRadius(6.5f),
                circleColor("#C62828"),
                circleStrokeColor("#FFFFFF"),
                circleStrokeWidth(2f),
            )
        )
    }

    if (style.getSource(CURRENT_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(CURRENT_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(CURRENT_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(CURRENT_LAYER_ID, CURRENT_SOURCE_ID).withProperties(
                circleRadius(7.5f),
                circleColor("#0288D1"),
                circleStrokeColor("#FFFFFF"),
                circleStrokeWidth(2.5f),
            )
        )
    }

    if (style.getSource(WPT_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(WPT_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(WPT_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(WPT_LAYER_ID, WPT_SOURCE_ID).withProperties(
                circleRadius(7.0f),
                circleColor(Expression.toColor(Expression.get("color"))),
                circleStrokeColor("#FFFFFF"),
                circleStrokeWidth(2.0f),
            )
        )
    }

    if (style.getSource(HIGHLIGHT_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(HIGHLIGHT_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(HIGHLIGHT_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(HIGHLIGHT_LAYER_ID, HIGHLIGHT_SOURCE_ID).withProperties(
                circleRadius(8.5f),
                circleColor("#FFD600"),
                circleStrokeColor("#161D17"),
                circleStrokeWidth(2.5f),
            )
        )
    }

    if (style.getSource(MEASURE_LINE_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(MEASURE_LINE_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(MEASURE_LINE_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(MEASURE_LINE_LAYER_ID, MEASURE_LINE_SOURCE_ID).withProperties(
                lineColor("#FFB300"),
                lineWidth(3.5f),
                lineDasharray(arrayOf(2.0f, 1.2f)),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
            )
        )
    }

    if (style.getSource(MEASURE_PTS_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(MEASURE_PTS_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(MEASURE_PTS_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(MEASURE_PTS_LAYER_ID, MEASURE_PTS_SOURCE_ID).withProperties(
                circleRadius(5.5f),
                circleColor("#FFB300"),
                circleStrokeColor("#161D17"),
                circleStrokeWidth(1.5f),
            )
        )
    }

    if (style.getSource(REJOIN_LINE_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(REJOIN_LINE_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(REJOIN_LINE_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(REJOIN_LINE_LAYER_ID, REJOIN_LINE_SOURCE_ID).withProperties(
                lineColor("#EF5350"),
                lineWidth(3.5f),
                lineDasharray(arrayOf(2.0f, 1.5f)),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
            )
        )
    }

    if (style.getSource(TARGET_LINE_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(TARGET_LINE_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(TARGET_LINE_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(TARGET_LINE_LAYER_ID, TARGET_LINE_SOURCE_ID).withProperties(
                lineColor("#00897B"),
                lineWidth(3.0f),
                lineDasharray(arrayOf(2.2f, 1.5f)),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
            )
        )
    }

    if (style.getSource(HEADING_CONE_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(HEADING_CONE_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(HEADING_CONE_LAYER_ID) == null) {
        val layer = FillLayer(HEADING_CONE_LAYER_ID, HEADING_CONE_SOURCE_ID).withProperties(
            fillColor("#2563EB"),
            fillOpacity(0.28f),
        )
        if (style.getLayer(CURRENT_LAYER_ID) != null) {
            style.addLayerBelow(layer, CURRENT_LAYER_ID)
        } else {
            style.addLayer(layer)
        }
    }

    if (style.getSource(TARGET_PIN_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(TARGET_PIN_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(TARGET_PIN_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(TARGET_PIN_LAYER_ID, TARGET_PIN_SOURCE_ID).withProperties(
                circleRadius(8.0f),
                circleColor("#FF5722"),
                circleStrokeColor("#FFFFFF"),
                circleStrokeWidth(2.5f),
            )
        )
    }
}

private fun buildHeadingConeFeature(
    lat: Double,
    lon: Double,
    headingDeg: Float,
    radiusMeters: Double,
    halfAngleDeg: Double = 28.0,
): Feature {
    val cosLat = kotlin.math.cos(Math.toRadians(lat)).coerceAtLeast(0.15)
    val ring = mutableListOf<Point>()
    ring += Point.fromLngLat(lon, lat)
    val steps = 8
    for (s in 0..steps) {
        val angleDeg = headingDeg.toDouble() - halfAngleDeg + (2.0 * halfAngleDeg * s / steps)
        val rad = Math.toRadians(angleDeg)
        val dLat = (radiusMeters * kotlin.math.cos(rad)) / 110_574.0
        val dLon = (radiusMeters * kotlin.math.sin(rad)) / (111_320.0 * cosLat)
        ring += Point.fromLngLat(lon + dLon, lat + dLat)
    }
    ring += Point.fromLngLat(lon, lat)
    return Feature.fromGeometry(Polygon.fromLngLats(listOf(ring)))
}

@Composable
private fun MiniMapCompassBadge(
    headingDegrees: Float,
    mapBearingDegrees: Float,
) {
    val normHeading = ((headingDegrees % 360f) + 360f) % 360f
    val northAngle = -mapBearingDegrees
    val headingArrowAngle = normHeading - mapBearingDegrees
    val ringColor = Color.White.copy(alpha = 0.45f)
    val primaryColor = Color(0xFF60A5FA)
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MapOverlayPalette.ContainerDark,
        border = androidx.compose.foundation.BorderStroke(1.dp, MapOverlayPalette.RimSubtle),
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 9.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            androidx.compose.foundation.Canvas(modifier = Modifier.size(28.dp)) {
                val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension / 2f - 1.5f
                drawCircle(
                    color = ringColor,
                    radius = r,
                    center = c,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f),
                )
                val nRad = Math.toRadians((northAngle - 90f).toDouble())
                val nTip = androidx.compose.ui.geometry.Offset(
                    c.x + (r * 0.78f * kotlin.math.cos(nRad)).toFloat(),
                    c.y + (r * 0.78f * kotlin.math.sin(nRad)).toFloat(),
                )
                val sTip = androidx.compose.ui.geometry.Offset(
                    c.x - (r * 0.48f * kotlin.math.cos(nRad)).toFloat(),
                    c.y - (r * 0.48f * kotlin.math.sin(nRad)).toFloat(),
                )
                drawLine(color = MapOverlayPalette.NeedleNorth, start = c, end = nTip, strokeWidth = 3f)
                drawLine(color = MapOverlayPalette.NeedleSouth, start = c, end = sTip, strokeWidth = 2f)
                val hRad = Math.toRadians((headingArrowAngle - 90f).toDouble())
                val hDot = androidx.compose.ui.geometry.Offset(
                    c.x + (r * 0.85f * kotlin.math.cos(hRad)).toFloat(),
                    c.y + (r * 0.85f * kotlin.math.sin(hRad)).toFloat(),
                )
                drawCircle(color = primaryColor, radius = 3.2f, center = hDot)
                drawCircle(color = primaryColor, radius = 2.0f, center = c)
            }
            Text(
                text = "${normHeading.roundToInt()}° ${azimuthDirection(normHeading)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = MapOverlayPalette.ForegroundLight,
            )
        }
    }
}

private fun updateOverlayData(
    style: Style,
    points: List<GpsTrackPoint>,
    referencePoints: List<GpsTrackPoint>,
    alternativePoints: List<List<GpsTrackPoint>> = emptyList(),
    waypoints: List<GpsWaypoint>,
    highlightPoint: GpsTrackPoint?,
    currentLocation: Pair<Double, Double>?,
    segmentBreakIndices: Set<Int> = emptySet(),
    rejoinPoint: Pair<Double, Double>? = null,
    targetPoint: Pair<Double, Double>? = null,
    headingDegrees: Float? = null,
    zoomLevel: Double = 14.0,
) {
    style.getSourceAs<GeoJsonSource>(HEADING_CONE_SOURCE_ID)?.setGeoJson(
        if (currentLocation != null && headingDegrees != null && headingDegrees.isFinite()) {
            val coneMeters = (60.0 * Math.pow(2.0, (15.0 - zoomLevel).coerceIn(-3.0, 7.0))).coerceIn(25.0, 6000.0)
            FeatureCollection.fromFeature(
                buildHeadingConeFeature(currentLocation.first, currentLocation.second, headingDegrees, coneMeters)
            )
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
    )
    style.getSourceAs<GeoJsonSource>(TARGET_PIN_SOURCE_ID)?.setGeoJson(
        if (targetPoint != null) {
            FeatureCollection.fromFeature(
                Feature.fromGeometry(Point.fromLngLat(targetPoint.second, targetPoint.first))
            )
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
    )
    style.getSourceAs<GeoJsonSource>(TARGET_LINE_SOURCE_ID)?.setGeoJson(
        // Hide the straight cross-block dashed line once a real street/trail route is active
        if (currentLocation != null && targetPoint != null && referencePoints.size < 2) {
            FeatureCollection.fromFeature(
                Feature.fromGeometry(
                    LineString.fromLngLats(
                        listOf(
                            Point.fromLngLat(currentLocation.second, currentLocation.first),
                            Point.fromLngLat(targetPoint.second, targetPoint.first),
                        )
                    )
                )
            )
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
    )
    style.getSourceAs<GeoJsonSource>(REJOIN_LINE_SOURCE_ID)?.setGeoJson(
        if (currentLocation != null && rejoinPoint != null) {
            FeatureCollection.fromFeature(
                Feature.fromGeometry(
                    LineString.fromLngLats(
                        listOf(
                            Point.fromLngLat(currentLocation.second, currentLocation.first),
                            Point.fromLngLat(rejoinPoint.second, rejoinPoint.first),
                        )
                    )
                )
            )
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
    )
    style.getSourceAs<GeoJsonSource>(HIGHLIGHT_SOURCE_ID)?.setGeoJson(
        if (highlightPoint != null) {
            FeatureCollection.fromFeature(
                Feature.fromGeometry(Point.fromLngLat(highlightPoint.longitude, highlightPoint.latitude))
            )
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
    )
    val wptFeatures = waypoints.map { wpt ->
        Feature.fromGeometry(Point.fromLngLat(wpt.longitude, wpt.latitude)).apply {
            addStringProperty("color", wpt.category.colorHex)
            addStringProperty("name", wpt.name)
        }
    }
    style.getSourceAs<GeoJsonSource>(WPT_SOURCE_ID)?.setGeoJson(
        FeatureCollection.fromFeatures(wptFeatures)
    )
    val altFeatures = alternativePoints.filter { it.size >= 2 }.map { seg ->
        Feature.fromGeometry(LineString.fromLngLats(seg.map { Point.fromLngLat(it.longitude, it.latitude) }))
    }
    style.getSourceAs<GeoJsonSource>(ALT_REF_SOURCE_ID)?.setGeoJson(
        FeatureCollection.fromFeatures(altFeatures)
    )
    val refGeoPoints = referencePoints.map { Point.fromLngLat(it.longitude, it.latitude) }
    style.getSourceAs<GeoJsonSource>(REF_SOURCE_ID)?.setGeoJson(
        if (refGeoPoints.size >= 2) {
            FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(refGeoPoints)))
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
    )

    val geoPoints = points.map { Point.fromLngLat(it.longitude, it.latitude) }
    val trackFeatureCollection = if (segmentBreakIndices.isNotEmpty() && points.size >= 2) {
        val segments = mutableListOf<List<Point>>()
        var current = mutableListOf<Point>()
        points.forEachIndexed { idx, p ->
            if (idx > 0 && idx in segmentBreakIndices) {
                if (current.size >= 2) segments += current
                current = mutableListOf()
            }
            current += Point.fromLngLat(p.longitude, p.latitude)
        }
        if (current.size >= 2) segments += current
        when {
            segments.size > 1 -> FeatureCollection.fromFeature(Feature.fromGeometry(MultiLineString.fromLngLats(segments)))
            segments.size == 1 -> FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(segments.first())))
            else -> FeatureCollection.fromFeatures(emptyArray())
        }
    } else if (geoPoints.size >= 2) {
        FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(geoPoints)))
    } else {
        FeatureCollection.fromFeatures(emptyArray())
    }

    style.getSourceAs<GeoJsonSource>(TRACK_SOURCE_ID)?.setGeoJson(trackFeatureCollection)

    style.getSourceAs<GeoJsonSource>(START_SOURCE_ID)?.setGeoJson(
        if (geoPoints.isNotEmpty()) {
            FeatureCollection.fromFeature(Feature.fromGeometry(geoPoints.first()))
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
    )

    style.getSourceAs<GeoJsonSource>(END_SOURCE_ID)?.setGeoJson(
        if (geoPoints.size >= 2) {
            FeatureCollection.fromFeature(Feature.fromGeometry(geoPoints.last()))
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
    )

    style.getSourceAs<GeoJsonSource>(CURRENT_SOURCE_ID)?.setGeoJson(
        if (currentLocation != null) {
            FeatureCollection.fromFeature(
                Feature.fromGeometry(Point.fromLngLat(currentLocation.second, currentLocation.first))
            )
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
    )
}

private fun fitCamera(
    map: MapLibreMap,
    points: List<GpsTrackPoint>,
    referencePoints: List<GpsTrackPoint>,
    alternativePoints: List<List<GpsTrackPoint>> = emptyList(),
    targetPoint: Pair<Double, Double>? = null,
    plannerPins: List<PlannerPin> = emptyList(),
    currentLocation: Pair<Double, Double>?,
    padLeft: Int = 64,
    padTop: Int = 64,
    padRight: Int = 64,
    padBottom: Int = 64,
    animate: Boolean = false,
) {
    val coords = buildList {
        referencePoints.forEach { add(LatLng(it.latitude, it.longitude)) }
        alternativePoints.forEach { alt -> alt.forEach { add(LatLng(it.latitude, it.longitude)) } }
        plannerPins.forEach { add(LatLng(it.latitude, it.longitude)) }
        points.forEach { add(LatLng(it.latitude, it.longitude)) }
        if (targetPoint != null) {
            add(LatLng(targetPoint.first, targetPoint.second))
            // Include user location when previewing a destination pin without a routed line yet
            if (referencePoints.isEmpty() && alternativePoints.isEmpty() && currentLocation != null) {
                add(LatLng(currentLocation.first, currentLocation.second))
            }
        } else if (currentLocation != null && isEmpty()) {
            add(LatLng(currentLocation.first, currentLocation.second))
        }
    }
    if (coords.isEmpty()) return

    val minLat = coords.minOf { it.latitude }
    val maxLat = coords.maxOf { it.latitude }
    val minLon = coords.minOf { it.longitude }
    val maxLon = coords.maxOf { it.longitude }

    if (coords.size >= 2 && (maxLat - minLat > 1e-5 || maxLon - minLon > 1e-5)) {
        val bounds = LatLngBounds.Builder()
            .include(LatLng(minLat, minLon))
            .include(LatLng(maxLat, maxLon))
            .build()
        runCatching {
            val update = CameraUpdateFactory.newLatLngBounds(bounds, padLeft, padTop, padRight, padBottom)
            if (animate) map.animateCamera(update, 380) else map.moveCamera(update)
        }
    } else {
        val update = CameraUpdateFactory.newLatLngZoom(LatLng(minLat, minLon), 15.5)
        if (animate) map.animateCamera(update, 320) else map.moveCamera(update)
    }
}
