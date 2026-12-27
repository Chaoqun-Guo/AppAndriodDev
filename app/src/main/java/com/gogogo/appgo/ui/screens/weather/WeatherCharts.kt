package com.gogogo.appgo.ui.screens.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.model.WeatherHourlyPoint
import com.gogogo.appgo.ui.common.ChartCornerShape
import com.gogogo.appgo.ui.common.chartFrameBorder
import com.gogogo.appgo.ui.common.drawChartAnnotationBadge
import com.gogogo.appgo.ui.common.drawChartGrid
import com.gogogo.appgo.ui.common.rememberAppChartColors
import com.gogogo.appgo.ui.theme.appSemanticColors

@Composable
internal fun HourlyTempCurveChart(
    hourly: List<WeatherHourlyPoint>,
    unitSystem: com.gogogo.appgo.model.UnitSystem = com.gogogo.appgo.model.UnitSystem.METRIC,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 116.dp,
) {
    val chartColors = rememberAppChartColors()
    val sem = appSemanticColors()
    val tempColor = MaterialTheme.colorScheme.primary
    val rainColor = sem.cool
    val peakColor = sem.warn
    val troughColor = sem.cool
    val textMeasurer = rememberTextMeasurer()

    val validPoints = remember(hourly) {
        hourly.mapIndexedNotNull { i, h -> h.temperatureC?.let { i to it } }
    }
    if (validPoints.size < 2) return

    val minT = validPoints.minOf { it.second }
    val maxT = validPoints.maxOf { it.second }
    val midT = (minT + maxT) / 2f
    val range = (maxT - minT).coerceAtLeast(1f)
    val peakEntry = validPoints.maxBy { it.second }
    val troughEntry = validPoints.minBy { it.second }
    val hasRain = hourly.any { (it.precipProbabilityPercent ?: 0) > 0 }
    val maxRain = hourly.maxOfOrNull { it.precipProbabilityPercent ?: 0 } ?: 0
    val crossesZero = minT < 0f && maxT > 0f
    val allBelowZero = maxT <= 0f

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Legend + extrema header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tempLegend = if (unitSystem == com.gogogo.appgo.model.UnitSystem.IMPERIAL) "● Temp (°F)" else stringResource(R.string.wx_legend_temp)
                Text(tempLegend, style = MaterialTheme.typography.labelSmall, color = tempColor)
                if (hasRain) {
                    Text(
                        stringResource(R.string.wx_legend_precip, maxRain),
                        style = MaterialTheme.typography.labelSmall,
                        color = rainColor,
                    )
                } else if (allBelowZero) {
                    Text(
                        stringResource(R.string.wx_legend_subzero),
                        style = MaterialTheme.typography.labelSmall,
                        color = rainColor,
                    )
                }
            }
            Text(
                stringResource(
                    R.string.wx_legend_high_low,
                    "%.1f".format(if (unitSystem == com.gogogo.appgo.model.UnitSystem.IMPERIAL) maxT * 9f / 5f + 32f else maxT),
                    "%.1f".format(if (unitSystem == com.gogogo.appgo.model.UnitSystem.IMPERIAL) minT * 9f / 5f + 32f else minT),
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Y-axis + Chart well + aligned X-axis timestamps
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier
                    .width(34.dp)
                    .height(chartHeight)
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                val fmtAxis = { c: Float ->
                    com.gogogo.appgo.ui.common.formatTemperature(c, unitSystem, decimals = 0)
                        .removeSuffix("C").removeSuffix("F")
                }
                Text(fmtAxis(maxT), style = MaterialTheme.typography.labelSmall, color = chartColors.axisText, maxLines = 1)
                Text(fmtAxis(midT), style = MaterialTheme.typography.labelSmall, color = chartColors.axisText.copy(alpha = 0.72f), maxLines = 1)
                Text(fmtAxis(minT), style = MaterialTheme.typography.labelSmall, color = chartColors.axisText, maxLines = 1)
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chartHeight),
                    shape = ChartCornerShape,
                    color = chartColors.surface,
                    border = chartFrameBorder(chartColors),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val padX = 12.dp.toPx()
                        val padTop = 14.dp.toPx()
                        val padBot = 14.dp.toPx()
                        val chartW = (size.width - 2 * padX).coerceAtLeast(1f)
                        val chartH = (size.height - padTop - padBot).coerceAtLeast(1f)
                        val n = (hourly.size - 1).coerceAtLeast(1).toFloat()

                        drawChartGrid(
                            gridColor = chartColors.grid,
                            topPad = padTop,
                            usableHeight = chartH,
                            leftPad = padX,
                            usableWidth = chartW,
                            verticalFractions = listOf(0.25f, 0.5f, 0.75f),
                        )

                        // Precipitation probability bars
                        val barW = (chartW / hourly.size.coerceAtLeast(1)) * 0.55f
                        hourly.forEachIndexed { i, h ->
                            val prob = (h.precipProbabilityPercent ?: 0).coerceIn(0, 100) / 100f
                            if (prob > 0f) {
                                val x = padX + (i / n) * chartW - barW / 2f
                                val bh = prob * chartH * 0.48f
                                drawRect(
                                    color = rainColor.copy(alpha = 0.24f),
                                    topLeft = Offset(x, padTop + chartH - bh),
                                    size = Size(barW, bh),
                                )
                            }
                        }

                        // Optional 0°C freezing reference line (dashed line drawn behind the curve)
                        val zeroY = if (crossesZero) padTop + (1f - (0f - minT) / range) * chartH else 0f
                        if (crossesZero) {
                            drawLine(
                                color = rainColor.copy(alpha = 0.65f),
                                start = Offset(padX, zeroY),
                                end = Offset(padX + chartW, zeroY),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f),
                            )
                        }

                        fun pointOffset(idx: Int, temp: Float): Offset = Offset(
                            x = padX + (idx / n) * chartW,
                            y = padTop + (1f - (temp - minT) / range) * chartH,
                        )

                        val line = Path()
                        val fill = Path()
                        validPoints.forEachIndexed { k, (idx, t) ->
                            val pt = pointOffset(idx, t)
                            if (k == 0) {
                                line.moveTo(pt.x, pt.y)
                                fill.moveTo(pt.x, padTop + chartH)
                                fill.lineTo(pt.x, pt.y)
                            } else {
                                line.lineTo(pt.x, pt.y)
                                fill.lineTo(pt.x, pt.y)
                            }
                        }
                        val lastPt = pointOffset(validPoints.last().first, validPoints.last().second)
                        fill.lineTo(lastPt.x, padTop + chartH)
                        fill.close()

                        drawPath(
                            path = fill,
                            brush = Brush.verticalGradient(
                                colors = listOf(tempColor.copy(alpha = 0.22f), tempColor.copy(alpha = 0.02f)),
                                startY = padTop,
                                endY = padTop + chartH,
                            ),
                        )
                        drawPath(
                            path = line,
                            color = tempColor,
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )

                        // Current ("现在") marker dot
                        val nowPt = pointOffset(validPoints.first().first, validPoints.first().second)
                        drawCircle(color = tempColor.copy(alpha = 0.25f), radius = 6.dp.toPx(), center = nowPt)
                        drawCircle(color = chartColors.dotHaloBg, radius = 4.dp.toPx(), center = nowPt)
                        drawCircle(color = tempColor, radius = 2.8.dp.toPx(), center = nowPt)

                        // Peak & trough marker dots + temperature value badges
                        val peakPt = pointOffset(peakEntry.first, peakEntry.second)
                        val troughPt = pointOffset(troughEntry.first, troughEntry.second)
                        drawCircle(color = chartColors.dotHaloBg, radius = 4.5.dp.toPx(), center = peakPt)
                        drawCircle(color = peakColor, radius = 3.dp.toPx(), center = peakPt)
                        drawChartAnnotationBadge(
                            textMeasurer = textMeasurer,
                            text = com.gogogo.appgo.ui.common.formatTemperature(peakEntry.second, unitSystem).removeSuffix("C").removeSuffix("F"),
                            anchor = peakPt,
                            textColor = peakColor,
                            backgroundColor = chartColors.badgeBg,
                            placeAbove = true,
                            verticalGapPx = 5.dp.toPx(),
                        )

                        drawCircle(color = chartColors.dotHaloBg, radius = 4.5.dp.toPx(), center = troughPt)
                        drawCircle(color = troughColor, radius = 3.dp.toPx(), center = troughPt)
                        drawChartAnnotationBadge(
                            textMeasurer = textMeasurer,
                            text = com.gogogo.appgo.ui.common.formatTemperature(troughEntry.second, unitSystem).removeSuffix("C").removeSuffix("F"),
                            anchor = troughPt,
                            textColor = troughColor,
                            backgroundColor = chartColors.badgeBg,
                            placeAbove = false,
                            verticalGapPx = 5.dp.toPx(),
                        )

                        // Draw 0°C badge on top at the point furthest from the curve so it never overlaps
                        if (crossesZero) {
                            val clearestEntry = validPoints.maxBy { kotlin.math.abs(it.second) }
                            val badgeX = (padX + (clearestEntry.first / n) * chartW)
                                .coerceIn(padX + 22.dp.toPx(), padX + chartW - 22.dp.toPx())
                            val placeAbove = if (clearestEntry.second > 0f) false else (zeroY - padTop) >= 22.dp.toPx()
                            drawChartAnnotationBadge(
                                textMeasurer = textMeasurer,
                                text = if (unitSystem == com.gogogo.appgo.model.UnitSystem.IMPERIAL) "32°F" else "0°C",
                                anchor = Offset(badgeX, zeroY),
                                textColor = rainColor,
                                backgroundColor = chartColors.badgeBg,
                                placeAbove = placeAbove,
                                verticalGapPx = 3.dp.toPx(),
                            )
                        }
                    }
                }

                // Clean X-axis time anchors strictly aligned under the plot area
                if (hourly.size >= 4) {
                    val midIdx = hourly.size / 2
                    val q1Idx = hourly.size / 4
                    val q3Idx = (hourly.size * 3) / 4
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(stringResource(R.string.panel_now), style = MaterialTheme.typography.labelSmall, color = tempColor, fontWeight = FontWeight.Medium)
                        Text(hourly[q1Idx].timeText, style = MaterialTheme.typography.labelSmall, color = chartColors.axisText)
                        Text(hourly[midIdx].timeText, style = MaterialTheme.typography.labelSmall, color = chartColors.axisText)
                        Text(hourly[q3Idx].timeText, style = MaterialTheme.typography.labelSmall, color = chartColors.axisText)
                        Text(hourly.last().timeText, style = MaterialTheme.typography.labelSmall, color = chartColors.axisText)
                    }
                }
            }
        }
    }
}

