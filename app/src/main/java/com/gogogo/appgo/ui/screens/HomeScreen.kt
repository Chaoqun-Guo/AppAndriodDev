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
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.platform.LocalContext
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
import com.gogogo.appgo.ui.common.localizedLabel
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
    var namingDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var builderExpanded by rememberSaveable { mutableStateOf(false) }
    var setupMapExpanded by rememberSaveable { mutableStateOf(true) }
    var setupBasemap by rememberSaveable { mutableStateOf(TrackMapBasemap.OPENTOPO_HIKING) }
    var setupRecenterTrigger by remember { mutableIntStateOf(0) }
    var setupHeadingUp by rememberSaveable { mutableStateOf(false) }
    var customSamplingExpanded by rememberSaveable { mutableStateOf(false) }
    var refDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var preTripCompassNavVisible by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val settingsPrefs = remember(context) {
        context.applicationContext.getSharedPreferences("appgo_settings", android.content.Context.MODE_PRIVATE)
    }
    var selectedTemplate by rememberSaveable {
        val saved = settingsPrefs.getString("last_gpx_name_template", null)
        val initial = GpxNameTemplate.entries.firstOrNull { it.name == saved } ?: GpxNameTemplate.DATE_TIME
        mutableStateOf(initial)
    }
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
                                    "气压(手动校准)" -> stringResource(R.string.alt_src_baro_manual)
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
                                } else stringResource(R.string.rec_prehike_gps_wait),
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
                        shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.MD),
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
                                    stringResource(R.string.rec_resume_title, uiState.gpsLogCurrentFile ?: ""),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                )
                                Text(
                                    stringResource(R.string.rec_resume_points, uiState.gpsLogPointCount) +
                                        if (uiState.gpsLogAutoRunning) stringResource(R.string.rec_resume_bg_tag) else "",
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
                                Text(stringResource(R.string.rec_resume_btn))
                            }
                        }
                    }
                }

                // UNIFIED FILE NAMING + PRESETS + TIMESTAMP CARD (collapsed by default)
                CollapsibleSectionCard(
                    title = stringResource(R.string.rec_naming_title),
                    subtitle = stringResource(R.string.rec_saves_as, previewName),
                    expanded = namingDrawerExpanded,
                    onToggle = { namingDrawerExpanded = !namingDrawerExpanded },
                ) {
                        OutlinedTextField(
                            value = uiState.gpsLogFileName,
                            onValueChange = onFileNameChange,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            label = { Text(stringResource(R.string.record_gpx_name_label)) },
                            placeholder = { Text(previewName.removeSuffix(".gpx")) },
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
                                        settingsPrefs.edit().putString("last_gpx_name_template", tpl.name).apply()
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
                            Text(stringResource(R.string.rec_saved_presets_lbl), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                    Text(stringResource(R.string.rec_selected_tokens_lbl), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                    Text(stringResource(R.string.rec_add_tokens_lbl), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                            label = { Text(stringResource(R.string.rec_add_custom_word)) },
                                            border = AssistChipDefaults.assistChipBorder(enabled = true),
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            modifier = Modifier.weight(1f),
                                            enabled = customTokens.isNotEmpty(),
                                            onClick = { applyTokens(customTokens) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        ) { Text(stringResource(R.string.rec_apply_tokens)) }
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            enabled = customTokens.isNotEmpty(),
                                            onClick = {
                                                savePresetNameInput = ""
                                                savePresetDialogVisible = true
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        ) { Text(stringResource(R.string.rec_save_preset)) }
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
                                                    label = { Text(stringResource(R.string.rec_delete_preset_chip, preset.name)) },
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
                                ) { Text(stringResource(R.string.rec_refresh_time)) }
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    onClick = onCreateFile,
                                ) { Text(stringResource(R.string.rec_precreate_file)) }
                            }
                        }
                }

                // OUTDOOR SAMPLING SCENE PRESETS CARD
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.LG),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    elevation = CardDefaults.cardElevation(defaultElevation = com.gogogo.appgo.ui.theme.AppDimensions.TonalCard),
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
                            modifier = Modifier.fillMaxWidth(),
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
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            customSamplingExpanded = false
                                            if (sec == 1) {
                                                onPeriodSecondsChange(5)
                                                onFrequencyChange(5)
                                            } else {
                                                onPeriodSecondsChange(sec)
                                                onFrequencyChange(1)
                                            }
                                        },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainer,
                                    border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { customSamplingExpanded = !customSamplingExpanded },
                                shape = RoundedCornerShape(10.dp),
                                color = if (customSamplingExpanded) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer,
                                border = if (customSamplingExpanded) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = stringResource(R.string.rec_sample_custom),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (customSamplingExpanded) FontWeight.Bold else FontWeight.Medium,
                                        color = if (customSamplingExpanded) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                }
                            }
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
                                    label = { Text(stringResource(R.string.rec_period_sec_min5)) },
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
                                    label = { Text(stringResource(R.string.rec_freq_per_period)) },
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
                            val now = LocalDateTime.now()
                            onDateTimeChange(now)
                            onFileNameChange(
                                GpxNamePreset.build(
                                    template = selectedTemplate,
                                    dateTime = now,
                                    addressText = uiState.currentAddressText,
                                    activityTag = selectedActivity,
                                    fallbackLat = uiState.currentLatitude,
                                    fallbackLon = uiState.currentLongitude,
                                )
                            )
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
                            val now = LocalDateTime.now()
                            onDateTimeChange(now)
                            onFileNameChange(
                                GpxNamePreset.build(
                                    template = selectedTemplate,
                                    dateTime = now,
                                    addressText = uiState.currentAddressText,
                                    activityTag = selectedActivity,
                                    fallbackLat = uiState.currentLatitude,
                                    fallbackLon = uiState.currentLongitude,
                                )
                            )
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
                        onOpenCompassNav = { preTripCompassNavVisible = true },
                    )
                    if (preTripCompassNavVisible) {
                        com.gogogo.appgo.ui.screens.record.NavCompassFullScreenDialog(
                            uiState = uiState,
                            onClearReferenceRoute = onClearReferenceRoute,
                            onDismiss = { preTripCompassNavVisible = false },
                        )
                    }
                }

                // Pre-trip interactive contour map & route-drawing/measure drawer
                CollapsibleSectionCard(
                    title = androidx.compose.ui.res.stringResource(com.gogogo.appgo.R.string.record_map_drawer_title),
                    subtitle = stringResource(R.string.rec_map_subtitle, setupBasemap.localizedLabel()),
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
                                    label = { Text(basemap.localizedLabel()) },
                                    border = if (setupBasemap == basemap) {
                                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    } else AssistChipDefaults.assistChipBorder(enabled = true),
                                )
                            }
                        AssistChip(
                            onClick = { setupHeadingUp = !setupHeadingUp },
                            label = {
                                Text(
                                    stringResource(
                                        if (setupHeadingUp) R.string.rec_map_heading_up else R.string.rec_map_north_up
                                    )
                                )
                            },
                            border = if (setupHeadingUp) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                        if (uiState.referenceRouteFileName != null) {
                            AssistChip(
                                onClick = { preTripCompassNavVisible = true },
                                label = { Text(stringResource(R.string.nav_compass_open_chip)) },
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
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
                        rejoinPoint = uiState.navSnapshot?.rejoinPoint,
                        headingDegrees = uiState.azimuthDegree,
                        headingUpEnabled = setupHeadingUp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(270.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }

                // Compact pre-hike readiness summary strip (with live BatteryManager fallback when idle)
                val ctx = androidx.compose.ui.platform.LocalContext.current
                val effectiveBattery = remember(uiState.batteryPercent) {
                    uiState.batteryPercent ?: runCatching {
                        val bm = ctx.getSystemService(android.content.Context.BATTERY_SERVICE) as? android.os.BatteryManager
                        bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
                    }.getOrNull()
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.MD))
                        .clickable { onOpenOfflineMaps() },
                    shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.MD),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    val sem = appSemanticColors()
                    val hasMaps = uiState.offlineRegions.isNotEmpty()
                    val gpsLabel = if (uiState.hasLocationFix && uiState.locationAccuracyMeters != null) {
                        stringResource(R.string.rec_prehike_gps_ok, uiState.locationAccuracyMeters.toInt())
                    } else stringResource(R.string.rec_prehike_gps_wait)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (hasMaps) stringResource(R.string.rec_prehike_maps_ok, uiState.offlineRegions.size)
                            else stringResource(R.string.rec_prehike_maps_none),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = if (hasMaps) sem.safe else sem.warn,
                        )
                        effectiveBattery?.let { pct ->
                            Text(
                                text = stringResource(R.string.rec_prehike_battery, pct),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (pct <= 20) sem.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        GpsRecordStep.MANUAL_RUNNING -> {
            RecordRunningLayout(
                modifier = modifier,
                title = stringResource(R.string.rec_manual_running_title),
                uiState = uiState,
                primaryText = stringResource(R.string.rec_manual_primary_btn),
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
                Text(stringResource(R.string.rec_auto_setup_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (!uiState.hasLocationPermission) {
                    LocationPermissionCard(onRequestLocationPermission = onRequestLocationPermission)
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.LG),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = com.gogogo.appgo.ui.theme.AppDimensions.TonalCard),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            stringResource(
                                R.string.rec_auto_target_file,
                                uiState.gpsLogCurrentFile ?: stringResource(R.string.rec_auto_target_pending),
                            ),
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
                                label = { Text(stringResource(R.string.rec_period_sec)) },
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
                                label = { Text(stringResource(R.string.rec_freq_per_period)) },
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                stringResource(R.string.rec_auto_interval_hint, "%.1f".format(effectiveInterval / 1000.0)),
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
                            Text(stringResource(R.string.rec_auto_start_bg))
                        }
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onStepChange(GpsRecordStep.SELECT_MODE) },
                        ) {
                            Text(stringResource(R.string.rec_btn_back))
                        }
                    }
                }
            }
        }

        GpsRecordStep.AUTO_RUNNING -> {
            RecordRunningLayout(
                modifier = modifier,
                title = stringResource(if (uiState.gpsLogAutoRunning) R.string.rec_auto_running_title else R.string.rec_auto_paused_title),
                uiState = uiState,
                primaryText = stringResource(if (uiState.gpsLogAutoRunning) R.string.rec_auto_stop else R.string.rec_auto_resume),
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
            title = { Text(stringResource(R.string.rec_custom_lit_title)) },
            text = {
                OutlinedTextField(
                    value = customLiteralInput,
                    onValueChange = { customLiteralInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.rec_custom_lit_hint)) },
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
                ) { Text(stringResource(R.string.rec_custom_lit_add)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { customLiteralDialogVisible = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (savePresetDialogVisible) {
        AlertDialog(
            onDismissRequest = { savePresetDialogVisible = false },
            title = { Text(stringResource(R.string.rec_save_preset_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(R.string.rec_save_preset_combo, customTokens.joinToString(" + ") { it.displayLabel() }),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = savePresetNameInput,
                        onValueChange = { savePresetNameInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.rec_save_preset_hint)) },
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
                ) { Text(stringResource(R.string.rec_save_preset_btn)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { savePresetDialogVisible = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

