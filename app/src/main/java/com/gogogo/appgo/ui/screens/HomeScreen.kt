package com.gogogo.appgo.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.gogogo.appgo.R
import com.gogogo.appgo.data.GpxAnalytics
import com.gogogo.appgo.data.GpxParser
import com.gogogo.appgo.domain.navigation.GpxNamePreset
import com.gogogo.appgo.domain.navigation.GpxNameTemplate
import com.gogogo.appgo.domain.navigation.GpxNameToken
import com.gogogo.appgo.domain.navigation.GpxNameTokenType
import com.gogogo.appgo.domain.navigation.SavedGpxPreset
import com.gogogo.appgo.model.GpsLogMode
import com.gogogo.appgo.model.GpsRecordStep
import com.gogogo.appgo.model.WaypointCategory
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import com.gogogo.appgo.ui.common.MapLibreTrackView
import com.gogogo.appgo.ui.common.TrackMapBasemap
import com.gogogo.appgo.ui.common.azimuthDirection
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.common.formatDuration
import com.gogogo.appgo.ui.theme.appSemanticColors
import com.gogogo.appgo.ui.common.formatPace
import kotlin.math.roundToInt
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    uiState: AppUiState,
    onRequestLocationPermission: () -> Unit,
    onFileNameChange: (String) -> Unit,
    onDateTimeChange: (LocalDateTime) -> Unit,
    onCreateFile: () -> Unit,
    onEnterMode: (GpsLogMode) -> Unit,
    onStepChange: (GpsRecordStep) -> Unit,
    onManualRecord: () -> Unit,
    onStartAutoRecord: () -> Unit,
    onToggleAutoRecord: () -> Unit,
    onPeriodSecondsChange: (Int) -> Unit,
    onFrequencyChange: (Int) -> Unit,
    onToggleOffRouteAlert: (Boolean) -> Unit,
    onClearReferenceRoute: () -> Unit,
    onDownloadRouteCorridor: () -> Unit = {},
    onStartTrackBack: () -> Unit,
    onOpenSosDialog: () -> Unit,
    onAddWaypoint: (WaypointCategory, String, String, String?) -> Unit,
    onEnablePowerSaving: () -> Unit,
    onFinishRecording: () -> Unit,
    onSaveCustomPreset: (SavedGpxPreset) -> Unit = {},
    onDeleteCustomPreset: (String) -> Unit = {},
    onOpenOfflineMaps: () -> Unit = {},
) {
    var periodInput by remember(uiState.gpsLogPeriodSeconds) { mutableStateOf(uiState.gpsLogPeriodSeconds.toString()) }
    var frequencyInput by remember(uiState.gpsLogFrequencyPerPeriod) { mutableStateOf(uiState.gpsLogFrequencyPerPeriod.toString()) }
    var timeDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var builderExpanded by rememberSaveable { mutableStateOf(false) }
    var setupMapExpanded by rememberSaveable { mutableStateOf(false) }
    var setupBasemap by rememberSaveable { mutableStateOf(TrackMapBasemap.OPENTOPO_HIKING) }
    var setupRecenterTrigger by remember { mutableIntStateOf(0) }
    var customSamplingExpanded by rememberSaveable { mutableStateOf(false) }
    var refDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var selectedTemplate by rememberSaveable { mutableStateOf(GpxNameTemplate.DATE) }
    var selectedActivity by rememberSaveable { mutableStateOf(GpxNamePreset.ACTIVITY_TAGS.first()) }
    var customTokens by remember {
        mutableStateOf(
            listOf(
                GpxNameToken(GpxNameTokenType.DATE),
                GpxNameToken(GpxNameTokenType.LOCATION),
                GpxNameToken(GpxNameTokenType.ACTIVITY),
            )
        )
    }
    var customLiteralDialogVisible by remember { mutableStateOf(false) }
    var customLiteralInput by remember { mutableStateOf("") }
    var savePresetDialogVisible by remember { mutableStateOf(false) }
    var savePresetNameInput by remember { mutableStateOf("") }

    fun applyTokens(tokens: List<GpxNameToken>, activity: String = selectedActivity) {
        val now = LocalDateTime.now()
        onDateTimeChange(now)
        onFileNameChange(
            GpxNamePreset.buildFromTokens(
                tokens = tokens,
                dateTime = now,
                addressText = uiState.currentAddressText,
                activityTag = activity,
                altitudeMeters = if (uiState.hasAltitudeData) uiState.currentAltitude else null,
                fallbackLat = uiState.currentLatitude,
                fallbackLon = uiState.currentLongitude,
            )
        )
    }

    when (uiState.gpsRecordStep) {
        GpsRecordStep.SELECT_MODE -> {
            val effectiveInterval = ((uiState.gpsLogPeriodSeconds.coerceAtLeast(5) * 1000L) /
                uiState.gpsLogFrequencyPerPeriod.coerceAtLeast(1)).coerceAtLeast(1000L)
            val previewName = (uiState.gpsLogFileName.trim().ifBlank {
                GpxNamePreset.build(
                    template = selectedTemplate,
                    dateTime = uiState.gpsLogDateTime,
                    addressText = uiState.currentAddressText,
                    activityTag = selectedActivity,
                    fallbackLat = uiState.currentLatitude,
                    fallbackLon = uiState.currentLongitude,
                )
            }).removeSuffix(".gpx") + ".gpx"

            Column(
                modifier = modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Header with live GPS fix pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.nav_record), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (uiState.hasAltitudeData) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                val altSrcLocalized = when (uiState.altitudeSourceLabel) {
                                    "气压(气象校准)" -> stringResource(R.string.alt_src_baro_weather)
                                    "气压(GPS校准)" -> stringResource(R.string.alt_src_baro_gps)
                                    "气压计(未校准)" -> stringResource(R.string.alt_src_baro_raw)
                                    else -> uiState.altitudeSourceLabel
                                }
                                Text(
                                    text = "${uiState.currentAltitude.roundToInt()}m · $altSrcLocalized",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (uiState.hasLocationFix) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = if (uiState.hasLocationFix) {
                                    "GPS ±${uiState.locationAccuracyMeters?.roundToInt() ?: "--"}m"
                                } else "等待定位",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.hasLocationFix) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }

                if (!uiState.hasLocationPermission) {
                    LocationPermissionCard(onRequestLocationPermission = onRequestLocationPermission)
                }

                // Resume banner when an active file already exists
                if (uiState.gpsLogCurrentFile != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "当前未结束：${uiState.gpsLogCurrentFile}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                )
                                Text(
                                    "已记录 ${uiState.gpsLogPointCount} 点" + if (uiState.gpsLogAutoRunning) " · 后台运行中" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Button(
                                onClick = {
                                    onStepChange(
                                        if (uiState.gpsLogMode == GpsLogMode.MANUAL) GpsRecordStep.MANUAL_RUNNING
                                        else GpsRecordStep.AUTO_RUNNING
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                Text("继续")
                            }
                        }
                    }
                }

                // UNIFIED FILE NAMING + PRESETS + TIMESTAMP CARD
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(stringResource(R.string.rec_naming_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = uiState.gpsLogFileName,
                            onValueChange = onFileNameChange,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            label = { Text(stringResource(R.string.record_gpx_name_label)) },
                            placeholder = { Text(previewName.removeSuffix(".gpx")) },
                        )
                        Text(
                            stringResource(R.string.rec_saves_as, previewName),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )

                        // Preset Template Chips
                        Text(stringResource(R.string.rec_templates_hint), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            GpxNameTemplate.entries.forEach { tpl ->
                                val tplDisplay = when (tpl) {
                                    GpxNameTemplate.DATE -> stringResource(R.string.tmpl_date)
                                    GpxNameTemplate.DATE_TIME -> stringResource(R.string.tmpl_date_time)
                                    GpxNameTemplate.LOCATION -> stringResource(R.string.tmpl_location)
                                    GpxNameTemplate.DATE_LOCATION -> stringResource(R.string.tmpl_date_location)
                                }
                                AssistChip(
                                    onClick = {
                                        selectedTemplate = tpl
                                        val now = LocalDateTime.now()
                                        onDateTimeChange(now)
                                        onFileNameChange(
                                            GpxNamePreset.build(
                                                template = tpl,
                                                dateTime = now,
                                                addressText = uiState.currentAddressText,
                                                activityTag = selectedActivity,
                                                fallbackLat = uiState.currentLatitude,
                                                fallbackLon = uiState.currentLongitude,
                                            )
                                        )
                                    },
                                    label = { Text(tplDisplay) },
                                    border = if (selectedTemplate == tpl) {
                                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    } else AssistChipDefaults.assistChipBorder(enabled = true),
                                )
                            }
                        }

                        // Activity Tag Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            GpxNamePreset.ACTIVITY_TAGS.forEach { tag ->
                                val tagDisplay = when (tag) {
                                    "徒步" -> stringResource(R.string.act_hike)
                                    "跑步" -> stringResource(R.string.act_run)
                                    "骑行" -> stringResource(R.string.act_bike)
                                    "越野" -> stringResource(R.string.act_trail)
                                    "攀登" -> stringResource(R.string.act_climb)
                                    "露营" -> stringResource(R.string.act_camp)
                                    else -> tag
                                }
                                AssistChip(
                                    onClick = {
                                        selectedActivity = tag
                                        onFileNameChange(
                                            GpxNamePreset.build(
                                                template = selectedTemplate,
                                                dateTime = uiState.gpsLogDateTime,
                                                addressText = uiState.currentAddressText,
                                                activityTag = tag,
                                                fallbackLat = uiState.currentLatitude,
                                                fallbackLon = uiState.currentLongitude,
                                            )
                                        )
                                    },
                                    label = { Text(tagDisplay) },
                                    border = if (selectedActivity == tag) {
                                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    } else AssistChipDefaults.assistChipBorder(enabled = true),
                                )
                            }
                        }

                        // User-saved custom presets (one-tap reuse)
                        if (uiState.savedGpxPresets.isNotEmpty()) {
                            Text("我的预置模板（点击套用）", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                uiState.savedGpxPresets.forEach { preset ->
                                    AssistChip(
                                        onClick = {
                                            customTokens = preset.tokens
                                            applyTokens(preset.tokens)
                                        },
                                        label = { Text("★ ${preset.name}") },
                                        border = AssistChipDefaults.assistChipBorder(enabled = true),
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Modular custom token builder drawer (Date + Time + Location + Altitude + Activity + Custom String)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { builderExpanded = !builderExpanded }
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.rec_custom_tokens, customTokens.joinToString(" + ") { it.displayLabel() }),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                            )
                            Text(
                                stringResource(if (builderExpanded) R.string.rec_hide else R.string.rec_edit),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        AnimatedVisibility(visible = builderExpanded) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text("已选组合（点击移除）：", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        customTokens.forEachIndexed { idx, tok ->
                                            AssistChip(
                                                onClick = {
                                                    val next = customTokens.filterIndexed { i, _ -> i != idx }
                                                    customTokens = next
                                                    applyTokens(next)
                                                },
                                                label = { Text("${tok.displayLabel()} ×") },
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                            )
                                        }
                                    }
                                    Text("添加元模块：", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        listOf(
                                            GpxNameTokenType.DATE,
                                            GpxNameTokenType.TIME,
                                            GpxNameTokenType.LOCATION,
                                            GpxNameTokenType.ACTIVITY,
                                            GpxNameTokenType.ALTITUDE,
                                        ).forEach { type ->
                                            AssistChip(
                                                onClick = {
                                                    val next = customTokens + GpxNameToken(type)
                                                    customTokens = next
                                                    applyTokens(next)
                                                },
                                                label = { Text("+ ${type.label}") },
                                                border = AssistChipDefaults.assistChipBorder(enabled = true),
                                            )
                                        }
                                        AssistChip(
                                            onClick = {
                                                customLiteralInput = ""
                                                customLiteralDialogVisible = true
                                            },
                                            label = { Text("+ 自定义词") },
                                            border = AssistChipDefaults.assistChipBorder(enabled = true),
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            modifier = Modifier.weight(1f),
                                            enabled = customTokens.isNotEmpty(),
                                            onClick = { applyTokens(customTokens) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        ) { Text("套用组合") }
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            enabled = customTokens.isNotEmpty(),
                                            onClick = {
                                                savePresetNameInput = ""
                                                savePresetDialogVisible = true
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        ) { Text("存为预置") }
                                    }
                                    if (uiState.savedGpxPresets.isNotEmpty()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            uiState.savedGpxPresets.forEach { preset ->
                                                AssistChip(
                                                    onClick = { onDeleteCustomPreset(preset.name) },
                                                    label = { Text("删 ${preset.name} ×") },
                                                    border = AssistChipDefaults.assistChipBorder(enabled = true),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Inline collapsible timestamp & pre-create file controls
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { timeDrawerExpanded = !timeDrawerExpanded }
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.rec_timestamp, uiState.gpsLogDateTime.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                stringResource(if (timeDrawerExpanded) R.string.rec_hide else R.string.rec_more),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        AnimatedVisibility(visible = timeDrawerExpanded) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    onClick = { onDateTimeChange(LocalDateTime.now()) },
                                ) { Text("刷新当前时间") }
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    onClick = onCreateFile,
                                ) { Text("仅预先建档") }
                            }
                        }
                    }
                }

                // OUTDOOR SAMPLING SCENE PRESETS CARD
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.record_sampling_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                stringResource(R.string.rec_interval_approx, "%.1f".format(effectiveInterval / 1000.0)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val presets = listOf(
                                Triple(stringResource(R.string.rec_sample_fine), 1, "越野/技术"),
                                Triple(stringResource(R.string.rec_sample_std), 5, "徒步推荐"),
                                Triple(stringResource(R.string.rec_sample_eco), 15, "重装多日"),
                            )
                            presets.forEach { (label, sec, _) ->
                                val isSelected = !customSamplingExpanded &&
                                    ((sec == 1 && uiState.gpsLogPeriodSeconds == 5 && uiState.gpsLogFrequencyPerPeriod == 5) ||
                                        (sec != 1 && uiState.gpsLogPeriodSeconds == sec && uiState.gpsLogFrequencyPerPeriod == 1))
                                AssistChip(
                                    onClick = {
                                        customSamplingExpanded = false
                                        if (sec == 1) {
                                            // Minimum periodSeconds is 5, so 5s/5 times = 1s interval
                                            onPeriodSecondsChange(5)
                                            onFrequencyChange(5)
                                        } else {
                                            onPeriodSecondsChange(sec)
                                            onFrequencyChange(1)
                                        }
                                    },
                                    label = { Text(label) },
                                    border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    else AssistChipDefaults.assistChipBorder(enabled = true),
                                )
                            }
                            AssistChip(
                                onClick = { customSamplingExpanded = !customSamplingExpanded },
                                label = { Text(stringResource(R.string.rec_sample_custom)) },
                                border = if (customSamplingExpanded) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                else AssistChipDefaults.assistChipBorder(enabled = true),
                            )
                        }
                        AnimatedVisibility(visible = customSamplingExpanded) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    value = periodInput,
                                    onValueChange = {
                                        periodInput = it
                                        it.toIntOrNull()?.let(onPeriodSecondsChange)
                                    },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    label = { Text("周期(秒≥5)") },
                                )
                                OutlinedTextField(
                                    value = frequencyInput,
                                    onValueChange = {
                                        frequencyInput = it
                                        it.toIntOrNull()?.let(onFrequencyChange)
                                    },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    label = { Text("频率(次/周期)") },
                                )
                            }
                        }
                    }
                }

                // Pre-hike hint when current GPS location is not covered by any downloaded offline region
                val curLat = uiState.currentLatitude
                val curLon = uiState.currentLongitude
                val coveredByOffline = if (curLat != null && curLon != null) {
                    uiState.offlineRegions.any { reg ->
                        val minLat = minOf(reg.south, reg.north)
                        val maxLat = maxOf(reg.south, reg.north)
                        val minLon = minOf(reg.west, reg.east)
                        val maxLon = maxOf(reg.west, reg.east)
                        curLat in minLat..maxLat && curLon in minLon..maxLon
                    }
                } else true
                if (uiState.hasLocationFix && !coveredByOffline) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = appSemanticColors().warnBg,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    stringResource(R.string.rec_no_offline_map_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = appSemanticColors().warn,
                                )
                                Text(
                                    stringResource(R.string.rec_no_offline_map_desc),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedButton(
                                onClick = onOpenOfflineMaps,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(stringResource(R.string.rec_go_offline_maps), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                // ONE-TAP GLOVE-FRIENDLY START ACTIONS (aligned with AppRadii.Control & balanced 48dp/44dp height)
                Button(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        if (uiState.gpsLogFileName.isBlank()) {
                            onFileNameChange(previewName.removeSuffix(".gpx"))
                        }
                        onStartAutoRecord()
                    },
                ) {
                    Text(
                        androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.record_start_auto_btn),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                OutlinedButton(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        if (uiState.gpsLogFileName.isBlank()) {
                            onFileNameChange(previewName.removeSuffix(".gpx"))
                        }
                        onEnterMode(GpsLogMode.MANUAL)
                    },
                ) {
                    Text(
                        stringResource(R.string.record_mode_manual),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                if (uiState.gpsLogStatus.isNotBlank()) {
                    Text(
                        uiState.gpsLogStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.gpsLogStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }

                // Reference route drawer (shown when a reference GPX is active)
                if (uiState.referenceRouteFileName != null) {
                    ReferenceRouteDrawer(
                        uiState = uiState,
                        expanded = refDrawerExpanded,
                        onToggle = { refDrawerExpanded = !refDrawerExpanded },
                        onToggleAlert = onToggleOffRouteAlert,
                        onClear = onClearReferenceRoute,
                        onDownloadCorridor = onDownloadRouteCorridor,
                    )
                }

                // Pre-trip interactive contour map & route-drawing/measure drawer
                CollapsibleSectionCard(
                    title = androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.record_map_drawer_title),
                    subtitle = stringResource(R.string.rec_map_subtitle, setupBasemap.label),
                    expanded = setupMapExpanded,
                    onToggle = { setupMapExpanded = !setupMapExpanded },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TrackMapBasemap.entries
                            .filter { it != TrackMapBasemap.OFFLINE_CANVAS }
                            .forEach { basemap ->
                                AssistChip(
                                    onClick = { setupBasemap = basemap },
                                    label = { Text(basemap.label) },
                                    border = if (setupBasemap == basemap) {
                                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    } else AssistChipDefaults.assistChipBorder(enabled = true),
                                )
                            }
                    }
                    val curLatLon = if (uiState.currentLatitude != null && uiState.currentLongitude != null) {
                        uiState.currentLatitude to uiState.currentLongitude
                    } else null
                    MapLibreTrackView(
                        points = uiState.gpsLogLivePoints,
                        basemap = setupBasemap,
                        referencePoints = uiState.referenceRoutePoints,
                        waypoints = uiState.gpsLogLiveWaypoints,
                        currentLocation = curLatLon,
                        autoFollowCamera = false,
                        recenterTrigger = setupRecenterTrigger,
                        showControls = true,
                        showOfflineContours = true,
                        offlineRegionsKey = uiState.offlineRegions.map { it.id },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(270.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }
            }
        }

        GpsRecordStep.MANUAL_RUNNING -> {
            RecordRunningLayout(
                modifier = modifier,
                title = "手动记录中",
                uiState = uiState,
                primaryText = "记录当前定位点",
                onRequestLocationPermission = onRequestLocationPermission,
                onPrimary = onManualRecord,
                onToggleOffRouteAlert = onToggleOffRouteAlert,
                onClearReferenceRoute = onClearReferenceRoute,
                onDownloadRouteCorridor = onDownloadRouteCorridor,
                onStartTrackBack = onStartTrackBack,
                onOpenSosDialog = onOpenSosDialog,
                onAddWaypoint = onAddWaypoint,
                onEnablePowerSaving = onEnablePowerSaving,
                onFinish = onFinishRecording,
                onBack = { onStepChange(GpsRecordStep.SELECT_MODE) },
            )
        }

        GpsRecordStep.AUTO_SETUP -> {
            val effectiveInterval = ((uiState.gpsLogPeriodSeconds.coerceAtLeast(5) * 1000L) /
                uiState.gpsLogFrequencyPerPeriod.coerceAtLeast(1)).coerceAtLeast(1000L)
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("自动记录设置", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (!uiState.hasLocationPermission) {
                    LocationPermissionCard(onRequestLocationPermission = onRequestLocationPermission)
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "目标文件: ${uiState.gpsLogCurrentFile ?: "将在开始时创建"}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = periodInput,
                                onValueChange = {
                                    periodInput = it
                                    it.toIntOrNull()?.let(onPeriodSecondsChange)
                                },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                label = { Text("周期(秒)") },
                            )
                            OutlinedTextField(
                                value = frequencyInput,
                                onValueChange = {
                                    frequencyInput = it
                                    it.toIntOrNull()?.let(onFrequencyChange)
                                },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                label = { Text("频率(次/周期)") },
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                "实际采样间隔: ${"%.1f".format(effectiveInterval / 1000.0)} 秒/点（支持锁屏后台记录）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                        Button(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            onClick = onStartAutoRecord,
                        ) {
                            Text("开始后台记录")
                        }
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onStepChange(GpsRecordStep.SELECT_MODE) },
                        ) {
                            Text("返回")
                        }
                    }
                }
            }
        }

        GpsRecordStep.AUTO_RUNNING -> {
            RecordRunningLayout(
                modifier = modifier,
                title = if (uiState.gpsLogAutoRunning) "自动记录中" else "自动记录已暂停",
                uiState = uiState,
                primaryText = if (uiState.gpsLogAutoRunning) "停止自动记录" else "继续自动记录",
                onRequestLocationPermission = onRequestLocationPermission,
                onPrimary = onToggleAutoRecord,
                onToggleOffRouteAlert = onToggleOffRouteAlert,
                onClearReferenceRoute = onClearReferenceRoute,
                onDownloadRouteCorridor = onDownloadRouteCorridor,
                onStartTrackBack = onStartTrackBack,
                onOpenSosDialog = onOpenSosDialog,
                onAddWaypoint = onAddWaypoint,
                onEnablePowerSaving = onEnablePowerSaving,
                onFinish = onFinishRecording,
                onBack = { onStepChange(GpsRecordStep.AUTO_SETUP) },
            )
        }
    }
    if (customLiteralDialogVisible) {
        AlertDialog(
            onDismissRequest = { customLiteralDialogVisible = false },
            title = { Text("添加自定义命名字符串") },
            text = {
                OutlinedTextField(
                    value = customLiteralInput,
                    onValueChange = { customLiteralInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("例如: 西山环线 / 团队A / 测试") },
                )
            },
            confirmButton = {
                Button(
                    enabled = customLiteralInput.isNotBlank(),
                    onClick = {
                        val next = customTokens + GpxNameToken(GpxNameTokenType.CUSTOM, customLiteralInput.trim())
                        customTokens = next
                        applyTokens(next)
                        customLiteralDialogVisible = false
                    },
                ) { Text("添加") }
            },
            dismissButton = {
                OutlinedButton(onClick = { customLiteralDialogVisible = false }) { Text("取消") }
            },
        )
    }

    if (savePresetDialogVisible) {
        AlertDialog(
            onDismissRequest = { savePresetDialogVisible = false },
            title = { Text("保存为我的预置模板") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "组合：${customTokens.joinToString(" + ") { it.displayLabel() }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = savePresetNameInput,
                        onValueChange = { savePresetNameInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("预置名称（如：周末拉练）") },
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = savePresetNameInput.isNotBlank(),
                    onClick = {
                        onSaveCustomPreset(SavedGpxPreset(savePresetNameInput.trim(), customTokens))
                        savePresetDialogVisible = false
                    },
                ) { Text("保存") }
            },
            dismissButton = {
                OutlinedButton(onClick = { savePresetDialogVisible = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun LocationPermissionCard(onRequestLocationPermission: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("需要位置权限", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
                Text(
                    "未授权无法获取 GPS 并记录轨迹。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Button(onClick = onRequestLocationPermission) { Text("授权") }
        }
    }
}

@Composable
private fun ReferenceRouteDrawer(
    uiState: AppUiState,
    expanded: Boolean,
    onToggle: () -> Unit,
    onToggleAlert: (Boolean) -> Unit,
    onClear: () -> Unit,
    onDownloadCorridor: () -> Unit = {},
) {
    val dist = uiState.offRouteDistanceMeters
    val tb = uiState.trackBackGuidance
    val subtitle = buildString {
        append(
            when {
                dist == null -> "等待定位计算偏航距离"
                uiState.isOffRoute -> "⚠️ 偏航 ${"%.1f".format(dist)} m（阈值 ${uiState.offRouteThresholdMeters}m）"
                else -> "✓ 在路线上（距参考 ${"%.1f".format(dist)} m）"
            }
        )
        if (tb != null) {
            append(" · 返航 ${formatDistance(tb.distanceToStartMeters, uiState.settings.unitSystem)} ${azimuthDirection(tb.bearingToStartDegrees)}")
        }
        val prog = uiState.routeProgress
        if (prog != null) {
            append(" · 剩 ${formatDistance(prog.remainingDistanceMeters, uiState.settings.unitSystem)}")
        }
    }
    CollapsibleSectionCard(
        title = "导航参考：${uiState.referenceRouteFileName ?: ""}",
        subtitle = subtitle,
        badgeText = if (uiState.isOffRoute) "偏航" else "导航中",
        expanded = expanded,
        onToggle = onToggle,
    ) {
        uiState.routeProgress?.let { prog ->
            val pct = (prog.progressFraction * 100f).toInt().coerceIn(0, 100)
            val etaText = prog.estimatedRemainingSeconds?.let { GpxAnalytics.formatCompactDuration(it) } ?: "--"
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                    progress = { prog.progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LiveStatCell(Modifier.weight(1f), "进度", "$pct%")
                    LiveStatCell(Modifier.weight(1f), "剩余距离", formatDistance(prog.remainingDistanceMeters, uiState.settings.unitSystem))
                    LiveStatCell(Modifier.weight(1f), "剩余爬升", com.gogogo.appgo.ui.common.formatAltitude(prog.remainingElevationGainMeters, uiState.settings.unitSystem))
                    LiveStatCell(Modifier.weight(1f), "预估剩余", etaText)
                }
                val remSec = prog.estimatedRemainingSeconds
                val sunsetText = uiState.weather.sunsetTimeText
                if (remSec != null && remSec > 0L && sunsetText.contains(":")) {
                    val parts = sunsetText.split(":")
                    val sh = parts.getOrNull(0)?.trim()?.toIntOrNull()
                    val sm = parts.getOrNull(1)?.trim()?.toIntOrNull()
                    if (sh != null && sm != null && sh in 0..23 && sm in 0..59) {
                        val now = java.time.LocalTime.now()
                        val eta = now.plusSeconds(remSec)
                        val etaStr = "%02d:%02d".format(eta.hour, eta.minute)
                        val sunsetSec = java.time.LocalTime.of(sh, sm).toSecondOfDay().toLong()
                        val marginMin = ((sunsetSec - (now.toSecondOfDay().toLong() + remSec)) / 60L).toInt()
                        val sem = appSemanticColors()
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = if (marginMin >= 0) sem.safeBg else sem.warnBg,
                        ) {
                            Text(
                                text = if (marginMin >= 0) {
                                    androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.hike_plan_sunset_ok, etaStr, marginMin)
                                } else {
                                    androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.hike_plan_sunset_late, etaStr, -marginMin)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (marginMin >= 0) sem.safe else sem.warn,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("偏航震动与通知提醒（>${uiState.offRouteThresholdMeters}m）", style = MaterialTheme.typography.bodySmall)
            Switch(checked = uiState.offRouteAlertEnabled, onCheckedChange = onToggleAlert)
        }
        // One-tap corridor offline map + DEM cache around the active reference GPX route
        val corridorEstimate = remember(uiState.referenceRoutePoints) {
            val b = com.gogogo.appgo.data.OfflineMapEstimator.boundsForTrack(uiState.referenceRoutePoints, paddingKm = 2.0)
                ?: return@remember null
            com.gogogo.appgo.data.OfflineMapEstimator.estimateBounds(
                bounds = b,
                minZoom = 10,
                maxZoom = 15,
                basemap = com.gogogo.appgo.data.OfflineBasemapOption.OPENTOPO_HIKING,
            )
        }
        if (corridorEstimate != null) {
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = uiState.offlineActiveDownloads.size < com.gogogo.appgo.data.OfflineMapManager.MAX_CONCURRENT_DOWNLOADS,
                onClick = onDownloadCorridor,
            ) {
                Text(
                    androidx.compose.ui.res.stringResource(
                        com.gogogo.appgo.R.string.record_corridor_cache_btn,
                        "%.1f".format(corridorEstimate.estimatedMb),
                    )
                )
            }
            if (uiState.offlineMapStatus.isNotBlank()) {
                Text(
                    uiState.offlineMapStatus,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (uiState.offlineMapStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        }
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = onClear) {
            Text("清除参考轨迹")
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecordRunningLayout(
    modifier: Modifier = Modifier,
    title: String,
    uiState: AppUiState,
    primaryText: String,
    onRequestLocationPermission: () -> Unit,
    onPrimary: () -> Unit,
    onToggleOffRouteAlert: (Boolean) -> Unit,
    onClearReferenceRoute: () -> Unit,
    onDownloadRouteCorridor: () -> Unit = {},
    onStartTrackBack: () -> Unit,
    onOpenSosDialog: () -> Unit,
    onAddWaypoint: (WaypointCategory, String, String, String?) -> Unit,
    onEnablePowerSaving: () -> Unit,
    onFinish: () -> Unit,
    onBack: () -> Unit,
) {
    var mapExpanded by rememberSaveable { mutableStateOf(true) }
    var refExpanded by rememberSaveable { mutableStateOf(false) }
    var addWaypointVisible by remember { mutableStateOf(false) }
    var keepScreenOn by rememberSaveable { mutableStateOf(false) }
    var touchLocked by rememberSaveable { mutableStateOf(false) }
    var selectedBasemap by rememberSaveable { mutableStateOf(TrackMapBasemap.OPENTOPO_HIKING) }
    var recenterTrigger by remember { mutableIntStateOf(0) }

    val view = LocalView.current
    DisposableEffect(view, keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    val liveStats = remember(uiState.gpsLogLivePoints) {
        GpxParser.buildDetail("", "", uiState.gpsLogLivePoints)
    }

    val currentLatLon = if (uiState.currentLatitude != null && uiState.currentLongitude != null) {
        uiState.currentLatitude to uiState.currentLongitude
    } else null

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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (uiState.isOffline) {
                    Surface(shape = RoundedCornerShape(8.dp), color = appSemanticColors().dangerBg) {
                        Text(
                            "无网",
                            color = appSemanticColors().danger,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = onOpenSosDialog,
                border = BorderStroke(1.dp, appSemanticColors().danger),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text("SOS 求助", color = appSemanticColors().danger, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }

        // Offline + Off-route high-contrast safety alert (FR-19)
        if (uiState.isOffline && uiState.isOffRoute) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = appSemanticColors().sosSurface),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "⚠️ 离线偏航安全警示",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "当前处于无网络区域且已偏离参考轨迹。请立即核对离线地图、原路返回，必要时使用 SOS 短信求助。",
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        if (!uiState.hasLocationPermission) {
            LocationPermissionCard(onRequestLocationPermission = onRequestLocationPermission)
        }

        if (uiState.nearbyWaypointHint.isNotBlank()) {
            val sem = appSemanticColors()
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = sem.safeBg),
            ) {
                Text(
                    "📍 ${uiState.nearbyWaypointHint}",
                    color = sem.safe,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        if (uiState.lowBatteryWarning) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("低电量预警（${uiState.batteryPercent ?: "--"}%）", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
                        Text("建议降低至 5s/次省电采样", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                    OutlinedButton(onClick = onEnablePowerSaving) { Text("省电") }
                }
            }
        }

        // Compact Core Metrics Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        uiState.gpsLogCurrentFile ?: "--",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            "${uiState.gpsLogMode.label} · ${uiState.gpsLogPointCount} 点",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiveStatCell(Modifier.weight(1f), "总距离", formatDistance(liveStats.totalDistanceMeters, uiState.settings.unitSystem))
                    LiveStatCell(
                        Modifier.weight(1f),
                        "用时",
                        if (liveStats.durationSeconds > 0L) formatDuration(liveStats.durationSeconds) else "--",
                    )
                    LiveStatCell(Modifier.weight(1f), "累计爬升", com.gogogo.appgo.ui.common.formatAltitude(liveStats.elevationGainMeters, uiState.settings.unitSystem))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiveStatCell(
                        Modifier.weight(1f),
                        "平均配速",
                        liveStats.averagePaceSecondsPerKm?.let { formatPace(it, uiState.settings.unitSystem) } ?: "--",
                    )
                    val shortAltLabel = when {
                        uiState.altitudeSourceLabel.contains("GPS校准") -> "气压·GPS"
                        uiState.altitudeSourceLabel.contains("气象校准") -> "气压·气象"
                        uiState.altitudeSourceLabel.contains("GPS") -> "GPS"
                        else -> "气压"
                    }
                    LiveStatCell(
                        Modifier.weight(1f),
                        "海拔($shortAltLabel)",
                        if (uiState.hasAltitudeData) com.gogogo.appgo.ui.common.formatAltitude(uiState.currentAltitude, uiState.settings.unitSystem, decimals = 1) else "--",
                    )
                    LiveStatCell(Modifier.weight(1f), "速度", com.gogogo.appgo.ui.common.formatMps(uiState.currentSpeedMps, uiState.settings.unitSystem))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "屏幕常亮（防锁屏）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Switch(checked = keepScreenOn, onCheckedChange = { keepScreenOn = it })
                }
                Text(
                    "坐标: ${uiState.currentLatitude?.let { "%.6f".format(it) } ?: "--"}, ${uiState.currentLongitude?.let { "%.6f".format(it) } ?: "--"}" +
                        (uiState.locationAccuracyMeters?.let { " · ±${"%.0f".format(it)}m" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (uiState.gpsLogStatus.isNotBlank()) {
                    Text(
                        uiState.gpsLogStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.gpsLogStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // DRAWER: Reference Route Status
        if (uiState.referenceRouteFileName != null) {
            ReferenceRouteDrawer(
                uiState = uiState,
                expanded = refExpanded,
                onToggle = { refExpanded = !refExpanded },
                onToggleAlert = onToggleOffRouteAlert,
                onClear = onClearReferenceRoute,
                onDownloadCorridor = onDownloadRouteCorridor,
            )
        }

        // DRAWER: Live Map (default expanded with contours + hiking trails + tactical controls!)
        CollapsibleSectionCard(
            title = "实时等高线地图与划线测距",
            subtitle = if (mapExpanded) "${selectedBasemap.label} · 右侧按钮可缩放/定位/划线" else "点击展开实时等高线地图",
            expanded = mapExpanded,
            onToggle = { mapExpanded = !mapExpanded },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TrackMapBasemap.entries
                    .filter { it != TrackMapBasemap.OFFLINE_CANVAS }
                    .forEach { basemap ->
                        AssistChip(
                            onClick = { selectedBasemap = basemap },
                            label = { Text(basemap.label) },
                            border = if (selectedBasemap == basemap) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                    }
                AssistChip(onClick = { recenterTrigger += 1 }, label = { Text("居中") })
            }
            MapLibreTrackView(
                points = uiState.gpsLogLivePoints,
                basemap = selectedBasemap,
                referencePoints = uiState.referenceRoutePoints,
                waypoints = uiState.gpsLogLiveWaypoints,
                currentLocation = currentLatLon,
                autoFollowCamera = false,
                recenterTrigger = recenterTrigger,
                showControls = true,
                showOfflineContours = true,
                offlineRegionsKey = uiState.offlineRegions.map { it.id },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
            Text(
                "蓝线：当前轨迹 · 橙虚线：参考路线 · 彩点：航点（${uiState.gpsLogLiveWaypoints.size}）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                modifier = Modifier.weight(1f),
                onClick = { addWaypointVisible = true },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Text("标记航点(${uiState.gpsLogLiveWaypoints.size})")
            }
            OutlinedButton(
                modifier = Modifier.weight(1f),
                onClick = onStartTrackBack,
                enabled = uiState.gpsLogLivePoints.size >= 2,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Text(if (uiState.trackBackActive) "更新返航" else "原路返航")
            }
            OutlinedButton(
                modifier = Modifier.weight(0.9f),
                onClick = onOpenSosDialog,
                border = BorderStroke(1.dp, appSemanticColors().danger),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Text("SOS", color = appSemanticColors().danger, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        if (touchLocked) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .combinedClickable(
                        onClick = {},
                        onLongClick = { touchLocked = false },
                    ),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "🔒 防误触已锁定 · 长按此处解锁操作",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        } else {
            Button(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                onClick = onPrimary,
            ) {
                Text(primaryText)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    onClick = { touchLocked = true },
                ) {
                    Text("防误触锁定")
                }
                OutlinedButton(
                    modifier = Modifier
                        .weight(0.9f)
                        .height(46.dp),
                    onClick = onBack,
                ) {
                    Text("返回")
                }
                Button(
                    modifier = Modifier
                        .weight(1.1f)
                        .height(46.dp),
                    onClick = onFinish,
                ) {
                    Text("结束保存")
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }

    if (addWaypointVisible) {
        AddWaypointDialog(
            latitude = uiState.currentLatitude,
            longitude = uiState.currentLongitude,
            altitude = if (uiState.hasAltitudeData) uiState.currentAltitude else null,
            onDismiss = { addWaypointVisible = false },
            onSave = { category, name, note, photoFileName ->
                onAddWaypoint(category, name, note, photoFileName)
                addWaypointVisible = false
            },
        )
    }
}

@Composable
private fun LiveStatCell(modifier: Modifier = Modifier, label: String, value: String) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun AddWaypointDialog(
    latitude: Double?,
    longitude: Double?,
    altitude: Double?,
    onDismiss: () -> Unit,
    onSave: (WaypointCategory, String, String, String?) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var category by remember { mutableStateOf(WaypointCategory.WATER) }
    var name by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var pendingPhotoName by remember { mutableStateOf<String?>(null) }
    var capturedPhotoName by remember { mutableStateOf<String?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        if (success && pendingPhotoName != null) {
            capturedPhotoName = pendingPhotoName
        } else {
            pendingPhotoName?.let { File(File(context.filesDir, "waypoint_photos"), it).delete() }
            pendingPhotoName = null
        }
    }

    val launchCamera: () -> Unit = {
        runCatching {
            val dir = File(context.filesDir, "waypoint_photos").apply { mkdirs() }
            val fileName = "wpt_${System.currentTimeMillis()}.jpg"
            val photoFile = File(dir, fileName)
            pendingPhotoName = fileName
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile,
            )
            takePictureLauncher.launch(uri)
        }.onFailure {
            pendingPhotoName = null
            Toast.makeText(context, "无法打开相机：${it.message ?: "未知错误"}", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            Toast.makeText(context, "未授予相机权限，无法拍摄航点照片", Toast.LENGTH_SHORT).show()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("标记航点（写入 GPX）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "位置: ${latitude?.let { "%.6f".format(it) } ?: "--"}, ${longitude?.let { "%.6f".format(it) } ?: "--"}" +
                        (altitude?.let { " · ${"%.0f".format(it)}m" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WaypointCategory.entries.forEach { cat ->
                        AssistChip(
                            onClick = { category = cat },
                            label = { Text(cat.label) },
                            border = if (category == cat) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("航点名称（默认“${category.label}”）") },
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                    label = { Text("备注说明（可选）") },
                    placeholder = { Text("例如: 泉水清澈可直饮 / 右侧岔路上山") },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                launchCamera()
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                    ) {
                        Text(if (capturedPhotoName != null) "重拍路标照片" else "拍照备注（写入航点）")
                    }
                    if (capturedPhotoName != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = appSemanticColors().safeBg,
                        ) {
                            Text(
                                "✓ 已拍",
                                color = appSemanticColors().safe,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            capturedPhotoName?.let { File(File(context.filesDir, "waypoint_photos"), it).delete() }
                            onDismiss()
                        },
                    ) {
                        Text("取消")
                    }
                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = latitude != null && longitude != null,
                        onClick = { onSave(category, name, note, capturedPhotoName) },
                    ) {
                        Text("保存航点")
                    }
                }
            }
        }
    }
}
