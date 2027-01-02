package com.gogogo.appgo.ui.screens

import android.Manifest
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.OfflineDownloadRequest
import com.gogogo.appgo.model.AppThemeMode
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.model.UserProfile
import com.gogogo.appgo.service.BleHeartRateDevice
import com.gogogo.appgo.service.BleHrConnectionState
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.screens.profile.AboutSection
import com.gogogo.appgo.ui.screens.profile.AccessoriesSection
import com.gogogo.appgo.ui.screens.profile.BackupAndRestoreSection
import com.gogogo.appgo.ui.screens.profile.EmergencyCommsSection
import com.gogogo.appgo.ui.screens.profile.GearChecklistSection
import com.gogogo.appgo.ui.screens.profile.OfflineMapSection
import com.gogogo.appgo.ui.screens.profile.OverviewMetricTile
import com.gogogo.appgo.ui.screens.profile.PreferencesSectionRows
import com.gogogo.appgo.ui.screens.profile.ProfileRowDivider
import com.gogogo.appgo.ui.screens.profile.SafetyCheckInSection
import com.gogogo.appgo.ui.screens.profile.SettingsGroupSection
import com.gogogo.appgo.ui.screens.profile.SystemAvailabilitySection
import com.gogogo.appgo.ui.theme.appSemanticColors

