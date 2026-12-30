package com.gogogo.appgo.ui.common

import android.annotation.SuppressLint
import android.view.MotionEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gogogo.appgo.data.ContourLabelPoint
import com.gogogo.appgo.ui.theme.appSemanticColors
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Creates and lifecycle-manages a MapLibre [MapView] safely inside vertically scrolling
 * Compose containers, eliminating duplicate lifecycle/touch boilerplate across screens.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun rememberManagedMapView(key: Any = Unit): MapView {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val mapView = remember(context, key) {
        MapLibre.getInstance(context.applicationContext)
        com.gogogo.appgo.data.MapLibreStyleRegistry.installOfflineStyleInterceptor(context)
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

    return mapView
}

/**
 * High-contrast cartographic overlay palette designed to stay crisp over both bright urban/topo
 * tiles (OSM, OpenTopoMap) and dark satellite imagery in light or dark system themes.
 */
internal object MapOverlayPalette {
    val ContainerDark = Color(0xE0132238)
    val RimSubtle = Color.White.copy(alpha = 0.36f)
    val RimActive = Color.White.copy(alpha = 0.85f)
    val ForegroundLight = Color.White
    val OnlineAccent = Color(0xFF6EE7B7)
    val OfflineAccent = Color(0xFFFCD34D)
    val NeedleNorth = Color(0xFFFF6B6B)
    val NeedleSouth = Color(0xFFCBD5E1)
    val ContourMinorLine = "#6D3B14"
    val ContourMajorLine = "#4E260A"
    val ContourMajorColor = Color(0xFF4E260A)
}

/**
 * Shared accessible circular map overlay button (`+`, `−`, `⌖`, `✎`, `等`).
 * Outer Box satisfies Material/WCAG 48dp minimum touch target while visual circle remains compact.
 * Uses a high-contrast dark frosted fill with a subtle light rim so icons never wash out on map tiles.
 */
@Composable
fun MapControlCircleButton(
    label: String,
    contentDescription: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(com.gogogo.appgo.ui.theme.AppDimensions.MinTouchTarget)
            .clip(CircleShape)
            .semantics { this.contentDescription = contentDescription }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.size(com.gogogo.appgo.ui.theme.AppDimensions.MapControlVisualSize),
            shape = CircleShape,
            color = if (active) MaterialTheme.colorScheme.primary else MapOverlayPalette.ContainerDark,
            border = BorderStroke(
                width = if (active) 1.5.dp else 1.dp,
                color = if (active) MapOverlayPalette.RimActive else MapOverlayPalette.RimSubtle,
            ),
            shadowElevation = 4.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MapOverlayPalette.ForegroundLight,
                )
            }
        }
    }
}

/**
 * Screen-projected numeric elevation pills rendered along contour lines.
 * Includes collision avoidance and a label cap for consistent 60/120Hz scrolling.
 */
@Composable
fun ContourLabelOverlay(
    map: MapLibreMap,
    mapView: MapView,
    labels: List<ContourLabelPoint>,
    cameraTick: Int,
    maxLabels: Int = 24,
    minSpacingDp: Float = 40f,
) {
    if (cameraTick < 0 || labels.isEmpty() || mapView.width <= 0 || mapView.height <= 0) return
    val density = LocalDensity.current
    val sem = appSemanticColors()
    val minDistPx = with(density) { minSpacingDp.dp.toPx() }
    val halfW = with(density) { 16.dp.toPx() }
    val halfH = with(density) { 8.dp.toPx() }
    val placedScreen = ArrayList<Pair<Float, Float>>(maxLabels)

    var count = 0
    for (lbl in labels) {
        if (count >= maxLabels) break
        val pt = runCatching {
            map.projection.toScreenLocation(LatLng(lbl.latitude, lbl.longitude))
        }.getOrNull() ?: continue
        if (pt.x > 16 && pt.y > 14 && pt.x < mapView.width - 16 && pt.y < mapView.height - 14) {
            val collides = placedScreen.any { (px, py) -> hypot(px - pt.x, py - pt.y) < minDistPx }
            if (!collides) {
                placedScreen.add(pt.x to pt.y)
                count++
                Surface(
                    modifier = Modifier.offset {
                        IntOffset((pt.x - halfW).roundToInt(), (pt.y - halfH).roundToInt())
                    },
                    shape = RoundedCornerShape(4.dp),
                    color = if (lbl.isMajor) MapOverlayPalette.ContourMajorColor.copy(alpha = 0.94f)
                    else Color.White.copy(alpha = 0.94f),
                    border = BorderStroke(
                        width = if (lbl.isMajor) 0.75.dp else 0.75.dp,
                        color = if (lbl.isMajor) Color.White.copy(alpha = 0.70f)
                        else MapOverlayPalette.ContourMajorColor.copy(alpha = 0.55f),
                    ),
                    shadowElevation = 1.dp,
                ) {
                    Text(
                        text = "${lbl.levelMeters}m",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (lbl.isMajor) Color.White else MapOverlayPalette.ContourMajorColor,
                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 0.dp),
                    )
                }
            }
        }
    }
}

