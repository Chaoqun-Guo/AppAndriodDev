package com.gogogo.appgo.ui.coordinator

import android.app.Application
import android.location.Location
import com.gogogo.appgo.data.GpsLogRepository
import com.gogogo.appgo.model.GpsLogMode
import com.gogogo.appgo.model.GpsRecordStep
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.WaypointCategory
import com.gogogo.appgo.service.GpsRecordingService
import com.gogogo.appgo.service.GpsRecordingSession
import com.gogogo.appgo.ui.AppUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Coordinates GPX recording session lifecycle (file creation, manual point logging,
 * foreground service start/stop/finish, waypoint pinning, and power-saving sampling).
 */
class RecordingControlCoordinator(
    private val app: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<AppUiState>,
    private val gpsLogRepository: GpsLogRepository,
    private val latestLocationProvider: () -> Location?,
    private val latestPressureProvider: () -> Float?,
    private val isBarometerFresh: (Long) -> Boolean,
    private val hasLocationPermission: () -> Boolean,
    private val onRefreshFiles: () -> Unit,
) {
    fun enterRecordMode(mode: GpsLogMode) {
        val state = uiState.value
        val hasInputName = state.gpsLogFileName.isNotBlank()
        val targetStep = if (mode == GpsLogMode.MANUAL) {
            GpsRecordStep.MANUAL_RUNNING
        } else {
            GpsRecordStep.AUTO_SETUP
        }
        uiState.update { it.copy(gpsLogMode = mode) }

        if (state.gpsLogCurrentFile != null && !hasInputName) {
            uiState.update { it.copy(gpsRecordStep = targetStep) }
            return
        }
        if (state.gpsLogCurrentFile != null && hasInputName &&
            GpsLogRepository.normalizeGpxFileName(state.gpsLogFileName) == state.gpsLogCurrentFile
        ) {
            uiState.update { it.copy(gpsRecordStep = targetStep) }
            return
        }
        if (!hasInputName) {
            uiState.update {
                it.copy(
                    gpsLogStatus = "请先输入记录名称并创建文件",
                    gpsLogStatusIsError = true,
                )
            }
            return
        }

        scope.launch {
            val fileName = ensureActiveGpsFileCreated()
            if (fileName != null) {
                uiState.update { it.copy(gpsRecordStep = targetStep) }
            }
        }
    }

    fun createGpsLogFile() {
        val state = uiState.value
        if (state.gpsLogFileName.isBlank()) {
            uiState.update {
                it.copy(
                    gpsLogStatus = "请先输入记录名称",
                    gpsLogStatusIsError = true,
                )
            }
            return
        }
        scope.launch { ensureActiveGpsFileCreated() }
    }

    fun appendManualGpsPoint() {
        val location = latestLocationProvider()
        if (location == null) {
            uiState.update {
                it.copy(
                    gpsLogStatus = if (hasLocationPermission()) {
                        "当前无定位信号，请移至开阔处重试"
                    } else {
                        "缺少位置权限，请先授权"
                    },
                    gpsLogStatusIsError = true,
                )
            }
            return
        }
        scope.launch {
            val fileName = uiState.value.gpsLogCurrentFile ?: ensureActiveGpsFileCreated() ?: return@launch
            appendTrackPointToGpx(fileName, location)
        }
    }

    fun toggleAutoGpsRecording() {
        if (uiState.value.gpsLogAutoRunning) stopAutoGpsRecording() else startAutoGpsRecording()
    }

    fun startAutoGpsRecording() {
        if (uiState.value.gpsLogAutoRunning || GpsRecordingSession.state.value.isRunning) {
            uiState.update { it.copy(gpsRecordStep = GpsRecordStep.AUTO_RUNNING) }
            return
        }
        if (!hasLocationPermission()) {
            uiState.update {
                it.copy(
                    gpsLogStatus = "缺少位置权限，请先授予位置权限后再开始自动记录",
                    gpsLogStatusIsError = true,
                )
            }
            return
        }
        scope.launch {
            val fileName = uiState.value.gpsLogCurrentFile ?: ensureActiveGpsFileCreated() ?: return@launch
            val periodSeconds = uiState.value.gpsLogPeriodSeconds.coerceIn(5, 3600)
            val frequency = uiState.value.gpsLogFrequencyPerPeriod.coerceIn(1, 20)
            val initialPoints = uiState.value.gpsLogPointCount

            GpsRecordingService.start(
                context = app,
                fileName = fileName,
                periodSeconds = periodSeconds,
                frequencyPerPeriod = frequency,
                initialPointCount = initialPoints,
            )
            uiState.update {
                it.copy(
                    gpsLogAutoRunning = true,
                    gpsRecordStep = GpsRecordStep.AUTO_RUNNING,
                    gpsLogMode = GpsLogMode.AUTO,
                    gpsLogCurrentFile = fileName,
                    gpsLogStatus = "正在启动后台记录服务...",
                    gpsLogStatusIsError = false,
                )
            }
        }
    }

    fun stopAutoGpsRecording() {
        GpsRecordingService.stop(app)
        uiState.update {
            it.copy(
                gpsLogAutoRunning = false,
                gpsLogStatus = "自动记录已停止",
                gpsLogStatusIsError = false,
            )
        }
    }

    fun finishGpsRecording() {
        GpsRecordingService.clearActiveMarker(app)
        val wasRunning = uiState.value.gpsLogAutoRunning || GpsRecordingSession.state.value.isRunning
        if (wasRunning) {
            GpsRecordingService.stop(app)
        }
        GpsRecordingSession.resetStatus()
        onRefreshFiles()
        uiState.update {
            it.copy(
                gpsLogAutoRunning = false,
                gpsLogStatus = "记录已结束并保存",
                gpsLogStatusIsError = false,
                gpsLogCurrentFile = null,
                gpsLogFileName = "",
                gpsLogPointCount = 0,
                gpsLogLivePoints = emptyList(),
                gpsLogLiveWaypoints = emptyList(),
                gpsLogMode = GpsLogMode.MANUAL,
                gpsRecordStep = GpsRecordStep.SELECT_MODE,
            )
        }
    }

    fun enablePowerSavingSampling() {
        uiState.update {
            it.copy(
                gpsLogPeriodSeconds = 5,
                gpsLogFrequencyPerPeriod = 1,
                gpsLogStatus = "已切换省电采样模式（5秒/次）",
                gpsLogStatusIsError = false,
            )
        }
        val state = uiState.value
        if (state.gpsLogAutoRunning && state.gpsLogCurrentFile != null) {
            GpsRecordingService.start(
                context = app,
                fileName = state.gpsLogCurrentFile,
                periodSeconds = 5,
                frequencyPerPeriod = 1,
                initialPointCount = state.gpsLogPointCount,
            )
        }
    }

    fun addGpsWaypoint(
        category: WaypointCategory,
        nameInput: String,
        noteInput: String,
        photoFileName: String? = null,
    ) {
        val loc = latestLocationProvider()
        if (loc == null) {
            uiState.update {
                it.copy(
                    gpsLogStatus = "当前无定位信号，无法标记航点",
                    gpsLogStatusIsError = true,
                )
            }
            return
        }
        scope.launch {
            val fileName = uiState.value.gpsLogCurrentFile ?: ensureActiveGpsFileCreated() ?: return@launch
            val state = uiState.value
            val alt = when {
                state.hasAltitudeData && state.currentAltitude.isFinite() && kotlin.math.abs(state.currentAltitude) > 0.05 ->
                    state.currentAltitude
                loc.hasAltitude() && loc.altitude.isFinite() && kotlin.math.abs(loc.altitude) > 0.05 ->
                    loc.altitude
                else -> null
            }
            val waypoint = GpsWaypoint(
                name = nameInput.trim().ifBlank { category.label },
                category = category,
                note = noteInput.trim(),
                latitude = loc.latitude,
                longitude = loc.longitude,
                altitudeMeters = alt,
                timestampMillis = System.currentTimeMillis(),
                photoFileName = photoFileName,
            )
            gpsLogRepository.appendWaypoint(fileName, waypoint)
                .onSuccess {
                    uiState.update {
                        it.copy(
                            gpsLogLiveWaypoints = it.gpsLogLiveWaypoints + waypoint,
                            gpsLogStatus = "已标记航点「${waypoint.name}」（${category.label}）",
                            gpsLogStatusIsError = false,
                        )
                    }
                }
                .onFailure { err ->
                    uiState.update {
                        it.copy(
                            gpsLogStatus = "标记航点失败: ${err.message ?: "写入异常"}",
                            gpsLogStatusIsError = true,
                        )
                    }
                }
        }
    }

    private suspend fun ensureActiveGpsFileCreated(): String? {
        val state = uiState.value
        val result = gpsLogRepository.createFile(
            fileNameInput = state.gpsLogFileName,
            dateTime = state.gpsLogDateTime,
            ensureUnique = true,
        )
        return result.fold(
            onSuccess = { created ->
                val existingDetail = if (created.alreadyExisted) {
                    gpsLogRepository.readFileDetail(created.fileItem.name).getOrNull()
                } else null
                uiState.update {
                    it.copy(
                        gpsLogCurrentFile = created.fileItem.name,
                        gpsLogSelectedFile = created.fileItem.name,
                        gpsLogPointCount = created.pointCount,
                        gpsLogLivePoints = existingDetail?.points ?: emptyList(),
                        gpsLogLiveWaypoints = existingDetail?.waypoints ?: emptyList(),
                        gpsLogStatus = if (created.alreadyExisted) {
                            "已打开已有文件: ${created.fileItem.name}（已有 ${created.pointCount} 点）"
                        } else {
                            "已创建 GPX 文件: ${created.fileItem.name}"
                        },
                        gpsLogStatusIsError = false,
                    )
                }
                onRefreshFiles()
                created.fileItem.name
            },
            onFailure = { err ->
                uiState.update {
                    it.copy(
                        gpsLogStatus = "创建失败: ${err.message ?: "未知错误"}",
                        gpsLogStatusIsError = true,
                    )
                }
                null
            },
        )
    }

    private suspend fun appendTrackPointToGpx(fileName: String, location: Location) {
        val now = System.currentTimeMillis()
        val state = uiState.value
        val baroFresh = isBarometerFresh(now)
        // Prefer calibrated/smoothed altitude over raw GPS fixes (which may report 0.0m or -180m indoors)
        val altitude = when {
            state.hasAltitudeData && state.currentAltitude.isFinite() && kotlin.math.abs(state.currentAltitude) > 0.05 ->
                state.currentAltitude
            location.hasAltitude() && location.altitude.isFinite() && kotlin.math.abs(location.altitude) > 0.05 ->
                location.altitude
            else -> null
        }
        val speed = if (location.hasSpeed()) location.speed.toDouble() else null
        val point = GpsTrackPoint(
            latitude = location.latitude,
            longitude = location.longitude,
            altitudeMeters = altitude,
            timestampMillis = location.time.takeIf { it > 0 } ?: now,
            speedMps = speed,
            pressureHpa = if (baroFresh) latestPressureProvider() else null,
            heartRateBpm = state.currentHeartRate,
        )
        gpsLogRepository.appendTrackPoint(fileName, point)
            .onSuccess {
                uiState.update {
                    val nextCount = it.gpsLogPointCount + 1
                    it.copy(
                        gpsLogPointCount = nextCount,
                        gpsLogLivePoints = it.gpsLogLivePoints + point,
                        gpsLogStatus = "已记录点 #$nextCount (${String.format(Locale.US, "%.6f", location.latitude)}, ${String.format(Locale.US, "%.6f", location.longitude)})",
                        gpsLogStatusIsError = false,
                    )
                }
            }
            .onFailure { err ->
                uiState.update {
                    it.copy(
                        gpsLogStatus = "写入失败: ${err.message ?: "GPX 结构异常"}",
                        gpsLogStatusIsError = true,
                    )
                }
            }
    }
}
