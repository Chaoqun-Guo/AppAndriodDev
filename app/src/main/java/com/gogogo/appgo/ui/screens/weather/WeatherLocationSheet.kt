package com.gogogo.appgo.ui.screens.weather

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.weather.WeatherLocationResult
import com.gogogo.appgo.model.FavoriteWeatherLocation
import com.gogogo.appgo.model.RegionWeatherEntry
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.formatDateTime
import com.gogogo.appgo.ui.common.formatTemperature
import com.gogogo.appgo.ui.common.formatWindSpeed
import com.gogogo.appgo.ui.screens.fg
import com.gogogo.appgo.ui.screens.wxTempSeverity
import com.gogogo.appgo.ui.theme.AppDimensions
import kotlin.math.roundToInt

/**
 * Inline city/mountain search card allowing instant preview without forcing a favorite save.
 */
@Composable
internal fun WeatherCitySearchCard(
    uiState: AppUiState,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onOpenSearchResult: (WeatherLocationResult) -> Unit,
    onResultPicked: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = AppDimensions.TonalCard),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = uiState.weatherSearchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            focusManager.clearFocus()
                            onSearchSubmit()
                        },
                    ),
                    label = { Text(stringResource(R.string.wx_search_label)) },
                    placeholder = { Text(stringResource(R.string.wx_search_placeholder)) },
                )
                Button(
                    onClick = onSearchSubmit,
                    enabled = !uiState.weatherSearching,
                ) {
                    Text(if (uiState.weatherSearching) "..." else stringResource(R.string.weather_search_btn))
                }
            }
            if (uiState.weatherSearchError.isNotBlank()) {
                Text(
                    uiState.weatherSearchError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (uiState.weatherSearchResults.isNotEmpty()) {
                Text(
                    stringResource(R.string.wx_search_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            uiState.weatherSearchResults.forEach { res ->
                val isFav = uiState.favoriteWeatherLocations.any { it.id == res.id }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            onOpenSearchResult(res)
                            onResultPicked()
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(res.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                if (isFav) {
                                    Text(stringResource(R.string.wx_fav_tag), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Text(
                                buildString {
                                    if (res.displaySubtitle.isNotBlank()) append(res.displaySubtitle)
                                    res.elevationMeters?.let {
                                        if (isNotEmpty()) append(" · ")
                                        append("${it.roundToInt()}m")
                                    }
                                    if (isNotEmpty()) append(" · ")
                                    append("${"%.2f".format(res.latitude)}, ${"%.2f".format(res.longitude)}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            stringResource(R.string.wx_view_chevron),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Unified location switcher bottom sheet (Current Location + Favorites -> Offline Map Regions).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeatherLocationSwitcherSheet(
    uiState: AppUiState,
    previewLoc: FavoriteWeatherLocation?,
    selectedRegion: RegionWeatherEntry?,
    selectedFavorite: FavoriteWeatherLocation?,
    onSelectRegion: (Long?) -> Unit,
    onSelectFavorite: (Long) -> Unit,
    onRemoveFavorite: (Long) -> Unit,
    onRefreshAllRegions: () -> Unit,
    onOpenSearch: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.weather_select_location), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (uiState.regionWeathers.isNotEmpty() || uiState.favoriteWeatherLocations.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onRefreshAllRegions,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(stringResource(R.string.wx_refresh_all), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            LocationSwitchRow(
                icon = "📍",
                title = stringResource(R.string.wx_current_location),
                subtitle = uiState.currentAddressText.ifBlank { uiState.weather.source },
                tempC = uiState.weather.temperatureC,
                windMs = uiState.weather.windSpeedMs,
                unitSystem = uiState.settings.unitSystem,
                selected = previewLoc == null && selectedRegion == null && selectedFavorite == null,
                onClick = {
                    onSelectRegion(null)
                    onDismiss()
                },
            )

            uiState.favoriteWeatherLocations.forEach { fav ->
                LocationSwitchRow(
                    icon = "★",
                    title = fav.name,
                    subtitle = if (fav.isLoading) stringResource(R.string.wx_updating) else fav.subtitle.ifBlank { fav.snapshot.source },
                    tempC = fav.snapshot.temperatureC,
                    windMs = fav.snapshot.windSpeedMs,
                    unitSystem = uiState.settings.unitSystem,
                    selected = previewLoc == null && selectedFavorite?.id == fav.id,
                    onClick = {
                        onSelectFavorite(fav.id)
                        onDismiss()
                    },
                    onRemove = { onRemoveFavorite(fav.id) },
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Text(
                stringResource(R.string.wx_offline_regions_header),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
            )

            if (uiState.regionWeathers.isEmpty()) {
                Text(
                    stringResource(R.string.wx_offline_regions_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            } else {
                uiState.regionWeathers.forEach { reg ->
                    LocationSwitchRow(
                        icon = "🗺",
                        title = reg.regionName,
                        subtitle = when {
                            reg.isLoading -> stringResource(R.string.wx_updating)
                            reg.snapshot.updateTimeMillis > 0L ->
                                "${reg.snapshot.source} · ${formatDateTime(reg.snapshot.updateTimeMillis)}"
                            else -> stringResource(R.string.wx_waiting_network)
                        },
                        tempC = reg.snapshot.temperatureC,
                        windMs = reg.snapshot.windSpeedMs,
                        unitSystem = uiState.settings.unitSystem,
                        selected = previewLoc == null && selectedRegion?.regionId == reg.regionId,
                        onClick = {
                            onSelectRegion(reg.regionId)
                            onDismiss()
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onDismiss()
                    onOpenSearch()
                },
            ) {
                Text(stringResource(R.string.wx_search_other))
            }
        }
    }
}

@Composable
private fun LocationSwitchRow(
    icon: String,
    title: String,
    subtitle: String,
    tempC: Float?,
    windMs: Float?,
    unitSystem: UnitSystem = UnitSystem.METRIC,
    selected: Boolean,
    onClick: () -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(icon, style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        title + if (selected) "  ✓" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        tempC?.let { formatTemperature(it, unitSystem) } ?: "--",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = wxTempSeverity(tempC).fg(),
                    )
                    if (windMs != null) {
                        Text(
                            formatWindSpeed(windMs, unitSystem),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (onRemove != null) {
                    Text(
                        "✕",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onRemove)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}