/**
 * Projected Compose text badges anchored at key navigation maneuver nodes (turns, waypoints, arrival).
 * Uses screen projection instead of remote MapLibre glyph stacks so Chinese labels remain crisp offline
 * across every raster and vector basemap.
 */
@Composable
fun ManeuverLabelOverlay(
    map: MapLibreMap,
    mapView: MapView,
    maneuvers: List<com.gogogo.appgo.domain.navigation.NavManeuver>,
    cameraTick: Int,
    maxLabels: Int = 12,
    minSpacingDp: Float = 56f,
) {
    if (cameraTick < 0 || maneuvers.isEmpty() || mapView.width <= 0 || mapView.height <= 0) return
    val density = LocalDensity.current
    val sem = appSemanticColors()
    val minDistPx = with(density) { minSpacingDp.dp.toPx() }
    val halfW = with(density) { 28.dp.toPx() }
    val chipH = with(density) { 22.dp.toPx() }
    val placedScreen = ArrayList<Pair<Float, Float>>(maxLabels)

    var count = 0
    for (m in maneuvers) {
        if (m.type == com.gogogo.appgo.domain.navigation.TurnType.DEPART) continue
        if (count >= maxLabels) break
        val pt = runCatching {
            map.projection.toScreenLocation(LatLng(m.latitude, m.longitude))
        }.getOrNull() ?: continue
        if (pt.x > 24 && pt.y > 24 && pt.x < mapView.width - 24 && pt.y < mapView.height - 24) {
            val collides = placedScreen.any { (px, py) -> hypot(px - pt.x, py - pt.y) < minDistPx }
            if (!collides) {
                placedScreen.add(pt.x to pt.y)
                count++
                val glyph = when (m.type) {
                    com.gogogo.appgo.domain.navigation.TurnType.TURN_LEFT -> "↰"
                    com.gogogo.appgo.domain.navigation.TurnType.SHARP_LEFT -> "↺"
                    com.gogogo.appgo.domain.navigation.TurnType.SLIGHT_LEFT -> "↖"
                    com.gogogo.appgo.domain.navigation.TurnType.TURN_RIGHT -> "↱"
                    com.gogogo.appgo.domain.navigation.TurnType.SHARP_RIGHT -> "↻"
                    com.gogogo.appgo.domain.navigation.TurnType.SLIGHT_RIGHT -> "↗"
                    com.gogogo.appgo.domain.navigation.TurnType.U_TURN -> "↷"
                    com.gogogo.appgo.domain.navigation.TurnType.WAYPOINT -> "◆"
                    com.gogogo.appgo.domain.navigation.TurnType.ARRIVE -> "⚑"
                    else -> "↑"
                }
                val bgColor = when (m.type) {
                    com.gogogo.appgo.domain.navigation.TurnType.ARRIVE -> sem.safe.copy(alpha = 0.94f)
                    com.gogogo.appgo.domain.navigation.TurnType.WAYPOINT -> sem.warn.copy(alpha = 0.94f)
                    else -> Color(0xFF0F172A).copy(alpha = 0.86f)
                }
                val shortLabel = m.instruction.take(8)
                Surface(
                    modifier = Modifier.offset {
                        IntOffset((pt.x - halfW).roundToInt(), (pt.y - chipH - 6f).roundToInt())
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = bgColor,
                    shadowElevation = 3.dp,
                ) {
                    Text(
                        text = "$glyph $shortLabel",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

enum class PlannerPinRole { START, VIA, END }

data class PlannerPin(
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val role: PlannerPinRole,
)

/**
 * Projected multi-stop planner pins (Start / Via 1..N / End) rendered offline over any basemap.
 */
@Composable
fun PlannerPinOverlay(
    map: MapLibreMap,
    mapView: MapView,
    pins: List<PlannerPin>,
    cameraTick: Int,
) {
    if (cameraTick < 0 || pins.isEmpty() || mapView.width <= 0 || mapView.height <= 0) return
    val density = LocalDensity.current
    val sem = appSemanticColors()
    val halfW = with(density) { 14.dp.toPx() }
    val chipH = with(density) { 26.dp.toPx() }

    for (pin in pins) {
        val pt = runCatching {
            map.projection.toScreenLocation(LatLng(pin.latitude, pin.longitude))
        }.getOrNull() ?: continue
        if (pt.x > 10 && pt.y > 10 && pt.x < mapView.width - 10 && pt.y < mapView.height - 10) {
            val bg = when (pin.role) {
                PlannerPinRole.START -> sem.safe
                PlannerPinRole.VIA -> sem.warn
                PlannerPinRole.END -> sem.danger
            }
            Surface(
                modifier = Modifier.offset {
                    IntOffset((pt.x - halfW).roundToInt(), (pt.y - chipH).roundToInt())
                },
                shape = RoundedCornerShape(999.dp),
                color = bg,
                shadowElevation = 4.dp,
                border = androidx.compose.foundation.BorderStroke(1.5.dp, Color.White),
            ) {
                Text(
                    text = pin.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
    }
}

/**
 * Shared high-contrast collapsible panel for map tools & basemap selection across Navigation and Record screens.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MapToolsCollapsiblePanel(
    headingUpEnabled: Boolean,
    selectedBasemap: TrackMapBasemap,
    onToggleHeadingUp: () -> Unit,
    onRecenter: () -> Unit,
    onSelectBasemap: (TrackMapBasemap) -> Unit,
    pickingNow: Boolean = false,
    autoZoomEnabled: Boolean = false,
    warnColor: Color = Color(0xFFF59E0B),
    onTogglePick: (() -> Unit)? = null,
    onToggleAutoZoom: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MapOverlayPalette.ContainerDark.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MapOverlayPalette.RimSubtle),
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
                    color = Color.White.copy(alpha = 0.72f),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (onTogglePick != null) {
                        FloatingMapChip(
                            label = stringResource(if (pickingNow) R.string.nav_pick_map_on else R.string.nav_pick_map),
                            active = pickingNow,
                            activeColor = warnColor,
                            onClick = onTogglePick,
                        )
                    }
                    FloatingMapChip(
                        label = stringResource(if (headingUpEnabled) R.string.rec_map_heading_up else R.string.rec_map_north_up),
                        active = headingUpEnabled,
                        onClick = onToggleHeadingUp,
                    )
                    if (onToggleAutoZoom != null) {
                        FloatingMapChip(
                            label = stringResource(if (autoZoomEnabled) R.string.nav_auto_zoom_on else R.string.nav_auto_zoom_off),
                            active = autoZoomEnabled,
                            onClick = onToggleAutoZoom,
                        )
                    }
                    FloatingMapChip(
                        label = stringResource(R.string.rec_map_recenter),
                        active = false,
                        onClick = onRecenter,
                    )
                }
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.16f),
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.nav_map_group_basemap),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.72f),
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
fun FloatingMapChip(
    label: String,
    active: Boolean,
    activeColor: Color? = null,
    onClick: () -> Unit,
) {
    val bg = when {
        active && activeColor != null -> activeColor
        active -> MaterialTheme.colorScheme.primary
        else -> MapOverlayPalette.ContainerDark
    }
    val rim = if (active) MapOverlayPalette.RimActive else MapOverlayPalette.RimSubtle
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
                color = MapOverlayPalette.ForegroundLight,
                maxLines = 1,
            )
        }
    }
}
