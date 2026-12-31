package com.gogogo.appgo.ui.screens.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.AppLogger
import com.gogogo.appgo.data.CrashLogStore
import com.gogogo.appgo.model.AppThemeMode
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.theme.appSemanticColors

@Composable
internal fun PermissionsDrawerRow(
    uiState: AppUiState,
    permissionsExpanded: Boolean,
    onTogglePermissions: (Boolean) -> Unit,
    onRequestSinglePermission: (String) -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
) {
    val sem = appSemanticColors()
    val grantedCount = uiState.permissionStatuses.count { it.granted }
    val totalPerms = uiState.permissionStatuses.size

        val permsAllOk = grantedCount == totalPerms && totalPerms > 0
        SettingsDrawerRow(
            icon = ProfileIconKind.SHIELD,
            iconTint = if (permsAllOk) sem.safe else sem.warn,
            title = stringResource(R.string.profile_perms_title),
            subtitle = stringResource(
                R.string.profile_perms_subtitle,
                grantedCount,
                totalPerms,
                stringResource(if (uiState.batteryOptimizationIgnored) R.string.profile_battery_unrestricted else R.string.profile_battery_restricted),
            ),
            badgeText = stringResource(if (permsAllOk) R.string.profile_perms_ok else R.string.profile_perms_pending),
            badgeFg = if (permsAllOk) sem.safe else sem.warn,
            badgeBg = if (permsAllOk) sem.safeBg else sem.warnBg,
            expanded = permissionsExpanded,
            onToggle = { onTogglePermissions(!permissionsExpanded) },
        ) {
            uiState.permissionStatuses.forEach { item ->
                val (permLabel, permDesc) = when (item.permission) {
                    android.Manifest.permission.ACCESS_FINE_LOCATION ->
                        stringResource(R.string.perm_fine_label) to stringResource(R.string.perm_fine_desc)
                    android.Manifest.permission.ACCESS_COARSE_LOCATION ->
                        stringResource(R.string.perm_coarse_label) to stringResource(R.string.perm_coarse_desc)
                    android.Manifest.permission.ACCESS_BACKGROUND_LOCATION ->
                        stringResource(R.string.perm_bg_label) to stringResource(R.string.perm_bg_desc)
                    android.Manifest.permission.POST_NOTIFICATIONS ->
                        stringResource(R.string.perm_notif_label) to stringResource(R.string.perm_notif_desc)
                    android.Manifest.permission.ACTIVITY_RECOGNITION ->
                        stringResource(R.string.perm_activity_label) to stringResource(R.string.perm_activity_desc)
                    android.Manifest.permission.CAMERA ->
                        stringResource(R.string.perm_camera_label) to stringResource(R.string.perm_camera_desc)
                    android.Manifest.permission.BLUETOOTH_SCAN ->
                        stringResource(R.string.perm_ble_scan_label) to stringResource(R.string.perm_ble_scan_desc)
                    android.Manifest.permission.BLUETOOTH_CONNECT ->
                        stringResource(R.string.perm_ble_conn_label) to stringResource(R.string.perm_ble_conn_desc)
                    else -> item.label to item.description
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(permLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (item.granted) sem.safeBg else sem.dangerBg,
                                ) {
                                    Text(
                                        stringResource(if (item.granted) R.string.perm_granted else R.string.perm_denied),
                                        color = if (item.granted) sem.safe else sem.danger,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                            }
                            Text(
                                permDesc,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!item.granted) {
                            CompactOutlinedButton(
                                onClick = {
                                    if (item.requestableDirectly) onRequestSinglePermission(item.permission)
                                    else onOpenAppSettings()
                                },
                            ) {
                                Text(
                                    stringResource(if (item.requestableDirectly) R.string.perm_action_request else R.string.perm_action_settings),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(stringResource(R.string.profile_battery_title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (uiState.batteryOptimizationIgnored) sem.safeBg else sem.warnBg,
                            ) {
                                Text(
                                    stringResource(if (uiState.batteryOptimizationIgnored) R.string.profile_battery_unrestricted else R.string.profile_battery_restricted),
                                    color = if (uiState.batteryOptimizationIgnored) sem.safe else sem.warn,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                        Text(
                            stringResource(R.string.profile_battery_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    CompactOutlinedButton(onClick = onOpenBatterySettings) {
                        Text(stringResource(R.string.action_settings), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            CompactOutlinedButton(onClick = onOpenAppSettings, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.profile_open_app_settings), style = MaterialTheme.typography.labelLarge)
            }
        }
}

@Composable
internal fun PreferencesSectionRows(
    uiState: AppUiState,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onUnitSystemChange: (UnitSystem) -> Unit = {},
    onUseTrueNorthChange: (Boolean) -> Unit = {},
    onUpdateProfile: (com.gogogo.appgo.model.UserProfile) -> Unit = {},
    onOffRouteAlertEnabledChange: (Boolean) -> Unit,
    onOffRouteThresholdChange: (Int) -> Unit,
    onVoiceMilestonesEnabledChange: (Boolean) -> Unit,
    onPreviewVoiceMilestone: () -> Unit,
    onPanelRefreshIntervalChange: (Int) -> Unit,
    onReorderBottomNav: (List<String>) -> Unit,
    onResetBottomNavOrder: () -> Unit,
) {
    var themeDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var navOrderDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var thresholdInput by remember(uiState.offRouteThresholdMeters) {
        mutableStateOf(uiState.offRouteThresholdMeters.toString())
    }
    var panelRefreshInput by remember(uiState.settings.panelRefreshIntervalSeconds) {
        mutableStateOf(uiState.settings.panelRefreshIntervalSeconds.toString())
    }

        val activeThemeLabel = when (uiState.settings.themeMode) {
            AppThemeMode.SYSTEM -> stringResource(R.string.theme_system)
            AppThemeMode.LIGHT -> stringResource(R.string.theme_light)
            AppThemeMode.DARK -> stringResource(R.string.theme_dark)
        }
        SettingsDrawerRow(
            icon = ProfileIconKind.CONTRAST,
            iconTint = MaterialTheme.colorScheme.primary,
            title = stringResource(R.string.settings_appearance_safety_title),
            subtitle = stringResource(
                R.string.profile_appearance_subtitle,
                activeThemeLabel,
                uiState.offRouteThresholdMeters,
                uiState.settings.panelRefreshIntervalSeconds,
            ),
            expanded = themeDrawerExpanded,
            onToggle = { themeDrawerExpanded = !themeDrawerExpanded },
        ) {
            Text(stringResource(R.string.theme_mode_label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    val modeLabel = when (mode) {
                        AppThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                        AppThemeMode.LIGHT -> stringResource(R.string.theme_light)
                        AppThemeMode.DARK -> stringResource(R.string.theme_dark)
                    }
                    AssistChip(
                        onClick = { onThemeModeChange(mode) },
                        label = { Text(modeLabel) },
                        border = if (uiState.settings.themeMode == mode) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        else AssistChipDefaults.assistChipBorder(enabled = true),
                    )
                }
            }
            val langCtx = LocalContext.current
            var currentLangTag by remember {
                mutableStateOf(com.gogogo.appgo.ui.theme.AppLanguageHelper.currentLanguageTag(langCtx))
            }
            Text(
                stringResource(R.string.profile_language_label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.gogogo.appgo.ui.theme.AppLanguageOption.entries.forEach { opt ->
                    val label = when (opt) {
                        com.gogogo.appgo.ui.theme.AppLanguageOption.SYSTEM -> stringResource(R.string.lang_system)
                        com.gogogo.appgo.ui.theme.AppLanguageOption.ZH -> stringResource(R.string.lang_zh)
                        com.gogogo.appgo.ui.theme.AppLanguageOption.EN -> stringResource(R.string.lang_en)
                    }
                    AssistChip(
                        onClick = {
                            currentLangTag = opt.tag
                            com.gogogo.appgo.ui.theme.AppLanguageHelper.applyLanguage(langCtx, opt.tag)
                        },
                        label = { Text(label) },
                        border = if (currentLangTag == opt.tag) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        else AssistChipDefaults.assistChipBorder(enabled = true),
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                stringResource(R.string.units_label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = { onUnitSystemChange(UnitSystem.METRIC) },
                    label = { Text(stringResource(R.string.units_metric)) },
                    border = if (uiState.settings.unitSystem == UnitSystem.METRIC) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    else AssistChipDefaults.assistChipBorder(enabled = true),
                )
                AssistChip(
                    onClick = { onUnitSystemChange(UnitSystem.IMPERIAL) },
                    label = { Text(stringResource(R.string.units_imperial)) },
                    border = if (uiState.settings.unitSystem == UnitSystem.IMPERIAL) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    else AssistChipDefaults.assistChipBorder(enabled = true),
                )
            }
            Text(
                stringResource(R.string.north_ref_label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = { onUseTrueNorthChange(true) },
                    label = { Text(stringResource(R.string.north_true)) },
                    border = if (uiState.settings.useTrueNorth) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    else AssistChipDefaults.assistChipBorder(enabled = true),
                )
                AssistChip(
                    onClick = { onUseTrueNorthChange(false) },
                    label = { Text(stringResource(R.string.north_magnetic)) },
                    border = if (!uiState.settings.useTrueNorth) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    else AssistChipDefaults.assistChipBorder(enabled = true),
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.off_route_alert_title))
                Switch(checked = uiState.offRouteAlertEnabled, onCheckedChange = onOffRouteAlertEnabledChange)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.voice_milestones_title))
                    Text(
                        stringResource(R.string.voice_milestones_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CompactOutlinedButton(onClick = onPreviewVoiceMilestone) {
                        Text(stringResource(R.string.action_audio_test), style = MaterialTheme.typography.labelLarge)
                    }
                    Switch(checked = uiState.settings.voiceMilestonesEnabled, onCheckedChange = onVoiceMilestonesEnabledChange)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = thresholdInput,
                    onValueChange = {
                        thresholdInput = it
                        it.toIntOrNull()?.let(onOffRouteThresholdChange)
                    },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text(stringResource(R.string.profile_offroute_threshold_label)) },
                )
                OutlinedTextField(
                    value = panelRefreshInput,
                    onValueChange = {
                        panelRefreshInput = it
                        it.toIntOrNull()?.let(onPanelRefreshIntervalChange)
                    },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text(stringResource(R.string.profile_gps_refresh_label)) },
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            var weightInput by remember(uiState.profile.weightKg) { mutableStateOf(uiState.profile.weightKg.toString()) }
            var ageInput by remember(uiState.profile.age) { mutableStateOf(uiState.profile.age.toString()) }
            var heightInput by remember(uiState.profile.heightCm) { mutableStateOf(uiState.profile.heightCm.toString()) }
            Text(
                stringResource(R.string.profile_body_metrics_label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = weightInput,
                    onValueChange = { v ->
                        weightInput = v
                        v.toIntOrNull()?.takeIf { it in 30..200 }?.let { onUpdateProfile(uiState.profile.copy(weightKg = it)) }
                    },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text(stringResource(R.string.profile_weight_kg)) },
                )
                OutlinedTextField(
                    value = ageInput,
                    onValueChange = { v ->
                        ageInput = v
                        v.toIntOrNull()?.takeIf { it in 10..110 }?.let { onUpdateProfile(uiState.profile.copy(age = it)) }
                    },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text(stringResource(R.string.profile_age_years)) },
                )
                OutlinedTextField(
                    value = heightInput,
                    onValueChange = { v ->
                        heightInput = v
                        v.toIntOrNull()?.takeIf { it in 100..240 }?.let { onUpdateProfile(uiState.profile.copy(heightCm = it)) }
                    },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text(stringResource(R.string.profile_height_cm)) },
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(start = 54.dp, end = 14.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        SettingsDrawerRow(
            icon = ProfileIconKind.BARS,
            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
            title = stringResource(R.string.profile_nav_order_title),
            subtitle = stringResource(R.string.profile_nav_order_subtitle),
            expanded = navOrderDrawerExpanded,
            onToggle = { navOrderDrawerExpanded = !navOrderDrawerExpanded },
        ) {
            DraggableNavOrderList(order = uiState.settings.bottomNavOrder, onOrderCommitted = onReorderBottomNav)
            CompactOutlinedButton(onClick = onResetBottomNavOrder, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.profile_nav_order_reset), style = MaterialTheme.typography.labelLarge)
            }
        }
}

@Composable
internal fun BackupDrawerRow(
    uiState: AppUiState,
    onExportBackupToUri: (Uri) -> Unit,
    onRestoreBackupFromUri: (Uri) -> Unit,
) {
    var backupDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> if (uri != null) onExportBackupToUri(uri) }
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) onRestoreBackupFromUri(uri) }

        SettingsDrawerRow(
            icon = ProfileIconKind.LOCK,
            iconTint = MaterialTheme.colorScheme.primary,
            title = stringResource(R.string.profile_backup_title),
            subtitle = stringResource(R.string.profile_backup_subtitle),
            expanded = backupDrawerExpanded,
            onToggle = { backupDrawerExpanded = !backupDrawerExpanded },
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactActionButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val dateTag = java.time.LocalDate.now().toString().replace("-", "")
                        exportBackupLauncher.launch("AppGo_backup_$dateTag.zip")
                    },
                ) { Text(stringResource(R.string.profile_backup_export), style = MaterialTheme.typography.labelLarge) }
                CompactOutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = { restoreBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
                ) { Text(stringResource(R.string.profile_backup_restore), style = MaterialTheme.typography.labelLarge) }
            }
            if (uiState.backupStatus.isNotBlank()) {
                Text(
                    uiState.backupStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiState.backupStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                stringResource(R.string.profile_backup_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
}

@Composable
internal fun AboutSection(
    expanded: Boolean,
    onToggleExpanded: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showSafetyDialog by remember { mutableStateOf(false) }

    SettingsDrawerRow(
        icon = ProfileIconKind.INFO,
        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
        title = stringResource(R.string.profile_about_title),
        subtitle = stringResource(R.string.profile_about_subtitle, com.gogogo.appgo.BuildConfig.VERSION_NAME),
        expanded = expanded,
        onToggle = { onToggleExpanded(!expanded) },
    ) {
        Text(
            stringResource(R.string.about_stack_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.about_privacy_promise),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            stringResource(R.string.wx_open_meteo_credit),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactOutlinedButton(
                onClick = { showLicensesDialog = true },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.about_btn_licenses), style = MaterialTheme.typography.labelLarge) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompactOutlinedButton(
                    onClick = { showPrivacyDialog = true },
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.about_btn_privacy), style = MaterialTheme.typography.labelLarge) }
                CompactOutlinedButton(
                    onClick = { showSafetyDialog = true },
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.about_btn_safety), style = MaterialTheme.typography.labelLarge) }
            }
        }
    }

    if (showLicensesDialog) {
        val noticesText = remember {
            runCatching {
                context.assets.open("THIRD_PARTY_NOTICES.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrElse { "THIRD_PARTY_NOTICES.txt unavailable" }
        }
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text(stringResource(R.string.about_licenses_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = noticesText,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                CompactActionButton(onClick = { showLicensesDialog = false }) {
                    Text(stringResource(R.string.about_dialog_close), style = MaterialTheme.typography.labelLarge)
                }
            },
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text(stringResource(R.string.about_privacy_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = stringResource(R.string.about_privacy_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                CompactActionButton(onClick = { showPrivacyDialog = false }) {
                    Text(stringResource(R.string.about_dialog_close), style = MaterialTheme.typography.labelLarge)
                }
            },
        )
    }

    if (showSafetyDialog) {
        AlertDialog(
            onDismissRequest = { showSafetyDialog = false },
            title = { Text(stringResource(R.string.about_safety_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = stringResource(R.string.about_safety_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                CompactActionButton(onClick = { showSafetyDialog = false }) {
                    Text(stringResource(R.string.about_dialog_close), style = MaterialTheme.typography.labelLarge)
                }
            },
        )
    }
}

@Composable
internal fun LocalDiagnosticsRow() {
    val context = LocalContext.current
    val sem = appSemanticColors()
    var crashLogCount by remember { mutableStateOf(CrashLogStore.listLogs(context.filesDir).size) }
    var runtimeLogCount by remember { mutableStateOf(AppLogger.snapshot().size) }
    var crashDialogVisible by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val baseDiag = if (crashLogCount == 0) stringResource(R.string.diag_healthy)
        else stringResource(R.string.diag_has_logs, crashLogCount)
        val fullDiag = if (runtimeLogCount > 0) {
            baseDiag + stringResource(R.string.diag_runtime_summary, runtimeLogCount)
        } else baseDiag
        Text(
            text = fullDiag,
            style = MaterialTheme.typography.labelSmall,
            color = if (crashLogCount == 0 && runtimeLogCount == 0) sem.safe else sem.warn,
            modifier = Modifier.weight(1f),
        )
        CompactOutlinedButton(
            onClick = {
                crashLogCount = CrashLogStore.listLogs(context.filesDir).size
                runtimeLogCount = AppLogger.snapshot().size
                crashDialogVisible = true
            },
        ) { Text(stringResource(R.string.diag_view_btn), style = MaterialTheme.typography.labelLarge) }
    }

    if (crashDialogVisible) {
        val latestCrash = remember(crashDialogVisible) {
            CrashLogStore.readLatest(context.filesDir).orEmpty()
        }
        val recentRuntime = remember(crashDialogVisible) {
            AppLogger.snapshot().takeLast(40).reversed().joinToString("\n")
        }
        val combinedReport = remember(latestCrash, recentRuntime) {
            buildString {
                appendLine("=== Crash Log ===")
                appendLine(latestCrash.ifBlank { "(none)" })
                appendLine()
                appendLine("=== AppLogger ===")
                append(recentRuntime.ifBlank { "(none)" })
            }
        }
        AlertDialog(
            onDismissRequest = { crashDialogVisible = false },
            title = { Text(stringResource(R.string.diag_dialog_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(R.string.diag_section_crash),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        latestCrash.ifBlank { stringResource(R.string.diag_no_crash) },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        stringResource(R.string.diag_section_runtime),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        recentRuntime.ifBlank { stringResource(R.string.diag_no_runtime) },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                CompactActionButton(onClick = {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cb?.setPrimaryClip(ClipData.newPlainText("AppGo Diagnostics", combinedReport))
                    crashDialogVisible = false
                }) { Text(stringResource(R.string.diag_copy_close), style = MaterialTheme.typography.labelLarge) }
            },
            dismissButton = {
                CompactOutlinedButton(onClick = {
                    CrashLogStore.clearAll(context.filesDir)
                    AppLogger.clear()
                    crashLogCount = 0
                    runtimeLogCount = 0
                    crashDialogVisible = false
                }) { Text(stringResource(R.string.diag_clear), style = MaterialTheme.typography.labelLarge) }
            },
        )
    }
}
