package com.gogogo.appgo.ui.screens.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.OfflineBasemapOption
import com.gogogo.appgo.data.OfflineBounds
import com.gogogo.appgo.data.OfflineDownloadRequest
import com.gogogo.appgo.data.OfflineMapEstimator
import com.gogogo.appgo.data.OfflineMapIntegrityVerifier
import com.gogogo.appgo.data.OfflineMapManager
import com.gogogo.appgo.data.OfflineMapRegionItem
import com.gogogo.appgo.data.OfflineRegionIntegrityReport
import com.gogogo.appgo.domain.weather.OpenMeteoGeocodingClient
import com.gogogo.appgo.domain.weather.WeatherLocationResult
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.OfflineMapPickerDialog
import com.gogogo.appgo.ui.common.OfflineRegionPreviewDialog
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlinx.coroutines.launch

@Composable
internal fun OfflineMapSection(
    uiState: AppUiState,
    expanded: Boolean,
    onToggleExpanded: (Boolean) -> Unit,
    onRefreshOfflineRegions: () -> Unit,
    onDownloadOfflineRegion: (OfflineDownloadRequest) -> Unit,
    onPauseOfflineDownload: () -> Unit,
    onPauseOfflineRegion: (Long) -> Unit,
    onResumeOfflineRegion: (Long) -> Unit,
    onRenameOfflineRegion: (Long, String) -> Unit,
    onDeleteOfflineRegion: (Long) -> Unit,
) {
    val sem = appSemanticColors()
    val scope = rememberCoroutineScope()
    val totalOfflineBytes = uiState.offlineRegions.sumOf { it.sizeBytes }

    // Progressive disclosure: both the download form and each region's actions default to collapsed
    var newDownloadExpanded by rememberSaveable { mutableStateOf(false) }
    var expandedRegionIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    var placeSearchQuery by remember { mutableStateOf("") }
    var placeSearchResults by remember { mutableStateOf<List<WeatherLocationResult>>(emptyList()) }
    var placeSearching by remember { mutableStateOf(false) }
    var placeSearchError by remember { mutableStateOf("") }
    var pickedPlaceLabel by remember { mutableStateOf("") }

    var offlineNameInput by remember { mutableStateOf("") }
    var offlineRadiusInput by rememberSaveable { mutableStateOf("5") }
    var offlineBasemap by rememberSaveable { mutableStateOf(OfflineBasemapOption.OPENTOPO_HIKING) }
    var offlineMinZoom by rememberSaveable { mutableIntStateOf(10) }
    var offlineMaxZoom by rememberSaveable { mutableIntStateOf(15) }
    var prefetchTerrariumDem by rememberSaveable { mutableStateOf(true) }
    var offlineLatInput by rememberSaveable { mutableStateOf("") }
    var offlineLonInput by rememberSaveable { mutableStateOf("") }
    var offlineCustomBounds by remember { mutableStateOf<OfflineBounds?>(null) }
    var offlineParamsExpanded by rememberSaveable { mutableStateOf(false) }
    var mapPickerVisible by remember { mutableStateOf(false) }
    var previewingRegion by remember { mutableStateOf<OfflineMapRegionItem?>(null) }
    var renamingRegion by remember { mutableStateOf<OfflineMapRegionItem?>(null) }
    var renameRegionInput by remember { mutableStateOf("") }

    LaunchedEffect(uiState.currentLatitude, uiState.currentLongitude) {
        if (offlineLatInput.isBlank() && uiState.currentLatitude != null && uiState.currentLongitude != null) {
            offlineLatInput = "%.5f".format(uiState.currentLatitude)
            offlineLonInput = "%.5f".format(uiState.currentLongitude)
        }
    }

    val ctx = androidx.compose.ui.platform.LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    fun runPlaceSearch() {
        val clean = placeSearchQuery.trim()
        if (clean.length < 2) {
            placeSearchError = res.getString(R.string.om_err_short_query)
            placeSearchResults = emptyList()
            return
        }
        scope.launch {
            placeSearching = true
            placeSearchError = ""
            OpenMeteoGeocodingClient.search(clean)
                .onSuccess { list ->
                    placeSearching = false
                    placeSearchResults = list
                    placeSearchError = if (list.isEmpty()) res.getString(R.string.om_err_not_found) else ""
                }
                .onFailure { err ->
                    placeSearching = false
                    placeSearchError = res.getString(R.string.om_err_search_fail, err.message ?: res.getString(R.string.om_err_check_net))
                }
        }
    }

    val rd5Tiles = remember(expanded) {
        com.gogogo.appgo.data.BRouterSegmentManager.listDownloaded(ctx)
    }
    val rd5SummarySuffix = if (rd5Tiles.isNotEmpty()) {
        " · " + stringResource(
            R.string.om_rd5_inline_suffix,
            rd5Tiles.size,
            com.gogogo.appgo.data.BRouterSegmentManager.formatSizeMb(rd5Tiles.sumOf { it.sizeBytes }),
        )
    } else ""

    SettingsDrawerRow(
            icon = ProfileIconKind.MAP,
            iconTint = MaterialTheme.colorScheme.primary,
            title = stringResource(R.string.profile_offline_title),
            subtitle = if (uiState.offlineRegions.isEmpty()) {
                stringResource(R.string.om_empty_hint) + rd5SummarySuffix
            } else {
                stringResource(R.string.profile_offline_summary, uiState.offlineRegions.size, formatBytes(totalOfflineBytes)) + rd5SummarySuffix
            },
            badgeText = if (uiState.offlineMapDownloading) "${uiState.offlineMapProgressPercent}%" else null,
            badgeFg = sem.cool,
            badgeBg = sem.coolBg,
            expanded = expanded,
            onToggle = {
                val next = !expanded
                onToggleExpanded(next)
                if (next) onRefreshOfflineRegions()
            },
        ) {
            // Compact action toolbar (form stays collapsed until requested!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompactActionButton(
                    onClick = { newDownloadExpanded = !newDownloadExpanded },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        stringResource(if (newDownloadExpanded) R.string.om_new_collapse else R.string.om_new_expand),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                if (uiState.offlineActiveDownloads.isNotEmpty()) {
                    CompactOutlinedButton(onClick = onPauseOfflineDownload) {
                        Text(
                            stringResource(R.string.profile_offline_pause_all),
                            color = sem.warn,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                } else {
                    CompactOutlinedButton(onClick = onRefreshOfflineRegions) {
                        Text(
                            stringResource(R.string.action_refresh),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            if (uiState.offlineMapStatus.isNotBlank()) {
                Text(
                    uiState.offlineMapStatus,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (uiState.offlineMapStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }

            // Collapsible "New Offline Map Download" Form (default collapsed!)
            AnimatedVisibility(
                visible = newDownloadExpanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                val parsedRadius = offlineRadiusInput.toIntOrNull()?.coerceIn(1, 50) ?: 5
                val parsedLat = offlineLatInput.toDoubleOrNull() ?: uiState.currentLatitude
                val parsedLon = offlineLonInput.toDoubleOrNull() ?: uiState.currentLongitude
                val customBoundsSnapshot = offlineCustomBounds
                val estimate = if (customBoundsSnapshot != null) {
                    OfflineMapEstimator.estimateBounds(customBoundsSnapshot, offlineMinZoom, offlineMaxZoom, offlineBasemap)
                } else if (parsedLat != null && parsedLon != null) {
                    OfflineMapEstimator.estimate(parsedLat, parsedLon, parsedRadius, offlineMinZoom, offlineMaxZoom, offlineBasemap)
                } else null
                val limitViolation = if (estimate != null) {
                    OfflineMapEstimator.validateDownloadLimit(offlineBasemap, estimate)
                } else com.gogogo.appgo.data.OfflineLimitViolation.NONE

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Place / Mountain name search
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = placeSearchQuery,
                                onValueChange = {
                                    placeSearchQuery = it
                                    placeSearchError = ""
                                },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { runPlaceSearch() }),
                                label = { Text(stringResource(R.string.profile_offline_search_label)) },
                                placeholder = { Text(stringResource(R.string.om_search_ph)) },
                            )
                            CompactActionButton(
                                onClick = { runPlaceSearch() },
                                enabled = !placeSearching,
                            ) {
                                Text(
                                    if (placeSearching) "…" else stringResource(R.string.profile_offline_search_action),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                        if (placeSearchError.isNotBlank()) {
                            Text(placeSearchError, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                        if (placeSearchResults.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                placeSearchResults.take(5).forEach { loc ->
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                offlineNameInput = loc.name
                                                offlineLatInput = "%.5f".format(loc.latitude)
                                                offlineLonInput = "%.5f".format(loc.longitude)
                                                offlineCustomBounds = null
                                                pickedPlaceLabel = listOfNotNull(
                                                    loc.name,
                                                    loc.displaySubtitle.takeIf { it.isNotBlank() },
                                                    loc.elevationMeters?.let { res.getString(R.string.wx_elev_badge, it.toInt()) },
                                                ).joinToString(" · ")
                                                placeSearchResults = emptyList()
                                            },
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(loc.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                                Text(
                                                    listOfNotNull(
                                                        loc.displaySubtitle.takeIf { it.isNotBlank() },
                                                        loc.elevationMeters?.let { stringResource(R.string.wx_elev_badge, it.toInt()) },
                                                    ).joinToString(" · "),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Text(stringResource(R.string.om_pick_btn), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                        if (pickedPlaceLabel.isNotBlank()) {
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                Text(
                                    stringResource(R.string.om_picked_prefix, pickedPlaceLabel),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        OutlinedTextField(
                            value = offlineNameInput,
                            onValueChange = { offlineNameInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text(stringResource(R.string.profile_offline_name_label)) },
                            placeholder = { Text(stringResource(R.string.om_name_ph)) },
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompactOutlinedButton(
                                onClick = { mapPickerVisible = true },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(stringResource(R.string.om_map_pick_btn), style = MaterialTheme.typography.labelLarge)
                            }
                            if (offlineCustomBounds != null) {
                                CompactOutlinedButton(onClick = { offlineCustomBounds = null }) {
                                    Text(stringResource(R.string.om_clear_btn), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }

                        offlineCustomBounds?.let { cb ->
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                Text(
                                    stringResource(R.string.om_custom_rect, "%.4f".format(cb.centerLat), "%.4f".format(cb.centerLon), cb.approxRadiusKm()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OfflineBasemapOption.entries.forEach { option ->
                                AssistChip(
                                    onClick = {
                                        offlineBasemap = option
                                        if (offlineMaxZoom > option.maxSupportedZoom) offlineMaxZoom = option.maxSupportedZoom
                                        if (offlineMinZoom > offlineMaxZoom) offlineMinZoom = offlineMaxZoom
                                    },
                                    label = { Text(option.label) },
                                    border = if (offlineBasemap == option) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    else AssistChipDefaults.assistChipBorder(enabled = true),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.om_radius_lbl), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            listOf(3, 5, 10, 20, 30).forEach { r ->
                                AssistChip(
                                    onClick = {
                                        offlineRadiusInput = r.toString()
                                        offlineCustomBounds = null
                                    },
                                    label = { Text("${r}km") },
                                    border = if (offlineCustomBounds == null && parsedRadius == r) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    else AssistChipDefaults.assistChipBorder(enabled = true),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.om_quality_lbl), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            listOf(
                                Triple(stringResource(R.string.om_q_eco), 9, 13),
                                Triple(stringResource(R.string.om_q_bal), 10, 15),
                                Triple(stringResource(R.string.om_q_hd), 12, 16.coerceAtMost(offlineBasemap.maxSupportedZoom)),
                                Triple(stringResource(R.string.om_q_uhd), 13, 17.coerceAtMost(offlineBasemap.maxSupportedZoom)),
                            ).forEach { (label, zMin, zMax) ->
                                val active = offlineMinZoom == zMin && offlineMaxZoom == zMax
                                AssistChip(
                                    onClick = {
                                        offlineMinZoom = zMin
                                        offlineMaxZoom = zMax
                                    },
                                    label = { Text("$label Z$zMin-$zMax") },
                                    border = if (active) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    else AssistChipDefaults.assistChipBorder(enabled = true),
                                )
                            }
                        }

                        // Terrarium Z12 DEM prefetch toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.om_dem_title), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text(
                                    stringResource(R.string.om_dem_desc),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = prefetchTerrariumDem, onCheckedChange = { prefetchTerrariumDem = it })
                        }

                        CompactOutlinedButton(
                            onClick = { offlineParamsExpanded = !offlineParamsExpanded },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                stringResource(if (offlineParamsExpanded) R.string.om_adv_collapse else R.string.om_adv_expand),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }

                        AnimatedVisibility(visible = offlineParamsExpanded) {
                            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = offlineLatInput,
                                            onValueChange = { offlineLatInput = it },
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            label = { Text(stringResource(R.string.profile_offline_lat_label)) },
                                        )
                                        OutlinedTextField(
                                            value = offlineLonInput,
                                            onValueChange = { offlineLonInput = it },
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            label = { Text(stringResource(R.string.profile_offline_lon_label)) },
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = offlineRadiusInput,
                                            onValueChange = { offlineRadiusInput = it },
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            label = { Text(stringResource(R.string.profile_offline_radius_label)) },
                                        )
                                        CompactOutlinedButton(
                                            onClick = {
                                                offlineLatInput = uiState.currentLatitude?.let { "%.5f".format(it) } ?: ""
                                                offlineLonInput = uiState.currentLongitude?.let { "%.5f".format(it) } ?: ""
                                            },
                                        ) { Text(stringResource(R.string.om_use_current), style = MaterialTheme.typography.labelMedium) }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(stringResource(R.string.om_min_zoom, offlineMinZoom), style = MaterialTheme.typography.bodySmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            CompactOutlinedButton(onClick = { offlineMinZoom = (offlineMinZoom - 1).coerceAtLeast(6) }) { Text("−") }
                                            CompactOutlinedButton(onClick = { offlineMinZoom = (offlineMinZoom + 1).coerceAtMost(offlineMaxZoom) }) { Text("+") }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(stringResource(R.string.om_max_zoom, offlineMaxZoom, offlineBasemap.maxSupportedZoom), style = MaterialTheme.typography.bodySmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            CompactOutlinedButton(onClick = { offlineMaxZoom = (offlineMaxZoom - 1).coerceAtLeast(offlineMinZoom) }) { Text("−") }
                                            CompactOutlinedButton(onClick = { offlineMaxZoom = (offlineMaxZoom + 1).coerceAtMost(offlineBasemap.maxSupportedZoom) }) { Text("+") }
                                        }
                                    }
                                }
                            }
                        }

                        if (offlineBasemap == OfflineBasemapOption.OPENTOPO_HILLSHADE) {
                            Text(
                                stringResource(R.string.om_hillshade_z15_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else if (offlineBasemap == OfflineBasemapOption.OPENFREEMAP_VECTOR) {
                            Text(
                                stringResource(R.string.om_openfreemap_policy_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (estimate != null) {
                            val layerSuffix = if (estimate.sourceCount > 1) {
                                stringResource(R.string.om_est_sources, estimate.sourceCount)
                            } else ""
                            Text(
                                stringResource(R.string.om_est_tiles, estimate.tileCount, "%.1f".format(estimate.estimatedMb)) +
                                    layerSuffix +
                                    when {
                                        estimate.tileCount > 6000 -> stringResource(R.string.om_est_very_large)
                                        estimate.tileCount > 2500 -> stringResource(R.string.om_est_large)
                                        else -> ""
                                    },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (estimate.tileCount > 2500) sem.warn else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            when (limitViolation) {
                                com.gogogo.appgo.data.OfflineLimitViolation.OPENFREEMAP_TILE_LIMIT -> Text(
                                    stringResource(
                                        R.string.om_openfreemap_tile_limit,
                                        OfflineMapEstimator.OPENFREEMAP_MAX_OFFLINE_TILES.toInt(),
                                        estimate.tileCount.toInt(),
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                com.gogogo.appgo.data.OfflineLimitViolation.OPENFREEMAP_SIZE_LIMIT -> Text(
                                    stringResource(
                                        R.string.om_openfreemap_size_limit,
                                        OfflineMapEstimator.OPENFREEMAP_MAX_OFFLINE_MB.toInt(),
                                        estimate.estimatedMb,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                com.gogogo.appgo.data.OfflineLimitViolation.NONE -> Unit
                            }
                        }

                        CompactActionButton(
                            onClick = {
                                val targetLat = offlineCustomBounds?.centerLat ?: parsedLat
                                val targetLon = offlineCustomBounds?.centerLon ?: parsedLon
                                if (targetLat != null && targetLon != null) {
                                    onDownloadOfflineRegion(
                                        OfflineDownloadRequest(
                                            name = offlineNameInput,
                                            centerLat = targetLat,
                                            centerLon = targetLon,
                                            radiusKm = offlineCustomBounds?.approxRadiusKm() ?: parsedRadius,
                                            minZoom = offlineMinZoom,
                                            maxZoom = offlineMaxZoom,
                                            basemap = offlineBasemap,
                                            customBounds = offlineCustomBounds,
                                            prefetchTerrariumDem = prefetchTerrariumDem,
                                        )
                                    )
                                    offlineNameInput = ""
                                    newDownloadExpanded = false
                                }
                            },
                            enabled = (offlineCustomBounds != null || (parsedLat != null && parsedLon != null)) &&
                                limitViolation == com.gogogo.appgo.data.OfflineLimitViolation.NONE &&
                                uiState.offlineActiveDownloads.size < OfflineMapManager.MAX_CONCURRENT_DOWNLOADS,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            val activeN = uiState.offlineActiveDownloads.size
                            Text(
                                if (activeN > 0) stringResource(R.string.om_start_concurrent, activeN, OfflineMapManager.MAX_CONCURRENT_DOWNLOADS)
                                else stringResource(R.string.om_start_btn),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            // Downloaded Offline Region Cards (each card collapsed by default!)
            if (uiState.offlineRegions.isNotEmpty()) {
                val verifyCtx = androidx.compose.ui.platform.LocalContext.current
                val verifyScope = rememberCoroutineScope()
                var verifyingAll by remember { mutableStateOf(false) }
                var integrityReports by remember { mutableStateOf<Map<Long, OfflineRegionIntegrityReport>>(emptyMap()) }

                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val badCount = integrityReports.values.count { !it.isHealthy }
                    val summaryText = when {
                        verifyingAll -> stringResource(R.string.om_verifying)
                        integrityReports.isEmpty() -> stringResource(R.string.om_verify_all)
                        badCount == 0 -> stringResource(R.string.om_verify_summary_ok, integrityReports.size)
                        else -> stringResource(R.string.om_verify_summary_bad, badCount, integrityReports.size)
                    }
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            verifyingAll -> sem.cool
                            integrityReports.isEmpty() -> MaterialTheme.colorScheme.onSurfaceVariant
                            badCount == 0 -> sem.safe
                            else -> sem.danger
                        },
                        modifier = Modifier.weight(1f),
                    )
                    CompactOutlinedButton(
                        enabled = !verifyingAll,
                        onClick = {
                            verifyingAll = true
                            verifyScope.launch {
                                integrityReports = OfflineMapIntegrityVerifier.verifyRegions(verifyCtx, uiState.offlineRegions)
                                verifyingAll = false
                            }
                        },
                    ) {
                        Text(
                            text = if (verifyingAll) stringResource(R.string.om_verifying)
                            else stringResource(R.string.om_verify_all),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.offlineRegions.forEach { region ->
                        val isCardExpanded = expandedRegionIds.contains(region.id)
                        val activeTask = uiState.offlineActiveDownloads[region.id]
                        val eleSummary = uiState.offlineRegionElevations[region.id]
                        val report = integrityReports[region.id]
                        val statusText = when {
                            activeTask != null -> "${activeTask.percent}%"
                            report != null && report.isHealthy -> stringResource(R.string.om_verify_ok_badge)
                            report != null && !report.isHealthy -> stringResource(
                                R.string.om_verify_bad_badge,
                                report.missingTiles,
                                report.corruptTiles + report.emptyTiles,
                            )
                            region.isComplete && region.completedResources >= region.requiredResources && region.sizeBytes > 0L ->
                                stringResource(R.string.om_status_done)
                            else -> stringResource(R.string.om_status_incomplete)
                        }
                        val statusFg = when {
                            activeTask != null -> sem.cool
                            report != null && report.isHealthy -> sem.safe
                            report != null && !report.isHealthy -> sem.danger
                            region.isComplete && region.completedResources >= region.requiredResources && region.sizeBytes > 0L -> sem.safe
                            else -> sem.warn
                        }
                        val statusBg = when {
                            activeTask != null -> sem.coolBg
                            report != null && report.isHealthy -> sem.safeBg
                            report != null && !report.isHealthy -> sem.dangerBg
                            region.isComplete && region.completedResources >= region.requiredResources && region.sizeBytes > 0L -> sem.safeBg
                            else -> sem.warnBg
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp)),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                // Compact header row — tap to toggle actions
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            expandedRegionIds = if (isCardExpanded) expandedRegionIds - region.id
                                            else expandedRegionIds + region.id
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(region.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                            if (eleSummary != null) {
                                                Text(
                                                    "${eleSummary.minMeters}~${eleSummary.maxMeters}m",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = sem.safe,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                            }
                                        }
                                        Text(
                                            "${region.styleLabel} · Z${region.minZoom}~Z${region.maxZoom} · ${formatBytes(region.sizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Surface(shape = RoundedCornerShape(6.dp), color = statusBg) {
                                        Text(
                                            statusText,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = statusFg,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                    Text(
                                        if (isCardExpanded) "▾" else "›",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                // Live thin progress bar visible even when collapsed
                                if (activeTask != null) {
                                    LinearProgressIndicator(
                                        progress = { (activeTask.percent / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 2.dp),
                                    )
                                }

                                // Collapsible Actions Row (default collapsed!)
                                AnimatedVisibility(
                                    visible = isCardExpanded,
                                    enter = expandVertically(),
                                    exit = shrinkVertically(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            buildString {
                                                append(stringResource(R.string.om_area_approx, "%.0f".format(region.bounds.approxAreaKm2())))
                                                if (eleSummary != null) {
                                                    append(stringResource(R.string.om_ele_relief, eleSummary.reliefMeters, eleSummary.centerMeters?.toString() ?: "--"))
                                                }
                                                if (activeTask != null) {
                                                    append(stringResource(R.string.om_dl_progress, activeTask.completed, activeTask.required))
                                                } else if (report != null && report.isHealthy) {
                                                    append(stringResource(R.string.om_verify_detail_ok, report.storedTiles, report.expectedTiles))
                                                } else if (report != null && !report.isHealthy) {
                                                    append(
                                                        stringResource(
                                                            R.string.om_verify_detail_bad,
                                                            report.missingTiles,
                                                            report.emptyTiles,
                                                            report.corruptTiles,
                                                        )
                                                    )
                                                } else if (!region.isComplete || (report != null && !report.isHealthy)) {
                                                    append(stringResource(R.string.om_res_incomplete, region.completedResources, region.requiredResources))
                                                } else {
                                                    append(stringResource(R.string.om_wx_linked))
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            val isRegionActive = uiState.offlineActiveDownloads.containsKey(region.id)
                                            if (isRegionActive) {
                                                CompactOutlinedButton(
                                                    modifier = Modifier.weight(1f),
                                                    onClick = { onPauseOfflineRegion(region.id) },
                                                ) {
                                                    Text(
                                                        stringResource(R.string.profile_offline_pause),
                                                        color = sem.warn,
                                                        style = MaterialTheme.typography.labelLarge,
                                                    )
                                                }
                                            } else if (!region.isComplete || (report != null && !report.isHealthy)) {
                                                CompactActionButton(
                                                    modifier = Modifier.weight(1f),
                                                    enabled = uiState.offlineActiveDownloads.size < OfflineMapManager.MAX_CONCURRENT_DOWNLOADS,
                                                    onClick = { onResumeOfflineRegion(region.id) },
                                                ) {
                                                    Text(
                                                        stringResource(R.string.profile_offline_resume),
                                                        style = MaterialTheme.typography.labelLarge,
                                                    )
                                                }
                                            }
                                            CompactOutlinedButton(
                                                modifier = Modifier.weight(1f),
                                                onClick = { previewingRegion = region },
                                            ) {
                                                Text(stringResource(R.string.action_preview), style = MaterialTheme.typography.labelLarge)
                                            }
                                            CompactOutlinedButton(
                                                modifier = Modifier.weight(1f),
                                                onClick = {
                                                    renameRegionInput = region.name
                                                    renamingRegion = region
                                                },
                                            ) {
                                                Text(stringResource(R.string.action_rename), style = MaterialTheme.typography.labelLarge)
                                            }
                                            CompactOutlinedButton(
                                                modifier = Modifier.weight(1f),
                                                onClick = { onDeleteOfflineRegion(region.id) },
                                            ) {
                                                Text(
                                                    stringResource(R.string.action_delete),
                                                    color = sem.danger,
                                                    style = MaterialTheme.typography.labelLarge,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            OfflineRoutingSegmentsCard(
                currentLatitude = uiState.currentLatitude,
                currentLongitude = uiState.currentLongitude,
            )
            BRouterServerConfigCard()
        }

    renamingRegion?.let { region ->
        AlertDialog(
            onDismissRequest = { renamingRegion = null },
            title = { Text(stringResource(R.string.om_rename_title)) },
            text = {
                OutlinedTextField(
                    value = renameRegionInput,
                    onValueChange = { renameRegionInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.profile_offline_rename_label)) },
                )
            },
            confirmButton = {
                CompactActionButton(
                    enabled = renameRegionInput.isNotBlank(),
                    onClick = {
                        val nextName = renameRegionInput.trim()
                        renamingRegion = null
                        onRenameOfflineRegion(region.id, nextName)
                    },
                ) { Text(stringResource(R.string.action_confirm), style = MaterialTheme.typography.labelLarge) }
            },
            dismissButton = {
                CompactOutlinedButton(onClick = { renamingRegion = null }) {
                    Text(stringResource(R.string.action_cancel), style = MaterialTheme.typography.labelLarge)
                }
            },
        )
    }

    if (mapPickerVisible) {
        val initLat = offlineLatInput.toDoubleOrNull() ?: uiState.currentLatitude ?: 39.9042
        val initLon = offlineLonInput.toDoubleOrNull() ?: uiState.currentLongitude ?: 116.4074
        val initRadius = offlineRadiusInput.toIntOrNull()?.coerceIn(1, 50) ?: 5
        OfflineMapPickerDialog(
            initialCenterLat = initLat,
            initialCenterLon = initLon,
            initialRadiusKm = initRadius,
            initialBounds = offlineCustomBounds,
            basemap = offlineBasemap,
            minZoom = offlineMinZoom,
            maxZoom = offlineMaxZoom,
            onDismiss = { mapPickerVisible = false },
            onConfirm = { bounds, isCustomBox, chosenBasemap ->
                offlineBasemap = chosenBasemap
                if (offlineMaxZoom > chosenBasemap.maxSupportedZoom) offlineMaxZoom = chosenBasemap.maxSupportedZoom
                if (offlineMinZoom > offlineMaxZoom) offlineMinZoom = offlineMaxZoom
                offlineLatInput = "%.5f".format(bounds.centerLat)
                offlineLonInput = "%.5f".format(bounds.centerLon)
                offlineRadiusInput = bounds.approxRadiusKm().toString()
                offlineCustomBounds = if (isCustomBox) bounds else null
                mapPickerVisible = false
            },
        )
    }

    previewingRegion?.let { region ->
        OfflineRegionPreviewDialog(
            region = region,
            sizeText = formatBytes(region.sizeBytes),
            onDismiss = { previewingRegion = null },
        )
    }
}
