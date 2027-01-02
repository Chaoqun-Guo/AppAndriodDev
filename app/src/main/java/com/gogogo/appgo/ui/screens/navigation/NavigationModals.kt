package com.gogogo.appgo.ui.screens.navigation

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.FavoritePlace
import com.gogogo.appgo.data.FavoritePlacesStore
import com.gogogo.appgo.data.TargetGuidanceStore
import com.gogogo.appgo.domain.navigation.NavTarget
import com.gogogo.appgo.domain.weather.WeatherLocationResult
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.OfflinePoiPickerDialog
import com.gogogo.appgo.ui.common.TrackMapBasemap
import com.gogogo.appgo.data.BRouterProfile
import com.gogogo.appgo.ui.screens.record.NavCompassFullScreenDialog

@Composable
internal fun NavigationQuickSearchSection(
    searchQuery: String,
    searching: Boolean,
    searchResults: List<WeatherLocationResult>,
    savedTarget: NavTarget?,
    currentLatLon: Pair<Double, Double>?,
    currentSpeedMps: Double,
    unitSystem: UnitSystem,
    routingBusy: Boolean,
    selectedModeLabel: String,
    canTrackBack: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onRunSearch: () -> Unit,
    onPickSearchResult: (WeatherLocationResult, NavTarget) -> Unit,
    onSaveFavorite: (String, NavTarget) -> Unit,
    onClearTarget: () -> Unit,
    onStartRoute: (NavTarget) -> Unit,
    onStartTrackBack: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onRunSearch() }),
            placeholder = {
                Text(stringResource(R.string.nav_search_placeholder), style = MaterialTheme.typography.bodySmall)
            },
        )
        Button(
            enabled = searchQuery.isNotBlank() && !searching,
            onClick = onRunSearch,
        ) {
            Text(stringResource(if (searching) R.string.nav_search_busy else R.string.nav_search_btn))
        }
    }
    if (searchResults.isNotEmpty()) {
        searchResults.forEachIndexed { idx, loc ->
            val tgt = NavTarget(loc.name, loc.latitude, loc.longitude)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onPickSearchResult(loc, tgt) }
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
            if (idx < searchResults.lastIndex) {
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
    savedTarget?.let { tgt ->
        SelectedTargetSummaryCard(
            target = tgt,
            currentLatLon = currentLatLon,
            currentSpeedMps = currentSpeedMps,
            unitSystem = unitSystem,
            routingBusy = routingBusy,
            selectedModeLabel = selectedModeLabel,
            canTrackBack = canTrackBack,
            onSaveFavorite = { label -> onSaveFavorite(label, tgt) },
            onClearTarget = onClearTarget,
            onStartRoute = { onStartRoute(tgt) },
            onStartTrackBack = onStartTrackBack,
        )
    }
}

@Composable
internal fun NavigationScreenModals(
    context: Context,
    uiState: AppUiState,
    currentLatLon: Pair<Double, Double>?,
    unitSystem: UnitSystem,
    selectedBasemap: TrackMapBasemap,
    selectedProfile: BRouterProfile,
    headingUpEnabled: Boolean,
    autoZoomEnabled: Boolean,
    savedTarget: NavTarget?,
    favorites: List<FavoritePlace>,
    offlinePoiPickerVisible: Boolean,
    fullScreenNavVisible: Boolean,
    compassDialogVisible: Boolean,
    favoritesSheetVisible: Boolean,
    editingFavorite: FavoritePlace?,
    onSelectPoiOrFavorite: (NavTarget) -> Unit,
    onToggleHeadingUp: () -> Unit,
    onToggleAutoZoom: () -> Unit,
    onToggleVoiceMilestones: (Boolean) -> Unit,
    onSwitchProfile: (BRouterProfile) -> Unit,
    onOpenCompass: () -> Unit,
    onOpenSosDialog: () -> Unit,
    onStopNavigation: () -> Unit,
    onDismissFullScreenNav: () -> Unit,
    onDismissCompass: () -> Unit,
    onDismissOfflinePoi: () -> Unit,
    onOpenOfflinePoisFromFavs: () -> Unit,
    onEditFavorite: (FavoritePlace) -> Unit,
    onDismissFavorites: () -> Unit,
    onDismissEditingFavorite: () -> Unit,
) {
    if (offlinePoiPickerVisible) {
        OfflinePoiPickerDialog(
            currentLatLon = currentLatLon,
            currentAltMeters = if (uiState.hasAltitudeData) uiState.currentAltitude else null,
            unitSystem = unitSystem,
            onSelectTarget = onSelectPoiOrFavorite,
            onDismiss = onDismissOfflinePoi,
        )
    }

    if (fullScreenNavVisible) {
        NavigationFullScreenHud(
            uiState = uiState,
            basemap = selectedBasemap,
            profile = selectedProfile,
            headingUpEnabled = headingUpEnabled,
            autoZoomEnabled = autoZoomEnabled,
            savedTarget = savedTarget,
            onToggleHeadingUp = onToggleHeadingUp,
            onToggleAutoZoom = onToggleAutoZoom,
            onToggleVoiceMilestones = onToggleVoiceMilestones,
            onSwitchProfile = onSwitchProfile,
            onOpenCompass = onOpenCompass,
            onOpenSosDialog = onOpenSosDialog,
            onStopNavigation = onStopNavigation,
            onDismiss = onDismissFullScreenNav,
        )
    }

    if (compassDialogVisible) {
        NavCompassFullScreenDialog(
            uiState = uiState,
            onClearReferenceRoute = onStopNavigation,
            onDismiss = onDismissCompass,
        )
    }

    if (favoritesSheetVisible) {
        FavoritePlacesSheetDialog(
            favorites = favorites,
            onOpenOfflinePois = onOpenOfflinePoisFromFavs,
            onPick = { fav ->
                onSelectPoiOrFavorite(NavTarget(fav.name, fav.latitude, fav.longitude))
            },
            onEdit = onEditFavorite,
            onDismiss = onDismissFavorites,
        )
    }

    editingFavorite?.let { fav ->
        FavoritePlaceEditDialog(
            context = context,
            fav = fav,
            onDismiss = onDismissEditingFavorite,
        )
    }
}
