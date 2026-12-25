package com.gogogo.appgo.ui.common

import android.annotation.SuppressLint
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gogogo.appgo.data.OfflineMapManager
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
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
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
import org.maplibre.geojson.Point

enum class TrackMapBasemap(val label: String, val attribution: String) {
    OPENTOPO_HIKING(
        label = "等高线+步道",
        attribution = "© OpenTopoMap · © Waymarked Trails · © OpenStreetMap",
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

private const val OPENFREEMAP_LIBERTY_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

private val OSM_RASTER_STYLE_JSON = """
{
  "version": 8,
  "sources": {
    "osm-raster": {
      "type": "raster",
      "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
      "tileSize": 256,
      "maxzoom": 19,
      "attribution": "© OpenStreetMap contributors"
    }
  },
  "layers": [
    { "id": "osm-layer", "type": "raster", "source": "osm-raster" }
  ]
}
""".trimIndent()

private val OPENTOPO_RASTER_STYLE_JSON = """
{
  "version": 8,
  "sources": {
    "opentopo-raster": {
      "type": "raster",
      "tiles": [
        "https://a.tile.opentopomap.org/{z}/{x}/{y}.png",
        "https://b.tile.opentopomap.org/{z}/{x}/{y}.png",
        "https://c.tile.opentopomap.org/{z}/{x}/{y}.png"
      ],
      "tileSize": 256,
      "maxzoom": 17,
      "attribution": "© OpenTopoMap (CC-BY-SA), © OpenStreetMap contributors"
    }
  },
  "layers": [
    { "id": "opentopo-layer", "type": "raster", "source": "opentopo-raster" }
  ]
}
""".trimIndent()

@SuppressLint("ClickableViewAccessibility")
@Composable
fun MapLibreTrackView(
    points: List<GpsTrackPoint>,
    basemap: TrackMapBasemap,
    modifier: Modifier = Modifier,
    referencePoints: List<GpsTrackPoint> = emptyList(),
    waypoints: List<GpsWaypoint> = emptyList(),
    highlightPoint: GpsTrackPoint? = null,
    currentLocation: Pair<Double, Double>? = null,
    autoFollowCamera: Boolean = true,
    recenterTrigger: Int = 0,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val mapView = remember(context) {
        MapLibre.getInstance(context.applicationContext)
        MapView(context).apply {
            onCreate(null)
            // Allow smooth pan/zoom when embedded inside a vertically scrolling page.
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

    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyle by remember { mutableStateOf<Style?>(null) }
    var hasFittedInitialCamera by remember { mutableStateOf(false) }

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
            mapInstance = map
        }
    }

    // Load style ONLY when basemap changes (avoids flickering/reloading tiles on every GPS point).
    LaunchedEffect(mapInstance, basemap) {
        val map = mapInstance ?: return@LaunchedEffect
        val styleBuilder = when (basemap) {
            TrackMapBasemap.OPENTOPO_HIKING -> Style.Builder().fromJson(OfflineMapManager.OPENTOPO_HIKING_STYLE_JSON)
            TrackMapBasemap.OPENTOPO -> Style.Builder().fromJson(OPENTOPO_RASTER_STYLE_JSON)
            TrackMapBasemap.OSM_STANDARD -> Style.Builder().fromJson(OSM_RASTER_STYLE_JSON)
            TrackMapBasemap.OPENFREEMAP_VECTOR -> Style.Builder().fromUri(OPENFREEMAP_LIBERTY_STYLE_URL)
            TrackMapBasemap.OFFLINE_CANVAS -> return@LaunchedEffect
        }
        loadedStyle = null
        map.setStyle(styleBuilder) { style ->
            ensureOverlayLayers(style)
            loadedStyle = style
        }
    }

    // Update GeoJSON sources smoothly in-place whenever track points or current location change.
    LaunchedEffect(loadedStyle, points, referencePoints, waypoints, highlightPoint, currentLocation) {
        val style = loadedStyle ?: return@LaunchedEffect
        val map = mapInstance ?: return@LaunchedEffect
        updateOverlayData(style, points, referencePoints, waypoints, highlightPoint, currentLocation)
        if (!hasFittedInitialCamera && (points.isNotEmpty() || referencePoints.isNotEmpty() || waypoints.isNotEmpty() || currentLocation != null)) {
            fitCamera(map, points, referencePoints, currentLocation)
            hasFittedInitialCamera = true
        } else if (autoFollowCamera && currentLocation != null && points.size <= 1 && referencePoints.isEmpty()) {
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(currentLocation.first, currentLocation.second), 15.5))
        }
    }

    LaunchedEffect(recenterTrigger) {
        if (recenterTrigger > 0) {
            val map = mapInstance ?: return@LaunchedEffect
            fitCamera(map, points, referencePoints, currentLocation)
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
    )
}

private fun ensureOverlayLayers(style: Style) {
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
}

private fun updateOverlayData(
    style: Style,
    points: List<GpsTrackPoint>,
    referencePoints: List<GpsTrackPoint>,
    waypoints: List<GpsWaypoint>,
    highlightPoint: GpsTrackPoint?,
    currentLocation: Pair<Double, Double>?,
) {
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
    val refGeoPoints = referencePoints.map { Point.fromLngLat(it.longitude, it.latitude) }
    style.getSourceAs<GeoJsonSource>(REF_SOURCE_ID)?.setGeoJson(
        if (refGeoPoints.size >= 2) {
            FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(refGeoPoints)))
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
    )

    val geoPoints = points.map { Point.fromLngLat(it.longitude, it.latitude) }

    style.getSourceAs<GeoJsonSource>(TRACK_SOURCE_ID)?.setGeoJson(
        if (geoPoints.size >= 2) {
            FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(geoPoints)))
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
    )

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
    currentLocation: Pair<Double, Double>?,
) {
    val coords = buildList {
        points.forEach { add(LatLng(it.latitude, it.longitude)) }
        referencePoints.forEach { add(LatLng(it.latitude, it.longitude)) }
        if (currentLocation != null && points.isEmpty() && referencePoints.isEmpty()) {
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
        map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 64))
    } else {
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(minLat, minLon), 15.5))
    }
}
