package com.gogogo.appgo.ui

import com.gogogo.appgo.data.ElevationSummary
import com.gogogo.appgo.data.GpxTrackDetail
import com.gogogo.appgo.data.OfflineMapRegionItem
import com.gogogo.appgo.domain.navigation.RouteProgress
import com.gogogo.appgo.domain.navigation.SavedGpxPreset
import com.gogogo.appgo.domain.safety.BarometricTrend
import com.gogogo.appgo.domain.safety.TrackBackGuidance
import com.gogogo.appgo.domain.weather.WeatherLocationResult
import com.gogogo.appgo.model.AppSettings
import com.gogogo.appgo.model.ExerciseType
import com.gogogo.appgo.model.FavoriteWeatherLocation
import com.gogogo.appgo.model.GpsLogFileItem
import com.gogogo.appgo.model.GpsLogMode
import com.gogogo.appgo.model.GpsRecordStep
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.RegionWeatherEntry
import com.gogogo.appgo.model.SensorWorkStatus
import com.gogogo.appgo.model.UserProfile
import com.gogogo.appgo.model.WeatherDailyForecast
import com.gogogo.appgo.model.WeatherHourlyPoint
import com.gogogo.appgo.model.WeatherSnapshot
import com.gogogo.appgo.service.BleHeartRateState
import java.time.LocalDateTime

data class OfflineDownloadTaskState(
    val regionId: Long,
    val name: String,
    val percent: Int = 0,
    val completed: Long = 0L,
    val required: Long = 0L,
)

