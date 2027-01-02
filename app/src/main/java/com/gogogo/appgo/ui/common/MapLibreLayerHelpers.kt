package com.gogogo.appgo.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import kotlin.math.roundToInt
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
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

internal const val ALT_REF_SOURCE_ID = "appgo-gpx-alt-ref-source"
internal const val ALT_REF_LAYER_ID = "appgo-gpx-alt-ref-layer"
internal const val MULTI_COMPARE_SOURCE_ID = "appgo-gpx-multi-compare-source"
internal const val MULTI_COMPARE_LAYER_ID = "appgo-gpx-multi-compare-layer"
internal const val MULTI_COMPARE_MARKERS_SOURCE_ID = "appgo-gpx-multi-compare-markers-source"
internal const val MULTI_COMPARE_MARKERS_LAYER_ID = "appgo-gpx-multi-compare-markers-layer"
internal const val REF_SOURCE_ID = "appgo-gpx-ref-source"
internal const val REF_LAYER_ID = "appgo-gpx-ref-layer"
internal const val REF_COLOR_SOURCE_ID = "appgo-gpx-ref-color-source"
internal const val REF_COLOR_LAYER_ID = "appgo-gpx-ref-color-layer"
internal const val TRACK_SOURCE_ID = "appgo-gpx-track-source"
internal const val TRACK_LAYER_ID = "appgo-gpx-track-layer"
internal const val TRACK_COLOR_SOURCE_ID = "appgo-gpx-track-color-source"
internal const val TRACK_COLOR_LAYER_ID = "appgo-gpx-track-color-layer"
internal const val START_SOURCE_ID = "appgo-gpx-start-source"
internal const val START_LAYER_ID = "appgo-gpx-start-layer"
internal const val END_SOURCE_ID = "appgo-gpx-end-source"
internal const val END_LAYER_ID = "appgo-gpx-end-layer"
internal const val CURRENT_SOURCE_ID = "appgo-gpx-current-source"
internal const val CURRENT_LAYER_ID = "appgo-gpx-current-layer"
internal const val WPT_SOURCE_ID = "appgo-gpx-wpt-source"
internal const val WPT_LAYER_ID = "appgo-gpx-wpt-layer"
internal const val HIGHLIGHT_SOURCE_ID = "appgo-gpx-highlight-source"
internal const val HIGHLIGHT_LAYER_ID = "appgo-gpx-highlight-layer"
internal const val MEASURE_LINE_SOURCE_ID = "appgo-gpx-measure-line-source"
internal const val MEASURE_LINE_LAYER_ID = "appgo-gpx-measure-line-layer"
internal const val MEASURE_PTS_SOURCE_ID = "appgo-gpx-measure-pts-source"
internal const val MEASURE_PTS_LAYER_ID = "appgo-gpx-measure-pts-layer"
internal const val OFFLINE_CONTOUR_MINOR_SOURCE_ID = "appgo-offline-contour-minor-source"
internal const val OFFLINE_CONTOUR_MINOR_LAYER_ID = "appgo-offline-contour-minor-layer"
internal const val OFFLINE_CONTOUR_MAJOR_SOURCE_ID = "appgo-offline-contour-major-source"
internal const val OFFLINE_CONTOUR_MAJOR_LAYER_ID = "appgo-offline-contour-major-layer"
internal const val REJOIN_LINE_SOURCE_ID = "appgo-gpx-rejoin-line-source"
internal const val REJOIN_LINE_LAYER_ID = "appgo-gpx-rejoin-line-layer"
internal const val HEADING_CONE_SOURCE_ID = "appgo-gpx-heading-cone-source"
internal const val HEADING_CONE_LAYER_ID = "appgo-gpx-heading-cone-layer"
internal const val HEADING_ARROW_SOURCE_ID = "appgo-gpx-heading-arrow-source"
internal const val HEADING_ARROW_LAYER_ID = "appgo-gpx-heading-arrow-layer"
internal const val HEADING_ARROW_OUTLINE_LAYER_ID = "appgo-gpx-heading-arrow-outline-layer"
internal const val TARGET_LINE_SOURCE_ID = "appgo-gpx-target-line-source"
internal const val TARGET_LINE_LAYER_ID = "appgo-gpx-target-line-layer"
internal const val TARGET_PIN_SOURCE_ID = "appgo-gpx-target-pin-source"
internal const val TARGET_PIN_LAYER_ID = "appgo-gpx-target-pin-layer"

