package com.gogogo.appgo.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.data.ElevationProfilePoint
import com.gogogo.appgo.data.OfflineDemGrid
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlin.math.roundToInt

/**
 * Reusable outdoor elevation trend / cross-section chart with peak/valley markers
 * and interactive horizontal scrub readout.
 */
@Composable
fun ElevationTrendChart(
    profile: List<ElevationProfilePoint>,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 84.dp,
    title: String? = null,
    showSummaryLine: Boolean = true,
    onScrubPointChanged: ((ElevationProfilePoint?) -> Unit)? = null,
) {
    val sem = appSemanticColors()
    val strokeColor = sem.safe
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val peakColor = sem.warn
    val valleyColor = sem.cool
    val scrubColor = MaterialTheme.colorScheme.primary

    val stats = remember(profile) { OfflineDemGrid.computeStats(profile) }
    var scrubIndex by remember(profile) { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (title != null || (showSummaryLine && stats != null)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val activePoint = scrubIndex?.let { profile.getOrNull(it) }
                if (activePoint != null) {
                    Text(
                        text = "${formatDistShort(activePoint.distanceMeters)} · 海拔 ${activePoint.elevationMeters.roundToInt()} m",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = scrubColor,
                    )
                } else if (title != null) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (showSummaryLine && stats != null) {
                    Text(
                        text = "↑${stats.gainMeters.roundToInt()}m ↓${stats.lossMeters.roundToInt()}m · 高差 ${stats.reliefMeters.roundToInt()}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (profile.size < 2 || stats == null) {
            Text(
                text = "暂无足够高度采样数据",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }

        val minE = stats.minElevationMeters
        val maxE = stats.maxElevationMeters
        val spanE = (maxE - minE).coerceAtLeast(10.0)
        val totalDist = stats.distanceMeters.coerceAtLeast(1.0)
        val peakIdx = remember(profile) { profile.indices.maxByOrNull { profile[it].elevationMeters } ?: 0 }
        val valleyIdx = remember(profile) { profile.indices.minByOrNull { profile[it].elevationMeters } ?: 0 }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Left Y-axis ticks
            Column(
                modifier = Modifier.height(chartHeight),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text("${maxE.roundToInt()}m", style = MaterialTheme.typography.labelSmall, color = peakColor)
                Text("${((maxE + minE) / 2.0).roundToInt()}m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${minE.roundToInt()}m", style = MaterialTheme.typography.labelSmall, color = valleyColor)
            }

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(chartHeight)
                    .pointerInput(profile) {
                        detectTapGestures { offset ->
                            val idx = ((offset.x / size.width.toFloat()).coerceIn(0f, 1f) * (profile.size - 1))
                                .roundToInt()
                                .coerceIn(0, profile.size - 1)
                            scrubIndex = if (scrubIndex == idx) null else idx
                            onScrubPointChanged?.invoke(scrubIndex?.let { profile.getOrNull(it) })
                        }
                    }
                    .pointerInput(profile) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                scrubIndex = null
                                onScrubPointChanged?.invoke(null)
                            },
                            onDragCancel = {
                                scrubIndex = null
                                onScrubPointChanged?.invoke(null)
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val idx = ((change.position.x / size.width.toFloat()).coerceIn(0f, 1f) * (profile.size - 1))
                                    .roundToInt()
                                    .coerceIn(0, profile.size - 1)
                                scrubIndex = idx
                                onScrubPointChanged?.invoke(profile.getOrNull(idx))
                            },
                        )
                    },
            ) {
                val w = size.width
                val h = size.height
                val topPad = 6.dp.toPx()
                val botPad = 6.dp.toPx()
                val usableH = (h - topPad - botPad).coerceAtLeast(1f)

                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                // Horizontal grid lines
                drawLine(gridColor, Offset(0f, topPad), Offset(w, topPad), strokeWidth = 1f, pathEffect = dash)
                drawLine(gridColor, Offset(0f, topPad + usableH / 2f), Offset(w, topPad + usableH / 2f), strokeWidth = 1f, pathEffect = dash)
                drawLine(gridColor, Offset(0f, topPad + usableH), Offset(w, topPad + usableH), strokeWidth = 1f)

                fun pointXY(i: Int): Offset {
                    val p = profile[i]
                    val x = ((p.distanceMeters / totalDist).coerceIn(0.0, 1.0) * w).toFloat()
                    val yNorm = ((p.elevationMeters - minE) / spanE).coerceIn(0.0, 1.0).toFloat()
                    val y = topPad + usableH * (1f - yNorm)
                    return Offset(x, y)
                }

                val linePath = Path()
                val fillPath = Path()
                profile.indices.forEach { i ->
                    val pt = pointXY(i)
                    if (i == 0) {
                        linePath.moveTo(pt.x, pt.y)
                        fillPath.moveTo(pt.x, topPad + usableH)
                        fillPath.lineTo(pt.x, pt.y)
                    } else {
                        linePath.lineTo(pt.x, pt.y)
                        fillPath.lineTo(pt.x, pt.y)
                    }
                }
                val lastPt = pointXY(profile.lastIndex)
                fillPath.lineTo(lastPt.x, topPad + usableH)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(strokeColor.copy(alpha = 0.34f), strokeColor.copy(alpha = 0.04f)),
                        startY = topPad,
                        endY = topPad + usableH,
                    ),
                )
                drawPath(
                    path = linePath,
                    color = strokeColor,
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )

                // Peak & valley dots
                val peakXY = pointXY(peakIdx)
                val valleyXY = pointXY(valleyIdx)
                drawCircle(peakColor, radius = 3.5.dp.toPx(), center = peakXY)
                drawCircle(Color.White, radius = 1.6.dp.toPx(), center = peakXY)
                drawCircle(valleyColor, radius = 3.5.dp.toPx(), center = valleyXY)
                drawCircle(Color.White, radius = 1.6.dp.toPx(), center = valleyXY)

                // Active scrub crosshair
                scrubIndex?.let { idx ->
                    if (idx in profile.indices) {
                        val sXY = pointXY(idx)
                        drawLine(
                            color = scrubColor,
                            start = Offset(sXY.x, topPad),
                            end = Offset(sXY.x, topPad + usableH),
                            strokeWidth = 1.4.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f),
                        )
                        drawCircle(scrubColor, radius = 4.5.dp.toPx(), center = sXY)
                        drawCircle(Color.White, radius = 2.dp.toPx(), center = sXY)
                    }
                }
            }
        }

        // X-axis endpoints
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "0 km",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "拖动曲线查看各点海拔",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            )
            Text(
                text = formatDistShort(totalDist),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatDistShort(meters: Double): String =
    if (meters >= 1000.0) "${"%.2f".format(meters / 1000.0)} km" else "${meters.roundToInt()} m"
