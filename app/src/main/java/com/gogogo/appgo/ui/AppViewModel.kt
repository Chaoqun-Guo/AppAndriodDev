package com.gogogo.appgo.ui

import android.Manifest
import android.app.Application
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.GeomagneticField
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.OpenableColumns
import android.util.Patterns
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gogogo.appgo.data.AppBackupManager
import com.gogogo.appgo.data.GpsLogRepository
import com.gogogo.appgo.data.GpsLogRepositoryProvider
import com.gogogo.appgo.data.GpxTrackDetail
import com.gogogo.appgo.data.NetworkMonitor
import com.gogogo.appgo.data.OfflineDownloadRequest
import com.gogogo.appgo.data.OfflineMapManager
import com.gogogo.appgo.data.ElevationSummary
import com.gogogo.appgo.data.OfflineElevationCache
import com.gogogo.appgo.data.OfflineMapRegionItem
import com.gogogo.appgo.data.SecureSecretStore
import com.gogogo.appgo.data.TrackPosterRenderer
import com.gogogo.appgo.data.WeatherCacheStore
import com.gogogo.appgo.domain.navigation.AltitudeSmoother
import com.gogogo.appgo.domain.navigation.GpxNamePreset
import com.gogogo.appgo.domain.navigation.OffRouteDetector
import com.gogogo.appgo.domain.navigation.RouteProgress
import com.gogogo.appgo.domain.navigation.RouteProgressCalculator
import com.gogogo.appgo.domain.navigation.SavedGpxPreset
import com.gogogo.appgo.domain.navigation.TrackCleaner
import com.gogogo.appgo.domain.navigation.TrackEditor
import com.gogogo.appgo.domain.navigation.WaypointProximityDetector
import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.domain.safety.BaroSample
import com.gogogo.appgo.domain.safety.BarometricTrend
import com.gogogo.appgo.domain.safety.BarometricTrendAnalyzer
import com.gogogo.appgo.domain.safety.SosHelper
import com.gogogo.appgo.domain.safety.SosPayload
import com.gogogo.appgo.domain.safety.TrackBackGuidance
import com.gogogo.appgo.domain.share.SmtpEmailSender
import com.gogogo.appgo.domain.weather.OpenMeteoGeocodingClient
import com.gogogo.appgo.domain.weather.OpenMeteoWeatherClient
import com.gogogo.appgo.domain.weather.WeatherLocationResult
import com.gogogo.appgo.service.BleHeartRateDevice
import com.gogogo.appgo.service.BleHeartRateManager
import com.gogogo.appgo.service.BleHeartRateState
import com.gogogo.appgo.service.GpsRecordingService
import com.gogogo.appgo.service.GpsRecordingSession
import com.gogogo.appgo.service.VoiceMilestoneAnnouncer
import com.gogogo.appgo.model.AppSettings
import com.gogogo.appgo.model.AppThemeMode
import com.gogogo.appgo.model.ExerciseType
import com.gogogo.appgo.model.FavoriteWeatherLocation
import com.gogogo.appgo.model.GpsLogFileItem
import com.gogogo.appgo.model.GpsLogMode
import com.gogogo.appgo.model.GpsRecordStep
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.RecordingMetric
import com.gogogo.appgo.model.RegionWeatherEntry
import com.gogogo.appgo.model.SensorWorkStatus
import com.gogogo.appgo.model.ServiceIntegrationConfig
import com.gogogo.appgo.model.UserProfile
import com.gogogo.appgo.model.WaypointCategory
import com.gogogo.appgo.model.WeatherDailyForecast
import com.gogogo.appgo.model.WeatherHourlyPoint
import com.gogogo.appgo.model.WeatherSnapshot
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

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
    val backupStatus: String = "",
    val backupStatusIsError: Boolean = false,
    val savedGpxPresets: List<SavedGpxPreset> = emptyList(),
)

