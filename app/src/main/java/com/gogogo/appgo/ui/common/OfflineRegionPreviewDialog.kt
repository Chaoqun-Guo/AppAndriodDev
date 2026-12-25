package com.gogogo.appgo.ui.common

import android.annotation.SuppressLint
import android.view.MotionEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.gogogo.appgo.data.OfflineMapRegionItem
import com.gogogo.appgo.ui.theme.appSemanticColors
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
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

private const val BOUNDS_SOURCE_ID = "offline-preview-bounds-source"
private const val BOUNDS_FILL_LAYER_ID = "offline-preview-bounds-fill"
private const val BOUNDS_LINE_LAYER_ID = "offline-preview-bounds-line"
private const val CENTER_SOURCE_ID = "offline-preview-center-source"
private const val CENTER_LAYER_ID = "offline-preview-center-layer"

@SuppressLint("ClickableViewAccessibility")
@Composable
fun OfflineRegionPreviewDialog(
    region: OfflineMapRegionItem,
    sizeText: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.80f),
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(region.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "${region.styleLabel} · Z${region.minZoom}~Z${region.maxZoom} · $sizeText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(onClick = onDismiss) { Text("关闭") }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "中心: ${"%.4f".format(region.centerLat)}, ${"%.4f".format(region.centerLon)} · 半径 ${region.radiusKm}km",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            if (region.isComplete) "已完整缓存" else "未完成",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (region.isComplete) appSemanticColors().safe else appSemanticColors().warn,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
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

                LaunchedEffect(mapInstance, region.id) {
                    val map = mapInstance ?: return@LaunchedEffect
                    map.setStyle(Style.Builder().fromUri(region.styleUrl)) { style ->
                        drawCoverageOverlay(style, region)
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
                        }
                    }
                }

                AndroidView(
                    factory = { mapView },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp)),
                )

                Text(
                    "绿虚线框为已缓存离线覆盖范围，断网可在此范围内缩放浏览。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun drawCoverageOverlay(style: Style, region: OfflineMapRegionItem) {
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
            fillOpacity(0.08f),
        )
    )
    style.addLayer(
        LineLayer(BOUNDS_LINE_LAYER_ID, BOUNDS_SOURCE_ID).withProperties(
            lineColor("#1B5E20"),
            lineWidth(3f),
            lineDasharray(arrayOf(2.5f, 1.5f)),
        )
    )
    val centerPoint = Point.fromLngLat(region.centerLon, region.centerLat)
    style.addSource(GeoJsonSource(CENTER_SOURCE_ID, Feature.fromGeometry(centerPoint)))
    style.addLayer(
        CircleLayer(CENTER_LAYER_ID, CENTER_SOURCE_ID).withProperties(
            circleRadius(6f),
            circleColor("#1B5E20"),
            circleStrokeColor("#FFFFFF"),
            circleStrokeWidth(2f),
        )
    )
}
