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
        copiedNotice = "已复制$label"
        onShowMessage("已复制$label")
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
                border = BorderStroke(1.dp, appSemanticColors().danger),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(
                    stringResource(R.string.sos_button),
                    color = appSemanticColors().danger,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (!uiState.hasLocationPermission) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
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
                        Text("需要位置权限", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
                        Text(
                            "授权后显示实时坐标、缩略地图与海拔。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    Button(onClick = onRequestLocationPermission) { Text("授权") }
                }
            }
        }

        // HERO CARD: 海拔高度 + 经纬度 + 地址（左侧） + 等比例缩略地图（右侧，上下对称 12dp 边距）
        val heroChartColors = rememberAppChartColors()
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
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
                                style = MaterialTheme.typography.headlineLarge,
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
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(R.string.panel_lon_label, uiState.currentLongitude?.let { "%.6f".format(it) } ?: "--"),
                            style = MaterialTheme.typography.bodyMedium,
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
                                        "等待定位\n显示缩略图",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp),
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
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
                    val pressureLabel = displayPressureHpa?.let { "${"%.0f".format(it)} hPa" } ?: "--"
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
                        style = MaterialTheme.typography.labelSmall,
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
                            label = "十进制度 (DD)",
                            value = currentLatLon?.let { "${"%.6f".format(it.first)}, ${"%.6f".format(it.second)}" } ?: "--",
                        )
                        LocationRowCell(label = "度分秒 (DMS)", value = dmsText)
                        LocationRowCell(label = "UTM 网格", value = utmText)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val isImpSpeed = uiState.settings.unitSystem == com.gogogo.appgo.model.UnitSystem.IMPERIAL
                            CompactInfoBox(
                                modifier = Modifier.weight(1f),
                                label = "地面速度",
                                value = if (isImpSpeed) "${"%.1f".format(uiState.currentSpeedMps * 2.23694)} mph"
                                else "${"%.1f".format(uiState.currentSpeedMps * 3.6)} km/h",
                                sub = com.gogogo.appgo.ui.common.formatMps(uiState.currentSpeedMps, uiState.settings.unitSystem),
                            )
                            CompactInfoBox(
                                modifier = Modifier.weight(1f),
                                label = "定位精度",
                                value = uiState.locationAccuracyMeters?.let { "±${"%.0f".format(it)} m" } ?: "--",
                                sub = if (uiState.hasLocationFix) "WGS-84" else "待锁定",
                            )
                            CompactInfoBox(
                                modifier = Modifier.weight(1f),
                                label = "气压参考",
                                value = (uiState.currentPressureHpa ?: uiState.weather.pressureHpa)?.let { "${"%.0f".format(it)} hPa" } ?: "--",
                                sub = uiState.altitudeSourceLabel,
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
                                        copyText("DD 坐标", "${"%.6f".format(currentLatLon.first)}, ${"%.6f".format(currentLatLon.second)}")
                                    },
                                ) { Text("DD", style = MaterialTheme.typography.labelMedium) }
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    contentPadding = compact,
                                    onClick = { copyText("DMS 坐标", dmsText) },
                                ) { Text("DMS", style = MaterialTheme.typography.labelMedium) }
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    contentPadding = compact,
                                    onClick = { copyText("UTM 网格", utmText) },
                                ) { Text("UTM", style = MaterialTheme.typography.labelMedium) }
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    contentPadding = compact,
                                    onClick = {
                                        val osm = "https://www.openstreetmap.org/?mlat=${"%.6f".format(currentLatLon.first)}&mlon=${"%.6f".format(currentLatLon.second)}#map=15/${"%.5f".format(currentLatLon.first)}/${"%.5f".format(currentLatLon.second)}"
                                        copyText(
                                            "救援定位",
                                            "${uiState.currentAddressText}\nWGS-84: ${"%.6f".format(currentLatLon.first)}, ${"%.6f".format(currentLatLon.second)}\nUTM: $utmText\n海拔: ${uiState.currentAltitude.roundToInt()}m\n$osm",
                                        )
                                    },
                                ) { Text("救援复制", style = MaterialTheme.typography.labelMedium) }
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
        )

        // UNIFIED OUTDOOR MODULE: 专业指南针（方位锁定 + 磁偏角 + 16 方位）+ 坡度水平仪（Clinometer）
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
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
                        CompassDial(
                            azimuthDegree = uiState.azimuthDegree,
                            lockedBearingDeg = lockedBearingDeg,
                            modifier = Modifier
                                .fillMaxWidth(0.70f)
                                .aspectRatio(1f),
                        )
                        val cardinalPair = CoordFormatter.cardinal16(uiState.azimuthDegree)
                        val shortDir = cardinalPair.substringBefore(" (")
                        val engDir = cardinalPair.substringAfter(" (", "").removeSuffix(")")
                        val isZh = LocalContext.current.resources.configuration.locales[0].language.startsWith("zh", ignoreCase = true)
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
                                abs(delta) <= 3f -> "✓ 正对目标"
                                delta > 0f -> "→ 右转 ${delta.roundToInt()}°"
                                else -> "← 左转 ${(-delta).roundToInt()}°"
                            }
                            Text(
                                text = steer,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (abs(delta) <= 3f) appSemanticColors().safe else appSemanticColors().warn,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                            Text(
                                text = "已锁定 ${lock.roundToInt()}°",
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
                                text = stringResource(R.string.panel_no_target),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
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
                            SensorStatusDot("方位", uiState.azimuthWorkStatus)
                            SensorStatusDot("磁力计", uiState.compassWorkStatus)
                            SensorStatusDot("陀螺仪", uiState.gyroWorkStatus)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "自动校准（偏移 ${"%.1f".format(uiState.settings.compassCalibrationOffsetDegrees)}°）",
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
                                Text(if (uiState.compassCalibrationMode) "退出校准" else "手动校准")
                            }
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                onClick = onResetCalibration,
                            ) { Text("重置偏移") }
                        }
                        if (uiState.compassCalibrationMode) {
                            Button(modifier = Modifier.fillMaxWidth(), onClick = onCalibrateSetNorth) {
                                Text("设当前方向为正北")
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
                shape = RoundedCornerShape(18.dp),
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
                        Text("实时位置地图", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = { mapDialogVisible = false }) { Text("关闭") }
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
                                    label = { Text(bm.label) },
                                    border = if (mapBasemap == bm) {
                                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    } else AssistChipDefaults.assistChipBorder(enabled = true),
                                )
                            }
                        AssistChip(onClick = { recenterTrigger += 1 }, label = { Text("居中") })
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
                            .clip(RoundedCornerShape(14.dp)),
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
private fun BarometerTrendSectionCard(
    trend: com.gogogo.appgo.domain.safety.BarometricTrend,
    currentPressureHpa: Float?,
) {
    val sem = appSemanticColors()
    val accent = when (trend.level) {
        BaroTrendLevel.STORM_ALERT -> sem.danger
        BaroTrendLevel.FALLING_WARN -> sem.warn
        BaroTrendLevel.RISING -> sem.safe
        BaroTrendLevel.STABLE -> MaterialTheme.colorScheme.primary
        BaroTrendLevel.COLLECTING -> MaterialTheme.colorScheme.primary
    }
    val badgeBg = when (trend.level) {
        BaroTrendLevel.STORM_ALERT -> sem.dangerBg
        BaroTrendLevel.FALLING_WARN -> sem.warnBg
        BaroTrendLevel.RISING -> sem.safeBg
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val samples = trend.samples
    val minP = samples.minOfOrNull { it.pressureHpa } ?: currentPressureHpa
    val maxP = samples.maxOfOrNull { it.pressureHpa } ?: currentPressureHpa
    val highLabel = stringResource(R.string.panel_baro_high, maxP?.let { "%.1f".format(it) } ?: "--")
    val lowLabel = stringResource(R.string.panel_baro_low, minP?.let { "%.1f".format(it) } ?: "--")
    val chartColors = rememberAppChartColors()
    val textMeasurer = rememberTextMeasurer()
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    fun fmtTime(millis: Long): String = runCatching {
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(timeFmt)
    }.getOrDefault("--:--")

    val chartHeight = 82.dp
    val midP = if (minP != null && maxP != null) (minP + maxP) / 2f else null
    val peakIdx = remember(samples) { samples.indices.maxByOrNull { samples[it].pressureHpa } ?: 0 }
    val troughIdx = remember(samples) { samples.indices.minByOrNull { samples[it].pressureHpa } ?: 0 }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        stringResource(R.string.panel_baro_trend_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val baroNowStr = currentPressureHpa?.let {
                        stringResource(R.string.panel_baro_now, "%.1f".format(it))
                    } ?: stringResource(R.string.panel_baro_waiting)
                    val baroWinStr = if (trend.windowMinutes > 0) {
                        stringResource(R.string.panel_baro_window, trend.windowMinutes)
                    } else ""
                    Text(
                        text = baroNowStr + baroWinStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val trendLabel = when (trend.level) {
                    BaroTrendLevel.COLLECTING -> stringResource(R.string.baro_lvl_collecting)
                    BaroTrendLevel.STABLE -> stringResource(R.string.baro_lvl_stable)
                    BaroTrendLevel.RISING -> stringResource(R.string.baro_lvl_rising)
                    BaroTrendLevel.FALLING_WARN -> stringResource(R.string.baro_lvl_falling)
                    BaroTrendLevel.STORM_ALERT -> stringResource(R.string.baro_lvl_storm)
                }
                Surface(shape = RoundedCornerShape(8.dp), color = badgeBg) {
                    Text(
                        text = trend.deltaHpa?.let { "$trendLabel ${"%+.1f".format(it)} hPa" } ?: trendLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            // Y-axis + Recessed chart frame with dashed grid, peak/trough badges, and live dot
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier
                        .width(44.dp)
                        .height(chartHeight)
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    Text(
                        text = maxP?.let { "${"%.1f".format(it)}" } ?: "--",
                        style = MaterialTheme.typography.labelSmall,
                        color = chartColors.axisText,
                        maxLines = 1,
                    )
                    Text(
                        text = midP?.let { "${"%.1f".format(it)}" } ?: "hPa",
                        style = MaterialTheme.typography.labelSmall,
                        color = chartColors.axisText.copy(alpha = 0.72f),
                        maxLines = 1,
                    )
                    Text(
                        text = minP?.let { "${"%.1f".format(it)}" } ?: "--",
                        style = MaterialTheme.typography.labelSmall,
                        color = chartColors.axisText,
                        maxLines = 1,
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(chartHeight),
                        shape = ChartCornerShape,
                        color = chartColors.surface,
                        border = chartFrameBorder(chartColors),
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                        ) {
                            val topPad = 6.dp.toPx()
                            val botPad = 6.dp.toPx()
                            val usableH = (size.height - topPad - botPad).coerceAtLeast(1f)
                            drawChartGrid(
                                gridColor = chartColors.grid,
                                topPad = topPad,
                                usableHeight = usableH,
                                verticalFractions = listOf(0.5f),
                            )

                            if (samples.size >= 2) {
                                val lo = samples.minOf { it.pressureHpa }
                                val hi = samples.maxOf { it.pressureHpa }
                                val span = (hi - lo).coerceAtLeast(1.0f)

                                fun sampleXY(idx: Int): Offset {
                                    val x = (idx.toFloat() / (samples.size - 1).toFloat()) * size.width
                                    val norm = ((samples[idx].pressureHpa - lo) / span).coerceIn(0f, 1f)
                                    val y = topPad + (1f - norm) * usableH
                                    return Offset(x, y)
                                }

                                val linePath = Path()
                                val fillPath = Path()
                                samples.indices.forEach { idx ->
                                    val pt = sampleXY(idx)
                                    if (idx == 0) {
                                        linePath.moveTo(pt.x, pt.y)
                                        fillPath.moveTo(pt.x, topPad + usableH)
                                        fillPath.lineTo(pt.x, pt.y)
                                    } else {
                                        linePath.lineTo(pt.x, pt.y)
                                        fillPath.lineTo(pt.x, pt.y)
                                    }
                                }
                                fillPath.lineTo(size.width, topPad + usableH)
                                fillPath.close()
                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(accent.copy(alpha = 0.24f), accent.copy(alpha = 0.02f)),
                                        startY = topPad,
                                        endY = topPad + usableH,
                                    ),
                                )
                                drawPath(
                                    path = linePath,
                                    color = accent,
                                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                                )

                                // Peak & trough marker dots + value callouts
                                if (hi - lo >= 0.2f) {
                                    val peakPt = sampleXY(peakIdx)
                                    val troughPt = sampleXY(troughIdx)
                                    drawCircle(color = chartColors.dotHaloBg, radius = 4.5.dp.toPx(), center = peakPt)
                                    drawCircle(color = sem.warn, radius = 3.dp.toPx(), center = peakPt)
                                    drawChartAnnotationBadge(
                                        textMeasurer = textMeasurer,
                                        text = highLabel,
                                        anchor = peakPt,
                                        textColor = sem.warn,
                                        backgroundColor = chartColors.badgeBg,
                                        placeAbove = true,
                                        verticalGapPx = 6.dp.toPx(),
                                    )

                                    drawCircle(color = chartColors.dotHaloBg, radius = 4.5.dp.toPx(), center = troughPt)
                                    drawCircle(color = sem.cool, radius = 3.dp.toPx(), center = troughPt)
                                    drawChartAnnotationBadge(
                                        textMeasurer = textMeasurer,
                                        text = lowLabel,
                                        anchor = troughPt,
                                        textColor = sem.cool,
                                        backgroundColor = chartColors.badgeBg,
                                        placeAbove = false,
                                        verticalGapPx = 6.dp.toPx(),
                                    )
                                }

                                // Highlight latest live reading dot
                                val lastPt = sampleXY(samples.lastIndex)
                                drawCircle(color = accent.copy(alpha = 0.24f), radius = 8.dp.toPx(), center = lastPt)
                                drawCircle(color = chartColors.dotHaloBg, radius = 5.dp.toPx(), center = lastPt)
                                drawCircle(color = accent, radius = 3.5.dp.toPx(), center = lastPt)
                            } else {
                                // Draw steady baseline with pulsing live sample dot
                                val midY = topPad + usableH * 0.5f
                                drawLine(
                                    color = accent.copy(alpha = 0.65f),
                                    start = Offset(0f, midY),
                                    end = Offset(size.width, midY),
                                    strokeWidth = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                                )
                                val dotCenter = Offset(size.width * 0.94f, midY)
                                drawCircle(color = accent.copy(alpha = 0.24f), radius = 8.dp.toPx(), center = dotCenter)
                                drawCircle(color = accent, radius = 4.dp.toPx(), center = dotCenter)
                                currentPressureHpa?.let {
                                    drawChartAnnotationBadge(
                                        textMeasurer = textMeasurer,
                                        text = "${"%.1f".format(it)} hPa",
                                        anchor = dotCenter,
                                        textColor = accent,
                                        backgroundColor = chartColors.badgeBg,
                                        placeAbove = true,
                                    )
                                }
                            }
                        }
                    }

                    // Aligned X-axis timestamps strictly matching chart plot width
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val startLabel = samples.firstOrNull()?.let { fmtTime(it.timestampMillis) } ?: "起点"
                        val midLabel = if (samples.size >= 3) fmtTime(samples[samples.size / 2].timestampMillis) else ""
                        Text(startLabel, style = MaterialTheme.typography.labelSmall, color = chartColors.axisText)
                        if (midLabel.isNotBlank()) {
                            Text(midLabel, style = MaterialTheme.typography.labelSmall, color = chartColors.axisText)
                        }
                        Text(stringResource(R.string.panel_now), style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (minP != null && maxP != null) {
                        stringResource(R.string.panel_baro_range, "%.1f".format(minP), "%.1f".format(maxP))
                    } else stringResource(R.string.panel_baro_waiting),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.panel_baro_samples, samples.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val cardAdvice = when (trend.level) {
                BaroTrendLevel.COLLECTING -> stringResource(R.string.baro_adv_collecting)
                BaroTrendLevel.STABLE -> stringResource(R.string.baro_adv_stable, trend.windowMinutes, "%+.1f".format(trend.deltaHpa ?: 0f))
                BaroTrendLevel.RISING -> stringResource(R.string.baro_adv_rising, trend.windowMinutes, "%.1f".format(abs(trend.deltaHpa ?: 0f)))
                BaroTrendLevel.FALLING_WARN -> stringResource(R.string.baro_adv_falling, trend.windowMinutes, "%.1f".format(abs(trend.deltaHpa ?: 0f)))
                BaroTrendLevel.STORM_ALERT -> stringResource(R.string.baro_adv_storm, trend.windowMinutes, "%.1f".format(abs(trend.deltaHpa ?: 0f)))
            }
            Text(
                cardAdvice,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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

@Composable
private fun CompassDial(
    azimuthDegree: Float,
    lockedBearingDeg: Float? = null,
    modifier: Modifier = Modifier,
) {
    val chartColors = rememberAppChartColors()
    val ringColor = MaterialTheme.colorScheme.outlineVariant
    val majorTick = MaterialTheme.colorScheme.onSurface
    val minorTick = MaterialTheme.colorScheme.onSurfaceVariant
    val sem = appSemanticColors()
    val northColor = sem.compassNorth
    val southLight = MaterialTheme.colorScheme.outlineVariant
    val southDark = MaterialTheme.colorScheme.outline
    val lockColor = sem.compassLock

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.45f

        // 1. Precision outer metallic/matte bezel with recessed instrument face
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(chartColors.surface, ringColor.copy(alpha = 0.22f)),
                center = center,
                radius = radius * 1.06f,
            ),
            radius = radius * 1.04f,
            center = center,
        )
        drawCircle(
            color = chartColors.surface,
            radius = radius * 0.96f,
            center = center,
        )
        drawCircle(
            color = ringColor.copy(alpha = 0.85f),
            radius = radius * 1.03f,
            center = center,
            style = Stroke(width = 1.6.dp.toPx()),
        )
        drawCircle(
            color = ringColor.copy(alpha = 0.45f),
            radius = radius * 0.96f,
            center = center,
            style = Stroke(width = 0.9.dp.toPx()),
        )

        // Subtle fixed crosshair hairlines inside the dial
        val chR = radius * 0.50f
        drawLine(
            color = ringColor.copy(alpha = 0.28f),
            start = Offset(center.x - chR, center.y),
            end = Offset(center.x + chR, center.y),
            strokeWidth = 0.8.dp.toPx(),
        )
        drawLine(
            color = ringColor.copy(alpha = 0.28f),
            start = Offset(center.x, center.y - chR),
            end = Offset(center.x, center.y + chR),
            strokeWidth = 0.8.dp.toPx(),
        )

        rotate(degrees = -azimuthDegree, pivot = center) {
            // Subtle degree-band inner guide ring
            drawCircle(
                color = ringColor.copy(alpha = 0.35f),
                radius = radius * 0.78f,
                center = center,
                style = Stroke(width = 0.75.dp.toPx()),
            )

            // 72 precision ticks (5° minor, 15° medium, 30° major, 90° cardinal)
            for (deg in 0 until 360 step 5) {
                val rad = Math.toRadians(deg.toDouble() - 90.0)
                val isCardinal = deg % 90 == 0
                val isThirty = deg % 30 == 0
                val isFifteen = deg % 15 == 0
                val inner = radius * when {
                    isCardinal -> 0.78f
                    isThirty -> 0.82f
                    isFifteen -> 0.86f
                    else -> 0.895f
                }
                val outer = radius * 0.945f
                val start = Offset(
                    center.x + (cos(rad) * inner).toFloat(),
                    center.y + (sin(rad) * inner).toFloat(),
                )
                val end = Offset(
                    center.x + (cos(rad) * outer).toFloat(),
                    center.y + (sin(rad) * outer).toFloat(),
                )
                drawLine(
                    color = when {
                        deg == 0 -> northColor
                        isCardinal -> majorTick
                        isThirty -> majorTick.copy(alpha = 0.80f)
                        isFifteen -> minorTick.copy(alpha = 0.72f)
                        else -> minorTick.copy(alpha = 0.36f)
                    },
                    start = start,
                    end = end,
                    strokeWidth = when {
                        isCardinal -> 2.1.dp.toPx()
                        isThirty -> 1.4.dp.toPx()
                        isFifteen -> 1.0.dp.toPx()
                        else -> 0.7.dp.toPx()
                    },
                    cap = StrokeCap.Round,
                )
            }

            // Locked outdoor target bearing chevron on bezel ring
            if (lockedBearingDeg != null) {
                val lockRad = Math.toRadians(lockedBearingDeg.toDouble() - 90.0)
                val tipX = center.x + (cos(lockRad) * (radius * 0.94f)).toFloat()
                val tipY = center.y + (sin(lockRad) * (radius * 0.94f)).toFloat()
                val baseR = radius * 1.11f
                val marker = Path().apply {
                    moveTo(tipX, tipY)
                    lineTo(center.x + (cos(lockRad + 0.11) * baseR).toFloat(), center.y + (sin(lockRad + 0.11) * baseR).toFloat())
                    lineTo(center.x + (cos(lockRad - 0.11) * baseR).toFloat(), center.y + (sin(lockRad - 0.11) * baseR).toFloat())
                    close()
                }
                drawPath(marker, color = lockColor)
                drawPath(marker, color = chartColors.dotHaloBg, style = Stroke(width = 0.9.dp.toPx()))
            }

            // Subtle 8-point faceted compass rose underneath the magnetic needle
            val roseLong = radius * 0.36f
            val roseDiag = radius * 0.25f
            val roseInner = radius * 0.09f
            for (i in 0 until 8) {
                val deg = i * 45.0
                val isPrimary = i % 2 == 0
                val len = if (isPrimary) roseLong else roseDiag
                val rad = Math.toRadians(deg - 90.0)
                val radL = Math.toRadians(deg - 112.5)
                val radR = Math.toRadians(deg - 67.5)
                val tip = Offset(center.x + (cos(rad) * len).toFloat(), center.y + (sin(rad) * len).toFloat())
                val sideL = Offset(center.x + (cos(radL) * roseInner).toFloat(), center.y + (sin(radL) * roseInner).toFloat())
                val sideR = Offset(center.x + (cos(radR) * roseInner).toFloat(), center.y + (sin(radR) * roseInner).toFloat())
                val leftTri = Path().apply { moveTo(center.x, center.y); lineTo(tip.x, tip.y); lineTo(sideL.x, sideL.y); close() }
                val rightTri = Path().apply { moveTo(center.x, center.y); lineTo(tip.x, tip.y); lineTo(sideR.x, sideR.y); close() }
                drawPath(leftTri, color = if (i == 0) northColor.copy(alpha = 0.22f) else majorTick.copy(alpha = 0.08f))
                drawPath(rightTri, color = if (i == 0) northColor.copy(alpha = 0.10f) else majorTick.copy(alpha = 0.16f))
            }

            // 3D split-facet magnetic needle (North crimson bevel + South metallic slate bevel)
            val nLen = radius * 0.48f
            val sLen = radius * 0.44f
            val halfW = radius * 0.092f
            val northLeft = Path().apply {
                moveTo(center.x, center.y - nLen)
                lineTo(center.x - halfW, center.y)
                lineTo(center.x, center.y)
                close()
            }
            val northRight = Path().apply {
                moveTo(center.x, center.y - nLen)
                lineTo(center.x + halfW, center.y)
                lineTo(center.x, center.y)
                close()
            }
            val southLeft = Path().apply {
                moveTo(center.x, center.y + sLen)
                lineTo(center.x - halfW, center.y)
                lineTo(center.x, center.y)
                close()
            }
            val southRight = Path().apply {
                moveTo(center.x, center.y + sLen)
                lineTo(center.x + halfW, center.y)
                lineTo(center.x, center.y)
                close()
            }
            drawPath(northLeft, color = northColor)
            drawPath(northRight, color = sem.compassNorthShadow)
            drawPath(southLeft, color = southLight)
            drawPath(southRight, color = southDark)

            // Upright degree numerals (30°, 60°, 120°, 150°, 210°, 240°, 300°, 330°)
            val numPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = radius * 0.11f
                color = minorTick.copy(alpha = 0.78f).toArgb()
            }
            val numRadius = radius * 0.69f
            listOf(30, 60, 120, 150, 210, 240, 300, 330).forEach { deg ->
                val rad = Math.toRadians(deg.toDouble() - 90.0)
                val nx = center.x + (cos(rad) * numRadius).toFloat()
                val ny = center.y + (sin(rad) * numRadius).toFloat()
                rotate(degrees = azimuthDegree, pivot = Offset(nx, ny)) {
                    drawContext.canvas.nativeCanvas.drawText("$deg", nx, ny + numPaint.textSize * 0.36f, numPaint)
                }
            }

            // Upright intercardinal labels (NE/SE/SW/NW)
            val interPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = radius * 0.105f
                isFakeBoldText = true
                color = minorTick.copy(alpha = 0.72f).toArgb()
            }
            val interRadius = radius * 0.56f
            listOf("NE" to 45.0, "SE" to 135.0, "SW" to 225.0, "NW" to 315.0).forEach { (label, deg) ->
                val rad = Math.toRadians(deg - 90.0)
                val ix = center.x + (cos(rad) * interRadius).toFloat()
                val iy = center.y + (sin(rad) * interRadius).toFloat()
                rotate(degrees = azimuthDegree, pivot = Offset(ix, iy)) {
                    drawContext.canvas.nativeCanvas.drawText(label, ix, iy + interPaint.textSize * 0.36f, interPaint)
                }
            }

            // Upright cardinal letters (N, E, S, W) — crisp and readable at any heading
            val labelRadius = radius * 0.64f
            val cardinals = listOf("N" to 0.0, "E" to 90.0, "S" to 180.0, "W" to 270.0)
            val textPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = radius * 0.195f
                isFakeBoldText = true
            }
            cardinals.forEach { (letter, deg) ->
                val rad = Math.toRadians(deg - 90.0)
                val lx = center.x + (cos(rad) * labelRadius).toFloat()
                val ly = center.y + (sin(rad) * labelRadius).toFloat()
                textPaint.color = if (letter == "N") northColor.toArgb() else majorTick.toArgb()
                rotate(degrees = azimuthDegree, pivot = Offset(lx, ly)) {
                    drawContext.canvas.nativeCanvas.drawText(letter, lx, ly + textPaint.textSize * 0.36f, textPaint)
                }
            }
        }

        // Fixed top lubber triangle pointer at 12 o'clock
        val lubber = Path().apply {
            moveTo(center.x, center.y - radius * 0.90f)
            lineTo(center.x - 4.5.dp.toPx(), center.y - radius * 1.07f)
            lineTo(center.x + 4.5.dp.toPx(), center.y - radius * 1.07f)
            close()
        }
        drawPath(lubber, color = northColor)
        drawPath(lubber, color = chartColors.dotHaloBg, style = Stroke(width = 0.8.dp.toPx()))

        // Precision center pivot jewel
        drawCircle(color = majorTick.copy(alpha = 0.85f), radius = 5.2.dp.toPx(), center = center)
        drawCircle(color = chartColors.surface, radius = 3.2.dp.toPx(), center = center)
        drawCircle(color = majorTick, radius = 1.7.dp.toPx(), center = center)
        drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 0.9.dp.toPx(), center = Offset(center.x - 0.7.dp.toPx(), center.y - 0.7.dp.toPx()))
    }
}