data class AppUiState(
    val selectedType: ExerciseType = ExerciseType.HIKING,
    val elapsedSeconds: Long = 0,
    val distanceMeters: Double = 0.0,
    val averagePaceSecondsPerKm: Int = 0,
    val currentAltitude: Double = 0.0,
    val hasAltitudeData: Boolean = false,
    val altitudeSourceLabel: String = "暂无数据",
    val totalElevationGain: Double = 0.0,
    val currentHeartRate: Int? = null,
    val currentSpeedMps: Double = 0.0,
    val movementDetected: Boolean = false,
    val azimuthDegree: Float = 0f,
    val magneticDeclinationDegrees: Float = 0f,
    val pitchDegree: Float = 0f,
    val rollDegree: Float = 0f,
    val currentLatitude: Double? = null,
    val currentLongitude: Double? = null,
    val currentAddressText: String = "",
    val weather: WeatherSnapshot = WeatherSnapshot(source = "Open-Meteo（等待定位获取）"),
    val weatherHourly24h: List<WeatherHourlyPoint> = emptyList(),
    val weatherForecast3d: List<WeatherDailyForecast> = emptyList(),
    val weatherForecast7d: List<WeatherDailyForecast> = emptyList(),
    val weatherLoading: Boolean = false,
    val weatherError: String = "",
    val regionWeathers: List<RegionWeatherEntry> = emptyList(),
    val selectedWeatherRegionId: Long? = null, // null = 当前位置
    val favoriteWeatherLocations: List<FavoriteWeatherLocation> = emptyList(),
    val selectedFavoriteLocationId: Long? = null,
    val weatherSearchQuery: String = "",
    val weatherSearchResults: List<WeatherLocationResult> = emptyList(),
    val weatherSearching: Boolean = false,
    val weatherSearchError: String = "",
    val previewWeatherLocation: FavoriteWeatherLocation? = null,
    val isPreviewWeatherActive: Boolean = false,
    val hasLocationPermission: Boolean = false,
    val hasLocationFix: Boolean = false,
    val locationAccuracyMeters: Float? = null,
    val gyroWorkStatus: SensorWorkStatus = SensorWorkStatus.BAD,
    val azimuthWorkStatus: SensorWorkStatus = SensorWorkStatus.BAD,
    val compassWorkStatus: SensorWorkStatus = SensorWorkStatus.BAD,
    val altitudeWorkStatus: SensorWorkStatus = SensorWorkStatus.BAD,
    val compassCalibrationMode: Boolean = false,
    val profile: UserProfile = UserProfile(),
    val settings: AppSettings = AppSettings(),
    val shareEmailStatus: String = "",
    val shareEmailStatusIsError: Boolean = false,
    val shareEmailSending: Boolean = false,
    val gpsLogMode: GpsLogMode = GpsLogMode.MANUAL,
    val gpsRecordStep: GpsRecordStep = GpsRecordStep.SELECT_MODE,
    val gpsLogFileName: String = "",
    val gpsLogDateTime: LocalDateTime = LocalDateTime.now(),
    val gpsLogCurrentFile: String? = null,
    val gpsLogStatus: String = "",
    val gpsLogStatusIsError: Boolean = false,
    val historyStatus: String = "",
    val historyStatusIsError: Boolean = false,
    val gpsLogAutoRunning: Boolean = false,
    val gpsLogPeriodSeconds: Int = 5,
    val gpsLogFrequencyPerPeriod: Int = 1,
    val gpsLogPointCount: Int = 0,
    val gpsLogFiles: List<GpsLogFileItem> = emptyList(),
    val gpsLogSelectedFile: String? = null,
    val gpsLogDetail: GpxTrackDetail? = null,
    val gpsLogDetailLoading: Boolean = false,
    val gpsLogLivePoints: List<GpsTrackPoint> = emptyList(),
    val gpsLogLiveWaypoints: List<GpsWaypoint> = emptyList(),
    val referenceRouteFileName: String? = null,
    val referenceRoutePoints: List<GpsTrackPoint> = emptyList(),
    val referenceRouteWaypoints: List<GpsWaypoint> = emptyList(),
    val nearbyWaypointHint: String = "",
    val offRouteThresholdMeters: Int = 20,
    val offRouteDistanceMeters: Double? = null,
    val routeProgress: RouteProgress? = null,
    val navSnapshot: com.gogogo.appgo.domain.navigation.NavigationSnapshot? = null,
    val navManeuvers: List<com.gogogo.appgo.domain.navigation.NavManeuver> = emptyList(),
    val isOffRoute: Boolean = false,
    val offRouteAlertEnabled: Boolean = true,
    val batteryPercent: Int? = null,
    val lowBatteryWarning: Boolean = false,
    val isOffline: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val trackBackActive: Boolean = false,
    val trackBackGuidance: TrackBackGuidance? = null,
    val permissionStatuses: List<AppPermissionStatus> = emptyList(),
    val offlineRegions: List<OfflineMapRegionItem> = emptyList(),
    val offlineRegionElevations: Map<Long, ElevationSummary> = emptyMap(),
    val offlineActiveDownloads: Map<Long, OfflineDownloadTaskState> = emptyMap(),
    val offlineMapDownloading: Boolean = false,
    val offlineMapProgressPercent: Int = 0,
    val offlineMapStatus: String = "",
    val offlineMapStatusIsError: Boolean = false,
    val gpsLogImportPath: String = "",
    val bleHeartRate: BleHeartRateState = BleHeartRateState(),
    val barometricTrend: BarometricTrend = BarometricTrend(),
    val currentPressureHpa: Float? = null,
    val pendingRecoveryFileName: String? = null,
    val gpsLogAutoPaused: Boolean = false,
    val backupStatus: String = "",
    val backupStatusIsError: Boolean = false,
    val cloudBackupConfig: com.gogogo.appgo.data.WebDavConfig = com.gogogo.appgo.data.WebDavConfig(),
    val cloudBackupItems: List<com.gogogo.appgo.data.WebDavBackupItem> = emptyList(),
    val cloudBackupBusy: Boolean = false,
    val cloudBackupStatus: String = "",
    val cloudBackupStatusIsError: Boolean = false,
    val savedGpxPresets: List<SavedGpxPreset> = emptyList(),
)

data class AppPermissionStatus(
    val permission: String,
    val label: String,
    val description: String,
    val granted: Boolean,
    val requestableDirectly: Boolean = true,
)

