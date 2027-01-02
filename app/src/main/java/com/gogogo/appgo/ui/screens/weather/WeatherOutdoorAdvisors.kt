package com.gogogo.appgo.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.weather.BaseLayerKind
import com.gogogo.appgo.domain.weather.DaylightWindowCalculator
import com.gogogo.appgo.domain.weather.HikeIntensity
import com.gogogo.appgo.domain.weather.HikingLayerAdvisor
import com.gogogo.appgo.domain.weather.LayerAccessoryKind
import com.gogogo.appgo.domain.weather.LayerComfortBand
import com.gogogo.appgo.domain.weather.MidLayerKind
import com.gogogo.appgo.domain.weather.MountainLapseEstimator
import com.gogogo.appgo.domain.weather.ShellLayerKind
import com.gogogo.appgo.domain.weather.SummitColdRisk
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.model.WeatherSnapshot
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import com.gogogo.appgo.ui.common.formatTemperature
import com.gogogo.appgo.ui.common.formatWindSpeed
import com.gogogo.appgo.ui.theme.appSemanticColors

/**
 * Offline Summit Temperature & Wind-Chill Estimator section embedded inside Detailed Meteorology.
 */
@Composable
internal fun SummitConditionsSection(
    baseTempC: Float,
    baseWindMs: Float?,
    unitSystem: UnitSystem,
) {
    var summitGainMeters by rememberSaveable { mutableStateOf(500) }
    val sem = appSemanticColors()
    val est = remember(baseTempC, baseWindMs, summitGainMeters) {
        MountainLapseEstimator.estimate(
            baseTempC = baseTempC,
            baseWindMs = baseWindMs ?: 0f,
            elevationGainMeters = summitGainMeters,
        )
    }
    val (riskRes, riskFg, riskBg) = when (est.risk) {
        SummitColdRisk.SAFE -> Triple(R.string.summit_risk_safe, sem.safe, sem.safeBg)
        SummitColdRisk.COOL -> Triple(R.string.summit_risk_cool, sem.cool, sem.coolBg)
        SummitColdRisk.WARN -> Triple(R.string.summit_risk_warn, sem.warn, sem.warnBg)
        SummitColdRisk.DANGER -> Triple(R.string.summit_risk_danger, sem.danger, sem.dangerBg)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.summit_title),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Surface(shape = RoundedCornerShape(6.dp), color = riskBg) {
            Text(
                stringResource(riskRes),
                style = MaterialTheme.typography.labelSmall,
                color = riskFg,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
    val isImp = unitSystem == UnitSystem.IMPERIAL
    val gainOptions = if (isImp) {
        listOf(305 to "+1000ft", 457 to "+1500ft", 914 to "+3000ft", 1524 to "+5000ft")
    } else {
        listOf(300 to "+300m", 500 to "+500m", 1000 to "+1000m", 1500 to "+1500m")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        gainOptions.forEach { (meters, label) ->
            val selected = summitGainMeters == meters
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { summitGainMeters = meters },
                shape = RoundedCornerShape(8.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        WxDetailCell(Modifier.weight(1f), stringResource(R.string.summit_temp_lbl), formatTemperature(est.estimatedTempC, unitSystem))
        WxDetailCell(Modifier.weight(1f), stringResource(R.string.summit_chill_lbl), formatTemperature(est.windChillC, unitSystem))
        WxDetailCell(Modifier.weight(1f), stringResource(R.string.summit_wind_lbl), formatWindSpeed(est.estimatedWindMs, unitSystem))
    }
    Text(
        stringResource(R.string.summit_note),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Offline Golden Hour / Blue Hour / Headlamp Cutoff section embedded inside Detailed Meteorology.
 */
@Composable
internal fun DaylightWindowSection(latitude: Double, longitude: Double) {
    val daylightWin = remember(latitude, longitude) {
        DaylightWindowCalculator.compute(latitudeDeg = latitude, longitudeDeg = longitude)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.daylight_win_title),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            stringResource(R.string.daylight_win_total, daylightWin.daylightMinutes / 60, daylightWin.daylightMinutes % 60),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    com.gogogo.appgo.ui.common.DaylightTimelineBar(window = daylightWin)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        WxDetailCell(Modifier.weight(1f), stringResource(R.string.daylight_dawn_lbl), daylightWin.formatClock(daylightWin.civilDawnMillis))
        WxDetailCell(
            Modifier.weight(1f),
            stringResource(R.string.daylight_golden_am_lbl),
            "${daylightWin.formatClock(daylightWin.sunriseMillis)}–${daylightWin.formatClock(daylightWin.morningGoldenEndMillis)}",
        )
        WxDetailCell(
            Modifier.weight(1f),
            stringResource(R.string.daylight_noon_lbl),
            "${daylightWin.formatClock(daylightWin.solarNoonMillis)} (${"%.0f".format(daylightWin.solarNoonElevationDeg)}°)",
        )
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        WxDetailCell(
            Modifier.weight(1f),
            stringResource(R.string.daylight_golden_pm_lbl),
            "${daylightWin.formatClock(daylightWin.eveningGoldenStartMillis)}–${daylightWin.formatClock(daylightWin.sunsetMillis)}",
        )
        WxDetailCell(Modifier.weight(1f), stringResource(R.string.daylight_dusk_lbl), daylightWin.formatClock(daylightWin.civilDuskMillis))
    }
    Text(
        stringResource(R.string.daylight_win_note),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Collapsible offline hiking 3-layer clothing & accessories advisor card.
 */
@Composable
internal fun HikingLayeringAdvisorCard(
    snapshot: WeatherSnapshot,
    unitSystem: UnitSystem,
) {
    val tempC = snapshot.temperatureC ?: return
    var layerIntensity by rememberSaveable { mutableStateOf(HikeIntensity.MODERATE.name) }
    var layerExpanded by rememberSaveable { mutableStateOf(false) }
    val localCtx = LocalContext.current
    val localRes = androidx.compose.ui.platform.LocalResources.current
    val currentIntensity = HikeIntensity.entries.firstOrNull { it.name == layerIntensity } ?: HikeIntensity.MODERATE
    val plan = remember(snapshot, currentIntensity) {
        HikingLayerAdvisor.recommend(
            tempC = tempC,
            feelsLikeC = snapshot.feelsLikeC,
            windMs = snapshot.windSpeedMs ?: 0f,
            precipMm = snapshot.precipitationMm ?: 0f,
            uvIndex = snapshot.uvIndex,
            intensity = currentIntensity,
        )
    }
    val sem = appSemanticColors()
    val (bandRes, bandFg, bandBg) = when (plan.band) {
        LayerComfortBand.EXTREME_COLD -> Triple(R.string.layer_band_extreme_cold, sem.danger, sem.dangerBg)
        LayerComfortBand.COLD -> Triple(R.string.layer_band_cold, sem.cool, sem.coolBg)
        LayerComfortBand.COOL -> Triple(R.string.layer_band_cool, sem.safe, sem.safeBg)
        LayerComfortBand.MILD -> Triple(R.string.layer_band_mild, sem.safe, sem.safeBg)
        LayerComfortBand.WARM -> Triple(R.string.layer_band_warm, sem.warn, sem.warnBg)
    }
    val baseRes = when (plan.base) {
        BaseLayerKind.HEAVY_MERINO -> R.string.layer_base_heavy
        BaseLayerKind.MIDWEIGHT_SYNTHETIC -> R.string.layer_base_mid
        BaseLayerKind.LIGHT_WICKING_TEE -> R.string.layer_base_light
    }
    val midRes = when (plan.mid) {
        MidLayerKind.DOWN_OR_THICK_INSULATION -> R.string.layer_mid_down
        MidLayerKind.GRID_FLEECE -> R.string.layer_mid_fleece
        MidLayerKind.LIGHT_PULLOVER_PACKED -> R.string.layer_mid_light
        MidLayerKind.NONE_NEEDED -> R.string.layer_none
    }
    val shellRes = when (plan.shell) {
        ShellLayerKind.WATERPROOF_HARDSHELL -> R.string.layer_shell_hard
        ShellLayerKind.WIND_SHELL -> R.string.layer_shell_wind
        ShellLayerKind.PACK_LIGHT_SHELL -> R.string.layer_shell_pack
        ShellLayerKind.NONE_NEEDED -> R.string.layer_none
    }
    CollapsibleSectionCard(
        title = stringResource(R.string.layer_title),
        subtitle = stringResource(R.string.layer_subtitle, stringResource(bandRes), stringResource(baseRes)),
        expanded = layerExpanded,
        onToggle = { layerExpanded = !layerExpanded },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    HikeIntensity.EASY to R.string.layer_int_easy,
                    HikeIntensity.MODERATE to R.string.layer_int_mod,
                    HikeIntensity.STRENUOUS to R.string.layer_int_hard,
                ).forEach { (item, labelRes) ->
                    val selected = currentIntensity == item
                    AssistChip(
                        onClick = { layerIntensity = item.name },
                        label = { Text(stringResource(labelRes), style = MaterialTheme.typography.labelSmall) },
                        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        else AssistChipDefaults.assistChipBorder(enabled = true),
                    )
                }
            }
            Surface(shape = RoundedCornerShape(6.dp), color = bandBg) {
                Text(
                    stringResource(bandRes),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = bandFg,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WxDetailCell(Modifier.weight(1f), stringResource(R.string.layer_slot_base), stringResource(baseRes))
            WxDetailCell(Modifier.weight(1f), stringResource(R.string.layer_slot_mid), stringResource(midRes))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WxDetailCell(Modifier.weight(1f), stringResource(R.string.layer_slot_shell), stringResource(shellRes))
            val accText = if (plan.accessories.isEmpty()) {
                stringResource(R.string.layer_none)
            } else {
                plan.accessories.joinToString(" · ") { acc ->
                    localRes.getString(
                        when (acc) {
                            LayerAccessoryKind.BEANIE_GLOVES_BUFF -> R.string.layer_acc_winter
                            LayerAccessoryKind.LIGHT_GLOVES_BEANIE -> R.string.layer_acc_cold
                            LayerAccessoryKind.SUN_HAT_SPF_SHADES -> R.string.layer_acc_sun
                            LayerAccessoryKind.THERMOS_HOT_WATER -> R.string.layer_acc_thermos
                            LayerAccessoryKind.EXTRA_ELECTROLYTES -> R.string.layer_acc_water
                        }
                    )
                }
            }
            WxDetailCell(Modifier.weight(1f), stringResource(R.string.layer_slot_acc), accText)
        }
        Text(
            stringResource(R.string.layer_note, formatTemperature(plan.effectiveTempC, unitSystem)),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
