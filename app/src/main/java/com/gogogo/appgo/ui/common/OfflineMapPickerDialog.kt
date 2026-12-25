package com.gogogo.appgo.ui.common

import android.annotation.SuppressLint
import android.view.MotionEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gogogo.appgo.data.CrossSectionAxis
import com.gogogo.appgo.data.OfflineBasemapOption
import com.gogogo.appgo.data.OfflineBounds
import com.gogogo.appgo.data.OfflineDemGrid
import com.gogogo.appgo.data.OfflineElevationCache
import com.gogogo.appgo.data.OfflineMapEstimator
import com.gogogo.appgo.data.OfflineMapManager
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

private enum class PickerMode(val label: String) {
    POINT_RADIUS("点击选点"),
    TWO_CORNER_BOX("两点框选区域"),
}

private const val PICKER_BOX_SOURCE_ID = "picker-box-source"
private const val PICKER_BOX_FILL_ID = "picker-box-fill"
private const val PICKER_BOX_LINE_ID = "picker-box-line"
private const val PICKER_POINTS_SOURCE_ID = "picker-points-source"
private const val PICKER_POINTS_LAYER_ID = "picker-points-layer"

@SuppressLint("ClickableViewAccessibility")
@Composable
fun OfflineMapPickerDialog(
    initialCenterLat: Double,
    initialCenterLon: Double,
    initialRadiusKm: Int,
    initialBounds: OfflineBounds?,
    basemap: OfflineBasemapOption,
    minZoom: Int,
    maxZoom: Int,
    onDismiss: () -> Unit,
    onConfirm: (bounds: OfflineBounds, isCustomBox: Boolean, basemap: OfflineBasemapOption) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var pickerMode by remember {
        mutableStateOf(if (initialBounds != null) PickerMode.TWO_CORNER_BOX else PickerMode.POINT_RADIUS)
    }
    var selectedBasemap by remember { mutableStateOf(basemap) }
    var radiusKm by remember { mutableStateOf(initialRadiusKm.coerceIn(1, 50)) }
    var pickedCenter by remember { mutableStateOf(LatLng(initialCenterLat, initialCenterLon)) }
    var cornerA by remember {
        mutableStateOf(initialBounds?.let { LatLng(it.north, it.west) })
    }
    var cornerB by remember {
        mutableStateOf(initialBounds?.let { LatLng(it.south, it.east) })
    }
    var viewportBounds by remember { mutableStateOf<OfflineBounds?>(null) }

    val activeBounds: OfflineBounds? = when (pickerMode) {
        PickerMode.POINT_RADIUS -> OfflineMapEstimator.boundsFromCenterRadius(
            pickedCenter.latitude,
            pickedCenter.longitude,
            radiusKm,
        )
        PickerMode.TWO_CORNER_BOX -> {
            val a = cornerA
            val b = cornerB
            if (a != null && b != null) {
                OfflineMapEstimator.normalizeBounds(a.latitude, a.longitude, b.latitude, b.longitude)
            } else viewportBounds
        }
    }

    val estimate = activeBounds?.let {
        OfflineMapEstimator.estimateBounds(it, minZoom, maxZoom, selectedBasemap)
    }

    var previewDem by remember { mutableStateOf<OfflineDemGrid?>(null) }
    var previewDemLoading by remember { mutableStateOf(false) }

    LaunchedEffect(activeBounds?.north, activeBounds?.south, activeBounds?.east, activeBounds?.west) {
        val b = activeBounds ?: run {
            previewDem = null
            return@LaunchedEffect
        }
        delay(550)
        previewDemLoading = true
        previewDem = OfflineElevationCache.fetchGridForBounds(regionId = -1L, bounds = b, rows = 7, cols = 7)
        previewDemLoading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.86f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("地图选点 / 框选区域", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) { Text("取消") }
                }

                // Mode toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PickerMode.entries.forEach { mode ->
                        AssistChip(
                            onClick = {
                                pickerMode = mode
                                if (mode == PickerMode.TWO_CORNER_BOX && cornerA == null && cornerB == null) {
                                    // Clean start for two-corner picking
                                }
                            },
                            label = { Text(mode.label) },
                            border = if (pickerMode == mode) {
                                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            } else null,
                        )
                    }
                    if (pickerMode == PickerMode.TWO_CORNER_BOX) {
                        AssistChip(
                            onClick = {
                                viewportBounds?.let { vb ->
                                    cornerA = LatLng(vb.north, vb.west)
                                    cornerB = LatLng(vb.south, vb.east)
                                }
                            },
                            label = { Text("框选当前视野") },
                        )
                        if (cornerA != null || cornerB != null) {
                            AssistChip(
                                onClick = {
                                    cornerA = null
                                    cornerB = null
                                },
                                label = { Text("重选角点") },
                            )
                        }
                    }
                }

                // Basemap & optional radius chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OfflineBasemapOption.entries.forEach { bm ->
                        AssistChip(
                            onClick = { selectedBasemap = bm },
                            label = { Text(bm.label) },
                            border = if (selectedBasemap == bm) {
                                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            } else null,
                        )
                    }
                }

                if (pickerMode == PickerMode.POINT_RADIUS) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("半径", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        listOf(2, 3, 5, 10, 20, 30).forEach { r ->
                            AssistChip(
                                onClick = { radiusKm = r },
                                label = { Text("${r}km") },
                                border = if (radiusKm == r) {
                                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                } else null,
                            )
                        }
                    }
                }

                Text(
                    text = when (pickerMode) {
                        PickerMode.POINT_RADIUS -> "点击地图任意位置移动中心点，绿色虚线框为将要下载的范围。"
                        PickerMode.TWO_CORNER_BOX -> when {
                            cornerA == null -> "请点击地图选择矩形第 1 个角点（或点“框选当前视野”）。"
                            cornerB == null -> "已设第 1 个角点，请再点击地图选择对角点。"
                            else -> "已框选矩形区域，可点“重选角点”或继续点击调整。"
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )

                val mapView = remember(context) {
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
                        map.moveCamera(CameraUpdateFactory.newLatLngZoom(pickedCenter, 11.5))
                        map.addOnCameraIdleListener {
                            val vis = map.projection.visibleRegion.latLngBounds
                            viewportBounds = OfflineMapEstimator.normalizeBounds(
                                vis.latitudeNorth,
                                vis.longitudeEast,
                                vis.latitudeSouth,
                                vis.longitudeWest,
                            )
                        }
                        mapInstance = map
                    }
                }

                // Keep click listener aligned with current pickerMode state
                DisposableEffect(mapInstance, pickerMode, cornerA, cornerB) {
                    val map = mapInstance ?: return@DisposableEffect onDispose {}
                    val listener = MapLibreMap.OnMapClickListener { latLng ->
                        when (pickerMode) {
                            PickerMode.POINT_RADIUS -> pickedCenter = latLng
                            PickerMode.TWO_CORNER_BOX -> {
                                if (cornerA == null || (cornerA != null && cornerB != null)) {
                                    cornerA = latLng
                                    cornerB = null
                                } else {
                                    cornerB = latLng
                                }
                            }
                        }
                        true
                    }
                    map.addOnMapClickListener(listener)
                    onDispose { map.removeOnMapClickListener(listener) }
                }

                LaunchedEffect(mapInstance, selectedBasemap) {
                    val map = mapInstance ?: return@LaunchedEffect
                    val styleBuilder = when (selectedBasemap) {
                        OfflineBasemapOption.OPENTOPO_HIKING -> Style.Builder().fromJson(OfflineMapManager.OPENTOPO_HIKING_STYLE_JSON)
                        OfflineBasemapOption.OPENTOPO_RASTER -> Style.Builder().fromJson(OfflineMapManager.OPENTOPO_STYLE_JSON)
                        OfflineBasemapOption.OPENFREEMAP_VECTOR -> Style.Builder().fromUri(OfflineMapManager.OFFLINE_VECTOR_STYLE_URL)
                        OfflineBasemapOption.OSM_RASTER -> Style.Builder().fromJson(OfflineMapManager.OSM_STYLE_JSON)
                    }
                    loadedStyle = null
                    map.setStyle(styleBuilder) { style ->
                        ensurePickerLayers(style)
                        loadedStyle = style
                    }
                }

                LaunchedEffect(loadedStyle, pickerMode, pickedCenter, radiusKm, cornerA, cornerB) {
                    val style = loadedStyle ?: return@LaunchedEffect
                    val displayBounds = when (pickerMode) {
                        PickerMode.POINT_RADIUS -> OfflineMapEstimator.boundsFromCenterRadius(
                            pickedCenter.latitude, pickedCenter.longitude, radiusKm
                        )
                        PickerMode.TWO_CORNER_BOX -> {
                            val a = cornerA
                            val b = cornerB
                            if (a != null && b != null) {
                                OfflineMapEstimator.normalizeBounds(a.latitude, a.longitude, b.latitude, b.longitude)
                            } else null
                        }
                    }
                    val markerPoints = when (pickerMode) {
                        PickerMode.POINT_RADIUS -> listOf(pickedCenter)
                        PickerMode.TWO_CORNER_BOX -> listOfNotNull(cornerA, cornerB)
                    }
                    updatePickerOverlay(style, displayBounds, markerPoints)
                }

                AndroidView(
                    factory = { mapView },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp)),
                )

                if (activeBounds != null && estimate != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                "中心 ${"%.4f".format(activeBounds.centerLat)}, ${"%.4f".format(activeBounds.centerLon)} · 约半径 ${activeBounds.approxRadiusKm()}km",
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Text(
                                "预计 ${estimate.tileCount} 瓦片 · 约 ${"%.1f".format(estimate.estimatedMb)} MB（Z$minZoom~Z$maxZoom）" +
                                    if (estimate.tileCount > 2500) " · 建议缩小范围" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (estimate.tileCount > 2500) appSemanticColors().warn else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val dem = previewDem
                            if (dem != null && dem.hasData) {
                                Text(
                                    "区域海拔 ${dem.minElevation?.roundToInt() ?: "--"}~${dem.maxElevation?.roundToInt() ?: "--"}m · 高差 ${dem.reliefMeters?.roundToInt() ?: "--"}m（下载后离线可用）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = appSemanticColors().safe,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                ElevationTrendChart(
                                    profile = remember(dem) { dem.crossSectionProfile(CrossSectionAxis.WEST_EAST, samples = 20) },
                                    chartHeight = 48.dp,
                                    title = "西→东高度趋势",
                                )
                            } else if (previewDemLoading) {
                                Text(
                                    "正在预估区域海拔与高度趋势…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        activeBounds?.let { bounds ->
                            onConfirm(
                                bounds,
                                pickerMode == PickerMode.TWO_CORNER_BOX,
                                selectedBasemap,
                            )
                        }
                    },
                    enabled = activeBounds != null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("确认选区并回填")
                }
            }
        }
    }
}

