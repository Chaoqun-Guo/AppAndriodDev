package com.gogogo.appgo.service

import androidx.core.content.edit
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.gogogo.appgo.MainActivity
import com.gogogo.appgo.R
import com.gogogo.appgo.data.GpsLogRepositoryProvider
import com.gogogo.appgo.domain.navigation.AltitudeSmoother
import com.gogogo.appgo.domain.navigation.AutoPauseDetector
import com.gogogo.appgo.domain.navigation.AutoPauseTransition
import com.gogogo.appgo.domain.navigation.GpsFilterResult
import com.gogogo.appgo.domain.navigation.GpsQualityFilter
import com.gogogo.appgo.domain.navigation.OffRouteDetector
import com.gogogo.appgo.domain.safety.BaroSample
import com.gogogo.appgo.domain.safety.BaroTrendLevel
import com.gogogo.appgo.domain.safety.BarometricTrendAnalyzer
import com.gogogo.appgo.domain.replay.ReplayDomain
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.widget.AppGoWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Foreground location service for reliable background/screen-off GPX auto-recording,
 * off-route alert notifications, and low-battery warnings.
 */
class GpsRecordingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var locationManager: LocationManager
    private lateinit var sensorManager: SensorManager
    private var pressureSensor: Sensor? = null
    private var voiceAnnouncer: VoiceMilestoneAnnouncer? = null

    private var recordJob: Job? = null
    @Volatile
    private var latestLocation: Location? = null
    @Volatile
    private var latestPressureHpa: Float? = null
    @Volatile
    private var lastPressureMillis: Long = 0L
    @Volatile
    private var lastOffRouteNotifyMillis: Long = 0L
    @Volatile
    private var lowBatteryNotified: Boolean = false
    @Volatile
    private var lastStormAlertNotifyMillis: Long = 0L
    @Volatile
    private var baroSamples: List<BaroSample> = emptyList()
    private val altitudeSmoother = AltitudeSmoother(windowSize = 5, emaAlpha = 0.22, maxSingleStepMeters = 25.0)
    @Volatile
    private var baroOffsetMeters: Double? = null
    @Volatile
    private var lastAltitudeMode: String = ""
    @Volatile
    private var latestLocationAcceptedMillis: Long = 0L

    private var currentFileName: String? = null
    private var periodSeconds: Int = 60
    private var frequencyPerPeriod: Int = 1

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val nowMs = System.currentTimeMillis()
            val cur = latestLocation
            val shouldAccept = cur == null || com.gogogo.appgo.domain.navigation.GpsQualityFilter.shouldAcceptLocationUpdate(
                candidateIsGps = location.provider == LocationManager.GPS_PROVIDER,
                candidateAccuracy = if (location.hasAccuracy()) location.accuracy else null,
                currentIsGps = cur.provider == LocationManager.GPS_PROVIDER,
                currentAccuracy = if (cur.hasAccuracy()) cur.accuracy else null,
                currentAgeMillis = (nowMs - latestLocationAcceptedMillis).coerceAtLeast(0L),
            )
            if (!shouldAccept) return
            latestLocation = location
            latestLocationAcceptedMillis = nowMs
            // Slowly calibrate baro offset ONLY from high-confidence GPS vertical fixes (never NETWORK_PROVIDER!)
            val rawBaroAlt = latestPressureHpa?.let {
                SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, it).toDouble()
            }
            val trusted = AltitudeSmoother.shouldTrustAltitudeFix(
                isGpsProvider = location.provider == LocationManager.GPS_PROVIDER,
                hasAltitude = location.hasAltitude(),
                altitudeMeters = location.altitude,
                accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
                verticalAccuracyMeters = if (location.hasVerticalAccuracy()) {
                    location.verticalAccuracyMeters
                } else null,
                strictForBaroCalibration = true,
            )
            if (trusted && rawBaroAlt != null) {
                val target = location.altitude - rawBaroAlt
                baroOffsetMeters = AltitudeSmoother.updateBaroOffsetMeters(baroOffsetMeters, target)
            }
            evaluateBackgroundOffRoute(location)
        }

        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    private val pressureListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type != Sensor.TYPE_PRESSURE) return
            val value = event.values.getOrNull(0) ?: return
            latestPressureHpa = value
            val nowMs = System.currentTimeMillis()
            lastPressureMillis = nowMs
            checkBarometricStormAlert(value, nowMs)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        pressureSensor = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)
        voiceAnnouncer = VoiceMilestoneAnnouncer(this)
        ensureNotificationChannels()
    }

    private fun ls(resId: Int, vararg args: Any): String =
        com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(this, resId, *args)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRecordingInternal(statusMessage = ls(R.string.svc_stopped))
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val fileName = intent.getStringExtra(EXTRA_FILE_NAME)
                if (fileName.isNullOrBlank()) {
                    GpsRecordingSession.update {
                        it.copy(
                            isRunning = false,
                            statusMessage = ls(R.string.svc_err_no_file),
                            isError = true,
                        )
                    }
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!hasLocationPermission()) {
                    GpsRecordingSession.update {
                        it.copy(
                            isRunning = false,
                            statusMessage = ls(R.string.svc_err_no_perm),
                            isError = true,
                        )
                    }
                    stopSelf()
                    return START_NOT_STICKY
                }

                periodSeconds = intent.getIntExtra(EXTRA_PERIOD_SECONDS, 60).coerceIn(5, 3600)
                frequencyPerPeriod = intent.getIntExtra(EXTRA_FREQUENCY_PER_PERIOD, 1).coerceIn(1, 20)
                val initialPointCount = intent.getIntExtra(EXTRA_INITIAL_POINT_COUNT, 0).coerceAtLeast(0)
                currentFileName = fileName
                lowBatteryNotified = false
                lastStormAlertNotifyMillis = 0L
                val prefs = getSharedPreferences("appgo_settings", Context.MODE_PRIVATE)
                baroSamples = BarometricTrendAnalyzer.decode(prefs.getString("baro_history_samples", null))
                val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
                val startPct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }
                GpsRecordingSession.update {
                    it.copy(
                        recordingStartMillis = System.currentTimeMillis(),
                        recordingStartBatteryPercent = startPct,
                    )
                }

                val notification = buildOngoingNotification(
                    fileName = fileName,
                    pointCount = initialPointCount,
                    statusLine = ls(R.string.svc_notif_started, periodSeconds, frequencyPerPeriod),
                )
                try {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
                    )
                } catch (e: SecurityException) {
                    GpsRecordingSession.update {
                        it.copy(
                            isRunning = false,
                            statusMessage = ls(R.string.svc_err_fgs_denied, e.message ?: ls(R.string.svc_err_check_perm)),
                            isError = true,
                        )
                    }
                    stopSelf()
                    return START_NOT_STICKY
                }

                startLocationAndPressureUpdates()
                startAutoRecordLoop(fileName, initialPointCount)
                return START_REDELIVER_INTENT
            }

            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopUpdatesAndLoop()
        voiceAnnouncer?.shutdown()
        voiceAnnouncer = null
        serviceScope.cancel()
        if (GpsRecordingSession.state.value.isRunning) {
            GpsRecordingSession.update { it.copy(isRunning = false) }
        }
        AppGoWidgetProvider.refreshAll(this)
        RecordTileService.requestRefresh(this)
        super.onDestroy()
    }

    private fun startLocationAndPressureUpdates() {
        val intervalMillis = ((periodSeconds * 1000L) / frequencyPerPeriod).coerceIn(1000L, 15_000L)
        runCatching { locationManager.removeUpdates(locationListener) }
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
            stopRecordingInternal(ls(R.string.svc_err_perm_revoked), isError = true)
        }

        pressureSensor?.let { sensor ->
            sensorManager.unregisterListener(pressureListener)
            sensorManager.registerListener(pressureListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    private fun startAutoRecordLoop(fileName: String, initialPointCount: Int) {
        val repository = GpsLogRepositoryProvider.get(this)
        val intervalMillis = ((periodSeconds * 1000L) / frequencyPerPeriod).coerceAtLeast(1000L)
        saveActiveMarker(this, fileName, periodSeconds, frequencyPerPeriod)

        GpsRecordingSession.update {
            it.copy(
                isRunning = true,
                isAutoPaused = false,
                fileName = fileName,
                pointCount = initialPointCount,
                periodSeconds = periodSeconds,
                frequencyPerPeriod = frequencyPerPeriod,
                statusMessage = ls(R.string.svc_status_started, periodSeconds, frequencyPerPeriod),
                isError = false,
            )
        }
        AppGoWidgetProvider.refreshAll(this)
        RecordTileService.requestRefresh(this)

        recordJob?.cancel()
        recordJob = serviceScope.launch {
            // Re-read persisted GPX point count so START_REDELIVER_INTENT restarts don't reset progress
            var count = maxOf(initialPointCount, repository.countTrackPoints(fileName))
            var lastAcceptedPoint: GpsTrackPoint? = null
            var filteredCount = 0
            var cumulativeDistanceMeters = 0.0
            var cumulativeGainMeters = 0.0
            var eleAnchor: Double? = null
            var lastAnnouncedKm = 0
            var lastConsumedLocationTimeMillis = -1L
            val autoPauseDetector = AutoPauseDetector()
            var lastSamplingTier = com.gogogo.appgo.domain.navigation.SamplingTier.NORMAL
            fun nextDelayMillis(): Long {
                val plan = com.gogogo.appgo.domain.navigation.AdaptiveSamplingAdvisor.compute(
                    baseIntervalMillis = intervalMillis,
                    batteryPercent = GpsRecordingSession.state.value.batteryPercent,
                    isAutoPaused = autoPauseDetector.isPaused,
                )
                if (plan.tier != lastSamplingTier) {
                    lastSamplingTier = plan.tier
                    if (plan.tier != com.gogogo.appgo.domain.navigation.SamplingTier.NORMAL) {
                        val sec = (plan.intervalMillis / 1000L).coerceAtLeast(1L)
                        GpsRecordingSession.update {
                            it.copy(statusMessage = ls(R.string.svc_status_power_save, sec), isError = false)
                        }
                    }
                }
                return plan.intervalMillis
            }
            altitudeSmoother.reset()
            baroOffsetMeters = GpsRecordingSession.state.value.barometricOffsetMeters
            val sessionStartMillis = System.currentTimeMillis()
            while (true) {
                checkBatteryLevel()
                val loc = latestLocation
                if (loc != null) {
                    val now = System.currentTimeMillis()
                    if (loc.time > 0L && loc.time == lastConsumedLocationTimeMillis) {
                        delay(nextDelayMillis())
                        continue
                    }
                    val pressureFresh = pressureSensor != null && (now - lastPressureMillis) <= 10_000L
                    val manualQnh = com.gogogo.appgo.data.BarometricCalibrationStore.getCustomQnhOrNull(this@GpsRecordingService)
                    val settingsPrefs = getSharedPreferences("appgo_settings", Context.MODE_PRIVATE)
                    val cachedMslTs = settingsPrefs.getLong("last_sea_level_pressure_ts", 0L)
                    val cachedMslFresh = (now - cachedMslTs) in 0L..MSL_MAX_AGE_MS
                    val msl = GpsRecordingSession.state.value.seaLevelPressureHpa
                        ?.takeIf { it in 900f..1100f }
                        ?: settingsPrefs.getFloat("last_sea_level_pressure_hpa", -1f)
                            .takeIf { cachedMslFresh && it in 900f..1100f }
                    val trustedGpsAlt = if (AltitudeSmoother.shouldTrustAltitudeFix(
                            isGpsProvider = loc.provider == LocationManager.GPS_PROVIDER,
                            hasAltitude = loc.hasAltitude(),
                            altitudeMeters = loc.altitude,
                            accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else null,
                            verticalAccuracyMeters = if (loc.hasVerticalAccuracy()) {
                                loc.verticalAccuracyMeters
                            } else null,
                        )
                    ) loc.altitude else null
                    val resolved = com.gogogo.appgo.domain.safety.BarometricAltitudeResolver.resolve(
                        pressureFresh = pressureFresh,
                        pressureHpa = latestPressureHpa,
                        manualQnhHpa = manualQnh,
                        seaLevelPressureHpa = msl,
                        baroOffsetMeters = baroOffsetMeters,
                        trustedGpsAltitudeMeters = trustedGpsAlt,
                    )
                    val rawCandidateAlt = resolved.altitudeMeters
                    val modeTag = if (resolved.mode != com.gogogo.appgo.domain.safety.AltitudeSourceMode.NONE) {
                        resolved.mode.name
                    } else {
                        lastAltitudeMode
                    }
                    if (modeTag.isNotEmpty() && modeTag != lastAltitudeMode && rawCandidateAlt != null) {
                        val prevAlt = altitudeSmoother.current()
                        lastAltitudeMode = modeTag
                        // Only reset smoother if switching across a large jump (>25m) to avoid jittery dips
                        if (prevAlt == null || kotlin.math.abs(rawCandidateAlt - prevAlt) > 25.0) {
                            altitudeSmoother.reset()
                        }
                    }
                    val altitude = rawCandidateAlt?.let { altitudeSmoother.push(it) } ?: altitudeSmoother.current()
                    val point = GpsTrackPoint(
                        latitude = loc.latitude,
                        longitude = loc.longitude,
                        altitudeMeters = altitude,
                        timestampMillis = loc.time.takeIf { it > 0 } ?: now,
                        speedMps = if (loc.hasSpeed()) loc.speed.toDouble() else null,
                        pressureHpa = if (pressureFresh) latestPressureHpa else null,
                        heartRateBpm = GpsRecordingSession.state.value.currentHeartRateBpm,
                    )
                    if (loc.time > 0L) lastConsumedLocationTimeMillis = loc.time
                    val accuracy = if (loc.hasAccuracy()) loc.accuracy else null
                    val speedOpt = if (loc.hasSpeed()) loc.speed.toDouble() else null
                    when (autoPauseDetector.evaluate(loc.latitude, loc.longitude, speedOpt, point.timestampMillis)) {
                        AutoPauseTransition.PAUSED -> {
                            GpsRecordingSession.update {
                                it.copy(
                                    isAutoPaused = true,
                                    statusMessage = ls(R.string.svc_status_autopause),
                                    isError = false,
                                )
                            }
                            updateOngoingNotification(fileName, count, ls(R.string.svc_notif_autopause, count))
                            delay(nextDelayMillis())
                            continue
                        }
                        AutoPauseTransition.RESUMED -> {
                            GpsRecordingSession.update {
                                it.copy(
                                    isAutoPaused = false,
                                    statusMessage = ls(R.string.svc_status_autoresume),
                                    isError = false,
                                )
                            }
                        }
                        AutoPauseTransition.NONE -> {
                            if (autoPauseDetector.isPaused) {
                                updateOngoingNotification(fileName, count, ls(R.string.svc_notif_autopause, count))
                                delay(nextDelayMillis())
                                continue
                            }
                        }
                    }
                    when (val filterRes = GpsQualityFilter.evaluate(point, accuracy, lastAcceptedPoint)) {
                        is GpsFilterResult.Reject -> {
                            filteredCount += 1
                            val skipMsg = ls(R.string.svc_status_filtered, filterRes.reason, filteredCount)
                            GpsRecordingSession.update {
                                it.copy(statusMessage = skipMsg, isError = false)
                            }
                            updateOngoingNotification(fileName, count, ls(R.string.svc_notif_filtered, count, filteredCount))
                        }
                        is GpsFilterResult.Accept -> {
                            repository.appendTrackPoint(fileName, point)
                                .onSuccess {
                                    count += 1
                                    val prevAccepted = lastAcceptedPoint
                                    if (prevAccepted != null) {
                                        cumulativeDistanceMeters += ReplayDomain.haversineMeters(
                                            prevAccepted.latitude,
                                            prevAccepted.longitude,
                                            point.latitude,
                                            point.longitude,
                                        )
                                    }
                                    point.altitudeMeters?.takeIf { it.isFinite() }?.let { ele ->
                                        val anchor = eleAnchor
                                        if (anchor == null) {
                                            eleAnchor = ele
                                        } else {
                                            val dEle = ele - anchor
                                            if (kotlin.math.abs(dEle) >= 3.0) {
                                                if (dEle > 0.0) cumulativeGainMeters += dEle
                                                eleAnchor = ele
                                            }
                                        }
                                    }
                                    val completedKm = (cumulativeDistanceMeters / 1000.0).toInt()
                                    if (completedKm > lastAnnouncedKm) {
                                        lastAnnouncedKm = completedKm
                                        if (GpsRecordingSession.state.value.voiceMilestonesEnabled) {
                                            val elapsedSec = ((point.timestampMillis - sessionStartMillis) / 1000L).coerceAtLeast(1L)
                                            val langTag = com.gogogo.appgo.ui.theme.AppLanguageHelper.currentLanguageTag(this@GpsRecordingService)
                                            val isZhVoice = if (langTag.isNotBlank()) langTag.startsWith("zh", ignoreCase = true) else java.util.Locale.getDefault().language.equals("zh", ignoreCase = true)
                                            voiceAnnouncer?.speak(
                                                VoiceMilestoneAnnouncer.formatMilestoneText(
                                                    kilometer = completedKm,
                                                    elapsedSeconds = elapsedSec,
                                                    elevationGainMeters = cumulativeGainMeters,
                                                    isZh = isZhVoice,
                                                )
                                            )
                                        }
                                    }
                                    lastAcceptedPoint = point
                                    val status = ls(R.string.svc_status_recorded_pt, count, loc.latitude, loc.longitude)
                                    GpsRecordingSession.update {
                                        it.copy(
                                            pointCount = count,
                                            statusMessage = status,
                                            isError = false,
                                            lastLatitude = loc.latitude,
                                            lastLongitude = loc.longitude,
                                            lastAltitudeMeters = altitude,
                                            lastRecordedPoint = point,
                                        )
                                    }
                                    val navCue = GpsRecordingSession.state.value.navSummary
                                    val notifLine = if (!navCue.isNullOrBlank()) {
                                        ls(R.string.svc_notif_points_cue, count, navCue)
                                    } else {
                                        ls(R.string.svc_notif_points, count)
                                    }
                                    updateOngoingNotification(fileName, count, notifLine)
                                    AppGoWidgetProvider.refreshAll(this@GpsRecordingService)
                                    RecordTileService.requestRefresh(this@GpsRecordingService)
                                }
                                .onFailure { err ->
                                    val msg = ls(R.string.svc_status_write_fail, err.message ?: ls(R.string.svc_status_write_fail_fallback))
                                    GpsRecordingSession.update {
                                        it.copy(statusMessage = msg, isError = true)
                                    }
                                    updateOngoingNotification(fileName, count, msg)
                                }
                        }
                    }
                } else {
                    val waitMsg = ls(R.string.svc_status_waiting_gps)
                    GpsRecordingSession.update {
                        it.copy(statusMessage = waitMsg, isError = false)
                    }
                    updateOngoingNotification(fileName, count, waitMsg)
                }
                delay(nextDelayMillis())
            }
        }
    }

    private fun evaluateBackgroundOffRoute(location: Location) {
        val session = GpsRecordingSession.state.value
        val refPoints = session.referenceRoutePoints
        if (refPoints.isEmpty()) return

        val evaluation = OffRouteDetector.evaluate(
            latitude = location.latitude,
            longitude = location.longitude,
            referencePoints = refPoints,
            thresholdMeters = session.offRouteThresholdMeters.toDouble(),
        ) ?: return

        GpsRecordingSession.update {
            it.copy(
                offRouteDistanceMeters = evaluation.distanceMeters,
                isOffRoute = evaluation.isOffRoute,
            )
        }

        val now = System.currentTimeMillis()
        if (evaluation.isOffRoute && session.offRouteAlertEnabled &&
            (now - lastOffRouteNotifyMillis) >= ALERT_COOLDOWN_MS
        ) {
            lastOffRouteNotifyMillis = now
            postAlertNotification(
                id = OFF_ROUTE_NOTIFICATION_ID,
                title = ls(R.string.svc_alert_offroute_title),
                body = ls(R.string.svc_alert_offroute_body, evaluation.distanceMeters, session.offRouteThresholdMeters),
            )
        }
    }

    private fun checkBatteryLevel() {
        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (pct !in 0..100) return

        val isLow = pct <= LOW_BATTERY_THRESHOLD_PERCENT
        GpsRecordingSession.update {
            it.copy(
                batteryPercent = pct,
                lowBatteryWarning = isLow,
                recordingStartBatteryPercent = it.recordingStartBatteryPercent ?: pct,
            )
        }

        if (isLow && !lowBatteryNotified) {
            lowBatteryNotified = true
            postAlertNotification(
                id = LOW_BATTERY_NOTIFICATION_ID,
                title = ls(R.string.svc_alert_lowbat_title, pct),
                body = ls(R.string.svc_alert_lowbat_body),
            )
        } else if (!isLow) {
            lowBatteryNotified = false
        }
    }

    private fun checkBarometricStormAlert(pressureHpa: Float, nowMs: Long) {
        val updated = BarometricTrendAnalyzer.recordSample(baroSamples, nowMs, pressureHpa)
        if (updated !== baroSamples) {
            baroSamples = updated
            // Persist samples so screen-off trend history survives service restarts
            getSharedPreferences("appgo_settings", Context.MODE_PRIVATE).edit {
                putString("baro_history_samples", BarometricTrendAnalyzer.encode(updated))
            }
            val trend = BarometricTrendAnalyzer.analyze(
                updated,
                nowMs,
                sensitivity = com.gogogo.appgo.data.BarometricCalibrationStore.loadSensitivity(this),
            )
            if (trend.level == BaroTrendLevel.STORM_ALERT &&
                nowMs - lastStormAlertNotifyMillis >= STORM_ALERT_COOLDOWN_MS
            ) {
                lastStormAlertNotifyMillis = nowMs
                val drop = kotlin.math.abs(trend.deltaHpa ?: 0f)
                postAlertNotification(
                    id = STORM_ALERT_NOTIFICATION_ID,
                    title = ls(R.string.storm_notif_title),
                    body = ls(R.string.storm_notif_body, trend.windowMinutes, "%.1f".format(drop)),
                )
            }
        }
    }

    private fun stopRecordingInternal(statusMessage: String, isError: Boolean = false) {
        stopUpdatesAndLoop()
        clearActiveMarker(this)
        GpsRecordingSession.update {
            it.copy(
                isRunning = false,
                isAutoPaused = false,
                statusMessage = statusMessage,
                isError = isError,
            )
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopUpdatesAndLoop() {
        recordJob?.cancel()
        recordJob = null
        runCatching { locationManager.removeUpdates(locationListener) }
        sensorManager.unregisterListener(pressureListener)
    }

    private fun ensureNotificationChannels() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ongoingChannel = NotificationChannel(
            CHANNEL_ID,
            ls(R.string.svc_channel_ongoing_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = ls(R.string.svc_channel_ongoing_desc)
            setShowBadge(false)
        }
        val alertChannel = NotificationChannel(
            ALERT_CHANNEL_ID,
            ls(R.string.svc_channel_alert_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = ls(R.string.svc_channel_alert_desc)
            enableVibration(true)
        }
        manager.createNotificationChannel(ongoingChannel)
        manager.createNotificationChannel(alertChannel)
    }

    private fun updateOngoingNotification(fileName: String, pointCount: Int, statusLine: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildOngoingNotification(fileName, pointCount, statusLine))
    }

    private fun postAlertNotification(id: Int, title: String, body: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openPending = buildOpenAppPendingIntent()
        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_home)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .build()
        runCatching { manager.notify(id, notification) }
    }

    private fun buildOpenAppPendingIntent(): PendingIntent {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildOngoingNotification(
        fileName: String,
        pointCount: Int,
        statusLine: String,
    ): Notification {
        val openPending = buildOpenAppPendingIntent()
        val stopIntent = Intent(this, GpsRecordingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val navCue = GpsRecordingSession.state.value.navSummary
        val contentTitle = if (!navCue.isNullOrBlank()) navCue else ls(R.string.svc_notif_recording_title, fileName)
        val bigText = if (!navCue.isNullOrBlank()) "$navCue\n$statusLine · $fileName" else statusLine
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_home)
            .setContentTitle(contentTitle)
            .setContentText(statusLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setSubText(ls(R.string.svc_notif_points, pointCount))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(0, ls(R.string.svc_notif_stop_action), stopPending)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    companion object {
        private const val CHANNEL_ID = "gps_recording_channel"
        private const val ALERT_CHANNEL_ID = "gps_alert_channel"
        private const val NOTIFICATION_ID = 1001
        private const val OFF_ROUTE_NOTIFICATION_ID = 1002
        private const val LOW_BATTERY_NOTIFICATION_ID = 1003
        private const val STORM_ALERT_NOTIFICATION_ID = 1004
        private const val ALERT_COOLDOWN_MS = 30_000L
        private const val STORM_ALERT_COOLDOWN_MS = 60L * 60L * 1000L
        private const val MSL_MAX_AGE_MS = 24L * 60L * 60L * 1000L
        private const val LOW_BATTERY_THRESHOLD_PERCENT = 15

        const val ACTION_START = "com.gogogo.appgo.action.START_GPS_RECORDING"
        const val ACTION_STOP = "com.gogogo.appgo.action.STOP_GPS_RECORDING"

        const val EXTRA_FILE_NAME = "extra_file_name"
        const val EXTRA_PERIOD_SECONDS = "extra_period_seconds"
        const val EXTRA_FREQUENCY_PER_PERIOD = "extra_frequency_per_period"
        const val EXTRA_INITIAL_POINT_COUNT = "extra_initial_point_count"

        fun start(
            context: Context,
            fileName: String,
            periodSeconds: Int,
            frequencyPerPeriod: Int,
            initialPointCount: Int,
        ) {
            val intent = Intent(context, GpsRecordingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_FILE_NAME, fileName)
                putExtra(EXTRA_PERIOD_SECONDS, periodSeconds)
                putExtra(EXTRA_FREQUENCY_PER_PERIOD, frequencyPerPeriod)
                putExtra(EXTRA_INITIAL_POINT_COUNT, initialPointCount)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            clearActiveMarker(context)
            val intent = Intent(context, GpsRecordingService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        private const val PREFS_RECOVERY = "appgo_recording_recovery"
        private const val KEY_ACTIVE_FILE = "active_recording_file"
        private const val KEY_ACTIVE_PERIOD = "active_recording_period"
        private const val KEY_ACTIVE_FREQ = "active_recording_freq"

        data class ActiveRecordingMarker(
            val fileName: String,
            val periodSeconds: Int,
            val frequencyPerPeriod: Int,
        )

        fun saveActiveMarker(context: Context, fileName: String, periodSeconds: Int, freq: Int) {
            context.applicationContext.getSharedPreferences(PREFS_RECOVERY, Context.MODE_PRIVATE)
                .edit {
                putString(KEY_ACTIVE_FILE, fileName)
                putInt(KEY_ACTIVE_PERIOD, periodSeconds)
                putInt(KEY_ACTIVE_FREQ, freq)
            }
        }

        fun clearActiveMarker(context: Context) {
            context.applicationContext.getSharedPreferences(PREFS_RECOVERY, Context.MODE_PRIVATE)
                .edit {
                remove(KEY_ACTIVE_FILE)
                remove(KEY_ACTIVE_PERIOD)
                remove(KEY_ACTIVE_FREQ)
            }
        }

        fun loadActiveMarker(context: Context): ActiveRecordingMarker? {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_RECOVERY, Context.MODE_PRIVATE)
            val file = prefs.getString(KEY_ACTIVE_FILE, null)?.takeIf { it.isNotBlank() } ?: return null
            return ActiveRecordingMarker(
                fileName = file,
                periodSeconds = prefs.getInt(KEY_ACTIVE_PERIOD, 5).coerceIn(5, 3600),
                frequencyPerPeriod = prefs.getInt(KEY_ACTIVE_FREQ, 1).coerceIn(1, 20),
            )
        }
    }
}
