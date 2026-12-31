package com.gogogo.appgo.ui.coordinator

import androidx.core.content.edit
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
                    locationCachePrefs.edit { putString(item.name, resolved) }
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

    private fun s(resId: Int, vararg args: Any): String =
        com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, resId, *args)

    fun selectFile(fileName: String) {
        scope.launch {
            val count = gpsLogRepository.countTrackPoints(fileName)
            uiState.update {
                it.copy(
                    gpsLogSelectedFile = fileName,
                    historyStatus = s(com.gogogo.appgo.R.string.th_selected, fileName, count),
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
                            historyStatus = s(com.gogogo.appgo.R.string.th_preview_loaded, fileName, detail.points.size),
                            historyStatusIsError = false,
                        )
                    }
                }
                .onFailure { err ->
                    uiState.update {
                        it.copy(
                            gpsLogDetailLoading = false,
                            historyStatus = s(com.gogogo.appgo.R.string.th_parse_fail, err.message ?: s(com.gogogo.appgo.R.string.coord_err_format)),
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
                        historyStatus = s(com.gogogo.appgo.R.string.th_wp_updated, newName.trim().ifBlank { updatedWpts[waypointIndex].name }),
                        historyStatusIsError = false,
                    )
                }
                openDetail(fileName)
            }.onFailure { err ->
                uiState.update {
                    it.copy(
                        historyStatus = s(com.gogogo.appgo.R.string.th_wp_update_fail, err.message ?: s(com.gogogo.appgo.R.string.coord_err_write)),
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
                        historyStatus = s(com.gogogo.appgo.R.string.th_wp_deleted, targetName),
                        historyStatusIsError = false,
                    )
                }
                openDetail(fileName)
            }.onFailure { err ->
                uiState.update {
                    it.copy(
                        historyStatus = s(com.gogogo.appgo.R.string.th_wp_delete_fail, err.message ?: s(com.gogogo.appgo.R.string.coord_err_write)),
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
                it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_clean_ok), historyStatusIsError = false)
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
                    append(s(com.gogogo.appgo.R.string.th_clean_summary, cleanResult.removedSpikes, cleanResult.removedDuplicates))
                    if (cleanResult.repairedAltitudeSpikes > 0) {
                        append(s(com.gogogo.appgo.R.string.th_clean_alt_suffix, cleanResult.repairedAltitudeSpikes))
                    }
                    append(s(com.gogogo.appgo.R.string.th_clean_remain, remaining))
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
                    it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_clean_fail, err.message ?: s(com.gogogo.appgo.R.string.coord_err_write)), historyStatusIsError = true)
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
            uiState.update { it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_trim_too_short), historyStatusIsError = true) }
            return
        }
        val baseName = fileName.removeSuffix(".gpx") + s(com.gogogo.appgo.R.string.th_trim_suffix)
        scope.launch {
            gpsLogRepository.saveTrackAsNewFile(
                desiredName = baseName,
                trackName = s(com.gogogo.appgo.R.string.th_trim_label, currentDetail.trackName),
                points = edited.points,
                waypoints = edited.waypoints,
            ).onSuccess { newName ->
                uiState.update {
                    it.copy(
                        historyStatus = s(com.gogogo.appgo.R.string.th_trim_saved, newName, edited.points.size),
                        historyStatusIsError = false,
                    )
                }
                refreshFiles()
                openDetail(newName)
            }.onFailure { err ->
                uiState.update {
                    it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_trim_fail, err.message ?: s(com.gogogo.appgo.R.string.coord_err_write)), historyStatusIsError = true)
                }
            }
        }
    }

    fun mergeTracks(fileNames: List<String>, mergedNameInput: String) {
        if (fileNames.size < 2) {
            uiState.update { it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_merge_need_two), historyStatusIsError = true) }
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
                uiState.update { it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_merge_empty), historyStatusIsError = true) }
                return@launch
            }
            val defaultName = s(com.gogogo.appgo.R.string.hist_merge_prefix, java.time.LocalDate.now().toString().replace("-", ""))
            val desired = mergedNameInput.trim().ifBlank { defaultName }
            gpsLogRepository.saveTrackAsNewFile(
                desiredName = desired,
                trackName = desired,
                points = merged.points,
                waypoints = merged.waypoints,
            ).onSuccess { newName ->
                uiState.update {
                    it.copy(
                        historyStatus = s(com.gogogo.appgo.R.string.th_merge_done, loaded.size, newName, merged.points.size, merged.waypoints.size),
                        historyStatusIsError = false,
                    )
                }
                refreshFiles()
            }.onFailure { err ->
                uiState.update {
                    it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_merge_fail, err.message ?: s(com.gogogo.appgo.R.string.coord_err_write)), historyStatusIsError = true)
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
                val chooser = Intent.createChooser(sendIntent, s(com.gogogo.appgo.R.string.th_poster_chooser)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                app.startActivity(chooser)
                pngFile.name
            }.onSuccess { posterName ->
                uiState.update {
                    it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_poster_ok, posterName), historyStatusIsError = false)
                }
            }.onFailure { err ->
                uiState.update {
                    it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_poster_fail, err.message ?: s(com.gogogo.appgo.R.string.coord_err_unknown)), historyStatusIsError = true)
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
                        locationCachePrefs.edit { remove(oldName); putString(newName, cached) }
                    }
                    uiState.update {
                        it.copy(
                            historyStatus = if (newName == oldName) s(com.gogogo.appgo.R.string.th_rename_same) else s(com.gogogo.appgo.R.string.th_rename_ok, oldName, newName),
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
                        it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_rename_fail, throwable.message ?: s(com.gogogo.appgo.R.string.coord_err_unknown)), historyStatusIsError = true)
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
                    locationCachePrefs.edit { remove(fileName) }
                    val wasCurrent = uiState.value.gpsLogCurrentFile == fileName
                    val wasRef = uiState.value.referenceRouteFileName == fileName
                    if (wasCurrent) {
                        GpsRecordingSession.resetStatus()
                    }
                    uiState.update {
                        it.copy(
                            historyStatus = s(com.gogogo.appgo.R.string.th_delete_ok, fileName),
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
                        it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_delete_fail, throwable.message ?: s(com.gogogo.appgo.R.string.coord_err_unknown)), historyStatusIsError = true)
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
                        val chooser = Intent.createChooser(sendIntent, s(com.gogogo.appgo.R.string.th_share_chooser)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        app.startActivity(chooser)
                    }.onFailure { err ->
                        uiState.update {
                            it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_share_fail, err.message ?: s(com.gogogo.appgo.R.string.th_share_err_panel)), historyStatusIsError = true)
                        }
                    }
                }
                .onFailure { err ->
                    uiState.update {
                        it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_share_fail, err.message ?: s(com.gogogo.appgo.R.string.th_share_err_missing)), historyStatusIsError = true)
                    }
                }
        }
    }

    fun exportFile(fileName: String) {
        scope.launch {
            gpsLogRepository.exportToInternal(fileName)
                .onSuccess { target ->
                    uiState.update {
                        it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_export_internal_ok, target.absolutePath), historyStatusIsError = false)
                    }
                }
                .onFailure { throwable ->
                    uiState.update {
                        it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_export_fail, throwable.message ?: s(com.gogogo.appgo.R.string.coord_err_unknown)), historyStatusIsError = true)
                    }
                }
        }
    }

    fun exportFileToUri(fileName: String, uri: Uri) {
        scope.launch {
            val streamResult = withContext(Dispatchers.IO) {
                runCatching { app.contentResolver.openOutputStream(uri) ?: error(s(com.gogogo.appgo.R.string.th_export_err_open)) }
            }
            streamResult.fold(
                onSuccess = { out ->
                    gpsLogRepository.exportToStream(fileName, out)
                        .onSuccess {
                            uiState.update {
                                it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_export_ok, fileName), historyStatusIsError = false)
                            }
                        }
                        .onFailure { err ->
                            uiState.update {
                                it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_export_fail, err.message ?: s(com.gogogo.appgo.R.string.coord_err_unknown)), historyStatusIsError = true)
                            }
                        }
                },
                onFailure = { err ->
                    uiState.update {
                        it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_export_fail, err.message ?: s(com.gogogo.appgo.R.string.th_export_err_write)), historyStatusIsError = true)
                    }
                },
            )
        }
    }

    fun importFileFromUri(uri: Uri, convertGcj02ToWgs84: Boolean = false) {
        scope.launch {
            val name = withContext(Dispatchers.IO) { queryDisplayName(uri) ?: "imported.gpx" }
            val streamResult = withContext(Dispatchers.IO) {
                runCatching { app.contentResolver.openInputStream(uri) ?: error(s(com.gogogo.appgo.R.string.th_import_err_read)) }
            }
            streamResult.fold(
                onSuccess = { input ->
                    gpsLogRepository.importFromStream(name, input, convertGcj02ToWgs84)
                        .onSuccess { result ->
                            val convTag = if (result.convertedFromGcj02) s(com.gogogo.appgo.R.string.th_import_gcj_tag) else ""
                            uiState.update {
                                it.copy(
                                    historyStatus = s(com.gogogo.appgo.R.string.th_import_ok, result.importFormat.label, convTag, result.fileItem.name, result.pointCount),
                                    historyStatusIsError = false,
                                    gpsLogSelectedFile = result.fileItem.name,
                                )
                            }
                            refreshFiles()
                        }
                        .onFailure { err ->
                            uiState.update {
                                it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_import_fail, err.message ?: s(com.gogogo.appgo.R.string.coord_err_unknown)), historyStatusIsError = true)
                            }
                        }
                },
                onFailure = { err ->
                    uiState.update {
                        it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_import_fail, err.message ?: s(com.gogogo.appgo.R.string.coord_err_unknown)), historyStatusIsError = true)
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
                    val convTag = if (result.convertedFromGcj02) s(com.gogogo.appgo.R.string.th_import_gcj_tag) else ""
                    uiState.update {
                        it.copy(
                            historyStatus = s(com.gogogo.appgo.R.string.th_import_ok, result.importFormat.label, convTag, result.fileItem.name, result.pointCount),
                            historyStatusIsError = false,
                            gpsLogSelectedFile = result.fileItem.name,
                        )
                    }
                    refreshFiles()
                }
                .onFailure { throwable ->
                    uiState.update {
                        it.copy(historyStatus = s(com.gogogo.appgo.R.string.th_import_fail, throwable.message ?: s(com.gogogo.appgo.R.string.coord_err_unknown)), historyStatusIsError = true)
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
