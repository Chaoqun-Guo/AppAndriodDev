package com.gogogo.appgo.ui.screens.panel

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.common.formatMps

@Composable
internal fun DataPanelCoordinateStrip(
    uiState: AppUiState,
    currentLatLon: Pair<Double, Double>?,
    dmsText: String,
    utmText: String,
    localizedAltSource: String,
    copiedNotice: String,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onCopy: (String, String) -> Unit,
) {
    val resources = LocalResources.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggleExpanded)
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val displayPressureHpa = uiState.currentPressureHpa ?: uiState.weather.pressureHpa
        val pressureLabel = displayPressureHpa?.let { "${"%.1f".format(it)} hPa" } ?: "--"
        val isImpHero = uiState.settings.unitSystem == UnitSystem.IMPERIAL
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
            text = stringResource(if (expanded) R.string.panel_grid_hide else R.string.panel_grid_show),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
    }

    AnimatedVisibility(
        visible = expanded,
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
                val isImpSpeed = uiState.settings.unitSystem == UnitSystem.IMPERIAL
                CompactInfoBox(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.panel_ground_speed),
                    value = if (isImpSpeed) "${"%.1f".format(uiState.currentSpeedMps * 2.23694)} mph"
                    else "${"%.1f".format(uiState.currentSpeedMps * 3.6)} km/h",
                    sub = formatMps(uiState.currentSpeedMps, uiState.settings.unitSystem),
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
                            onCopy(
                                resources.getString(R.string.panel_copy_dd),
                                "${"%.6f".format(currentLatLon.first)}, ${"%.6f".format(currentLatLon.second)}",
                            )
                        },
                    ) { Text("DD", style = MaterialTheme.typography.labelMedium) }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        contentPadding = compact,
                        onClick = { onCopy(resources.getString(R.string.panel_copy_dms), dmsText) },
                    ) { Text("DMS", style = MaterialTheme.typography.labelMedium) }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        contentPadding = compact,
                        onClick = { onCopy(resources.getString(R.string.panel_copy_utm), utmText) },
                    ) { Text("UTM", style = MaterialTheme.typography.labelMedium) }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        contentPadding = compact,
                        onClick = {
                            val osm = "https://www.openstreetmap.org/?mlat=${"%.6f".format(currentLatLon.first)}&mlon=${"%.6f".format(currentLatLon.second)}#map=15/${"%.5f".format(currentLatLon.first)}/${"%.5f".format(currentLatLon.second)}"
                            val altText = formatAltitude(uiState.currentAltitude, uiState.settings.unitSystem)
                            onCopy(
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
