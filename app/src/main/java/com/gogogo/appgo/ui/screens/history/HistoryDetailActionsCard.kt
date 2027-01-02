package com.gogogo.appgo.ui.screens.history

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.GpsLogRepositoryProvider
import com.gogogo.appgo.data.GpxTrackDetail
import com.gogogo.appgo.domain.navigation.TrackCleanResult
import com.gogogo.appgo.ui.theme.AppRadii
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
internal fun HistoryDetailActionsSection(
    detail: GpxTrackDetail,
    cleanPreview: TrackCleanResult,
    offlineMapStatus: String,
    scope: CoroutineScope,
    onOpenCorridorPicker: () -> Unit,
    onOpenConfirmClean: () -> Unit,
    onOpenDemDialog: () -> Unit,
    onUseAsReference: () -> Unit,
    onUseAsReverseReference: (() -> Unit)?,
    onNavigateToStart: (() -> Unit)?,
    onResume: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onExportKml: () -> Unit,
    onExportCsv: () -> Unit,
    onOpenTrim: () -> Unit,
    onOpenSplit: () -> Unit,
    onSharePoster: () -> Unit,
    onOpenReport: () -> Unit,
    onTrackMutated: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current

    if (detail.points.isNotEmpty()) {
        OutlinedButton(
            onClick = onOpenCorridorPicker,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.history_corridor_offline_btn))
        }
        if (cleanPreview.hasActionableFixes) {
            OutlinedButton(
                onClick = onOpenConfirmClean,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(
                        R.string.det_clean_banner_v2,
                        cleanPreview.removedSpikes,
                        cleanPreview.removedDuplicates,
                        cleanPreview.repairedAltitudeSpikes,
                    ),
                    color = appSemanticColors().warn,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        OutlinedButton(
            onClick = onOpenDemDialog,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.dem_cal_open_btn), style = MaterialTheme.typography.labelMedium)
        }
        if (offlineMapStatus.isNotBlank()) {
            Text(
                offlineMapStatus,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            onClick = onUseAsReference,
            modifier = Modifier
                .weight(if (onUseAsReverseReference != null) 1.35f else 1f)
                .height(48.dp),
            shape = RoundedCornerShape(AppRadii.MD),
        ) {
            Text(stringResource(R.string.history_set_nav_ref), fontWeight = FontWeight.Bold, maxLines = 1)
        }
        if (onUseAsReverseReference != null) {
            OutlinedButton(
                onClick = onUseAsReverseReference,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(AppRadii.MD),
            ) {
                Text(stringResource(R.string.history_set_nav_reverse), fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }

    if (onNavigateToStart != null && detail.points.isNotEmpty()) {
        val startPt = detail.points.first()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(
                onClick = onNavigateToStart,
                modifier = Modifier
                    .weight(1.35f)
                    .height(42.dp),
                shape = RoundedCornerShape(AppRadii.MD),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(stringResource(R.string.history_nav_to_start), fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    val coordText = String.format(Locale.US, "%.6f, %.6f", startPt.latitude, startPt.longitude)
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("trailhead", coordText))
                    Toast.makeText(
                        context,
                        resources.getString(R.string.history_copied_start_coord, coordText),
                        Toast.LENGTH_SHORT,
                    ).show()
                },
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp),
                shape = RoundedCornerShape(AppRadii.MD),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(stringResource(R.string.history_copy_start_coord), maxLines = 1)
            }
        }
    }

    val compact = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OutlinedButton(onClick = onResume, modifier = Modifier.weight(1f), contentPadding = compact) {
            Text(stringResource(R.string.action_resume), maxLines = 1)
        }
        OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f), contentPadding = compact) {
            Text(stringResource(R.string.action_share), maxLines = 1)
        }
        OutlinedButton(onClick = onExport, modifier = Modifier.weight(1f), contentPadding = compact) {
            Text("GPX", maxLines = 1)
        }
        OutlinedButton(onClick = onExportKml, modifier = Modifier.weight(1f), contentPadding = compact) {
            Text("KML", maxLines = 1)
        }
        OutlinedButton(onClick = onExportCsv, modifier = Modifier.weight(1f), contentPadding = compact) {
            Text("CSV", maxLines = 1)
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OutlinedButton(
            onClick = onOpenTrim,
            enabled = detail.points.size >= 4,
            modifier = Modifier.weight(1f),
            contentPadding = compact,
        ) {
            Text(stringResource(R.string.history_trim_btn), maxLines = 1)
        }
        OutlinedButton(
            onClick = onOpenSplit,
            enabled = detail.points.size >= 4,
            modifier = Modifier.weight(1f),
            contentPadding = compact,
        ) {
            Text(stringResource(R.string.split_btn), maxLines = 1)
        }
        OutlinedButton(
            onClick = {
                scope.launch {
                    val base = detail.fileName.removeSuffix(".gpx")
                    val outName = "${base}_${resources.getString(R.string.det_reverse_suffix)}"
                    val res = GpsLogRepositoryProvider.get(context)
                        .saveTrackAsNewFile(
                            desiredName = outName,
                            trackName = "${detail.trackName.ifBlank { base }} (${resources.getString(R.string.det_reverse_suffix)})",
                            points = detail.points.reversed(),
                            waypoints = detail.waypoints.reversed(),
                        )
                    res.onSuccess { saved ->
                        Toast.makeText(
                            context,
                            resources.getString(R.string.det_reverse_saved, saved),
                            Toast.LENGTH_SHORT,
                        ).show()
                        onTrackMutated()
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Reverse failed", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            enabled = detail.points.size >= 2,
            modifier = Modifier.weight(1f),
            contentPadding = compact,
        ) {
            Text(stringResource(R.string.det_reverse_btn), maxLines = 1)
        }
        OutlinedButton(
            onClick = onSharePoster,
            enabled = detail.points.size >= 2,
            modifier = Modifier.weight(1f),
            contentPadding = compact,
        ) {
            Text(stringResource(R.string.history_poster_btn), maxLines = 1)
        }
        OutlinedButton(
            onClick = onOpenReport,
            enabled = detail.points.isNotEmpty(),
            modifier = Modifier.weight(1f),
            contentPadding = compact,
        ) {
            Text(stringResource(R.string.report_open_btn), maxLines = 1)
        }
    }
}
