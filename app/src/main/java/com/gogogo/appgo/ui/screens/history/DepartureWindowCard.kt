package com.gogogo.appgo.ui.screens.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.planning.DepartureRisk
import com.gogogo.appgo.domain.planning.DepartureWindowPlanner
import com.gogogo.appgo.domain.planning.DepartureWindowResult
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import com.gogogo.appgo.ui.common.formatTemperature
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlin.math.roundToInt

/**
 * Collapsible offline departure-window simulator computing Naismith ETA, sunset margin,
 * lapse-rate summit temperature, and recommended latest safe departure time.
 */
@Composable
internal fun DepartureWindowCard(
    distanceMeters: Double,
    elevationGainMeters: Double,
    minElevationMeters: Double?,
    maxElevationMeters: Double?,
    ambientTempC: Float?,
    sunsetTimeText: String?,
    unitSystem: UnitSystem,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
) {
    val sem = appSemanticColors()
    var departureHour by remember { mutableFloatStateOf(7.5f) }
    val departureMin = ((departureHour * 60f) / 30f).roundToInt() * 30
    val result = remember(distanceMeters, elevationGainMeters, departureMin, sunsetTimeText, ambientTempC, minElevationMeters, maxElevationMeters) {
        DepartureWindowPlanner.evaluate(
            distanceMeters = distanceMeters,
            elevationGainMeters = elevationGainMeters,
            departureMinutes = departureMin,
            sunriseClock = null,
            sunsetClock = sunsetTimeText,
            baseTempC = ambientTempC,
            baseElevationMeters = minElevationMeters,
            maxElevationMeters = maxElevationMeters,
        )
    }

    val (riskFg, riskBg, riskLabel) = when (result.risk) {
        DepartureRisk.SAFE -> Triple(sem.safe, sem.safeBg, stringResource(R.string.dep_risk_safe))
        DepartureRisk.TIGHT -> Triple(sem.warn, sem.warnBg, stringResource(R.string.dep_risk_tight))
        DepartureRisk.NIGHT -> Triple(sem.danger, sem.dangerBg, stringResource(R.string.dep_risk_night))
    }

    val sub = stringResource(
        R.string.dep_card_subtitle,
        result.departureClock,
        result.etaClock,
        riskLabel,
    )

    CollapsibleSectionCard(
        title = stringResource(R.string.dep_card_title),
        subtitle = sub,
        expanded = expanded,
        onToggle = onToggleExpanded,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.dep_start_label, result.departureClock),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Surface(shape = RoundedCornerShape(8.dp), color = riskBg) {
                    Text(
                        text = riskLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = riskFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Slider(
                value = departureHour,
                onValueChange = { departureHour = it },
                valueRange = 4f..17f,
                steps = 25,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatChipBox(
                    Modifier.weight(1f),
                    stringResource(R.string.dep_dur_lbl),
                    "${result.estimatedDurationMinutes / 60}h ${result.estimatedDurationMinutes % 60}m",
                )
                StatChipBox(
                    Modifier.weight(1f),
                    stringResource(R.string.dep_eta_lbl),
                    result.etaClock,
                )
                StatChipBox(
                    Modifier.weight(1f),
                    stringResource(R.string.dep_margin_lbl),
                    result.sunsetMarginMinutes?.let {
                        if (it >= 0) "+${it}m" else "${it}m"
                    } ?: "--",
                )
            }
            val summitT = result.summitTempC
            if (summitT != null) {
                Text(
                    text = stringResource(R.string.dep_summit_temp, formatTemperature(summitT, unitSystem)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            result.recommendedDepartureMinutes?.let { recMin ->
                val recClock = DepartureWindowResult.formatClock(recMin)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.dep_rec_label, recClock),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedButton(
                        onClick = { departureHour = (recMin / 60f).coerceIn(4f, 17f) },
                    ) {
                        Text(stringResource(R.string.dep_apply_rec), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChipBox(modifier: Modifier, label: String, value: String) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
