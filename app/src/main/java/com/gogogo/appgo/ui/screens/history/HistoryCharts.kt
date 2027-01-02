package com.gogogo.appgo.ui.screens.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.core.graphics.toColorInt
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.navigation.TrackColorGrader
import com.gogogo.appgo.domain.navigation.TrackColorMode
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.common.formatAltitude
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.data.ActivityPeriodBucket
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.ui.common.ChartCornerShape
import com.gogogo.appgo.ui.common.chartFrameBorder
import com.gogogo.appgo.ui.common.drawChartAnnotationBadge
import com.gogogo.appgo.ui.common.drawChartGrid
import com.gogogo.appgo.ui.common.rememberAppChartColors
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlin.math.cos
import kotlin.math.roundToInt

@Composable
internal fun ActivityTrendBarChart(
    buckets: List<ActivityPeriodBucket>,
    showDistance: Boolean,
    modifier: Modifier = Modifier,
) {
    val values = buckets.map { if (showDistance) it.distanceMeters / 1000.0 else it.elevationGainMeters }
    val maxVal = values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
    val barColor = MaterialTheme.colorScheme.primary
    val chartColors = rememberAppChartColors()

    Row(
        modifier = modifier
            .height(112.dp)
            .padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        buckets.forEachIndexed { idx, bucket ->
            val v = values[idx]
            val ratio = (v / maxVal).toFloat().coerceIn(0f, 1f)
            val valText = if (v <= 0.0) "0" else if (showDistance) "${"%.1f".format(v)}" else "${v.roundToInt()}"
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    valText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (v > 0.0) barColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .height(66.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = chartColors.surface,
                    border = chartFrameBorder(chartColors),
                ) {
                    Box(contentAlignment = Alignment.BottomCenter) {
                        if (ratio > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((66f * ratio).coerceAtLeast(4f).dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(barColor),
                            )
                        }
                    }
                }
                Text(
                    bucket.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun MetricItem(modifier: Modifier = Modifier, label: String, value: String) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun TrackColorModeBar(
    points: List<GpsTrackPoint>,
    selectedMode: TrackColorMode,
    onSelectMode: (TrackColorMode) -> Unit,
    unitSystem: UnitSystem = UnitSystem.METRIC,
    modifier: Modifier = Modifier,
) {
    val available = TrackColorGrader.availableModes(points)
    if (available.size <= 1) return
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            available.forEach { mode ->
                val labelRes = when (mode) {
                    TrackColorMode.SOLID -> R.string.track_color_solid
                    TrackColorMode.ELEVATION -> R.string.track_color_elev
                    TrackColorMode.SLOPE -> R.string.track_color_slope
                    TrackColorMode.PACE -> R.string.track_color_pace
                    TrackColorMode.HEART_RATE -> R.string.track_color_hr
                }
                val selected = mode == selectedMode
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        width = if (selected) 1.dp else 0.5.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onSelectMode(mode) },
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        maxLines = 1,
                    )
                }
            }
        }
        if (selectedMode != TrackColorMode.SOLID) {
            val paletteColors = TrackColorGrader.legendPalette(selectedMode).map { Color(it.toColorInt()) }
            val (leftLabel, rightLabel) = when (selectedMode) {
                TrackColorMode.ELEVATION -> {
                    val range = TrackColorGrader.elevationRange(points)
                    if (range != null) {
                        formatAltitude(range.first, unitSystem) to formatAltitude(range.second, unitSystem)
                    } else "" to ""
                }
                TrackColorMode.SLOPE -> stringResource(R.string.track_legend_slope_desc) to ""
                TrackColorMode.PACE -> stringResource(R.string.track_legend_pace_fast) to stringResource(R.string.track_legend_pace_slow)
                TrackColorMode.HEART_RATE -> stringResource(R.string.track_legend_hr_desc) to ""
                TrackColorMode.SOLID -> "" to ""
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Brush.horizontalGradient(paletteColors)),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(leftLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (rightLabel.isNotBlank()) {
                        Text(rightLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
internal fun GpxTrackCanvas(
    points: List<GpsTrackPoint>,
    trackColorMode: TrackColorMode = TrackColorMode.SOLID,
    segmentBreakIndices: Set<Int> = emptySet(),
    highlightPoint: GpsTrackPoint? = null,
    modifier: Modifier = Modifier,
) {
    val bgColor = MaterialTheme.colorScheme.surfaceContainer
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    if (points.size < 2) {
        Surface(modifier = modifier, color = bgColor) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    androidx.compose.ui.res.stringResource(
                        if (points.isEmpty()) com.gogogo.appgo.R.string.chart_track_empty
                        else com.gogogo.appgo.R.string.chart_track_single,
                    ),
                )
            }
        }
        return
    }

    val sem = appSemanticColors()
    Canvas(modifier = modifier) {
        drawRect(color = bgColor, size = size)
        val gridLines = 4
        for (i in 1 until gridLines) {
            val gx = size.width * i / gridLines
            val gy = size.height * i / gridLines
            drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
            drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
        }

        val pad = 28f
        val availW = (size.width - 2 * pad).coerceAtLeast(1f)
        val availH = (size.height - 2 * pad).coerceAtLeast(1f)

        val minLat = points.minOf { it.latitude }
        val maxLat = points.maxOf { it.latitude }
        val minLon = points.minOf { it.longitude }
        val maxLon = points.maxOf { it.longitude }
        val meanLatRad = Math.toRadians((minLat + maxLat) / 2.0)
        val cosLat = cos(meanLatRad).coerceAtLeast(0.1)

        val dataW = ((maxLon - minLon) * cosLat).coerceAtLeast(1e-6)
        val dataH = (maxLat - minLat).coerceAtLeast(1e-6)
        val scale = minOf(availW / dataW.toFloat(), availH / dataH.toFloat())
        val offsetX = pad + (availW - dataW.toFloat() * scale) / 2f
        val offsetY = pad + (availH - dataH.toFloat() * scale) / 2f

        fun toOffset(p: GpsTrackPoint): Offset {
            val x = offsetX + ((p.longitude - minLon) * cosLat).toFloat() * scale
            val y = offsetY + (maxLat - p.latitude).toFloat() * scale
            return Offset(x, y)
        }

        val coloredSegs = if (trackColorMode != TrackColorMode.SOLID) {
            TrackColorGrader.buildSegments(points, trackColorMode, segmentBreakIndices)
        } else emptyList()
        if (coloredSegs.isNotEmpty()) {
            coloredSegs.forEach { seg ->
                val p = Path()
                val s = toOffset(points[seg.startIndex])
                p.moveTo(s.x, s.y)
                for (k in seg.startIndex + 1..seg.endIndex) {
                    val o = toOffset(points[k])
                    p.lineTo(o.x, o.y)
                }
                drawPath(
                    path = p,
                    color = Color(seg.colorHex.toColorInt()),
                    style = Stroke(width = 6.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        } else {
            val path = Path()
            val first = toOffset(points.first())
            path.moveTo(first.x, first.y)
            for (i in 1 until points.size) {
                val o = toOffset(points[i])
                path.lineTo(o.x, o.y)
            }
            drawPath(
                path = path,
                color = sem.trackPrimary,
                style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        val first = toOffset(points.first())
        drawCircle(color = sem.safe, radius = 10f, center = first)
        drawCircle(color = sem.danger, radius = 10f, center = toOffset(points.last()))
        if (highlightPoint != null) {
            val hp = toOffset(highlightPoint)
            drawCircle(color = sem.highlightBorder, radius = 12f, center = hp)
            drawCircle(color = sem.highlightAccent, radius = 8f, center = hp)
        }
    }
}

@Composable
internal fun GpxElevationChart(
    points: List<GpsTrackPoint>,
    cursorFraction: Float? = null,
    chartHeight: Dp = 148.dp,
    onScrubFraction: ((Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val chartColors = rememberAppChartColors()
    val primaryColor = MaterialTheme.colorScheme.primary
    val sem = appSemanticColors()
    val hrColor = sem.danger
    val peakColor = sem.warn
    val valleyColor = sem.cool
    val textMeasurer = rememberTextMeasurer()

    val eleSeries = points.mapIndexedNotNull { idx, pt ->
        pt.altitudeMeters?.takeIf { e -> e.isFinite() }?.let { idx to it }
    }
    val hrSeries = points.mapIndexedNotNull { idx, pt ->
        pt.heartRateBpm?.takeIf { bpm -> bpm in 20..260 }?.let { idx to it }
    }
    if (eleSeries.size < 2 && hrSeries.size < 2) {
        Surface(
            modifier = modifier.height(chartHeight),
            color = chartColors.surface,
            border = chartFrameBorder(chartColors),
            shape = ChartCornerShape,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.chart_ele_hr_empty),
                    color = chartColors.axisText,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        return
    }

    val lastIndex = (points.size - 1).coerceAtLeast(1).toFloat()
    val minEle = eleSeries.minOfOrNull { it.second } ?: 0.0
    val maxEle = eleSeries.maxOfOrNull { it.second } ?: 1.0
    val eleRange = (maxEle - minEle).coerceAtLeast(1.0)
    val peakEle = eleSeries.maxByOrNull { it.second }
    val valleyEle = eleSeries.minByOrNull { it.second }
    val minHr = hrSeries.minOfOrNull { it.second } ?: 40
    val maxHr = hrSeries.maxOfOrNull { it.second } ?: 180
    val hrRange = (maxHr - minHr).coerceAtLeast(10).toFloat()

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (eleSeries.size >= 2) {
                Text(
                    androidx.compose.ui.res.stringResource(
                        com.gogogo.appgo.R.string.chart_ele_legend,
                        minEle.roundToInt(),
                        maxEle.roundToInt(),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = primaryColor,
                )
            }
            if (hrSeries.size >= 2) {
                Text(
                    androidx.compose.ui.res.stringResource(
                        com.gogogo.appgo.R.string.chart_hr_legend,
                        minHr,
                        maxHr,
                        hrSeries.map { it.second }.average().roundToInt(),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = hrColor,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (eleSeries.size >= 2) {
                Column(
                    modifier = Modifier
                        .width(40.dp)
                        .height(chartHeight)
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    Text("${maxEle.roundToInt()}m", style = MaterialTheme.typography.labelSmall, color = chartColors.axisText, maxLines = 1)
                    Text("${((maxEle + minEle) / 2.0).roundToInt()}m", style = MaterialTheme.typography.labelSmall, color = chartColors.axisText.copy(alpha = 0.72f), maxLines = 1)
                    Text("${minEle.roundToInt()}m", style = MaterialTheme.typography.labelSmall, color = chartColors.axisText, maxLines = 1)
                }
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
                            .then(
                                if (onScrubFraction != null && points.size >= 2) {
                                    Modifier
                                        .pointerInput(points.size) {
                                            detectTapGestures { offset ->
                                                val padX = 10.dp.toPx()
                                                val chartW = (size.width - 2 * padX).coerceAtLeast(1f)
                                                onScrubFraction(((offset.x - padX) / chartW).coerceIn(0f, 1f))
                                            }
                                        }
                                        .pointerInput(points.size) {
                                            detectHorizontalDragGestures { change, _ ->
                                                change.consume()
                                                val padX = 10.dp.toPx()
                                                val chartW = (size.width - 2 * padX).coerceAtLeast(1f)
                                                onScrubFraction(((change.position.x - padX) / chartW).coerceIn(0f, 1f))
                                            }
                                        }
                                } else Modifier
                            ),
                    ) {
                        val padX = 10.dp.toPx()
                        val padTop = 14.dp.toPx()
                        val padBot = 14.dp.toPx()
                        val chartW = (size.width - 2 * padX).coerceAtLeast(1f)
                        val chartH = (size.height - padTop - padBot).coerceAtLeast(1f)

                        drawChartGrid(
                            gridColor = chartColors.grid,
                            topPad = padTop,
                            usableHeight = chartH,
                            leftPad = padX,
                            usableWidth = chartW,
                            verticalFractions = listOf(0.5f),
                        )

                        if (eleSeries.size >= 2) {
                            val linePath = Path()
                            val fillPath = Path()
                            eleSeries.forEachIndexed { i, (ptIdx, ele) ->
                                val x = padX + (ptIdx.toFloat() / lastIndex) * chartW
                                val y = padTop + (1f - ((ele - minEle) / eleRange).toFloat()) * chartH
                                if (i == 0) {
                                    linePath.moveTo(x, y)
                                    fillPath.moveTo(x, padTop + chartH)
                                    fillPath.lineTo(x, y)
                                } else {
                                    linePath.lineTo(x, y)
                                    fillPath.lineTo(x, y)
                                }
                            }
                            val lastEleX = padX + (eleSeries.last().first.toFloat() / lastIndex) * chartW
                            fillPath.lineTo(lastEleX, padTop + chartH)
                            fillPath.close()

                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(primaryColor.copy(alpha = 0.24f), primaryColor.copy(alpha = 0.02f)),
                                    startY = padTop,
                                    endY = padTop + chartH,
                                ),
                            )
                            drawPath(
                                path = linePath,
                                color = primaryColor,
                                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )

                            if (maxEle - minEle >= 1.0 && peakEle != null && valleyEle != null) {
                                val peakPt = Offset(
                                    padX + (peakEle.first.toFloat() / lastIndex) * chartW,
                                    padTop + (1f - ((peakEle.second - minEle) / eleRange).toFloat()) * chartH,
                                )
                                val valleyPt = Offset(
                                    padX + (valleyEle.first.toFloat() / lastIndex) * chartW,
                                    padTop + (1f - ((valleyEle.second - minEle) / eleRange).toFloat()) * chartH,
                                )
                                drawCircle(chartColors.dotHaloBg, radius = 4.dp.toPx(), center = peakPt)
                                drawCircle(peakColor, radius = 2.8.dp.toPx(), center = peakPt)
                                drawChartAnnotationBadge(
                                    textMeasurer = textMeasurer,
                                    text = "${peakEle.second.roundToInt()}m",
                                    anchor = peakPt,
                                    textColor = peakColor,
                                    backgroundColor = chartColors.badgeBg,
                                    placeAbove = true,
                                    verticalGapPx = 4.dp.toPx(),
                                )
                                drawCircle(chartColors.dotHaloBg, radius = 4.dp.toPx(), center = valleyPt)
                                drawCircle(valleyColor, radius = 2.8.dp.toPx(), center = valleyPt)
                                drawChartAnnotationBadge(
                                    textMeasurer = textMeasurer,
                                    text = "${valleyEle.second.roundToInt()}m",
                                    anchor = valleyPt,
                                    textColor = valleyColor,
                                    backgroundColor = chartColors.badgeBg,
                                    placeAbove = false,
                                    verticalGapPx = 4.dp.toPx(),
                                )
                            }
                        }

                        if (hrSeries.size >= 2) {
                            val hrPath = Path()
                            hrSeries.forEachIndexed { i, (ptIdx, bpm) ->
                                val x = padX + (ptIdx.toFloat() / lastIndex) * chartW
                                val y = padTop + (1f - ((bpm - minHr).toFloat() / hrRange)) * chartH
                                if (i == 0) hrPath.moveTo(x, y) else hrPath.lineTo(x, y)
                            }
                            drawPath(
                                path = hrPath,
                                color = hrColor.copy(alpha = 0.90f),
                                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }

                        if (cursorFraction != null) {
                            val frac = cursorFraction.coerceIn(0f, 1f)
                            val cx = padX + frac * chartW
                            val targetIdx = (frac * lastIndex).roundToInt().coerceIn(0, points.lastIndex)
                            drawLine(
                                color = sem.highlightAccent,
                                start = Offset(cx, padTop),
                                end = Offset(cx, padTop + chartH),
                                strokeWidth = 1.6.dp.toPx(),
                            )
                            points[targetIdx].altitudeMeters?.takeIf { it.isFinite() }?.let { ele ->
                                if (eleSeries.size >= 2) {
                                    val cy = padTop + (1f - ((ele - minEle) / eleRange).toFloat()) * chartH
                                    drawCircle(color = sem.highlightBorder, radius = 4.5.dp.toPx(), center = Offset(cx, cy))
                                    drawCircle(color = sem.highlightAccent, radius = 3.dp.toPx(), center = Offset(cx, cy))
                                }
                            }
                            points[targetIdx].heartRateBpm?.takeIf { it in 20..260 }?.let { bpm ->
                                if (hrSeries.size >= 2) {
                                    val hy = padTop + (1f - ((bpm - minHr).toFloat() / hrRange)) * chartH
                                    drawCircle(color = Color.White, radius = 4.dp.toPx(), center = Offset(cx, hy))
                                    drawCircle(color = hrColor, radius = 2.6.dp.toPx(), center = Offset(cx, hy))
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("起点", style = MaterialTheme.typography.labelSmall, color = chartColors.axisText)
                    Text("50%", style = MaterialTheme.typography.labelSmall, color = chartColors.axisText.copy(alpha = 0.72f))
                    Text("终点", style = MaterialTheme.typography.labelSmall, color = chartColors.axisText)
                }
            }

            if (hrSeries.size >= 2) {
                Column(
                    modifier = Modifier
                        .width(34.dp)
                        .height(chartHeight)
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.Start,
                ) {
                    Text("$maxHr", style = MaterialTheme.typography.labelSmall, color = hrColor, maxLines = 1)
                    Text("bpm", style = MaterialTheme.typography.labelSmall, color = hrColor.copy(alpha = 0.72f), maxLines = 1)
                    Text("$minHr", style = MaterialTheme.typography.labelSmall, color = hrColor, maxLines = 1)
                }
            }
        }
    }
}