private fun ensurePickerLayers(style: Style) {
    if (style.getSource(PICKER_BOX_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(PICKER_BOX_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(PICKER_BOX_FILL_ID) == null) {
        style.addLayer(
            FillLayer(PICKER_BOX_FILL_ID, PICKER_BOX_SOURCE_ID).withProperties(
                fillColor("#1B5E20"),
                fillOpacity(0.14f),
            )
        )
    }
    if (style.getLayer(PICKER_BOX_LINE_ID) == null) {
        style.addLayer(
            LineLayer(PICKER_BOX_LINE_ID, PICKER_BOX_SOURCE_ID).withProperties(
                lineColor("#1B5E20"),
                lineWidth(3f),
                lineDasharray(arrayOf(2.5f, 1.5f)),
            )
        )
    }
    if (style.getSource(PICKER_POINTS_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(PICKER_POINTS_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(PICKER_POINTS_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(PICKER_POINTS_LAYER_ID, PICKER_POINTS_SOURCE_ID).withProperties(
                circleRadius(7f),
                circleColor("#D84315"),
                circleStrokeColor("#FFFFFF"),
                circleStrokeWidth(2.5f),
            )
        )
    }
}

private fun updatePickerOverlay(style: Style, bounds: OfflineBounds?, points: List<LatLng>) {
    val boxCollection = if (bounds != null) {
        val ring = listOf(
            Point.fromLngLat(bounds.west, bounds.north),
            Point.fromLngLat(bounds.east, bounds.north),
            Point.fromLngLat(bounds.east, bounds.south),
            Point.fromLngLat(bounds.west, bounds.south),
            Point.fromLngLat(bounds.west, bounds.north),
        )
        FeatureCollection.fromFeature(Feature.fromGeometry(Polygon.fromLngLats(listOf(ring))))
    } else {
        FeatureCollection.fromFeatures(emptyArray())
    }
    style.getSourceAs<GeoJsonSource>(PICKER_BOX_SOURCE_ID)?.setGeoJson(boxCollection)

    val pointFeatures = points.map { Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)) }
    style.getSourceAs<GeoJsonSource>(PICKER_POINTS_SOURCE_ID)?.setGeoJson(FeatureCollection.fromFeatures(pointFeatures))
}
