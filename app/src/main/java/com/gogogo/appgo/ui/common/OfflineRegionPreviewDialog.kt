package com.gogogo.appgo.ui.common

import android.annotation.SuppressLint
import android.view.MotionEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gogogo.appgo.data.CrossSectionAxis
import com.gogogo.appgo.data.ElevationProfilePoint
import com.gogogo.appgo.data.OfflineDemGrid
import com.gogogo.appgo.data.OfflineElevationCache
import com.gogogo.appgo.data.OfflineMapRegionItem
import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.domain.weather.OpenMeteoElevationClient
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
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
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import kotlin.math.roundToInt

private const val BOUNDS_SOURCE_ID = "offline-preview-bounds-source"
private const val BOUNDS_FILL_LAYER_ID = "offline-preview-bounds-fill"
private const val BOUNDS_LINE_LAYER_ID = "offline-preview-bounds-line"
private const val CONTOUR_SOURCE_ID = "offline-preview-contour-source"
private const val CONTOUR_LAYER_ID = "offline-preview-contour-layer"
private const val CONTOUR_MAJOR_SOURCE_ID = "offline-preview-contour-major-source"
private const val CONTOUR_MAJOR_LAYER_ID = "offline-preview-contour-major-layer"
private const val TRANSECT_SOURCE_ID = "offline-preview-transect-source"
private const val TRANSECT_LAYER_ID = "offline-preview-transect-layer"
private const val DRAW_LINE_SOURCE_ID = "offline-preview-draw-line-source"
private const val DRAW_LINE_LAYER_ID = "offline-preview-draw-line-layer"
private const val DRAW_PTS_SOURCE_ID = "offline-preview-draw-pts-source"
private const val DRAW_PTS_LAYER_ID = "offline-preview-draw-pts-layer"
private const val CENTER_SOURCE_ID = "offline-preview-center-source"
private const val CENTER_LAYER_ID = "offline-preview-center-layer"
private const val EXTREMA_PEAK_SOURCE_ID = "offline-preview-peak-source"
private const val EXTREMA_PEAK_LAYER_ID = "offline-preview-peak-layer"
private const val EXTREMA_VALLEY_SOURCE_ID = "offline-preview-valley-source"
private const val EXTREMA_VALLEY_LAYER_ID = "offline-preview-valley-layer"
private const val PROBE_SOURCE_ID = "offline-preview-probe-source"
private const val PROBE_LAYER_ID = "offline-preview-probe-layer"

