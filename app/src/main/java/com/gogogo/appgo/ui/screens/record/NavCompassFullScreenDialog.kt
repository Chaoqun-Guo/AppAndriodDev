package com.gogogo.appgo.ui.screens.record

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gogogo.appgo.R
import com.gogogo.appgo.data.GpxAnalytics
import com.gogogo.appgo.domain.navigation.NavSessionStatus
import com.gogogo.appgo.domain.navigation.RouteManeuverExtractor
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.azimuthDirection
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Sunlight-readable, power-friendly full-screen compass-arrow navigation HUD.
 * Straight up on the giant arrow always points toward the next maneuver or off-route rejoin point.
 */
@Composable
fun NavCompassFullScreenDialog(
    uiState: AppUiState,
    onClearReferenceRoute: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sem = appSemanticColors()
    val nav = uiState.navSnapshot
    val status = nav?.status ?: NavSessionStatus.IDLE
    val isOff = status == NavSessionStatus.OFF_ROUTE
    val isArr = status == NavSessionStatus.ARRIVED

    val accent = when {
        isOff -> sem.danger
        isArr -> sem.safe
        else -> sem.safe
    }
    val statusBg = when {
        isOff -> sem.dangerBg
        isArr -> sem.safeBg
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val statusLabel = when {
        isOff -> stringResource(R.string.nav_compass_status_off)
        isArr -> stringResource(R.string.nav_compass_status_arrived)
        else -> stringResource(R.string.nav_compass_status_following)
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val savedTarget by com.gogogo.appgo.data.TargetGuidanceStore.targetFlow.collectAsState()
    val currentLat = uiState.currentLatitude
    val currentLon = uiState.currentLongitude
    val activeTarget = savedTarget
    val targetGuidance = if (uiState.referenceRouteFileName == null && activeTarget != null &&
        currentLat != null && currentLon != null
    ) {
        com.gogogo.appgo.domain.navigation.TargetGuidanceCalculator.compute(
            currentLat = currentLat,
            currentLon = currentLon,
            target = activeTarget,
            speedMps = uiState.currentSpeedMps,
        )
    } else null
    val deviceHeading = uiState.azimuthDegree
    val targetBearing = nav?.bearingToTargetDeg
        ?: uiState.trackBackGuidance?.bearingToStartDegrees
        ?: targetGuidance?.bearingDeg
    val relativeDelta = if (targetBearing != null) {
        RouteManeuverExtractor.normalizeSignedAngle(targetBearing - deviceHeading)
    } else 0f
    val smoothArrowAngle by animateFloatAsState(
        targetValue = relativeDelta,
        animationSpec = tween(durationMillis = 180),
        label = "navArrowAngle",
    )
    val smoothBezelAngle by animateFloatAsState(
        targetValue = -deviceHeading,
        animationSpec = tween(durationMillis = 180),
        label = "navBezelAngle",
    )

    val distMeters = when {
        isOff -> nav?.offRouteDistanceMeters
        nav != null -> nav.distanceToNextManeuverMeters
        targetGuidance != null -> targetGuidance.distanceMeters
        else -> uiState.trackBackGuidance?.distanceToStartMeters
    }
    val primaryInstruction = when {
        isOff -> stringResource(
            R.string.nav_compass_rejoin_dir,
            targetBearing?.let { azimuthDirection(it) } ?: "--",
        )
        isArr -> stringResource(R.string.nav_hud_arrived)
        nav?.nextManeuver != null -> nav.nextManeuver.instruction
        targetGuidance != null -> targetGuidance.target.name.ifBlank { stringResource(R.string.nav_target_pin_default) }
        else -> stringResource(R.string.nav_hud_continue)
    }
    val deltaText = if (targetBearing != null && !isArr) {
        val deg = abs(relativeDelta).roundToInt()
        when {
            deg <= 12 -> stringResource(R.string.nav_compass_on_bearing)
            relativeDelta > 0f -> stringResource(R.string.nav_compass_turn_right_deg, deg)
            else -> stringResource(R.string.nav_compass_turn_left_deg, deg)
        }
    } else ""

    val unitSystem = uiState.settings.unitSystem
    val bezelColor = MaterialTheme.colorScheme.outlineVariant
    val tickStrong = MaterialTheme.colorScheme.onSurface
    val northColor = sem.danger
    val surfaceRing = MaterialTheme.colorScheme.surfaceContainer

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar: status badge + route name + close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(shape = RoundedCornerShape(999.dp), color = statusBg) {
                    Text(
                        statusLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                Text(
                    text = uiState.referenceRouteFileName?.removeSuffix(".gpx").orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
                OutlinedButton(onClick = onDismiss) {
                    Text(stringResource(R.string.nav_compass_close))
                }
            }

            // Center giant compass arrow dial + distance
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.size(270.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val radius = size.minDimension / 2f - 14f

                        drawCircle(color = surfaceRing, radius = radius, center = center)
                        drawCircle(color = bezelColor, radius = radius, center = center, style = Stroke(width = 4f))

                        // Rotating bezel ticks (north marker in red)
                        rotate(degrees = smoothBezelAngle, pivot = center) {
                            for (i in 0 until 36) {
                                val deg = i * 10f
                                val rad = Math.toRadians((deg - 90f).toDouble())
                                val isCardinal = i % 9 == 0
                                val isMajor = i % 3 == 0
                                val inner = radius - when {
                                    isCardinal -> 28f
                                    isMajor -> 18f
                                    else -> 10f
                                }
                                val start = Offset(center.x + (inner * cos(rad)).toFloat(), center.y + (inner * sin(rad)).toFloat())
                                val end = Offset(center.x + (radius * cos(rad)).toFloat(), center.y + (radius * sin(rad)).toFloat())
                                drawLine(
                                    color = when {
                                        i == 0 -> northColor
                                        isCardinal -> tickStrong
                                        else -> bezelColor
                                    },
                                    start = start,
                                    end = end,
                                    strokeWidth = if (isCardinal) 6f else 2.5f,
                                    cap = StrokeCap.Round,
                                )
                            }
                        }

                        // Giant target-steering chevron arrow
                        rotate(degrees = smoothArrowAngle, pivot = center) {
                            val tipY = center.y - radius * 0.72f
                            val tailY = center.y + radius * 0.42f
                            val wingX = radius * 0.42f
                            val notchY = center.y + radius * 0.16f
                            val arrowPath = Path().apply {
                                moveTo(center.x, tipY)
                                lineTo(center.x + wingX, tailY)
                                lineTo(center.x, notchY)
                                lineTo(center.x - wingX, tailY)
                                close()
                            }
                            drawPath(path = arrowPath, color = accent)
                            drawCircle(color = Color.White.copy(alpha = 0.28f), radius = 14f, center = Offset(center.x, center.y))
                        }
                    }

                    // Fixed top lubber triangle showing phone heading axis
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .size(10.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                }

                Text(
                    text = distMeters?.let { formatDistance(it, unitSystem) } ?: "--",
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 52.sp,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = primaryInstruction,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    textAlign = TextAlign.Center,
                )
                if (deltaText.isNotBlank()) {
                    Text(
                        text = "$deltaText · ${stringResource(R.string.nav_hud_bearing, targetBearing?.roundToInt() ?: 0, targetBearing?.let { azimuthDirection(it) } ?: "--")}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Bottom compact telemetry + stop button
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        NavMetricBlock(
                            label = stringResource(R.string.rec_ref_rem_dist),
                            value = nav?.let { formatDistance(it.remainingMeters, unitSystem) } ?: "--",
                        )
                        NavMetricBlock(
                            label = stringResource(R.string.rec_ref_rem_gain),
                            value = nav?.let { formatAltitude(it.remainingGainMeters, unitSystem) } ?: "--",
                        )
                        NavMetricBlock(
                            label = stringResource(R.string.rec_ref_rem_eta),
                            value = nav?.etaSeconds?.let { GpxAnalytics.formatCompactDuration(it) } ?: "--",
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        onClick = onDismiss,
                    ) {
                        Text(stringResource(R.string.nav_compass_back_map))
                    }
                    Button(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = sem.danger),
                        onClick = {
                            if (uiState.referenceRouteFileName != null) {
                                onClearReferenceRoute()
                            } else {
                                com.gogogo.appgo.data.TargetGuidanceStore.clear(context)
                            }
                            onDismiss()
                        },
                    ) {
                        Text(stringResource(R.string.nav_compass_stop), color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun NavMetricBlock(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
