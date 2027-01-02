package com.gogogo.appgo.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.gogogo.appgo.ui.common.ChartCornerShape
import com.gogogo.appgo.ui.common.chartFrameBorder
import com.gogogo.appgo.ui.common.drawChartAnnotationBadge
import com.gogogo.appgo.ui.common.drawChartGrid
import com.gogogo.appgo.ui.common.rememberAppChartColors
import com.gogogo.appgo.ui.screens.panel.BarometerTrendSectionCard
import com.gogogo.appgo.ui.screens.panel.CompassDial
import com.gogogo.appgo.ui.screens.panel.LevelIndicator
import com.gogogo.appgo.ui.theme.appSemanticColors
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.navigation.CoordFormatter
import com.gogogo.appgo.domain.safety.BaroSample
import com.gogogo.appgo.domain.safety.BaroTrendLevel
import com.gogogo.appgo.model.SensorWorkStatus
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import com.gogogo.appgo.ui.common.MapLibreTrackView
import com.gogogo.appgo.ui.common.SensorStatusDot
import com.gogogo.appgo.ui.common.TrackMapBasemap
import com.gogogo.appgo.ui.common.localizedLabel
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun DataPanelScreen(
    modifier: Modifier = Modifier,
    uiState: AppUiState,
    onRequestLocationPermission: () -> Unit,
    onOpenSosDialog: () -> Unit,
    onAutoCalibrationEnabledChange: (Boolean) -> Unit,
    onToggleCalibrationMode: (Boolean) -> Unit,
    onCalibrateSetNorth: () -> Unit,
    onResetCalibration: () -> Unit,
    onUseTrueNorthChange: (Boolean) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    var calibrationExpanded by rememberSaveable { mutableStateOf(false) }
    var locationDetailsExpanded by rememberSaveable { mutableStateOf(false) }
    var mapDialogVisible by rememberSaveable { mutableStateOf(false) }
    var mapBasemap by rememberSaveable { mutableStateOf(TrackMapBasemap.OPENTOPO_HIKING) }
    var copiedNotice by remember { mutableStateOf("") }

    // Outdoor compass bearing lock & clinometer tare
    var lockedBearingDeg by rememberSaveable { mutableStateOf<Float?>(null) }
    var pitchTareDeg by rememberSaveable { mutableFloatStateOf(0f) }
    var rollTareDeg by rememberSaveable { mutableFloatStateOf(0f) }

    val adjPitch = uiState.pitchDegree - pitchTareDeg
    val adjRoll = uiState.rollDegree - rollTareDeg
    val slopeDeg = CoordFormatter.combinedSlopeDeg(adjPitch, adjRoll)
    val slopePct = CoordFormatter.slopePercent(slopeDeg)
    val slopeLabel = stringResource(
        when {
            slopeDeg < 5f -> R.string.slope_flat
            slopeDeg < 15f -> R.string.slope_gentle
            slopeDeg < 28f -> R.string.slope_moderate
            slopeDeg < 35f -> R.string.slope_steep
            else -> R.string.slope_extreme
        },
    )
    val localizedAltSource = when (uiState.altitudeSourceLabel) {
        "气压(手动校准)" -> stringResource(R.string.alt_src_baro_manual)
        "气压(气象校准)" -> stringResource(R.string.alt_src_baro_weather)
        "气压(GPS校准)" -> stringResource(R.string.alt_src_baro_gps)
        "气压计(未校准)" -> stringResource(R.string.alt_src_baro_raw)
        else -> uiState.altitudeSourceLabel
    }
    val slopeSem = appSemanticColors()
    val slopeColor = when {
        slopeDeg < 5f -> slopeSem.safe
        slopeDeg < 15f -> slopeSem.cool
        slopeDeg < 35f -> slopeSem.warn
        else -> slopeSem.danger
    }

    val currentLatLon = if (uiState.currentLatitude != null && uiState.currentLongitude != null) {
        uiState.currentLatitude to uiState.currentLongitude
    } else null

    val dmsText = if (currentLatLon != null) {
        CoordFormatter.formatDms(currentLatLon.first, currentLatLon.second)
    } else "--"
    val utmText = if (currentLatLon != null) {
        CoordFormatter.formatUtm(currentLatLon.first, currentLatLon.second)
    } else "--"

    fun copyText(label: String, content: String) {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cb?.setPrimaryClip(ClipData.newPlainText(label, content))
        val msg = resources.getString(R.string.panel_copied, label)
        copiedNotice = msg
        onShowMessage(msg)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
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
                Text(
                    stringResource(R.string.nav_panel),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (uiState.currentHeartRate != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = appSemanticColors().dangerBg,
                    ) {
                        Text(
                            "♥ ${uiState.currentHeartRate} bpm",
                            color = appSemanticColors().danger,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                if (uiState.isOffline) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = appSemanticColors().dangerBg,
                    ) {
                        Text(
                            stringResource(R.string.status_offline),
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
                modifier = Modifier.height(com.gogogo.appgo.ui.theme.AppDimensions.CompactButtonHeight),
                shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.Pill),
                border = BorderStroke(1.dp, appSemanticColors().danger),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            ) {
                Text(
                    stringResource(R.string.sos_button),
                    color = appSemanticColors().danger,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (!uiState.hasLocationPermission) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.MD),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.rec_perm_title), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
                        Text(
                            stringResource(R.string.panel_perm_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    Button(onClick = onRequestLocationPermission) { Text(stringResource(R.string.rec_perm_grant)) }
                }
            }
        }

        // HERO CARD: 海拔高度 + 经纬度 + 地址（左侧） + 等比例缩略地图（右侧，上下对称 12dp 边距）
        val heroChartColors = rememberAppChartColors()
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = com.gogogo.appgo.ui.theme.AppDimensions.TonalCard),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val isImp = uiState.settings.unitSystem == com.gogogo.appgo.model.UnitSystem.IMPERIAL
                            val heroAltValue = if (uiState.hasAltitudeData) {
                                if (isImp) "${(uiState.currentAltitude * 3.28084).roundToInt()}"
                                else "${uiState.currentAltitude.roundToInt()}"
                            } else "--"
                            Text(
                                text = heroAltValue,
                                style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = if (isImp) "ft" else "m",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            SensorStatusDot(localizedAltSource, uiState.altitudeWorkStatus)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = stringResource(R.string.panel_lat_label, uiState.currentLatitude?.let { "%.6f".format(it) } ?: "--"),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(R.string.panel_lon_label, uiState.currentLongitude?.let { "%.6f".format(it) } ?: "--"),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Medium,
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (uiState.hasLocationFix) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        ) {
                            Text(
                                text = when {
                                    !uiState.hasLocationPermission -> stringResource(R.string.panel_gps_no_perm)
                                    uiState.hasLocationFix -> stringResource(R.string.panel_gps_ok) +
                                        (uiState.locationAccuracyMeters?.let { " · ±${"%.0f".format(it)}m" } ?: "")
                                    else -> stringResource(R.string.panel_gps_searching)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.hasLocationFix) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        if (uiState.currentAddressText.isNotBlank()) {
                            Text(
                                text = "📍 ${uiState.currentAddressText}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .size(126.dp)
                            .clickable { mapDialogVisible = true },
                        shape = RoundedCornerShape(12.dp),
                        color = heroChartColors.surface,
                        border = chartFrameBorder(heroChartColors),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (currentLatLon != null) {
                                MapLibreTrackView(
                                    points = uiState.gpsLogLivePoints,
                                    basemap = mapBasemap,
                                    currentLocation = currentLatLon,
                                    autoFollowCamera = true,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        stringResource(R.string.panel_map_waiting),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp),
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f),
                                border = BorderStroke(0.5.dp, heroChartColors.border),
                            ) {
                                Text(
                                    stringResource(R.string.panel_map_expand),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }

                val baroTrend = uiState.barometricTrend
                if (baroTrend.level == BaroTrendLevel.STORM_ALERT || baroTrend.level == BaroTrendLevel.FALLING_WARN) {
                    val sem = appSemanticColors()
                    val isStorm = baroTrend.level == BaroTrendLevel.STORM_ALERT
                    val bannerLabel = stringResource(if (isStorm) R.string.baro_lvl_storm else R.string.baro_lvl_falling)
                    val bannerAdv = stringResource(
                        if (isStorm) R.string.baro_adv_storm else R.string.baro_adv_falling,
                        baroTrend.windowMinutes,
                        "%.1f".format(abs(baroTrend.deltaHpa ?: 0f)),
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isStorm) sem.dangerBg else sem.warnBg,
                    ) {
                        Text(
                            text = "${if (isStorm) "⚠ " else "↘ "}$bannerLabel：$bannerAdv",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isStorm) sem.danger else sem.warn,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Merged compact telemetry summary strip + expandable coordinate grid inside Hero Card
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { locationDetailsExpanded = !locationDetailsExpanded }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val displayPressureHpa = uiState.currentPressureHpa ?: uiState.weather.pressureHpa
                    val pressureLabel = displayPressureHpa?.let { "${"%.1f".format(it)} hPa" } ?: "--"
                    val isImpHero = uiState.settings.unitSystem == com.gogogo.appgo.model.UnitSystem.IMPERIAL
                    val speedPressureText = if (isImpHero) {
                        "Speed ${"%.1f".format(uiState.currentSpeedMps * 2.23694)} mph · $pressureLabel"
                    } else {
                        stringResource(
                            R.string.panel_speed_pressure,
                            "%.1f".format(uiState.currentSpeedMps * 3.6),
                            pressureLabel,
                        )
                    }
                    Text(
                        text = speedPressureText,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(if (locationDetailsExpanded) R.string.panel_grid_hide else R.string.panel_grid_show),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                AnimatedVisibility(
                    visible = locationDetailsExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LocationRowCell(
                            label = stringResource(R.string.panel_coord_dd),
                            value = currentLatLon?.let { "${"%.6f".format(it.first)}, ${"%.6f".format(it.second)}" } ?: "--",
                        )
                        LocationRowCell(label = stringResource(R.string.panel_coord_dms), value = dmsText)
                        LocationRowCell(label = stringResource(R.string.panel_coord_utm), value = utmText)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val isImpSpeed = uiState.settings.unitSystem == com.gogogo.appgo.model.UnitSystem.IMPERIAL
                            CompactInfoBox(
                                modifier = Modifier.weight(1f),
                                label = stringResource(R.string.panel_ground_speed),
                                value = if (isImpSpeed) "${"%.1f".format(uiState.currentSpeedMps * 2.23694)} mph"
                                else "${"%.1f".format(uiState.currentSpeedMps * 3.6)} km/h",
                                sub = com.gogogo.appgo.ui.common.formatMps(uiState.currentSpeedMps, uiState.settings.unitSystem),
                            )
                            CompactInfoBox(
                                modifier = Modifier.weight(1f),
                                label = stringResource(R.string.panel_accuracy_lbl),
                                value = uiState.locationAccuracyMeters?.let { "±${"%.0f".format(it)} m" } ?: "--",
                                sub = if (uiState.hasLocationFix) "WGS-84" else stringResource(R.string.panel_accuracy_wait),
                            )
                            CompactInfoBox(
                                modifier = Modifier.weight(1f),
                                label = stringResource(R.string.panel_baro_ref),
                                value = (uiState.currentPressureHpa ?: uiState.weather.pressureHpa)?.let { "${"%.1f".format(it)} hPa" } ?: "--",
                                sub = localizedAltSource,
                            )
                        }
                        if (currentLatLon != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val compact = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    contentPadding = compact,
                                    onClick = {
                                        copyText(resources.getString(R.string.panel_copy_dd), "${"%.6f".format(currentLatLon.first)}, ${"%.6f".format(currentLatLon.second)}")
                                    },
                                ) { Text("DD", style = MaterialTheme.typography.labelMedium) }
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    contentPadding = compact,
                                    onClick = { copyText(resources.getString(R.string.panel_copy_dms), dmsText) },
                                ) { Text("DMS", style = MaterialTheme.typography.labelMedium) }
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    contentPadding = compact,
                                    onClick = { copyText(resources.getString(R.string.panel_copy_utm), utmText) },
                                ) { Text("UTM", style = MaterialTheme.typography.labelMedium) }
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    contentPadding = compact,
                                    onClick = {
                                        val osm = "https://www.openstreetmap.org/?mlat=${"%.6f".format(currentLatLon.first)}&mlon=${"%.6f".format(currentLatLon.second)}#map=15/${"%.5f".format(currentLatLon.first)}/${"%.5f".format(currentLatLon.second)}"
                                        val altText = com.gogogo.appgo.ui.common.formatAltitude(uiState.currentAltitude, uiState.settings.unitSystem)
                                        copyText(
                                            resources.getString(R.string.panel_copy_sos_label),
                                            "${uiState.currentAddressText}\nWGS-84: ${"%.6f".format(currentLatLon.first)}, ${"%.6f".format(currentLatLon.second)}\nUTM: $utmText\nAlt: $altText\n$osm",
                                        )
                                    },
                                ) { Text(stringResource(R.string.panel_copy_sos_btn), style = MaterialTheme.typography.labelMedium) }
                            }
                        }
                        if (copiedNotice.isNotBlank()) {
                            Text(
                                copiedNotice,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        // Dedicated ALWAYS-VISIBLE Barometer Pressure Trend Card (fills screen with real visual curve)
        BarometerTrendSectionCard(
            trend = uiState.barometricTrend,
            currentPressureHpa = uiState.currentPressureHpa ?: uiState.weather.pressureHpa,
            seaLevelPressureHpa = uiState.weather.seaLevelPressureHpa,
            unitSystem = uiState.settings.unitSystem,
        )

        // UNIFIED OUTDOOR MODULE: 专业指南针（方位锁定 + 磁偏角 + 16 方位）+ 坡度水平仪（Clinometer）
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = com.gogogo.appgo.ui.theme.AppDimensions.TonalCard),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(stringResource(R.string.panel_compass_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            stringResource(
                                if (uiState.settings.useTrueNorth) R.string.panel_true_north_decl else R.string.panel_mag_north_decl,
                                "%+.1f".format(uiState.magneticDeclinationDegrees),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (uiState.settings.useTrueNorth) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onUseTrueNorthChange(!uiState.settings.useTrueNorth) },
                        ) {
                            Text(
                                text = stringResource(if (uiState.settings.useTrueNorth) R.string.north_badge_true else R.string.north_badge_mag),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (uiState.settings.useTrueNorth) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                        SensorStatusDot(
                            title = "",
                            status = if (uiState.azimuthWorkStatus == SensorWorkStatus.GOOD &&
                                uiState.compassWorkStatus == SensorWorkStatus.GOOD
                            ) SensorWorkStatus.GOOD else uiState.azimuthWorkStatus,
                        )
                        Text(
                            text = if (calibrationExpanded) stringResource(R.string.panel_calibrate_hide) else stringResource(R.string.panel_calibrate),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { calibrationExpanded = !calibrationExpanded }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                val targetCtx = LocalContext.current
                val targetRes = androidx.compose.ui.platform.LocalResources.current
                androidx.compose.runtime.LaunchedEffect(targetCtx) {
                    com.gogogo.appgo.data.TargetGuidanceStore.load(targetCtx)
                }
                val activeTarget by com.gogogo.appgo.data.TargetGuidanceStore.targetFlow.collectAsState()
                val targetGuidance = remember(currentLatLon?.first, currentLatLon?.second, uiState.currentSpeedMps, activeTarget) {
                    val tgt = activeTarget
                    val ll = currentLatLon
                    if (tgt != null && ll != null) {
                        com.gogogo.appgo.domain.navigation.TargetGuidanceCalculator.compute(
                            currentLat = ll.first,
                            currentLon = ll.second,
                            target = tgt,
                            speedMps = uiState.currentSpeedMps,
                        )
                    } else null
                }
                var targetDialogVisible by remember { mutableStateOf(false) }
                var targetNameInput by remember { mutableStateOf("") }
                var targetCoordInput by remember { mutableStateOf("") }
                var targetInputError by remember { mutableStateOf("") }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    // Left: Outdoor Compass with Bearing Lock (symmetrical height with right column)
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        val solarPos = remember(currentLatLon?.first, currentLatLon?.second, (System.currentTimeMillis() / 60_000L)) {
                            currentLatLon?.let { (lat, lon) ->
                                com.gogogo.appgo.domain.weather.SolarBearingCalculator.compute(
                                    latitudeDeg = lat,
                                    longitudeDeg = lon,
                                    epochMillis = System.currentTimeMillis(),
                                )
                            }
                        }
                        CompassDial(
                            azimuthDegree = uiState.azimuthDegree,
                            lockedBearingDeg = lockedBearingDeg,
                            solarAzimuthDeg = solarPos?.takeIf { it.isDaylight }?.azimuthDegrees,
                            targetAzimuthDeg = targetGuidance?.bearingDeg,
                            modifier = Modifier
                                .fillMaxWidth(0.70f)
                                .aspectRatio(1f),
                        )
                        val cardinalPair = CoordFormatter.cardinal16(uiState.azimuthDegree)
                        val shortDir = cardinalPair.substringBefore(" (")
                        val engDir = cardinalPair.substringAfter(" (", "").removeSuffix(")")
                        val isZh = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language.startsWith("zh", ignoreCase = true)
                        Text(
                            text = "${uiState.azimuthDegree.roundToInt()}° · ${if (isZh) shortDir else engDir}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        val lock = lockedBearingDeg
                        if (lock != null) {
                            val delta = CoordFormatter.signedDeltaDeg(uiState.azimuthDegree, lock)
                            val steer = when {
                                abs(delta) <= 3f -> stringResource(R.string.panel_steer_on)
                                delta > 0f -> stringResource(R.string.panel_steer_right, delta.roundToInt())
                                else -> stringResource(R.string.panel_steer_left, (-delta).roundToInt())
                            }
                            Text(
                                text = steer,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (abs(delta) <= 3f) appSemanticColors().safe else appSemanticColors().warn,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                            Text(
                                text = stringResource(R.string.panel_locked_deg, lock.roundToInt()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        } else {
                            Text(
                                text = stringResource(
                                    if (uiState.settings.useTrueNorth) R.string.panel_true_heading else R.string.panel_mag_heading,
                                    engDir,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                            Text(
                                text = solarPos?.let { sp ->
                                    if (sp.isDaylight) {
                                        stringResource(R.string.panel_solar_day, sp.azimuthDegrees.roundToInt(), sp.elevationDegrees.roundToInt())
                                    } else {
                                        stringResource(R.string.panel_solar_night, sp.elevationDegrees.roundToInt())
                                    }
                                } ?: stringResource(R.string.panel_no_target),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = if (solarPos?.isDaylight == true) appSemanticColors().warn else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        var poiPickerVisible by remember { mutableStateOf(false) }
                        if (poiPickerVisible) {
                            com.gogogo.appgo.ui.common.OfflinePoiPickerDialog(
                                currentLatLon = currentLatLon,
                                currentAltMeters = if (uiState.hasAltitudeData) uiState.currentAltitude else null,
                                unitSystem = uiState.settings.unitSystem,
                                onSelectTarget = { tgt ->
                                    com.gogogo.appgo.data.TargetGuidanceStore.save(targetCtx, tgt)
                                    poiPickerVisible = false
                                },
                                onDismiss = { poiPickerVisible = false },
                            )
                        }
                        if (targetDialogVisible) {
                            androidx.compose.material3.AlertDialog(
                                onDismissRequest = { targetDialogVisible = false },
                                title = { Text(stringResource(R.string.tgt_dialog_title)) },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                targetDialogVisible = false
                                                poiPickerVisible = true
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(stringResource(R.string.poi_btn_open))
                                        }
                                        if (currentLatLon != null) {
                                            OutlinedButton(
                                                onClick = {
                                                    val label = targetNameInput.trim().ifBlank {
                                                        targetRes.getString(R.string.tgt_default_camp)
                                                    }
                                                    com.gogogo.appgo.data.TargetGuidanceStore.save(
                                                        targetCtx,
                                                        com.gogogo.appgo.domain.navigation.NavTarget(
                                                            name = label,
                                                            latitude = currentLatLon.first,
                                                            longitude = currentLatLon.second,
                                                        ),
                                                    )
                                                    targetDialogVisible = false
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text(stringResource(R.string.tgt_set_current_btn))
                                            }
                                        }
                                        androidx.compose.material3.OutlinedTextField(
                                            value = targetNameInput,
                                            onValueChange = { targetNameInput = it.take(40) },
                                            singleLine = true,
                                            label = { Text(stringResource(R.string.tgt_name_label)) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        androidx.compose.material3.OutlinedTextField(
                                            value = targetCoordInput,
                                            onValueChange = {
                                                targetCoordInput = it
                                                targetInputError = ""
                                            },
                                            singleLine = true,
                                            label = { Text(stringResource(R.string.tgt_coord_label)) },
                                            placeholder = { Text("39.9845, 116.1832") },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        if (targetInputError.isNotBlank()) {
                                            Text(targetInputError, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                        }
                                        if (activeTarget != null) {
                                            androidx.compose.material3.TextButton(
                                                onClick = {
                                                    com.gogogo.appgo.data.TargetGuidanceStore.clear(targetCtx)
                                                    targetDialogVisible = false
                                                },
                                            ) {
                                                Text(stringResource(R.string.tgt_clear_btn), color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    androidx.compose.material3.Button(
                                        onClick = {
                                            val parsed = com.gogogo.appgo.domain.navigation.TargetGuidanceCalculator
                                                .parseCoordinateOrGeoUri(targetCoordInput, targetNameInput)
                                            if (parsed == null) {
                                                targetInputError = targetRes.getString(R.string.tgt_error_invalid)
                                            } else {
                                                com.gogogo.appgo.data.TargetGuidanceStore.save(targetCtx, parsed)
                                                targetDialogVisible = false
                                            }
                                        },
                                    ) { Text(stringResource(R.string.tgt_apply_btn)) }
                                },
                                dismissButton = {
                                    OutlinedButton(onClick = { targetDialogVisible = false }) {
                                        Text(stringResource(R.string.action_cancel))
                                    }
                                },
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        OutlinedButton(
                            onClick = {
                                lockedBearingDeg = if (lockedBearingDeg == null) uiState.azimuthDegree else null
                            },
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .height(36.dp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text(
                                if (lockedBearingDeg == null) stringResource(R.string.panel_lock_bearing) else stringResource(R.string.panel_unlock_bearing),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    }

                    VerticalDivider(
                        modifier = Modifier
                            .height(184.dp)
                            .padding(horizontal = 6.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    // Right: Outdoor Clinometer (Level + Slope % + Rating + Tare)
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        LevelIndicator(
                            pitchDegree = adjPitch,
                            rollDegree = adjRoll,
                            modifier = Modifier
                                .fillMaxWidth(0.70f)
                                .aspectRatio(1f),
                        )
                        Text(
                            text = stringResource(R.string.panel_slope_readout, "%.1f".format(slopeDeg), slopePct),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = slopeColor,
                            maxLines = 1,
                        )
                        Text(
                            text = slopeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = slopeColor,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.panel_pitch_roll, "%.1f".format(adjPitch), "%.1f".format(adjRoll)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        OutlinedButton(
                            onClick = {
                                if (pitchTareDeg == 0f && rollTareDeg == 0f) {
                                    pitchTareDeg = uiState.pitchDegree
                                    rollTareDeg = uiState.rollDegree
                                } else {
                                    pitchTareDeg = 0f
                                    rollTareDeg = 0f
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .height(36.dp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text(
                                if (pitchTareDeg == 0f && rollTareDeg == 0f) stringResource(R.string.panel_level_tare) else stringResource(R.string.panel_level_reset),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    }
                }

                // Target bearing, distance & ETA guidance strip
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when {
                            targetGuidance != null && targetGuidance.distanceMeters < 20.0 -> stringResource(
                                R.string.tgt_strip_arrived,
                                targetGuidance.target.name.ifBlank { stringResource(R.string.tgt_default_camp) },
                                com.gogogo.appgo.ui.common.formatDistance(targetGuidance.distanceMeters, uiState.settings.unitSystem),
                            )
                            targetGuidance != null -> stringResource(
                                R.string.tgt_strip_active,
                                targetGuidance.target.name.ifBlank { stringResource(R.string.tgt_default_camp) },
                                targetGuidance.bearingDeg.roundToInt(),
                                com.gogogo.appgo.ui.common.formatDistance(targetGuidance.distanceMeters, uiState.settings.unitSystem),
                                targetGuidance.etaMinutes ?: 0,
                            )
                            else -> stringResource(R.string.tgt_strip_idle)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = if (targetGuidance != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (targetGuidance != null) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (targetGuidance != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.clickable {
                            targetNameInput = activeTarget?.name ?: ""
                            targetCoordInput = activeTarget?.let {
                                "${"%.5f".format(java.util.Locale.US, it.latitude)}, ${"%.5f".format(java.util.Locale.US, it.longitude)}"
                            } ?: ""
                            targetInputError = ""
                            targetDialogVisible = true
                        },
                    ) {
                        Text(
                            text = stringResource(if (activeTarget != null) R.string.tgt_strip_btn_edit else R.string.tgt_strip_btn_set),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (targetGuidance != null) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = calibrationExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            SensorStatusDot(stringResource(R.string.panel_sensor_azimuth), uiState.azimuthWorkStatus)
                            SensorStatusDot(stringResource(R.string.panel_sensor_mag), uiState.compassWorkStatus)
                            SensorStatusDot(stringResource(R.string.panel_sensor_gyro), uiState.gyroWorkStatus)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.panel_auto_cal_lbl, "%.1f".format(uiState.settings.compassCalibrationOffsetDegrees)),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Switch(
                                checked = uiState.settings.compassAutoCalibrationEnabled,
                                onCheckedChange = onAutoCalibrationEnabledChange,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                onClick = { onToggleCalibrationMode(!uiState.compassCalibrationMode) },
                            ) {
                                Text(stringResource(if (uiState.compassCalibrationMode) R.string.panel_cal_exit else R.string.panel_cal_manual))
                            }
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                onClick = onResetCalibration,
                            ) { Text(stringResource(R.string.panel_cal_reset)) }
                        }
                        if (uiState.compassCalibrationMode) {
                            Button(modifier = Modifier.fillMaxWidth(), onClick = onCalibrateSetNorth) {
                                Text(stringResource(R.string.panel_cal_set_north))
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
    }

    if (mapDialogVisible) {
        var recenterTrigger by remember { mutableIntStateOf(0) }
        Dialog(
            onDismissRequest = { mapDialogVisible = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .fillMaxHeight(0.76f),
                shape = RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.LG),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.panel_live_map_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = { mapDialogVisible = false }) { Text(stringResource(R.string.det_close)) }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TrackMapBasemap.entries
                            .filter { it != TrackMapBasemap.OFFLINE_CANVAS }
                            .forEach { bm ->
                                AssistChip(
                                    onClick = { mapBasemap = bm },
                                    label = { Text(bm.localizedLabel()) },
                                    border = if (mapBasemap == bm) {
                                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    } else AssistChipDefaults.assistChipBorder(enabled = true),
                                )
                            }
                        AssistChip(onClick = { recenterTrigger += 1 }, label = { Text(stringResource(R.string.rec_map_recenter)) })
                    }
                    MapLibreTrackView(
                        points = uiState.gpsLogLivePoints,
                        basemap = mapBasemap,
                        referencePoints = uiState.referenceRoutePoints,
                        currentLocation = currentLatLon,
                        autoFollowCamera = false,
                        recenterTrigger = recenterTrigger,
                        showControls = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.MD)),
                    )
                    Text(
                        mapBasemap.attribution,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun LocationRowCell(label: String, value: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun CompactInfoBox(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    sub: String,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