@Composable
fun ProfileScreen(
    modifier: Modifier,
    uiState: AppUiState,
    onUpdateProfile: (UserProfile) -> Unit,
    onRequestSinglePermission: (String) -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRefreshOfflineRegions: () -> Unit,
    onDownloadOfflineRegion: (OfflineDownloadRequest) -> Unit,
    onPauseOfflineDownload: () -> Unit = {},
    onPauseOfflineRegion: (Long) -> Unit = {},
    onResumeOfflineRegion: (Long) -> Unit = {},
    onRenameOfflineRegion: (Long, String) -> Unit,
    onDeleteOfflineRegion: (Long) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onUnitSystemChange: (UnitSystem) -> Unit = {},
    onUseTrueNorthChange: (Boolean) -> Unit = {},
    appSessionStartMillis: Long = System.currentTimeMillis(),
    onOffRouteAlertEnabledChange: (Boolean) -> Unit,
    onOffRouteThresholdChange: (Int) -> Unit,
    onVoiceMilestonesEnabledChange: (Boolean) -> Unit,
    onPreviewVoiceMilestone: () -> Unit,
    onSmtpHostChange: (String) -> Unit,
    onSmtpPortChange: (Int) -> Unit,
    onSmtpUsernameChange: (String) -> Unit,
    onSmtpPasswordChange: (String) -> Unit,
    onSmtpFromEmailChange: (String) -> Unit,
    onSmtpUseTlsChange: (Boolean) -> Unit,
    onSmtpEnabledChange: (Boolean) -> Unit,
    onSendTestSmtpEmail: () -> Unit,
    onPanelRefreshIntervalChange: (Int) -> Unit,
    onReorderBottomNav: (List<String>) -> Unit,
    onResetBottomNavOrder: () -> Unit,
    onStartBleHrScan: () -> Unit,
    onStopBleHrScan: () -> Unit,
    onConnectBleHrDevice: (BleHeartRateDevice) -> Unit,
    onDisconnectBleHrDevice: () -> Unit,
    onExportBackupToUri: (Uri) -> Unit,
    onRestoreBackupFromUri: (Uri) -> Unit,
    onUpdateWebDavConfig: (com.gogogo.appgo.data.WebDavConfig) -> Unit = {},
    onTestWebDavConnection: () -> Unit = {},
    onRefreshCloudBackups: () -> Unit = {},
    onBackupToCloud: () -> Unit = {},
    onRestoreFromCloud: (com.gogogo.appgo.data.WebDavBackupItem) -> Unit = {},
    onDeleteCloudBackup: (com.gogogo.appgo.data.WebDavBackupItem) -> Unit = {},
) {
    var offlineMapDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var accessoriesExpanded by rememberSaveable { mutableStateOf(false) }
    var emergencySectionExpanded by rememberSaveable { mutableStateOf(false) }
    var safetyCheckInExpanded by rememberSaveable { mutableStateOf(false) }
    var gearChecklistExpanded by rememberSaveable { mutableStateOf(false) }
    var aboutDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var permissionsDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var availabilityDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var estRuntimeText by rememberSaveable { mutableStateOf("--") }

    val sem = appSemanticColors()
    val grantedCount = uiState.permissionStatuses.count { it.granted }
    val totalPerms = uiState.permissionStatuses.size
    val bleState = uiState.bleHeartRate
    val bleConnected = bleState.connectionState == BleHrConnectionState.CONNECTED

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.nav_profile), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    stringResource(R.string.profile_version_badge, com.gogogo.appgo.BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = com.gogogo.appgo.ui.theme.AppDimensions.TonalCard),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OverviewMetricTile(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.profile_tile_offline_maps),
                    value = stringResource(R.string.profile_count_regions, uiState.offlineRegions.size),
                    accentColor = MaterialTheme.colorScheme.primary,
                    active = offlineMapDrawerExpanded,
                    onClick = {
                        val next = !offlineMapDrawerExpanded
                        offlineMapDrawerExpanded = next
                        if (next) onRefreshOfflineRegions()
                    },
                )
                OverviewMetricTile(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.profile_tile_accessories),
                    value = if (bleConnected) {
                        bleState.heartRateBpm?.let { "${it}bpm" } ?: stringResource(R.string.profile_ble_connected)
                    } else stringResource(R.string.profile_ble_disconnected),
                    accentColor = if (bleConnected) sem.danger else MaterialTheme.colorScheme.onSurface,
                    active = accessoriesExpanded,
                    onClick = { accessoriesExpanded = !accessoriesExpanded },
                )
                OverviewMetricTile(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.profile_tile_runtime),
                    value = estRuntimeText,
                    accentColor = if (estRuntimeText != "--") sem.safe else MaterialTheme.colorScheme.onSurface,
                    active = availabilityDrawerExpanded && !permissionsDrawerExpanded,
                    onClick = { availabilityDrawerExpanded = !availabilityDrawerExpanded },
                )
                OverviewMetricTile(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.profile_tile_permissions),
                    value = "$grantedCount/$totalPerms",
                    accentColor = if (grantedCount == totalPerms && totalPerms > 0) sem.safe else sem.warn,
                    active = availabilityDrawerExpanded && permissionsDrawerExpanded,
                    onClick = {
                        val open = !(availabilityDrawerExpanded && permissionsDrawerExpanded)
                        if (open) {
                            availabilityDrawerExpanded = true
                            permissionsDrawerExpanded = true
                        } else {
                            permissionsDrawerExpanded = false
                        }
                    },
                )
            }
        }

        // Group 1: Outdoor Tools & Safety (Maps + BLE Sensors + Emergency Comms)
        SettingsGroupSection(title = stringResource(R.string.profile_group_outdoor_safety)) {
            OfflineMapSection(
                uiState = uiState,
                expanded = offlineMapDrawerExpanded,
                onToggleExpanded = { offlineMapDrawerExpanded = it },
                onRefreshOfflineRegions = onRefreshOfflineRegions,
                onDownloadOfflineRegion = onDownloadOfflineRegion,
                onPauseOfflineDownload = onPauseOfflineDownload,
                onPauseOfflineRegion = onPauseOfflineRegion,
                onResumeOfflineRegion = onResumeOfflineRegion,
                onRenameOfflineRegion = onRenameOfflineRegion,
                onDeleteOfflineRegion = onDeleteOfflineRegion,
            )
            ProfileRowDivider()
            AccessoriesSection(
                uiState = uiState,
                expanded = accessoriesExpanded,
                onToggleExpanded = { accessoriesExpanded = it },
                onStartBleHrScan = onStartBleHrScan,
                onStopBleHrScan = onStopBleHrScan,
                onConnectBleHrDevice = onConnectBleHrDevice,
                onDisconnectBleHrDevice = onDisconnectBleHrDevice,
            )
            ProfileRowDivider()
            EmergencyCommsSection(
                uiState = uiState,
                expanded = emergencySectionExpanded,
                onToggleExpanded = { emergencySectionExpanded = it },
                onUpdateProfile = onUpdateProfile,
                onSmtpHostChange = onSmtpHostChange,
                onSmtpPortChange = onSmtpPortChange,
                onSmtpUsernameChange = onSmtpUsernameChange,
                onSmtpPasswordChange = onSmtpPasswordChange,
                onSmtpFromEmailChange = onSmtpFromEmailChange,
                onSmtpUseTlsChange = onSmtpUseTlsChange,
                onSmtpEnabledChange = onSmtpEnabledChange,
                onSendTestSmtpEmail = onSendTestSmtpEmail,
            )
            ProfileRowDivider()
            SafetyCheckInSection(
                expanded = safetyCheckInExpanded,
                onToggleExpanded = { safetyCheckInExpanded = it },
                notificationGranted = uiState.permissionStatuses
                    .firstOrNull { it.permission == Manifest.permission.POST_NOTIFICATIONS }
                    ?.granted ?: true,
            )
            ProfileRowDivider()
            GearChecklistSection(
                expanded = gearChecklistExpanded,
                onToggleExpanded = { gearChecklistExpanded = it },
                tracks = uiState.gpsLogFiles,
            )
        }

        // Group 2: Preferences (placed above System & Diagnostics for quick access)
        SettingsGroupSection(title = stringResource(R.string.profile_group_preferences)) {
            PreferencesSectionRows(
                uiState = uiState,
                onThemeModeChange = onThemeModeChange,
                onUnitSystemChange = onUnitSystemChange,
                onUseTrueNorthChange = onUseTrueNorthChange,
                onUpdateProfile = onUpdateProfile,
                onOffRouteAlertEnabledChange = onOffRouteAlertEnabledChange,
                onOffRouteThresholdChange = onOffRouteThresholdChange,
                onVoiceMilestonesEnabledChange = onVoiceMilestonesEnabledChange,
                onPreviewVoiceMilestone = onPreviewVoiceMilestone,
                onPanelRefreshIntervalChange = onPanelRefreshIntervalChange,
                onReorderBottomNav = onReorderBottomNav,
                onResetBottomNavOrder = onResetBottomNavOrder,
            )
        }

        // Group 3: Data & System (Backup + Health/Runtime/Permissions/Logs + pure About)
        SettingsGroupSection(title = stringResource(R.string.profile_group_diagnostics)) {
            BackupAndRestoreSection(
                uiState = uiState,
                onExportBackupToUri = onExportBackupToUri,
                onRestoreBackupFromUri = onRestoreBackupFromUri,
                onUpdateWebDavConfig = onUpdateWebDavConfig,
                onTestWebDavConnection = onTestWebDavConnection,
                onRefreshCloudBackups = onRefreshCloudBackups,
                onBackupToCloud = onBackupToCloud,
                onRestoreFromCloud = onRestoreFromCloud,
                onDeleteCloudBackup = onDeleteCloudBackup,
            )
            ProfileRowDivider()
            SystemAvailabilitySection(
                uiState = uiState,
                appSessionStartMillis = appSessionStartMillis,
                expanded = availabilityDrawerExpanded,
                onToggleExpanded = { availabilityDrawerExpanded = it },
                permissionsExpanded = permissionsDrawerExpanded,
                onTogglePermissions = { permissionsDrawerExpanded = it },
                onRequestSinglePermission = onRequestSinglePermission,
                onOpenAppSettings = onOpenAppSettings,
                onOpenBatterySettings = onOpenBatterySettings,
                onEstimatedRuntimeText = { estRuntimeText = it },
            )
            ProfileRowDivider()
            AboutSection(
                expanded = aboutDrawerExpanded,
                onToggleExpanded = { aboutDrawerExpanded = it },
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
    }
}
