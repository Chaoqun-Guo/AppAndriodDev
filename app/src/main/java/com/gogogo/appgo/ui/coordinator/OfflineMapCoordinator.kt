package com.gogogo.appgo.ui.coordinator

import android.app.Application
import com.gogogo.appgo.data.OfflineDownloadRequest
import com.gogogo.appgo.data.OfflineElevationCache
import com.gogogo.appgo.data.OfflineMapManager
import com.gogogo.appgo.data.OfflineMapRegionItem
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.OfflineDownloadTaskState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Pure JVM state reducers for concurrent offline download tasks.
 * Extracted from AppViewModel so state-machine transitions are independently unit-testable.
 */
object OfflineMapStateReducer {

    fun upsertTask(
        current: Map<Long, OfflineDownloadTaskState>,
        task: OfflineDownloadTaskState,
    ): Map<Long, OfflineDownloadTaskState> = current + (task.regionId to task)

    fun removeTask(
        current: Map<Long, OfflineDownloadTaskState>,
        regionId: Long,
    ): Map<Long, OfflineDownloadTaskState> = current - regionId

    fun migrateTaskId(
        current: Map<Long, OfflineDownloadTaskState>,
        oldId: Long,
        newId: Long,
        fallbackName: String,
    ): Map<Long, OfflineDownloadTaskState> {
        val existing = current[oldId] ?: OfflineDownloadTaskState(regionId = newId, name = fallbackName)
        return (current - oldId) + (newId to existing.copy(regionId = newId))
    }

    fun averageProgressPercent(tasks: Map<Long, OfflineDownloadTaskState>, idlePercent: Int = 0): Int =
        if (tasks.isEmpty()) idlePercent else tasks.values.map { it.percent }.average().toInt()
}

/**
 * Classifies MapLibre / OkHttp offline download errors into concise, actionable user guidance.
 */
object OfflineMapErrorClassifier {
    fun formatActionableMessage(rawError: String): String {
        val lower = rawError.lowercase()
        return when {
            lower.contains("429") || lower.contains("too many requests") || lower.contains("rate limit") ->
                "公共瓦片源限流（HTTP 429），建议减少并发任务并稍后点击「续传」"
            lower.contains("403") || lower.contains("forbidden") ->
                "瓦片源拒绝访问（HTTP 403），可切换其他底图源或稍后重试"
            lower.contains("404") || lower.contains("not found") ->
                "部分高缩放瓦片在公共源缺失（HTTP 404），可调低最大缩放级别或开启本地 DEM 矢量等高线"
            lower.contains("tile count limit") || lower.contains("瓦片数量上限") ->
                "超出单区域瓦片数量上限，建议缩小范围、改用沿轨迹走廊下载或降低最大缩放级别"
            lower.contains("enospc") || lower.contains("no space left") || lower.contains("disk full") ->
                "设备存储空间不足，请清理空间或删除旧区域后再续传"
            lower.contains("unknownhost") || lower.contains("unable to resolve host") || lower.contains("no address") ->
                "网络不可用或 DNS 解析失败，已下载进度已保留，联网后可续传"
            lower.contains("timeout") || lower.contains("timed out") ->
                "网络连接超时，已缓存进度保留，可稍后点击「续传」"
            else -> "$rawError（已缓存瓦片保留，可再次点击「续传」）"
        }
    }
}

/**
 * Domain coordinator encapsulating offline map region listing, concurrent downloads,
 * pause/resume/migration, rename/delete, and automatic local DEM elevation caching.
 */
