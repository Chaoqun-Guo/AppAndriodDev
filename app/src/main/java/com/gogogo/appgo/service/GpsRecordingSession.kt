package com.gogogo.appgo.service

import com.gogogo.appgo.model.GpsTrackPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class GpsRecordingSessionState(
    val isRunning: Boolean = false,
    val isAutoPaused: Boolean = false,
    val fileName: String? = null,
    val pointCount: Int = 0,
    val periodSeconds: Int = 60,
    val frequencyPerPeriod: Int = 1,
    val statusMessage: String = "",
    val isError: Boolean = false,
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
    val lastAltitudeMeters: Double? = null,
    val lastRecordedPoint: GpsTrackPoint? = null,
    // Shared navigation & safety state for background alerting
    val referenceRouteFileName: String? = null,
    val referenceRoutePoints: List<GpsTrackPoint> = emptyList(),
    val offRouteThresholdMeters: Int = 20,
    val offRouteAlertEnabled: Boolean = true,
    val offRouteDistanceMeters: Double? = null,
    val isOffRoute: Boolean = false,
    val navSummary: String? = null,
    val batteryPercent: Int? = null,
    val lowBatteryWarning: Boolean = false,
    val recordingStartMillis: Long? = null,
    val recordingStartBatteryPercent: Int? = null,
    val voiceMilestonesEnabled: Boolean = false,
    val currentHeartRateBpm: Int? = null,
    val seaLevelPressureHpa: Float? = null,
    val barometricOffsetMeters: Double? = null,
)

/**
 * Shared in-process state bridge between GpsRecordingService and AppViewModel.
 */
object GpsRecordingSession {
    private val _state = MutableStateFlow(GpsRecordingSessionState())
    val state: StateFlow<GpsRecordingSessionState> = _state.asStateFlow()

    fun update(transform: (GpsRecordingSessionState) -> GpsRecordingSessionState) {
        _state.update(transform)
    }

    fun resetStatus() {
        _state.update { it.copy(statusMessage = "", isError = false) }
    }
}
