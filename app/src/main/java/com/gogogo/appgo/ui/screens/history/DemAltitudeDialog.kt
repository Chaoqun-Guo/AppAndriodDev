package com.gogogo.appgo.ui.screens.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.GpsLogRepositoryProvider
import com.gogogo.appgo.data.GpxTrackDetail
import com.gogogo.appgo.data.OfflineElevationCache
import com.gogogo.appgo.data.TerrariumElevationTileCache
import com.gogogo.appgo.domain.navigation.DemBackfillResult
import com.gogogo.appgo.domain.navigation.TrackDemCalibrator
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.theme.AppRadii
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlinx.coroutines.launch

/**
 * Offline-first Terrarium Z12 DEM ground-elevation calibration dialog for a single GPX track.
 * Queries local cached tiles and offline DEM grids first; optionally downloads missing tiles once.
 */
@Composable
fun DemAltitudeDialog(
    detail: GpxTrackDetail,
    unitSystem: UnitSystem,
    onApplied: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val sem = appSemanticColors()
    val scope = rememberCoroutineScope()

    var loading by remember(detail.fileName) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var preview by remember(detail.fileName) { mutableStateOf<DemBackfillResult?>(null) }
    var allowNetworkFetch by remember(detail.fileName) { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(detail.fileName, allowNetworkFetch) {
        loading = true
        errorMsg = null
        var offlineHits = 0
        var netHits = 0
        val elevations = ArrayList<Double?>(detail.points.size)
        detail.points.forEach { pt ->
            val localTile = TerrariumElevationTileCache.lookupElevation(
                context = context,
                latitude = pt.latitude,
                longitude = pt.longitude,
                allowNetwork = false,
            )
            if (localTile != null) {
                elevations.add(localTile.meters)
                offlineHits++
            } else {
                val localGrid = OfflineElevationCache.findCoveringElevation(context, pt.latitude, pt.longitude)
                if (localGrid != null) {
                    elevations.add(localGrid)
                    offlineHits++
                } else if (allowNetworkFetch) {
                    val fetched = TerrariumElevationTileCache.lookupElevation(
                        context = context,
                        latitude = pt.latitude,
                        longitude = pt.longitude,
                        allowNetwork = true,
                    )
                    if (fetched != null) {
                        elevations.add(fetched.meters)
                        netHits++
                    } else {
                        elevations.add(null)
                    }
                } else {
                    elevations.add(null)
                }
            }
        }
        preview = TrackDemCalibrator.applyElevations(
            points = detail.points,
            demElevations = elevations,
            offlineHitCount = offlineHits,
            networkHitCount = netHits,
        )
        loading = false
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(R.string.dem_cal_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.dem_cal_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                when {
                    loading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                            Text(stringResource(R.string.dem_cal_loading), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    preview != null -> {
                        val p = preview ?: return@Column
                        if (p.updatedCount == 0) {
                            Surface(
                                shape = RoundedCornerShape(AppRadii.Control),
                                color = sem.warnBg,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    stringResource(
                                        if (allowNetworkFetch) R.string.dem_cal_none_even_online else R.string.dem_cal_no_local_cache,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.warn,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                            if (!allowNetworkFetch) {
                                OutlinedButton(
                                    onClick = { allowNetworkFetch = true },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.dem_cal_fetch_online_btn))
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(AppRadii.Control),
                                color = sem.safeBg,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        stringResource(
                                            R.string.dem_cal_coverage,
                                            p.updatedCount,
                                            p.totalCount,
                                            p.offlineHitCount,
                                            p.networkHitCount,
                                        ),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.SemiBold,
                                        color = sem.safe,
                                    )
                                    if (p.beforeMinAlt != null && p.beforeMaxAlt != null &&
                                        p.afterMinAlt != null && p.afterMaxAlt != null
                                    ) {
                                        Text(
                                            stringResource(
                                                R.string.det_clean_alt_preview,
                                                formatAltitude(p.beforeMinAlt, unitSystem),
                                                formatAltitude(p.beforeMaxAlt, unitSystem),
                                                formatAltitude(p.afterMinAlt, unitSystem),
                                                formatAltitude(p.afterMaxAlt, unitSystem),
                                            ),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = sem.safe,
                                        )
                                    }
                                }
                            }
                            if (p.updatedCount < p.totalCount) {
                                Surface(
                                    shape = RoundedCornerShape(AppRadii.Control),
                                    color = sem.warnBg,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        stringResource(R.string.dem_cal_partial_warn),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = sem.warn,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }
                            if (p.updatedCount < p.totalCount && !allowNetworkFetch) {
                                OutlinedButton(
                                    onClick = { allowNetworkFetch = true },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.dem_cal_fetch_remaining_btn))
                                }
                            }
                        }
                    }
                }
                errorMsg?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            val p = preview
            Button(
                enabled = !loading && !saving && p != null && p.updatedCount > 0,
                onClick = {
                    val target = p ?: return@Button
                    saving = true
                    scope.launch {
                        val repo = GpsLogRepositoryProvider.get(context)
                        repo.rewriteCleanedTrack(
                            fileName = detail.fileName,
                            trackName = detail.trackName,
                            points = target.calibratedPoints,
                            waypoints = detail.waypoints,
                        ).onSuccess {
                            saving = false
                            onApplied()
                            onDismiss()
                        }.onFailure { err ->
                            saving = false
                            errorMsg = err.message ?: resources.getString(R.string.dem_cal_save_error)
                        }
                    }
                },
            ) {
                Text(stringResource(if (saving) R.string.batch_repair_running else R.string.dem_cal_apply_btn))
            }
        },
        dismissButton = {
            OutlinedButton(enabled = !saving, onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
