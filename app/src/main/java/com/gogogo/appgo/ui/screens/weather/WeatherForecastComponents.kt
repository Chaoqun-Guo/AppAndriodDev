package com.gogogo.appgo.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.weather.MoonPhaseCalculator
import com.gogogo.appgo.domain.weather.OutdoorWeatherAdvisory
import com.gogogo.appgo.model.WeatherDailyForecast
import com.gogogo.appgo.ui.common.azimuthDirection
import com.gogogo.appgo.ui.common.rememberAppChartColors
import com.gogogo.appgo.ui.theme.appSemanticColors
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun WxAdvisoryBanner(advice: OutdoorWeatherAdvisory) {
    val isZh = isZhLocale(androidx.compose.ui.platform.LocalContext.current)
    val locAdvice = localizeAdvisory(advice, isZh)
    val sem = appSemanticColors()
    val (bg, fg, tag) = when (advice.level) {
        "DANGER" -> Triple(sem.dangerBg, sem.danger, stringResource(R.string.wx_sev_danger))
        "WARN" -> Triple(sem.warnBg, sem.warn, stringResource(R.string.wx_sev_warn))
        else -> Triple(sem.safeBg, sem.safe, stringResource(R.string.wx_sev_safe))
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Surface(shape = RoundedCornerShape(6.dp), color = fg) {
                Text(
                    tag,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(locAdvice.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = fg)
                Text(locAdvice.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
internal fun WxSeverityTile(
    modifier: Modifier,
    label: String,
    value: String,
    severity: WxSeverity,
) {
    val sem = appSemanticColors()
    val sevFg = severity.fg()
    val sevLabel = when (severity) {
        WxSeverity.SAFE -> stringResource(R.string.wx_sev_safe)
        WxSeverity.COOL -> stringResource(R.string.wx_sev_cool)
        WxSeverity.WARN -> stringResource(R.string.wx_sev_warn)
        WxSeverity.DANGER -> stringResource(R.string.wx_sev_danger)
        WxSeverity.UNKNOWN -> "--"
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(severity.bg())
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = sevFg, maxLines = 1)
        Text(sevLabel, style = MaterialTheme.typography.labelSmall, color = sevFg)
    }
}

@Composable
internal fun WxDetailCell(
    modifier: Modifier,
    label: String,
    value: String,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

internal fun formatForecastDateLabel(dateText: String): Pair<String, String> {
    return runCatching {
        val date = LocalDate.parse(dateText)
        val today = LocalDate.now()
        val isZh = Locale.getDefault().language.startsWith("zh")
        val dayName = when (date) {
            today -> if (isZh) "今天" else "Today"
            today.plusDays(1) -> if (isZh) "明天" else "Tomorrow"
            today.plusDays(2) -> if (isZh) "后天" else date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
            else -> date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
        }
        dayName to "${"%02d".format(date.monthValue)}-${"%02d".format(date.dayOfMonth)}"
    }.getOrElse {
        dateText.removePrefix("2026-").removePrefix("2025-") to ""
    }
}

internal fun formatDaylightSeconds(seconds: Float?): String? {
    val s = seconds ?: return null
    if (!s.isFinite() || s <= 0f) return null
    val totalMin = (s / 60f).roundToInt()
    val h = totalMin / 60
    val m = totalMin % 60
    return "${h}h ${m}m"
}

internal fun buildDailyOutdoorAdvice(
    day: WeatherDailyForecast,
    unitSystem: com.gogogo.appgo.model.UnitSystem = com.gogogo.appgo.model.UnitSystem.METRIC,
): OutdoorWeatherAdvisory {
    val rainProb = day.precipProbabilityPercent ?: 0
    return when {
        day.windSpeedMs >= 10.8f || day.windGustMs >= 15f ->
            OutdoorWeatherAdvisory("DANGER", "强风警示", "当日最大阵风可达 ${com.gogogo.appgo.ui.common.formatWindSpeed(day.windGustMs, unitSystem)}，高海拔垭口注意失温与侧风风险。")
        day.precipitationMm >= 15f ->
            OutdoorWeatherAdvisory("DANGER", "强降水风险", "预计累计降水 ${"%.1f".format(day.precipitationMm)} mm，请避免溪谷露营与涉水路线。")
        rainProb >= 60 || day.precipitationMm >= 3f ->
            OutdoorWeatherAdvisory("WARN", "注意降雨", "降水概率 $rainProb%，累计约 ${"%.1f".format(day.precipitationMm)} mm，备好防雨装备。")
        day.minTempC.isFinite() && day.minTempC <= 0f ->
            OutdoorWeatherAdvisory("WARN", "低温结冰", "最低温 ${com.gogogo.appgo.ui.common.formatTemperature(day.minTempC, unitSystem)}，早晚山路可能结冰，注意防滑与保暖。")
        (day.uvIndexMax ?: 0f) >= 7f ->
            OutdoorWeatherAdvisory("WARN", "强紫外线", "紫外线峰值 ${"%.1f".format(day.uvIndexMax)}，做好防晒与补水。")
        else ->
            OutdoorWeatherAdvisory("SAFE", "适宜户外", "当日气象条件整体平稳，出行前请留意实时临近预报。")
    }
}

@Composable
internal fun WxForecastRow(
    day: WeatherDailyForecast,
    globalMinT: Float,
    globalMaxT: Float,
    unitSystem: com.gogogo.appgo.model.UnitSystem = com.gogogo.appgo.model.UnitSystem.METRIC,
    onClick: () -> Unit,
) {
    val sem = appSemanticColors()
    val worst = listOf(
        wxRainSeverity(day.precipitationMm),
        wxWindSeverity(day.windSpeedMs),
        wxTempSeverity(day.minTempC.takeIf { it.isFinite() } ?: day.maxTempC.takeIf { it.isFinite() }),
        wxUvSeverity(day.uvIndexMax),
    ).filter { it != WxSeverity.UNKNOWN }.maxByOrNull { it.ordinal } ?: WxSeverity.SAFE
    val (dayLabel, shortDate) = formatForecastDateLabel(day.dateText)
    val span = (globalMaxT - globalMinT).coerceAtLeast(1f)
    val startFrac = if (day.minTempC.isFinite()) ((day.minTempC - globalMinT) / span).coerceIn(0f, 1f) else 0f
    val endFrac = if (day.maxTempC.isFinite()) ((day.maxTempC - globalMinT) / span).coerceIn(startFrac, 1f) else 1f
    val daylightText = formatDaylightSeconds(day.daylightDurationSeconds)
        ?: computeDaylightDuration(day.sunriseTimeText, day.sunsetTimeText)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Top line: day + condition + rain + proportional 7-day temp bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .height(26.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(worst.fg()),
                )
                Text(wxEmoji(day.weatherLabel), style = MaterialTheme.typography.titleMedium)
                Column(modifier = Modifier.width(68.dp)) {
                    Text(
                        text = if (shortDate.isNotBlank()) "$dayLabel $shortDate" else dayLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    val rowIsZh = isZhLocale(androidx.compose.ui.platform.LocalContext.current)
                    Text(
                        localizeWxLabel(day.weatherLabel, rowIsZh),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Column(
                    modifier = Modifier.width(42.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val rp = day.precipProbabilityPercent
                    Text(
                        text = rp?.let { "💧$it%" } ?: "💧--",
                        style = MaterialTheme.typography.labelSmall,
                        color = if ((rp ?: 0) >= 40) sem.cool else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    if (day.precipitationMm > 0.05f) {
                        Text(
                            "${"%.1f".format(day.precipitationMm)}mm",
                            style = MaterialTheme.typography.labelSmall,
                            color = sem.cool,
                            maxLines = 1,
                        )
                    }
                }
                // Proportional 7-day temperature bar
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (day.minTempC.isFinite()) {
                            com.gogogo.appgo.ui.common.formatTemperature(day.minTempC, unitSystem, 0).removeSuffix("C").removeSuffix("F")
                        } else "--",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = sem.cool,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.width(34.dp),
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                        ) {
                            val barWidthFrac = (endFrac - startFrac).coerceAtLeast(0.08f)
                            androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                val startOffset = maxWidth * startFrac
                                val barW = (maxWidth * barWidthFrac).coerceAtLeast(6.dp)
                                Box(
                                    modifier = Modifier
                                        .offset(x = startOffset)
                                        .width(barW)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(sem.cool, worst.fg()),
                                            ),
                                        ),
                                )
                            }
                        }
                    }
                    Text(
                        text = if (day.maxTempC.isFinite()) {
                            com.gogogo.appgo.ui.common.formatTemperature(day.maxTempC, unitSystem, 0).removeSuffix("C").removeSuffix("F")
                        } else "--",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = worst.fg(),
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        modifier = Modifier.width(30.dp),
                    )
                }
                Text("›", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Bottom micro-line: Wind + UV + Sunrise/Sunset/Daylight — aligned with main weather details!
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.wx_f_wind_gust, com.gogogo.appgo.ui.common.formatWindSpeed(day.windSpeedMs, unitSystem)) +
                        if (day.windGustMs > 0f) {
                            stringResource(
                                R.string.wx_f_gust_short,
                                com.gogogo.appgo.ui.common.formatWindSpeed(day.windGustMs, unitSystem).substringBefore(" "),
                            )
                        } else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = wxWindSeverity(day.windSpeedMs).fg(),
                    maxLines = 1,
                )
                Text(
                    text = "UV ${day.uvIndexMax?.let { "%.1f".format(it) } ?: "--"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = wxUvSeverity(day.uvIndexMax).fg(),
                    maxLines = 1,
                )
                Text(
                    text = "🌅 ${day.sunriseTimeText}–${day.sunsetTimeText} · $daylightText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun WxForecastDetailDialog(
    day: WeatherDailyForecast,
    unitSystem: com.gogogo.appgo.model.UnitSystem = com.gogogo.appgo.model.UnitSystem.METRIC,
    onDismiss: () -> Unit,
) {
    val (dayLabel, shortDate) = formatForecastDateLabel(day.dateText)
    val daylight = formatDaylightSeconds(day.daylightDurationSeconds)
        ?: computeDaylightDuration(day.sunriseTimeText, day.sunsetTimeText)
    val sunshine = formatDaylightSeconds(day.sunshineDurationSeconds) ?: "--"
    val golden = MoonPhaseCalculator.formatGoldenHourWindow(day.sunriseTimeText, day.sunsetTimeText)
    val dayMillis = remember(day.dateText) {
        runCatching {
            LocalDate.parse(day.dateText).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrDefault(System.currentTimeMillis())
    }
    val moonInfo = remember(dayMillis) { MoonPhaseCalculator.compute(dayMillis) }
    val advice = remember(day, unitSystem) { buildDailyOutdoorAdvice(day, unitSystem) }
    val cellBg = rememberAppChartColors().surface

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(wxEmoji(day.weatherLabel), style = MaterialTheme.typography.headlineSmall)
                Column {
                    Text(
                        "$dayLabel · ${if (shortDate.isNotBlank()) shortDate else day.dateText}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    val dlgIsZh = isZhLocale(androidx.compose.ui.platform.LocalContext.current)
                    Text(
                        "${localizeWxLabel(day.weatherLabel, dlgIsZh)} · ${
                            if (day.minTempC.isFinite()) com.gogogo.appgo.ui.common.formatTemperature(day.minTempC, unitSystem).removeSuffix("C").removeSuffix("F") else "--"
                        } ~ ${
                            if (day.maxTempC.isFinite()) com.gogogo.appgo.ui.common.formatTemperature(day.maxTempC, unitSystem) else "--"
                        }",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Cohesive outdoor advisory banner matching the main weather screen
                WxAdvisoryBanner(advice = advice)

                // 4-tile severity summary matching top dashboard
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WxSeverityTile(
                        Modifier.weight(1f),
                        stringResource(R.string.wx_f_min_temp),
                        if (day.minTempC.isFinite()) com.gogogo.appgo.ui.common.formatTemperature(day.minTempC, unitSystem, 0) else "--",
                        wxTempSeverity(day.minTempC.takeIf { it.isFinite() }),
                    )
                    WxSeverityTile(
                        Modifier.weight(1f),
                        stringResource(R.string.wx_tile_precip),
                        "${"%.1f".format(day.precipitationMm)}mm",
                        wxRainSeverity(day.precipitationMm),
                    )
                    WxSeverityTile(
                        Modifier.weight(1f),
                        stringResource(R.string.wx_tile_wind),
                        com.gogogo.appgo.ui.common.formatWindSpeed(day.windSpeedMs, unitSystem),
                        wxWindSeverity(day.windSpeedMs),
                    )
                    WxSeverityTile(
                        Modifier.weight(1f),
                        stringResource(R.string.wx_f_uv_peak),
                        day.uvIndexMax?.let { "%.1f".format(it) } ?: "--",
                        wxUvSeverity(day.uvIndexMax),
                    )
                }

                // Detailed meteorology grid matching "详细气象与日照"
                Text(
                    stringResource(R.string.wx_f_details_header),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val feelsRange = if (day.apparentTempMinC != null && day.apparentTempMaxC != null) {
                        "${com.gogogo.appgo.ui.common.formatTemperature(day.apparentTempMinC, unitSystem, 0).removeSuffix("C").removeSuffix("F")}~${com.gogogo.appgo.ui.common.formatTemperature(day.apparentTempMaxC, unitSystem, 0)}"
                    } else "--"
                    WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_f_feels_range), feelsRange, cellBg)
                    WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_f_precip_prob), day.precipProbabilityPercent?.let { "$it%" } ?: "--", cellBg)
                    WxDetailCell(
                        Modifier.weight(1f),
                        stringResource(R.string.wx_f_precip_hrs),
                        day.precipitationHours?.let { "${"%.1f".format(it)} h" } ?: "--",
                        cellBg,
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_f_max_gust), com.gogogo.appgo.ui.common.formatWindSpeed(day.windGustMs, unitSystem), cellBg)
                    WxDetailCell(
                        Modifier.weight(1f),
                        stringResource(R.string.wx_f_dom_wind),
                        day.windDirectionDegree?.let { "$it° ${azimuthDirection(it.toFloat())}" } ?: "--",
                        cellBg,
                    )
                    WxDetailCell(
                        Modifier.weight(1f),
                        stringResource(R.string.wx_f_vis_ref),
                        com.gogogo.appgo.ui.common.formatDistance(day.visibilityKm.toDouble() * 1000.0, unitSystem),
                        cellBg,
                    )
                }

                // Daylight & Moon section matching "详细气象与日照"
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Text(
                    stringResource(R.string.wx_f_sun_moon_header),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_lbl_sunrise), day.sunriseTimeText, cellBg)
                    WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_lbl_sunset), day.sunsetTimeText, cellBg)
                    WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_lbl_daylight), daylight, cellBg)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_f_sunshine), sunshine, cellBg)
                    WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_lbl_golden_am), golden?.first ?: "--", cellBg)
                    WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_lbl_golden_pm), golden?.second ?: "--", cellBg)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_lbl_moon), "${moonInfo.emoji} ${moonInfo.phaseName} ${moonInfo.illuminationPercent}%", cellBg)
                    WxDetailCell(Modifier.weight(1f), stringResource(R.string.wx_f_date), day.dateText, cellBg)
                }
                Text(
                    stringResource(R.string.wx_night_ref, moonInfo.nightHikeHint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text(stringResource(R.string.weather_close)) }
        },
    )
}
