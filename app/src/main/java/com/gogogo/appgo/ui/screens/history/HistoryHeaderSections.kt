package com.gogogo.appgo.ui.screens.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.model.GpsLogFileItem
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.common.formatDuration
import com.gogogo.appgo.ui.theme.AppDimensions

@Composable
internal fun HistoryOverviewCard(
    visibleFiles: List<GpsLogFileItem>,
    unitSystem: UnitSystem,
    onOpenCleanEmptyDialog: () -> Unit,
) {
    val totalDist = visibleFiles.sumOf { it.totalDistanceMeters }
    val totalGain = visibleFiles.sumOf { it.totalElevationGainMeters }
    val totalDur = visibleFiles.sumOf { it.durationSeconds }
    val emptyTracks = remember(visibleFiles) {
        visibleFiles.filter { it.totalDistanceMeters <= 1.0 && it.durationSeconds == 0L }
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = AppDimensions.TonalCard),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OverviewMetric(Modifier.weight(1f), stringResource(R.string.history_stat_count), stringResource(R.string.history_stat_count_val, visibleFiles.size))
                OverviewMetric(Modifier.weight(1f), stringResource(R.string.history_stat_dist), formatDistance(totalDist, unitSystem))
                OverviewMetric(Modifier.weight(1f), stringResource(R.string.history_stat_gain), formatAltitude(totalGain, unitSystem))
                OverviewMetric(Modifier.weight(1f), stringResource(R.string.history_stat_dur), if (totalDur > 0L) formatDuration(totalDur) else "--")
            }
            if (emptyTracks.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenCleanEmptyDialog)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.history_empty_tracks_hint, emptyTracks.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.history_clean_empty_action),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewMetric(modifier: Modifier, label: String, value: String) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
internal fun HistoryImportDrawer(
    expanded: Boolean,
    onToggle: () -> Unit,
    convertGcj02ToWgs84: Boolean,
    onToggleGcj02: (Boolean) -> Unit,
    showPathImport: Boolean,
    onTogglePathImport: () -> Unit,
    importPath: String,
    onImportPathChange: (String) -> Unit,
    onPickFile: () -> Unit,
    onImportByPath: () -> Unit,
) {
    CollapsibleSectionCard(
        title = stringResource(R.string.history_import_title),
        subtitle = stringResource(R.string.history_import_subtitle),
        expanded = expanded,
        onToggle = onToggle,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.history_import_gcj02_title), style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(R.string.history_import_gcj02_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = convertGcj02ToWgs84, onCheckedChange = onToggleGcj02)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(onClick = onPickFile, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.history_import_pick_file))
            }
            OutlinedButton(onClick = onTogglePathImport) {
                Text(stringResource(if (showPathImport) R.string.history_import_hide_path else R.string.history_import_show_path))
            }
        }
        if (showPathImport) {
            OutlinedTextField(
                value = importPath,
                onValueChange = onImportPathChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.hist_local_path)) },
                placeholder = { Text("/sdcard/Download/route.gpx") },
            )
            OutlinedButton(onClick = onImportByPath, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.history_import_by_path))
            }
        }
    }
}
