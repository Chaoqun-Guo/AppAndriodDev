package com.gogogo.appgo.ui.screens.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.replay.TrackSplitResult
import com.gogogo.appgo.domain.replay.TrackSplitter
import com.gogogo.appgo.data.GpxTrackDetail
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.common.ChartCornerShape
import com.gogogo.appgo.ui.common.chartFrameBorder
import com.gogogo.appgo.ui.common.drawChartGrid
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.common.formatDuration
import com.gogogo.appgo.ui.common.rememberAppChartColors
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlin.math.roundToInt

/**
 * Interactive offline dialog to split a GPX track into two new files at any chosen point
 * (original track is never modified or deleted).
 */
@Composable
fun TrackSplitDialog(
    detail: GpxTrackDetail,
    unitSystem: UnitSystem,
    onConfirm: (TrackSplitResult) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val sem = appSemanticColors()
    val chartColors = rememberAppChartColors()

    var fraction by remember(detail.fileName) { mutableFloatStateOf(0.5f) }
    val splitIndex = (fraction * (detail.points.lastIndex)).roundToInt()
        .coerceIn(1, (detail.points.lastIndex - 1).coerceAtLeast(1))
    val preview = remember(detail.points, detail.waypoints, splitIndex) {
        TrackSplitter.splitAt(detail.points, detail.waypoints, splitIndex)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.split_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.split_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )

                // Elevation profile colored blue (Part 1) vs green (Part 2)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    shape = ChartCornerShape,
                    color = chartColors.surface,
                    border = chartFrameBorder(chartColors),
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                    ) {
                        drawChartGrid(chartColors.grid, 0f, size.height)
                        val pts = detail.points
                        if (pts.size < 2) return@Canvas
                        val alts = pts.map { it.altitudeMeters ?: 0.0 }
                        val minAlt = alts.minOrNull() ?: 0.0
                        val maxAlt = alts.maxOrNull() ?: 1.0
                        val span = (maxAlt - minAlt).coerceAtLeast(10.0)
                        val w = size.width
                        val h = size.height
                        fun ptOffset(i: Int): Offset {
                            val x = (i.toFloat() / pts.lastIndex.toFloat()) * w
                            val y = h - ((alts[i] - minAlt) / span).toFloat().coerceIn(0f, 1f) * h
                            return Offset(x, y)
                        }
                        val firstPath = Path()
                        for (i in 0..splitIndex) {
                            val o = ptOffset(i)
                            if (i == 0) firstPath.moveTo(o.x, o.y) else firstPath.lineTo(o.x, o.y)
                        }
                        drawPath(
                            path = firstPath,
                            color = cs.primary,
                            style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                        val secondPath = Path()
                        for (i in splitIndex..pts.lastIndex) {
                            val o = ptOffset(i)
                            if (i == splitIndex) secondPath.moveTo(o.x, o.y) else secondPath.lineTo(o.x, o.y)
                        }
                        drawPath(
                            path = secondPath,
                            color = sem.safe,
                            style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                        val sx = (splitIndex.toFloat() / pts.lastIndex.toFloat()) * w
                        drawLine(
                            color = sem.warn,
                            start = Offset(sx, 0f),
                            end = Offset(sx, h),
                            strokeWidth = 3f,
                        )
                    }
                }

                Slider(
                    value = fraction,
                    onValueChange = { fraction = it.coerceIn(0.05f, 0.95f) },
                )

                if (preview != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HalfSummaryCard(
                            modifier = Modifier.weight(1f),
                            title = stringResource(R.string.split_part1),
                            dotColor = cs.primary,
                            distance = formatDistance(preview.first.distanceMeters, unitSystem),
                            gain = "+${formatAltitude(preview.first.elevationGainMeters, unitSystem)}",
                            duration = if (preview.first.durationSeconds > 0L) formatDuration(preview.first.durationSeconds) else "--",
                            count = preview.first.points.size,
                        )
                        HalfSummaryCard(
                            modifier = Modifier.weight(1f),
                            title = stringResource(R.string.split_part2),
                            dotColor = sem.safe,
                            distance = formatDistance(preview.second.distanceMeters, unitSystem),
                            gain = "+${formatAltitude(preview.second.elevationGainMeters, unitSystem)}",
                            duration = if (preview.second.durationSeconds > 0L) formatDuration(preview.second.durationSeconds) else "--",
                            count = preview.second.points.size,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = preview != null,
                onClick = { preview?.let(onConfirm) },
            ) {
                Text(stringResource(R.string.split_confirm_btn))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun HalfSummaryCard(
    modifier: Modifier,
    title: String,
    dotColor: androidx.compose.ui.graphics.Color,
    distance: String,
    gain: String,
    duration: String,
    count: Int,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
            Text(distance, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            Text("$gain · $duration", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.split_points_fmt, count), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
