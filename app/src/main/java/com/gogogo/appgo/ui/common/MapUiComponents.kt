package com.gogogo.appgo.ui.common

import android.annotation.SuppressLint
import android.view.MotionEvent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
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
 * Shared accessible circular map overlay button (`+`, `−`, `⌖`, `✎`, `等`).
 * Outer Box satisfies Material/WCAG 48dp minimum touch target while visual circle remains compact.
 * Uses tonal elevation instead of heavy drop shadow for OLED Dark clarity.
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
            color = if (active) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            tonalElevation = com.gogogo.appgo.ui.theme.AppDimensions.TonalFloating,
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
                    color = if (lbl.isMajor) sem.contourMajor.copy(alpha = 0.90f)
                    else Color.White.copy(alpha = 0.80f),
                ) {
                    Text(
                        text = "${lbl.levelMeters}m",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (lbl.isMajor) FontWeight.Bold else FontWeight.Medium,
                        color = if (lbl.isMajor) Color.White else sem.contourMajor,
                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 0.dp),
                    )
                }
            }
        }
    }
}
