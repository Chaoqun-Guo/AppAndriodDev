package com.gogogo.appgo.ui.screens.navigation

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.GpxTrackDetail
import com.gogogo.appgo.domain.navigation.TrackColorGrader
import com.gogogo.appgo.domain.navigation.TrackColorMode
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.screens.history.GpxElevationChart
import com.gogogo.appgo.ui.screens.history.RouteCheckpointCard
import com.gogogo.appgo.ui.screens.history.TrackColorModeBar

/**
 * Collapsible route elevation/coloring profile and checkpoint supply planner section
 * shared inside NavigationScreen's expandable bottom sheet.
 */
@Composable
internal fun NavigationProfileSection(
    previewPoints: List<GpsTrackPoint>,
    referenceWaypoints: List<GpsWaypoint>,
    referenceFileName: String?,
    unitSystem: UnitSystem,
    ambientTempC: Float?,
    sunsetTimeText: String?,
    navColorMode: TrackColorMode,
    navProfileExpanded: Boolean,
    navCheckpointExpanded: Boolean,
    navCursorActive: Boolean,
    navCursorFraction: Float,
    onSelectColorMode: (TrackColorMode) -> Unit,
    onToggleProfileExpanded: () -> Unit,
    onToggleCheckpointExpanded: () -> Unit,
    onScrubFraction: (Float) -> Unit,
) {
    val navAvailModes = remember(previewPoints) { TrackColorGrader.availableModes(previewPoints) }
    val effectiveNavColorMode = if (navColorMode in navAvailModes) navColorMode else TrackColorMode.SOLID
    val navEleRange = remember(previewPoints) { TrackColorGrader.elevationRange(previewPoints) }

    if (navAvailModes.size > 1) {
        CollapsibleSectionCard(
            title = stringResource(R.string.nav_profile_title),
            subtitle = if (navEleRange != null) {
                "${formatAltitude(navEleRange.first, unitSystem)} ~ ${formatAltitude(navEleRange.second, unitSystem)}"
            } else "",
            expanded = navProfileExpanded,
            onToggle = onToggleProfileExpanded,
        ) {
            TrackColorModeBar(
                points = previewPoints,
                selectedMode = effectiveNavColorMode,
                onSelectMode = onSelectColorMode,
                unitSystem = unitSystem,
                modifier = Modifier.fillMaxWidth(),
            )
            if (navEleRange != null) {
                GpxElevationChart(
                    points = previewPoints,
                    cursorFraction = if (navCursorActive) navCursorFraction else null,
                    chartHeight = 132.dp,
                    onScrubFraction = onScrubFraction,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.nav_profile_scrub_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    val navDetailStub = remember(previewPoints, referenceWaypoints, referenceFileName, navEleRange) {
        GpxTrackDetail(
            fileName = referenceFileName ?: "nav_preview.gpx",
            trackName = referenceFileName?.removeSuffix(".gpx") ?: "Route",
            points = previewPoints,
            waypoints = referenceWaypoints,
            totalDistanceMeters = 0.0,
            durationSeconds = 0L,
            startTimeMillis = null,
            endTimeMillis = null,
            elevationGainMeters = 0.0,
            elevationLossMeters = 0.0,
            minElevationMeters = navEleRange?.first,
            maxElevationMeters = navEleRange?.second,
            averageSpeedMps = null,
            maxSpeedMps = null,
            averagePaceSecondsPerKm = null,
        )
    }
    RouteCheckpointCard(
        detail = navDetailStub,
        unitSystem = unitSystem,
        ambientTempC = ambientTempC,
        sunsetTimeText = sunsetTimeText,
        expanded = navCheckpointExpanded,
        onToggle = onToggleCheckpointExpanded,
        onJumpToPointIndex = { idx ->
            val frac = if (previewPoints.size > 1) idx.toFloat() / previewPoints.lastIndex.toFloat() else 0f
            onScrubFraction(frac)
        },
    )
}
