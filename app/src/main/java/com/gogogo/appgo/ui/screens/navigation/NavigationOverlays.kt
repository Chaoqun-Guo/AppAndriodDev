package com.gogogo.appgo.ui.screens.navigation

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.BRouterSegmentManager
import com.gogogo.appgo.data.FavoritePlace
import com.gogogo.appgo.data.FavoritePlaceCategory
import com.gogogo.appgo.data.FavoritePlacesStore
import com.gogogo.appgo.data.GpxAnalytics
import com.gogogo.appgo.data.LocalBRouterEngine
import com.gogogo.appgo.data.OfflineBasemapOption
import com.gogogo.appgo.data.OfflineMapEstimator
import com.gogogo.appgo.data.OfflineMapManager
import com.gogogo.appgo.data.RouteCandidate
import com.gogogo.appgo.domain.navigation.BRouterSegmentTileHelper
import com.gogogo.appgo.domain.navigation.RouteProgressCalculator
import com.gogogo.appgo.model.WeatherHourlyPoint
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/**
 * Compact next-6-hours outdoor weather strip reused from cached Open-Meteo hourly forecasts.
 */
@Composable
fun Weather6hTripStrip(hourly: List<WeatherHourlyPoint>) {
    val slice = remember(hourly) { hourly.take(6) }
    if (slice.isEmpty()) return
    val sem = appSemanticColors()
    val maxRainProb = slice.mapNotNull { it.precipProbabilityPercent }.maxOrNull() ?: 0
    val temps = slice.mapNotNull { it.temperatureC }
    val tempRange = if (temps.isNotEmpty()) {
        "${temps.min().roundToInt()}°~${temps.max().roundToInt()}°"
    } else "--"
    val maxWind = slice.mapNotNull { it.windSpeedMs }.maxOrNull()
    val rainy = maxRainProb >= 40
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = if (rainy) sem.warnBg else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(
                    R.string.nav_wx_6h_summary,
                    tempRange,
                    maxRainProb,
                    maxWind?.let { stringResource(R.string.nav_wx_6h_wind, it) }.orEmpty(),
                ),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = if (rainy) sem.warn else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (rainy) {
                Text(
                    text = stringResource(R.string.nav_wx_6h_rain_warn),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = sem.warn,
                )
            }
        }
    }
}

/**
 * Candidate route selector shown inside the navigation bottom sheet BEFORE launching full-screen HUD.
 */
