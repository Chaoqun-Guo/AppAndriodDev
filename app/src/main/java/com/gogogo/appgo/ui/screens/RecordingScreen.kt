package com.gogogo.appgo.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import java.io.File
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.ui.common.ChartCornerShape
import com.gogogo.appgo.ui.common.chartFrameBorder
import com.gogogo.appgo.ui.common.drawChartAnnotationBadge
import com.gogogo.appgo.ui.common.drawChartGrid
import com.gogogo.appgo.ui.common.rememberAppChartColors
import com.gogogo.appgo.R
import com.gogogo.appgo.data.ActivityPeriodBucket
import com.gogogo.appgo.data.ActivityStatsAggregator
import com.gogogo.appgo.data.GpxAnalytics
import com.gogogo.appgo.data.GpxTrackDetail
import com.gogogo.appgo.data.KmlExporter
import com.gogogo.appgo.data.OfflineBasemapOption
import com.gogogo.appgo.data.OfflineDownloadRequest
import com.gogogo.appgo.data.OfflineMapEstimator
import com.gogogo.appgo.domain.navigation.TrackCleaner
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.AppEmptyState
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import com.gogogo.appgo.ui.screens.history.ActivityTrendBarChart
import com.gogogo.appgo.ui.screens.history.GpxElevationChart
import com.gogogo.appgo.ui.screens.history.GpxTrackCanvas
import com.gogogo.appgo.ui.screens.history.MetricItem
import com.gogogo.appgo.ui.theme.AppRadii
import com.gogogo.appgo.ui.common.MapLibreTrackView
import com.gogogo.appgo.ui.common.OfflineMapPickerDialog
import com.gogogo.appgo.ui.theme.appSemanticColors
import com.gogogo.appgo.ui.common.TrackMapBasemap
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.common.formatDateTime
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.common.formatDuration
import com.gogogo.appgo.ui.common.formatPace
import kotlin.math.cos
import kotlin.math.roundToInt

