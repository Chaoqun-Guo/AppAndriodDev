package com.gogogo.appgo.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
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
import com.gogogo.appgo.ui.common.MapOverlayPalette
import com.gogogo.appgo.ui.common.MapToolsCollapsiblePanel
import com.gogogo.appgo.ui.common.TrackMapBasemap
import com.gogogo.appgo.ui.screens.record.NavCompassFullScreenDialog
import com.gogogo.appgo.ui.screens.record.RecordFullScreenHud
import com.gogogo.appgo.ui.theme.appSemanticColors
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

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
    val context = LocalContext.current
    val settingsPrefs = remember(context) {
        context.applicationContext.getSharedPreferences("appgo_settings", android.content.Context.MODE_PRIVATE)
    }
    var timeDrawerExpanded by remember { mutableStateOf(com.gogogo.appgo.data.MapOverlayPrefsStore.getRecordTimeExpanded(context)) }
    var namingDrawerExpanded by remember { mutableStateOf(com.gogogo.appgo.data.MapOverlayPrefsStore.getRecordNamingExpanded(context)) }
    var builderExpanded by remember { mutableStateOf(com.gogogo.appgo.data.MapOverlayPrefsStore.getRecordBuilderExpanded(context)) }
    var sheetExpanded by remember { mutableStateOf(com.gogogo.appgo.data.MapOverlayPrefsStore.getRecordSheetExpanded(context)) }
    var mapToolsExpanded by remember { mutableStateOf(com.gogogo.appgo.data.MapOverlayPrefsStore.getRecordMapToolsExpanded(context)) }
    var setupBasemap by remember { mutableStateOf(com.gogogo.appgo.data.MapOverlayPrefsStore.getRecordBasemap(context)) }
    var setupRecenterTrigger by remember { mutableIntStateOf(0) }
    var setupHeadingUp by remember { mutableStateOf(com.gogogo.appgo.data.MapOverlayPrefsStore.getRecordHeadingUp(context)) }
    var customSamplingExpanded by remember { mutableStateOf(com.gogogo.appgo.data.MapOverlayPrefsStore.getRecordCustomSamplingExpanded(context)) }
    var refDrawerExpanded by remember { mutableStateOf(com.gogogo.appgo.data.MapOverlayPrefsStore.getRecordRefDrawerExpanded(context)) }
    var preTripCompassNavVisible by remember { mutableStateOf(false) }

    var selectedTemplate by rememberSaveable {
        val saved = settingsPrefs.getString("last_gpx_name_template", null)
        val initial = GpxNameTemplate.entries.firstOrNull { it.name == saved } ?: GpxNameTemplate.DATE_TIME
        mutableStateOf(initial)
    }
    var selectedActivity by remember { mutableStateOf(com.gogogo.appgo.data.MapOverlayPrefsStore.getRecordActivity(context)) }
    var customTokens by remember { mutableStateOf(com.gogogo.appgo.data.MapOverlayPrefsStore.getRecordCustomTokens(context)) }
    var customLiteralDialogVisible by remember { mutableStateOf(false) }
    var customLiteralInput by remember { mutableStateOf("") }
    var savePresetDialogVisible by remember { mutableStateOf(false) }
    var savePresetNameInput by remember { mutableStateOf("") }

    // Persist every drawer, map option & naming preset selection across tab switches & restarts
    LaunchedEffect(
        timeDrawerExpanded, namingDrawerExpanded, builderExpanded, sheetExpanded,
        mapToolsExpanded, setupBasemap, setupHeadingUp, customSamplingExpanded,
        refDrawerExpanded, selectedActivity, customTokens,
    ) {
        com.gogogo.appgo.data.MapOverlayPrefsStore.setRecordTimeExpanded(context, timeDrawerExpanded)
        com.gogogo.appgo.data.MapOverlayPrefsStore.setRecordNamingExpanded(context, namingDrawerExpanded)
        com.gogogo.appgo.data.MapOverlayPrefsStore.setRecordBuilderExpanded(context, builderExpanded)
        com.gogogo.appgo.data.MapOverlayPrefsStore.setRecordSheetExpanded(context, sheetExpanded)
        com.gogogo.appgo.data.MapOverlayPrefsStore.setRecordMapToolsExpanded(context, mapToolsExpanded)
        com.gogogo.appgo.data.MapOverlayPrefsStore.setRecordBasemap(context, setupBasemap)
        com.gogogo.appgo.data.MapOverlayPrefsStore.setRecordHeadingUp(context, setupHeadingUp)
        com.gogogo.appgo.data.MapOverlayPrefsStore.setRecordCustomSamplingExpanded(context, customSamplingExpanded)
        com.gogogo.appgo.data.MapOverlayPrefsStore.setRecordRefDrawerExpanded(context, refDrawerExpanded)
        com.gogogo.appgo.data.MapOverlayPrefsStore.setRecordActivity(context, selectedActivity)
        com.gogogo.appgo.data.MapOverlayPrefsStore.setRecordCustomTokens(context, customTokens)
    }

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

    fun ensureFileNameReady() {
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
    }

    val curLatLon = if (uiState.currentLatitude != null && uiState.currentLongitude != null) {
        uiState.currentLatitude to uiState.currentLongitude
    } else null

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

    val altSrcLocalized = when (uiState.altitudeSourceLabel) {
        "气压(手动校准)" -> stringResource(R.string.alt_src_baro_manual)
        "气压(气象校准)" -> stringResource(R.string.alt_src_baro_weather)
        "气压(GPS校准)" -> stringResource(R.string.alt_src_baro_gps)
        "气压计(未校准)" -> stringResource(R.string.alt_src_baro_raw)
        else -> uiState.altitudeSourceLabel
    }

    val density = LocalDensity.current
    var bottomSheetHeightDp by remember { mutableIntStateOf(124) }
    val offlineCenter = remember(uiState.offlineRegions) {
        uiState.offlineRegions.firstOrNull()?.let { reg ->
            ((reg.south + reg.north) / 2.0) to ((reg.west + reg.east) / 2.0)
        }
    }

    // Full-bleed map-first canvas shared as the backdrop for both standby & minimized recording states
    Box(modifier = modifier.fillMaxSize()) {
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
            maneuvers = uiState.navManeuvers,
            topOverlayInsetDp = 52,
            bottomOverlayInsetDp = if (sheetExpanded) 280 else 72,
            measureOverlayBottomDp = bottomSheetHeightDp + 16,
            fallbackCenter = offlineCenter,
            fitTopPaddingDp = 64,
            fitBottomPaddingDp = if (sheetExpanded) 350 else 132,
            onOpenCompass = { preTripCompassNavVisible = true },
            modifier = Modifier.fillMaxSize(),
        )

        // Top floating status bar + collapsible map options toggle (matching NavigationScreen)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.93f),
                shadowElevation = 4.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.nav_record),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (uiState.hasAltitudeData) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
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
                                fontWeight = FontWeight.SemiBold,
                                color = if (uiState.hasLocationFix) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }

            // Collapsible map tools toggle aligned with top-left compass badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { mapToolsExpanded = !mapToolsExpanded },
                    shape = RoundedCornerShape(999.dp),
                    color = if (mapToolsExpanded) MaterialTheme.colorScheme.primary else MapOverlayPalette.ContainerDark,
                    border = BorderStroke(
                        width = if (mapToolsExpanded) 1.25.dp else 1.dp,
                        color = if (mapToolsExpanded) MapOverlayPalette.RimActive else MapOverlayPalette.RimSubtle,
                    ),
                    shadowElevation = 4.dp,
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(
                            text = if (mapToolsExpanded) "${stringResource(R.string.nav_map_options_close)} ▴"
                            else "${stringResource(R.string.nav_map_options)} ▾",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MapOverlayPalette.ForegroundLight,
                            maxLines = 1,
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = mapToolsExpanded,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                MapToolsCollapsiblePanel(
                    headingUpEnabled = setupHeadingUp,
                    selectedBasemap = setupBasemap,
                    onToggleHeadingUp = { setupHeadingUp = !setupHeadingUp },
                    onRecenter = {
                        setupRecenterTrigger += 1
                        mapToolsExpanded = false
                    },
                    onSelectBasemap = { bm ->
                        setupBasemap = bm
                        mapToolsExpanded = false
                    },
                )
            }

            if (!uiState.hasLocationPermission) {
                LocationPermissionCard(onRequestLocationPermission = onRequestLocationPermission)
            }
        }

        // Bottom rounded sheet (collapsed 1-tap start bar by default; expands for sampling, naming & presets)
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .onSizeChanged { size ->
                    bottomSheetHeightDp = with(density) { size.height.toDp().value.toInt() }
                },
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f),
            shadowElevation = 10.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Drag / toggle handle pill
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            sheetExpanded = !sheetExpanded
                            if (sheetExpanded) mapToolsExpanded = false
                        }
                        .padding(vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                }

                // Resume banner when a recording file is already active (1 tap back into full-screen HUD)
                if (uiState.gpsLogCurrentFile != null && uiState.gpsRecordStep == GpsRecordStep.SELECT_MODE) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onStepChange(
                                    if (uiState.gpsLogMode == GpsLogMode.MANUAL) GpsRecordStep.MANUAL_RUNNING
                                    else GpsRecordStep.AUTO_RUNNING
                                )
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    stringResource(R.string.rec_resume_title, uiState.gpsLogCurrentFile ?: ""),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    stringResource(R.string.rec_resume_points, uiState.gpsLogPointCount) +
                                        if (uiState.gpsLogAutoRunning) stringResource(R.string.rec_resume_bg_tag) else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                )
                            }
                            Text(
                                stringResource(R.string.rec_resume_btn),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // Summary bar tapping to expand/collapse recording setup details
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            sheetExpanded = !sheetExpanded
                            if (sheetExpanded) mapToolsExpanded = false
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "$previewName · ${"%.0f".format(effectiveInterval / 1000.0)}s",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = if (sheetExpanded) "${stringResource(R.string.nav_sheet_collapse)} ▾"
                        else "${stringResource(R.string.rec_sheet_settings)} ▴",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }

                // Expanded settings drawer (offline hint, sampling presets, naming & presets, ref route)
                AnimatedVisibility(visible = sheetExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Offline readiness & battery strip
                        val sem = appSemanticColors()
                        val effectiveBattery = remember(uiState.batteryPercent) {
                            uiState.batteryPercent ?: runCatching {
                                val bm = context.getSystemService(android.content.Context.BATTERY_SERVICE) as? android.os.BatteryManager
                                bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
                            }.getOrNull()
                        }
                        val hasMaps = uiState.offlineRegions.isNotEmpty()
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenOfflineMaps() },
                            shape = RoundedCornerShape(12.dp),
                            color = if (hasMaps) MaterialTheme.colorScheme.surfaceContainer else sem.warnBg,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (hasMaps) stringResource(R.string.rec_prehike_maps_ok, uiState.offlineRegions.size)
                                    else stringResource(R.string.rec_prehike_maps_none),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (hasMaps) sem.safe else sem.warn,
                                )
                                effectiveBattery?.let { pct ->
                                    Text(
                                        text = stringResource(R.string.rec_prehike_battery, pct),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (pct <= 20) sem.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        // Outdoor sampling strategy
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(stringResource(R.string.record_sampling_title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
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
                                    stringResource(R.string.rec_sample_fine) to 1,
                                    stringResource(R.string.rec_sample_std) to 5,
                                    stringResource(R.string.rec_sample_eco) to 15,
                                )
                                presets.forEach { (label, sec) ->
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
                                                style = MaterialTheme.typography.labelSmall,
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
                                            style = MaterialTheme.typography.labelSmall,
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

                        // Collapsible GPX track naming + presets card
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
                            Text(
                                stringResource(R.string.rec_templates_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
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
                            if (uiState.savedGpxPresets.isNotEmpty()) {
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
                        }
                    }
                }

                // Always-visible uniform 48dp start buttons (auto-enter full-screen HUD on tap)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        modifier = Modifier
                            .weight(1.75f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        onClick = {
                            ensureFileNameReady()
                            onStartAutoRecord()
                        },
                    ) {
                        Text(
                            stringResource(R.string.rec_sheet_start_auto),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        onClick = {
                            ensureFileNameReady()
                            onEnterMode(GpsLogMode.MANUAL)
                        },
                    ) {
                        Text(
                            stringResource(R.string.rec_sheet_manual_btn),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }
                }

                if (uiState.gpsLogStatus.isNotBlank()) {
                    Text(
                        uiState.gpsLogStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (uiState.gpsLogStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    // Automatically enter edge-to-edge full-screen HUD once recording starts
    when (uiState.gpsRecordStep) {
        GpsRecordStep.AUTO_RUNNING -> {
            RecordFullScreenHud(
                uiState = uiState,
                title = stringResource(if (uiState.gpsLogAutoRunning) R.string.rec_auto_running_title else R.string.rec_auto_paused_title),
                primaryText = stringResource(if (uiState.gpsLogAutoRunning) R.string.rec_hud_pause_short else R.string.rec_hud_resume_short),
                initialBasemap = setupBasemap,
                initialHeadingUp = setupHeadingUp,
                onBasemapChange = { setupBasemap = it },
                onHeadingUpChange = { setupHeadingUp = it },
                onPrimary = onToggleAutoRecord,
                onAddWaypoint = onAddWaypoint,
                onStartTrackBack = onStartTrackBack,
                onOpenSosDialog = onOpenSosDialog,
                onEnablePowerSaving = onEnablePowerSaving,
                onClearReferenceRoute = onClearReferenceRoute,
                onFinish = onFinishRecording,
                onMinimize = { onStepChange(GpsRecordStep.SELECT_MODE) },
            )
        }
        GpsRecordStep.MANUAL_RUNNING -> {
            RecordFullScreenHud(
                uiState = uiState,
                title = stringResource(R.string.rec_manual_running_title),
                primaryText = stringResource(R.string.rec_hud_mark_short),
                initialBasemap = setupBasemap,
                initialHeadingUp = setupHeadingUp,
                onBasemapChange = { setupBasemap = it },
                onHeadingUpChange = { setupHeadingUp = it },
                onPrimary = onManualRecord,
                onAddWaypoint = onAddWaypoint,
                onStartTrackBack = onStartTrackBack,
                onOpenSosDialog = onOpenSosDialog,
                onEnablePowerSaving = onEnablePowerSaving,
                onClearReferenceRoute = onClearReferenceRoute,
                onFinish = onFinishRecording,
                onMinimize = { onStepChange(GpsRecordStep.SELECT_MODE) },
            )
        }
        GpsRecordStep.AUTO_SETUP -> {
            AlertDialog(
                onDismissRequest = { onStepChange(GpsRecordStep.SELECT_MODE) },
                title = { Text(stringResource(R.string.rec_auto_setup_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        Text(
                            stringResource(R.string.rec_auto_interval_hint, "%.1f".format(effectiveInterval / 1000.0)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = onStartAutoRecord) {
                        Text(stringResource(R.string.rec_auto_start_bg))
                    }
                },
                dismissButton = {
                    OutlinedButton(onClick = { onStepChange(GpsRecordStep.SELECT_MODE) }) {
                        Text(stringResource(R.string.rec_btn_back))
                    }
                },
            )
        }
        GpsRecordStep.SELECT_MODE -> Unit
    }

    if (preTripCompassNavVisible) {
        NavCompassFullScreenDialog(
            uiState = uiState,
            onClearReferenceRoute = onClearReferenceRoute,
            onDismiss = { preTripCompassNavVisible = false },
        )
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
