package com.gogogo.appgo.ui.screens.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.navigation.NavTarget
import com.gogogo.appgo.domain.navigation.TargetGuidanceCalculator
import com.gogogo.appgo.domain.weather.OpenMeteoGeocodingClient
import com.gogogo.appgo.domain.weather.WeatherLocationResult
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlinx.coroutines.launch
import java.util.Locale

sealed interface PlannerSlot {
    data object Start : PlannerSlot
    data class Via(val index: Int) : PlannerSlot
    data object End : PlannerSlot
}

/**
 * Multi-stop route planner card supporting:
 * - Start location (defaults to live GPS fix, editable via search / coordinates / map pick)
 * - 0..5 intermediate waypoints (add, search, map pick, remove)
 * - End location (search / coordinates / map pick)
 * - One-tap route generation using OfflineRouteCache + BRouter profile
 */
@Composable
fun RoutePlannerCard(
    start: NavTarget?,
    vias: List<NavTarget?>,
    end: NavTarget?,
    activePickSlot: PlannerSlot?,
    currentLatLon: Pair<Double, Double>?,
    selectedModeLabel: String,
    routingBusy: Boolean,
    canSaveGpx: Boolean,
    onSelectPickSlot: (PlannerSlot?) -> Unit,
    onUpdateStart: (NavTarget?) -> Unit,
    onUpdateVia: (Int, NavTarget?) -> Unit,
    onAddVia: () -> Unit,
    onRemoveVia: (Int) -> Unit,
    onGenerateRoute: () -> Unit,
    onSavePlannedGpx: () -> Unit,
    onUpdateEnd: (NavTarget?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sem = appSemanticColors()
    var activeSearchSlot by remember { mutableStateOf<PlannerSlot?>(null) }
    var searchText by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<WeatherLocationResult>>(emptyList()) }
    var searchErr by remember { mutableStateOf("") }

    fun applyTarget(slot: PlannerSlot, target: NavTarget) {
        when (slot) {
            PlannerSlot.Start -> onUpdateStart(target)
            is PlannerSlot.Via -> onUpdateVia(slot.index, target)
            PlannerSlot.End -> onUpdateEnd(target)
        }
        activeSearchSlot = null
        searchText = ""
        results = emptyList()
        searchErr = ""
    }

    fun runSlotSearch(slot: PlannerSlot) {
        val raw = searchText.trim()
        if (raw.isEmpty()) return
        val parsed = TargetGuidanceCalculator.parseCoordinateOrGeoUri(raw)
        if (parsed != null) {
            applyTarget(slot, parsed)
            return
        }
        searching = true
        searchErr = ""
        scope.launch {
            val res = OpenMeteoGeocodingClient.search(raw, limit = 5)
            searching = false
            res.onSuccess { list ->
                results = list
                if (list.isEmpty()) searchErr = "未找到匹配地点"
            }.onFailure { err ->
                searchErr = err.message ?: "搜索失败"
            }
        }
    }

    val effectiveStartReady = start != null || currentLatLon != null
    val canPlan = effectiveStartReady && end != null && !routingBusy

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Start row
        PlannerStopRow(
            badge = stringResource(R.string.nav_plan_start),
            badgeColor = sem.safe,
            value = start?.name?.takeIf { it.isNotBlank() }
                ?: start?.let { String.format(Locale.US, "%.4f, %.4f", it.latitude, it.longitude) }
                ?: if (currentLatLon != null) stringResource(R.string.nav_plan_current_gps) else stringResource(R.string.nav_plan_not_set),
            isPicking = activePickSlot == PlannerSlot.Start,
            isSearching = activeSearchSlot == PlannerSlot.Start,
            onPickMap = {
                onSelectPickSlot(if (activePickSlot == PlannerSlot.Start) null else PlannerSlot.Start)
            },
            onToggleSearch = {
                activeSearchSlot = if (activeSearchSlot == PlannerSlot.Start) null else PlannerSlot.Start
                results = emptyList()
                searchErr = ""
            },
            onClear = if (start != null) { { onUpdateStart(null) } } else null,
        )

        // Via rows
        vias.forEachIndexed { idx, via ->
            PlannerStopRow(
                badge = stringResource(R.string.nav_plan_via_idx, idx + 1),
                badgeColor = sem.warn,
                value = via?.name?.takeIf { it.isNotBlank() }
                    ?: via?.let { String.format(Locale.US, "%.4f, %.4f", it.latitude, it.longitude) }
                    ?: stringResource(R.string.nav_plan_not_set),
                isPicking = activePickSlot == PlannerSlot.Via(idx),
                isSearching = activeSearchSlot == PlannerSlot.Via(idx),
                onPickMap = {
                    val slot = PlannerSlot.Via(idx)
                    onSelectPickSlot(if (activePickSlot == slot) null else slot)
                },
                onToggleSearch = {
                    val slot = PlannerSlot.Via(idx)
                    activeSearchSlot = if (activeSearchSlot == slot) null else slot
                    results = emptyList()
                    searchErr = ""
                },
                onClear = {
                    if (activePickSlot == PlannerSlot.Via(idx)) onSelectPickSlot(null)
                    if (activeSearchSlot == PlannerSlot.Via(idx)) activeSearchSlot = null
                    onRemoveVia(idx)
                },
            )
        }

        // End row
        PlannerStopRow(
            badge = stringResource(R.string.nav_plan_end),
            badgeColor = sem.danger,
            value = end?.name?.takeIf { it.isNotBlank() }
                ?: end?.let { String.format(Locale.US, "%.4f, %.4f", it.latitude, it.longitude) }
                ?: stringResource(R.string.nav_plan_not_set),
            isPicking = activePickSlot == PlannerSlot.End,
            isSearching = activeSearchSlot == PlannerSlot.End,
            onPickMap = {
                onSelectPickSlot(if (activePickSlot == PlannerSlot.End) null else PlannerSlot.End)
            },
            onToggleSearch = {
                activeSearchSlot = if (activeSearchSlot == PlannerSlot.End) null else PlannerSlot.End
                results = emptyList()
                searchErr = ""
            },
            onClear = if (end != null) { { onUpdateEnd(null) } } else null,
        )

        // Inline search panel for the currently selected slot
        activeSearchSlot?.let { slot ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = searchText,
                        onValueChange = { searchText = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = {
                            Text(
                                stringResource(R.string.nav_search_placeholder),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                    )
                    Button(
                        enabled = searchText.isNotBlank() && !searching,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        onClick = { runSlotSearch(slot) },
                    ) {
                        Text(stringResource(if (searching) R.string.nav_search_busy else R.string.nav_search_btn))
                    }
                }
                if (searchErr.isNotBlank()) {
                    Text(searchErr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
                results.forEachIndexed { idx, loc ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { applyTarget(slot, NavTarget(loc.name, loc.latitude, loc.longitude)) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(loc.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text(loc.displaySubtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(stringResource(R.string.nav_dest_select), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    if (idx < results.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }

        // Actions row: Add via / Generate route / Save GPX
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(
                enabled = vias.size < 5,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                onClick = onAddVia,
            ) {
                Text(stringResource(R.string.nav_plan_add_via), maxLines = 1)
            }
            Button(
                modifier = Modifier.weight(1f),
                enabled = canPlan,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                onClick = onGenerateRoute,
            ) {
                Text(
                    stringResource(
                        if (routingBusy) R.string.map_snap_trail_loading else R.string.nav_plan_generate_mode,
                        selectedModeLabel,
                    ),
                    maxLines = 1,
                )
            }
            if (canSaveGpx) {
                OutlinedButton(
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    onClick = onSavePlannedGpx,
                ) {
                    Text(stringResource(R.string.map_save_planned_gpx), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun PlannerStopRow(
    badge: String,
    badgeColor: androidx.compose.ui.graphics.Color,
    value: String,
    isPicking: Boolean,
    isSearching: Boolean,
    onPickMap: () -> Unit,
    onToggleSearch: () -> Unit,
    onClear: (() -> Unit)?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = if (isPicking || isSearching) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = badgeColor,
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onToggleSearch() },
            )
            Text(
                text = stringResource(if (isSearching) R.string.nav_plan_close else R.string.nav_search_btn),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onToggleSearch() }
                    .padding(horizontal = 5.dp, vertical = 3.dp),
            )
            Text(
                text = stringResource(if (isPicking) R.string.nav_plan_picking else R.string.nav_plan_pick_short),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isPicking) badgeColor else MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onPickMap() }
                    .padding(horizontal = 5.dp, vertical = 3.dp),
            )
            if (onClear != null) {
                Text(
                    text = "×",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onClear() }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
    }
}