@Composable
private fun LevelIndicator(
    pitchDegree: Float,
    rollDegree: Float,
    modifier: Modifier = Modifier,
) {
    val chartColors = rememberAppChartColors()
    val ringColor = MaterialTheme.colorScheme.outlineVariant
    val minorTick = MaterialTheme.colorScheme.onSurfaceVariant
    val sem = appSemanticColors()
    val primaryColor = sem.safe
    val bubbleSlope = CoordFormatter.combinedSlopeDeg(pitchDegree, rollDegree)
    val bubbleCentered = abs(pitchDegree) <= 2f && abs(rollDegree) <= 2f
    val bubbleColor = when {
        bubbleSlope < 5f -> sem.safe
        bubbleSlope < 15f -> sem.cool
        bubbleSlope < 35f -> sem.warn
        else -> sem.danger
    }

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.45f

        // Matched metallic/matte outer bezel & recessed dial well
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(chartColors.surface, ringColor.copy(alpha = 0.22f)),
                center = center,
                radius = radius * 1.06f,
            ),
            radius = radius * 1.04f,
            center = center,
        )
        drawCircle(color = chartColors.surface, radius = radius * 0.96f, center = center)
        drawCircle(color = ringColor.copy(alpha = 0.85f), radius = radius * 1.03f, center = center, style = Stroke(width = 1.6.dp.toPx()))
        drawCircle(color = ringColor.copy(alpha = 0.45f), radius = radius * 0.96f, center = center, style = Stroke(width = 0.9.dp.toPx()))

        // Concentric angle reference rings (10°, 20°, 30°) + central bullseye
        drawCircle(color = ringColor.copy(alpha = 0.42f), radius = radius * 0.66f, center = center, style = Stroke(width = 0.9.dp.toPx()))
        drawCircle(color = ringColor.copy(alpha = 0.34f), radius = radius * 0.38f, center = center, style = Stroke(width = 0.8.dp.toPx()))
        if (bubbleCentered) {
            drawCircle(color = primaryColor.copy(alpha = 0.14f), radius = radius * 0.24f, center = center)
        }
        drawCircle(
            color = if (bubbleCentered) primaryColor else ringColor.copy(alpha = 0.85f),
            radius = radius * 0.24f,
            center = center,
            style = Stroke(width = if (bubbleCentered) 1.6.dp.toPx() else 1.1.dp.toPx()),
        )

        // Precision crosshairs + subtle axis graduation ticks
        drawLine(color = ringColor.copy(alpha = 0.55f), start = Offset(center.x - radius * 0.94f, center.y), end = Offset(center.x + radius * 0.94f, center.y), strokeWidth = 0.9.dp.toPx())
        drawLine(color = ringColor.copy(alpha = 0.55f), start = Offset(center.x, center.y - radius * 0.94f), end = Offset(center.x, center.y + radius * 0.94f), strokeWidth = 0.9.dp.toPx())
        listOf(-0.66f, -0.38f, 0.38f, 0.66f).forEach { f ->
            val tickLen = 3.dp.toPx()
            val tx = center.x + radius * f
            val ty = center.y + radius * f
            drawLine(minorTick.copy(alpha = 0.55f), Offset(tx, center.y - tickLen), Offset(tx, center.y + tickLen), strokeWidth = 0.9.dp.toPx())
            drawLine(minorTick.copy(alpha = 0.55f), Offset(center.x - tickLen, ty), Offset(center.x + tickLen, ty), strokeWidth = 0.9.dp.toPx())
        }

        // Radial clamp ensures the 3D bubble always stays cleanly inside the bezel ring
        val maxOffset = radius * 0.72f
        val rawDx = (rollDegree / 30f) * maxOffset
        val rawDy = (pitchDegree / 30f) * maxOffset
        val dist = hypot(rawDx.toDouble(), rawDy.toDouble()).toFloat()
        val scale = if (dist > maxOffset && dist > 0f) maxOffset / dist else 1f
        val bCenter = Offset(center.x + rawDx * scale, center.y + rawDy * scale)
        val bRadius = radius * 0.145f

        drawCircle(color = bubbleColor.copy(alpha = 0.18f), radius = bRadius * 1.55f, center = bCenter)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.55f), bubbleColor, bubbleColor.copy(alpha = 0.85f)),
                center = Offset(bCenter.x - bRadius * 0.30f, bCenter.y - bRadius * 0.32f),
                radius = bRadius * 1.4f,
            ),
            radius = bRadius,
            center = bCenter,
        )
        drawCircle(color = bubbleColor, radius = bRadius, center = bCenter, style = Stroke(width = 1.dp.toPx()))
        drawCircle(
            color = Color.White.copy(alpha = 0.78f),
            radius = bRadius * 0.28f,
            center = Offset(bCenter.x - bRadius * 0.30f, bCenter.y - bRadius * 0.32f),
        )
    }
}
