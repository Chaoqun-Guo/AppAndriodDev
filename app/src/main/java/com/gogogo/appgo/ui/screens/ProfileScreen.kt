package com.gogogo.appgo.ui.screens

import android.net.Uri
import android.util.Patterns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.rememberCoroutineScope
import com.gogogo.appgo.domain.weather.OpenMeteoGeocodingClient
import com.gogogo.appgo.domain.weather.WeatherLocationResult
import kotlinx.coroutines.launch
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.gogogo.appgo.R
import com.gogogo.appgo.data.OfflineBasemapOption
import com.gogogo.appgo.data.OfflineBounds
import com.gogogo.appgo.data.OfflineDownloadRequest
import com.gogogo.appgo.data.OfflineMapEstimator
import com.gogogo.appgo.data.OfflineMapRegionItem
import com.gogogo.appgo.model.AppThemeMode
import com.gogogo.appgo.model.UserProfile
import com.gogogo.appgo.service.BleHeartRateDevice
import com.gogogo.appgo.service.BleHrConnectionState
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.OfflineMapPickerDialog
import com.gogogo.appgo.ui.common.OfflineRegionPreviewDialog
import com.gogogo.appgo.ui.theme.appSemanticColors

private enum class ProfileIconKind {
    MAP,
    HEART,
    MAIL,
    LOCK,
    SHIELD,
    CONTRAST,
    BARS,
    INFO,
}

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
) {
    var offlineMapDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var accessoriesExpanded by rememberSaveable { mutableStateOf(false) }
    var bleHrDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var emergencySectionExpanded by rememberSaveable { mutableStateOf(false) }
    var permissionsDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var themeDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var contactsDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var smtpDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var navOrderDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var backupDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var aboutDrawerExpanded by rememberSaveable { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    var placeSearchQuery by remember { mutableStateOf("") }
    var placeSearchResults by remember { mutableStateOf<List<WeatherLocationResult>>(emptyList()) }
    var placeSearching by remember { mutableStateOf(false) }
    var placeSearchError by remember { mutableStateOf("") }
    var pickedPlaceLabel by remember { mutableStateOf("") }

    fun runPlaceSearch() {
        val clean = placeSearchQuery.trim()
        if (clean.length < 2) {
            placeSearchError = "请输入至少 2 个字符的地名"
            placeSearchResults = emptyList()
            return
        }
        scope.launch {
            placeSearching = true
            placeSearchError = ""
            OpenMeteoGeocodingClient.search(clean)
                .onSuccess { list ->
                    placeSearching = false
                    placeSearchResults = list
                    placeSearchError = if (list.isEmpty()) "未找到匹配地点，请换个关键词" else ""
                }
                .onFailure { err ->
                    placeSearching = false
                    placeSearchError = "搜索失败：${err.message ?: "请检查网络"}"
                }
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> if (uri != null) onExportBackupToUri(uri) }
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) onRestoreBackupFromUri(uri) }

    var offlineNameInput by remember { mutableStateOf("") }
    var offlineRadiusInput by rememberSaveable { mutableStateOf("5") }
    var offlineBasemap by rememberSaveable { mutableStateOf(OfflineBasemapOption.OPENTOPO_HIKING) }
    var offlineMinZoom by rememberSaveable { mutableIntStateOf(10) }
    var offlineMaxZoom by rememberSaveable { mutableIntStateOf(15) }
    // Do NOT key by uiState.currentLatitude — otherwise GPS ticks overwrite user-picked coords!
    var offlineLatInput by rememberSaveable { mutableStateOf("") }
    var offlineLonInput by rememberSaveable { mutableStateOf("") }
    var offlineCustomBounds by remember { mutableStateOf<OfflineBounds?>(null) }
    var offlineParamsExpanded by rememberSaveable { mutableStateOf(false) }
    var mapPickerVisible by remember { mutableStateOf(false) }
    var previewingRegion by remember { mutableStateOf<OfflineMapRegionItem?>(null) }
    var renamingRegion by remember { mutableStateOf<OfflineMapRegionItem?>(null) }
    var renameRegionInput by remember { mutableStateOf("") }

    LaunchedEffect(uiState.currentLatitude, uiState.currentLongitude) {
        if (offlineLatInput.isBlank() && uiState.currentLatitude != null && uiState.currentLongitude != null) {
            offlineLatInput = "%.5f".format(uiState.currentLatitude)
            offlineLonInput = "%.5f".format(uiState.currentLongitude)
        }
    }
    var panelRefreshInput by remember(uiState.settings.panelRefreshIntervalSeconds) {
        mutableStateOf(uiState.settings.panelRefreshIntervalSeconds.toString())
    }
    var newEmailInput by remember { mutableStateOf("") }
    var emailError by remember { mutableStateOf("") }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var editingEmailText by remember { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    val smtp = uiState.settings.serviceIntegration
    var smtpPortInput by remember(smtp.smtpPort) { mutableStateOf(smtp.smtpPort.toString()) }
    val recipients = uiState.profile.shareRecipientEmails
    var thresholdInput by remember(uiState.offRouteThresholdMeters) {
        mutableStateOf(uiState.offRouteThresholdMeters.toString())
    }

    val sem = appSemanticColors()
    val grantedCount = uiState.permissionStatuses.count { it.granted }
    val totalPerms = uiState.permissionStatuses.size
    val totalOfflineBytes = uiState.offlineRegions.sumOf { it.sizeBytes }
    val bleState = uiState.bleHeartRate
    val bleConnected = bleState.connectionState == BleHrConnectionState.CONNECTED

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("我的", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    "v0.4.0 · 离线优先",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        // Interactive Quick Overview Strip (tap any metric to jump/toggle its drawer)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OverviewMetricTile(
                    modifier = Modifier.weight(1f),
                    label = "离线地图",
                    value = "${uiState.offlineRegions.size} 个",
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
                    label = "附件",
                    value = if (bleConnected) bleState.heartRateBpm?.let { "${it}bpm" } ?: "已连" else "未连",
                    accentColor = if (bleConnected) sem.danger else MaterialTheme.colorScheme.onSurface,
                    active = accessoriesExpanded,
                    onClick = {
                        val next = !accessoriesExpanded
                        accessoriesExpanded = next
                        if (next) bleHrDrawerExpanded = true
                    },
                )
                OverviewMetricTile(
                    modifier = Modifier.weight(1f),
                    label = "应急通讯",
                    value = "${recipients.size} 位",
                    accentColor = if (recipients.isNotEmpty() || smtp.smtpActive) sem.safe else MaterialTheme.colorScheme.onSurface,
                    active = emergencySectionExpanded,
                    onClick = { emergencySectionExpanded = !emergencySectionExpanded },
                )
                OverviewMetricTile(
                    modifier = Modifier.weight(1f),
                    label = "权限",
                    value = "$grantedCount/$totalPerms",
                    accentColor = if (grantedCount == totalPerms && totalPerms > 0) sem.safe else sem.warn,
                    active = permissionsDrawerExpanded,
                    onClick = { permissionsDrawerExpanded = !permissionsDrawerExpanded },
                )
            }
        }

        // GROUP 1: 户外地图
        SettingsGroupSection(title = "户外地图") {
            SettingsDrawerRow(
                icon = ProfileIconKind.MAP,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "离线地图管理",
                subtitle = if (uiState.offlineRegions.isEmpty()) {
                    "尚未下载区域 · 推荐等高线+步道"
                } else {
                    "已缓存 ${uiState.offlineRegions.size} 个区域 · 共 ${formatBytes(totalOfflineBytes)}"
                },
                badgeText = if (uiState.offlineMapDownloading) "${uiState.offlineMapProgressPercent}%" else null,
                badgeFg = sem.cool,
                badgeBg = sem.coolBg,
                expanded = offlineMapDrawerExpanded,
                onToggle = {
                    val next = !offlineMapDrawerExpanded
                    offlineMapDrawerExpanded = next
                    if (next) onRefreshOfflineRegions()
                },
            ) {
                val parsedRadius = offlineRadiusInput.toIntOrNull()?.coerceIn(1, 50) ?: 5
                val parsedLat = offlineLatInput.toDoubleOrNull() ?: uiState.currentLatitude
                val parsedLon = offlineLonInput.toDoubleOrNull() ?: uiState.currentLongitude
                val estimate = if (offlineCustomBounds != null) {
                    OfflineMapEstimator.estimateBounds(
                        bounds = offlineCustomBounds!!,
                        minZoom = offlineMinZoom,
                        maxZoom = offlineMaxZoom,
                        basemap = offlineBasemap,
                    )
                } else if (parsedLat != null && parsedLon != null) {
                    OfflineMapEstimator.estimate(
                        centerLat = parsedLat,
                        centerLon = parsedLon,
                        radiusKm = parsedRadius,
                        minZoom = offlineMinZoom,
                        maxZoom = offlineMaxZoom,
                        basemap = offlineBasemap,
                    )
                } else null

                // Place / Mountain name search (Open-Meteo Geocoding API, free & no key)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = placeSearchQuery,
                        onValueChange = {
                            placeSearchQuery = it
                            placeSearchError = ""
                        },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runPlaceSearch() }),
                        label = { Text("搜索城市 / 山峰") },
                        placeholder = { Text("例如: 泰山 / 香山 / Zermatt") },
                    )
                    Button(
                        onClick = { runPlaceSearch() },
                        enabled = !placeSearching,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    ) {
                        Text(if (placeSearching) "搜中" else "搜索")
                    }
                }
                if (placeSearchError.isNotBlank()) {
                    Text(
                        placeSearchError,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (placeSearchResults.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        placeSearchResults.take(5).forEach { loc ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        offlineNameInput = loc.name
                                        offlineLatInput = "%.5f".format(loc.latitude)
                                        offlineLonInput = "%.5f".format(loc.longitude)
                                        offlineCustomBounds = null
                                        pickedPlaceLabel = listOfNotNull(
                                            loc.name,
                                            loc.displaySubtitle.takeIf { it.isNotBlank() },
                                            loc.elevationMeters?.let { "海拔 ${it.toInt()}m" },
                                        ).joinToString(" · ")
                                        placeSearchResults = emptyList()
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(loc.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            listOfNotNull(
                                                loc.displaySubtitle.takeIf { it.isNotBlank() },
                                                loc.elevationMeters?.let { "海拔 ${it.toInt()}m" },
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text("选定", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                if (pickedPlaceLabel.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            "📍 已定位搜索目标：$pickedPlaceLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                OutlinedTextField(
                    value = offlineNameInput,
                    onValueChange = { offlineNameInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("区域名称（可选）") },
                    placeholder = { Text("例如: 海淀周边 / 香山徒步") },
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { mapPickerVisible = true },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("在地图上选点 / 框选区域")
                    }
                    if (offlineCustomBounds != null) {
                        OutlinedButton(onClick = { offlineCustomBounds = null }) {
                            Text("清除")
                        }
                    }
                }

                if (offlineCustomBounds != null) {
                    val cb = offlineCustomBounds!!
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            "已框选自定义矩形：中心 ${"%.4f".format(cb.centerLat)}, ${"%.4f".format(cb.centerLon)}（约 ${cb.approxRadiusKm()}km）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OfflineBasemapOption.entries.forEach { option ->
                        AssistChip(
                            onClick = {
                                offlineBasemap = option
                                if (offlineMaxZoom > option.maxSupportedZoom) {
                                    offlineMaxZoom = option.maxSupportedZoom
                                }
                                if (offlineMinZoom > offlineMaxZoom) {
                                    offlineMinZoom = offlineMaxZoom
                                }
                            },
                            label = { Text(option.label) },
                            border = if (offlineBasemap == option) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("半径", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    listOf(3, 5, 10, 20, 30).forEach { r ->
                        AssistChip(
                            onClick = {
                                offlineRadiusInput = r.toString()
                                offlineCustomBounds = null
                            },
                            label = { Text("${r}km") },
                            border = if (offlineCustomBounds == null && parsedRadius == r) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                    }
                }

                OutlinedButton(
                    onClick = { offlineParamsExpanded = !offlineParamsExpanded },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (offlineParamsExpanded) "收起自定义参数 ▾" else "自定义坐标 / 缩放级别 / 半径 ▸")
                }

                if (offlineParamsExpanded) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = offlineLatInput,
                                    onValueChange = { offlineLatInput = it },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    label = { Text("中心纬度") },
                                )
                                OutlinedTextField(
                                    value = offlineLonInput,
                                    onValueChange = { offlineLonInput = it },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    label = { Text("中心经度") },
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = offlineRadiusInput,
                                    onValueChange = { offlineRadiusInput = it },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    label = { Text("半径(1~50km)") },
                                )
                                OutlinedButton(
                                    onClick = {
                                        offlineLatInput = uiState.currentLatitude?.let { "%.5f".format(it) } ?: ""
                                        offlineLonInput = uiState.currentLongitude?.let { "%.5f".format(it) } ?: ""
                                    },
                                ) {
                                    Text("用当前位置")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("最小缩放 Z$offlineMinZoom", style = MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = { offlineMinZoom = (offlineMinZoom - 1).coerceAtLeast(6) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                    ) { Text("-") }
                                    OutlinedButton(
                                        onClick = { offlineMinZoom = (offlineMinZoom + 1).coerceAtMost(offlineMaxZoom) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                    ) { Text("+") }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("最大缩放 Z$offlineMaxZoom（上限 Z${offlineBasemap.maxSupportedZoom}）", style = MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = { offlineMaxZoom = (offlineMaxZoom - 1).coerceAtLeast(offlineMinZoom) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                    ) { Text("-") }
                                    OutlinedButton(
                                        onClick = { offlineMaxZoom = (offlineMaxZoom + 1).coerceAtMost(offlineBasemap.maxSupportedZoom) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                    ) { Text("+") }
                                }
                            }
                        }
                    }
                }

                if (estimate != null) {
                    Text(
                        "预计下载：约 ${estimate.tileCount} 瓦片 · 约 ${"%.1f".format(estimate.estimatedMb)} MB" +
                            if (estimate.tileCount > 2500) "（范围较大，建议缩小半径或最大缩放）" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (estimate.tileCount > 2500) sem.warn else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Precision / sharpness quick presets
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("精度", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    listOf(
                        Triple("省流量", 9, 13),
                        Triple("均衡", 10, 15),
                        Triple("高清", 12, 16.coerceAtMost(offlineBasemap.maxSupportedZoom)),
                        Triple("超清", 13, 17.coerceAtMost(offlineBasemap.maxSupportedZoom)),
                    ).forEach { (label, zMin, zMax) ->
                        val active = offlineMinZoom == zMin && offlineMaxZoom == zMax
                        AssistChip(
                            onClick = {
                                offlineMinZoom = zMin
                                offlineMaxZoom = zMax
                            },
                            label = { Text("$label Z$zMin-$zMax") },
                            border = if (active) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            else AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val targetLat = offlineCustomBounds?.centerLat ?: parsedLat
                            val targetLon = offlineCustomBounds?.centerLon ?: parsedLon
                            if (targetLat != null && targetLon != null) {
                                onDownloadOfflineRegion(
                                    OfflineDownloadRequest(
                                        name = offlineNameInput,
                                        centerLat = targetLat,
                                        centerLon = targetLon,
                                        radiusKm = offlineCustomBounds?.approxRadiusKm() ?: parsedRadius,
                                        minZoom = offlineMinZoom,
                                        maxZoom = offlineMaxZoom,
                                        basemap = offlineBasemap,
                                        customBounds = offlineCustomBounds,
                                    )
                                )
                                offlineNameInput = ""
                            }
                        },
                        enabled = (offlineCustomBounds != null || (parsedLat != null && parsedLon != null)) &&
                            uiState.offlineActiveDownloads.size < com.gogogo.appgo.data.OfflineMapManager.MAX_CONCURRENT_DOWNLOADS,
                        modifier = Modifier.weight(1f),
                    ) {
                        val activeN = uiState.offlineActiveDownloads.size
                        Text(if (activeN > 0) "继续新增下载（$activeN/${com.gogogo.appgo.data.OfflineMapManager.MAX_CONCURRENT_DOWNLOADS}）" else "开始下载离线区域")
                    }
                    if (uiState.offlineActiveDownloads.isNotEmpty()) {
                        OutlinedButton(onClick = onPauseOfflineDownload) {
                            Text("暂停全部", color = sem.warn)
                        }
                    } else {
                        OutlinedButton(onClick = onRefreshOfflineRegions) { Text("刷新") }
                    }
                }

                if (uiState.offlineMapDownloading) {
                    LinearProgressIndicator(
                        progress = { (uiState.offlineMapProgressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (uiState.offlineMapStatus.isNotBlank()) {
                    Text(
                        uiState.offlineMapStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.offlineMapStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
                if (uiState.offlineRegions.isNotEmpty()) {
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    uiState.offlineRegions.forEach { region ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(region.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                        val isContour = region.styleId.contains("opentopo")
                                        val hasTrails = region.styleId.contains("hiking")
                                        if (isContour) {
                                            Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                                Text(
                                                    if (hasTrails) "等高线+步道" else "等高线",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                    }
                                    val eleSummary = uiState.offlineRegionElevations[region.id]
                                    Text(
                                        "${region.styleLabel} · 约 ${"%.0f".format(region.bounds.approxAreaKm2())}km² · Z${region.minZoom}~Z${region.maxZoom} · ${formatBytes(region.sizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (eleSummary != null) {
                                        Text(
                                            "▲ 海拔 ${eleSummary.minMeters}~${eleSummary.maxMeters}m · 高差 ${eleSummary.reliefMeters}m · 中心 ${eleSummary.centerMeters ?: "--"}m（已缓存等高线与趋势）",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = sem.safe,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    } else {
                                        Text(
                                            "点「预览」可查看并缓存 DEM 等高线与高度趋势",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    val activeTask = uiState.offlineActiveDownloads[region.id]
                                    if (activeTask != null) {
                                        LinearProgressIndicator(
                                            progress = { (activeTask.percent / 100f).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Text(
                                            "下载中 ${activeTask.percent}%（${activeTask.completed}/${activeTask.required}）· 可并行操作其他区域",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    } else {
                                        Text(
                                            if (region.isComplete) "✓ 已完成 · 已自动关联天气" else "下载未完成（${region.completedResources}/${region.requiredResources}）",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (region.isComplete) sem.safe else sem.warn,
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val isRegionActive = uiState.offlineActiveDownloads.containsKey(region.id)
                                    if (isRegionActive) {
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            onClick = { onPauseOfflineRegion(region.id) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        ) {
                                            Text("暂停", color = sem.warn, style = MaterialTheme.typography.labelMedium)
                                        }
                                    } else if (!region.isComplete) {
                                        Button(
                                            modifier = Modifier.weight(1f),
                                            enabled = uiState.offlineActiveDownloads.size < com.gogogo.appgo.data.OfflineMapManager.MAX_CONCURRENT_DOWNLOADS,
                                            onClick = { onResumeOfflineRegion(region.id) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        ) {
                                            Text("续传", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    OutlinedButton(
                                        modifier = Modifier.weight(1f),
                                        onClick = { previewingRegion = region },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Text("预览", style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            renameRegionInput = region.name
                                            renamingRegion = region
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Text("改名", style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(
                                        modifier = Modifier.weight(1f),
                                        onClick = { onDeleteOfflineRegion(region.id) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Text("删除", color = sem.danger, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }

        }

        // GROUP 2: 附件与传感器（默认折叠：蓝牙心率带等外设统一收纳在此）
        SettingsGroupSection(title = "附件") {
            val bleBadgeText = when (bleState.connectionState) {
                BleHrConnectionState.CONNECTED -> bleState.heartRateBpm?.let { "♥ $it bpm" } ?: stringResource(R.string.ble_hr_connected_badge)
                else -> bleState.connectionState.label
            }
            SettingsDrawerRow(
                icon = ProfileIconKind.HEART,
                iconTint = if (bleConnected) sem.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                title = "附件与传感器",
                subtitle = if (bleConnected) "心率带已连接 · ${bleState.connectedDeviceName}" else "蓝牙心率带（BLE 0x180D）· 未连接",
                badgeText = bleBadgeText,
                badgeFg = if (bleConnected) sem.danger else sem.neutral,
                badgeBg = if (bleConnected) sem.dangerBg else sem.neutralBg,
                expanded = accessoriesExpanded,
                onToggle = { accessoriesExpanded = !accessoriesExpanded },
            ) {
                Text(
                    "蓝牙心率带（标准 GATT 0x180D，自动写入 GPX <hr>）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (bleState.connectionState == BleHrConnectionState.SCANNING) {
                        OutlinedButton(onClick = onStopBleHrScan, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.ble_hr_stop_scan))
                        }
                    } else {
                        Button(onClick = onStartBleHrScan, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.ble_hr_scan))
                        }
                    }
                    if (bleConnected || bleState.connectionState == BleHrConnectionState.CONNECTING) {
                        OutlinedButton(onClick = onDisconnectBleHrDevice) {
                            Text(stringResource(R.string.action_disconnect))
                        }
                    }
                }
                if (bleState.statusMessage.isNotBlank()) {
                    Text(
                        bleState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (bleState.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (bleConnected && bleState.heartRateBpm != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = sem.dangerBg,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "实时心率（${bleState.connectedDeviceName}）",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                "♥ ${bleState.heartRateBpm} bpm",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = sem.danger,
                            )
                        }
                    }
                }
                if (bleState.discoveredDevices.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        bleState.discoveredDevices.forEach { dev ->
                            val isCurrent = dev.address == bleState.connectedDeviceAddress && bleConnected
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dev.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text(
                                            "${dev.address} · 信号 ${dev.rssi} dBm",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            if (isCurrent) onDisconnectBleHrDevice() else onConnectBleHrDevice(dev)
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    ) {
                                        Text(stringResource(if (isCurrent) R.string.action_disconnect else R.string.action_connect))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // GROUP 2: 应急与安全通讯（默认折叠，点开后展开联系人与 SMTP）
        SettingsGroupSection(title = "应急与安全通讯") {
            SettingsDrawerRow(
                icon = ProfileIconKind.MAIL,
                iconTint = if (recipients.isNotEmpty() || smtp.smtpActive) sem.safe else MaterialTheme.colorScheme.onSurfaceVariant,
                title = "应急与安全通讯",
                subtitle = "${recipients.size} 位联系人 · SMTP ${if (smtp.smtpActive) "已启用" else "未启用"}",
                badgeText = if (smtp.smtpActive) "就绪" else "未配置",
                badgeFg = if (smtp.smtpActive) sem.safe else sem.neutral,
                badgeBg = if (smtp.smtpActive) sem.safeBg else sem.neutralBg,
                expanded = emergencySectionExpanded,
                onToggle = { emergencySectionExpanded = !emergencySectionExpanded },
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
            SettingsDrawerRow(
                icon = ProfileIconKind.MAIL,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "共享联系人邮箱",
                subtitle = if (recipients.isEmpty()) "尚未添加紧急联系人邮箱" else "已保存 ${recipients.size} 位紧急联系人",
                badgeText = if (recipients.isNotEmpty()) "${recipients.size} 位" else null,
                badgeFg = sem.safe,
                badgeBg = sem.safeBg,
                expanded = contactsDrawerExpanded,
                onToggle = { contactsDrawerExpanded = !contactsDrawerExpanded },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newEmailInput,
                        onValueChange = {
                            newEmailInput = it
                            emailError = ""
                        },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        label = { Text("新增邮箱地址") },
                    )
                    Button(
                        onClick = {
                            val candidate = newEmailInput.trim()
                            when {
                                candidate.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(candidate).matches() -> {
                                    emailError = "邮箱格式不正确"
                                }
                                recipients.any { it.equals(candidate, ignoreCase = true) } -> {
                                    emailError = "该邮箱已存在"
                                }
                                else -> {
                                    onUpdateProfile(uiState.profile.copy(shareRecipientEmails = recipients + candidate))
                                    newEmailInput = ""
                                    emailError = ""
                                }
                            }
                        },
                    ) { Text("添加") }
                }
                if (emailError.isNotBlank()) {
                    Text(emailError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                recipients.forEachIndexed { idx, email ->
                    if (editingIndex == idx) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = editingEmailText,
                                onValueChange = {
                                    editingEmailText = it
                                    emailError = ""
                                },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                label = { Text("修改邮箱") },
                            )
                            OutlinedButton(
                                onClick = {
                                    val updated = editingEmailText.trim()
                                    if (updated.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(updated).matches()) {
                                        emailError = "邮箱格式不正确"
                                    } else {
                                        val next = recipients.toMutableList().apply { this[idx] = updated }
                                        onUpdateProfile(uiState.profile.copy(shareRecipientEmails = next))
                                        editingIndex = null
                                        editingEmailText = ""
                                        emailError = ""
                                    }
                                },
                            ) { Text("保存") }
                            OutlinedButton(
                                onClick = {
                                    editingIndex = null
                                    editingEmailText = ""
                                },
                            ) { Text("取消") }
                        }
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(email, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            editingIndex = idx
                                            editingEmailText = email
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    ) { Text("编辑", style = MaterialTheme.typography.labelMedium) }
                                    OutlinedButton(
                                        onClick = {
                                            val next = recipients.filterIndexed { i, _ -> i != idx }
                                            onUpdateProfile(uiState.profile.copy(shareRecipientEmails = next))
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    ) { Text("删除", color = sem.danger, style = MaterialTheme.typography.labelMedium) }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(start = 54.dp, end = 14.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            SettingsDrawerRow(
                icon = ProfileIconKind.LOCK,
                iconTint = if (smtp.smtpActive) sem.safe else MaterialTheme.colorScheme.onSurfaceVariant,
                title = "SMTP 邮件服务",
                subtitle = "Android Keystore AES-256-GCM 本地加密",
                badgeText = if (smtp.smtpActive) "已启用" else "未启用",
                badgeFg = if (smtp.smtpActive) sem.safe else sem.neutral,
                badgeBg = if (smtp.smtpActive) sem.safeBg else sem.neutralBg,
                expanded = smtpDrawerExpanded,
                onToggle = { smtpDrawerExpanded = !smtpDrawerExpanded },
            ) {
                OutlinedTextField(
                    value = smtp.smtpHost,
                    onValueChange = onSmtpHostChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("SMTP 服务器（如 smtp.gmail.com）") },
                )
                OutlinedTextField(
                    value = smtpPortInput,
                    onValueChange = {
                        smtpPortInput = it
                        it.toIntOrNull()?.let(onSmtpPortChange)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("端口（587 STARTTLS / 465 SSL）") },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("启用 TLS / SSL 加密")
                    Switch(checked = smtp.smtpUseTls, onCheckedChange = onSmtpUseTlsChange)
                }
                OutlinedTextField(
                    value = smtp.smtpUsername,
                    onValueChange = onSmtpUsernameChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("登录账号 / 邮箱") },
                )
                OutlinedTextField(
                    value = smtp.smtpPassword,
                    onValueChange = onSmtpPasswordChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    label = { Text("密码 / 应用专用授权码") },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("显示密码", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = passwordVisible, onCheckedChange = { passwordVisible = it })
                }
                OutlinedTextField(
                    value = smtp.smtpFromEmail,
                    onValueChange = onSmtpFromEmailChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    label = { Text("发件人邮箱") },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("启用 SMTP 邮件共享")
                    Switch(
                        checked = smtp.smtpEnabled,
                        onCheckedChange = onSmtpEnabledChange,
                        enabled = smtp.smtpConfigured,
                    )
                }
                Button(
                    onClick = onSendTestSmtpEmail,
                    enabled = !uiState.shareEmailSending,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (uiState.shareEmailSending) "发送中..." else "发送测试邮件")
                }
                if (uiState.shareEmailStatus.isNotBlank()) {
                    Text(
                        uiState.shareEmailStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.shareEmailStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            }
                    }
                }
            }
        }

        // GROUP 3: 系统与个性化
        SettingsGroupSection(title = "系统与个性化") {
            val permsAllOk = grantedCount == totalPerms && totalPerms > 0
            SettingsDrawerRow(
                icon = ProfileIconKind.SHIELD,
                iconTint = if (permsAllOk) sem.safe else sem.warn,
                title = "应用权限与状态",
                subtitle = "已授权 $grantedCount / $totalPerms 项 · 后台电池${if (uiState.batteryOptimizationIgnored) "不受限制" else "可能受限"}",
                badgeText = if (permsAllOk) "完备" else "待授权",
                badgeFg = if (permsAllOk) sem.safe else sem.warn,
                badgeBg = if (permsAllOk) sem.safeBg else sem.warnBg,
                expanded = permissionsDrawerExpanded,
                onToggle = { permissionsDrawerExpanded = !permissionsDrawerExpanded },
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
                                        if (item.requestableDirectly) {
                                            onRequestSinglePermission(item.permission)
                                        } else {
                                            onOpenAppSettings()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        if (item.requestableDirectly) "申请" else "设置",
                                        style = MaterialTheme.typography.labelMedium,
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
                        ) {
                            Text("去设置", style = MaterialTheme.typography.labelMedium)
                        }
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
                            border = if (uiState.settings.themeMode == mode) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else AssistChipDefaults.assistChipBorder(enabled = true),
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
                    Switch(
                        checked = uiState.offRouteAlertEnabled,
                        onCheckedChange = onOffRouteAlertEnabledChange,
                    )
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = onPreviewVoiceMilestone,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(stringResource(R.string.action_audio_test))
                        }
                        Switch(
                            checked = uiState.settings.voiceMilestonesEnabled,
                            onCheckedChange = onVoiceMilestonesEnabledChange,
                        )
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
                title = "底部导航顺序",
                subtitle = "按住右侧 ≡ 拖动即可调整标签页顺序",
                expanded = navOrderDrawerExpanded,
                onToggle = { navOrderDrawerExpanded = !navOrderDrawerExpanded },
            ) {
                DraggableNavOrderList(
                    order = uiState.settings.bottomNavOrder,
                    onOrderCommitted = onReorderBottomNav,
                )
                OutlinedButton(onClick = onResetBottomNavOrder, modifier = Modifier.fillMaxWidth()) {
                    Text("重置默认顺序")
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
                title = "本地 ZIP 备份与恢复",
                subtitle = "一键打包轨迹与航点照片（不含加密密码）",
                expanded = backupDrawerExpanded,
                onToggle = { backupDrawerExpanded = !backupDrawerExpanded },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val dateTag = java.time.LocalDate.now().toString().replace("-", "")
                            exportBackupLauncher.launch("AppGo_backup_$dateTag.zip")
                        },
                    ) { Text("导出备份 (.zip)") }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            restoreBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                        },
                    ) { Text("恢复备份") }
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

        // GROUP 4: 关于
        SettingsGroupSection(title = "应用信息") {
            SettingsDrawerRow(
                icon = ProfileIconKind.INFO,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                title = "关于 AppGo",
                subtitle = "v0.4.0 · 开源国际技术栈 · 零广告零追踪",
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

        Spacer(modifier = Modifier.height(10.dp))
    }

    renamingRegion?.let { region ->
        AlertDialog(
            onDismissRequest = { renamingRegion = null },
            title = { Text("重命名离线区域") },
            text = {
                OutlinedTextField(
                    value = renameRegionInput,
                    onValueChange = { renameRegionInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("新的区域名称") },
                )
            },
            confirmButton = {
                Button(
                    enabled = renameRegionInput.isNotBlank(),
                    onClick = {
                        val nextName = renameRegionInput.trim()
                        renamingRegion = null
                        onRenameOfflineRegion(region.id, nextName)
                    },
                ) { Text("确认") }
            },
            dismissButton = {
                OutlinedButton(onClick = { renamingRegion = null }) { Text("取消") }
            },
        )
    }

    if (mapPickerVisible) {
        val initLat = offlineLatInput.toDoubleOrNull() ?: uiState.currentLatitude ?: 39.9042
        val initLon = offlineLonInput.toDoubleOrNull() ?: uiState.currentLongitude ?: 116.4074
        val initRadius = offlineRadiusInput.toIntOrNull()?.coerceIn(1, 50) ?: 5
        OfflineMapPickerDialog(
            initialCenterLat = initLat,
            initialCenterLon = initLon,
            initialRadiusKm = initRadius,
            initialBounds = offlineCustomBounds,
            basemap = offlineBasemap,
            minZoom = offlineMinZoom,
            maxZoom = offlineMaxZoom,
            onDismiss = { mapPickerVisible = false },
            onConfirm = { bounds, isCustomBox, chosenBasemap ->
                offlineBasemap = chosenBasemap
                if (offlineMaxZoom > chosenBasemap.maxSupportedZoom) {
                    offlineMaxZoom = chosenBasemap.maxSupportedZoom
                }
                if (offlineMinZoom > offlineMaxZoom) {
                    offlineMinZoom = offlineMaxZoom
                }
                offlineLatInput = "%.5f".format(bounds.centerLat)
                offlineLonInput = "%.5f".format(bounds.centerLon)
                offlineRadiusInput = bounds.approxRadiusKm().toString()
                offlineCustomBounds = if (isCustomBox) bounds else null
                mapPickerVisible = false
            },
        )
    }

    previewingRegion?.let { region ->
        OfflineRegionPreviewDialog(
            region = region,
            sizeText = formatBytes(region.sizeBytes),
            onDismiss = { previewingRegion = null },
        )
    }
}

@Composable
private fun SettingsGroupSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
private fun SettingsDrawerRow(
    icon: ProfileIconKind,
    iconTint: Color,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    badgeFg: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    badgeBg: Color = MaterialTheme.colorScheme.primaryContainer,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileIconBadge(icon = icon, tint = iconTint)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeBg,
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = badgeFg,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                text = if (expanded) "▾" else "›",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(),
            exit = shrinkVertically(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun ProfileIconBadge(icon: ProfileIconKind, tint: Color) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(16.dp)) {
            val w = size.width
            val h = size.height
            val sw = w * 0.12f
            val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (icon) {
                ProfileIconKind.MAP -> {
                    val p = Path().apply {
                        moveTo(w * 0.08f, h * 0.25f)
                        lineTo(w * 0.36f, h * 0.12f)
                        lineTo(w * 0.64f, h * 0.26f)
                        lineTo(w * 0.92f, h * 0.12f)
                        lineTo(w * 0.92f, h * 0.76f)
                        lineTo(w * 0.64f, h * 0.90f)
                        lineTo(w * 0.36f, h * 0.76f)
                        lineTo(w * 0.08f, h * 0.90f)
                        close()
                    }
                    drawPath(p, color = tint, style = stroke)
                    drawLine(tint, Offset(w * 0.36f, h * 0.12f), Offset(w * 0.36f, h * 0.76f), strokeWidth = sw)
                    drawLine(tint, Offset(w * 0.64f, h * 0.26f), Offset(w * 0.64f, h * 0.90f), strokeWidth = sw)
                }
                ProfileIconKind.HEART -> {
                    val p = Path().apply {
                        moveTo(w * 0.50f, h * 0.86f)
                        cubicTo(w * 0.10f, h * 0.62f, w * 0.06f, h * 0.24f, w * 0.32f, h * 0.18f)
                        cubicTo(w * 0.42f, h * 0.16f, w * 0.48f, h * 0.24f, w * 0.50f, h * 0.30f)
                        cubicTo(w * 0.52f, h * 0.24f, w * 0.58f, h * 0.16f, w * 0.68f, h * 0.18f)
                        cubicTo(w * 0.94f, h * 0.24f, w * 0.90f, h * 0.62f, w * 0.50f, h * 0.86f)
                        close()
                    }
                    drawPath(p, color = tint, style = stroke)
                }
                ProfileIconKind.MAIL -> {
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(w * 0.08f, h * 0.20f),
                        size = Size(w * 0.84f, h * 0.60f),
                        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                        style = stroke,
                    )
                    val p = Path().apply {
                        moveTo(w * 0.10f, h * 0.24f)
                        lineTo(w * 0.50f, h * 0.56f)
                        lineTo(w * 0.90f, h * 0.24f)
                    }
                    drawPath(p, color = tint, style = stroke)
                }
                ProfileIconKind.LOCK -> {
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(w * 0.18f, h * 0.46f),
                        size = Size(w * 0.64f, h * 0.44f),
                        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                        style = stroke,
                    )
                    val p = Path().apply {
                        moveTo(w * 0.32f, h * 0.46f)
                        lineTo(w * 0.32f, h * 0.30f)
                        cubicTo(w * 0.32f, h * 0.10f, w * 0.68f, h * 0.10f, w * 0.68f, h * 0.30f)
                        lineTo(w * 0.68f, h * 0.46f)
                    }
                    drawPath(p, color = tint, style = stroke)
                }
                ProfileIconKind.SHIELD -> {
                    val p = Path().apply {
                        moveTo(w * 0.50f, h * 0.08f)
                        lineTo(w * 0.86f, h * 0.22f)
                        lineTo(w * 0.86f, h * 0.50f)
                        cubicTo(w * 0.86f, h * 0.72f, w * 0.68f, h * 0.86f, w * 0.50f, h * 0.94f)
                        cubicTo(w * 0.32f, h * 0.86f, w * 0.14f, h * 0.72f, w * 0.14f, h * 0.50f)
                        lineTo(w * 0.14f, h * 0.22f)
                        close()
                    }
                    drawPath(p, color = tint, style = stroke)
                }
                ProfileIconKind.CONTRAST -> {
                    drawCircle(color = tint, radius = w * 0.40f, style = stroke)
                    drawArc(
                        color = tint,
                        startAngle = 90f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(w * 0.14f, h * 0.14f),
                        size = Size(w * 0.72f, h * 0.72f),
                    )
                }
                ProfileIconKind.BARS -> {
                    drawLine(tint, Offset(w * 0.14f, h * 0.26f), Offset(w * 0.86f, h * 0.26f), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.14f, h * 0.50f), Offset(w * 0.86f, h * 0.50f), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.14f, h * 0.74f), Offset(w * 0.86f, h * 0.74f), strokeWidth = sw, cap = StrokeCap.Round)
                }
                ProfileIconKind.INFO -> {
                    drawCircle(color = tint, radius = w * 0.40f, style = stroke)
                    drawLine(tint, Offset(w * 0.50f, h * 0.46f), Offset(w * 0.50f, h * 0.72f), strokeWidth = sw, cap = StrokeCap.Round)
                    drawCircle(color = tint, radius = sw * 0.7f, center = Offset(w * 0.50f, h * 0.29f))
                }
            }
        }
    }
}

@Composable
private fun OverviewMetricTile(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    accentColor: Color,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DraggableNavOrderList(
    order: List<String>,
    onOrderCommitted: (List<String>) -> Unit,
) {
    var localOrder by remember(order) { mutableStateOf(order) }
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowHeightPx = with(LocalDensity.current) { 52.dp.toPx() }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        localOrder.forEachIndexed { index, key ->
            val label = when (key) {
                "PANEL" -> "数据面板"
                "WEATHER" -> "天气"
                "HOME" -> "记录"
                "RECORD" -> "历史"
                "PROFILE" -> "我的"
                else -> key
            }
            val isDragging = draggingKey == key
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (isDragging) dragOffsetY else 0f
                        scaleX = if (isDragging) 1.02f else 1f
                        scaleY = if (isDragging) 1.02f else 1f
                    },
                shape = RoundedCornerShape(10.dp),
                color = if (isDragging) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                border = if (isDragging) {
                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                } else null,
                shadowElevation = if (isDragging) 6.dp else 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                    Text(
                        text = "≡",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .pointerInput(key, rowHeightPx) {
                                detectDragGestures(
                                    onDragStart = {
                                        draggingKey = key
                                        dragOffsetY = 0f
                                    },
                                    onDragEnd = {
                                        draggingKey = null
                                        dragOffsetY = 0f
                                        onOrderCommitted(localOrder)
                                    },
                                    onDragCancel = {
                                        draggingKey = null
                                        dragOffsetY = 0f
                                        localOrder = order
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetY += dragAmount.y
                                        val currentIdx = localOrder.indexOf(key)
                                        if (currentIdx == -1) return@detectDragGestures
                                        if (dragOffsetY > rowHeightPx * 0.6f && currentIdx < localOrder.lastIndex) {
                                            val next = localOrder.toMutableList()
                                            next[currentIdx] = next[currentIdx + 1]
                                            next[currentIdx + 1] = key
                                            localOrder = next
                                            dragOffsetY -= rowHeightPx
                                        } else if (dragOffsetY < -rowHeightPx * 0.6f && currentIdx > 0) {
                                            val next = localOrder.toMutableList()
                                            next[currentIdx] = next[currentIdx - 1]
                                            next[currentIdx - 1] = key
                                            localOrder = next
                                            dragOffsetY += rowHeightPx
                                        }
                                    },
                                )
                            },
                    )
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
    bytes >= 1024 -> "${"%.0f".format(bytes / 1024.0)} KB"
    else -> "$bytes B"
}
