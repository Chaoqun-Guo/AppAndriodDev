package com.gogogo.appgo.ui.screens.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.OfflineBasemapOption
import com.gogogo.appgo.data.OfflineBounds
import com.gogogo.appgo.data.OfflineDownloadRequest
import com.gogogo.appgo.data.OfflineMapEstimator
import com.gogogo.appgo.data.OfflineMapManager
import com.gogogo.appgo.data.OfflineMapRegionItem
import com.gogogo.appgo.domain.weather.OpenMeteoGeocodingClient
import com.gogogo.appgo.domain.weather.WeatherLocationResult
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.OfflineMapPickerDialog
import com.gogogo.appgo.ui.common.OfflineRegionPreviewDialog
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlinx.coroutines.launch

@Composable
internal fun OfflineMapSection(
    uiState: AppUiState,
    expanded: Boolean,
    onToggleExpanded: (Boolean) -> Unit,
    onRefreshOfflineRegions: () -> Unit,
    onDownloadOfflineRegion: (OfflineDownloadRequest) -> Unit,
    onPauseOfflineDownload: () -> Unit,
    onPauseOfflineRegion: (Long) -> Unit,
    onResumeOfflineRegion: (Long) -> Unit,
    onRenameOfflineRegion: (Long, String) -> Unit,
    onDeleteOfflineRegion: (Long) -> Unit,
) {
    val sem = appSemanticColors()
    val scope = rememberCoroutineScope()
    val totalOfflineBytes = uiState.offlineRegions.sumOf { it.sizeBytes }

    var placeSearchQuery by remember { mutableStateOf("") }
    var placeSearchResults by remember { mutableStateOf<List<WeatherLocationResult>>(emptyList()) }
    var placeSearching by remember { mutableStateOf(false) }
    var placeSearchError by remember { mutableStateOf("") }
    var pickedPlaceLabel by remember { mutableStateOf("") }

    var offlineNameInput by remember { mutableStateOf("") }
    var offlineRadiusInput by rememberSaveable { mutableStateOf("5") }
    var offlineBasemap by rememberSaveable { mutableStateOf(OfflineBasemapOption.OPENTOPO_HIKING) }
    var offlineMinZoom by rememberSaveable { mutableIntStateOf(10) }
    var offlineMaxZoom by rememberSaveable { mutableIntStateOf(15) }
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

    SettingsGroupSection(title = stringResource(R.string.profile_group_maps)) {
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
            expanded = expanded,
            onToggle = {
                val next = !expanded
                onToggleExpanded(next)
                if (next) onRefreshOfflineRegions()
            },
        ) {
            val parsedRadius = offlineRadiusInput.toIntOrNull()?.coerceIn(1, 50) ?: 5
            val parsedLat = offlineLatInput.toDoubleOrNull() ?: uiState.currentLatitude
            val parsedLon = offlineLonInput.toDoubleOrNull() ?: uiState.currentLongitude
            val estimate = if (offlineCustomBounds != null) {
                OfflineMapEstimator.estimateBounds(offlineCustomBounds!!, offlineMinZoom, offlineMaxZoom, offlineBasemap)
            } else if (parsedLat != null && parsedLon != null) {
                OfflineMapEstimator.estimate(parsedLat, parsedLon, parsedRadius, offlineMinZoom, offlineMaxZoom, offlineBasemap)
            } else null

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
                    label = { Text(stringResource(R.string.profile_offline_search_label)) },
                    placeholder = { Text("例如: 泰山 / 香山 / Zermatt") },
                )
                Button(
                    onClick = { runPlaceSearch() },
                    enabled = !placeSearching,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                ) {
                    Text(if (placeSearching) "…" else stringResource(R.string.profile_offline_search_action))
                }
            }
            if (placeSearchError.isNotBlank()) {
                Text(placeSearchError, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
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
                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer) {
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
                Button(onClick = { mapPickerVisible = true }, modifier = Modifier.weight(1f)) {
                    Text("在地图上选点 / 框选区域")
                }
                if (offlineCustomBounds != null) {
                    OutlinedButton(onClick = { offlineCustomBounds = null }) { Text("清除") }
                }
            }

            offlineCustomBounds?.let { cb ->
                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer) {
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
                            if (offlineMaxZoom > option.maxSupportedZoom) offlineMaxZoom = option.maxSupportedZoom
                            if (offlineMinZoom > offlineMaxZoom) offlineMinZoom = offlineMaxZoom
                        },
                        label = { Text(option.label) },
                        border = if (offlineBasemap == option) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        else AssistChipDefaults.assistChipBorder(enabled = true),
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
                        border = if (offlineCustomBounds == null && parsedRadius == r) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        else AssistChipDefaults.assistChipBorder(enabled = true),
                    )
                }
            }

            OutlinedButton(onClick = { offlineParamsExpanded = !offlineParamsExpanded }, modifier = Modifier.fillMaxWidth()) {
                Text(if (offlineParamsExpanded) "收起自定义参数 ▾" else "自定义坐标 / 缩放级别 / 半径 ▸")
            }

            if (offlineParamsExpanded) {
                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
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
                            ) { Text("用当前位置") }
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
                        uiState.offlineActiveDownloads.size < OfflineMapManager.MAX_CONCURRENT_DOWNLOADS,
                    modifier = Modifier.weight(1f),
                ) {
                    val activeN = uiState.offlineActiveDownloads.size
                    Text(if (activeN > 0) "继续新增下载（$activeN/${OfflineMapManager.MAX_CONCURRENT_DOWNLOADS}）" else "开始下载离线区域")
                }
                if (uiState.offlineActiveDownloads.isNotEmpty()) {
                    OutlinedButton(onClick = onPauseOfflineDownload) {
                        Text(stringResource(R.string.profile_offline_pause_all), color = sem.warn)
                    }
                } else {
                    OutlinedButton(onClick = onRefreshOfflineRegions) { Text(stringResource(R.string.action_refresh)) }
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
                                    ) { Text(stringResource(R.string.profile_offline_pause), color = sem.warn, style = MaterialTheme.typography.labelMedium) }
                                } else if (!region.isComplete) {
                                    Button(
                                        modifier = Modifier.weight(1f),
                                        enabled = uiState.offlineActiveDownloads.size < OfflineMapManager.MAX_CONCURRENT_DOWNLOADS,
                                        onClick = { onResumeOfflineRegion(region.id) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    ) { Text(stringResource(R.string.profile_offline_resume), style = MaterialTheme.typography.labelMedium) }
                                }
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    onClick = { previewingRegion = region },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                ) { Text(stringResource(R.string.action_preview), style = MaterialTheme.typography.labelMedium) }
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        renameRegionInput = region.name
                                        renamingRegion = region
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                ) { Text(stringResource(R.string.action_rename), style = MaterialTheme.typography.labelMedium) }
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    onClick = { onDeleteOfflineRegion(region.id) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                ) { Text(stringResource(R.string.action_delete), color = sem.danger, style = MaterialTheme.typography.labelMedium) }
                            }
                        }
                    }
                }
            }
        }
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
                if (offlineMaxZoom > chosenBasemap.maxSupportedZoom) offlineMaxZoom = chosenBasemap.maxSupportedZoom
                if (offlineMinZoom > offlineMaxZoom) offlineMinZoom = offlineMaxZoom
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
