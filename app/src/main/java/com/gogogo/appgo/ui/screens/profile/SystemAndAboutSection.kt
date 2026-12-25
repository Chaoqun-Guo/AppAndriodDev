package com.gogogo.appgo.ui.screens.profile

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.model.AppThemeMode
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.theme.appSemanticColors

@Composable
internal fun SystemSettingsSection(
    uiState: AppUiState,
    permissionsExpanded: Boolean,
    onTogglePermissions: (Boolean) -> Unit,
    onRequestSinglePermission: (String) -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onOffRouteAlertEnabledChange: (Boolean) -> Unit,
    onOffRouteThresholdChange: (Int) -> Unit,
    onVoiceMilestonesEnabledChange: (Boolean) -> Unit,
    onPreviewVoiceMilestone: () -> Unit,
    onPanelRefreshIntervalChange: (Int) -> Unit,
    onReorderBottomNav: (List<String>) -> Unit,
    onResetBottomNavOrder: () -> Unit,
    onExportBackupToUri: (Uri) -> Unit,
    onRestoreBackupFromUri: (Uri) -> Unit,
) {
    val sem = appSemanticColors()
    val grantedCount = uiState.permissionStatuses.count { it.granted }
    val totalPerms = uiState.permissionStatuses.size

    var themeDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var navOrderDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var backupDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var thresholdInput by remember(uiState.offRouteThresholdMeters) {
        mutableStateOf(uiState.offRouteThresholdMeters.toString())
    }
    var panelRefreshInput by remember(uiState.settings.panelRefreshIntervalSeconds) {
        mutableStateOf(uiState.settings.panelRefreshIntervalSeconds.toString())
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> if (uri != null) onExportBackupToUri(uri) }
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) onRestoreBackupFromUri(uri) }

    SettingsGroupSection(title = stringResource(R.string.profile_group_system)) {
        val permsAllOk = grantedCount == totalPerms && totalPerms > 0
        SettingsDrawerRow(
            icon = ProfileIconKind.SHIELD,
            iconTint = if (permsAllOk) sem.safe else sem.warn,
            title = "应用权限与状态",
            subtitle = "已授权 $grantedCount / $totalPerms 项 · 后台电池${if (uiState.batteryOptimizationIgnored) "不受限制" else "可能受限"}",
            badgeText = if (permsAllOk) "完备" else "待授权",
            badgeFg = if (permsAllOk) sem.safe else sem.warn,
            badgeBg = if (permsAllOk) sem.safeBg else sem.warnBg,
            expanded = permissionsExpanded,
            onToggle = { onTogglePermissions(!permissionsExpanded) },
        ) {
            uiState.permissionStatuses.forEach { item ->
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
                                Text(item.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (item.granted) sem.safeBg else sem.dangerBg,
                                ) {
                                    Text(
                                        if (item.granted) "已授权" else "未授权",
                                        color = if (item.granted) sem.safe else sem.danger,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                            }
                            Text(
                                item.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!item.granted) {
                            OutlinedButton(
                                onClick = {
                                    if (item.requestableDirectly) onRequestSinglePermission(item.permission)
                                    else onOpenAppSettings()
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(if (item.requestableDirectly) "申请" else "设置", style = MaterialTheme.typography.labelMedium)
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
                            Text("电池后台保活", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (uiState.batteryOptimizationIgnored) sem.safeBg else sem.warnBg,
                            ) {
                                Text(
                                    if (uiState.batteryOptimizationIgnored) "不受限制" else "可能被限制",
                                    color = if (uiState.batteryOptimizationIgnored) sem.safe else sem.warn,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                        Text(
                            "长时徒步请设为“不受限制”，防止锁屏后中断记录",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenBatterySettings,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) { Text("去设置", style = MaterialTheme.typography.labelMedium) }
                }
            }
            OutlinedButton(onClick = onOpenAppSettings, modifier = Modifier.fillMaxWidth()) {
                Text("前往系统应用权限设置")
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(start = 54.dp, end = 14.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        SettingsDrawerRow(
            icon = ProfileIconKind.CONTRAST,
            iconTint = MaterialTheme.colorScheme.primary,
            title = stringResource(R.string.settings_appearance_safety_title),
            subtitle = "${uiState.settings.themeMode.label} · 偏航 ${uiState.offRouteThresholdMeters}m · 刷新 ${uiState.settings.panelRefreshIntervalSeconds}s",
            expanded = themeDrawerExpanded,
            onToggle = { themeDrawerExpanded = !themeDrawerExpanded },
        ) {
            Text("主题模式（高对比度户外配色）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    AssistChip(
                        onClick = { onThemeModeChange(mode) },
                        label = { Text(mode.label) },
                        border = if (uiState.settings.themeMode == mode) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        else AssistChipDefaults.assistChipBorder(enabled = true),
                    )
                }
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
                    OutlinedButton(
                        onClick = onPreviewVoiceMilestone,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) { Text(stringResource(R.string.action_audio_test)) }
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
                    label = { Text("偏航阈值(10~200m)") },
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
                    label = { Text("定位刷新(秒)") },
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
            subtitle = "按住右侧 ≡ 拖动即可调整标签页顺序",
            expanded = navOrderDrawerExpanded,
            onToggle = { navOrderDrawerExpanded = !navOrderDrawerExpanded },
        ) {
            DraggableNavOrderList(order = uiState.settings.bottomNavOrder, onOrderCommitted = onReorderBottomNav)
            OutlinedButton(onClick = onResetBottomNavOrder, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.profile_nav_order_reset))
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(start = 54.dp, end = 14.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        SettingsDrawerRow(
            icon = ProfileIconKind.LOCK,
            iconTint = MaterialTheme.colorScheme.primary,
            title = stringResource(R.string.profile_backup_title),
            subtitle = "一键打包轨迹与航点照片（不含加密密码）",
            expanded = backupDrawerExpanded,
            onToggle = { backupDrawerExpanded = !backupDrawerExpanded },
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val dateTag = java.time.LocalDate.now().toString().replace("-", "")
                        exportBackupLauncher.launch("AppGo_backup_$dateTag.zip")
                    },
                ) { Text(stringResource(R.string.profile_backup_export)) }
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = { restoreBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
                ) { Text(stringResource(R.string.profile_backup_restore)) }
            }
            if (uiState.backupStatus.isNotBlank()) {
                Text(
                    uiState.backupStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiState.backupStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                "可保存至 SD 卡、Nextcloud 或 Google Drive 等任意位置；恢复时内置 Zip-Slip 安全防护。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun AboutSection() {
    var aboutDrawerExpanded by rememberSaveable { mutableStateOf(false) }

    SettingsGroupSection(title = stringResource(R.string.profile_group_about)) {
        SettingsDrawerRow(
            icon = ProfileIconKind.INFO,
            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
            title = stringResource(R.string.profile_about_title),
            subtitle = stringResource(R.string.profile_about_subtitle),
            expanded = aboutDrawerExpanded,
            onToggle = { aboutDrawerExpanded = !aboutDrawerExpanded },
        ) {
            Text(
                "• 地图渲染：MapLibre Native (OpenGL ES)\n• 户外底图：OpenTopoMap 等高线 / Waymarked Trails 步道 / OSM / OpenFreeMap\n• 气象与地名：Open-Meteo（欧洲开源免费 API，无需 Key）\n• 凭据安全：Android Keystore AES-256-GCM\n• 外设与语音：原生 BluetoothGatt (0x180D) 与 TextToSpeech",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "隐私承诺：零广告、零埋点追踪、零中国商业 SDK 依赖。所有轨迹与收藏数据仅存储在你的设备本地。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
