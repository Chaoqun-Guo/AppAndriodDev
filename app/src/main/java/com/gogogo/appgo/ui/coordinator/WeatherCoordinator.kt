package com.gogogo.appgo.ui.coordinator

import com.gogogo.appgo.data.OfflineMapRegionItem
import com.gogogo.appgo.data.WeatherCacheStore
import com.gogogo.appgo.domain.weather.OpenMeteoGeocodingClient
import com.gogogo.appgo.domain.weather.OpenMeteoWeatherClient
import com.gogogo.appgo.domain.weather.WeatherLocationResult
import com.gogogo.appgo.model.FavoriteWeatherLocation
import com.gogogo.appgo.model.RegionWeatherEntry
import com.gogogo.appgo.ui.AppUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Domain coordinator encapsulating weather search, preview, favorites, and automatic
 * weather syncing/caching for downloaded offline map regions.
 */
class WeatherCoordinator(
    private val scope: CoroutineScope,
    private val weatherCacheStore: WeatherCacheStore,
    private val uiState: MutableStateFlow<AppUiState>,
) {
    private val staleThresholdMs = 30 * 60_000L

    fun selectRegion(regionId: Long?) {
        uiState.update { state ->
            val valid = if (regionId == null || state.regionWeathers.any { it.regionId == regionId }) regionId else null
            state.copy(
                selectedWeatherRegionId = valid,
                selectedFavoriteLocationId = null,
                isPreviewWeatherActive = false,
            )
        }
    }

    fun selectFavorite(locationId: Long) {
        uiState.update { state ->
            if (state.favoriteWeatherLocations.any { it.id == locationId }) {
                state.copy(
                    selectedFavoriteLocationId = locationId,
                    selectedWeatherRegionId = null,
                    isPreviewWeatherActive = false,
                )
            } else state
        }
    }

    fun openSearchResult(result: WeatherLocationResult) {
        val existingFav = uiState.value.favoriteWeatherLocations.firstOrNull { it.id == result.id }
        if (existingFav != null) {
            uiState.update {
                it.copy(
                    selectedFavoriteLocationId = existingFav.id,
                    selectedWeatherRegionId = null,
                    isPreviewWeatherActive = false,
                    weatherSearchQuery = "",
                    weatherSearchResults = emptyList(),
                )
            }
            if (existingFav.snapshot.updateTimeMillis <= 0L) {
                fetchFavoriteAsync(existingFav)
            }
            return
        }
        val preview = FavoriteWeatherLocation(
            id = result.id,
            name = result.name,
            subtitle = result.displaySubtitle,
            latitude = result.latitude,
            longitude = result.longitude,
            elevationMeters = result.elevationMeters,
            isLoading = true,
        )
        uiState.update {
            it.copy(
                previewWeatherLocation = preview,
                isPreviewWeatherActive = true,
                selectedWeatherRegionId = null,
                selectedFavoriteLocationId = null,
                weatherSearchQuery = "",
                weatherSearchResults = emptyList(),
            )
        }
        fetchPreviewAsync(preview)
    }

    fun refreshPreview() {
        val preview = uiState.value.previewWeatherLocation ?: return
        fetchPreviewAsync(preview)
    }

    fun savePreviewAsFavorite() {
        val preview = uiState.value.previewWeatherLocation ?: return
        val existing = uiState.value.favoriteWeatherLocations.firstOrNull { it.id == preview.id }
        if (existing != null) {
            selectFavorite(existing.id)
            return
        }
        val updated = uiState.value.favoriteWeatherLocations + preview.copy(isLoading = false)
        weatherCacheStore.saveFavorites(updated)
        uiState.update {
            it.copy(
                favoriteWeatherLocations = updated,
                selectedFavoriteLocationId = preview.id,
                selectedWeatherRegionId = null,
                isPreviewWeatherActive = false,
                previewWeatherLocation = null,
            )
        }
    }

    fun updateSearchQuery(query: String) {
        uiState.update { it.copy(weatherSearchQuery = query, weatherSearchError = "") }
    }

    fun searchLocations(query: String = uiState.value.weatherSearchQuery) {
        val clean = query.trim()
        if (clean.length < 2) {
            uiState.update {
                it.copy(weatherSearchResults = emptyList(), weatherSearching = false, weatherSearchError = "请输入至少 2 个字符的地名")
            }
            return
        }
        scope.launch {
            uiState.update { it.copy(weatherSearching = true, weatherSearchError = "") }
            OpenMeteoGeocodingClient.search(clean)
                .onSuccess { list ->
                    uiState.update {
                        it.copy(
                            weatherSearching = false,
                            weatherSearchResults = list,
                            weatherSearchError = if (list.isEmpty()) "未找到匹配地点，请换个关键词试试" else "",
                        )
                    }
                }
                .onFailure { err ->
                    uiState.update {
                        it.copy(
                            weatherSearching = false,
                            weatherSearchError = "查询失败：${err.message ?: "请检查网络"}",
                        )
                    }
                }
        }
    }

    fun addFavorite(result: WeatherLocationResult) {
        val existing = uiState.value.favoriteWeatherLocations.firstOrNull { it.id == result.id }
        if (existing != null) {
            selectFavorite(existing.id)
            return
        }
        val entry = FavoriteWeatherLocation(
            id = result.id,
            name = result.name,
            subtitle = result.displaySubtitle,
            latitude = result.latitude,
            longitude = result.longitude,
            elevationMeters = result.elevationMeters,
        )
        val updated = uiState.value.favoriteWeatherLocations + entry
        weatherCacheStore.saveFavorites(updated)
        uiState.update {
            it.copy(
                favoriteWeatherLocations = updated,
                selectedFavoriteLocationId = entry.id,
                selectedWeatherRegionId = null,
                weatherSearchQuery = "",
                weatherSearchResults = emptyList(),
            )
        }
        fetchFavoriteAsync(entry)
    }

    fun removeFavorite(locationId: Long) {
        val updated = uiState.value.favoriteWeatherLocations.filterNot { it.id == locationId }
        weatherCacheStore.saveFavorites(updated)
        uiState.update { state ->
            state.copy(
                favoriteWeatherLocations = updated,
                selectedFavoriteLocationId = if (state.selectedFavoriteLocationId == locationId) null else state.selectedFavoriteLocationId,
            )
        }
    }

    fun refreshFavorite(locationId: Long) {
        val target = uiState.value.favoriteWeatherLocations.firstOrNull { it.id == locationId } ?: return
        fetchFavoriteAsync(target)
    }

    fun loadFavorites() {
        val cached = weatherCacheStore.loadFavorites()
        uiState.update { it.copy(favoriteWeatherLocations = cached) }
        val now = System.currentTimeMillis()
        cached.forEach { fav ->
            val stale = fav.snapshot.updateTimeMillis <= 0L || (now - fav.snapshot.updateTimeMillis) > staleThresholdMs
            if (stale) fetchFavoriteAsync(fav)
        }
    }

    fun refreshAllRegions() {
        syncRegionWeathers(uiState.value.offlineRegions, forceRefresh = true)
        uiState.value.favoriteWeatherLocations.forEach { fetchFavoriteAsync(it) }
    }

    fun refreshRegion(regionId: Long) {
        val target = uiState.value.regionWeathers.firstOrNull { it.regionId == regionId } ?: return
        fetchRegionAsync(target)
    }

    fun syncRegionWeathers(regions: List<OfflineMapRegionItem>, forceRefresh: Boolean) {
        val cachedMap = weatherCacheStore.loadAll()
        val currentMap = uiState.value.regionWeathers.associateBy { it.regionId }
        val merged = regions.map { region ->
            val existing = currentMap[region.id] ?: cachedMap[region.id]
            if (existing != null) {
                existing.copy(
                    regionName = region.name,
                    latitude = region.centerLat,
                    longitude = region.centerLon,
                )
            } else {
                RegionWeatherEntry(
                    regionId = region.id,
                    regionName = region.name,
                    latitude = region.centerLat,
                    longitude = region.centerLon,
                )
            }
        }
        weatherCacheStore.saveAll(merged)
        uiState.update { state ->
            val selectedValid = if (state.selectedWeatherRegionId != null &&
                merged.any { it.regionId == state.selectedWeatherRegionId }
            ) state.selectedWeatherRegionId else null
            state.copy(
                regionWeathers = merged,
                selectedWeatherRegionId = selectedValid,
            )
        }
        val now = System.currentTimeMillis()
        merged.forEach { entry ->
            val isStale = entry.snapshot.updateTimeMillis <= 0L ||
                (now - entry.snapshot.updateTimeMillis) > staleThresholdMs
            if (forceRefresh || isStale) {
                fetchRegionAsync(entry)
            }
        }
    }

    private fun fetchPreviewAsync(preview: FavoriteWeatherLocation) {
        uiState.update {
            it.copy(
                previewWeatherLocation = (it.previewWeatherLocation ?: preview).copy(isLoading = true, errorMessage = ""),
            )
        }
        scope.launch {
            val now = System.currentTimeMillis()
            OpenMeteoWeatherClient.fetchWeather(preview.latitude, preview.longitude, nowMillis = now)
                .onSuccess { res ->
                    uiState.update { state ->
                        if (state.previewWeatherLocation?.id == preview.id) {
                            state.copy(
                                previewWeatherLocation = preview.copy(
                                    snapshot = res.snapshot,
                                    hourly24h = res.hourly24h,
                                    forecast7d = res.forecast7d,
                                    isLoading = false,
                                    errorMessage = "",
                                ),
                            )
                        } else state
                    }
                }
                .onFailure { err ->
                    uiState.update { state ->
                        if (state.previewWeatherLocation?.id == preview.id) {
                            state.copy(
                                previewWeatherLocation = preview.copy(
                                    isLoading = false,
                                    errorMessage = err.message ?: "无法获取该地点天气",
                                ),
                            )
                        } else state
                    }
                }
        }
    }

    private fun fetchFavoriteAsync(entry: FavoriteWeatherLocation) {
        uiState.update { state ->
            state.copy(
                favoriteWeatherLocations = state.favoriteWeatherLocations.map {
                    if (it.id == entry.id) it.copy(isLoading = true, errorMessage = "") else it
                },
            )
        }
        scope.launch {
            val now = System.currentTimeMillis()
            OpenMeteoWeatherClient.fetchWeather(entry.latitude, entry.longitude, nowMillis = now)
                .onSuccess { res ->
                    val updated = uiState.value.favoriteWeatherLocations.map {
                        if (it.id == entry.id) {
                            it.copy(
                                snapshot = res.snapshot,
                                hourly24h = res.hourly24h,
                                forecast7d = res.forecast7d,
                                isLoading = false,
                                errorMessage = "",
                            )
                        } else it
                    }
                    weatherCacheStore.saveFavorites(updated)
                    uiState.update { it.copy(favoriteWeatherLocations = updated) }
                }
                .onFailure { err ->
                    uiState.update { state ->
                        state.copy(
                            favoriteWeatherLocations = state.favoriteWeatherLocations.map {
                                if (it.id == entry.id) {
                                    it.copy(
                                        isLoading = false,
                                        errorMessage = err.message ?: "离线状态下保留上次缓存",
                                    )
                                } else it
                            },
                        )
                    }
                }
        }
    }

    private fun fetchRegionAsync(entry: RegionWeatherEntry) {
        if (entry.isLoading) return
        uiState.update { state ->
            state.copy(
                regionWeathers = state.regionWeathers.map {
                    if (it.regionId == entry.regionId) it.copy(isLoading = true, errorMessage = "") else it
                },
            )
        }
        scope.launch {
            val now = System.currentTimeMillis()
            OpenMeteoWeatherClient.fetchWeather(entry.latitude, entry.longitude, nowMillis = now)
                .onSuccess { result ->
                    val updatedList = uiState.value.regionWeathers.map {
                        if (it.regionId == entry.regionId) {
                            it.copy(
                                snapshot = result.snapshot,
                                hourly24h = result.hourly24h,
                                forecast7d = result.forecast7d,
                                isLoading = false,
                                errorMessage = "",
                            )
                        } else it
                    }
                    weatherCacheStore.saveAll(updatedList)
                    uiState.update { it.copy(regionWeathers = updatedList) }
                }
                .onFailure { err ->
                    uiState.update { state ->
                        state.copy(
                            regionWeathers = state.regionWeathers.map {
                                if (it.regionId == entry.regionId) {
                                    it.copy(
                                        isLoading = false,
                                        errorMessage = err.message ?: "离线状态下保留上次缓存",
                                    )
                                } else it
                            },
                        )
                    }
                }
        }
    }
}
