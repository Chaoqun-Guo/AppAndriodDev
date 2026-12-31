package com.gogogo.appgo.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.rememberTextMeasurer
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
    val chartColors = rememberAppChartColors()
    val textMeasurer = rememberTextMeasurer()
    val strokeColor = sem.safe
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
                        text = androidx.compose.ui.res.stringResource(
                            com.gogogo.appgo.R.string.elev_scrub_label,
                            formatDistShort(activePoint.distanceMeters),
                            activePoint.elevationMeters.roundToInt(),
                        ),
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
                        text = androidx.compose.ui.res.stringResource(
                            com.gogogo.appgo.R.string.elev_summary_line,
                            stats.gainMeters.roundToInt(),
                            stats.lossMeters.roundToInt(),
                            stats.reliefMeters.roundToInt(),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (profile.size < 2 || stats == null) {
            Text(
                text = androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.elev_empty),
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
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Left Y-axis ticks
            Column(
                modifier = Modifier
                    .height(chartHeight)
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text("${maxE.roundToInt()}m", style = MaterialTheme.typography.labelSmall, color = peakColor)
                Text("${((maxE + minE) / 2.0).roundToInt()}m", style = MaterialTheme.typography.labelSmall, color = chartColors.axisText)
                Text("${minE.roundToInt()}m", style = MaterialTheme.typography.labelSmall, color = valleyColor)
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chartHeight),
                    shape = ChartCornerShape,
                    color = chartColors.surface,
                    border = chartFrameBorder(chartColors),
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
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
                        val padX = 6.dp.toPx()
                        val usableW = (size.width - 2 * padX).coerceAtLeast(1f)
                        val topPad = 10.dp.toPx()
                        val botPad = 10.dp.toPx()
                        val usableH = (size.height - topPad - botPad).coerceAtLeast(1f)

                        drawChartGrid(
                            gridColor = chartColors.grid,
                            topPad = topPad,
                            usableHeight = usableH,
                            leftPad = padX,
                            usableWidth = usableW,
                            verticalFractions = listOf(0.5f),
                        )

                        fun pointXY(i: Int): Offset {
                            val p = profile[i]
                            val x = padX + ((p.distanceMeters / totalDist).coerceIn(0.0, 1.0) * usableW).toFloat()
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
                                colors = listOf(strokeColor.copy(alpha = 0.28f), strokeColor.copy(alpha = 0.03f)),
                                startY = topPad,
                                endY = topPad + usableH,
                            ),
                        )
                        drawPath(
                            path = linePath,
                            color = strokeColor,
                            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )

                        // Peak & valley dots + compact value badges when chart is tall enough
                        val peakXY = pointXY(peakIdx)
                        val valleyXY = pointXY(valleyIdx)
                        drawCircle(chartColors.dotHaloBg, radius = 4.2.dp.toPx(), center = peakXY)
                        drawCircle(peakColor, radius = 2.9.dp.toPx(), center = peakXY)
                        drawCircle(chartColors.dotHaloBg, radius = 4.2.dp.toPx(), center = valleyXY)
                        drawCircle(valleyColor, radius = 2.9.dp.toPx(), center = valleyXY)
                        if (chartHeight >= 68.dp && stats.reliefMeters >= 5.0 && scrubIndex == null) {
                            drawChartAnnotationBadge(
                                textMeasurer = textMeasurer,
                                text = "峰 ${maxE.roundToInt()}m",
                                anchor = peakXY,
                                textColor = peakColor,
                                backgroundColor = chartColors.badgeBg,
                                placeAbove = true,
                                verticalGapPx = 4.dp.toPx(),
                            )
                            drawChartAnnotationBadge(
                                textMeasurer = textMeasurer,
                                text = "谷 ${minE.roundToInt()}m",
                                anchor = valleyXY,
                                textColor = valleyColor,
                                backgroundColor = chartColors.badgeBg,
                                placeAbove = false,
                                verticalGapPx = 4.dp.toPx(),
                            )
                        }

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

                // Aligned X-axis distance endpoints & midpoint
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "0 km",
                        style = MaterialTheme.typography.labelSmall,
                        color = chartColors.axisText,
                    )
                    Text(
                        text = if (scrubIndex != null) "拖动查看" else formatDistShort(totalDist / 2.0),
                        style = MaterialTheme.typography.labelSmall,
                        color = chartColors.axisText.copy(alpha = 0.72f),
                    )
                    Text(
                        text = formatDistShort(totalDist),
                        style = MaterialTheme.typography.labelSmall,
                        color = chartColors.axisText,
                    )
                }
            }
        }
    }
}

private fun formatDistShort(meters: Double): String =
    if (meters >= 1000.0) "${"%.2f".format(meters / 1000.0)} km" else "${meters.roundToInt()} m"
