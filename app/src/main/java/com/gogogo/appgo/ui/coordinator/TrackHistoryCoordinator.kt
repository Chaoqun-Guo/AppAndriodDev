package com.gogogo.appgo.ui.coordinator

import android.app.Application
import android.content.ClipData
import android.content.Intent
import android.content.SharedPreferences
import android.location.Location
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.gogogo.appgo.data.GpsLogRepository
import com.gogogo.appgo.data.GpxTrackDetail
import com.gogogo.appgo.data.TrackPosterRenderer
import com.gogogo.appgo.domain.navigation.TrackCleaner
import com.gogogo.appgo.domain.navigation.TrackEditor
import com.gogogo.appgo.model.GpsLogFileItem
import com.gogogo.appgo.model.GpsRecordStep
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.WaypointCategory
import com.gogogo.appgo.service.GpsRecordingSession
import com.gogogo.appgo.ui.AppUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Domain coordinator encapsulating GPX/KML/GeoJSON history file management:
 * listing, summary analytics, reverse-geocoding start locations, preview detail,
 * clean/trim/merge editing, offline poster sharing, rename/delete (with full
 * reference-route state-loop cleanup), export, and import.
 */
class TrackHistoryCoordinator(
    private val app: Application,
    private val scope: CoroutineScope,
    private val gpsLogRepository: GpsLogRepository,
    private val locationCachePrefs: SharedPreferences,
    private val uiState: MutableStateFlow<AppUiState>,
    private val resolveAddressText: suspend (Location) -> String,
    private val stopAutoRecordingIfActive: () -> Unit,
    private val syncOffRouteSettings: () -> Unit,
) {

    fun refreshFiles() {
        scope.launch {
            val rawFiles = gpsLogRepository.listFiles()
            val filesWithCache = rawFiles.map { item ->
                val cached = locationCachePrefs.getString(item.name, null)
                val fallback = if (item.startLatitude != null && item.startLongitude != null) {
                    "${"%.4f".format(Locale.US, item.startLatitude)}, ${"%.4f".format(Locale.US, item.startLongitude)}"
                } else ""
                item.copy(locationLabel = cached?.takeIf { it.isNotBlank() } ?: fallback)
            }
            uiState.update { state ->
                val selected = when {
                    state.gpsLogSelectedFile != null && filesWithCache.any { it.name == state.gpsLogSelectedFile } -> state.gpsLogSelectedFile
                    else -> filesWithCache.firstOrNull()?.name
                }
                val active = state.gpsLogCurrentFile?.takeIf { cur -> filesWithCache.any { it.name == cur } }
                state.copy(
                    gpsLogFiles = filesWithCache,
                    gpsLogSelectedFile = selected,
                    gpsLogCurrentFile = active,
                )
            }
            resolveMissingLocations(rawFiles)
            computeFileSummaries(rawFiles)
        }
    }

    private fun computeFileSummaries(files: List<GpsLogFileItem>) {
        if (files.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            val summaries = mutableMapOf<String, Triple<Double, Double, Long>>()
            files.forEach { item ->
                gpsLogRepository.readFileDetail(item.name).onSuccess { detail ->
                    summaries[item.name] = Triple(
                        detail.totalDistanceMeters,
                        detail.elevationGainMeters,
                        detail.durationSeconds,
                    )
                }
            }
            if (summaries.isNotEmpty()) {
                uiState.update { state ->
                    state.copy(
                        gpsLogFiles = state.gpsLogFiles.map { f ->
                            val s = summaries[f.name]
                            if (s != null) {
                                f.copy(
                                    totalDistanceMeters = s.first,
                                    totalElevationGainMeters = s.second,
                                    durationSeconds = s.third,
                                )
                            } else f
                        }
                    )
                }
            }
        }
    }

    private fun resolveMissingLocations(files: List<GpsLogFileItem>) {
        val pending = files.filter { item ->
            item.startLatitude != null &&
                item.startLongitude != null &&
                locationCachePrefs.getString(item.name, null).isNullOrBlank()
        }
        if (pending.isEmpty()) return

        scope.launch(Dispatchers.IO) {
            pending.forEach { item ->
                val lat = item.startLatitude ?: return@forEach
                val lon = item.startLongitude ?: return@forEach
                val tempLocation = Location("gpx-start").apply {
                    latitude = lat
                    longitude = lon
                }
                val resolved = runCatching { resolveAddressText(tempLocation) }.getOrDefault("")
                if (resolved.isNotBlank()) {
                    locationCachePrefs.edit().putString(item.name, resolved).apply()
                    uiState.update { state ->
                        state.copy(
                            gpsLogFiles = state.gpsLogFiles.map { f ->
                                if (f.name == item.name) f.copy(locationLabel = resolved) else f
                            }
                        )
                    }
                }
            }
        }
    }

    fun selectFile(fileName: String) {
        scope.launch {
            val count = gpsLogRepository.countTrackPoints(fileName)
            uiState.update {
                it.copy(
                    gpsLogSelectedFile = fileName,
                    historyStatus = "已选中 $fileName（$count 个轨迹点）",
                    historyStatusIsError = false,
                )
            }
        }
    }

    fun openDetail(fileName: String) {
        uiState.update { it.copy(gpsLogSelectedFile = fileName, gpsLogDetailLoading = true) }
        scope.launch {
            gpsLogRepository.readFileDetail(fileName)
                .onSuccess { detail ->
                    uiState.update {
                        it.copy(
                            gpsLogDetail = detail,
                            gpsLogDetailLoading = false,
                            historyStatus = "已加载轨迹预览：$fileName（${detail.points.size} 点）",
                            historyStatusIsError = false,
                        )
                    }
                }
                .onFailure { err ->
                    uiState.update {
                        it.copy(
                            gpsLogDetailLoading = false,
                            historyStatus = "解析 GPX 失败: ${err.message ?: "格式异常"}",
                            historyStatusIsError = true,
                        )
                    }
                }
        }
    }

    fun closeDetail() {
        uiState.update { it.copy(gpsLogDetail = null, gpsLogDetailLoading = false) }
    }

    fun updateWaypoint(
        fileName: String,
        waypointIndex: Int,
        newName: String,
        newCategory: WaypointCategory,
        newNote: String,
    ) {
        val currentDetail = uiState.value.gpsLogDetail ?: return
        if (currentDetail.fileName != fileName) return
        if (waypointIndex !in currentDetail.waypoints.indices) return
        val updatedWpts = currentDetail.waypoints.mapIndexed { idx, wpt ->
            if (idx == waypointIndex) {
                wpt.copy(
                    name = newName.trim().ifBlank { wpt.name },
                    category = newCategory,
                    note = newNote.trim(),
                )
            } else wpt
        }
        scope.launch {
            gpsLogRepository.rewriteCleanedTrack(
                fileName = fileName,
                trackName = currentDetail.trackName,
                points = currentDetail.points,
                waypoints = updatedWpts,
            ).onSuccess {
                uiState.update {
                    it.copy(
                        historyStatus = "已更新航点「${newName.trim().ifBlank { updatedWpts[waypointIndex].name }}」",
                        historyStatusIsError = false,
                    )
                }
                openDetail(fileName)
            }.onFailure { err ->
                uiState.update {
                    it.copy(
                        historyStatus = "更新航点失败: ${err.message ?: "写入异常"}",
                        historyStatusIsError = true,
                    )
                }
            }
        }
    }

    fun deleteWaypoint(fileName: String, waypointIndex: Int) {
        val currentDetail = uiState.value.gpsLogDetail ?: return
        if (currentDetail.fileName != fileName) return
        if (waypointIndex !in currentDetail.waypoints.indices) return
        val targetName = currentDetail.waypoints[waypointIndex].name
        val remainingWpts = currentDetail.waypoints.filterIndexed { idx, _ -> idx != waypointIndex }
        scope.launch {
            gpsLogRepository.rewriteCleanedTrack(
                fileName = fileName,
                trackName = currentDetail.trackName,
                points = currentDetail.points,
                waypoints = remainingWpts,
            ).onSuccess {
                uiState.update {
                    it.copy(
                        historyStatus = "已删除航点「$targetName」",
                        historyStatusIsError = false,
                    )
                }
                openDetail(fileName)
            }.onFailure { err ->
                uiState.update {
                    it.copy(
                        historyStatus = "删除航点失败: ${err.message ?: "写入异常"}",
                        historyStatusIsError = true,
                    )
                }
            }
        }
    }

    fun cleanTrack(fileName: String) {
        val currentDetail = uiState.value.gpsLogDetail ?: return
        if (currentDetail.fileName != fileName) return
        val cleanResult = TrackCleaner.clean(currentDetail.points)
        if (!cleanResult.hasActionableFixes) {
            uiState.update {
                it.copy(historyStatus = "轨迹质量良好，未检测到漂移飞点、重复点或海拔毛刺", historyStatusIsError = false)
            }
            return
        }
        scope.launch {
            gpsLogRepository.rewriteCleanedTrack(
                fileName = fileName,
                trackName = currentDetail.trackName,
                points = cleanResult.cleanedPoints,
                waypoints = currentDetail.waypoints,
            ).onSuccess { remaining ->
                val summary = buildString {
                    append("已清理 ${cleanResult.removedSpikes} 个飞点、${cleanResult.removedDuplicates} 个重复点")
                    if (cleanResult.repairedAltitudeSpikes > 0) {
                        append("，并平滑修复 ${cleanResult.repairedAltitudeSpikes} 个海拔毛刺")
                    }
                    append("（保留 $remaining 点）")
                }
                uiState.update {
                    it.copy(
                        historyStatus = summary,
                        historyStatusIsError = false,
                    )
                }
                openDetail(fileName)
                refreshFiles()
            }.onFailure { err ->
                uiState.update {
                    it.copy(historyStatus = "清理失败: ${err.message ?: "写入异常"}", historyStatusIsError = true)
                }
            }
        }
    }

    fun trimTrack(fileName: String, startFraction: Float, endFraction: Float) {
        val currentDetail = uiState.value.gpsLogDetail ?: return
        if (currentDetail.fileName != fileName) return
        val edited = TrackEditor.trim(
            points = currentDetail.points,
            waypoints = currentDetail.waypoints,
            startFraction = startFraction,
            endFraction = endFraction,
        )
        if (edited.points.size < 2) {
            uiState.update { it.copy(historyStatus = "裁剪后轨迹点不足，请扩大范围", historyStatusIsError = true) }
            return
        }
        val baseName = fileName.removeSuffix(".gpx") + "_裁剪"
        scope.launch {
            gpsLogRepository.saveTrackAsNewFile(
                desiredName = baseName,
                trackName = "${currentDetail.trackName} (裁剪)",
                points = edited.points,
                waypoints = edited.waypoints,
            ).onSuccess { newName ->
                uiState.update {
                    it.copy(
                        historyStatus = "已保存裁剪副本：$newName（${edited.points.size} 点）",
                        historyStatusIsError = false,
                    )
                }
                refreshFiles()
                openDetail(newName)
            }.onFailure { err ->
                uiState.update {
                    it.copy(historyStatus = "裁剪保存失败: ${err.message ?: "写入异常"}", historyStatusIsError = true)
                }
            }
        }
    }

    fun mergeTracks(fileNames: List<String>, mergedNameInput: String) {
        if (fileNames.size < 2) {
            uiState.update { it.copy(historyStatus = "请至少选择 2 条轨迹进行合并", historyStatusIsError = true) }
            return
        }
        scope.launch {
            val loaded = mutableListOf<Pair<List<GpsTrackPoint>, List<GpsWaypoint>>>()
            fileNames.forEach { name ->
                gpsLogRepository.readFileDetail(name).onSuccess { detail ->
                    loaded.add(detail.points to detail.waypoints)
                }
            }
            val merged = TrackEditor.merge(loaded)
            if (merged.points.isEmpty()) {
                uiState.update { it.copy(historyStatus = "所选轨迹无有效坐标点，无法合并", historyStatusIsError = true) }
                return@launch
            }
            val defaultName = "合并_${java.time.LocalDate.now().toString().replace("-", "")}"
            val desired = mergedNameInput.trim().ifBlank { defaultName }
            gpsLogRepository.saveTrackAsNewFile(
                desiredName = desired,
                trackName = desired,
                points = merged.points,
                waypoints = merged.waypoints,
            ).onSuccess { newName ->
                uiState.update {
                    it.copy(
                        historyStatus = "已合并 ${loaded.size} 条轨迹 -> $newName（${merged.points.size} 点，${merged.waypoints.size} 航点）",
                        historyStatusIsError = false,
                    )
                }
                refreshFiles()
            }.onFailure { err ->
                uiState.update {
                    it.copy(historyStatus = "合并失败: ${err.message ?: "写入异常"}", historyStatusIsError = true)
                }
            }
        }
    }

    fun sharePoster(detail: GpxTrackDetail) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val locLabel = locationCachePrefs.getString(detail.fileName, "").orEmpty()
                val pngFile = TrackPosterRenderer.renderPosterPng(app, detail, locLabel)
                val authority = "${app.packageName}.fileprovider"
                val uri = FileProvider.getUriForFile(app, authority, pngFile)
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "${detail.trackName} · AppGo")
                    clipData = ClipData.newRawUri(pngFile.name, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(sendIntent, "分享轨迹海报").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                app.startActivity(chooser)
                pngFile.name
            }.onSuccess { posterName ->
                uiState.update {
                    it.copy(historyStatus = "已生成离线轨迹海报：$posterName", historyStatusIsError = false)
                }
            }.onFailure { err ->
                uiState.update {
                    it.copy(historyStatus = "生成海报失败: ${err.message ?: "未知错误"}", historyStatusIsError = true)
                }
            }
        }
    }

    fun renameFile(oldName: String, newNameInput: String) {
        scope.launch {
            gpsLogRepository.renameFile(oldName, newNameInput)
                .onSuccess { newName ->
                    val cached = locationCachePrefs.getString(oldName, null)
                    if (cached != null) {
                        locationCachePrefs.edit().remove(oldName).putString(newName, cached).apply()
                    }
                    uiState.update {
                        it.copy(
                            historyStatus = if (newName == oldName) "文件名未变化" else "重命名成功: $oldName -> $newName",
                            historyStatusIsError = false,
                            gpsLogCurrentFile = if (it.gpsLogCurrentFile == oldName) newName else it.gpsLogCurrentFile,
                            gpsLogSelectedFile = if (it.gpsLogSelectedFile == oldName) newName else it.gpsLogSelectedFile,
                            referenceRouteFileName = if (it.referenceRouteFileName == oldName) newName else it.referenceRouteFileName,
                            gpsLogDetail = if (it.gpsLogDetail?.fileName == oldName) {
                                it.gpsLogDetail?.copy(fileName = newName)
                            } else it.gpsLogDetail,
                        )
                    }
                    syncOffRouteSettings()
                    refreshFiles()
                }
                .onFailure { throwable ->
                    uiState.update {
                        it.copy(historyStatus = "重命名失败: ${throwable.message ?: "未知错误"}", historyStatusIsError = true)
                    }
                }
        }
    }

    fun deleteFile(fileName: String) {
        if (uiState.value.gpsLogCurrentFile == fileName && uiState.value.gpsLogAutoRunning) {
            stopAutoRecordingIfActive()
        }
        scope.launch {
            gpsLogRepository.deleteFile(fileName)
                .onSuccess {
                    locationCachePrefs.edit().remove(fileName).apply()
                    val wasCurrent = uiState.value.gpsLogCurrentFile == fileName
                    val wasRef = uiState.value.referenceRouteFileName == fileName
                    if (wasCurrent) {
                        GpsRecordingSession.resetStatus()
                    }
                    uiState.update {
                        it.copy(
                            historyStatus = "删除成功: $fileName",
                            historyStatusIsError = false,
                            gpsLogCurrentFile = if (wasCurrent) null else it.gpsLogCurrentFile,
                            gpsLogPointCount = if (wasCurrent) 0 else it.gpsLogPointCount,
                            gpsLogLivePoints = if (wasCurrent) emptyList() else it.gpsLogLivePoints,
                            gpsLogLiveWaypoints = if (wasCurrent) emptyList() else it.gpsLogLiveWaypoints,
                            gpsRecordStep = if (wasCurrent) GpsRecordStep.SELECT_MODE else it.gpsRecordStep,
                            gpsLogSelectedFile = if (it.gpsLogSelectedFile == fileName) null else it.gpsLogSelectedFile,
                            gpsLogDetail = if (it.gpsLogDetail?.fileName == fileName) null else it.gpsLogDetail,
                            referenceRouteFileName = if (wasRef) null else it.referenceRouteFileName,
                            referenceRoutePoints = if (wasRef) emptyList() else it.referenceRoutePoints,
                            referenceRouteWaypoints = if (wasRef) emptyList() else it.referenceRouteWaypoints,
                            routeProgress = if (wasRef) null else it.routeProgress,
                            trackBackActive = if (wasRef) false else it.trackBackActive,
                        )
                    }
                    if (wasRef) syncOffRouteSettings()
                    refreshFiles()
                }
                .onFailure { throwable ->
                    uiState.update {
                        it.copy(historyStatus = "删除失败: ${throwable.message ?: "未知错误"}", historyStatusIsError = true)
                    }
                }
        }
    }

    fun shareFile(fileName: String) {
        scope.launch {
            gpsLogRepository.resolveShareFile(fileName)
                .onSuccess { file ->
                    runCatching {
                        val authority = "${app.packageName}.fileprovider"
                        val uri = FileProvider.getUriForFile(app, authority, file)
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/gpx+xml"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_SUBJECT, file.name)
                            clipData = ClipData.newRawUri(file.name, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        val chooser = Intent.createChooser(sendIntent, "分享 GPX 轨迹").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        app.startActivity(chooser)
                    }.onFailure { err ->
                        uiState.update {
                            it.copy(historyStatus = "分享失败: ${err.message ?: "无法打开分享面板"}", historyStatusIsError = true)
                        }
                    }
                }
                .onFailure { err ->
                    uiState.update {
                        it.copy(historyStatus = "分享失败: ${err.message ?: "文件不存在"}", historyStatusIsError = true)
                    }
                }
        }
    }

    fun exportFile(fileName: String) {
        scope.launch {
            gpsLogRepository.exportToInternal(fileName)
                .onSuccess { target ->
                    uiState.update {
                        it.copy(historyStatus = "已导出至应用目录: ${target.absolutePath}", historyStatusIsError = false)
                    }
                }
                .onFailure { throwable ->
                    uiState.update {
                        it.copy(historyStatus = "导出失败: ${throwable.message ?: "未知错误"}", historyStatusIsError = true)
                    }
                }
        }
    }

    fun exportFileToUri(fileName: String, uri: Uri) {
        scope.launch {
            val streamResult = withContext(Dispatchers.IO) {
                runCatching { app.contentResolver.openOutputStream(uri) ?: error("无法打开导出目标") }
            }
            streamResult.fold(
                onSuccess = { out ->
                    gpsLogRepository.exportToStream(fileName, out)
                        .onSuccess {
                            uiState.update {
                                it.copy(historyStatus = "导出成功: $fileName", historyStatusIsError = false)
                            }
                        }
                        .onFailure { err ->
                            uiState.update {
                                it.copy(historyStatus = "导出失败: ${err.message ?: "未知错误"}", historyStatusIsError = true)
                            }
                        }
                },
                onFailure = { err ->
                    uiState.update {
                        it.copy(historyStatus = "导出失败: ${err.message ?: "无法写入所选位置"}", historyStatusIsError = true)
                    }
                },
            )
        }
    }

    fun importFileFromUri(uri: Uri, convertGcj02ToWgs84: Boolean = false) {
        scope.launch {
            val name = withContext(Dispatchers.IO) { queryDisplayName(uri) ?: "imported.gpx" }
            val streamResult = withContext(Dispatchers.IO) {
                runCatching { app.contentResolver.openInputStream(uri) ?: error("无法读取所选文件") }
            }
            streamResult.fold(
                onSuccess = { input ->
                    gpsLogRepository.importFromStream(name, input, convertGcj02ToWgs84)
                        .onSuccess { result ->
                            val convTag = if (result.convertedFromGcj02) " · 已转 WGS-84" else ""
                            uiState.update {
                                it.copy(
                                    historyStatus = "导入成功 (${result.importFormat.label}${convTag}): ${result.fileItem.name}（${result.pointCount} 个轨迹点）",
                                    historyStatusIsError = false,
                                    gpsLogSelectedFile = result.fileItem.name,
                                )
                            }
                            refreshFiles()
                        }
                        .onFailure { err ->
                            uiState.update {
                                it.copy(historyStatus = "导入失败: ${err.message ?: "未知错误"}", historyStatusIsError = true)
                            }
                        }
                },
                onFailure = { err ->
                    uiState.update {
                        it.copy(historyStatus = "导入失败: ${err.message ?: "未知错误"}", historyStatusIsError = true)
                    }
                },
            )
        }
    }

    fun importFileFromPath(convertGcj02ToWgs84: Boolean = false) {
        val path = uiState.value.gpsLogImportPath
        scope.launch {
            gpsLogRepository.importFromPath(path, convertGcj02ToWgs84)
                .onSuccess { result ->
                    val convTag = if (result.convertedFromGcj02) " · 已转 WGS-84" else ""
                    uiState.update {
                        it.copy(
                            historyStatus = "导入成功 (${result.importFormat.label}${convTag}): ${result.fileItem.name}（${result.pointCount} 个轨迹点）",
                            historyStatusIsError = false,
                            gpsLogSelectedFile = result.fileItem.name,
                        )
                    }
                    refreshFiles()
                }
                .onFailure { throwable ->
                    uiState.update {
                        it.copy(historyStatus = "导入失败: ${throwable.message ?: "未知错误"}", historyStatusIsError = true)
                    }
                }
        }
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