data class AppPermissionStatus(
    val permission: String,
    val label: String,
    val description: String,
    val granted: Boolean,
    val requestableDirectly: Boolean = true,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val gpsLogRepository = GpsLogRepositoryProvider.get(application)
    private var voiceAnnouncerInstance: VoiceMilestoneAnnouncer? = null
    private fun getVoiceAnnouncer(): VoiceMilestoneAnnouncer =
        voiceAnnouncerInstance ?: VoiceMilestoneAnnouncer(getApplication()).also {
            voiceAnnouncerInstance = it
        }
    private val offlineMapManager = OfflineMapManager(application)
    private val weatherCacheStore = WeatherCacheStore(application)
    private val networkMonitor = NetworkMonitor(application)
    private val bleHeartRateManager = BleHeartRateManager(application)
    private val locationManager = application.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val sensorManager = application.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val rotationVectorSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val magneticSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val pressureSensor = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)
    private val prefs: SharedPreferences =
        application.getSharedPreferences("appgo_settings", Context.MODE_PRIVATE)
    private val locationCachePrefs: SharedPreferences =
        application.getSharedPreferences("gpx_location_cache", Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private var sensorStatusJob: Job? = null
    private var weatherFetchJob: Job? = null
    private var monitoringInputs = false
    private var latestLocation: Location? = null
    private var latestGyroMagnitude = 0f
    private var latestAzimuthDegrees = 0f
    private var latestAzimuthRawDegrees = 0f
    private var latestMagneticHeadingDegrees = 0f
    private var latestPitchDegrees = 0f
    private var latestRollDegrees = 0f
    private var lastLocationMillis = 0L
    private var lastGyroMillis = 0L
    private var lastAzimuthMillis = 0L
    private var lastCompassMillis = 0L
    private var alertedWaypointKeys: Set<String> = emptySet()
    private var lastAltitudeSensorMillis = 0L
    private var latestPressureHpa: Float? = null
    private val altitudeSmoother = AltitudeSmoother(windowSize = 5, emaAlpha = 0.22, maxSingleStepMeters = 25.0)
    private var lastAltitudeMode: String = ""
    private var baroSamples: List<BaroSample> = emptyList()
    private var barometricAltitudeOffsetMeters: Double? = null
    private var latestSeaLevelPressureHpa: Float? = null
    private var lastWeatherUpdateMillis = 0L
    private var lastAddressResolveMillis = 0L
    private var lastOffRouteVibrateMillis = 0L

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            latestLocation = location
            val now = System.currentTimeMillis()
            lastLocationMillis = now
            updateAzimuthDisplay()
            maybeResolveAddress(location)
            val isGpsProvider = location.provider == LocationManager.GPS_PROVIDER
            val trustedGpsAlt = if (
                shouldTrustGpsAltitude(
                    provider = location.provider,
                    hasAltitude = location.hasAltitude(),
                    altitudeMeters = location.altitude,
                    hasAccuracy = location.hasAccuracy(),
                    accuracyMeters = location.accuracy,
                    hasVerticalAccuracy = location.hasVerticalAccuracy(),
                    verticalAccuracyMeters = location.verticalAccuracyMeters,
                )
            ) location.altitude else null
            val rawBaroAlt = latestPressureHpa?.let {
                SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, it).toDouble()
            }
            if (trustedGpsAlt != null && rawBaroAlt != null) {
                // Smoothly calibrate barometric altitude offset ONLY from real GPS vertical fixes.
                // Never calibrate from NETWORK_PROVIDER (often reports bogus 0.0m indoors!).
                val targetOffset = trustedGpsAlt - rawBaroAlt
                barometricAltitudeOffsetMeters = barometricAltitudeOffsetMeters?.let { prev ->
                    prev + (targetOffset - prev) * 0.3
                } ?: targetOffset
            }
            val mslPressure = latestSeaLevelPressureHpa
            val calibratedBaroAlt = when {
                rawBaroAlt != null && barometricAltitudeOffsetMeters != null ->
                    rawBaroAlt + barometricAltitudeOffsetMeters!!
                latestPressureHpa != null && mslPressure != null && mslPressure in 900f..1100f ->
                    SensorManager.getAltitude(mslPressure, latestPressureHpa!!).toDouble()
                else -> null
            }
            val fallbackGpsAlt = if (isGpsProvider && location.hasAltitude() && location.altitude.isFinite()) {
                location.altitude
            } else null
            val barometerFresh = pressureSensor != null && (now - lastAltitudeSensorMillis) <= 10_000L
            val rawResolvedAlt = calibratedBaroAlt ?: fallbackGpsAlt ?: rawBaroAlt
            val resolvedLabel = when {
                barometerFresh && barometricAltitudeOffsetMeters != null -> "气压(GPS校准)"
                barometerFresh && mslPressure != null && mslPressure in 900f..1100f -> "气压(气象校准)"
                fallbackGpsAlt != null -> "GPS 海拔"
                barometerFresh -> "气压计(未校准)"
                else -> _uiState.value.altitudeSourceLabel
            }
            if (resolvedLabel != lastAltitudeMode && rawResolvedAlt != null) {
                lastAltitudeMode = resolvedLabel
                altitudeSmoother.reset()
            }
            val resolvedAlt = rawResolvedAlt?.let { altitudeSmoother.push(it) } ?: altitudeSmoother.current()
            _uiState.update { state ->
                state.copy(
                    currentLatitude = location.latitude,
                    currentLongitude = location.longitude,
                    currentAltitude = resolvedAlt ?: state.currentAltitude,
                    hasAltitudeData = resolvedAlt != null || state.hasAltitudeData,
                    altitudeSourceLabel = resolvedLabel,
                    currentSpeedMps = if (location.hasSpeed()) location.speed.toDouble() else state.currentSpeedMps,
                    hasLocationFix = true,
                    locationAccuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
                )
            }
            refreshWeatherSnapshot(location)
            evaluateOffRoute(location)
            updateTrackBackGuidance(location)
            evaluateWaypointProximity(location)
        }

        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    private val gyroListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type != Sensor.TYPE_GYROSCOPE) return
            val x = event.values.getOrNull(0) ?: 0f
            val y = event.values.getOrNull(1) ?: 0f
            val z = event.values.getOrNull(2) ?: 0f
            latestGyroMagnitude = sqrt(x * x + y * y + z * z)
            lastGyroMillis = System.currentTimeMillis()
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val rotationVectorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
            val rotation = FloatArray(9)
            SensorManager.getRotationMatrixFromVector(rotation, event.values)
            val orientation = FloatArray(3)
            SensorManager.getOrientation(rotation, orientation)
            val azimuth = Math.toDegrees(orientation[0].toDouble()).toFloat()
            val pitch = Math.toDegrees(orientation[1].toDouble()).toFloat()
            val roll = Math.toDegrees(orientation[2].toDouble()).toFloat()
            latestAzimuthRawDegrees = azimuth
            latestPitchDegrees = pitch
            latestRollDegrees = roll
            lastAzimuthMillis = System.currentTimeMillis()
            updateAzimuthDisplay()
            _uiState.update {
                it.copy(
                    pitchDegree = pitch,
                    rollDegree = roll,
                )
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val magneticListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type != Sensor.TYPE_MAGNETIC_FIELD) return
            val x = event.values.getOrNull(0) ?: 0f
            val y = event.values.getOrNull(1) ?: 0f
            val heading = Math.toDegrees(atan2(y.toDouble(), x.toDouble())).toFloat()
            if (heading.isFinite()) {
                latestMagneticHeadingDegrees = normalizeDegrees(heading)
                lastCompassMillis = System.currentTimeMillis()
                updateAzimuthDisplay()
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val pressureListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type != Sensor.TYPE_PRESSURE) return
            val nowMs = System.currentTimeMillis()
            lastAltitudeSensorMillis = nowMs
            val pressure = event.values.getOrNull(0) ?: return
            latestPressureHpa = pressure
            val updatedSamples = BarometricTrendAnalyzer.recordSample(baroSamples, nowMs, pressure)
            val trendChanged = updatedSamples.size != baroSamples.size
            if (trendChanged) {
                baroSamples = updatedSamples
                prefs.edit().putString("baro_history_samples", BarometricTrendAnalyzer.encode(updatedSamples)).apply()
            }
            val rawAlt = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, pressure).toDouble()
            val mslPressure = latestSeaLevelPressureHpa
            val offset = barometricAltitudeOffsetMeters
            val rawAltitude = when {
                offset != null -> rawAlt + offset
                mslPressure != null && mslPressure in 900f..1100f ->
                    SensorManager.getAltitude(mslPressure, pressure).toDouble()
                else -> rawAlt
            }
            val label = when {
                offset != null -> "气压(GPS校准)"
                mslPressure != null && mslPressure in 900f..1100f -> "气压(气象校准)"
                else -> "气压计(未校准)"
            }
            if (label != lastAltitudeMode) {
                lastAltitudeMode = label
                altitudeSmoother.reset()
            }
            val altitude = altitudeSmoother.push(rawAltitude)
            GpsRecordingSession.update {
                it.copy(seaLevelPressureHpa = mslPressure, barometricOffsetMeters = offset)
            }
            _uiState.update {
                it.copy(
                    currentAltitude = altitude,
                    hasAltitudeData = true,
                    altitudeSourceLabel = label,
                    barometricTrend = if (trendChanged) BarometricTrendAnalyzer.analyze(baroSamples, nowMs) else it.barometricTrend,
                )
            }
            refreshWeatherSnapshot()
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    init {
        loadSettings()
        loadProfile()
        baroSamples = BarometricTrendAnalyzer.decode(prefs.getString("baro_history_samples", null))
        val savedPresets = GpxNamePreset.decodePresets(prefs.getString("saved_gpx_presets", null))
        val initialTrend = BarometricTrendAnalyzer.analyze(baroSamples)
        _uiState.update {
            it.copy(
                hasLocationPermission = hasLocationPermission(),
                barometricTrend = initialTrend,
                savedGpxPresets = savedPresets,
            )
        }
        refreshGpsLogFiles()
        refreshPermissionStatuses()
        loadFavoriteWeatherLocations()
        refreshOfflineRegions()
        syncOffRouteSettingsToSession()
        observeRecordingSession()
        observeNetworkStatus()
        observeBleHeartRate()
        startInputs(forceRestartLocation = true)
        startSensorStatusMonitor()
    }

    private fun observeNetworkStatus() {
        networkMonitor.start()
        viewModelScope.launch {
            networkMonitor.isOnline.collect { online ->
                _uiState.update { it.copy(isOffline = !online) }
            }
        }
    }

    private fun observeBleHeartRate() {
        viewModelScope.launch {
            bleHeartRateManager.state.collect { hrState ->
                _uiState.update {
                    it.copy(
                        bleHeartRate = hrState,
                        currentHeartRate = hrState.heartRateBpm,
                    )
                }
                GpsRecordingSession.update {
                    it.copy(currentHeartRateBpm = hrState.heartRateBpm)
                }
            }
        }
    }

    fun startBleHrScan() {
        bleHeartRateManager.startScan()
    }

    fun stopBleHrScan() {
        bleHeartRateManager.stopScan()
    }

    fun connectBleHrDevice(device: BleHeartRateDevice) {
        bleHeartRateManager.connect(device)
    }

    fun disconnectBleHrDevice() {
        bleHeartRateManager.disconnect()
    }

    fun buildCurrentSosMessage(): String {
        val state = _uiState.value
        return SosHelper.formatSosMessage(
            SosPayload(
                latitude = state.currentLatitude,
                longitude = state.currentLongitude,
                altitudeMeters = if (state.hasAltitudeData) state.currentAltitude else null,
                accuracyMeters = state.locationAccuracyMeters,
                addressText = state.currentAddressText,
                isRecording = state.gpsLogAutoRunning || state.gpsRecordStep != GpsRecordStep.SELECT_MODE,
                fileName = state.gpsLogCurrentFile,
                offRouteDistanceMeters = state.offRouteDistanceMeters,
                isOffline = state.isOffline,
            )
        )
    }

    fun sendSosEmail() {
        val state = _uiState.value
        val smtp = state.settings.serviceIntegration
        val recipients = state.profile.shareRecipientEmails
            .map { it.trim() }
            .filter { it.isNotBlank() && Patterns.EMAIL_ADDRESS.matcher(it).matches() }
            .distinct()

        if (!smtp.smtpConfigured) {
            _uiState.update {
                it.copy(
                    shareEmailStatus = "请先在「我的 → SMTP 邮件服务」完成配置",
                    shareEmailStatusIsError = true,
                )
            }
            return
        }
        if (recipients.isEmpty()) {
            _uiState.update {
                it.copy(
                    shareEmailStatus = "请先在「我的 → 共享联系人邮箱」添加有效收件人",
                    shareEmailStatusIsError = true,
                )
            }
            return
        }
        if (state.shareEmailSending) return

        val body = buildCurrentSosMessage()
        _uiState.update {
            it.copy(
                shareEmailSending = true,
                shareEmailStatus = "正在发送求助邮件...",
                shareEmailStatusIsError = false,
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val result = SmtpEmailSender.send(
                host = smtp.smtpHost,
                port = smtp.smtpPort,
                useTls = smtp.smtpUseTls,
                username = smtp.smtpUsername,
                password = smtp.smtpPassword,
                fromEmail = smtp.smtpFromEmail,
                toEmails = recipients,
                subject = "【SOS 求助】AppGo 户外位置共享",
                body = body,
            )
            _uiState.update {
                if (result.isSuccess) {
                    it.copy(
                        shareEmailSending = false,
                        shareEmailStatus = "求助邮件已发送给 ${recipients.size} 位联系人",
                        shareEmailStatusIsError = false,
                    )
                } else {
                    it.copy(
                        shareEmailSending = false,
                        shareEmailStatus = "发送失败: ${result.exceptionOrNull()?.message ?: "请检查网络或改用短信"}",
                        shareEmailStatusIsError = true,
                    )
                }
            }
        }
    }

    fun startTrackBackFromCurrent() {
        val points = _uiState.value.gpsLogLivePoints
        if (points.size < 2) {
            _uiState.update {
                it.copy(
                    gpsLogStatus = "当前轨迹点不足（至少需 2 个点），无法原路返航",
                    gpsLogStatusIsError = true,
                )
            }
            return
        }
        val reversed = points.reversed()
        _uiState.update {
            it.copy(
                referenceRouteFileName = "原路返航（当前轨迹）",
                referenceRoutePoints = reversed,
                trackBackActive = true,
                offRouteAlertEnabled = true,
                gpsLogStatus = "已开启原路返航，橙色虚线为返回路径（终点即起点）",
                gpsLogStatusIsError = false,
            )
        }
        syncOffRouteSettingsToSession()
        latestLocation?.let {
            evaluateOffRoute(it)
            updateTrackBackGuidance(it)
        }
    }

    private fun updateTrackBackGuidance(location: Location) {
        val state = _uiState.value
        if (!state.trackBackActive || state.referenceRoutePoints.isEmpty()) return
        val start = state.referenceRoutePoints.last()
        val guidance = SosHelper.computeTrackBackGuidance(
            currentLat = location.latitude,
            currentLon = location.longitude,
            startLat = start.latitude,
            startLon = start.longitude,
            pointCount = state.referenceRoutePoints.size,
        )
        _uiState.update { it.copy(trackBackGuidance = guidance) }
    }

    private fun isBatteryOptimizationIgnored(): Boolean {
        val pm = getApplication<Application>().getSystemService(Context.POWER_SERVICE) as PowerManager
        return runCatching { pm.isIgnoringBatteryOptimizations(getApplication<Application>().packageName) }.getOrDefault(false)
    }

    private fun observeRecordingSession() {
        viewModelScope.launch {
            GpsRecordingSession.state.collect { session ->
                var needLoadExisting = false
                var loadTargetFile: String? = null
                _uiState.update { state ->
                    val shouldAdoptRunningFile = session.isRunning && session.fileName != null
                    val nextCurrentFile = if (shouldAdoptRunningFile) session.fileName else state.gpsLogCurrentFile
                    val matchesCurrent = session.fileName != null && session.fileName == nextCurrentFile
                    val updatedLivePoints = if (matchesCurrent && session.lastRecordedPoint != null) {
                        val lastExisting = state.gpsLogLivePoints.lastOrNull()
                        if (lastExisting != session.lastRecordedPoint) {
                            if (state.gpsLogLivePoints.isEmpty() && session.pointCount > 1) {
                                needLoadExisting = true
                                loadTargetFile = session.fileName
                            }
                            state.gpsLogLivePoints + session.lastRecordedPoint
                        } else {
                            state.gpsLogLivePoints
                        }
                    } else {
                        state.gpsLogLivePoints
                    }
                    state.copy(
                        gpsLogAutoRunning = session.isRunning,
                        gpsLogCurrentFile = nextCurrentFile,
                        gpsLogLivePoints = updatedLivePoints,
                        batteryPercent = session.batteryPercent ?: state.batteryPercent,
                        lowBatteryWarning = if (session.batteryPercent != null) session.lowBatteryWarning else state.lowBatteryWarning,
                        offRouteDistanceMeters = session.offRouteDistanceMeters ?: state.offRouteDistanceMeters,
                        isOffRoute = if (session.offRouteDistanceMeters != null) session.isOffRoute else state.isOffRoute,
                        gpsLogPointCount = if (session.isRunning || session.fileName == state.gpsLogCurrentFile) {
                            max(state.gpsLogPointCount, session.pointCount)
                        } else {
                            state.gpsLogPointCount
                        },
                        gpsLogStatus = session.statusMessage.ifBlank { state.gpsLogStatus },
                        gpsLogStatusIsError = if (session.statusMessage.isNotBlank()) session.isError else state.gpsLogStatusIsError,
                        gpsRecordStep = if (session.isRunning && state.gpsRecordStep == GpsRecordStep.SELECT_MODE) {
                            GpsRecordStep.AUTO_RUNNING
                        } else {
                            state.gpsRecordStep
                        },
                        gpsLogMode = if (session.isRunning) GpsLogMode.AUTO else state.gpsLogMode,
                    )
                }
                if (needLoadExisting && loadTargetFile != null) {
                    val fileName = loadTargetFile!!
                    gpsLogRepository.readFileDetail(fileName).onSuccess { detail ->
                        _uiState.update { st ->
                            if (st.gpsLogCurrentFile == fileName) {
                                st.copy(gpsLogLivePoints = detail.points)
                            } else st
                        }
                    }
                }
            }
        }
    }

    fun refreshWeatherNow() {
        refreshWeatherSnapshot(latestLocation, force = true)
    }

    fun onLocationPermissionResult(granted: Boolean) {
        val actual = granted && hasLocationPermission()
        _uiState.update {
            it.copy(
                hasLocationPermission = actual,
                hasLocationFix = if (actual) it.hasLocationFix else false,
            )
        }
        refreshPermissionStatuses()
        if (actual) {
            startInputs(forceRestartLocation = true)
        }
    }

    fun onAppResumed() {
        val granted = hasLocationPermission()
        val wasGranted = _uiState.value.hasLocationPermission
        _uiState.update { it.copy(hasLocationPermission = granted) }
        refreshPermissionStatuses()
        if (granted && !wasGranted) {
            startInputs(forceRestartLocation = true)
        } else if (granted) {
            startInputs(forceRestartLocation = false)
        }
        updateSensorStatuses()
    }

    fun refreshPermissionStatuses() {
        val ctx = getApplication<Application>()
        fun isGranted(perm: String) =
            ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED

        val list = buildList {
            add(
                AppPermissionStatus(
                    permission = Manifest.permission.ACCESS_FINE_LOCATION,
                    label = "精确位置权限",
                    description = "GPS 轨迹记录、海拔与偏航检测",
                    granted = isGranted(Manifest.permission.ACCESS_FINE_LOCATION),
                )
            )
            add(
                AppPermissionStatus(
                    permission = Manifest.permission.ACCESS_COARSE_LOCATION,
                    label = "大致位置权限",
                    description = "天气定位与基础位置获取",
                    granted = isGranted(Manifest.permission.ACCESS_COARSE_LOCATION),
                )
            )
            add(
                AppPermissionStatus(
                    permission = Manifest.permission.ACCESS_BACKGROUND_LOCATION,
                    label = "后台位置权限",
                    description = "息屏持续定位（需在系统设置选“始终允许”）",
                    granted = isGranted(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
                    requestableDirectly = Build.VERSION.SDK_INT < Build.VERSION_CODES.R,
                )
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(
                    AppPermissionStatus(
                        permission = Manifest.permission.POST_NOTIFICATIONS,
                        label = "通知权限",
                        description = "后台记录常驻通知、偏航与低电量提醒",
                        granted = isGranted(Manifest.permission.POST_NOTIFICATIONS),
                    )
                )
            }
            add(
                AppPermissionStatus(
                    permission = Manifest.permission.ACTIVITY_RECOGNITION,
                    label = "物理活动识别",
                    description = "辅助判断静止与运动状态",
                    granted = isGranted(Manifest.permission.ACTIVITY_RECOGNITION),
                )
            )
            add(
                AppPermissionStatus(
                    permission = Manifest.permission.CAMERA,
                    label = "相机权限",
                    description = "用于后续航点拍照备注",
                    granted = isGranted(Manifest.permission.CAMERA),
                )
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(
                    AppPermissionStatus(
                        permission = Manifest.permission.BLUETOOTH_SCAN,
                        label = "蓝牙扫描权限",
                        description = "扫描标准 BLE 心率带 (GATT 0x180D)",
                        granted = isGranted(Manifest.permission.BLUETOOTH_SCAN),
                    )
                )
                add(
                    AppPermissionStatus(
                        permission = Manifest.permission.BLUETOOTH_CONNECT,
                        label = "蓝牙连接权限",
                        description = "连接心率带并实时接收心率数据",
                        granted = isGranted(Manifest.permission.BLUETOOTH_CONNECT),
                    )
                )
            }
        }
        _uiState.update {
            it.copy(
                permissionStatuses = list,
                batteryOptimizationIgnored = isBatteryOptimizationIgnored(),
            )
        }
    }

    fun refreshOfflineRegions() {
        offlineMapManager.listRegions(
            onResult = { items ->
                val summaries = OfflineElevationCache.loadAllSummaries(getApplication())
                _uiState.update { it.copy(offlineRegions = items, offlineRegionElevations = summaries) }
                syncRegionWeathers(items, forceRefresh = false)
                syncRegionElevations(items)
            },
            onError = { err ->
                _uiState.update {
                    it.copy(
                        offlineMapStatus = "读取离线地图失败: $err",
                        offlineMapStatusIsError = true,
                    )
                }
            },
        )
    }

    private fun syncRegionElevations(regions: List<OfflineMapRegionItem>) {
        if (regions.isEmpty()) return
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            var changed = false
            regions.forEach { region ->
                if (!_uiState.value.offlineRegionElevations.containsKey(region.id)) {
                    val grid = OfflineElevationCache.ensureForRegion(ctx, region)
                    if (grid != null && grid.hasData) changed = true
                }
            }
            if (changed) {
                val updated = OfflineElevationCache.loadAllSummaries(ctx)
                _uiState.update { it.copy(offlineRegionElevations = updated) }
            }
        }
    }

    fun selectWeatherRegion(regionId: Long?) {
        _uiState.update { state ->
            val valid = if (regionId == null || state.regionWeathers.any { it.regionId == regionId }) regionId else null
            state.copy(
                selectedWeatherRegionId = valid,
                selectedFavoriteLocationId = null,
                isPreviewWeatherActive = false,
            )
        }
    }

    fun selectFavoriteWeatherLocation(locationId: Long) {
        _uiState.update { state ->
            if (state.favoriteWeatherLocations.any { it.id == locationId }) {
                state.copy(
                    selectedFavoriteLocationId = locationId,
                    selectedWeatherRegionId = null,
                    isPreviewWeatherActive = false,
                )
            } else state
        }
    }

    fun openSearchResultWeather(result: WeatherLocationResult) {
        val existingFav = _uiState.value.favoriteWeatherLocations.firstOrNull { it.id == result.id }
        if (existingFav != null) {
            _uiState.update {
                it.copy(
                    selectedFavoriteLocationId = existingFav.id,
                    selectedWeatherRegionId = null,
                    isPreviewWeatherActive = false,
                    weatherSearchQuery = "",
                    weatherSearchResults = emptyList(),
                )
            }
            if (existingFav.snapshot.updateTimeMillis <= 0L) {
                fetchFavoriteWeatherAsync(existingFav)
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
        _uiState.update {
            it.copy(
                previewWeatherLocation = preview,
                isPreviewWeatherActive = true,
                selectedWeatherRegionId = null,
                selectedFavoriteLocationId = null,
                weatherSearchQuery = "",
                weatherSearchResults = emptyList(),
            )
        }
        fetchPreviewWeatherAsync(preview)
    }

    fun refreshPreviewWeather() {
        val preview = _uiState.value.previewWeatherLocation ?: return
        fetchPreviewWeatherAsync(preview)
    }

    fun savePreviewWeatherAsFavorite() {
        val preview = _uiState.value.previewWeatherLocation ?: return
        val existing = _uiState.value.favoriteWeatherLocations.firstOrNull { it.id == preview.id }
        if (existing != null) {
            selectFavoriteWeatherLocation(existing.id)
            return
        }
        val updated = _uiState.value.favoriteWeatherLocations + preview.copy(isLoading = false)
        weatherCacheStore.saveFavorites(updated)
        _uiState.update {
            it.copy(
                favoriteWeatherLocations = updated,
                selectedFavoriteLocationId = preview.id,
                selectedWeatherRegionId = null,
                isPreviewWeatherActive = false,
                previewWeatherLocation = null,
            )
        }
    }

    private fun fetchPreviewWeatherAsync(preview: FavoriteWeatherLocation) {
        _uiState.update {
            it.copy(
                previewWeatherLocation = (it.previewWeatherLocation ?: preview).copy(isLoading = true, errorMessage = ""),
            )
        }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            OpenMeteoWeatherClient.fetchWeather(preview.latitude, preview.longitude, nowMillis = now)
                .onSuccess { res ->
                    _uiState.update { state ->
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
                    _uiState.update { state ->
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

    fun updateWeatherSearchQuery(query: String) {
        _uiState.update { it.copy(weatherSearchQuery = query, weatherSearchError = "") }
    }

    fun searchWeatherLocations(query: String = _uiState.value.weatherSearchQuery) {
        val clean = query.trim()
        if (clean.length < 2) {
            _uiState.update {
                it.copy(weatherSearchResults = emptyList(), weatherSearching = false, weatherSearchError = "请输入至少 2 个字符的地名")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(weatherSearching = true, weatherSearchError = "") }
            OpenMeteoGeocodingClient.search(clean)
                .onSuccess { list ->
                    _uiState.update {
                        it.copy(
                            weatherSearching = false,
                            weatherSearchResults = list,
                            weatherSearchError = if (list.isEmpty()) "未找到匹配地点，请换个关键词试试" else "",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            weatherSearching = false,
                            weatherSearchError = "查询失败：${err.message ?: "请检查网络"}",
                        )
                    }
                }
        }
    }

    fun addFavoriteWeatherLocation(result: WeatherLocationResult) {
        val existing = _uiState.value.favoriteWeatherLocations.firstOrNull { it.id == result.id }
        if (existing != null) {
            selectFavoriteWeatherLocation(existing.id)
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
        val updated = _uiState.value.favoriteWeatherLocations + entry
        weatherCacheStore.saveFavorites(updated)
        _uiState.update {
            it.copy(
                favoriteWeatherLocations = updated,
                selectedFavoriteLocationId = entry.id,
                selectedWeatherRegionId = null,
                weatherSearchQuery = "",
                weatherSearchResults = emptyList(),
            )
        }
        fetchFavoriteWeatherAsync(entry)
    }

    fun removeFavoriteWeatherLocation(locationId: Long) {
        val updated = _uiState.value.favoriteWeatherLocations.filterNot { it.id == locationId }
        weatherCacheStore.saveFavorites(updated)
        _uiState.update { state ->
            state.copy(
                favoriteWeatherLocations = updated,
                selectedFavoriteLocationId = if (state.selectedFavoriteLocationId == locationId) null else state.selectedFavoriteLocationId,
            )
        }
    }

    fun refreshFavoriteWeatherLocation(locationId: Long) {
        val target = _uiState.value.favoriteWeatherLocations.firstOrNull { it.id == locationId } ?: return
        fetchFavoriteWeatherAsync(target)
    }

    private fun loadFavoriteWeatherLocations() {
        val cached = weatherCacheStore.loadFavorites()
        _uiState.update { it.copy(favoriteWeatherLocations = cached) }
        val now = System.currentTimeMillis()
        val staleThresholdMs = 30 * 60_000L
        cached.forEach { fav ->
            val stale = fav.snapshot.updateTimeMillis <= 0L || (now - fav.snapshot.updateTimeMillis) > staleThresholdMs
            if (stale) fetchFavoriteWeatherAsync(fav)
        }
    }

    private fun fetchFavoriteWeatherAsync(entry: FavoriteWeatherLocation) {
        _uiState.update { state ->
            state.copy(
                favoriteWeatherLocations = state.favoriteWeatherLocations.map {
                    if (it.id == entry.id) it.copy(isLoading = true, errorMessage = "") else it
                },
            )
        }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            OpenMeteoWeatherClient.fetchWeather(entry.latitude, entry.longitude, nowMillis = now)
                .onSuccess { res ->
                    val updated = _uiState.value.favoriteWeatherLocations.map {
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
                    _uiState.update { it.copy(favoriteWeatherLocations = updated) }
                }
                .onFailure { err ->
                    _uiState.update { state ->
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

    fun refreshAllRegionWeathers() {
        syncRegionWeathers(_uiState.value.offlineRegions, forceRefresh = true)
        _uiState.value.favoriteWeatherLocations.forEach { fetchFavoriteWeatherAsync(it) }
    }

    fun refreshRegionWeather(regionId: Long) {
        val target = _uiState.value.regionWeathers.firstOrNull { it.regionId == regionId } ?: return
        fetchRegionWeatherAsync(target)
    }

    private fun syncRegionWeathers(regions: List<OfflineMapRegionItem>, forceRefresh: Boolean) {
        val cachedMap = weatherCacheStore.loadAll()
        val currentMap = _uiState.value.regionWeathers.associateBy { it.regionId }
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
        _uiState.update { state ->
            val selectedValid = if (state.selectedWeatherRegionId != null &&
                merged.any { it.regionId == state.selectedWeatherRegionId }
            ) state.selectedWeatherRegionId else null
            state.copy(
                regionWeathers = merged,
                selectedWeatherRegionId = selectedValid,
            )
        }
        val now = System.currentTimeMillis()
        val staleThresholdMs = 30 * 60_000L
        merged.forEach { entry ->
            val isStale = entry.snapshot.updateTimeMillis <= 0L ||
                (now - entry.snapshot.updateTimeMillis) > staleThresholdMs
            if (forceRefresh || isStale) {
                fetchRegionWeatherAsync(entry)
            }
        }
    }

    private fun fetchRegionWeatherAsync(entry: RegionWeatherEntry) {
        if (entry.isLoading) return
        _uiState.update { state ->
            state.copy(
                regionWeathers = state.regionWeathers.map {
                    if (it.regionId == entry.regionId) it.copy(isLoading = true, errorMessage = "") else it
                },
            )
        }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            OpenMeteoWeatherClient.fetchWeather(entry.latitude, entry.longitude, nowMillis = now)
                .onSuccess { result ->
                    val updatedList = _uiState.value.regionWeathers.map {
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
                    _uiState.update { it.copy(regionWeathers = updatedList) }
                }
                .onFailure { err ->
                    _uiState.update { state ->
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

    fun downloadOfflineRegion(request: OfflineDownloadRequest) {
        if (request.centerLat !in -85.0..85.0 || request.centerLon !in -180.0..180.0) {
            _uiState.update {
                it.copy(
                    offlineMapStatus = "中心坐标超出有效范围（纬度 -85~85，经度 -180~180）",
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
        val activeAfter = _uiState.value.offlineActiveDownloads.size + 1
        _uiState.update {
            it.copy(
                offlineMapDownloading = true,
                offlineMapStatus = "正在准备下载「${safeRequest.name}」（并发 $activeAfter/${com.gogogo.appgo.data.OfflineMapManager.MAX_CONCURRENT_DOWNLOADS}）...",
                offlineMapStatusIsError = false,
            )
        }
        offlineMapManager.downloadRegion(
            request = safeRequest,
            onCreated = { id ->
                createdRegionId = id
                _uiState.update { state ->
                    val nextMap = state.offlineActiveDownloads + (
                        id to OfflineDownloadTaskState(regionId = id, name = safeRequest.name)
                    )
                    state.copy(
                        offlineActiveDownloads = nextMap,
                        offlineMapDownloading = nextMap.isNotEmpty(),
                        offlineMapProgressPercent = nextMap.values.map { it.percent }.average().toInt(),
                    )
                }
                refreshOfflineRegions()
            },
            onProgress = { percent, completed, required ->
                val id = createdRegionId
                _uiState.update { state ->
                    val nextMap = if (id != null) {
                        state.offlineActiveDownloads + (
                            id to OfflineDownloadTaskState(id, safeRequest.name, percent, completed, required)
                        )
                    } else state.offlineActiveDownloads
                    val avgPct = if (nextMap.isNotEmpty()) nextMap.values.map { it.percent }.average().toInt() else percent
                    state.copy(
                        offlineActiveDownloads = nextMap,
                        offlineMapDownloading = nextMap.isNotEmpty(),
                        offlineMapProgressPercent = avgPct,
                        offlineMapStatus = "正在并发下载 ${nextMap.size.coerceAtLeast(1)} 个区域 · 「${safeRequest.name}」$percent%（$completed/$required）",
                        offlineMapStatusIsError = false,
                    )
                }
            },
            onComplete = {
                val id = createdRegionId
                _uiState.update { state ->
                    val nextMap = if (id != null) state.offlineActiveDownloads - id else state.offlineActiveDownloads
                    state.copy(
                        offlineActiveDownloads = nextMap,
                        offlineMapDownloading = nextMap.isNotEmpty(),
                        offlineMapProgressPercent = if (nextMap.isEmpty()) 100 else nextMap.values.map { it.percent }.average().toInt(),
                        offlineMapStatus = "「${safeRequest.name}」下载完成，点击“预览”查看离线等高线与高度趋势",
                        offlineMapStatusIsError = false,
                    )
                }
                refreshOfflineRegions()
            },
            onError = { err ->
                val id = createdRegionId
                _uiState.update { state ->
                    val nextMap = if (id != null) state.offlineActiveDownloads - id else state.offlineActiveDownloads
                    state.copy(
                        offlineActiveDownloads = nextMap,
                        offlineMapDownloading = nextMap.isNotEmpty(),
                        offlineMapStatus = "「${safeRequest.name}」下载提示: $err",
                        offlineMapStatusIsError = true,
                    )
                }
            },
        )
    }

    fun pauseOfflineRegion(regionId: Long) {
        val taskName = _uiState.value.offlineActiveDownloads[regionId]?.name ?: "该区域"
        offlineMapManager.pauseRegion(regionId)
        _uiState.update { state ->
            val nextMap = state.offlineActiveDownloads - regionId
            state.copy(
                offlineActiveDownloads = nextMap,
                offlineMapDownloading = nextMap.isNotEmpty(),
                offlineMapProgressPercent = if (nextMap.isEmpty()) 0 else nextMap.values.map { it.percent }.average().toInt(),
                offlineMapStatus = "已暂停「$taskName」（已缓存瓦片保留，可随时续传）",
                offlineMapStatusIsError = false,
            )
        }
        refreshOfflineRegions()
    }

    fun pauseOfflineMapDownload() {
        offlineMapManager.pauseActiveDownload()
        _uiState.update {
            it.copy(
                offlineActiveDownloads = emptyMap(),
                offlineMapDownloading = false,
                offlineMapProgressPercent = 0,
                offlineMapStatus = "已暂停全部下载（已缓存瓦片保留在本地，可分别点击「续传」）",
                offlineMapStatusIsError = false,
            )
        }
        refreshOfflineRegions()
    }

    fun resumeOfflineRegion(regionId: Long) {
        if (_uiState.value.offlineActiveDownloads.containsKey(regionId)) return
        val regionName = _uiState.value.offlineRegions.firstOrNull { it.id == regionId }?.name ?: "离线区域"
        _uiState.update { state ->
            val nextMap = state.offlineActiveDownloads + (
                regionId to OfflineDownloadTaskState(regionId = regionId, name = regionName)
            )
            state.copy(
                offlineActiveDownloads = nextMap,
                offlineMapDownloading = true,
                offlineMapStatus = "正在断点续传「$regionName」（不影响其他下载任务）...",
                offlineMapStatusIsError = false,
            )
        }
        var trackedId = regionId
        offlineMapManager.resumeRegion(
            regionId = regionId,
            onRegionIdMigrated = { newId ->
                val oldId = trackedId
                trackedId = newId
                _uiState.update { state ->
                    val existing = state.offlineActiveDownloads[oldId]
                        ?: OfflineDownloadTaskState(newId, regionName)
                    val nextMap = (state.offlineActiveDownloads - oldId) + (newId to existing.copy(regionId = newId))
                    state.copy(offlineActiveDownloads = nextMap)
                }
                refreshOfflineRegions()
            },
            onProgress = { percent, completed, required ->
                _uiState.update { state ->
                    val nextMap = state.offlineActiveDownloads + (
                        trackedId to OfflineDownloadTaskState(trackedId, regionName, percent, completed, required)
                    )
                    state.copy(
                        offlineActiveDownloads = nextMap,
                        offlineMapDownloading = true,
                        offlineMapProgressPercent = nextMap.values.map { it.percent }.average().toInt(),
                        offlineMapStatus = "正在并发下载 ${nextMap.size} 个区域 · 「$regionName」$percent%（$completed/$required）",
                        offlineMapStatusIsError = false,
                    )
                }
            },
            onComplete = {
                _uiState.update { state ->
                    val nextMap = state.offlineActiveDownloads - trackedId
                    state.copy(
                        offlineActiveDownloads = nextMap,
                        offlineMapDownloading = nextMap.isNotEmpty(),
                        offlineMapProgressPercent = if (nextMap.isEmpty()) 100 else nextMap.values.map { it.percent }.average().toInt(),
                        offlineMapStatus = "「$regionName」续传完成",
                        offlineMapStatusIsError = false,
                    )
                }
                refreshOfflineRegions()
            },
            onError = { err ->
                _uiState.update { state ->
                    val nextMap = state.offlineActiveDownloads - trackedId
                    state.copy(
                        offlineActiveDownloads = nextMap,
                        offlineMapDownloading = nextMap.isNotEmpty(),
                        offlineMapStatus = "「$regionName」续传中断: $err（可再次点击续传）",
                        offlineMapStatusIsError = true,
                    )
                }
                refreshOfflineRegions()
            },
        )
    }

    fun renameOfflineRegion(regionId: Long, newName: String) {
        offlineMapManager.renameRegion(
            regionId = regionId,
            newName = newName,
            onDone = {
                _uiState.update {
                    it.copy(
                        offlineMapStatus = "已重命名离线区域为「${newName.trim()}」",
                        offlineMapStatusIsError = false,
                    )
                }
                refreshOfflineRegions()
            },
            onError = { err ->
                _uiState.update {
                    it.copy(
                        offlineMapStatus = "重命名失败: $err",
                        offlineMapStatusIsError = true,
                    )
                }
            },
        )
    }

    fun deleteOfflineRegion(regionId: Long) {
        offlineMapManager.deleteRegion(
            regionId = regionId,
            onDone = {
                OfflineElevationCache.delete(getApplication(), regionId)
                _uiState.update {
                    it.copy(
                        offlineRegionElevations = it.offlineRegionElevations - regionId,
                        offlineMapStatus = "已删除离线地图区域",
                        offlineMapStatusIsError = false,
                    )
                }
                refreshOfflineRegions()
            },
            onError = { err ->
                _uiState.update {
                    it.copy(
                        offlineMapStatus = "删除离线地图失败: $err",
                        offlineMapStatusIsError = true,
                    )
                }
            },
        )
    }

    fun reorderBottomNav(newOrder: List<String>) {
        val normalized = normalizeBottomNavOrder(newOrder)
        _uiState.update { it.copy(settings = it.settings.copy(bottomNavOrder = normalized)) }
        persistSettings()
    }

    fun updateProfile(profile: UserProfile) {
        val normalized = profile.copy(
            shareRecipientEmails = profile.shareRecipientEmails
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct(),
        )
        _uiState.update { it.copy(profile = normalized) }
        persistProfile()
    }

    fun saveCustomGpxPreset(preset: SavedGpxPreset) {
        val current = _uiState.value.savedGpxPresets.filterNot { it.name.equals(preset.name, ignoreCase = true) }
        val updated = current + preset
        prefs.edit().putString("saved_gpx_presets", GpxNamePreset.encodePresets(updated)).apply()
        _uiState.update { it.copy(savedGpxPresets = updated) }
    }

    fun deleteCustomGpxPreset(name: String) {
        val updated = _uiState.value.savedGpxPresets.filterNot { it.name == name }
        prefs.edit().putString("saved_gpx_presets", GpxNamePreset.encodePresets(updated)).apply()
        _uiState.update { it.copy(savedGpxPresets = updated) }
    }

    fun updateGpsLogFileName(value: String) {
        _uiState.update { it.copy(gpsLogFileName = value) }
    }

    fun updateGpsLogDateTime(value: LocalDateTime) {
        _uiState.update { it.copy(gpsLogDateTime = value) }
    }

    fun setGpsLogMode(mode: GpsLogMode) {
        _uiState.update { it.copy(gpsLogMode = mode) }
    }

    fun setGpsRecordStep(step: GpsRecordStep) {
        _uiState.update { it.copy(gpsRecordStep = step) }
    }

    fun enterRecordMode(mode: GpsLogMode) {
        val state = _uiState.value
        val hasInputName = state.gpsLogFileName.isNotBlank()
        val targetStep = if (mode == GpsLogMode.MANUAL) {
            GpsRecordStep.MANUAL_RUNNING
        } else {
            GpsRecordStep.AUTO_SETUP
        }
        _uiState.update { it.copy(gpsLogMode = mode) }

        if (state.gpsLogCurrentFile != null && !hasInputName) {
            _uiState.update { it.copy(gpsRecordStep = targetStep) }
            return
        }
        if (state.gpsLogCurrentFile != null && hasInputName &&
            GpsLogRepository.normalizeGpxFileName(state.gpsLogFileName) == state.gpsLogCurrentFile
        ) {
            _uiState.update { it.copy(gpsRecordStep = targetStep) }
            return
        }
        if (!hasInputName) {
            _uiState.update {
                it.copy(
                    gpsLogStatus = "请先输入记录名称并创建文件",
                    gpsLogStatusIsError = true,
                )
            }
            return
        }

        viewModelScope.launch {
            val fileName = ensureActiveGpsFileCreated()
            if (fileName != null) {
                _uiState.update { it.copy(gpsRecordStep = targetStep) }
            }
        }
    }

    fun setGpsLogPeriodSeconds(value: Int) {
        _uiState.update { it.copy(gpsLogPeriodSeconds = value.coerceIn(5, 3600)) }
    }

    fun setGpsLogFrequencyPerPeriod(value: Int) {
        _uiState.update { it.copy(gpsLogFrequencyPerPeriod = value.coerceIn(1, 20)) }
    }

    fun updateGpsLogImportPath(value: String) {
        _uiState.update { it.copy(gpsLogImportPath = value) }
    }

    fun createGpsLogFile() {
        val state = _uiState.value
        if (state.gpsLogFileName.isBlank()) {
            _uiState.update {
                it.copy(
                    gpsLogStatus = "请先输入记录名称",
                    gpsLogStatusIsError = true,
                )
            }
            return
        }
        viewModelScope.launch {
            ensureActiveGpsFileCreated()
        }
    }

    fun appendManualGpsPoint() {
        val location = latestLocation
        if (location == null) {
            _uiState.update {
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
        viewModelScope.launch {
            val fileName = _uiState.value.gpsLogCurrentFile ?: ensureActiveGpsFileCreated() ?: return@launch
            appendTrackPointToGpx(fileName, location)
        }
    }

    fun toggleAutoGpsRecording() {
        if (_uiState.value.gpsLogAutoRunning) {
            stopAutoGpsRecording()
        } else {
            startAutoGpsRecording()
        }
    }

    fun startAutoGpsRecording() {
        if (_uiState.value.gpsLogAutoRunning || GpsRecordingSession.state.value.isRunning) {
            _uiState.update { it.copy(gpsRecordStep = GpsRecordStep.AUTO_RUNNING) }
            return
        }
        if (!hasLocationPermission()) {
            _uiState.update {
                it.copy(
                    gpsLogStatus = "缺少位置权限，请先授予位置权限后再开始自动记录",
                    gpsLogStatusIsError = true,
                )
            }
            return
        }
        viewModelScope.launch {
            val fileName = _uiState.value.gpsLogCurrentFile ?: ensureActiveGpsFileCreated() ?: return@launch
            val periodSeconds = _uiState.value.gpsLogPeriodSeconds.coerceIn(5, 3600)
            val frequency = _uiState.value.gpsLogFrequencyPerPeriod.coerceIn(1, 20)
            val initialPoints = _uiState.value.gpsLogPointCount

            GpsRecordingService.start(
                context = getApplication(),
                fileName = fileName,
                periodSeconds = periodSeconds,
                frequencyPerPeriod = frequency,
                initialPointCount = initialPoints,
            )
            _uiState.update {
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
        GpsRecordingService.stop(getApplication())
        _uiState.update {
            it.copy(
                gpsLogAutoRunning = false,
                gpsLogStatus = "自动记录已停止",
                gpsLogStatusIsError = false,
            )
        }
    }

    fun finishGpsRecording() {
        val wasRunning = _uiState.value.gpsLogAutoRunning || GpsRecordingSession.state.value.isRunning
        if (wasRunning) {
            GpsRecordingService.stop(getApplication())
        }
        GpsRecordingSession.resetStatus()
        refreshGpsLogFiles()
        _uiState.update {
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

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>()
            val result = runCatching {
                val out = ctx.contentResolver.openOutputStream(uri) ?: error("无法写入目标文件")
                out.use { AppBackupManager.exportToZip(ctx.filesDir, it).getOrThrow() }
            }
            result.onSuccess { summary ->
                _uiState.update {
                    it.copy(
                        backupStatus = "备份成功：${summary.gpxCount} 条轨迹、${summary.photoCount} 张航点照片（不含加密密码）",
                        backupStatusIsError = false,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        backupStatus = "备份失败: ${err.message ?: "未知错误"}",
                        backupStatusIsError = true,
                    )
                }
            }
        }
    }

    fun restoreBackupFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>()
            val result = runCatching {
                val input = ctx.contentResolver.openInputStream(uri) ?: error("无法读取备份文件")
                input.use { AppBackupManager.restoreFromZip(ctx.filesDir, it).getOrThrow() }
            }
            result.onSuccess { summary ->
                _uiState.update {
                    it.copy(
                        backupStatus = "恢复成功：${summary.gpxCount} 条轨迹、${summary.photoCount} 张航点照片",
                        backupStatusIsError = false,
                    )
                }
                refreshGpsLogFiles()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        backupStatus = "恢复失败: ${err.message ?: "文件损坏或格式不符"}",
                        backupStatusIsError = true,
                    )
                }
            }
        }
    }

    fun refreshGpsLogFiles() {
        viewModelScope.launch {
            val rawFiles = gpsLogRepository.listFiles()
            val filesWithCache = rawFiles.map { item ->
                val cached = locationCachePrefs.getString(item.name, null)
                val fallback = if (item.startLatitude != null && item.startLongitude != null) {
                    "${"%.4f".format(Locale.US, item.startLatitude)}, ${"%.4f".format(Locale.US, item.startLongitude)}"
                } else {
                    ""
                }
                item.copy(locationLabel = cached?.takeIf { it.isNotBlank() } ?: fallback)
            }
            _uiState.update { state ->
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
            resolveMissingGpxLocations(rawFiles)
            computeGpxFileSummaries(rawFiles)
        }
    }

    private fun computeGpxFileSummaries(files: List<GpsLogFileItem>) {
        if (files.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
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
                _uiState.update { state ->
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

    private fun resolveMissingGpxLocations(files: List<GpsLogFileItem>) {
        val pending = files.filter { item ->
            item.startLatitude != null &&
                item.startLongitude != null &&
                locationCachePrefs.getString(item.name, null).isNullOrBlank()
        }
        if (pending.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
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
                    _uiState.update { state ->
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

    fun selectGpsLogFile(fileName: String) {
        viewModelScope.launch {
            val count = gpsLogRepository.countTrackPoints(fileName)
            _uiState.update {
                it.copy(
                    gpsLogSelectedFile = fileName,
                    gpsLogStatus = "已选中 $fileName（$count 个轨迹点）",
                    gpsLogStatusIsError = false,
                )
            }
        }
    }

    fun openGpsLogDetail(fileName: String) {
        _uiState.update {
            it.copy(
                gpsLogSelectedFile = fileName,
                gpsLogDetailLoading = true,
            )
        }
        viewModelScope.launch {
            gpsLogRepository.readFileDetail(fileName)
                .onSuccess { detail ->
                    _uiState.update {
                        it.copy(
                            gpsLogDetail = detail,
                            gpsLogDetailLoading = false,
                            gpsLogStatus = "已加载轨迹预览：$fileName（${detail.points.size} 点）",
                            gpsLogStatusIsError = false,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            gpsLogDetailLoading = false,
                            gpsLogStatus = "解析 GPX 失败: ${err.message ?: "格式异常"}",
                            gpsLogStatusIsError = true,
                        )
                    }
                }
        }
    }

    fun cleanGpxTrack(fileName: String) {
        val currentDetail = _uiState.value.gpsLogDetail ?: return
        if (currentDetail.fileName != fileName) return
        val cleanResult = TrackCleaner.clean(currentDetail.points)
        if (cleanResult.totalRemoved == 0) {
            _uiState.update {
                it.copy(gpsLogStatus = "轨迹质量良好，未检测到漂移飞点或重复点", gpsLogStatusIsError = false)
            }
            return
        }
        viewModelScope.launch {
            gpsLogRepository.rewriteCleanedTrack(
                fileName = fileName,
                trackName = currentDetail.trackName,
                points = cleanResult.cleanedPoints,
                waypoints = currentDetail.waypoints,
            ).onSuccess { remaining ->
                _uiState.update {
                    it.copy(
                        gpsLogStatus = "已清理 ${cleanResult.removedSpikes} 个飞点、${cleanResult.removedDuplicates} 个重复点（保留 $remaining 点）",
                        gpsLogStatusIsError = false,
                    )
                }
                openGpsLogDetail(fileName)
                refreshGpsLogFiles()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        gpsLogStatus = "清理失败: ${err.message ?: "写入异常"}",
                        gpsLogStatusIsError = true,
                    )
                }
            }
        }
    }

    fun trimGpsLogTrack(fileName: String, startFraction: Float, endFraction: Float) {
        val currentDetail = _uiState.value.gpsLogDetail ?: return
        if (currentDetail.fileName != fileName) return
        val edited = TrackEditor.trim(
            points = currentDetail.points,
            waypoints = currentDetail.waypoints,
            startFraction = startFraction,
            endFraction = endFraction,
        )
        if (edited.points.size < 2) {
            _uiState.update { it.copy(gpsLogStatus = "裁剪后轨迹点不足，请扩大范围", gpsLogStatusIsError = true) }
            return
        }
        val baseName = fileName.removeSuffix(".gpx") + "_裁剪"
        viewModelScope.launch {
            gpsLogRepository.saveTrackAsNewFile(
                desiredName = baseName,
                trackName = "${currentDetail.trackName} (裁剪)",
                points = edited.points,
                waypoints = edited.waypoints,
            ).onSuccess { newName ->
                _uiState.update {
                    it.copy(
                        gpsLogStatus = "已保存裁剪副本：$newName（${edited.points.size} 点）",
                        gpsLogStatusIsError = false,
                    )
                }
                refreshGpsLogFiles()
                openGpsLogDetail(newName)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        gpsLogStatus = "裁剪保存失败: ${err.message ?: "写入异常"}",
                        gpsLogStatusIsError = true,
                    )
                }
            }
        }
    }

    fun mergeGpsLogTracks(fileNames: List<String>, mergedNameInput: String) {
        if (fileNames.size < 2) {
            _uiState.update { it.copy(gpsLogStatus = "请至少选择 2 条轨迹进行合并", gpsLogStatusIsError = true) }
            return
        }
        viewModelScope.launch {
            val loaded = mutableListOf<Pair<List<GpsTrackPoint>, List<GpsWaypoint>>>()
            fileNames.forEach { name ->
                gpsLogRepository.readFileDetail(name).onSuccess { detail ->
                    loaded.add(detail.points to detail.waypoints)
                }
            }
            val merged = TrackEditor.merge(loaded)
            if (merged.points.isEmpty()) {
                _uiState.update { it.copy(gpsLogStatus = "所选轨迹无有效坐标点，无法合并", gpsLogStatusIsError = true) }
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
                _uiState.update {
                    it.copy(
                        gpsLogStatus = "已合并 ${loaded.size} 条轨迹 -> $newName（${merged.points.size} 点，${merged.waypoints.size} 航点）",
                        gpsLogStatusIsError = false,
                    )
                }
                refreshGpsLogFiles()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        gpsLogStatus = "合并失败: ${err.message ?: "写入异常"}",
                        gpsLogStatusIsError = true,
                    )
                }
            }
        }
    }

    fun shareTrackPoster(detail: GpxTrackDetail) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val locLabel = locationCachePrefs.getString(detail.fileName, "").orEmpty()
                val pngFile = TrackPosterRenderer.renderPosterPng(getApplication(), detail, locLabel)
                val ctx = getApplication<Application>()
                val authority = "${ctx.packageName}.fileprovider"
                val uri = FileProvider.getUriForFile(ctx, authority, pngFile)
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
                ctx.startActivity(chooser)
                pngFile.name
            }.onSuccess { posterName ->
                _uiState.update {
                    it.copy(
                        gpsLogStatus = "已生成离线轨迹海报：$posterName",
                        gpsLogStatusIsError = false,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        gpsLogStatus = "生成海报失败: ${err.message ?: "未知错误"}",
                        gpsLogStatusIsError = true,
                    )
                }
            }
        }
    }

    fun closeGpsLogDetail() {
        _uiState.update { it.copy(gpsLogDetail = null, gpsLogDetailLoading = false) }
    }

    fun setReferenceRoute(fileName: String) {
        viewModelScope.launch {
            gpsLogRepository.readFileDetail(fileName)
                .onSuccess { detail ->
                    alertedWaypointKeys = emptySet()
                    _uiState.update {
                        it.copy(
                            referenceRouteFileName = fileName,
                            referenceRoutePoints = detail.points,
                            referenceRouteWaypoints = detail.waypoints,
                            nearbyWaypointHint = "",
                            gpsLogDetail = null,
                            gpsLogStatus = "已加载参考导航轨迹：$fileName（${detail.points.size} 点，${detail.waypoints.size} 航点）",
                            gpsLogStatusIsError = false,
                        )
                    }
                    syncOffRouteSettingsToSession()
                    latestLocation?.let { evaluateOffRoute(it) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            gpsLogStatus = "加载参考轨迹失败: ${err.message ?: "格式异常"}",
                            gpsLogStatusIsError = true,
                        )
                    }
                }
        }
    }

    fun clearReferenceRoute() {
        alertedWaypointKeys = emptySet()
        _uiState.update {
            it.copy(
                referenceRouteFileName = null,
                referenceRoutePoints = emptyList(),
                referenceRouteWaypoints = emptyList(),
                nearbyWaypointHint = "",
                offRouteDistanceMeters = null,
                routeProgress = null,
                isOffRoute = false,
                trackBackActive = false,
                trackBackGuidance = null,
                gpsLogStatus = "已清除参考导航轨迹",
                gpsLogStatusIsError = false,
            )
        }
        syncOffRouteSettingsToSession()
    }

    fun setOffRouteAlertEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                offRouteAlertEnabled = enabled,
                settings = it.settings.copy(offRouteAlertEnabled = enabled),
            )
        }
        persistSettings()
        syncOffRouteSettingsToSession()
    }

    fun setOffRouteThresholdMeters(meters: Int) {
        val clamped = meters.coerceIn(10, 200)
        _uiState.update {
            it.copy(
                offRouteThresholdMeters = clamped,
                settings = it.settings.copy(offRouteThresholdMeters = clamped),
            )
        }
        persistSettings()
        syncOffRouteSettingsToSession()
        latestLocation?.let { evaluateOffRoute(it) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        _uiState.update { it.copy(settings = it.settings.copy(themeMode = mode)) }
        persistSettings()
    }

    fun setVoiceMilestonesEnabled(enabled: Boolean) {
        _uiState.update { it.copy(settings = it.settings.copy(voiceMilestonesEnabled = enabled)) }
        persistSettings()
        syncOffRouteSettingsToSession()
    }

    fun previewVoiceMilestone() {
        getVoiceAnnouncer().speak(
            VoiceMilestoneAnnouncer.formatMilestoneText(
                kilometer = 1,
                elapsedSeconds = 615L,
                elevationGainMeters = 85.0,
            )
        )
    }

    fun enablePowerSavingSampling() {
        _uiState.update {
            it.copy(
                gpsLogPeriodSeconds = 5,
                gpsLogFrequencyPerPeriod = 1,
                gpsLogStatus = "已切换省电采样模式（5秒/次）",
                gpsLogStatusIsError = false,
            )
        }
        val state = _uiState.value
        if (state.gpsLogAutoRunning && state.gpsLogCurrentFile != null) {
            GpsRecordingService.start(
                context = getApplication(),
                fileName = state.gpsLogCurrentFile,
                periodSeconds = 5,
                frequencyPerPeriod = 1,
                initialPointCount = state.gpsLogPointCount,
            )
        }
    }

    private fun syncOffRouteSettingsToSession() {
        val state = _uiState.value
        GpsRecordingSession.update {
            it.copy(
                referenceRouteFileName = state.referenceRouteFileName,
                referenceRoutePoints = state.referenceRoutePoints,
                offRouteThresholdMeters = state.offRouteThresholdMeters,
                offRouteAlertEnabled = state.offRouteAlertEnabled,
                offRouteDistanceMeters = if (state.referenceRoutePoints.isEmpty()) null else it.offRouteDistanceMeters,
                isOffRoute = if (state.referenceRoutePoints.isEmpty()) false else it.isOffRoute,
                voiceMilestonesEnabled = state.settings.voiceMilestonesEnabled,
            )
        }
    }

    private fun evaluateOffRoute(location: Location) {
        val state = _uiState.value
        val refPoints = state.referenceRoutePoints
        if (refPoints.isEmpty()) return
        val evaluation = OffRouteDetector.evaluate(
            latitude = location.latitude,
            longitude = location.longitude,
            referencePoints = refPoints,
            thresholdMeters = state.offRouteThresholdMeters.toDouble(),
        ) ?: return

        val progress = RouteProgressCalculator.compute(
            currentLat = location.latitude,
            currentLon = location.longitude,
            referencePoints = refPoints,
        )

        _uiState.update {
            it.copy(
                offRouteDistanceMeters = evaluation.distanceMeters,
                routeProgress = progress,
                isOffRoute = evaluation.isOffRoute,
            )
        }

        val now = System.currentTimeMillis()
        if (evaluation.isOffRoute && state.offRouteAlertEnabled && (now - lastOffRouteVibrateMillis) >= 30_000L) {
            lastOffRouteVibrateMillis = now
            triggerOffRouteVibration()
        }
    }

    private fun triggerOffRouteVibration() {
        val app = getApplication<Application>()
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                app.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (vibrator.hasVibrator()) {
                vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 120, 250), -1))
            }
        }
    }

    fun resumeRecordingFile(fileName: String) {
        viewModelScope.launch {
            val detail = gpsLogRepository.readFileDetail(fileName).getOrNull()
            val count = detail?.points?.size ?: gpsLogRepository.countTrackPoints(fileName)
            _uiState.update {
                it.copy(
                    gpsLogSelectedFile = fileName,
                    gpsLogCurrentFile = fileName,
                    gpsLogFileName = fileName.removeSuffix(".gpx"),
                    gpsLogPointCount = count,
                    gpsLogLivePoints = detail?.points ?: emptyList(),
                    gpsLogLiveWaypoints = detail?.waypoints ?: emptyList(),
                    gpsLogStatus = "已加载 $fileName，可继续追加记录（已有 $count 点）",
                    gpsLogStatusIsError = false,
                )
            }
        }
    }

    fun renameGpsLogFile(oldName: String, newNameInput: String) {
        viewModelScope.launch {
            gpsLogRepository.renameFile(oldName, newNameInput)
                .onSuccess { newName ->
                    val cached = locationCachePrefs.getString(oldName, null)
                    if (cached != null) {
                        locationCachePrefs.edit().remove(oldName).putString(newName, cached).apply()
                    }
                    _uiState.update {
                        it.copy(
                            gpsLogStatus = if (newName == oldName) "文件名未变化" else "重命名成功: $oldName -> $newName",
                            gpsLogStatusIsError = false,
                            gpsLogCurrentFile = if (it.gpsLogCurrentFile == oldName) newName else it.gpsLogCurrentFile,
                            gpsLogSelectedFile = if (it.gpsLogSelectedFile == oldName) newName else it.gpsLogSelectedFile,
                            referenceRouteFileName = if (it.referenceRouteFileName == oldName) newName else it.referenceRouteFileName,
                            gpsLogDetail = if (it.gpsLogDetail?.fileName == oldName) {
                                it.gpsLogDetail?.copy(fileName = newName)
                            } else it.gpsLogDetail,
                        )
                    }
                    syncOffRouteSettingsToSession()
                    refreshGpsLogFiles()
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            gpsLogStatus = "重命名失败: ${throwable.message ?: "未知错误"}",
                            gpsLogStatusIsError = true,
                        )
                    }
                }
        }
    }

    fun deleteGpsLogFile(fileName: String) {
        if (_uiState.value.gpsLogCurrentFile == fileName && _uiState.value.gpsLogAutoRunning) {
            stopAutoGpsRecording()
        }
        viewModelScope.launch {
            gpsLogRepository.deleteFile(fileName)
                .onSuccess {
                    locationCachePrefs.edit().remove(fileName).apply()
                    val wasCurrent = _uiState.value.gpsLogCurrentFile == fileName
                    val wasRef = _uiState.value.referenceRouteFileName == fileName
                    if (wasCurrent) {
                        GpsRecordingSession.resetStatus()
                    }
                    _uiState.update {
                        it.copy(
                            gpsLogStatus = "删除成功: $fileName",
                            gpsLogStatusIsError = false,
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
                    if (wasRef) {
                        syncOffRouteSettingsToSession()
                    }
                    refreshGpsLogFiles()
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            gpsLogStatus = "删除失败: ${throwable.message ?: "未知错误"}",
                            gpsLogStatusIsError = true,
                        )
                    }
                }
        }
    }

    fun shareGpsLogFile(fileName: String) {
        viewModelScope.launch {
            gpsLogRepository.resolveShareFile(fileName)
                .onSuccess { file ->
                    val ctx = getApplication<Application>()
                    runCatching {
                        val authority = "${ctx.packageName}.fileprovider"
                        val uri = FileProvider.getUriForFile(ctx, authority, file)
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
                        ctx.startActivity(chooser)
                    }.onFailure { err ->
                        _uiState.update {
                            it.copy(
                                gpsLogStatus = "分享失败: ${err.message ?: "无法打开分享面板"}",
                                gpsLogStatusIsError = true,
                            )
                        }
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            gpsLogStatus = "分享失败: ${err.message ?: "文件不存在"}",
                            gpsLogStatusIsError = true,
                        )
                    }
                }
        }
    }

    fun exportGpsLogFile(fileName: String) {
        viewModelScope.launch {
            gpsLogRepository.exportToInternal(fileName)
                .onSuccess { target ->
                    _uiState.update {
                        it.copy(
                            gpsLogStatus = "已导出至应用目录: ${target.absolutePath}",
                            gpsLogStatusIsError = false,
                        )
                    }
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            gpsLogStatus = "导出失败: ${throwable.message ?: "未知错误"}",
                            gpsLogStatusIsError = true,
                        )
                    }
                }
        }
    }

    fun exportGpsLogFileToUri(fileName: String, uri: Uri) {
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            val streamResult = withContext(Dispatchers.IO) {
                runCatching {
                    resolver.openOutputStream(uri) ?: error("无法打开导出目标")
                }
            }
            streamResult.fold(
                onSuccess = { out ->
                    gpsLogRepository.exportToStream(fileName, out)
                        .onSuccess {
                            _uiState.update {
                                it.copy(
                                    gpsLogStatus = "导出成功: $fileName",
                                    gpsLogStatusIsError = false,
                                )
                            }
                        }
                        .onFailure { err ->
                            _uiState.update {
                                it.copy(
                                    gpsLogStatus = "导出失败: ${err.message ?: "未知错误"}",
                                    gpsLogStatusIsError = true,
                                )
                            }
                        }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            gpsLogStatus = "导出失败: ${err.message ?: "无法写入所选位置"}",
                            gpsLogStatusIsError = true,
                        )
                    }
                },
            )
        }
    }

    fun importGpsLogFileFromUri(uri: Uri, convertGcj02ToWgs84: Boolean = false) {
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            val name = withContext(Dispatchers.IO) { queryDisplayName(uri) ?: "imported.gpx" }
            val streamResult = withContext(Dispatchers.IO) {
                runCatching { resolver.openInputStream(uri) ?: error("无法读取所选文件") }
            }
            streamResult.fold(
                onSuccess = { input ->
                    gpsLogRepository.importFromStream(name, input, convertGcj02ToWgs84)
                        .onSuccess { result ->
                            val convTag = if (result.convertedFromGcj02) " · 已转 WGS-84" else ""
                            _uiState.update {
                                it.copy(
                                    gpsLogStatus = "导入成功 (${result.importFormat.label}${convTag}): ${result.fileItem.name}（${result.pointCount} 个轨迹点）",
                                    gpsLogStatusIsError = false,
                                    gpsLogSelectedFile = result.fileItem.name,
                                )
                            }
                            refreshGpsLogFiles()
                        }
                        .onFailure { err ->
                            _uiState.update {
                                it.copy(
                                    gpsLogStatus = "导入失败: ${err.message ?: "未知错误"}",
                                    gpsLogStatusIsError = true,
                                )
                            }
                        }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            gpsLogStatus = "导入失败: ${err.message ?: "未知错误"}",
                            gpsLogStatusIsError = true,
                        )
                    }
                },
            )
        }
    }

    fun importGpsLogFile(convertGcj02ToWgs84: Boolean = false) {
        val path = _uiState.value.gpsLogImportPath
        viewModelScope.launch {
            gpsLogRepository.importFromPath(path, convertGcj02ToWgs84)
                .onSuccess { result ->
                    val convTag = if (result.convertedFromGcj02) " · 已转 WGS-84" else ""
                    _uiState.update {
                        it.copy(
                            gpsLogStatus = "导入成功 (${result.importFormat.label}${convTag}): ${result.fileItem.name}（${result.pointCount} 个轨迹点）",
                            gpsLogStatusIsError = false,
                            gpsLogSelectedFile = result.fileItem.name,
                        )
                    }
                    refreshGpsLogFiles()
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            gpsLogStatus = "导入失败: ${throwable.message ?: "未知错误"}",
                            gpsLogStatusIsError = true,
                        )
                    }
                }
        }
    }

    fun setPanelRefreshIntervalSeconds(seconds: Int) {
        _uiState.update {
            it.copy(settings = it.settings.copy(panelRefreshIntervalSeconds = seconds.coerceIn(1, 30)))
        }
        persistSettings()
        startInputs(forceRestartLocation = true)
    }

    fun setCompassAutoCalibrationEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(settings = it.settings.copy(compassAutoCalibrationEnabled = enabled))
        }
        persistSettings()
        updateAzimuthDisplay()
    }

    fun setCompassCalibrationMode(enabled: Boolean) {
        _uiState.update { it.copy(compassCalibrationMode = enabled) }
    }

    fun calibrateCompassSetCurrentAsNorth() {
        val targetOffset = normalizeDegrees(-latestAzimuthRawDegrees)
        _uiState.update {
            it.copy(settings = it.settings.copy(compassCalibrationOffsetDegrees = targetOffset))
        }
        persistSettings()
        updateAzimuthDisplay()
    }

    fun resetCompassCalibration() {
        _uiState.update {
            it.copy(settings = it.settings.copy(compassCalibrationOffsetDegrees = 0f))
        }
        persistSettings()
        updateAzimuthDisplay()
    }

    fun resetBottomNavOrder() {
        _uiState.update {
            it.copy(settings = it.settings.copy(bottomNavOrder = listOf("PANEL", "WEATHER", "HOME", "RECORD", "PROFILE")))
        }
        persistSettings()
    }

    fun updateSmtpHost(value: String) {
        updateServiceSettings { it.copy(smtpHost = value.trim()) }
    }

    fun updateSmtpPort(value: Int) {
        updateServiceSettings { it.copy(smtpPort = value.coerceIn(1, 65535)) }
    }

    fun updateSmtpUsername(value: String) {
        updateServiceSettings { it.copy(smtpUsername = value.trim()) }
    }

    fun updateSmtpPassword(value: String) {
        updateServiceSettings { it.copy(smtpPassword = value) }
    }

    fun updateSmtpFromEmail(value: String) {
        updateServiceSettings { it.copy(smtpFromEmail = value.trim()) }
    }

    fun setSmtpUseTls(enabled: Boolean) {
        updateServiceSettings { it.copy(smtpUseTls = enabled) }
    }

    fun setSmtpEnabled(enabled: Boolean) {
        updateServiceSettings { it.copy(smtpEnabled = enabled && it.smtpConfigured) }
    }

    fun sendTestSmtpEmail() {
        val state = _uiState.value
        val smtp = state.settings.serviceIntegration
        val recipients = state.profile.shareRecipientEmails
            .map { it.trim() }
            .filter { it.isNotBlank() && Patterns.EMAIL_ADDRESS.matcher(it).matches() }
            .distinct()

        if (!smtp.smtpConfigured) {
            _uiState.update {
                it.copy(
                    shareEmailStatus = "请先填写完整的 SMTP 配置（主机、端口、账号、密码、发件人）",
                    shareEmailStatusIsError = true,
                )
            }
            return
        }
        if (recipients.isEmpty()) {
            _uiState.update {
                it.copy(
                    shareEmailStatus = "请先在上方添加至少一个有效的共享联系人邮箱",
                    shareEmailStatusIsError = true,
                )
            }
            return
        }
        if (state.shareEmailSending) return

        _uiState.update {
            it.copy(
                shareEmailSending = true,
                shareEmailStatus = "正在发送测试邮件...",
                shareEmailStatusIsError = false,
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val result = SmtpEmailSender.send(
                host = smtp.smtpHost,
                port = smtp.smtpPort,
                useTls = smtp.smtpUseTls,
                username = smtp.smtpUsername,
                password = smtp.smtpPassword,
                fromEmail = smtp.smtpFromEmail,
                toEmails = recipients,
                subject = "AppGo SMTP 测试邮件",
                body = "这是一封来自 AppGo 的 SMTP 测试邮件，说明邮件发送配置已正常工作。",
            )
            _uiState.update {
                if (result.isSuccess) {
                    it.copy(
                        shareEmailSending = false,
                        shareEmailStatus = "测试邮件已发送（${recipients.size} 位收件人）",
                        shareEmailStatusIsError = false,
                    )
                } else {
                    it.copy(
                        shareEmailSending = false,
                        shareEmailStatus = "测试邮件发送失败: ${result.exceptionOrNull()?.message ?: "未知错误"}",
                        shareEmailStatusIsError = true,
                    )
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        sensorStatusJob?.cancel()
        weatherFetchJob?.cancel()
        stopInputs()
        voiceAnnouncerInstance?.shutdown()
        voiceAnnouncerInstance = null
        bleHeartRateManager.release()
        networkMonitor.stop()
    }

    private fun updateServiceSettings(transform: (ServiceIntegrationConfig) -> ServiceIntegrationConfig) {
        _uiState.update { state ->
            val current = state.settings.serviceIntegration
            val changed = transform(current)
            val updated = changed.copy(
                mapEnabled = changed.mapEnabled && changed.mapApiKey.isNotBlank(),
                weatherEnabled = changed.weatherEnabled && changed.weatherApiKey.isNotBlank(),
                shareEnabled = changed.shareEnabled && changed.shareApiKey.isNotBlank(),
                smtpEnabled = changed.smtpEnabled && changed.smtpConfigured,
            )
            state.copy(settings = state.settings.copy(serviceIntegration = updated))
        }
        persistSettings()
    }

    private fun loadSettings() {
        val themeMode = runCatching {
            AppThemeMode.valueOf(
                prefs.getString("app_theme_mode", AppThemeMode.SYSTEM.name) ?: AppThemeMode.SYSTEM.name
            )
        }.getOrElse { AppThemeMode.SYSTEM }
        val offRouteAlertEnabled = prefs.getBoolean("off_route_alert_enabled", true)
        val offRouteThresholdMeters = prefs.getInt("off_route_threshold_meters", 20).coerceIn(10, 200)
        val voiceMilestonesEnabled = prefs.getBoolean("voice_milestones_enabled", false)
        val metricsRaw = prefs.getString("visible_metrics", null)
        val metrics = metricsRaw
            ?.split(",")
            ?.mapNotNull { name -> RecordingMetric.entries.find { it.name == name } }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
            ?: AppSettings().visibleMetrics

        val mapApiKey = SecureSecretStore.decrypt(prefs.getString("map_api_key", "") ?: "")
        val mapUseSystemService = prefs.getBoolean("map_use_system_service", true)
        val mapEnabled = prefs.getBoolean("map_enabled", false) && mapApiKey.isNotBlank()
        val weatherApiKey = SecureSecretStore.decrypt(prefs.getString("weather_api_key", "") ?: "")
        val weatherEnabled = prefs.getBoolean("weather_enabled", false) && weatherApiKey.isNotBlank()
        val shareApiKey = SecureSecretStore.decrypt(prefs.getString("share_api_key", "") ?: "")
        val shareEnabled = prefs.getBoolean("share_enabled", false) && shareApiKey.isNotBlank()
        val smtpHost = prefs.getString("smtp_host", "") ?: ""
        val smtpPort = prefs.getInt("smtp_port", 587).coerceIn(1, 65535)
        val smtpUsername = prefs.getString("smtp_username", "") ?: ""
        val smtpPassword = SecureSecretStore.decrypt(prefs.getString("smtp_password", "") ?: "")
        val smtpFromEmail = prefs.getString("smtp_from_email", "") ?: ""
        val smtpUseTls = prefs.getBoolean("smtp_use_tls", true)
        val smtpEnabled = prefs.getBoolean("smtp_enabled", false)
        val panelRefreshIntervalSeconds = prefs.getInt("panel_refresh_interval_sec", 2).coerceIn(1, 30)
        val compassAutoCalibrationEnabled = prefs.getBoolean("compass_auto_calibration_enabled", true)
        val bottomNavOrder = normalizeBottomNavOrder(
            prefs.getString("bottom_nav_order", null)
                ?.split(",")
                ?.map { it.trim().uppercase(Locale.ROOT) }
                ?: emptyList()
        )
        val compassCalibrationOffsetDegrees = prefs.getFloat("compass_calibration_offset_deg", 0f)

        _uiState.update {
            it.copy(
                offRouteAlertEnabled = offRouteAlertEnabled,
                offRouteThresholdMeters = offRouteThresholdMeters,
                settings = AppSettings(
                    themeMode = themeMode,
                    offRouteAlertEnabled = offRouteAlertEnabled,
                    offRouteThresholdMeters = offRouteThresholdMeters,
                    voiceMilestonesEnabled = voiceMilestonesEnabled,
                    visibleMetrics = metrics,
                    panelRefreshIntervalSeconds = panelRefreshIntervalSeconds,
                    compassAutoCalibrationEnabled = compassAutoCalibrationEnabled,
                    compassCalibrationOffsetDegrees = compassCalibrationOffsetDegrees,
                    bottomNavOrder = bottomNavOrder,
                    serviceIntegration = ServiceIntegrationConfig(
                        mapUseSystemService = mapUseSystemService,
                        mapApiKey = mapApiKey,
                        mapEnabled = mapEnabled,
                        weatherApiKey = weatherApiKey,
                        weatherEnabled = weatherEnabled,
                        shareApiKey = shareApiKey,
                        shareEnabled = shareEnabled,
                        smtpHost = smtpHost,
                        smtpPort = smtpPort,
                        smtpUsername = smtpUsername,
                        smtpPassword = smtpPassword,
                        smtpFromEmail = smtpFromEmail,
                        smtpUseTls = smtpUseTls,
                        smtpEnabled = smtpEnabled,
                    ),
                ),
            )
        }
    }

    private fun loadProfile() {
        val recipients = prefs.getString("profile_share_recipients", null)
            ?.split(";")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.distinct()
            ?: emptyList()
        _uiState.update { it.copy(profile = it.profile.copy(shareRecipientEmails = recipients)) }
    }

    private fun persistSettings() {
        val settings = _uiState.value.settings
        prefs.edit()
            .putString("app_theme_mode", settings.themeMode.name)
            .putBoolean("off_route_alert_enabled", settings.offRouteAlertEnabled)
            .putInt("off_route_threshold_meters", settings.offRouteThresholdMeters)
            .putBoolean("voice_milestones_enabled", settings.voiceMilestonesEnabled)
            .putString("visible_metrics", settings.visibleMetrics.joinToString(",") { it.name })
            .putInt("panel_refresh_interval_sec", settings.panelRefreshIntervalSeconds)
            .putBoolean("compass_auto_calibration_enabled", settings.compassAutoCalibrationEnabled)
            .putFloat("compass_calibration_offset_deg", settings.compassCalibrationOffsetDegrees)
            .putString("bottom_nav_order", normalizeBottomNavOrder(settings.bottomNavOrder).joinToString(","))
            .putString("smtp_host", settings.serviceIntegration.smtpHost)
            .putInt("smtp_port", settings.serviceIntegration.smtpPort)
            .putString("smtp_username", settings.serviceIntegration.smtpUsername)
            .putString("smtp_password", SecureSecretStore.encrypt(settings.serviceIntegration.smtpPassword))
            .putString("smtp_from_email", settings.serviceIntegration.smtpFromEmail)
            .putBoolean("smtp_use_tls", settings.serviceIntegration.smtpUseTls)
            .putBoolean("smtp_enabled", settings.serviceIntegration.smtpEnabled)
            .apply()
    }

    private fun persistProfile() {
        val profile = _uiState.value.profile
        prefs.edit()
            .putString("profile_share_recipients", profile.shareRecipientEmails.joinToString(";"))
            .apply()
    }

    private fun evaluateWaypointProximity(location: Location) {
        val state = _uiState.value
        val now = System.currentTimeMillis()
        // Check reference route waypoints + live waypoints older than 30s (avoid buzzing right after dropping a pin)
        val candidates = (state.referenceRouteWaypoints + state.gpsLogLiveWaypoints.filter {
            it.timestampMillis <= 0L || (now - it.timestampMillis) > 30_000L
        }).distinctBy { WaypointProximityDetector.waypointKey(it) }
        if (candidates.isEmpty()) return

        val check = WaypointProximityDetector.check(
            currentLat = location.latitude,
            currentLon = location.longitude,
            waypoints = candidates,
            alertedKeys = alertedWaypointKeys,
            alertRadiusMeters = 80.0,
        )
        alertedWaypointKeys = check.updatedAlertedKeys
        val hit = check.newlyEntered.firstOrNull() ?: return
        val msg = "前方约 ${hit.distanceMeters.roundToInt()}m 到达航点：${hit.waypoint.name}（${hit.waypoint.category.label}）"
        _uiState.update { it.copy(nearbyWaypointHint = msg) }
        if (state.offRouteAlertEnabled) {
            triggerOffRouteVibration()
        }
        if (state.settings.voiceMilestonesEnabled) {
            runCatching { getVoiceAnnouncer().speak(msg) }
        }
    }

    fun addGpsWaypoint(
        category: WaypointCategory,
        nameInput: String,
        noteInput: String,
        photoFileName: String? = null,
    ) {
        val loc = latestLocation
        if (loc == null) {
            _uiState.update {
                it.copy(
                    gpsLogStatus = "当前无定位信号，无法标记航点",
                    gpsLogStatusIsError = true,
                )
            }
            return
        }
        viewModelScope.launch {
            val fileName = _uiState.value.gpsLogCurrentFile ?: ensureActiveGpsFileCreated() ?: return@launch
            val state = _uiState.value
            val alt = when {
                loc.hasAltitude() -> loc.altitude
                state.hasAltitudeData -> state.currentAltitude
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
                    _uiState.update {
                        it.copy(
                            gpsLogLiveWaypoints = it.gpsLogLiveWaypoints + waypoint,
                            gpsLogStatus = "已标记航点「${waypoint.name}」（${category.label}）",
                            gpsLogStatusIsError = false,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            gpsLogStatus = "标记航点失败: ${err.message ?: "写入异常"}",
                            gpsLogStatusIsError = true,
                        )
                    }
                }
        }
    }

    private suspend fun ensureActiveGpsFileCreated(): String? {
        val state = _uiState.value
        val result = gpsLogRepository.createFile(state.gpsLogFileName, state.gpsLogDateTime)
        return result.fold(
            onSuccess = { created ->
                val existingDetail = if (created.alreadyExisted) {
                    gpsLogRepository.readFileDetail(created.fileItem.name).getOrNull()
                } else null
                _uiState.update {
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
                refreshGpsLogFiles()
                created.fileItem.name
            },
            onFailure = { err ->
                _uiState.update {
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
        val barometerFresh = pressureSensor != null && (now - lastAltitudeSensorMillis) <= 10_000L
        val altitude = when {
            location.hasAltitude() -> location.altitude
            barometerFresh -> _uiState.value.currentAltitude
            else -> null
        }
        val speed = if (location.hasSpeed()) location.speed.toDouble() else null
        val point = GpsTrackPoint(
            latitude = location.latitude,
            longitude = location.longitude,
            altitudeMeters = altitude,
            timestampMillis = location.time.takeIf { it > 0 } ?: now,
            speedMps = speed,
            pressureHpa = if (barometerFresh) latestPressureHpa else null,
            heartRateBpm = _uiState.value.currentHeartRate,
        )
        gpsLogRepository.appendTrackPoint(fileName, point)
            .onSuccess {
                _uiState.update {
                    val nextCount = it.gpsLogPointCount + 1
                    it.copy(
                        gpsLogPointCount = nextCount,
                        gpsLogLivePoints = it.gpsLogLivePoints + point,
                        gpsLogStatus = "已记录点 #$nextCount (${location.latitude.format6()}, ${location.longitude.format6()})",
                        gpsLogStatusIsError = false,
                    )
                }
            }
            .onFailure { err ->
                _uiState.update {
                    it.copy(
                        gpsLogStatus = "写入失败: ${err.message ?: "GPX 结构异常"}",
                        gpsLogStatusIsError = true,
                    )
                }
            }
    }

    private fun queryDisplayName(uri: Uri): String? {
        val resolver = getApplication<Application>().contentResolver
        return runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }

    private fun startSensorStatusMonitor() {
        sensorStatusJob?.cancel()
        sensorStatusJob = viewModelScope.launch {
            while (true) {
                updateSensorStatuses()
                delay(2_000L)
            }
        }
    }

    private fun updateSensorStatuses() {
        val now = System.currentTimeMillis()
        val hasPerm = hasLocationPermission()
        val locationFresh = hasPerm && lastLocationMillis > 0 && (now - lastLocationMillis) <= 15_000L
        val gyroStatus = workStatus(gyroscope != null, now, lastGyroMillis)
        val azimuthStatus = workStatus(rotationVectorSensor != null, now, lastAzimuthMillis)
        val compassStatus = workStatus(magneticSensor != null, now, lastCompassMillis)
        val altitudeStatus = when {
            pressureSensor != null && lastAltitudeSensorMillis > 0 -> workStatus(true, now, lastAltitudeSensorMillis)
            latestLocation?.hasAltitude() == true -> workStatus(true, now, lastLocationMillis)
            pressureSensor != null -> SensorWorkStatus.WARN
            else -> SensorWorkStatus.BAD
        }
        _uiState.update {
            it.copy(
                hasLocationPermission = hasPerm,
                hasLocationFix = if (hasPerm) locationFresh else false,
                gyroWorkStatus = gyroStatus,
                azimuthWorkStatus = azimuthStatus,
                compassWorkStatus = compassStatus,
                altitudeWorkStatus = altitudeStatus,
            )
        }
    }

    private fun startInputs(forceRestartLocation: Boolean = false) {
        if (!monitoringInputs) {
            if (gyroscope != null) {
                sensorManager.registerListener(gyroListener, gyroscope, SensorManager.SENSOR_DELAY_UI)
            }
            if (rotationVectorSensor != null) {
                sensorManager.registerListener(rotationVectorListener, rotationVectorSensor, SensorManager.SENSOR_DELAY_UI)
            }
            if (magneticSensor != null) {
                sensorManager.registerListener(magneticListener, magneticSensor, SensorManager.SENSOR_DELAY_UI)
            }
            if (pressureSensor != null) {
                sensorManager.registerListener(pressureListener, pressureSensor, SensorManager.SENSOR_DELAY_UI)
            }
            monitoringInputs = true
        }

        if (!hasLocationPermission()) return
        if (forceRestartLocation) {
            runCatching { locationManager.removeUpdates(locationListener) }
        }

        val intervalMillis = (_uiState.value.settings.panelRefreshIntervalSeconds * 1000L).coerceAtLeast(1000L)
        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    intervalMillis,
                    0f,
                    locationListener,
                    Looper.getMainLooper(),
                )
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    intervalMillis,
                    0f,
                    locationListener,
                    Looper.getMainLooper(),
                )
            }
        } catch (_: SecurityException) {
            _uiState.update { it.copy(hasLocationFix = false, locationAccuracyMeters = null) }
        }
    }

    private fun stopInputs() {
        sensorManager.unregisterListener(gyroListener)
        sensorManager.unregisterListener(rotationVectorListener)
        sensorManager.unregisterListener(magneticListener)
        sensorManager.unregisterListener(pressureListener)
        runCatching { locationManager.removeUpdates(locationListener) }
        monitoringInputs = false
    }

    private fun workStatus(sensorAvailable: Boolean, nowMillis: Long, lastMillis: Long): SensorWorkStatus {
        if (!sensorAvailable) return SensorWorkStatus.BAD
        if (lastMillis <= 0) return SensorWorkStatus.WARN
        val age = nowMillis - lastMillis
        return when {
            age <= 4_000 -> SensorWorkStatus.GOOD
            age <= 12_000 -> SensorWorkStatus.WARN
            else -> SensorWorkStatus.BAD
        }
    }

    private fun refreshWeatherSnapshot(location: Location? = latestLocation, force: Boolean = false) {
        val lat = location?.latitude ?: _uiState.value.currentLatitude
        val lon = location?.longitude ?: _uiState.value.currentLongitude
        if (lat == null || lon == null) {
            if (force) {
                _uiState.update {
                    it.copy(weatherError = "暂无定位坐标，无法获取实时天气")
                }
            }
            return
        }

        val now = System.currentTimeMillis()
        if (!force && now - lastWeatherUpdateMillis < 600_000L) return
        if (weatherFetchJob?.isActive == true) return

        weatherFetchJob = viewModelScope.launch {
            _uiState.update { it.copy(weatherLoading = true, weatherError = "") }
            OpenMeteoWeatherClient.fetchWeather(lat, lon, nowMillis = now)
                .onSuccess { result ->
                    lastWeatherUpdateMillis = now
                    val msl = result.snapshot.seaLevelPressureHpa
                    if (msl != null && msl in 900f..1100f) {
                        latestSeaLevelPressureHpa = msl
                    }
                    val pressureNow = latestPressureHpa
                    val updatedAlt = if (barometricAltitudeOffsetMeters == null &&
                        msl != null && msl in 900f..1100f && pressureNow != null
                    ) {
                        SensorManager.getAltitude(msl, pressureNow).toDouble()
                    } else null
                    _uiState.update {
                        it.copy(
                            weather = result.snapshot,
                            weatherHourly24h = result.hourly24h,
                            weatherForecast3d = result.forecast3d,
                            weatherForecast7d = result.forecast7d,
                            weatherLoading = false,
                            weatherError = "",
                            currentAltitude = updatedAlt ?: it.currentAltitude,
                            hasAltitudeData = updatedAlt != null || it.hasAltitudeData,
                            altitudeSourceLabel = if (updatedAlt != null) "气压(气象校准)" else it.altitudeSourceLabel,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            weatherLoading = false,
                            weatherError = "天气更新失败：${err.message ?: "请检查网络（离线时保留上次数据）"}",
                        )
                    }
                }
        }
    }

    private fun updateAzimuthDisplay() {
        val location = latestLocation
        val declination = if (location != null) {
            GeomagneticField(
                location.latitude.toFloat(),
                location.longitude.toFloat(),
                location.altitude.toFloat(),
                System.currentTimeMillis(),
            ).declination
        } else {
            0f
        }
        val state = _uiState.value
        val baseAzimuth = latestAzimuthRawDegrees
        val offset = _uiState.value.settings.compassCalibrationOffsetDegrees
        val target = normalizeDegrees(baseAzimuth + declination + offset)
        latestAzimuthDegrees = if (state.settings.compassAutoCalibrationEnabled) {
            val current = latestAzimuthDegrees
            if (current == 0f) {
                target
            } else {
                normalizeDegrees(current + signedAngleDelta(current, target) * 0.25f)
            }
        } else {
            target
        }
        _uiState.update {
            it.copy(
                azimuthDegree = latestAzimuthDegrees,
                magneticDeclinationDegrees = declination,
            )
        }
    }

    private fun normalizeDegrees(degrees: Float): Float {
        var v = degrees % 360f
        if (v < 0f) v += 360f
        return v
    }

    private fun signedAngleDelta(from: Float, to: Float): Float {
        var delta = (to - from + 540f) % 360f - 180f
        if (!delta.isFinite()) delta = 0f
        return delta
    }

    private fun normalizeBottomNavOrder(raw: List<String>): List<String> {
        val default = listOf("PANEL", "WEATHER", "HOME", "RECORD", "PROFILE")
        if (raw.isEmpty()) return default
        val filtered = raw.filter { it in default }.distinct().toMutableList()
        // If upgrading from 4-tab order, insert WEATHER right after PANEL for clean discovery
        if ("WEATHER" !in filtered) {
            val panelIdx = filtered.indexOf("PANEL")
            if (panelIdx >= 0) filtered.add(panelIdx + 1, "WEATHER") else filtered.add(0, "WEATHER")
        }
        default.forEach { if (!filtered.contains(it)) filtered.add(it) }
        return filtered.take(default.size)
    }

    private fun maybeResolveAddress(location: Location) {
        val now = System.currentTimeMillis()
        if (now - lastAddressResolveMillis < 20_000) return
        lastAddressResolveMillis = now

        viewModelScope.launch(Dispatchers.IO) {
            val text = runCatching { resolveAddressText(location) }.getOrDefault("")

            _uiState.update { state ->
                if (text.isNotBlank()) {
                    state.copy(currentAddressText = text)
                } else {
                    state.copy(currentAddressText = "经纬度 ${"%.5f".format(location.latitude)}, ${"%.5f".format(location.longitude)}")
                }
            }
        }
    }

    private suspend fun resolveAddressText(location: Location): String {
        val geocoder = Geocoder(getApplication(), Locale.getDefault())
        val first = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine<Address?> { cont ->
                geocoder.getFromLocation(
                    location.latitude,
                    location.longitude,
                    1,
                    object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            if (cont.isActive) cont.resume(addresses.firstOrNull())
                        }

                        override fun onError(errorMessage: String?) {
                            if (cont.isActive) cont.resume(null)
                        }
                    },
                )
            }
        } else {
            @Suppress("DEPRECATION")
            geocoder.getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()
        }

        return if (first == null) {
            ""
        } else {
            listOfNotNull(
                first.countryName,
                first.adminArea,
                first.subAdminArea,
                first.locality,
                first.subLocality,
                first.thoroughfare,
                first.featureName,
            ).map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" ")
        }
    }

    private fun Double.format6(): String = String.format(Locale.US, "%.6f", this)

    private fun hasLocationPermission(): Boolean {
        val context = getApplication<Application>()
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    companion object {
        /**
         * Returns true only when a location fix is safe to use for calibrating
         * the barometric altimeter. Rejects NETWORK_PROVIDER fixes (which frequently
         * report a bogus 0.0m altitude indoors) and poor horizontal/vertical accuracy.
         */
        fun shouldTrustGpsAltitude(
            provider: String?,
            hasAltitude: Boolean,
            altitudeMeters: Double,
            hasAccuracy: Boolean,
            accuracyMeters: Float,
            hasVerticalAccuracy: Boolean,
            verticalAccuracyMeters: Float,
        ): Boolean {
            if (provider != LocationManager.GPS_PROVIDER) return false
            if (!hasAltitude || !altitudeMeters.isFinite()) return false
            if (hasAccuracy && accuracyMeters > 35f) return false
            if (hasVerticalAccuracy && verticalAccuracyMeters > 25f) return false
            return true
        }
    }
}