@Composable
fun CandidateRoutePickerCard(
    candidates: List<RouteCandidate>,
    selectedIdx: Int,
    unitSystem: com.gogogo.appgo.model.UnitSystem,
    detourRatio: Double? = null,
    showRoadCompare: Boolean = false,
    onAdjustPin: (() -> Unit)? = null,
    onCompareRoadRoute: (() -> Unit)? = null,
    onSelect: (Int) -> Unit,
    onCancel: () -> Unit,
    onConfirmStart: () -> Unit,
) {
    val sem = appSemanticColors()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.nav_cand_title, candidates.size),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            candidates.forEachIndexed { idx, cand ->
                val selected = idx == selectedIdx
                val label = if (idx == 0) stringResource(R.string.nav_cand_primary)
                else stringResource(R.string.nav_cand_alt, idx)
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(idx) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainer,
                    border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = when {
                                cand.fromLocalEngine -> "$label · ${stringResource(R.string.nav_cand_local_engine)}"
                                cand.fromCache -> "$label · ${stringResource(R.string.nav_cand_cached)}"
                                else -> label
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${formatDistance(cand.distanceMeters, unitSystem)} · ↑${formatAltitude(cand.elevationGainMeters, unitSystem)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = cand.etaSeconds?.let { GpxAnalytics.formatCompactDuration(it) } ?: "--",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (detourRatio != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = sem.warnBg,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "⚠ ${stringResource(R.string.nav_detour_warn, detourRatio)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = sem.warn,
                    )
                    if (onAdjustPin != null || (showRoadCompare && onCompareRoadRoute != null)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (onAdjustPin != null) {
                                OutlinedButton(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp),
                                    shape = RoundedCornerShape(9.dp),
                                    border = BorderStroke(1.dp, sem.warn.copy(alpha = 0.55f)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    onClick = onAdjustPin,
                                ) {
                                    Text(
                                        stringResource(R.string.nav_detour_adjust_pin),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = sem.warn,
                                        maxLines = 1,
                                    )
                                }
                            }
                            if (showRoadCompare && onCompareRoadRoute != null) {
                                OutlinedButton(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp),
                                    shape = RoundedCornerShape(9.dp),
                                    border = BorderStroke(1.dp, sem.warn.copy(alpha = 0.55f)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    onClick = onCompareRoadRoute,
                                ) {
                                    Text(
                                        stringResource(R.string.nav_detour_compare_road),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = sem.warn,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp),
                shape = RoundedCornerShape(12.dp),
                onClick = onCancel,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            ) {
                Text(stringResource(R.string.nav_cand_cancel), maxLines = 1)
            }
            Button(
                modifier = Modifier
                    .weight(2f)
                    .height(44.dp),
                shape = RoundedCornerShape(12.dp),
                onClick = onConfirmStart,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            ) {
                Text(stringResource(R.string.nav_cand_confirm_go), maxLines = 1)
            }
        }
    }
}

/**
 * Active route progress panel showing progress bar, stats, sunset arrival margin,
 * corridor map caching, and offline `.rd5` coverage check with one-tap download.
 */
@Composable
fun ActiveRouteProgressPanel(
    context: Context,
    scope: CoroutineScope,
    uiState: AppUiState,
    onToggleOffRouteAlert: (Boolean) -> Unit,
    onDownloadRouteCorridor: () -> Unit,
    onClearReferenceRoute: () -> Unit,
    onStatusMessage: (String, Boolean) -> Unit,
) {
    val sem = appSemanticColors()
    val unitSystem = uiState.settings.unitSystem

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        uiState.routeProgress?.let { prog ->
            val pct = (prog.progressFraction * 100f).toInt().coerceIn(0, 100)
            LinearProgressIndicator(
                progress = { prog.progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                NavStatCell(stringResource(R.string.rec_ref_progress), "$pct%")
                NavStatCell(stringResource(R.string.rec_ref_rem_dist), formatDistance(prog.remainingDistanceMeters, unitSystem))
                NavStatCell(stringResource(R.string.rec_ref_rem_gain), formatAltitude(prog.remainingElevationGainMeters, unitSystem))
                NavStatCell(
                    stringResource(R.string.rec_ref_rem_eta),
                    prog.estimatedRemainingSeconds?.let { GpxAnalytics.formatCompactDuration(it) } ?: "--",
                )
            }
            val sunsetMargin = remember(prog.estimatedRemainingSeconds, uiState.weather.sunsetTimeText) {
                RouteProgressCalculator.computeSunsetMargin(
                    remainingSeconds = prog.estimatedRemainingSeconds,
                    sunsetTimeText = uiState.weather.sunsetTimeText,
                    nowSecondOfDay = LocalTime.now().toSecondOfDay().toLong(),
                )
            }
            sunsetMargin?.let { sm ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = if (sm.marginMinutes >= 0) sem.safeBg else sem.dangerBg,
                ) {
                    Text(
                        text = if (sm.marginMinutes >= 0) {
                            stringResource(R.string.hike_plan_sunset_ok, sm.etaClockText, sm.marginMinutes)
                        } else {
                            stringResource(R.string.hike_plan_sunset_late, sm.etaClockText, -sm.marginMinutes)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = if (sm.marginMinutes >= 0) sem.safe else sem.danger,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.rec_ref_alert_toggle, uiState.offRouteThresholdMeters),
                style = MaterialTheme.typography.bodySmall,
            )
            Switch(checked = uiState.offRouteAlertEnabled, onCheckedChange = onToggleOffRouteAlert)
        }
        val corridorEst = remember(uiState.referenceRoutePoints) {
            val b = OfflineMapEstimator.boundsForTrack(uiState.referenceRoutePoints, paddingKm = 2.0)
                ?: return@remember null
            OfflineMapEstimator.estimateBounds(b, 10, 15, OfflineBasemapOption.OPENTOPO_HIKING)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (corridorEst != null) {
                Button(
                    modifier = Modifier.weight(1f),
                    enabled = uiState.offlineActiveDownloads.size < OfflineMapManager.MAX_CONCURRENT_DOWNLOADS,
                    onClick = onDownloadRouteCorridor,
                ) {
                    Text(
                        stringResource(R.string.nav_corridor_cache_short, "%.1f".format(corridorEst.estimatedMb)),
                        maxLines = 1,
                    )
                }
            }
            OutlinedButton(onClick = onClearReferenceRoute) {
                Text(stringResource(R.string.nav_compass_stop), maxLines = 1)
            }
        }
        // Offline `.rd5` coverage bar with one-tap download for missing tiles
        var rd5Tick by remember { mutableIntStateOf(0) }
        var rd5Downloading by remember { mutableStateOf(false) }
        var rd5ProgressPct by remember { mutableIntStateOf(0) }
        val missingRd5 = remember(uiState.referenceRoutePoints, rd5Tick) {
            val pts = uiState.referenceRoutePoints
            if (pts.size < 2) emptyList()
            else LocalBRouterEngine.missingSegmentFiles(
                context,
                listOf(
                    pts.minOf { it.latitude } to pts.minOf { it.longitude },
                    pts.maxOf { it.latitude } to pts.maxOf { it.longitude },
                ),
            )
        }
        if (uiState.referenceRoutePoints.size >= 2) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = if (missingRd5.isEmpty()) sem.safeBg else MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (missingRd5.isEmpty()) stringResource(R.string.nav_rd5_ready)
                        else stringResource(R.string.nav_rd5_missing, missingRd5.joinToString(", ")),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (missingRd5.isEmpty()) sem.safe else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (missingRd5.isNotEmpty()) {
                        Text(
                            text = if (rd5Downloading) "$rd5ProgressPct%" else stringResource(R.string.nav_rd5_dl_btn),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = !rd5Downloading) {
                                    rd5Downloading = true
                                    rd5ProgressPct = 0
                                    scope.launch {
                                        val pts = uiState.referenceRoutePoints
                                        val tiles = BRouterSegmentTileHelper
                                            .tilesForBounds(
                                                pts.minOf { it.latitude }, pts.minOf { it.longitude },
                                                pts.maxOf { it.latitude }, pts.maxOf { it.longitude },
                                            )
                                            .filter { it.fileName in missingRd5 }
                                        val cancel = AtomicBoolean(false)
                                        var okCount = 0
                                        tiles.forEachIndexed { idx, t ->
                                            val r = BRouterSegmentManager.downloadTile(context, t, cancel) { d, tot ->
                                                if (tot > 0L) {
                                                    val tileFrac = (d.toFloat() / tot.toFloat()).coerceIn(0f, 1f)
                                                    rd5ProgressPct = (((idx + tileFrac) / tiles.size.coerceAtLeast(1)) * 100).toInt().coerceIn(0, 100)
                                                }
                                            }
                                            if (r.isSuccess) okCount++
                                        }
                                        rd5Downloading = false
                                        rd5Tick++
                                        onStatusMessage(
                                            if (okCount == tiles.size) context.getString(R.string.nav_rd5_ready)
                                            else context.getString(R.string.nav_rd5_missing, missingRd5.joinToString(", ")),
                                            okCount != tiles.size,
                                        )
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavStatCell(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Category-grouped favorite places picker dialog (replaces cramped horizontal pill strip).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FavoritePlacesSheetDialog(
    favorites: List<FavoritePlace>,
    onPick: (FavoritePlace) -> Unit,
    onEdit: (FavoritePlace) -> Unit,
    onOpenOfflinePois: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val grouped = remember(favorites) { favorites.groupBy { it.category } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.nav_fav_sheet_title, favorites.size)) },
        text = {
            if (favorites.isEmpty()) {
                Text(
                    stringResource(R.string.nav_fav_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    grouped.forEach { (cat, items) ->
                        val catRes = favoriteCategoryLabelRes(cat)
                        Text(
                            "${cat.glyph} ${stringResource(catRes)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        items.forEachIndexed { idx, fav ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .combinedClickable(
                                        onClick = { onPick(fav) },
                                        onLongClick = { onEdit(fav) },
                                    )
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(fav.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "%.4f, %.4f".format(fav.latitude, fav.longitude),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    stringResource(R.string.nav_fav_edit_short),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onEdit(fav) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                            }
                            if (idx < items.lastIndex) {
                                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onOpenOfflinePois != null) {
                    OutlinedButton(onClick = onOpenOfflinePois) {
                        Text(stringResource(R.string.poi_cat_peak))
                    }
                }
                OutlinedButton(onClick = onDismiss) {
                    Text(stringResource(R.string.nav_plan_close))
                }
            }
        },
    )
}

@Composable
fun FavoritePlaceEditDialog(
    context: Context,
    fav: FavoritePlace,
    onDismiss: () -> Unit,
) {
    var editName by remember(fav.id) { mutableStateOf(fav.name) }
    var editCat by remember(fav.id) { mutableStateOf(fav.category) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.nav_fav_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.nav_fav_name_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.nav_fav_cat_label), style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FavoritePlaceCategory.entries.forEach { cat ->
                        AssistChip(
                            onClick = { editCat = cat },
                            label = { Text("${cat.glyph} ${stringResource(favoriteCategoryLabelRes(cat))}") },
                            border = if (editCat == cat) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            else AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                    }
                }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = {
                FavoritePlacesStore.remove(context, fav.id)
                onDismiss()
            }) {
                Text(stringResource(R.string.nav_fav_delete))
            }
        },
        confirmButton = {
            Button(
                enabled = editName.isNotBlank(),
                onClick = {
                    FavoritePlacesStore.updateMeta(context, fav.id, editName, editCat)
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.nav_fav_save_btn))
            }
        },
    )
}

private fun favoriteCategoryLabelRes(cat: FavoritePlaceCategory): Int = when (cat) {
    FavoritePlaceCategory.GENERAL -> R.string.nav_fav_cat_general
    FavoritePlaceCategory.HOME -> R.string.nav_fav_cat_home
    FavoritePlaceCategory.PEAK -> R.string.nav_fav_cat_peak
    FavoritePlaceCategory.WATER -> R.string.nav_fav_cat_water
    FavoritePlaceCategory.CAMP -> R.string.nav_fav_cat_camp
    FavoritePlaceCategory.PARKING -> R.string.nav_fav_cat_parking
}