internal fun ensureOverlayLayers(style: Style) {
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
    if (style.getSource(MULTI_COMPARE_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(MULTI_COMPARE_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(MULTI_COMPARE_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(MULTI_COMPARE_LAYER_ID, MULTI_COMPARE_SOURCE_ID).withProperties(
                lineColor(Expression.toColor(Expression.get("color"))),
                lineWidth(4.0f),
                lineOpacity(0.92f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
            )
        )
    }
    if (style.getSource(MULTI_COMPARE_MARKERS_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(MULTI_COMPARE_MARKERS_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(MULTI_COMPARE_MARKERS_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(MULTI_COMPARE_MARKERS_LAYER_ID, MULTI_COMPARE_MARKERS_SOURCE_ID).withProperties(
                circleRadius(6.5f),
                circleColor(Expression.toColor(Expression.get("color"))),
                circleStrokeColor("#FFFFFF"),
                circleStrokeWidth(2.2f),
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

    if (style.getSource(REF_COLOR_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(REF_COLOR_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(REF_COLOR_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(REF_COLOR_LAYER_ID, REF_COLOR_SOURCE_ID).withProperties(
                lineColor(Expression.toColor(Expression.get("color"))),
                lineWidth(5.0f),
                lineOpacity(0.95f),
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
    if (style.getSource(TRACK_COLOR_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(TRACK_COLOR_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(TRACK_COLOR_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(TRACK_COLOR_LAYER_ID, TRACK_COLOR_SOURCE_ID).withProperties(
                lineColor(Expression.toColor(Expression.get("color"))),
                lineWidth(5.0f),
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

    if (style.getSource(HEADING_ARROW_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(HEADING_ARROW_SOURCE_ID, FeatureCollection.fromFeatures(emptyArray())))
    }
    if (style.getLayer(HEADING_ARROW_LAYER_ID) == null) {
        style.addLayer(
            FillLayer(HEADING_ARROW_LAYER_ID, HEADING_ARROW_SOURCE_ID).withProperties(
                fillColor("#2563EB"),
                fillOpacity(1.0f),
            )
        )
    }
    if (style.getLayer(HEADING_ARROW_OUTLINE_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(HEADING_ARROW_OUTLINE_LAYER_ID, HEADING_ARROW_SOURCE_ID).withProperties(
                lineColor("#FFFFFF"),
                lineWidth(2.0f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
            )
        )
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

/**
 * Builds a sharp navigation chevron/triangle pointing along [headingDeg], scaled to map zoom
 * so the direction indicator stays crisp and legible from street zoom to mountain overview.
 */
private fun buildHeadingArrowFeature(
    lat: Double,
    lon: Double,
    headingDeg: Float,
    sizeMeters: Double,
): Feature {
    val cosLat = kotlin.math.cos(Math.toRadians(lat)).coerceAtLeast(0.15)
    fun offsetPoint(bearingDeg: Double, distMeters: Double): Point {
        val rad = Math.toRadians(bearingDeg)
        val dLat = (distMeters * kotlin.math.cos(rad)) / 110_574.0
        val dLon = (distMeters * kotlin.math.sin(rad)) / (111_320.0 * cosLat)
        return Point.fromLngLat(lon + dLon, lat + dLat)
    }
    val h = headingDeg.toDouble()
    val tip = offsetPoint(h, sizeMeters * 1.45)
    val leftWing = offsetPoint(h - 142.0, sizeMeters * 0.98)
    val tailNotch = offsetPoint(h + 180.0, sizeMeters * 0.40)
    val rightWing = offsetPoint(h + 142.0, sizeMeters * 0.98)
    return Feature.fromGeometry(Polygon.fromLngLats(listOf(listOf(tip, leftWing, tailNotch, rightWing, tip))))
}

@Composable
internal fun MiniMapCompassBadge(
    headingDegrees: Float?,
    mapBearingDegrees: Float,
    onClick: (() -> Unit)? = null,
) {
    val hasHeading = headingDegrees != null && headingDegrees.isFinite()
    val normHeading = if (hasHeading) ((headingDegrees % 360f) + 360f) % 360f else 0f
    val northAngle = -mapBearingDegrees
    val headingArrowAngle = normHeading - mapBearingDegrees
    val ringColor = Color.White.copy(alpha = 0.45f)
    val primaryColor = Color(0xFF60A5FA)
    val shape = RoundedCornerShape(14.dp)
    Surface(
        shape = shape,
        color = MapOverlayPalette.ContainerDark,
        border = androidx.compose.foundation.BorderStroke(1.dp, MapOverlayPalette.RimSubtle),
        shadowElevation = 4.dp,
        modifier = Modifier
            .width(44.dp)
            .clip(shape)
            .let { if (onClick != null) it.clickable { onClick() } else it },
    ) {
        Column(
            modifier = Modifier.padding(vertical = 5.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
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
                drawLine(color = MapOverlayPalette.NeedleNorth, start = c, end = nTip, strokeWidth = 2.8f)
                drawLine(color = MapOverlayPalette.NeedleSouth, start = c, end = sTip, strokeWidth = 1.8f)
                if (hasHeading) {
                    // Crisp directional triangle pointer on the outer rim
                    val hRad = Math.toRadians((headingArrowAngle - 90f).toDouble())
                    val perpRad = hRad + Math.PI / 2.0
                    val triTip = androidx.compose.ui.geometry.Offset(
                        c.x + (r * 0.98f * kotlin.math.cos(hRad)).toFloat(),
                        c.y + (r * 0.98f * kotlin.math.sin(hRad)).toFloat(),
                    )
                    val baseCenter = androidx.compose.ui.geometry.Offset(
                        c.x + (r * 0.46f * kotlin.math.cos(hRad)).toFloat(),
                        c.y + (r * 0.46f * kotlin.math.sin(hRad)).toFloat(),
                    )
                    val wing = r * 0.30f
                    val triLeft = androidx.compose.ui.geometry.Offset(
                        baseCenter.x + (wing * kotlin.math.cos(perpRad)).toFloat(),
                        baseCenter.y + (wing * kotlin.math.sin(perpRad)).toFloat(),
                    )
                    val triRight = androidx.compose.ui.geometry.Offset(
                        baseCenter.x - (wing * kotlin.math.cos(perpRad)).toFloat(),
                        baseCenter.y - (wing * kotlin.math.sin(perpRad)).toFloat(),
                    )
                    val arrowPath = androidx.compose.ui.graphics.Path().apply {
                        moveTo(triTip.x, triTip.y)
                        lineTo(triLeft.x, triLeft.y)
                        lineTo(triRight.x, triRight.y)
                        close()
                    }
                    drawPath(path = arrowPath, color = primaryColor)
                }
                drawCircle(color = Color.White, radius = 1.8f, center = c)
            }
            if (hasHeading) {
                Text(
                    text = "${normHeading.roundToInt()}°",
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = MapOverlayPalette.ForegroundLight,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = azimuthDirection(normHeading),
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    style = MaterialTheme.typography.labelSmall,
                    color = MapOverlayPalette.ForegroundLight.copy(alpha = 0.80f),
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

internal fun updateOverlayData(
    style: Style,
    points: List<GpsTrackPoint>,
    referencePoints: List<GpsTrackPoint>,
    alternativePoints: List<List<GpsTrackPoint>> = emptyList(),
    multiCompareTracks: List<Pair<List<GpsTrackPoint>, String>> = emptyList(),
    waypoints: List<GpsWaypoint>,
    highlightPoint: GpsTrackPoint?,
    currentLocation: Pair<Double, Double>?,
    segmentBreakIndices: Set<Int> = emptySet(),
    rejoinPoint: Pair<Double, Double>? = null,
    targetPoint: Pair<Double, Double>? = null,
    headingDegrees: Float? = null,
    zoomLevel: Double = 14.0,
    trackColorMode: com.gogogo.appgo.domain.navigation.TrackColorMode = com.gogogo.appgo.domain.navigation.TrackColorMode.SOLID,
    referenceColorMode: com.gogogo.appgo.domain.navigation.TrackColorMode = com.gogogo.appgo.domain.navigation.TrackColorMode.SOLID,
    maxHrBpm: Int = 192,
) {
    val hasHeading = currentLocation != null && headingDegrees != null && headingDegrees.isFinite()
    style.getSourceAs<GeoJsonSource>(HEADING_CONE_SOURCE_ID)?.setGeoJson(
        if (hasHeading) {
            val coneMeters = (60.0 * Math.pow(2.0, (15.0 - zoomLevel).coerceIn(-3.0, 7.0))).coerceIn(25.0, 6000.0)
            FeatureCollection.fromFeature(
                buildHeadingConeFeature(currentLocation.first, currentLocation.second, headingDegrees, coneMeters)
            )
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
    )
    style.getSourceAs<GeoJsonSource>(HEADING_ARROW_SOURCE_ID)?.setGeoJson(
        if (hasHeading) {
            val arrowMeters = (22.0 * Math.pow(2.0, (15.0 - zoomLevel).coerceIn(-3.0, 7.0))).coerceIn(10.0, 2600.0)
            FeatureCollection.fromFeature(
                buildHeadingArrowFeature(currentLocation.first, currentLocation.second, headingDegrees, arrowMeters)
            )
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
    )
    // Hide the round dot beneath the directional chevron arrow so the triangle stays crisp and clean
    style.getLayer(CURRENT_LAYER_ID)?.setProperties(
        org.maplibre.android.style.layers.PropertyFactory.circleOpacity(if (hasHeading) 0f else 1f),
        org.maplibre.android.style.layers.PropertyFactory.circleStrokeOpacity(if (hasHeading) 0f else 1f),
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
    val wptFeatures = waypoints.mapIndexed { idx, wpt ->
        Feature.fromGeometry(Point.fromLngLat(wpt.longitude, wpt.latitude)).apply {
            addNumberProperty("idx", idx)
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
    val compareFeatures = multiCompareTracks.filter { it.first.size >= 2 }.map { (pts, hexColor) ->
        Feature.fromGeometry(LineString.fromLngLats(pts.map { Point.fromLngLat(it.longitude, it.latitude) })).apply {
            addStringProperty("color", hexColor)
        }
    }
    style.getSourceAs<GeoJsonSource>(MULTI_COMPARE_SOURCE_ID)?.setGeoJson(
        FeatureCollection.fromFeatures(compareFeatures)
    )
    val compareMarkerFeatures = multiCompareTracks.filter { it.first.size >= 2 }.flatMap { (pts, _) ->
        val start = pts.first()
        val end = pts.last()
        listOf(
            Feature.fromGeometry(Point.fromLngLat(start.longitude, start.latitude)).apply {
                addStringProperty("color", "#2E7D32")
            },
            Feature.fromGeometry(Point.fromLngLat(end.longitude, end.latitude)).apply {
                addStringProperty("color", "#C62828")
            },
        )
    }
    style.getSourceAs<GeoJsonSource>(MULTI_COMPARE_MARKERS_SOURCE_ID)?.setGeoJson(
        FeatureCollection.fromFeatures(compareMarkerFeatures)
    )
    val refGeoPoints = referencePoints.map { Point.fromLngLat(it.longitude, it.latitude) }
    val coloredRefSegs = if (referenceColorMode != com.gogogo.appgo.domain.navigation.TrackColorMode.SOLID && referencePoints.size >= 2) {
        com.gogogo.appgo.domain.navigation.TrackColorGrader.buildSegments(
            points = referencePoints,
            mode = referenceColorMode,
            maxHrBpm = maxHrBpm,
        )
    } else emptyList()
    style.getSourceAs<GeoJsonSource>(REF_SOURCE_ID)?.setGeoJson(
        if (refGeoPoints.size >= 2 && coloredRefSegs.isEmpty()) {
            FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(refGeoPoints)))
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
    )
    style.getSourceAs<GeoJsonSource>(REF_COLOR_SOURCE_ID)?.setGeoJson(
        if (coloredRefSegs.isNotEmpty()) {
            val features = coloredRefSegs.map { seg ->
                val slice = (seg.startIndex..seg.endIndex).map { Point.fromLngLat(referencePoints[it].longitude, referencePoints[it].latitude) }
                Feature.fromGeometry(LineString.fromLngLats(slice)).apply {
                    addStringProperty("color", seg.colorHex)
                }
            }
            FeatureCollection.fromFeatures(features)
        } else {
            FeatureCollection.fromFeatures(emptyArray())
        }
    )

    val geoPoints = points.map { Point.fromLngLat(it.longitude, it.latitude) }
    val coloredTrackSegs = if (trackColorMode != com.gogogo.appgo.domain.navigation.TrackColorMode.SOLID && points.size >= 2) {
        com.gogogo.appgo.domain.navigation.TrackColorGrader.buildSegments(
            points = points,
            mode = trackColorMode,
            segmentBreakIndices = segmentBreakIndices,
            maxHrBpm = maxHrBpm,
        )
    } else emptyList()
    val trackFeatureCollection = if (coloredTrackSegs.isNotEmpty()) {
        FeatureCollection.fromFeatures(emptyArray())
    } else if (segmentBreakIndices.isNotEmpty() && points.size >= 2) {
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
    style.getSourceAs<GeoJsonSource>(TRACK_COLOR_SOURCE_ID)?.setGeoJson(
        if (coloredTrackSegs.isNotEmpty()) {
            val features = coloredTrackSegs.map { seg ->
                val slice = (seg.startIndex..seg.endIndex).map { Point.fromLngLat(points[it].longitude, points[it].latitude) }
                Feature.fromGeometry(LineString.fromLngLats(slice)).apply {
                    addStringProperty("color", seg.colorHex)
                }
            }
            FeatureCollection.fromFeatures(features)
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

internal fun fitCamera(
    map: MapLibreMap,
    points: List<GpsTrackPoint>,
    referencePoints: List<GpsTrackPoint>,
    alternativePoints: List<List<GpsTrackPoint>> = emptyList(),
    multiCompareTracks: List<Pair<List<GpsTrackPoint>, String>> = emptyList(),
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
        multiCompareTracks.forEach { (pts, _) -> pts.forEach { add(LatLng(it.latitude, it.longitude)) } }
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
