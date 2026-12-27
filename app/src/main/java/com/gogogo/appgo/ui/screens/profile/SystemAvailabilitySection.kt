package com.gogogo.appgo.ui.screens.profile

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.SystemAvailabilityCollector
import com.gogogo.appgo.domain.system.EndpointProbeResult
import com.gogogo.appgo.domain.system.ReadinessLevel
import com.gogogo.appgo.domain.system.RuntimeEstimator
import com.gogogo.appgo.domain.system.SystemAvailabilityReport
import com.gogogo.appgo.service.BleHrConnectionState
import com.gogogo.appgo.service.GpsRecordingSession
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.formatDuration
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Collapsible System Readiness & Runtime drawer in Profile.
 * Shows estimated App remaining runtime (3 tiers + cold derating + live drain calibration),
 * hardware/sensor availability, storage breakdown with safe temp cache cleanup, and on-demand probes.
 */
@Composable
internal fun SystemAvailabilitySection(
    uiState: AppUiState,
    appSessionStartMillis: Long,
    expanded: Boolean,
    onToggleExpanded: (Boolean) -> Unit,
    permissionsExpanded: Boolean,
    onTogglePermissions: (Boolean) -> Unit,
    onRequestSinglePermission: (String) -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onEstimatedRuntimeText: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sem = appSemanticColors()
    var refreshTick by remember { mutableIntStateOf(0) }
    var probeResults by remember { mutableStateOf<List<EndpointProbeResult>>(emptyList()) }
    var probing by remember { mutableStateOf(false) }
    var cacheFeedback by remember { mutableStateOf("") }

    val session = remember(uiState.gpsLogAutoRunning, uiState.batteryPercent, refreshTick) {
        GpsRecordingSession.state.value
    }
    val recordingDurationSec = if (session.isRunning && session.recordingStartMillis != null) {
        ((System.currentTimeMillis() - session.recordingStartMillis) / 1000L).coerceAtLeast(0L)
    } else 0L
    val recordingDropPct = if (session.isRunning &&
        session.recordingStartBatteryPercent != null &&
        session.batteryPercent != null
    ) {
        (session.recordingStartBatteryPercent - session.batteryPercent).coerceAtLeast(0)
    } else 0

    var report by remember { mutableStateOf<SystemAvailabilityReport?>(null) }

    LaunchedEffect(
        expanded,
        refreshTick,
        uiState.batteryPercent,
        uiState.isOffline,
        uiState.batteryOptimizationIgnored,
        uiState.gpsLogAutoRunning,
        uiState.gpsLogPeriodSeconds,
        uiState.offlineRegions.size,
        uiState.bleHeartRate.connectionState,
    ) {
        report = SystemAvailabilityCollector.collect(
            context = context,
            hasLocationPermission = uiState.hasLocationPermission,
            hasOfflineMaps = uiState.offlineRegions.isNotEmpty(),
            activeSamplingSeconds = uiState.gpsLogPeriodSeconds,
            bleConnected = uiState.bleHeartRate.connectionState == BleHrConnectionState.CONNECTED,
            keepScreenOn = false,
            appSessionStartMillis = appSessionStartMillis,
            recordingServiceRunning = session.isRunning,
            recordingDurationSeconds = recordingDurationSec,
            recordingDropPercent = recordingDropPct,
            isOffline = uiState.isOffline,
        )
    }

    val currentReport = report
    val readinessBadge = when (currentReport?.readiness?.level) {
        ReadinessLevel.READY -> Triple(stringResource(R.string.sys_avail_badge_ready), sem.safe, sem.safeBg)
        ReadinessLevel.CAUTION -> Triple(
            stringResource(R.string.sys_avail_badge_caution, currentReport.readiness.issueCount),
            sem.warn,
            sem.warnBg,
        )
        ReadinessLevel.ACTION_NEEDED -> Triple(
            stringResource(R.string.sys_avail_badge_action, currentReport.readiness.issueCount),
            sem.danger,
            sem.dangerBg,
        )
        null -> Triple("—", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh)
    }
    val estText = currentReport?.let { RuntimeEstimator.formatHoursCompact(it.runtime.activeHours) } ?: "--"
    LaunchedEffect(estText) { onEstimatedRuntimeText(estText) }
    val grantedCount = uiState.permissionStatuses.count { it.granted }
    val totalPerms = uiState.permissionStatuses.size
    val freeText = currentReport?.let {
        if (it.storage.deviceAvailableBytes >= 0) RuntimeEstimator.formatBytes(it.storage.deviceAvailableBytes) else "--"
    } ?: "--"

    SettingsDrawerRow(
        icon = ProfileIconKind.ACTIVITY,
        iconTint = readinessBadge.second,
        title = stringResource(R.string.sys_avail_title),
        subtitle = stringResource(R.string.sys_avail_subtitle, estText, freeText, grantedCount, totalPerms),
        badgeText = readinessBadge.first,
        badgeFg = readinessBadge.second,
        badgeBg = readinessBadge.third,
        expanded = expanded,
        onToggle = {
            val next = !expanded
            onToggleExpanded(next)
            if (next) refreshTick++
        },
    ) {
        if (currentReport == null) return@SettingsDrawerRow

        // Readiness issues with quick action shortcuts
        if (currentReport.readiness.issues.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    currentReport.readiness.issues.forEach { code ->
                        val msg = when (code) {
                            "no_location_perm" -> stringResource(R.string.sys_avail_issue_no_loc_perm)
                            "gps_off" -> stringResource(R.string.sys_avail_issue_gps_off)
                            "battery_critical" -> stringResource(R.string.sys_avail_issue_bat_crit)
                            "low_storage" -> stringResource(R.string.sys_avail_issue_low_storage)
                            "battery_opt_restricted" -> stringResource(R.string.sys_avail_issue_bat_opt)
                            "power_save_on" -> stringResource(R.string.sys_avail_issue_power_save)
                            "battery_low" -> stringResource(R.string.sys_avail_issue_bat_low)
                            "cold_temp" -> stringResource(R.string.sys_avail_issue_cold)
                            else -> stringResource(R.string.sys_avail_issue_no_maps)
                        }
                        Text(
                            text = "• $msg",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (currentReport.readiness.level == ReadinessLevel.ACTION_NEEDED) sem.danger else sem.warn,
                        )
                    }
                    Row(
                        modifier = Modifier.padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if ("gps_off" in currentReport.readiness.issues) {
                            CompactOutlinedButton(
                                onClick = {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                                },
                            ) { Text(stringResource(R.string.sys_avail_open_location), style = MaterialTheme.typography.labelMedium) }
                        }
                        if ("battery_opt_restricted" in currentReport.readiness.issues || "power_save_on" in currentReport.readiness.issues) {
                            CompactOutlinedButton(onClick = onOpenBatterySettings) {
                                Text(stringResource(R.string.sys_avail_open_battery), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        // 1. Battery & Estimated App Runtime (3 tiers)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.sys_avail_runtime_title, currentReport.battery.levelPercent),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (currentReport.battery.isCharging) {
                        Surface(shape = RoundedCornerShape(6.dp), color = sem.safeBg) {
                            Text(
                                stringResource(R.string.sys_avail_charging),
                                style = MaterialTheme.typography.labelSmall,
                                color = sem.safe,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    currentReport.runtime.tiers.forEach { tier ->
                        val tierLabel = when (tier.id) {
                            "fine" -> stringResource(R.string.sys_avail_tier_fine)
                            "eco" -> stringResource(R.string.sys_avail_tier_eco)
                            else -> stringResource(R.string.sys_avail_tier_std)
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = if (tier.isActiveTier) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            },
                            border = if (tier.isActiveTier) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = RuntimeEstimator.formatHoursCompact(tier.estimatedHours),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (tier.isActiveTier) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (tier.isActiveTier) "$tierLabel · ${stringResource(R.string.sys_avail_tier_active)}" else tierLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                val calNote = if (currentReport.runtime.isLiveCalibrated) {
                    stringResource(R.string.sys_avail_runtime_live, currentReport.runtime.liveDrainMa?.roundToInt() ?: 0)
                } else {
                    stringResource(
                        R.string.sys_avail_runtime_model,
                        currentReport.runtime.remainingMah.roundToInt().toString(),
                    )
                }
                Text(calNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (currentReport.battery.isColdWarning) {
                    Text(
                        stringResource(
                            R.string.sys_avail_runtime_cold,
                            "%.1f".format(currentReport.battery.temperatureCelsius ?: 0f),
                            (currentReport.runtime.coldFactor * 100).roundToInt(),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = sem.warn,
                    )
                }
                if (currentReport.battery.powerSaveMode) {
                    Text(
                        stringResource(R.string.sys_avail_powersave_on),
                        style = MaterialTheme.typography.labelSmall,
                        color = sem.warn,
                    )
                }
            }
        }

        // 2. Runtime & keep-alive
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.sys_avail_uptime_title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.sys_avail_session_uptime, formatDuration(currentReport.appSessionUptimeSeconds)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (currentReport.recordingServiceRunning) {
                        stringResource(R.string.sys_avail_rec_running, formatDuration(currentReport.recordingDurationSeconds))
                    } else {
                        stringResource(R.string.sys_avail_rec_idle)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (currentReport.recordingServiceRunning) sem.safe else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // 3. Hardware & sensors
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.sys_avail_hw_title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                currentReport.hardwareChecks.forEachIndexed { idx, hw ->
                    val label = when (hw.id) {
                        "gps" -> stringResource(R.string.sys_avail_hw_gps)
                        "network_loc" -> stringResource(R.string.sys_avail_hw_network_loc)
                        "pressure" -> stringResource(R.string.sys_avail_hw_pressure)
                        "rotation" -> stringResource(R.string.sys_avail_hw_rotation)
                        else -> stringResource(R.string.sys_avail_hw_mag)
                    }
                    val ok = hw.available && hw.enabled
                    val statusText = when {
                        !hw.available -> stringResource(R.string.sys_avail_hw_na)
                        hw.enabled -> stringResource(R.string.sys_avail_hw_ok)
                        else -> stringResource(R.string.sys_avail_hw_off)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, style = MaterialTheme.typography.labelSmall)
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (ok) sem.safeBg else sem.warnBg,
                        ) {
                            Text(
                                statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ok) sem.safe else sem.warn,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                    if (idx < currentReport.hardwareChecks.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }

        // 4. Storage breakdown & safe cache cleanup
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.sys_avail_storage_title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.sys_avail_storage_free, freeText),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (currentReport.storage.isLowStorage) sem.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.sys_avail_storage_gpx, RuntimeEstimator.formatBytes(currentReport.storage.gpxTracksBytes)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.sys_avail_storage_photos, RuntimeEstimator.formatBytes(currentReport.storage.waypointPhotosBytes)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.sys_avail_storage_maps, RuntimeEstimator.formatBytes(currentReport.storage.offlineMapsBytes)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.sys_avail_storage_cache, RuntimeEstimator.formatBytes(currentReport.storage.tempCacheBytes)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.sys_avail_storage_crash, RuntimeEstimator.formatBytes(currentReport.storage.crashLogsBytes)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (cacheFeedback.isNotBlank()) {
                    Text(cacheFeedback, style = MaterialTheme.typography.labelSmall, color = sem.safe)
                }
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val cleanedFmt = stringResource(R.string.sys_avail_cache_cleaned)
                    CompactOutlinedButton(
                        onClick = {
                            val freed = SystemAvailabilityCollector.clearTemporaryCache(context)
                            cacheFeedback = String.format(cleanedFmt, RuntimeEstimator.formatBytes(freed))
                            refreshTick++
                        },
                    ) { Text(stringResource(R.string.sys_avail_clean_cache), style = MaterialTheme.typography.labelMedium) }
                    CompactOutlinedButton(onClick = { refreshTick++ }) {
                        Text(stringResource(R.string.sys_avail_refresh), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // 5. Network & on-demand connectivity probe
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                val netText = when (currentReport.networkLabel) {
                    "WIFI" -> stringResource(R.string.sys_avail_net_wifi)
                    "CELLULAR" -> stringResource(R.string.sys_avail_net_cellular)
                    "OFFLINE" -> stringResource(R.string.sys_avail_net_offline)
                    else -> currentReport.networkLabel
                }
                Text(stringResource(R.string.sys_avail_net_title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    netText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (currentReport.isOffline) sem.warn else sem.safe,
                )
                probeResults.forEach { res ->
                    Text(
                        if (res.reachable) "✓ ${res.label} · ${res.latencyMs} ms" else "✕ ${res.label} · ${res.error}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (res.reachable) sem.safe else sem.danger,
                    )
                }
                CompactOutlinedButton(
                    enabled = !probing,
                    onClick = {
                        probing = true
                        scope.launch {
                            probeResults = SystemAvailabilityCollector.probeEndpoints()
                            probing = false
                        }
                    },
                ) {
                    Text(
                        stringResource(if (probing) R.string.sys_avail_probing else R.string.sys_avail_probe_btn),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        // 6. Permissions & Background Keep-Alive check
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier.fillMaxWidth(),
        ) {
            PermissionsDrawerRow(
                uiState = uiState,
                permissionsExpanded = permissionsExpanded,
                onTogglePermissions = onTogglePermissions,
                onRequestSinglePermission = onRequestSinglePermission,
                onOpenAppSettings = onOpenAppSettings,
                onOpenBatterySettings = onOpenBatterySettings,
            )
        }

        // 7. Local diagnostics (Crash log + AppLogger runtime warnings)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LocalDiagnosticsRow()
    }
}
