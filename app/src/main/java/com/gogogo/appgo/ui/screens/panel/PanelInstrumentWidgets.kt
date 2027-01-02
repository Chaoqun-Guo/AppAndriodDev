package com.gogogo.appgo.ui.screens.panel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.navigation.CoordFormatter
import com.gogogo.appgo.domain.safety.BaroSample
import com.gogogo.appgo.domain.safety.BarometricAltimeterCalibrator
import com.gogogo.appgo.domain.safety.BaroTrendLevel
import com.gogogo.appgo.domain.safety.BarometricTrend
import com.gogogo.appgo.ui.common.ChartCornerShape
import com.gogogo.appgo.ui.common.chartFrameBorder
import com.gogogo.appgo.ui.common.drawChartAnnotationBadge
import com.gogogo.appgo.ui.common.drawChartGrid
import com.gogogo.appgo.ui.common.rememberAppChartColors
import com.gogogo.appgo.ui.theme.appSemanticColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
internal fun BarometerTrendSectionCard(
    trend: com.gogogo.appgo.domain.safety.BarometricTrend,
    currentPressureHpa: Float?,
    seaLevelPressureHpa: Float? = null,
    unitSystem: com.gogogo.appgo.model.UnitSystem = com.gogogo.appgo.model.UnitSystem.METRIC,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    var qnhHpa by remember {
        mutableStateOf(com.gogogo.appgo.data.BarometricCalibrationStore.loadQnh(context))
    }
    var calDialogVisible by remember { mutableStateOf(false) }
    var calMode by remember { mutableStateOf("ALT") } // ALT | QNH
    var calInput by remember { mutableStateOf("") }
    var calError by remember { mutableStateOf("") }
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
        elevation = CardDefaults.cardElevation(defaultElevation = com.gogogo.appgo.ui.theme.AppDimensions.TonalCard),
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
                        val startLabel = samples.firstOrNull()?.let { fmtTime(it.timestampMillis) } ?: stringResource(R.string.panel_chart_start)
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
                BaroTrendLevel.STABLE -> stringResource(R.string.baro_note_stable)
                BaroTrendLevel.RISING -> stringResource(R.string.baro_note_rising)
                BaroTrendLevel.FALLING_WARN -> stringResource(R.string.baro_adv_falling, trend.windowMinutes, "%.1f".format(abs(trend.deltaHpa ?: 0f)))
                BaroTrendLevel.STORM_ALERT -> stringResource(R.string.baro_adv_storm, trend.windowMinutes, "%.1f".format(abs(trend.deltaHpa ?: 0f)))
            }
            Text(
                cardAdvice,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Offline barometric altimeter QNH calibration strip
            androidx.compose.material3.HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            val isCalibrated = BarometricAltimeterCalibrator.isCustomCalibrated(qnhHpa)
            val mslRef = seaLevelPressureHpa?.takeIf { it.isFinite() && it in 900f..1100f }?.toDouble()
            val usingMslRef = !isCalibrated && mslRef != null
            val displayRefQnh = when {
                isCalibrated -> qnhHpa
                mslRef != null -> mslRef
                else -> qnhHpa
            }
            val baroAltMeters = currentPressureHpa?.let {
                BarometricAltimeterCalibrator.altitudeFromPressure(it.toDouble(), displayRefQnh)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (baroAltMeters != null) {
                            stringResource(
                                R.string.baro_cal_alt_readout,
                                com.gogogo.appgo.ui.common.formatAltitude(baroAltMeters, unitSystem),
                            )
                        } else {
                            stringResource(R.string.baro_cal_alt_waiting)
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(
                            when {
                                isCalibrated -> R.string.baro_cal_qnh_custom
                                usingMslRef -> R.string.baro_cal_qnh_msl
                                else -> R.string.baro_cal_qnh_std
                            },
                            BarometricAltimeterCalibrator.formatQnh(displayRefQnh),
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isCalibrated) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.clickable {
                        calError = ""
                        calMode = if (currentPressureHpa != null) "ALT" else "QNH"
                        calInput = if (calMode == "QNH") "%.1f".format(java.util.Locale.US, qnhHpa) else ""
                        calDialogVisible = true
                    },
                ) {
                    Text(
                        text = stringResource(if (isCalibrated) R.string.baro_cal_btn_done else R.string.baro_cal_btn),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isCalibrated) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            // Storm alert sensitivity & CSV export controls
            var stormSensitivity by remember {
                mutableStateOf(com.gogogo.appgo.data.BarometricCalibrationStore.loadSensitivity(context))
            }
            val baroCsvLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv"),
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        val bytes = com.gogogo.appgo.data.BaroCsvExporter.toCsv(trend.samples).toByteArray(Charsets.UTF_8)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(bytes)
                            out.flush()
                        } ?: error("Write failed")
                    }.onSuccess {
                        android.widget.Toast.makeText(
                            context,
                            resources.getString(R.string.baro_csv_ok, trend.samples.size),
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }.onFailure { err ->
                        android.widget.Toast.makeText(
                            context,
                            resources.getString(R.string.baro_csv_fail, err.message ?: ""),
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.baro_sens_lbl),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    com.gogogo.appgo.domain.safety.BaroStormSensitivity.entries.forEach { s ->
                        val active = stormSensitivity == s
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.clickable {
                                stormSensitivity = s
                                com.gogogo.appgo.data.BarometricCalibrationStore.saveSensitivity(context, s)
                            },
                        ) {
                            Text(
                                text = s.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
                if (trend.samples.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.baro_csv_export_btn),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickable { baroCsvLauncher.launch("appgo_barometer_${System.currentTimeMillis()}.csv") }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }

    if (calDialogVisible) {
        val isImperial = unitSystem == com.gogogo.appgo.model.UnitSystem.IMPERIAL
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { calDialogVisible = false },
            title = { Text(stringResource(R.string.baro_cal_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.AssistChip(
                            enabled = currentPressureHpa != null,
                            onClick = {
                                calMode = "ALT"
                                calInput = ""
                                calError = ""
                            },
                            label = { Text(stringResource(R.string.baro_cal_mode_alt)) },
                            border = if (calMode == "ALT") androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            else androidx.compose.material3.AssistChipDefaults.assistChipBorder(enabled = currentPressureHpa != null),
                        )
                        androidx.compose.material3.AssistChip(
                            onClick = {
                                calMode = "QNH"
                                calInput = "%.1f".format(java.util.Locale.US, qnhHpa)
                                calError = ""
                            },
                            label = { Text(stringResource(R.string.baro_cal_mode_qnh)) },
                            border = if (calMode == "QNH") androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            else androidx.compose.material3.AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                    }
                    androidx.compose.material3.OutlinedTextField(
                        value = calInput,
                        onValueChange = {
                            calInput = it
                            calError = ""
                        },
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                        ),
                        label = {
                            Text(
                                if (calMode == "ALT") {
                                    stringResource(if (isImperial) R.string.baro_cal_input_ft else R.string.baro_cal_input_m)
                                } else stringResource(R.string.baro_cal_input_qnh),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (calError.isNotBlank()) {
                        Text(calError, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                    androidx.compose.material3.TextButton(
                        onClick = {
                            val std = BarometricAltimeterCalibrator.STANDARD_SEA_LEVEL_HPA
                            qnhHpa = std
                            com.gogogo.appgo.data.BarometricCalibrationStore.reset(context)
                            calDialogVisible = false
                        },
                    ) {
                        Text(stringResource(R.string.baro_cal_reset))
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        val parsed = calInput.trim().toDoubleOrNull()
                        val nextQnh = when {
                            parsed == null -> null
                            calMode == "ALT" && currentPressureHpa != null -> {
                                val meters = if (isImperial) parsed / 3.28084 else parsed
                                BarometricAltimeterCalibrator.seaLevelPressureFromKnownAltitude(currentPressureHpa.toDouble(), meters)
                            }
                            calMode == "QNH" && parsed in BarometricAltimeterCalibrator.MIN_VALID_QNH_HPA..BarometricAltimeterCalibrator.MAX_VALID_QNH_HPA -> parsed
                            else -> null
                        }
                        if (nextQnh == null) {
                            calError = resources.getString(R.string.baro_cal_error_invalid)
                        } else {
                            qnhHpa = nextQnh
                            com.gogogo.appgo.data.BarometricCalibrationStore.saveQnh(context, nextQnh)
                            calDialogVisible = false
                        }
                    },
                ) { Text(stringResource(R.string.baro_cal_apply)) }
            },
            dismissButton = {
                androidx.compose.material3.OutlinedButton(onClick = { calDialogVisible = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
internal fun CompassDial(
    azimuthDegree: Float,
    lockedBearingDeg: Float? = null,
    solarAzimuthDeg: Float? = null,
    targetAzimuthDeg: Float? = null,
    modifier: Modifier = Modifier,
) {
    val chartColors = rememberAppChartColors()
    val primaryColor = MaterialTheme.colorScheme.primary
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

            // Live astronomical sun marker on compass rim (instant magnetometer sanity check!)
            if (solarAzimuthDeg != null) {
                val sRad = Math.toRadians(solarAzimuthDeg.toDouble() - 90.0)
                val sunCenter = Offset(
                    center.x + (cos(sRad) * radius * 0.99f).toFloat(),
                    center.y + (sin(sRad) * radius * 0.99f).toFloat(),
                )
                drawCircle(color = sem.warn.copy(alpha = 0.28f), radius = 7.5.dp.toPx(), center = sunCenter)
                drawCircle(color = chartColors.dotHaloBg, radius = 4.8.dp.toPx(), center = sunCenter)
                drawCircle(color = sem.warn, radius = 3.4.dp.toPx(), center = sunCenter)
            }

            // Locked GPS target bearing marker (primary diamond beacon on rim)
            if (targetAzimuthDeg != null) {
                val tRad = Math.toRadians(targetAzimuthDeg.toDouble() - 90.0)
                val tx = center.x + (cos(tRad) * radius * 0.98f).toFloat()
                val ty = center.y + (sin(tRad) * radius * 0.98f).toFloat()
                rotate(degrees = targetAzimuthDeg, pivot = Offset(tx, ty)) {
                    val r = 5.5.dp.toPx()
                    val diamond = Path().apply {
                        moveTo(tx, ty - r)
                        lineTo(tx + r * 0.78f, ty)
                        lineTo(tx, ty + r)
                        lineTo(tx - r * 0.78f, ty)
                        close()
                    }
                    drawPath(diamond, color = chartColors.dotHaloBg, style = Stroke(width = 2.6.dp.toPx()))
                    drawPath(diamond, color = primaryColor)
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
internal fun LevelIndicator(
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
