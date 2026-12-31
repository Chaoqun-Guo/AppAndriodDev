package com.gogogo.appgo.ui.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.gogogo.appgo.data.BRouterSegmentManager
import com.gogogo.appgo.domain.navigation.BRouterSegmentTile
import com.gogogo.appgo.domain.navigation.BRouterSegmentTileHelper
import com.gogogo.appgo.domain.navigation.TargetGuidanceCalculator
import com.gogogo.appgo.domain.weather.OpenMeteoGeocodingClient
import com.gogogo.appgo.ui.theme.appSemanticColors
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Phase 2 UI inside OfflineMapSection for managing local BRouter 5°×5° `.rd5` routing graph tiles.
 */
@Composable
fun OfflineRoutingSegmentsCard(
    currentLatitude: Double?,
    currentLongitude: Double?,
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val scope = rememberCoroutineScope()
    val sem = appSemanticColors()
    var downloaded by remember { mutableStateOf(BRouterSegmentManager.listDownloaded(context)) }
    var activeFile by remember { mutableStateOf<String?>(null) }
    var dlBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(-1L) }
    var statusText by remember { mutableStateOf("") }
    var statusIsError by remember { mutableStateOf(false) }
    var remoteQuery by remember { mutableStateOf("") }
    var remoteSearching by remember { mutableStateOf(false) }
    var remoteTile by remember { mutableStateOf<Pair<String, BRouterSegmentTile>?>(null) }
    val cancelFlag = remember { AtomicBoolean(false) }

    val currentTile = remember(currentLatitude, currentLongitude) {
        if (currentLatitude != null && currentLongitude != null) {
            BRouterSegmentTileHelper.tileForCoordinate(currentLatitude, currentLongitude)
        } else null
    }
    val currentDownloaded = currentTile != null && downloaded.any { it.fileName == currentTile.fileName }
    val totalUsed = downloaded.sumOf { it.sizeBytes }

    fun refreshList() {
        downloaded = BRouterSegmentManager.listDownloaded(context)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.om_rd5_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(
                        R.string.om_rd5_summary,
                        downloaded.size,
                        BRouterSegmentManager.formatSizeMb(totalUsed),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = stringResource(R.string.om_rd5_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            currentTile?.let { tile ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.om_rd5_current_tile, tile.fileName),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(
                                if (currentDownloaded) R.string.om_status_done else R.string.om_rd5_not_downloaded
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (currentDownloaded) sem.safe else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    when {
                        activeFile == tile.fileName -> {
                            CompactOutlinedButton(onClick = { cancelFlag.set(true) }) {
                                Text(stringResource(R.string.action_cancel), color = sem.danger, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        currentDownloaded -> {
                            CompactOutlinedButton(onClick = {
                                BRouterSegmentManager.delete(context, tile.fileName)
                                refreshList()
                                statusText = resources.getString(R.string.om_rd5_deleted, tile.fileName)
                                statusIsError = false
                            }) {
                                Text(stringResource(R.string.action_delete), color = sem.danger, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        else -> {
                            CompactActionButton(
                                enabled = activeFile == null,
                                onClick = {
                                    cancelFlag.set(false)
                                    activeFile = tile.fileName
                                    dlBytes = 0L
                                    totalBytes = -1L
                                    statusText = resources.getString(R.string.om_rd5_downloading, tile.fileName)
                                    statusIsError = false
                                    scope.launch {
                                        val res = BRouterSegmentManager.downloadTile(
                                            context = context,
                                            tile = tile,
                                            cancelled = cancelFlag,
                                            onProgress = { d, t ->
                                                dlBytes = d
                                                totalBytes = t
                                            },
                                        )
                                        activeFile = null
                                        refreshList()
                                        res.onSuccess { seg ->
                                            statusText = resources.getString(
                                                R.string.om_rd5_dl_ok,
                                                seg.fileName,
                                                BRouterSegmentManager.formatSizeMb(seg.sizeBytes),
                                            )
                                            statusIsError = false
                                        }.onFailure { err ->
                                            statusText = err.message ?: "Download failed"
                                            statusIsError = true
                                        }
                                    }
                                },
                            ) {
                                Text(stringResource(R.string.om_rd5_download), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            if (activeFile != null) {
                val frac = if (totalBytes > 0L) (dlBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
                if (frac != null) {
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier.fillMaxWidth(),
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                    Text(
                        text = "${(frac * 100).toInt()}% · ${BRouterSegmentManager.formatSizeMb(dlBytes)} / ${BRouterSegmentManager.formatSizeMb(totalBytes)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = BRouterSegmentManager.formatSizeMb(dlBytes),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (statusText.isNotBlank()) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (statusIsError) sem.danger else sem.safe,
                )
            }

            // Pre-download a remote region's `.rd5` tile by city name or coordinates before departing
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            val runRemoteLookup: () -> Unit = {
                val raw = remoteQuery.trim()
                if (raw.isNotEmpty() && !remoteSearching) {
                    val parsed = TargetGuidanceCalculator.parseCoordinateOrGeoUri(raw)
                    if (parsed != null) {
                        val tile = BRouterSegmentTileHelper.tileForCoordinate(parsed.latitude, parsed.longitude)
                        remoteTile = parsed.name.ifBlank { raw } to tile
                    } else {
                        remoteSearching = true
                        scope.launch {
                            val res = OpenMeteoGeocodingClient.search(raw, limit = 1)
                            remoteSearching = false
                            val hit = res.getOrNull()?.firstOrNull()
                            if (hit != null) {
                                val tile = BRouterSegmentTileHelper.tileForCoordinate(hit.latitude, hit.longitude)
                                remoteTile = hit.name to tile
                            } else {
                                statusText = resources.getString(R.string.nav_dest_not_found)
                                statusIsError = true
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = remoteQuery,
                    onValueChange = { remoteQuery = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { runRemoteLookup() }),
                    placeholder = {
                        Text(
                            stringResource(R.string.om_rd5_remote_hint),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                )
                CompactActionButton(
                    enabled = remoteQuery.isNotBlank() && !remoteSearching,
                    onClick = runRemoteLookup,
                ) {
                    Text(stringResource(if (remoteSearching) R.string.nav_search_busy else R.string.nav_search_btn), style = MaterialTheme.typography.labelLarge)
                }
            }
            remoteTile?.let { (placeName, tile) ->
                val hasRemote = downloaded.any { it.fileName == tile.fileName }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "$placeName → ${tile.fileName}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    if (hasRemote) {
                        Text(
                            stringResource(R.string.om_status_done),
                            style = MaterialTheme.typography.labelSmall,
                            color = sem.safe,
                        )
                    } else {
                        CompactActionButton(
                            enabled = activeFile == null,
                            onClick = {
                                cancelFlag.set(false)
                                activeFile = tile.fileName
                                dlBytes = 0L
                                totalBytes = -1L
                                statusText = resources.getString(R.string.om_rd5_downloading, tile.fileName)
                                statusIsError = false
                                scope.launch {
                                    val res = BRouterSegmentManager.downloadTile(
                                        context = context,
                                        tile = tile,
                                        cancelled = cancelFlag,
                                        onProgress = { d, t ->
                                            dlBytes = d
                                            totalBytes = t
                                        },
                                    )
                                    activeFile = null
                                    refreshList()
                                    res.onSuccess { seg ->
                                        statusText = resources.getString(
                                            R.string.om_rd5_dl_ok,
                                            seg.fileName,
                                            BRouterSegmentManager.formatSizeMb(seg.sizeBytes),
                                        )
                                        statusIsError = false
                                    }.onFailure { err ->
                                        statusText = err.message ?: "Download failed"
                                        statusIsError = true
                                    }
                                }
                            },
                        ) {
                            Text(stringResource(R.string.om_rd5_download), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            val others = downloaded.filter { it.fileName != currentTile?.fileName }
            if (others.isNotEmpty()) {
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                others.forEach { seg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${seg.fileName} · ${BRouterSegmentManager.formatSizeMb(seg.sizeBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        CompactOutlinedButton(onClick = {
                            BRouterSegmentManager.delete(context, seg.fileName)
                            refreshList()
                        }) {
                            Text(stringResource(R.string.action_delete), color = sem.danger, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}
