package com.gogogo.appgo.ui.screens.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gogogo.appgo.R
import com.gogogo.appgo.data.GpsLogRepositoryProvider
import com.gogogo.appgo.data.GpxTrackDetail
import com.gogogo.appgo.domain.navigation.TrackCleanResult
import com.gogogo.appgo.domain.navigation.TrackCleaner
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.theme.AppRadii
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlinx.coroutines.launch

private data class TrackRepairCandidate(
    val detail: GpxTrackDetail,
    val result: TrackCleanResult,
    val beforeMinAlt: Double?,
    val beforeMaxAlt: Double?,
    val afterMinAlt: Double?,
    val afterMaxAlt: Double?,
)

/**
 * Batch scanner & one-tap atomic repair dialog for GPX altitude spikes, GPS jumps,
 * and duplicate points across multiple selected tracks.
 */
@Composable
fun BatchAltitudeRepairDialog(
    fileNames: List<String>,
    unitSystem: UnitSystem,
    onCompleted: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val cs = MaterialTheme.colorScheme
    val sem = appSemanticColors()
    val scope = rememberCoroutineScope()

    var scanning by remember(fileNames) { mutableStateOf(true) }
    var repairing by remember { mutableStateOf(false) }
    var candidates by remember(fileNames) { mutableStateOf<List<TrackRepairCandidate>>(emptyList()) }
    var checkedNames by remember(fileNames) { mutableStateOf<Set<String>>(emptySet()) }
    var doneSummary by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(fileNames) {
        scanning = true
        val repo = GpsLogRepositoryProvider.get(context)
        val scanned = fileNames.mapNotNull { name ->
            repo.readFileDetail(name).getOrNull()?.let { detail ->
                val res = TrackCleaner.clean(detail.points)
                val bAlts = detail.points.mapNotNull { it.altitudeMeters?.takeIf(Double::isFinite) }
                val aAlts = res.cleanedPoints.mapNotNull { it.altitudeMeters?.takeIf(Double::isFinite) }
                TrackRepairCandidate(
                    detail = detail,
                    result = res,
                    beforeMinAlt = bAlts.minOrNull(),
                    beforeMaxAlt = bAlts.maxOrNull(),
                    afterMinAlt = aAlts.minOrNull(),
                    afterMaxAlt = aAlts.maxOrNull(),
                )
            }
        }
        candidates = scanned
        checkedNames = scanned.filter { it.result.hasActionableFixes }.map { it.detail.fileName }.toSet()
        scanning = false
    }

    val actionableCount = candidates.count { it.result.hasActionableFixes }
    val selectedCandidates = candidates.filter { it.detail.fileName in checkedNames && it.result.hasActionableFixes }

    Dialog(
        onDismissRequest = { if (!repairing) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 24.dp),
            shape = RoundedCornerShape(AppRadii.XL),
            color = cs.surfaceContainerLowest,
            tonalElevation = 2.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.batch_repair_title, fileNames.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.batch_repair_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                }

                when {
                    scanning -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                                Text(
                                    stringResource(R.string.batch_repair_scanning),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    doneSummary != null -> {
                        val summaryText = doneSummary.orEmpty()
                        Surface(
                            shape = RoundedCornerShape(AppRadii.Control),
                            color = sem.safeBg,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = sem.safe,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                        Button(
                            onClick = {
                                onCompleted()
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.batch_repair_done_btn))
                        }
                    }
                    candidates.isEmpty() -> {
                        Text(
                            stringResource(R.string.batch_repair_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                        )
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.compare_close))
                        }
                    }
                    else -> {
                        if (actionableCount == 0) {
                            Surface(
                                shape = RoundedCornerShape(AppRadii.Control),
                                color = sem.safeBg,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.batch_repair_all_clean),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.safe,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            candidates.forEach { item ->
                                val res = item.result
                                val hasIssues = res.hasActionableFixes
                                val checked = item.detail.fileName in checkedNames
                                Surface(
                                    shape = RoundedCornerShape(AppRadii.Control),
                                    color = if (hasIssues) cs.surfaceContainer else cs.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(end = 10.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            enabled = hasIssues && !repairing,
                                            onCheckedChange = { next ->
                                                checkedNames = if (next) {
                                                    checkedNames + item.detail.fileName
                                                } else {
                                                    checkedNames - item.detail.fileName
                                                }
                                            },
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = item.detail.trackName.ifBlank { item.detail.fileName.removeSuffix(".gpx") },
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (hasIssues) {
                                                Text(
                                                    text = stringResource(
                                                        R.string.batch_repair_item_issues,
                                                        res.repairedAltitudeSpikes,
                                                        res.removedSpikes,
                                                        res.removedDuplicates,
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = sem.warn,
                                                )
                                                if (res.repairedAltitudeSpikes > 0 &&
                                                    item.beforeMinAlt != null && item.beforeMaxAlt != null &&
                                                    item.afterMinAlt != null && item.afterMaxAlt != null
                                                ) {
                                                    Text(
                                                        text = stringResource(
                                                            R.string.det_clean_alt_preview,
                                                            formatAltitude(item.beforeMinAlt, unitSystem),
                                                            formatAltitude(item.beforeMaxAlt, unitSystem),
                                                            formatAltitude(item.afterMinAlt, unitSystem),
                                                            formatAltitude(item.afterMaxAlt, unitSystem),
                                                        ),
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                        color = sem.safe,
                                                    )
                                                }
                                            } else {
                                                Text(
                                                    text = stringResource(R.string.batch_repair_item_clean),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = cs.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = cs.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                enabled = !repairing,
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(stringResource(R.string.action_cancel))
                            }
                            Button(
                                enabled = selectedCandidates.isNotEmpty() && !repairing,
                                onClick = {
                                    repairing = true
                                    scope.launch {
                                        val repo = GpsLogRepositoryProvider.get(context)
                                        var fixedTracks = 0
                                        var fixedAlt = 0
                                        var removedOther = 0
                                        selectedCandidates.forEach { item ->
                                            val ok = repo.rewriteCleanedTrack(
                                                fileName = item.detail.fileName,
                                                trackName = item.detail.trackName,
                                                points = item.result.cleanedPoints,
                                                waypoints = item.detail.waypoints,
                                            ).isSuccess
                                            if (ok) {
                                                fixedTracks++
                                                fixedAlt += item.result.repairedAltitudeSpikes
                                                removedOther += item.result.totalRemoved
                                            }
                                        }
                                        repairing = false
                                        doneSummary = resources.getString(
                                            R.string.batch_repair_summary,
                                            fixedTracks,
                                            fixedAlt,
                                            removedOther,
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1.5f),
                            ) {
                                Text(
                                    if (repairing) {
                                        stringResource(R.string.batch_repair_running)
                                    } else {
                                        stringResource(R.string.batch_repair_confirm_btn, selectedCandidates.size)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
