package com.gogogo.appgo.ui.screens.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gogogo.appgo.R
import com.gogogo.appgo.data.GpsLogRepositoryProvider
import com.gogogo.appgo.domain.replay.TrackCompareAnalyzer
import com.gogogo.appgo.domain.replay.TrackCompareSeries
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.common.ChartCornerShape
import com.gogogo.appgo.ui.common.chartFrameBorder
import com.gogogo.appgo.ui.common.drawChartGrid
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.common.formatDuration
import com.gogogo.appgo.ui.common.formatPace
import com.gogogo.appgo.ui.common.rememberAppChartColors
import com.gogogo.appgo.ui.theme.AppRadii
import com.gogogo.appgo.ui.theme.appSemanticColors

/**
 * Pure offline modal comparing 2..6 GPX tracks side-by-side:
 * shared equirectangular map projection + elevation profile overlay + metrics table.
 */
@Composable
fun TrackCompareDialog(
    fileNames: List<String>,
    unitSystem: UnitSystem,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val sem = appSemanticColors()
    val chartColors = rememberAppChartColors()

    // Theme-derived palette (zero hardcoded hex literals).
    val seriesPalette = remember(cs, sem) {
        listOf(
            cs.primary,
            sem.safe,
            sem.warn,
            sem.danger,
            cs.tertiary,
            cs.secondary,
        )
    }

    var loading by remember(fileNames) { mutableStateOf(true) }
    var tracks by remember(fileNames) { mutableStateOf<List<TrackCompareSeries>>(emptyList()) }
    var hiddenIds by remember(fileNames) { mutableStateOf<Set<String>>(emptySet()) }
    var normalizedX by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    var useTopoMap by remember { mutableStateOf(false) }

    LaunchedEffect(fileNames) {
        loading = true
        val repo = GpsLogRepositoryProvider.get(context)
        val loaded = fileNames
            .take(TrackCompareAnalyzer.MAX_COMPARE_TRACKS)
            .mapNotNull { name ->
                repo.readFileDetail(name).getOrNull()
                    ?.takeIf { it.points.size >= 2 }
                    ?.let { detail ->
                    TrackCompareSeries(
                        id = name,
                        label = detail.trackName.ifBlank { name.removeSuffix(".gpx") },
                        points = TrackCompareAnalyzer.downsamplePoints(detail.points),
                        totalDistanceMeters = detail.totalDistanceMeters,
                        durationSeconds = detail.durationSeconds,
                        elevationGainMeters = detail.elevationGainMeters,
                        elevationLossMeters = detail.elevationLossMeters,
                        minElevationMeters = detail.minElevationMeters,
                        maxElevationMeters = detail.maxElevationMeters,
                        averagePaceSecondsPerKm = detail.averagePaceSecondsPerKm,
                        elevationProfile = TrackCompareAnalyzer.buildElevationProfile(detail.points),
                    )
                }
            }
        tracks = loaded
        loading = false
    }

    val visibleTracks = remember(tracks, hiddenIds) {
        tracks.filterNot { it.id in hiddenIds }
    }
    val geoBounds = remember(visibleTracks) { TrackCompareAnalyzer.computeGeoBounds(visibleTracks) }
    val elevBounds = remember(visibleTracks) { TrackCompareAnalyzer.computeElevationBounds(visibleTracks) }
    val maxDist = remember(visibleTracks) { TrackCompareAnalyzer.maxDistanceMeters(visibleTracks) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 24.dp),
            shape = RoundedCornerShape(AppRadii.XL),
            color = cs.surfaceContainerLowest,
            tonalElevation = 2.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.compare_title, if (tracks.isNotEmpty()) tracks.size else fileNames.size),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.compare_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    if (tracks.size >= 2) {
                        val shareTitle = stringResource(R.string.compare_share)
                        TextButton(
                            onClick = {
                                val langTag = com.gogogo.appgo.ui.theme.AppLanguageHelper.currentLanguageTag(context)
                                val isZh = if (langTag.isNotBlank()) langTag.startsWith("zh", true)
                                else java.util.Locale.getDefault().language.equals("zh", true)
                                val summary = TrackCompareAnalyzer.formatComparisonSummary(
                                    tracks = visibleTracks,
                                    isZh = isZh,
                                    useImperial = unitSystem == UnitSystem.IMPERIAL,
                                )
                                val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(android.content.Intent.EXTRA_TEXT, summary)
                                }
                                context.startActivity(android.content.Intent.createChooser(intent, shareTitle))
                            },
                        ) {
                            Text(shareTitle)
                        }
                    }
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.compare_close))
                    }
                }

                when {
                    loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                        }
                    }
                    tracks.size < 2 -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.compare_load_error),
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.error,
                            )
                        }
                    }
                    else -> {
                        // Interactive legend chips to toggle individual tracks on/off
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            tracks.forEachIndexed { idx, track ->
                                val color = seriesPalette[idx % seriesPalette.size]
                                val visible = track.id !in hiddenIds
                                Surface(
                                    shape = RoundedCornerShape(AppRadii.Control),
                                    color = if (visible) color.copy(alpha = 0.14f) else cs.surfaceContainer,
                                    border = BorderStroke(
                                        width = if (visible) 1.dp else 0.75.dp,
                                        color = if (visible) color else cs.outlineVariant,
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(AppRadii.Control))
                                        .clickable {
                                            hiddenIds = if (visible && visibleTracks.size > 1) {
                                                hiddenIds + track.id
                                            } else {
                                                hiddenIds - track.id
                                            }
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(if (visible) color else cs.outline),
                                        )
                                        Text(
                                            text = track.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (visible) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (visible) cs.onSurface else cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        // Route overlay: toggle between offline equirectangular schematic & real topo MapLibre map
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(if (useTopoMap) R.string.compare_map_topo_title else R.string.compare_map_title),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AssistChip(
                                    onClick = { useTopoMap = false },
                                    label = { Text(stringResource(R.string.compare_map_schematic), style = MaterialTheme.typography.labelSmall) },
                                    border = if (!useTopoMap) BorderStroke(1.5.dp, cs.primary)
                                    else AssistChipDefaults.assistChipBorder(enabled = true),
                                )
                                AssistChip(
                                    onClick = { useTopoMap = true },
                                    label = { Text(stringResource(R.string.compare_map_topo), style = MaterialTheme.typography.labelSmall) },
                                    border = if (useTopoMap) BorderStroke(1.5.dp, cs.primary)
                                    else AssistChipDefaults.assistChipBorder(enabled = true),
                                )
                            }
                        }
                        if (useTopoMap) {
                            val topoOverlays = remember(tracks, hiddenIds, seriesPalette) {
                                tracks.mapIndexedNotNull { idx, track ->
                                    if (track.id in hiddenIds || track.points.size < 2) null else {
                                        val c = seriesPalette[idx % seriesPalette.size]
                                        val hex = String.format(
                                            java.util.Locale.US,
                                            "#%02X%02X%02X",
                                            (c.red * 255).toInt().coerceIn(0, 255),
                                            (c.green * 255).toInt().coerceIn(0, 255),
                                            (c.blue * 255).toInt().coerceIn(0, 255),
                                        )
                                        track.points to hex
                                    }
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(230.dp),
                                shape = ChartCornerShape,
                                border = chartFrameBorder(chartColors),
                            ) {
                                com.gogogo.appgo.ui.common.MapLibreTrackView(
                                    points = emptyList(),
                                    basemap = com.gogogo.appgo.ui.common.TrackMapBasemap.OPENTOPO_HIKING,
                                    multiCompareTracks = topoOverlays,
                                    showOfflineContours = true,
                                    autoFollowCamera = false,
                                    fitTopPaddingDp = 24,
                                    fitBottomPaddingDp = 24,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        } else {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp),
                                shape = ChartCornerShape,
                                color = chartColors.surface,
                                border = chartFrameBorder(chartColors),
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawChartGrid(
                                            gridColor = chartColors.grid,
                                            topPad = 0f,
                                            usableHeight = size.height,
                                            horizontalFractions = listOf(0.25f, 0.5f, 0.75f),
                                        )
                                        val bounds = geoBounds ?: return@Canvas
                                        tracks.forEachIndexed { idx, track ->
                                            if (track.id in hiddenIds || track.points.size < 2) return@forEachIndexed
                                            val color = seriesPalette[idx % seriesPalette.size]
                                            val path = Path()
                                            track.points.forEachIndexed { i, pt ->
                                                val (x, y) = TrackCompareAnalyzer.projectEquirectangular(
                                                    lat = pt.latitude,
                                                    lon = pt.longitude,
                                                    bounds = bounds,
                                                    width = size.width,
                                                    height = size.height,
                                                    padPx = 18.dp.toPx(),
                                                )
                                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                            }
                                            drawPath(
                                                path = path,
                                                color = color,
                                                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                                            )
                                            val firstPt = track.points.first()
                                            val (sx, sy) = TrackCompareAnalyzer.projectEquirectangular(
                                                lat = firstPt.latitude,
                                                lon = firstPt.longitude,
                                                bounds = bounds,
                                                width = size.width,
                                                height = size.height,
                                                padPx = 18.dp.toPx(),
                                            )
                                            drawCircle(color = chartColors.dotHaloBg, radius = 5.dp.toPx(), center = Offset(sx, sy))
                                            drawCircle(color = color, radius = 3.5.dp.toPx(), center = Offset(sx, sy))
                                            val sf = scrubFraction
                                            if (sf != null) {
                                                val frac = if (normalizedX) {
                                                    sf
                                                } else {
                                                    val trackDist = track.elevationProfile.lastOrNull()?.first
                                                        ?: track.totalDistanceMeters
                                                    if (trackDist > 1.0) {
                                                        ((sf * maxDist) / trackDist).toFloat().coerceIn(0f, 1f)
                                                    } else 0f
                                                }
                                                TrackCompareAnalyzer.sampleLatLonAtFraction(track.points, frac)?.let { (lat, lon) ->
                                                    val (mx, my) = TrackCompareAnalyzer.projectEquirectangular(
                                                        lat = lat,
                                                        lon = lon,
                                                        bounds = bounds,
                                                        width = size.width,
                                                        height = size.height,
                                                        padPx = 18.dp.toPx(),
                                                    )
                                                    drawCircle(color = Color.White, radius = 6.5.dp.toPx(), center = Offset(mx, my))
                                                    drawCircle(color = color, radius = 4.5.dp.toPx(), center = Offset(mx, my))
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        text = "N ↑",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = cs.onSurfaceVariant,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp),
                                    )
                                }
                            }
                        }

                        // Elevation profile overlay
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.compare_elev_title),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AssistChip(
                                    onClick = { normalizedX = false },
                                    label = { Text(stringResource(R.string.compare_axis_dist), style = MaterialTheme.typography.labelSmall) },
                                    border = if (!normalizedX) BorderStroke(1.5.dp, cs.primary)
                                    else AssistChipDefaults.assistChipBorder(enabled = true),
                                )
                                AssistChip(
                                    onClick = { normalizedX = true },
                                    label = { Text(stringResource(R.string.compare_axis_pct), style = MaterialTheme.typography.labelSmall) },
                                    border = if (normalizedX) BorderStroke(1.5.dp, cs.primary)
                                    else AssistChipDefaults.assistChipBorder(enabled = true),
                                )
                            }
                        }

                        if (elevBounds != null) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp),
                                shape = ChartCornerShape,
                                color = chartColors.surface,
                                border = chartFrameBorder(chartColors),
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    val density = androidx.compose.ui.platform.LocalDensity.current
                                    val leftPadPx = with(density) { 48.dp.toPx() }
                                    val rightPadPx = with(density) { 10.dp.toPx() }
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .pointerInput(tracks, hiddenIds, normalizedX) {
                                                detectTapGestures { offset ->
                                                    val usable = (size.width - leftPadPx - rightPadPx).coerceAtLeast(1f)
                                                    scrubFraction = ((offset.x - leftPadPx) / usable).coerceIn(0f, 1f)
                                                }
                                            }
                                            .pointerInput(tracks, hiddenIds, normalizedX) {
                                                detectHorizontalDragGestures { change, _ ->
                                                    change.consume()
                                                    val usable = (size.width - leftPadPx - rightPadPx).coerceAtLeast(1f)
                                                    scrubFraction = ((change.position.x - leftPadPx) / usable).coerceIn(0f, 1f)
                                                }
                                            }
                                            .padding(start = 48.dp, end = 10.dp, top = 12.dp, bottom = 20.dp),
                                    ) {
                                        drawChartGrid(
                                            gridColor = chartColors.grid,
                                            topPad = 0f,
                                            usableHeight = size.height,
                                        )
                                        val (minAlt, maxAlt) = elevBounds
                                        val altSpan = (maxAlt - minAlt).coerceAtLeast(1.0)
                                        tracks.forEachIndexed { idx, track ->
                                            if (track.id in hiddenIds || track.elevationProfile.size < 2) return@forEachIndexed
                                            val color = seriesPalette[idx % seriesPalette.size]
                                            val path = Path()
                                            val xMax = if (normalizedX) {
                                                (track.elevationProfile.last().first).coerceAtLeast(1.0)
                                            } else maxDist
                                            track.elevationProfile.forEachIndexed { i, (d, alt) ->
                                                val x = (d / xMax).toFloat().coerceIn(0f, 1f) * size.width
                                                val y = (1f - ((alt - minAlt) / altSpan).toFloat().coerceIn(0f, 1f)) * size.height
                                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                            }
                                            drawPath(
                                                path = path,
                                                color = color,
                                                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                                            )
                                        }
                                        val sf = scrubFraction
                                        if (sf != null) {
                                            val cx = sf.coerceIn(0f, 1f) * size.width
                                            drawLine(
                                                color = chartColors.axisText.copy(alpha = 0.72f),
                                                start = Offset(cx, 0f),
                                                end = Offset(cx, size.height),
                                                strokeWidth = 1.2.dp.toPx(),
                                            )
                                            tracks.forEachIndexed { idx, track ->
                                                if (track.id in hiddenIds || track.elevationProfile.size < 2) return@forEachIndexed
                                                val targetDist = if (normalizedX) {
                                                    sf.toDouble() * track.elevationProfile.last().first
                                                } else {
                                                    sf.toDouble() * maxDist
                                                }
                                                val alt = TrackCompareAnalyzer.sampleElevationAtDistance(track.elevationProfile, targetDist)
                                                    ?: return@forEachIndexed
                                                val cy = (1f - ((alt - minAlt) / altSpan).toFloat().coerceIn(0f, 1f)) * size.height
                                                val color = seriesPalette[idx % seriesPalette.size]
                                                drawCircle(color = chartColors.dotHaloBg, radius = 5.dp.toPx(), center = Offset(cx, cy))
                                                drawCircle(color = color, radius = 3.5.dp.toPx(), center = Offset(cx, cy))
                                            }
                                        }
                                    }
                                    Text(
                                        text = formatAltitude(elevBounds.second, unitSystem),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = chartColors.axisText,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(start = 6.dp, top = 6.dp),
                                    )
                                    Text(
                                        text = formatAltitude(elevBounds.first, unitSystem),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = chartColors.axisText,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(start = 6.dp, bottom = 18.dp),
                                    )
                                    Text(
                                        text = if (normalizedX) "100%" else formatDistance(maxDist, unitSystem),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = chartColors.axisText,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(end = 8.dp, bottom = 3.dp),
                                    )
                                    Text(
                                        text = if (normalizedX) "0%" else "0",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = chartColors.axisText,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(start = 48.dp, bottom = 3.dp),
                                    )
                                }
                            }
                            val activeScrub = scrubFraction
                            if (activeScrub != null) {
                                val headerText = if (normalizedX) {
                                    "${(activeScrub * 100f).toInt()}%"
                                } else {
                                    formatDistance(activeScrub.toDouble() * maxDist, unitSystem)
                                }
                                var baseAlt: Double? = null
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(AppRadii.Control),
                                    color = cs.surfaceContainer,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "@ $headerText",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold,
                                            color = cs.primary,
                                        )
                                        tracks.forEachIndexed { idx, track ->
                                            if (track.id in hiddenIds || track.elevationProfile.isEmpty()) return@forEachIndexed
                                            val targetDist = if (normalizedX) {
                                                activeScrub.toDouble() * track.elevationProfile.last().first
                                            } else {
                                                activeScrub.toDouble() * maxDist
                                            }
                                            val alt = TrackCompareAnalyzer.sampleElevationAtDistance(track.elevationProfile, targetDist)
                                                ?: return@forEachIndexed
                                            val diffSuffix = if (baseAlt == null) {
                                                baseAlt = alt
                                                ""
                                            } else {
                                                val delta = alt - baseAlt!!
                                                val sign = if (delta >= 0) "+" else "-"
                                                " ($sign${formatAltitude(kotlin.math.abs(delta), unitSystem)})"
                                            }
                                            val color = seriesPalette[idx % seriesPalette.size]
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(color),
                                                )
                                                Text(
                                                    text = "${formatAltitude(alt, unitSystem)}$diffSuffix",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                    fontWeight = FontWeight.Medium,
                                                    color = cs.onSurface,
                                                )
                                            }
                                        }
                                        Text(
                                            text = "×",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = cs.onSurfaceVariant,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { scrubFraction = null }
                                                .padding(horizontal = 4.dp),
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.compare_scrub_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                        }

                        // Compact side-by-side metrics table
                        Text(
                            text = stringResource(R.string.compare_table_title),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurfaceVariant,
                        )
                        Surface(
                            shape = RoundedCornerShape(AppRadii.Control),
                            color = cs.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    TableHeaderCell(stringResource(R.string.compare_col_track), 116.dp)
                                    TableHeaderCell(stringResource(R.string.compare_col_dist), 74.dp)
                                    TableHeaderCell(stringResource(R.string.compare_col_gain), 68.dp)
                                    TableHeaderCell(stringResource(R.string.compare_col_loss), 68.dp)
                                    TableHeaderCell(stringResource(R.string.compare_col_time), 76.dp)
                                    TableHeaderCell(stringResource(R.string.compare_col_max_alt), 72.dp)
                                    TableHeaderCell(stringResource(R.string.compare_col_pace), 74.dp)
                                }
                                val maxDistId = remember(visibleTracks) { visibleTracks.maxByOrNull { it.totalDistanceMeters }?.id }
                                val maxGainId = remember(visibleTracks) { visibleTracks.maxByOrNull { it.elevationGainMeters }?.id }
                                val fastestPaceId = remember(visibleTracks) {
                                    visibleTracks.filter { (it.averagePaceSecondsPerKm ?: 0) > 0 }
                                        .minByOrNull { it.averagePaceSecondsPerKm!! }?.id
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = cs.outlineVariant)
                                tracks.forEachIndexed { idx, track ->
                                    val color = seriesPalette[idx % seriesPalette.size]
                                    val dimmed = track.id in hiddenIds
                                    val showWin = !dimmed && visibleTracks.size >= 2
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            modifier = Modifier.width(116.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(if (dimmed) cs.outline else color),
                                            )
                                            Text(
                                                text = track.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = if (dimmed) cs.onSurfaceVariant else cs.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        TableValueCell(
                                            text = formatDistance(track.totalDistanceMeters, unitSystem) + if (showWin && track.id == maxDistId) " ★" else "",
                                            width = 80.dp,
                                            dimmed = dimmed,
                                            highlight = showWin && track.id == maxDistId,
                                        )
                                        TableValueCell(
                                            text = "+${formatAltitude(track.elevationGainMeters, unitSystem)}" + if (showWin && track.id == maxGainId) " ★" else "",
                                            width = 74.dp,
                                            dimmed = dimmed,
                                            highlight = showWin && track.id == maxGainId,
                                        )
                                        TableValueCell("-${formatAltitude(track.elevationLossMeters, unitSystem)}", 68.dp, dimmed)
                                        TableValueCell(formatDuration(track.durationSeconds), 76.dp, dimmed)
                                        TableValueCell(track.maxElevationMeters?.let { formatAltitude(it, unitSystem) } ?: "--", 72.dp, dimmed)
                                        TableValueCell(
                                            text = (track.averagePaceSecondsPerKm?.let { formatPace(it, unitSystem) } ?: "--") +
                                                if (showWin && track.id == fastestPaceId) " ★" else "",
                                            width = 80.dp,
                                            dimmed = dimmed,
                                            highlight = showWin && track.id == fastestPaceId,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TableHeaderCell(text: String, width: androidx.compose.ui.unit.Dp) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier.width(width),
    )
}

@Composable
private fun TableValueCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    dimmed: Boolean,
    highlight: Boolean = false,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
        fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
        color = when {
            dimmed -> MaterialTheme.colorScheme.onSurfaceVariant
            highlight -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
        },
        maxLines = 1,
        modifier = Modifier.width(width),
    )
}
