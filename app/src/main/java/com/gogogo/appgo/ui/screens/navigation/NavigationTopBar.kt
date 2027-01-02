package com.gogogo.appgo.ui.screens.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.BRouterProfile
import com.gogogo.appgo.domain.navigation.NavSessionStatus
import com.gogogo.appgo.domain.navigation.NavigationSnapshot
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.common.MapOverlayPalette
import com.gogogo.appgo.ui.common.MapToolsCollapsiblePanel
import com.gogogo.appgo.ui.common.TrackMapBasemap
import com.gogogo.appgo.ui.common.azimuthDirection
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.theme.appSemanticColors

@Composable
internal fun NavigationTopOverlayBar(
    modifier: Modifier = Modifier,
    primaryProfiles: List<BRouterProfile>,
    selectedProfile: BRouterProfile,
    cachedRouteCount: Int,
    pickingNow: Boolean,
    mapToolsExpanded: Boolean,
    headingUpEnabled: Boolean,
    autoZoomEnabled: Boolean,
    selectedBasemap: TrackMapBasemap,
    hasRoute: Boolean,
    nav: NavigationSnapshot?,
    status: NavSessionStatus,
    sheetIsOpen: Boolean,
    unitSystem: UnitSystem,
    onSwitchProfile: (BRouterProfile) -> Unit,
    onToggleMapTools: () -> Unit,
    onCancelPicking: () -> Unit,
    onTogglePick: () -> Unit,
    onToggleHeadingUp: () -> Unit,
    onToggleAutoZoom: () -> Unit,
    onRecenter: () -> Unit,
    onSelectBasemap: (TrackMapBasemap) -> Unit,
    onOpenFullScreenNav: () -> Unit,
) {
    val sem = appSemanticColors()
    Column(
        modifier = modifier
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
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                primaryProfiles.forEach { profile ->
                    val active = selectedProfile == profile
                    val label = when (profile) {
                        BRouterProfile.CAR_FAST -> stringResource(R.string.nav_mode_drive)
                        BRouterProfile.FASTBIKE -> stringResource(R.string.nav_mode_bike)
                        else -> stringResource(R.string.nav_mode_hike)
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSwitchProfile(profile) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 6.dp),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                if (cachedRouteCount > 0) {
                    Text(
                        text = stringResource(R.string.nav_cache_count, cachedRouteCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val toggleBg = when {
                pickingNow -> sem.warn
                mapToolsExpanded -> MaterialTheme.colorScheme.primary
                else -> MapOverlayPalette.ContainerDark
            }
            val toggleRim = if (pickingNow || mapToolsExpanded) {
                MapOverlayPalette.RimActive
            } else {
                MapOverlayPalette.RimSubtle
            }
            val toggleText = when {
                pickingNow -> "${stringResource(R.string.nav_pick_map_on)} ▾"
                mapToolsExpanded -> "${stringResource(R.string.nav_map_options_close)} ▴"
                else -> "${stringResource(R.string.nav_map_options)} ▾"
            }
            Surface(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable {
                        if (pickingNow && !mapToolsExpanded) onCancelPicking() else onToggleMapTools()
                    },
                shape = RoundedCornerShape(999.dp),
                color = toggleBg,
                border = BorderStroke(if (pickingNow || mapToolsExpanded) 1.25.dp else 1.dp, toggleRim),
                shadowElevation = 4.dp,
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                    Text(
                        text = toggleText,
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
                pickingNow = pickingNow,
                headingUpEnabled = headingUpEnabled,
                autoZoomEnabled = autoZoomEnabled,
                selectedBasemap = selectedBasemap,
                warnColor = sem.warn,
                onTogglePick = onTogglePick,
                onToggleHeadingUp = onToggleHeadingUp,
                onToggleAutoZoom = onToggleAutoZoom,
                onRecenter = onRecenter,
                onSelectBasemap = onSelectBasemap,
            )
        }

        if (hasRoute && nav != null && status != NavSessionStatus.IDLE && !sheetIsOpen) {
            val isOff = status == NavSessionStatus.OFF_ROUTE
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenFullScreenNav),
                shape = RoundedCornerShape(12.dp),
                color = if (isOff) sem.danger
                else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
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
                        text = if (isOff) {
                            stringResource(
                                R.string.nav_hud_off_route,
                                formatDistance(nav.offRouteDistanceMeters ?: 0.0, unitSystem),
                                nav.bearingToTargetDeg?.let { azimuthDirection(it) } ?: "--",
                            )
                        } else {
                            stringResource(
                                R.string.nav_hud_next_turn,
                                formatDistance(nav.distanceToNextManeuverMeters ?: 0.0, unitSystem),
                                nav.nextManeuver?.instruction ?: stringResource(R.string.nav_hud_continue),
                            )
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isOff) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.nav_open_fullscreen),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isOff) Color.White else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
        if (pickingNow) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xE692400E),
                border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                shadowElevation = 3.dp,
            ) {
                Text(
                    stringResource(R.string.nav_pick_map_hint),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
    }
}