@Composable
fun RecordingScreen(
    modifier: Modifier,
    uiState: AppUiState,
    onRefreshFiles: () -> Unit,
    onSelectFile: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onCloseDetail: () -> Unit,
    onResumeFile: (String) -> Unit,
    onUseAsReferenceRoute: (String) -> Unit,
    onUseAsReverseReferenceRoute: (String, List<com.gogogo.appgo.model.GpsTrackPoint>) -> Unit = { _, _ -> },
    onNavigateToTrackStart: (String, Double, Double) -> Unit = { _, _, _ -> },
    onDownloadTrailOfflineMap: (OfflineDownloadRequest) -> Unit,
    onRenameFile: (String, String) -> Unit,
    onShareFile: (String) -> Unit,
    onCleanTrack: (String) -> Unit,
    onTrimTrack: (String, Float, Float) -> Unit,
    onMergeTracks: (List<String>, String) -> Unit,
    onSharePoster: (GpxTrackDetail) -> Unit,
    onExportFile: (String) -> Unit,
    onExportFileToUri: (String, Uri) -> Unit,
    onDeleteFile: (String) -> Unit,
    onBatchDeleteFiles: (List<String>) -> Unit = { list -> list.forEach(onDeleteFile) },
    hiddenFileNames: Set<String> = emptySet(),
    onImportPathChange: (String) -> Unit,
    onImportFile: (Boolean) -> Unit,
    onImportFileFromUri: (Uri, Boolean) -> Unit,
    onUpdateWaypoint: (String, Int, String, com.gogogo.appgo.model.WaypointCategory, String) -> Unit = { _, _, _, _, _ -> },
    onDeleteWaypoint: (String, Int) -> Unit = { _, _ -> },
) {
    var expandedFileName by rememberSaveable { mutableStateOf<String?>(null) }
    var importDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var statsDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var convertGcj02ToWgs84 by rememberSaveable { mutableStateOf(false) }
    var showPathImport by remember { mutableStateOf(false) }
    var mergeDialogVisible by remember { mutableStateOf(false) }
    var mergeSelectedNames by remember { mutableStateOf(setOf<String>()) }
    var mergeOutputName by remember { mutableStateOf("") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var sortMode by rememberSaveable { mutableStateOf("DATE") }
    var categoryFilter by rememberSaveable { mutableStateOf("ALL") }
    var pendingExportFile by remember { mutableStateOf<String?>(null) }
    var pendingDeleteFile by remember { mutableStateOf<String?>(null) }
    var cleanEmptyDialogVisible by remember { mutableStateOf(false) }
    var galleryDialogVisible by remember { mutableStateOf(false) }
    var multiSelectMode by rememberSaveable { mutableStateOf(false) }
    var batchSelectedNames by remember { mutableStateOf<Set<String>>(emptySet()) }
    var compareDialogVisible by remember { mutableStateOf(false) }
    var batchRepairDialogVisible by remember { mutableStateOf(false) }
    var pendingBatchDeleteVisible by remember { mutableStateOf(false) }
    var pendingRenameFile by remember { mutableStateOf<String?>(null) }
    var renameDialogInput by remember { mutableStateOf("") }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportFileFromUri(uri, convertGcj02ToWgs84)
    }

    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val focusManager = LocalFocusManager.current
    var kmlStatusNotice by remember { mutableStateOf("") }

    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/gpx+xml"),
    ) { uri ->
        val fileName = pendingExportFile
        pendingExportFile = null
        if (uri != null && fileName != null) {
            onExportFileToUri(fileName, uri)
        }
    }

    val exportKmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.google-earth.kml+xml"),
    ) { uri ->
        val detail = uiState.gpsLogDetail
        if (uri != null && detail != null) {
            runCatching {
                val kmlBytes = KmlExporter.toKml(detail).toByteArray(Charsets.UTF_8)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(kmlBytes)
                    out.flush()
                } ?: error(resources.getString(R.string.hist_kml_write_err))
            }.onSuccess {
                kmlStatusNotice = resources.getString(R.string.hist_kml_ok, detail.trackName)
            }.onFailure { err ->
                kmlStatusNotice = resources.getString(R.string.hist_kml_fail, err.message ?: resources.getString(R.string.hist_err_unknown))
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        val detail = uiState.gpsLogDetail
        if (uri != null && detail != null) {
            runCatching {
                val csvBytes = com.gogogo.appgo.data.CsvTrackExporter.toCsv(detail).toByteArray(Charsets.UTF_8)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csvBytes)
                    out.flush()
                } ?: error(resources.getString(R.string.hist_kml_write_err))
            }.onSuccess {
                kmlStatusNotice = resources.getString(R.string.hist_csv_ok, detail.trackName)
            }.onFailure { err ->
                kmlStatusNotice = resources.getString(R.string.hist_csv_fail, err.message ?: resources.getString(R.string.hist_err_unknown))
            }
        }
    }

    val activeDetail = uiState.gpsLogDetail
    if (activeDetail != null) {
        GpxTrackDetailView(
            modifier = modifier,
            detail = activeDetail,
            offlineMapStatus = if (kmlStatusNotice.isNotBlank()) kmlStatusNotice else uiState.offlineMapStatus,
            onBack = {
                kmlStatusNotice = ""
                onCloseDetail()
            },
            onResume = { onResumeFile(activeDetail.fileName) },
            onUseAsReference = { onUseAsReferenceRoute(activeDetail.fileName) },
            onUseAsReverseReference = if (activeDetail.points.size >= 2) {
                { onUseAsReverseReferenceRoute(activeDetail.trackName, activeDetail.points) }
            } else null,
            onNavigateToStart = activeDetail.points.firstOrNull()?.let { startPt ->
                { onNavigateToTrackStart(activeDetail.trackName, startPt.latitude, startPt.longitude) }
            },
            onDownloadOfflineMap = onDownloadTrailOfflineMap,
            onShare = { onShareFile(activeDetail.fileName) },
            onCleanTrack = { onCleanTrack(activeDetail.fileName) },
            onDemCalibrated = {
                onOpenDetail(activeDetail.fileName)
                onRefreshFiles()
            },
            onTrimTrack = { startFrac, endFrac -> onTrimTrack(activeDetail.fileName, startFrac, endFrac) },
            onSharePoster = { onSharePoster(activeDetail) },
            onExport = {
                pendingExportFile = activeDetail.fileName
                exportDocumentLauncher.launch(activeDetail.fileName)
            },
            onExportKml = {
                val kmlName = activeDetail.fileName.removeSuffix(".gpx") + ".kml"
                exportKmlLauncher.launch(kmlName)
            },
            onExportCsv = {
                val csvName = activeDetail.fileName.removeSuffix(".gpx") + ".csv"
                exportCsvLauncher.launch(csvName)
            },
            unitSystem = uiState.settings.unitSystem,
            userWeightKg = uiState.profile.weightKg,
            userAge = uiState.profile.age,
            ambientTempC = uiState.weather.temperatureC,
            sunsetTimeText = uiState.weather.sunsetTimeText,
            onUpdateWaypoint = { idx, name, cat, note ->
                onUpdateWaypoint(activeDetail.fileName, idx, name, cat, note)
            },
            onDeleteWaypoint = { idx ->
                onDeleteWaypoint(activeDetail.fileName, idx)
            },
        )
        return
    }

    val visibleFiles = remember(uiState.gpsLogFiles, hiddenFileNames) {
        uiState.gpsLogFiles.filterNot { it.name in hiddenFileNames }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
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
                Text(stringResource(R.string.nav_history), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        stringResource(R.string.history_file_count, visibleFiles.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (uiState.gpsLogDetailLoading) {
                    CircularProgressIndicator(modifier = Modifier.padding(end = 4.dp))
                }
                OutlinedButton(
                    onClick = { galleryDialogVisible = true },
                    shape = RoundedCornerShape(AppRadii.Control),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) { Text(stringResource(R.string.wpt_gallery_btn), style = MaterialTheme.typography.labelLarge) }
                OutlinedButton(
                    onClick = onRefreshFiles,
                    shape = RoundedCornerShape(AppRadii.Control),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) { Text(stringResource(R.string.action_refresh), style = MaterialTheme.typography.labelLarge) }
            }
        }

        // History Totals Overview Card
        if (visibleFiles.isNotEmpty()) {
            val totalDist = visibleFiles.sumOf { it.totalDistanceMeters }
            val totalGain = visibleFiles.sumOf { it.totalElevationGainMeters }
            val totalDur = visibleFiles.sumOf { it.durationSeconds }
            val emptyTracks = remember(visibleFiles) {
                visibleFiles.filter { it.totalDistanceMeters <= 1.0 && it.durationSeconds == 0L }
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                elevation = CardDefaults.cardElevation(defaultElevation = com.gogogo.appgo.ui.theme.AppDimensions.TonalCard),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricItem(Modifier.weight(1f), stringResource(R.string.history_stat_count), stringResource(R.string.history_stat_count_val, visibleFiles.size))
                        MetricItem(Modifier.weight(1f), stringResource(R.string.history_stat_dist), formatDistance(totalDist, uiState.settings.unitSystem))
                        MetricItem(Modifier.weight(1f), stringResource(R.string.history_stat_gain), formatAltitude(totalGain, uiState.settings.unitSystem))
                        MetricItem(Modifier.weight(1f), stringResource(R.string.history_stat_dur), if (totalDur > 0L) formatDuration(totalDur) else "--")
                    }
                    if (emptyTracks.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { cleanEmptyDialogVisible = true }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.history_empty_tracks_hint, emptyTracks.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(R.string.history_clean_empty_action),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            com.gogogo.appgo.ui.screens.history.HistoryStatsHubCard(
                visibleFiles = visibleFiles,
                unitSystem = uiState.settings.unitSystem,
                expanded = statsDrawerExpanded,
                onToggleExpanded = { statsDrawerExpanded = !statsDrawerExpanded },
            )
        }

        // DRAWER: 导入轨迹文件（支持 GPX / KML / GeoJSON，可选 GCJ-02 纠偏）
        CollapsibleSectionCard(
            title = stringResource(R.string.history_import_title),
            subtitle = stringResource(R.string.history_import_subtitle),
            expanded = importDrawerExpanded,
            onToggle = { importDrawerExpanded = !importDrawerExpanded },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.history_import_gcj02_title), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(R.string.history_import_gcj02_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = convertGcj02ToWgs84,
                    onCheckedChange = { convertGcj02ToWgs84 = it },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { importDocumentLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.history_import_pick_file))
                }
                OutlinedButton(onClick = { showPathImport = !showPathImport }) {
                    Text(stringResource(if (showPathImport) R.string.history_import_hide_path else R.string.history_import_show_path))
                }
            }
            if (showPathImport) {
                OutlinedTextField(
                    value = uiState.gpsLogImportPath,
                    onValueChange = onImportPathChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.hist_local_path)) },
                    placeholder = { Text("/sdcard/Download/route.gpx") },
                )
                OutlinedButton(
                    onClick = { onImportFile(convertGcj02ToWgs84) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.history_import_by_path))
                }
            }
        }

        val selectedPrefix = stringResource(R.string.th_selected_prefix)
        if (uiState.historyStatus.isNotBlank() && !uiState.historyStatus.startsWith(selectedPrefix)) {
            Text(
                uiState.historyStatus,
                style = MaterialTheme.typography.bodySmall,
                color = if (uiState.historyStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        }

        val categoryCounts = remember(visibleFiles) {
            visibleFiles.groupingBy {
                com.gogogo.appgo.domain.stats.TrackActivityClassifier.classify(
                    it.name,
                    it.totalDistanceMeters,
                    it.durationSeconds,
                )
            }.eachCount()
        }
        val displayedFiles = remember(visibleFiles, searchQuery, sortMode, categoryFilter) {
            val q = searchQuery.trim().lowercase()
            val byCategory = if (categoryFilter == "ALL") visibleFiles else {
                visibleFiles.filter {
                    com.gogogo.appgo.domain.stats.TrackActivityClassifier.classify(
                        it.name,
                        it.totalDistanceMeters,
                        it.durationSeconds,
                    ).name == categoryFilter
                }
            }
            val filtered = if (q.isBlank()) byCategory else {
                byCategory.filter {
                    it.name.lowercase().contains(q) || it.locationLabel.lowercase().contains(q)
                }
            }
            when (sortMode) {
                "DIST" -> filtered.sortedByDescending { it.totalDistanceMeters }
                "GAIN" -> filtered.sortedByDescending { it.totalElevationGainMeters }
                else -> filtered.sortedByDescending { it.createdAtMillis }
            }
        }

        // Sort / Search (collapsed by default) / Batch Multi-Select Action Bar
        if (visibleFiles.isNotEmpty()) {
            AnimatedVisibility(visible = searchExpanded || searchQuery.isNotBlank()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadii.MD),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    leadingIcon = { Text("🔎", style = MaterialTheme.typography.bodyMedium) },
                    trailingIcon = {
                        Text(
                            "✕",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    if (searchQuery.isNotEmpty()) {
                                        searchQuery = ""
                                    } else {
                                        searchExpanded = false
                                        focusManager.clearFocus()
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    },
                    placeholder = { Text(stringResource(R.string.history_search_placeholder)) },
                )
            }
            if (multiSelectMode) {
                val selectedCount = batchSelectedNames.count { name -> displayedFiles.any { it.name == name } }
                val allSelected = displayedFiles.isNotEmpty() && selectedCount == displayedFiles.size
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AppRadii.MD),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.hist_selected_count, selectedCount),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        AssistChip(
                            onClick = {
                                batchSelectedNames = if (allSelected) emptySet()
                                else displayedFiles.map { it.name }.toSet()
                            },
                            label = { Text(if (allSelected) stringResource(R.string.history_clear_selection) else stringResource(R.string.history_select_all)) },
                        )
                        AssistChip(
                            enabled = selectedCount >= 1,
                            onClick = { batchRepairDialogVisible = true },
                            label = { Text(stringResource(R.string.batch_repair_chip, selectedCount)) },
                        )
                        AssistChip(
                            enabled = selectedCount >= 2,
                            onClick = {
                                compareDialogVisible = true
                            },
                            label = { Text(stringResource(R.string.compare_chip, selectedCount)) },
                        )
                        AssistChip(
                            enabled = selectedCount >= 2,
                            onClick = {
                                mergeSelectedNames = batchSelectedNames
                                mergeOutputName = resources.getString(R.string.hist_merge_prefix, java.time.LocalDate.now().toString().replace("-", ""))
                                mergeDialogVisible = true
                            },
                            label = { Text(stringResource(R.string.hist_merge_count, selectedCount)) },
                        )
                        AssistChip(
                            enabled = selectedCount >= 1,
                            onClick = { pendingBatchDeleteVisible = true },
                            label = {
                                Text(
                                    stringResource(R.string.hist_delete_count, selectedCount),
                                    color = if (selectedCount >= 1) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            border = if (selectedCount >= 1) BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
                            else AssistChipDefaults.assistChipBorder(enabled = false),
                        )
                        AssistChip(
                            onClick = {
                                multiSelectMode = false
                                batchSelectedNames = emptySet()
                            },
                            label = { Text(stringResource(R.string.history_done)) },
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val sorts = listOf(
                        "DATE" to stringResource(R.string.history_sort_latest),
                        "DIST" to stringResource(R.string.history_sort_distance),
                        "GAIN" to stringResource(R.string.history_sort_gain),
                    )
                    val searchActive = searchExpanded || searchQuery.isNotBlank()
                    AssistChip(
                        onClick = {
                            if (searchActive && searchQuery.isBlank()) {
                                searchExpanded = false
                                focusManager.clearFocus()
                            } else {
                                searchExpanded = !searchExpanded
                            }
                        },
                        label = { Text("🔎 ${stringResource(R.string.history_search_btn)}") },
                        border = if (searchActive) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        else AssistChipDefaults.assistChipBorder(enabled = true),
                    )
                    sorts.forEach { (key, label) ->
                        AssistChip(
                            onClick = { sortMode = key },
                            label = { Text(label) },
                            border = if (sortMode == key) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            else AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                    }
                    if (visibleFiles.size >= 2) {
                        AssistChip(
                            onClick = {
                                mergeSelectedNames = emptySet()
                                mergeOutputName = resources.getString(R.string.hist_merge_prefix, java.time.LocalDate.now().toString().replace("-", ""))
                                mergeDialogVisible = true
                            },
                            label = { Text(stringResource(R.string.history_merge_btn)) },
                            border = AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                    }
                    AssistChip(
                        onClick = {
                            expandedFileName = null
                            batchSelectedNames = emptySet()
                            multiSelectMode = true
                        },
                        label = { Text(stringResource(R.string.history_multiselect)) },
                        border = AssistChipDefaults.assistChipBorder(enabled = true),
                    )
                }
                if (categoryCounts.size >= 2) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val filterItems = buildList {
                            add("ALL" to stringResource(R.string.history_filter_all, visibleFiles.size))
                            listOf(
                                com.gogogo.appgo.domain.stats.TrackActivityCategory.HIKE to R.string.history_cat_hike,
                                com.gogogo.appgo.domain.stats.TrackActivityCategory.BIKE to R.string.history_cat_bike,
                                com.gogogo.appgo.domain.stats.TrackActivityCategory.RUN to R.string.history_cat_run,
                                com.gogogo.appgo.domain.stats.TrackActivityCategory.DRIVE to R.string.history_cat_drive,
                                com.gogogo.appgo.domain.stats.TrackActivityCategory.OTHER to R.string.history_cat_other,
                            ).forEach { (cat, resId) ->
                                val c = categoryCounts[cat] ?: 0
                                if (c > 0) add(cat.name to "${stringResource(resId)} $c")
                            }
                        }
                        filterItems.forEach { (key, label) ->
                            val selected = categoryFilter == key
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { categoryFilter = key },
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Clean expandable file list
        if (displayedFiles.isEmpty()) {
            if (searchQuery.isNotBlank() || categoryFilter != "ALL") {
                AppEmptyState(
                    iconSymbol = "🔎",
                    title = stringResource(R.string.hist_search_empty_title),
                    description = if (searchQuery.isNotBlank()) {
                        stringResource(R.string.hist_search_empty_desc, searchQuery)
                    } else {
                        stringResource(R.string.history_filter_empty_desc)
                    },
                    actionLabel = stringResource(R.string.hist_search_clear),
                    onAction = {
                        searchQuery = ""
                        categoryFilter = "ALL"
                    },
                )
            } else {
                AppEmptyState(
                    iconSymbol = "🥾",
                    title = stringResource(R.string.hist_empty_title),
                    description = stringResource(R.string.hist_empty_desc),
                    actionLabel = stringResource(R.string.hist_empty_refresh),
                    onAction = onRefreshFiles,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(displayedFiles, key = { it.name }) { item ->
                    val isExpanded = !multiSelectMode && expandedFileName == item.name
                    val isSelected = item.name in batchSelectedNames
                    val sem = appSemanticColors()
                    val accentColor = when {
                        item.totalDistanceMeters >= 10_000.0 -> sem.safe
                        item.totalDistanceMeters >= 3_000.0 -> sem.cool
                        else -> sem.neutral
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (multiSelectMode && isSelected) {
                                lerp(
                                    MaterialTheme.colorScheme.surfaceContainerLowest,
                                    MaterialTheme.colorScheme.primaryContainer,
                                    0.45f,
                                )
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            },
                        ),
                        border = if (multiSelectMode && isSelected) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary) else null,
                        elevation = CardDefaults.cardElevation(
                            defaultElevation = if (multiSelectMode && isSelected) 0.dp else 1.dp,
                        ),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (multiSelectMode) {
                                            batchSelectedNames = if (isSelected) batchSelectedNames - item.name else batchSelectedNames + item.name
                                        } else {
                                            expandedFileName = if (isExpanded) null else item.name
                                            onSelectFile(item.name)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (multiSelectMode) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            batchSelectedNames = if (checked) batchSelectedNames + item.name else batchSelectedNames - item.name
                                        },
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(accentColor),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        item.name.removeSuffix(".gpx"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                    val cleanLocLabel = item.locationLabel
                                        .split(Regex("\\s+"))
                                        .filter { it.isNotBlank() }
                                        .distinct()
                                        .joinToString(" ")
                                    Text(
                                        text = if (cleanLocLabel.isNotBlank()) {
                                            "📍 $cleanLocLabel"
                                        } else {
                                            stringResource(R.string.hist_no_location_empty)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (item.locationLabel.isNotBlank()) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (item.totalDistanceMeters > 10.0) {
                                            Surface(shape = RoundedCornerShape(6.dp), color = accentColor.copy(alpha = 0.14f)) {
                                                Text(
                                                    formatDistance(item.totalDistanceMeters, uiState.settings.unitSystem),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = accentColor,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                        if (item.totalElevationGainMeters >= 1.0) {
                                            Text(
                                                "↑${item.totalElevationGainMeters.roundToInt()}m",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (item.durationSeconds > 0L) {
                                            Text(
                                                formatDuration(item.durationSeconds),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Text(
                                        "${formatDateTime(item.createdAtMillis)} · ${formatFileSize(item.sizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (!multiSelectMode) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (item.totalDistanceMeters > 1.0) {
                                            androidx.compose.material3.FilledTonalButton(
                                                onClick = { onUseAsReferenceRoute(item.name) },
                                                shape = RoundedCornerShape(AppRadii.Control),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            ) {
                                                Text(stringResource(R.string.nav_navigate), style = MaterialTheme.typography.labelLarge)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { onOpenDetail(item.name) },
                                            shape = RoundedCornerShape(AppRadii.Control),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        ) {
                                            Text(stringResource(R.string.action_preview), style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                    Text(
                                        text = if (isExpanded) "▾" else "▸",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }

                            AnimatedVisibility(visible = isExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    val compact = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                    val btnShape = RoundedCornerShape(AppRadii.Control)
                                    val btnHeight = com.gogogo.appgo.ui.theme.AppDimensions.CompactButtonHeight
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f).height(btnHeight),
                                            shape = btnShape,
                                            contentPadding = compact,
                                            onClick = { onResumeFile(item.name) },
                                        ) { Text(stringResource(R.string.action_resume), style = MaterialTheme.typography.labelLarge, maxLines = 1) }
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f).height(btnHeight),
                                            shape = btnShape,
                                            contentPadding = compact,
                                            onClick = { onUseAsReferenceRoute(item.name) },
                                        ) { Text(stringResource(R.string.action_set_ref), style = MaterialTheme.typography.labelLarge, maxLines = 1) }
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f).height(btnHeight),
                                            shape = btnShape,
                                            contentPadding = compact,
                                            onClick = {
                                                renameDialogInput = item.name.removeSuffix(".gpx")
                                                pendingRenameFile = item.name
                                            },
                                        ) { Text(stringResource(R.string.action_rename), style = MaterialTheme.typography.labelLarge, maxLines = 1) }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f).height(btnHeight),
                                            shape = btnShape,
                                            contentPadding = compact,
                                            onClick = { onShareFile(item.name) },
                                        ) { Text(stringResource(R.string.action_share), style = MaterialTheme.typography.labelLarge, maxLines = 1) }
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f).height(btnHeight),
                                            shape = btnShape,
                                            contentPadding = compact,
                                            onClick = {
                                                pendingExportFile = item.name
                                                exportDocumentLauncher.launch(item.name)
                                            },
                                        ) { Text(stringResource(R.string.action_export), style = MaterialTheme.typography.labelLarge, maxLines = 1) }
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f).height(btnHeight),
                                            shape = btnShape,
                                            contentPadding = compact,
                                            onClick = { pendingDeleteFile = item.name },
                                        ) {
                                            Text(
                                                stringResource(R.string.action_delete),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.error,
                                                maxLines = 1,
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

    pendingRenameFile?.let { fileName ->
        com.gogogo.appgo.ui.screens.history.HistoryRenameDialog(
            input = renameDialogInput,
            onInputChange = { renameDialogInput = it },
            onConfirm = { target ->
                pendingRenameFile = null
                expandedFileName = null
                onRenameFile(fileName, target)
            },
            onDismiss = { pendingRenameFile = null },
        )
    }

    if (pendingBatchDeleteVisible) {
        val toDelete = batchSelectedNames.filter { name -> visibleFiles.any { it.name == name } }
        com.gogogo.appgo.ui.screens.history.HistoryBatchDeleteDialog(
            count = toDelete.size,
            onConfirm = {
                pendingBatchDeleteVisible = false
                multiSelectMode = false
                batchSelectedNames = emptySet()
                expandedFileName = null
                onBatchDeleteFiles(toDelete)
            },
            onDismiss = { pendingBatchDeleteVisible = false },
        )
    }

    pendingDeleteFile?.let { fileName ->
        com.gogogo.appgo.ui.screens.history.HistorySingleDeleteDialog(
            fileName = fileName,
            onConfirm = {
                if (expandedFileName == fileName) expandedFileName = null
                pendingDeleteFile = null
                onDeleteFile(fileName)
            },
            onDismiss = { pendingDeleteFile = null },
        )
    }

    if (mergeDialogVisible) {
        com.gogogo.appgo.ui.screens.history.HistoryMergeTracksDialog(
            files = uiState.gpsLogFiles,
            selectedNames = mergeSelectedNames,
            outputName = mergeOutputName,
            onOutputNameChange = { mergeOutputName = it },
            onToggleFile = { name ->
                mergeSelectedNames = if (mergeSelectedNames.contains(name)) {
                    mergeSelectedNames - name
                } else {
                    mergeSelectedNames + name
                }
            },
            onConfirm = {
                val chosen = mergeSelectedNames.toList()
                val outName = mergeOutputName.trim()
                mergeDialogVisible = false
                onMergeTracks(chosen, outName)
            },
            onDismiss = { mergeDialogVisible = false },
        )
    }

    if (compareDialogVisible && batchSelectedNames.size >= 2) {
        com.gogogo.appgo.ui.screens.history.TrackCompareDialog(
            fileNames = batchSelectedNames.toList(),
            unitSystem = uiState.settings.unitSystem,
            onDismiss = { compareDialogVisible = false },
        )
    }

    if (cleanEmptyDialogVisible) {
        val emptyNames = visibleFiles
            .filter { it.totalDistanceMeters <= 1.0 && it.durationSeconds == 0L }
            .map { it.name }
        AlertDialog(
            onDismissRequest = { cleanEmptyDialogVisible = false },
            title = { Text(stringResource(R.string.history_clean_empty_title)) },
            text = { Text(stringResource(R.string.history_clean_empty_body, emptyNames.size)) },
            confirmButton = {
                Button(
                    onClick = {
                        cleanEmptyDialogVisible = false
                        expandedFileName = null
                        onBatchDeleteFiles(emptyNames)
                    },
                ) { Text(stringResource(R.string.history_clean_empty_action)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { cleanEmptyDialogVisible = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (galleryDialogVisible) {
        com.gogogo.appgo.ui.screens.history.WaypointGalleryDialog(
            files = visibleFiles,
            unitSystem = uiState.settings.unitSystem,
            onOpenTrack = { fileName -> onOpenDetail(fileName) },
            onDismiss = { galleryDialogVisible = false },
        )
    }

    if (batchRepairDialogVisible && batchSelectedNames.isNotEmpty()) {
        com.gogogo.appgo.ui.screens.history.BatchAltitudeRepairDialog(
            fileNames = batchSelectedNames.toList(),
            unitSystem = uiState.settings.unitSystem,
            onCompleted = {
                multiSelectMode = false
                batchSelectedNames = emptySet()
                onRefreshFiles()
            },
            onDismiss = { batchRepairDialogVisible = false },
        )
    }
}

private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
    bytes >= 1024 -> "${"%.1f".format(bytes / 1024.0)} KB"
    else -> "$bytes B"
}