class OfflineMapCoordinator(
    private val app: Application,
    private val scope: CoroutineScope,
    private val offlineMapManager: OfflineMapManager,
    private val uiState: MutableStateFlow<AppUiState>,
    private val onRegionsRefreshed: (List<OfflineMapRegionItem>) -> Unit,
) {

    fun refreshRegions() {
        offlineMapManager.listRegions(
            onResult = { items ->
                val summaries = OfflineElevationCache.loadAllSummaries(app)
                uiState.update { state ->
                    // Prune stale active download entries whose region completed or disappeared
                    val activePruned = state.offlineActiveDownloads.filter { (id, _) ->
                        val item = items.firstOrNull { it.id == id }
                        id < 0L || (item != null && !item.isComplete)
                    }
                    val incompleteIdle = items.count {
                        !it.isComplete && it.requiredResources > 0L && !activePruned.containsKey(it.id)
                    }
                    val nextStatus = if (state.offlineMapStatus.isBlank() && incompleteIdle > 0) {
                        com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_incomplete_idle, incompleteIdle)
                    } else {
                        state.offlineMapStatus
                    }
                    state.copy(
                        offlineRegions = items,
                        offlineRegionElevations = summaries,
                        offlineActiveDownloads = activePruned,
                        offlineMapDownloading = activePruned.isNotEmpty(),
                        offlineMapStatus = nextStatus,
                    )
                }
                onRegionsRefreshed(items)
                syncRegionElevations(items)
            },
            onError = { err ->
                uiState.update {
                    it.copy(
                        offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_list_fail, err),
                        offlineMapStatusIsError = true,
                    )
                }
            },
        )
    }

    private fun syncRegionElevations(regions: List<OfflineMapRegionItem>) {
        if (regions.isEmpty()) return
        scope.launch {
            var changed = false
            regions.forEach { region ->
                if (!uiState.value.offlineRegionElevations.containsKey(region.id)) {
                    val grid = OfflineElevationCache.ensureForRegion(app, region)
                    if (grid != null && grid.hasData) changed = true
                }
            }
            if (changed) {
                val updated = OfflineElevationCache.loadAllSummaries(app)
                uiState.update { it.copy(offlineRegionElevations = updated) }
            }
        }
    }

    fun downloadRegion(request: OfflineDownloadRequest) {
        if (request.centerLat !in -85.0..85.0 || request.centerLon !in -180.0..180.0) {
            uiState.update {
                it.copy(
                    offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_bad_coord),
                    offlineMapStatusIsError = true,
                )
            }
            return
        }
        val safeRadius = request.radiusKm.coerceIn(1, 50)
        val safeRequest = request.copy(
            name = request.name.trim().ifBlank { "${request.basemap.label}_${safeRadius}km" },
            radiusKm = safeRadius,
        )
        var createdRegionId: Long? = null
        val activeAfter = uiState.value.offlineActiveDownloads.size + 1
        uiState.update {
            it.copy(
                offlineMapDownloading = true,
                offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(
                    app,
                    com.gogogo.appgo.R.string.omc_preparing,
                    safeRequest.name,
                    activeAfter,
                    OfflineMapManager.MAX_CONCURRENT_DOWNLOADS,
                ),
                offlineMapStatusIsError = false,
            )
        }
        val targetBounds = safeRequest.customBounds
            ?: com.gogogo.appgo.data.OfflineMapEstimator.boundsFromCenterRadius(
                safeRequest.centerLat, safeRequest.centerLon, safeRequest.radiusKm,
            )
        if (safeRequest.prefetchTerrariumDem) {
            scope.launch {
                com.gogogo.appgo.data.TerrariumElevationTileCache.prefetchBounds(app, targetBounds)
            }
        }
        offlineMapManager.downloadRegion(
            request = safeRequest,
            onCreated = { id ->
                createdRegionId = id
                uiState.update { state ->
                    val nextMap = OfflineMapStateReducer.upsertTask(
                        state.offlineActiveDownloads,
                        OfflineDownloadTaskState(regionId = id, name = safeRequest.name),
                    )
                    state.copy(
                        offlineActiveDownloads = nextMap,
                        offlineMapDownloading = nextMap.isNotEmpty(),
                        offlineMapProgressPercent = OfflineMapStateReducer.averageProgressPercent(nextMap),
                    )
                }
                refreshRegions()
            },
            onProgress = { percent, completed, required ->
                val id = createdRegionId
                uiState.update { state ->
                    val nextMap = if (id != null) {
                        OfflineMapStateReducer.upsertTask(
                            state.offlineActiveDownloads,
                            OfflineDownloadTaskState(id, safeRequest.name, percent, completed, required),
                        )
                    } else state.offlineActiveDownloads
                    state.copy(
                        offlineActiveDownloads = nextMap,
                        offlineMapDownloading = nextMap.isNotEmpty(),
                        offlineMapProgressPercent = OfflineMapStateReducer.averageProgressPercent(nextMap, percent),
                        offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(
                            app,
                            com.gogogo.appgo.R.string.omc_progress,
                            nextMap.size.coerceAtLeast(1),
                            safeRequest.name,
                            percent,
                            completed,
                            required,
                        ),
                        offlineMapStatusIsError = false,
                    )
                }
            },
            onComplete = {
                val id = createdRegionId
                uiState.update { state ->
                    val nextMap = if (id != null) OfflineMapStateReducer.removeTask(state.offlineActiveDownloads, id)
                    else state.offlineActiveDownloads
                    state.copy(
                        offlineActiveDownloads = nextMap,
                        offlineMapDownloading = nextMap.isNotEmpty(),
                        offlineMapProgressPercent = OfflineMapStateReducer.averageProgressPercent(nextMap, 100),
                        offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_done, safeRequest.name),
                        offlineMapStatusIsError = false,
                    )
                }
                refreshRegions()
            },
            onError = { err ->
                val id = createdRegionId
                val friendly = OfflineMapErrorClassifier.formatActionableMessage(err)
                uiState.update { state ->
                    val nextMap = if (id != null) OfflineMapStateReducer.removeTask(state.offlineActiveDownloads, id)
                    else state.offlineActiveDownloads
                    state.copy(
                        offlineActiveDownloads = nextMap,
                        offlineMapDownloading = nextMap.isNotEmpty(),
                        offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_err_hint, safeRequest.name, friendly),
                        offlineMapStatusIsError = true,
                    )
                }
            },
        )
    }

    fun pauseRegion(regionId: Long) {
        val taskName = uiState.value.offlineActiveDownloads[regionId]?.name
            ?: com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_region_fallback)
        offlineMapManager.pauseRegion(regionId)
        uiState.update { state ->
            val nextMap = OfflineMapStateReducer.removeTask(state.offlineActiveDownloads, regionId)
            state.copy(
                offlineActiveDownloads = nextMap,
                offlineMapDownloading = nextMap.isNotEmpty(),
                offlineMapProgressPercent = OfflineMapStateReducer.averageProgressPercent(nextMap),
                offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_paused_one, taskName),
                offlineMapStatusIsError = false,
            )
        }
        refreshRegions()
    }

    fun pauseAllDownloads() {
        offlineMapManager.pauseActiveDownload()
        uiState.update {
            it.copy(
                offlineActiveDownloads = emptyMap(),
                offlineMapDownloading = false,
                offlineMapProgressPercent = 0,
                offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_paused_all),
                offlineMapStatusIsError = false,
            )
        }
        refreshRegions()
    }

    fun resumeRegion(regionId: Long) {
        if (uiState.value.offlineActiveDownloads.containsKey(regionId)) return
        val regionName = uiState.value.offlineRegions.firstOrNull { it.id == regionId }?.name
            ?: com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_offline_region_fallback)
        uiState.update { state ->
            val nextMap = OfflineMapStateReducer.upsertTask(
                state.offlineActiveDownloads,
                OfflineDownloadTaskState(regionId = regionId, name = regionName),
            )
            state.copy(
                offlineActiveDownloads = nextMap,
                offlineMapDownloading = true,
                offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_resuming, regionName),
                offlineMapStatusIsError = false,
            )
        }
        var trackedId = regionId
        offlineMapManager.resumeRegion(
            regionId = regionId,
            onRegionIdMigrated = { newId ->
                val oldId = trackedId
                trackedId = newId
                uiState.update { state ->
                    state.copy(
                        offlineActiveDownloads = OfflineMapStateReducer.migrateTaskId(
                            state.offlineActiveDownloads, oldId, newId, regionName,
                        ),
                    )
                }
                refreshRegions()
            },
            onProgress = { percent, completed, required ->
                uiState.update { state ->
                    val nextMap = OfflineMapStateReducer.upsertTask(
                        state.offlineActiveDownloads,
                        OfflineDownloadTaskState(trackedId, regionName, percent, completed, required),
                    )
                    state.copy(
                        offlineActiveDownloads = nextMap,
                        offlineMapDownloading = true,
                        offlineMapProgressPercent = OfflineMapStateReducer.averageProgressPercent(nextMap),
                        offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(
                            app,
                            com.gogogo.appgo.R.string.omc_progress,
                            nextMap.size,
                            regionName,
                            percent,
                            completed,
                            required,
                        ),
                        offlineMapStatusIsError = false,
                    )
                }
            },
            onComplete = {
                uiState.update { state ->
                    val nextMap = OfflineMapStateReducer.removeTask(state.offlineActiveDownloads, trackedId)
                    state.copy(
                        offlineActiveDownloads = nextMap,
                        offlineMapDownloading = nextMap.isNotEmpty(),
                        offlineMapProgressPercent = OfflineMapStateReducer.averageProgressPercent(nextMap, 100),
                        offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_resume_done, regionName),
                        offlineMapStatusIsError = false,
                    )
                }
                refreshRegions()
            },
            onError = { err ->
                val friendly = OfflineMapErrorClassifier.formatActionableMessage(err)
                uiState.update { state ->
                    val nextMap = OfflineMapStateReducer.removeTask(state.offlineActiveDownloads, trackedId)
                    state.copy(
                        offlineActiveDownloads = nextMap,
                        offlineMapDownloading = nextMap.isNotEmpty(),
                        offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_resume_fail, regionName, friendly),
                        offlineMapStatusIsError = true,
                    )
                }
                refreshRegions()
            },
        )
    }

    fun downloadCorridorForReferenceRoute(
        paddingKm: Double = 2.0,
        minZoom: Int = 10,
        maxZoom: Int = 15,
    ) {
        val state = uiState.value
        val points = state.referenceRoutePoints
        val fallbackRoute = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_ref_route_fallback)
        val routeName = state.referenceRouteFileName?.removeSuffix(".gpx")?.removeSuffix(".kml")?.trim()
            ?.ifBlank { fallbackRoute } ?: fallbackRoute
        val bounds = com.gogogo.appgo.data.OfflineMapEstimator.boundsForTrack(points, paddingKm = paddingKm)
        if (bounds == null) {
            uiState.update {
                it.copy(
                    offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_corridor_empty),
                    offlineMapStatusIsError = true,
                )
            }
            return
        }
        downloadRegion(
            OfflineDownloadRequest(
                name = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_corridor_prefix, routeName.take(18)),
                centerLat = bounds.centerLat,
                centerLon = bounds.centerLon,
                radiusKm = bounds.approxRadiusKm(),
                minZoom = minZoom,
                maxZoom = maxZoom,
                basemap = com.gogogo.appgo.data.OfflineBasemapOption.OPENTOPO_HIKING,
                customBounds = bounds,
            )
        )
    }

    fun renameRegion(regionId: Long, newName: String) {
        offlineMapManager.renameRegion(
            regionId = regionId,
            newName = newName,
            onDone = {
                uiState.update {
                    it.copy(
                        offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_renamed, newName.trim()),
                        offlineMapStatusIsError = false,
                    )
                }
                refreshRegions()
            },
            onError = { err ->
                uiState.update {
                    it.copy(
                        offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_rename_fail, err),
                        offlineMapStatusIsError = true,
                    )
                }
            },
        )
    }

    fun deleteRegion(regionId: Long) {
        offlineMapManager.deleteRegion(
            regionId = regionId,
            onDone = {
                OfflineElevationCache.delete(app, regionId)
                uiState.update {
                    it.copy(
                        offlineRegionElevations = it.offlineRegionElevations - regionId,
                        offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_deleted),
                        offlineMapStatusIsError = false,
                    )
                }
                refreshRegions()
            },
            onError = { err ->
                uiState.update {
                    it.copy(
                        offlineMapStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.omc_delete_fail, err),
                        offlineMapStatusIsError = true,
                    )
                }
            },
        )
    }
}