@SuppressLint("ClickableViewAccessibility")
@Composable
fun OfflineRegionPreviewDialog(
    region: OfflineMapRegionItem,
    sizeText: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val sem = appSemanticColors()

    var demGrid by remember(region.id) { mutableStateOf(OfflineElevationCache.load(context, region.id)) }
    var demLoading by remember(region.id) { mutableStateOf(false) }
    var demError by remember(region.id) { mutableStateOf("") }
    var showContours by remember(region.id) { mutableStateOf(true) }
    var selectedAxis by remember(region.id) { mutableStateOf(CrossSectionAxis.WEST_EAST) }
    var drawMode by remember(region.id) { mutableStateOf(false) }
    var drawnPoints by remember(region.id) { mutableStateOf<List<Pair<Double, Double>>>(emptyList()) }
    var tappedPoint by remember(region.id) { mutableStateOf<Pair<Double, Double>?>(null) }
    var tappedElevation by remember(region.id) { mutableStateOf<Double?>(null) }
    var tappedSourceLabel by remember(region.id) { mutableStateOf("") }
    var scrubPoint by remember(region.id) { mutableStateOf<ElevationProfilePoint?>(null) }
    var cameraTick by remember { mutableIntStateOf(0) }

    // Auto-ensure local DEM grid (instant if already cached offline; fetches once if online)
    LaunchedEffect(region.id) {
        if (demGrid == null) {
            demLoading = true
            demError = ""
            val loaded = OfflineElevationCache.ensureForRegion(context, region)
            demLoading = false
            if (loaded != null) {
                demGrid = loaded
            } else {
                demError = "离线高程暂未缓存，联网打开一次即可永久离线使用"
            }
        }
    }

    val activeProfile: List<ElevationProfilePoint> = remember(demGrid, selectedAxis, drawnPoints) {
        val grid = demGrid ?: return@remember emptyList()
        if (drawnPoints.size >= 2) {
            grid.profileAlongLine(drawnPoints, samples = 28)
        } else {
            grid.crossSectionProfile(selectedAxis, samples = 28)
        }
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

    val contourSegments = remember(demGrid) {
        demGrid?.generateContourSegments() ?: emptyList()
    }
    val contourInterval = remember(demGrid) {
        demGrid?.autoContourIntervalMeters() ?: 50
    }
    val contourLabels = remember(demGrid, contourSegments, contourInterval) {
        demGrid?.generateContourLabelPoints(contourSegments, contourInterval) ?: emptyList()
    }
    val peakPoint = remember(demGrid) { demGrid?.highestPoint() }
    val valleyPoint = remember(demGrid) { demGrid?.lowestPoint() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(region.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "${region.styleLabel} · Z${region.minZoom}~Z${region.maxZoom} · $sizeText · 半径 ${region.radiusKm}km",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) { Text("关闭") }
                }

                // Elevation summary strip
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val grid = demGrid
                        if (grid != null && grid.hasData) {
                            Text(
                                "中心 ${grid.centerElevation?.roundToInt() ?: "--"}m · 最低 ${grid.minElevation?.roundToInt() ?: "--"}m · 最高 ${grid.maxElevation?.roundToInt() ?: "--"}m · 高差 ${grid.reliefMeters?.roundToInt() ?: "--"}m",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "离线DEM",
                                style = MaterialTheme.typography.labelSmall,
                                color = sem.safe,
                                fontWeight = FontWeight.Bold,
                            )
                        } else if (demLoading) {
                            Text(
                                "正在拉取区域 DEM 高程网格并缓存到离线…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Text(
                                demError.ifBlank { "暂无本地高程数据" },
                                style = MaterialTheme.typography.labelSmall,
                                color = sem.warn,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "重试",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        scope.launch {
                                            demLoading = true
                                            demError = ""
                                            val fetched = OfflineElevationCache.ensureForRegion(context, region, forceRefresh = true)
                                            demLoading = false
                                            if (fetched != null) demGrid = fetched
                                            else demError = "无法获取 DEM，请检查网络"
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                if (demLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                val mapView = remember(context, region.id) {
                    MapLibre.getInstance(context.applicationContext)
                    MapView(context).apply {
                        onCreate(null)
                        setOnTouchListener { v, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                                    v.parent?.requestDisallowInterceptTouchEvent(true)
                                }
                                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                    v.parent?.requestDisallowInterceptTouchEvent(false)
                                }
                            }
                            false
                        }
                    }
                }

                var mapInstance by remember(mapView) { mutableStateOf<MapLibreMap?>(null) }
                var loadedStyle by remember(mapView) { mutableStateOf<Style?>(null) }

                DisposableEffect(lifecycleOwner, mapView) {
                    var destroyed = false
                    val observer = LifecycleEventObserver { _, event ->
                        if (destroyed) return@LifecycleEventObserver
                        when (event) {
                            Lifecycle.Event.ON_START -> mapView.onStart()
                            Lifecycle.Event.ON_RESUME -> mapView.onResume()
                            Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                            Lifecycle.Event.ON_STOP -> mapView.onStop()
                            Lifecycle.Event.ON_DESTROY -> {
                                destroyed = true
                                mapView.onDestroy()
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                        mapView.onStart()
                    }
                    if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        mapView.onResume()
                    }
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        if (!destroyed) {
                            destroyed = true
                            mapView.onPause()
                            mapView.onStop()
                            mapView.onDestroy()
                        }
                    }
                }

                LaunchedEffect(mapView) {
                    mapView.getMapAsync { map ->
                        map.uiSettings.isCompassEnabled = true
                        map.uiSettings.isAttributionEnabled = true
                        map.uiSettings.isLogoEnabled = false
                        map.addOnCameraMoveListener { cameraTick++ }
                        map.addOnCameraIdleListener { cameraTick++ }
                        mapInstance = map
                    }
                }

                LaunchedEffect(mapInstance, region.id) {
                    val map = mapInstance ?: return@LaunchedEffect
                    loadedStyle = null
                    map.setStyle(Style.Builder().fromUri(region.styleUrl)) { style ->
                        ensurePreviewLayers(style, region)
                        loadedStyle = style
                        val bounds = LatLngBounds.Builder()
                            .include(LatLng(region.north, region.east))
                            .include(LatLng(region.south, region.west))
                            .build()
                        mapView.post {
                            runCatching {
                                map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 48))
                                map.setMinZoomPreference((region.minZoom - 1).toDouble().coerceAtLeast(1.0))
                                map.setMaxZoomPreference(region.maxZoom.toDouble())
                            }
                            cameraTick++
                        }
                    }
                }

                // Update contour lines, peak/valley dots, transect line, drawn route, and scrub/tap probe
                LaunchedEffect(loadedStyle, demGrid, contourSegments, showContours, selectedAxis, drawnPoints, scrubPoint, tappedPoint) {
                    val style = loadedStyle ?: return@LaunchedEffect
                    // Contours (minor thin + major index bold)
                    val majorStep = (contourInterval * 2).coerceAtLeast(1)
                    val minorFeatures = if (showContours) {
                        contourSegments.filter { it.levelMeters % majorStep != 0 }.map { seg ->
                            Feature.fromGeometry(
                                LineString.fromLngLats(
                                    listOf(Point.fromLngLat(seg.lon1, seg.lat1), Point.fromLngLat(seg.lon2, seg.lat2))
                                )
                            )
                        }
                    } else emptyList()
                    val majorFeatures = if (showContours) {
                        contourSegments.filter { it.levelMeters % majorStep == 0 }.map { seg ->
                            Feature.fromGeometry(
                                LineString.fromLngLats(
                                    listOf(Point.fromLngLat(seg.lon1, seg.lat1), Point.fromLngLat(seg.lon2, seg.lat2))
                                )
                            )
                        }
                    } else emptyList()
                    style.getSourceAs<GeoJsonSource>(CONTOUR_SOURCE_ID)
                        ?.setGeoJson(FeatureCollection.fromFeatures(minorFeatures))
                    style.getSourceAs<GeoJsonSource>(CONTOUR_MAJOR_SOURCE_ID)
                        ?.setGeoJson(FeatureCollection.fromFeatures(majorFeatures))
                    val vis = if (showContours) Property.VISIBLE else Property.NONE
                    style.getLayer(CONTOUR_LAYER_ID)?.setProperties(visibility(vis))
                    style.getLayer(CONTOUR_MAJOR_LAYER_ID)?.setProperties(visibility(vis))

                    // Peak / valley markers
                    val peak = peakPoint
                    val valley = valleyPoint
                    style.getSourceAs<GeoJsonSource>(EXTREMA_PEAK_SOURCE_ID)?.setGeoJson(
                        if (peak != null) FeatureCollection.fromFeature(Feature.fromGeometry(Point.fromLngLat(peak.longitude, peak.latitude)))
                        else FeatureCollection.fromFeatures(emptyArray())
                    )
                    style.getSourceAs<GeoJsonSource>(EXTREMA_VALLEY_SOURCE_ID)?.setGeoJson(
                        if (valley != null) FeatureCollection.fromFeature(Feature.fromGeometry(Point.fromLngLat(valley.longitude, valley.latitude)))
                        else FeatureCollection.fromFeatures(emptyArray())
                    )

                    // Active cross-section line (hidden when user draws a custom route)
                    val transectFeatures = if (demGrid != null && drawnPoints.size < 2) {
                        val (a, b) = demGrid!!.crossSectionEndpoints(selectedAxis)
                        listOf(
                            Feature.fromGeometry(
                                LineString.fromLngLats(
                                    listOf(Point.fromLngLat(a.second, a.first), Point.fromLngLat(b.second, b.first))
                                )
                            )
                        )
                    } else emptyList()
                    style.getSourceAs<GeoJsonSource>(TRANSECT_SOURCE_ID)
                        ?.setGeoJson(FeatureCollection.fromFeatures(transectFeatures))

                    // Drawn custom route
                    val drawGeo = drawnPoints.map { Point.fromLngLat(it.second, it.first) }
                    style.getSourceAs<GeoJsonSource>(DRAW_LINE_SOURCE_ID)?.setGeoJson(
                        if (drawGeo.size >= 2) FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(drawGeo)))
                        else FeatureCollection.fromFeatures(emptyArray())
                    )
                    style.getSourceAs<GeoJsonSource>(DRAW_PTS_SOURCE_ID)?.setGeoJson(
                        FeatureCollection.fromFeatures(drawGeo.map { Feature.fromGeometry(it) })
                    )

                    // Probe marker (scrub point takes priority over tap point)
                    val probeLatLon = scrubPoint?.let { it.latitude to it.longitude } ?: tappedPoint
                    style.getSourceAs<GeoJsonSource>(PROBE_SOURCE_ID)?.setGeoJson(
                        if (probeLatLon != null) FeatureCollection.fromFeature(Feature.fromGeometry(Point.fromLngLat(probeLatLon.second, probeLatLon.first)))
                        else FeatureCollection.fromFeatures(emptyArray())
                    )
                }

                // Map tap: query offline DEM immediately (online fallback if missing) and optionally draw route
                DisposableEffect(mapInstance, drawMode, demGrid) {
                    val map = mapInstance ?: return@DisposableEffect onDispose {}
                    val listener = MapLibreMap.OnMapClickListener { latLng ->
                        if (drawMode) {
                            drawnPoints = drawnPoints + (latLng.latitude to latLng.longitude)
                        }
                        tappedPoint = latLng.latitude to latLng.longitude
                        val localEle = demGrid?.sampleAt(latLng.latitude, latLng.longitude)
                        if (localEle != null) {
                            tappedElevation = localEle
                            tappedSourceLabel = "离线DEM"
                        } else {
                            tappedElevation = null
                            tappedSourceLabel = "查询中…"
                            scope.launch {
                                val remote = OpenMeteoElevationClient.fetchElevationMeters(latLng.latitude, latLng.longitude)
                                if (tappedPoint == (latLng.latitude to latLng.longitude)) {
                                    tappedElevation = remote
                                    tappedSourceLabel = if (remote != null) "在线DEM" else "无数据"
                                }
                            }
                        }
                        true
                    }
                    map.addOnMapClickListener(listener)
                    onDispose { map.removeOnMapClickListener(listener) }
                }

                // Map viewport with floating elevation labels & controls
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp)),
                ) {
                    AndroidView(
                        factory = { mapView },
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Projected numeric elevation labels along every contour level (zero glyph dependency)
                    val map = mapInstance
                    if (map != null && cameraTick >= 0) {
                        if (showContours && contourLabels.isNotEmpty() && mapView.width > 0 && mapView.height > 0) {
                            val placedScreen = ArrayList<Pair<Float, Float>>()
                            val minLabelDistPx = with(density) { 38.dp.toPx() }
                            contourLabels.forEach { lbl ->
                                val pt = runCatching { map.projection.toScreenLocation(LatLng(lbl.latitude, lbl.longitude)) }.getOrNull()
                                if (pt != null && pt.x > 18 && pt.y > 14 && pt.x < mapView.width - 18 && pt.y < mapView.height - 14) {
                                    val collides = placedScreen.any { (px, py) ->
                                        kotlin.math.hypot(px - pt.x, py - pt.y) < minLabelDistPx
                                    }
                                    if (!collides) {
                                        placedScreen.add(pt.x to pt.y)
                                        Surface(
                                            modifier = Modifier.offset {
                                                IntOffset(
                                                    (pt.x - with(density) { 16.dp.toPx() }).roundToInt(),
                                                    (pt.y - with(density) { 8.dp.toPx() }).roundToInt(),
                                                )
                                            },
                                            shape = RoundedCornerShape(4.dp),
                                            color = if (lbl.isMajor) Color(0xE67A4419) else Color(0xCCFFFFFF),
                                        ) {
                                            Text(
                                                text = "${lbl.levelMeters}m",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (lbl.isMajor) FontWeight.Bold else FontWeight.Medium,
                                                color = if (lbl.isMajor) Color.White else Color(0xFF6B3C14),
                                                modifier = Modifier.padding(horizontal = 3.dp, vertical = 0.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        peakPoint?.let { p ->
                            val pt = runCatching { map.projection.toScreenLocation(LatLng(p.latitude, p.longitude)) }.getOrNull()
                            if (pt != null && pt.x > 10 && pt.y > 10 && pt.x < mapView.width - 10 && pt.y < mapView.height - 10) {
                                Surface(
                                    modifier = Modifier.offset {
                                        IntOffset(
                                            (pt.x - with(density) { 28.dp.toPx() }).roundToInt(),
                                            (pt.y - with(density) { 26.dp.toPx() }).roundToInt(),
                                        )
                                    },
                                    shape = RoundedCornerShape(6.dp),
                                    color = sem.warn.copy(alpha = 0.92f),
                                    shadowElevation = 2.dp,
                                ) {
                                    Text(
                                        "▲ ${p.elevationMeters.roundToInt()}m",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                        valleyPoint?.let { v ->
                            val pt = runCatching { map.projection.toScreenLocation(LatLng(v.latitude, v.longitude)) }.getOrNull()
                            if (pt != null && pt.x > 10 && pt.y > 10 && pt.x < mapView.width - 10 && pt.y < mapView.height - 10) {
                                Surface(
                                    modifier = Modifier.offset {
                                        IntOffset(
                                            (pt.x - with(density) { 28.dp.toPx() }).roundToInt(),
                                            (pt.y + with(density) { 8.dp.toPx() }).roundToInt(),
                                        )
                                    },
                                    shape = RoundedCornerShape(6.dp),
                                    color = sem.cool.copy(alpha = 0.92f),
                                    shadowElevation = 2.dp,
                                ) {
                                    Text(
                                        "▼ ${v.elevationMeters.roundToInt()}m",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Right-side control buttons
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PreviewControlCircle("+") { mapInstance?.animateCamera(CameraUpdateFactory.zoomIn()) }
                        PreviewControlCircle("−") { mapInstance?.animateCamera(CameraUpdateFactory.zoomOut()) }
                        PreviewControlCircle("⌖") {
                            val b = LatLngBounds.Builder()
                                .include(LatLng(region.north, region.east))
                                .include(LatLng(region.south, region.west))
                                .build()
                            mapInstance?.animateCamera(CameraUpdateFactory.newLatLngBounds(b, 48))
                        }
                        PreviewControlCircle("✎", active = drawMode) { drawMode = !drawMode }
                    }

                    // Bottom on-map readout pill (tap elevation / draw mode)
                    if (tappedPoint != null || drawMode || drawnPoints.isNotEmpty()) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f),
                            shadowElevation = 3.dp,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val distLabel = if (drawnDistanceMeters >= 1000.0) "${"%.2f".format(drawnDistanceMeters / 1000.0)}km" else "${drawnDistanceMeters.roundToInt()}m"
                                val text = buildString {
                                    if (drawMode || drawnPoints.isNotEmpty()) {
                                        append(if (drawnPoints.isEmpty()) "点图画线看剖面" else "${drawnPoints.size}点·$distLabel")
                                    }
                                    if (tappedPoint != null) {
                                        if (isNotEmpty()) append(" · ")
                                        append(tappedElevation?.let { "海拔 ${it.roundToInt()}m ($tappedSourceLabel)" } ?: tappedSourceLabel)
                                    }
                                }
                                Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                if (drawnPoints.isNotEmpty()) {
                                    Text(
                                        "清空",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable {
                                                drawnPoints = emptyList()
                                                scrubPoint = null
                                            }
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Elevation trend & contour controls card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AssistChip(
                                onClick = { showContours = !showContours },
                                label = {
                                    Text(
                                        if (demGrid != null) "等高线 ${contourInterval}m" else "等高线",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                border = if (showContours && demGrid != null) BorderStroke(1.5.dp, Color(0xFF8D5524)) else null,
                            )
                            if (drawnPoints.size >= 2) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        "当前：自定义划线高度趋势",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    )
                                }
                            } else {
                                CrossSectionAxis.entries.forEach { axis ->
                                    AssistChip(
                                        onClick = { selectedAxis = axis },
                                        label = { Text(axis.label, style = MaterialTheme.typography.labelSmall) },
                                        border = if (selectedAxis == axis) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                    )
                                }
                            }
                        }

                        ElevationTrendChart(
                            profile = activeProfile,
                            chartHeight = 76.dp,
                            title = if (drawnPoints.size >= 2) "划线高度趋势" else "高度趋势 · ${selectedAxis.label}剖面",
                            onScrubPointChanged = { scrubPoint = it },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewControlCircle(
    label: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (active) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
        shadowElevation = 2.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (active) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private fun ensurePreviewLayers(style: Style, region: OfflineMapRegionItem) {
    val ring = listOf(
        Point.fromLngLat(region.west, region.north),
        Point.fromLngLat(region.east, region.north),
        Point.fromLngLat(region.east, region.south),
        Point.fromLngLat(region.west, region.south),
        Point.fromLngLat(region.west, region.north),
    )
    style.addSource(GeoJsonSource(BOUNDS_SOURCE_ID, Feature.fromGeometry(Polygon.fromLngLats(listOf(ring)))))
    style.addLayer(
        FillLayer(BOUNDS_FILL_LAYER_ID, BOUNDS_SOURCE_ID).withProperties(
            fillColor("#1B5E20"),
            fillOpacity(0.06f),
        )
    )
    style.addLayer(
        LineLayer(BOUNDS_LINE_LAYER_ID, BOUNDS_SOURCE_ID).withProperties(
            lineColor("#1B5E20"),
            lineWidth(2.6f),
            lineDasharray(arrayOf(2.5f, 1.5f)),
        )
    )

    // Generated offline DEM contour overlay (minor + major index contours)
    style.addSource(GeoJsonSource(CONTOUR_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    style.addLayer(
        LineLayer(CONTOUR_LAYER_ID, CONTOUR_SOURCE_ID).withProperties(
            lineColor("#8D5524"),
            lineWidth(1.0f),
            lineOpacity(0.55f),
            lineCap(Property.LINE_CAP_ROUND),
            lineJoin(Property.LINE_JOIN_ROUND),
        )
    )
    style.addSource(GeoJsonSource(CONTOUR_MAJOR_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    style.addLayer(
        LineLayer(CONTOUR_MAJOR_LAYER_ID, CONTOUR_MAJOR_SOURCE_ID).withProperties(
            lineColor("#7A4419"),
            lineWidth(2.0f),
            lineOpacity(0.82f),
            lineCap(Property.LINE_CAP_ROUND),
            lineJoin(Property.LINE_JOIN_ROUND),
        )
    )

    // Cross-section transect line
    style.addSource(GeoJsonSource(TRANSECT_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    style.addLayer(
        LineLayer(TRANSECT_LAYER_ID, TRANSECT_SOURCE_ID).withProperties(
            lineColor("#EF6C00"),
            lineWidth(2.5f),
            lineOpacity(0.88f),
            lineDasharray(arrayOf(2.2f, 1.4f)),
        )
    )

    // User-drawn custom profile line
    style.addSource(GeoJsonSource(DRAW_LINE_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    style.addLayer(
        LineLayer(DRAW_LINE_LAYER_ID, DRAW_LINE_SOURCE_ID).withProperties(
            lineColor("#D84315"),
            lineWidth(3.5f),
            lineCap(Property.LINE_CAP_ROUND),
            lineJoin(Property.LINE_JOIN_ROUND),
        )
    )
    style.addSource(GeoJsonSource(DRAW_PTS_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    style.addLayer(
        CircleLayer(DRAW_PTS_LAYER_ID, DRAW_PTS_SOURCE_ID).withProperties(
            circleRadius(4.5f),
            circleColor("#D84315"),
            circleStrokeColor("#FFFFFF"),
            circleStrokeWidth(1.5f),
        )
    )

    // Peak (amber) & valley (blue) dots
    style.addSource(GeoJsonSource(EXTREMA_PEAK_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    style.addLayer(
        CircleLayer(EXTREMA_PEAK_LAYER_ID, EXTREMA_PEAK_SOURCE_ID).withProperties(
            circleRadius(5.5f),
            circleColor("#F57C00"),
            circleStrokeColor("#FFFFFF"),
            circleStrokeWidth(2f),
        )
    )
    style.addSource(GeoJsonSource(EXTREMA_VALLEY_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    style.addLayer(
        CircleLayer(EXTREMA_VALLEY_LAYER_ID, EXTREMA_VALLEY_SOURCE_ID).withProperties(
            circleRadius(5.5f),
            circleColor("#1565C0"),
            circleStrokeColor("#FFFFFF"),
            circleStrokeWidth(2f),
        )
    )

    // Center dot
    style.addSource(GeoJsonSource(CENTER_SOURCE_ID, Feature.fromGeometry(Point.fromLngLat(region.centerLon, region.centerLat))))
    style.addLayer(
        CircleLayer(CENTER_LAYER_ID, CENTER_SOURCE_ID).withProperties(
            circleRadius(4.5f),
            circleColor("#1B5E20"),
            circleStrokeColor("#FFFFFF"),
            circleStrokeWidth(1.5f),
        )
    )

    // Interactive probe dot (scrub / tap)
    style.addSource(GeoJsonSource(PROBE_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    style.addLayer(
        CircleLayer(PROBE_LAYER_ID, PROBE_SOURCE_ID).withProperties(
            circleRadius(6.5f),
            circleColor("#C62828"),
            circleStrokeColor("#FFFFFF"),
            circleStrokeWidth(2.2f),
        )
    )
}
