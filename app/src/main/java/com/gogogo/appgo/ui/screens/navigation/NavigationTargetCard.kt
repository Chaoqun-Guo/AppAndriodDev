package com.gogogo.appgo.ui.screens.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.navigation.NavTarget
import com.gogogo.appgo.domain.navigation.TargetGuidanceCalculator
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.common.azimuthDirection
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.theme.appSemanticColors
import java.util.Locale

@Composable
internal fun SelectedTargetSummaryCard(
    target: NavTarget,
    currentLatLon: Pair<Double, Double>?,
    currentSpeedMps: Double,
    unitSystem: UnitSystem,
    routingBusy: Boolean,
    selectedModeLabel: String,
    canTrackBack: Boolean,
    onSaveFavorite: (String) -> Unit,
    onClearTarget: () -> Unit,
    onStartRoute: () -> Unit,
    onStartTrackBack: () -> Unit,
) {
    val sem = appSemanticColors()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val label = target.name.ifBlank { String.format(Locale.US, "%.4f, %.4f", target.latitude, target.longitude) }
            val distTxt = currentLatLon?.let { (lat, lon) ->
                val g = TargetGuidanceCalculator.compute(lat, lon, target, currentSpeedMps)
                " · ${formatDistance(g.distanceMeters, unitSystem)} · ${g.bearingDeg.toInt()}°${azimuthDirection(g.bearingDeg)}"
            } ?: ""
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "◆ $label$distTxt",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "★ ${stringResource(R.string.nav_fav_save_btn)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = sem.warn,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSaveFavorite(label) }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Text(
                    text = stringResource(R.string.nav_dest_btn_clear),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onClearTarget)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !routingBusy,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    onClick = onStartRoute,
                ) {
                    Text(
                        stringResource(
                            if (routingBusy) R.string.map_snap_trail_loading else R.string.nav_dest_btn_start_mode,
                            selectedModeLabel,
                        ),
                        maxLines = 1,
                    )
                }
                if (canTrackBack) {
                    OutlinedButton(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        onClick = onStartTrackBack,
                    ) {
                        Text(stringResource(R.string.nav_action_trackback), maxLines = 1)
                    }
                }
            }
        }
    }
}
