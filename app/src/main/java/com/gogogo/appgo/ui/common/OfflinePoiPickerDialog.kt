package com.gogogo.appgo.ui.common

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.OfflinePoiRepository
import com.gogogo.appgo.data.WaypointPackImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.gogogo.appgo.domain.navigation.NavTarget
import com.gogogo.appgo.domain.navigation.OfflinePoiCategory
import com.gogogo.appgo.domain.navigation.OfflinePoiIndex
import com.gogogo.appgo.domain.navigation.OfflinePoiItem
import com.gogogo.appgo.domain.navigation.OfflinePoiSource
import com.gogogo.appgo.model.UnitSystem
import kotlin.math.roundToInt

/**
 * Shared offline POI & GPX-waypoint picker dialog used by both DataPanel (straight-line
 * compass target lock) and Navigation. Fully offline — reads only local favorites and GPX logs.
 */
@Composable
fun OfflinePoiPickerDialog(
    currentLatLon: Pair<Double, Double>?,
    currentAltMeters: Double?,
    unitSystem: UnitSystem = UnitSystem.METRIC,
    onSelectTarget: (NavTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var allItems by remember { mutableStateOf<List<OfflinePoiItem>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf(OfflinePoiCategory.ALL) }
    var importStatus by remember { mutableStateOf("") }
    var importIsError by remember { mutableStateOf(false) }
    var convertGcj02 by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/gpx+xml"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val gpx = WaypointPackImporter.exportToGpx(allItems)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(gpx.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open output stream")
                    allItems.size
                }
            }
            outcome.onSuccess { count ->
                importStatus = resources.getString(R.string.poi_export_ok, count)
                importIsError = false
            }.onFailure { err ->
                importStatus = resources.getString(
                    R.string.poi_export_fail,
                    err.message ?: resources.getString(R.string.coord_err_unknown),
                )
                importIsError = true
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            total += r
                            if (total > WaypointPackImporter.MAX_PACK_BYTES) {
                                error("File exceeds 10 MB limit")
                            }
                            out.write(buf, 0, r)
                        }
                        out.toByteArray()
                    } ?: error("Unable to open file")
                    val name = uri.lastPathSegment?.substringAfterLast('/') ?: "waypoints.gpx"
                    WaypointPackImporter.importIntoFavorites(context, name, bytes, convertGcj02ToWgs84 = convertGcj02).getOrThrow()
                }
            }
            outcome.onSuccess { summary ->
                allItems = OfflinePoiRepository.loadAll(context)
                importStatus = resources.getString(
                    R.string.poi_import_ok,
                    summary.formatLabel,
                    summary.importedCount,
                    summary.skippedDuplicateCount,
                )
                importIsError = false
            }.onFailure { err ->
                importStatus = resources.getString(
                    R.string.poi_import_fail,
                    err.message ?: resources.getString(R.string.coord_err_unknown),
                )
                importIsError = true
            }
        }
    }

    LaunchedEffect(context) {
        allItems = OfflinePoiRepository.loadAll(context)
    }

    val ranked = remember(allItems, currentLatLon, currentAltMeters, selectedCat, searchQuery) {
        OfflinePoiIndex.query(
            items = allItems,
            currentLatLon = currentLatLon,
            currentAltMeters = currentAltMeters,
            category = selectedCat,
            searchQuery = searchQuery,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.poi_picker_title, ranked.size)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it.take(40) },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.poi_search_hint), style = MaterialTheme.typography.bodySmall) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OfflinePoiCategory.entries.forEach { cat ->
                        val labelRes = when (cat) {
                            OfflinePoiCategory.ALL -> R.string.poi_cat_all
                            OfflinePoiCategory.PEAK -> R.string.poi_cat_peak
                            OfflinePoiCategory.WATER -> R.string.poi_cat_water
                            OfflinePoiCategory.CAMP -> R.string.poi_cat_camp
                            OfflinePoiCategory.PARKING -> R.string.poi_cat_parking
                            OfflinePoiCategory.OTHER -> R.string.poi_cat_other
                        }
                        val selected = cat == selectedCat
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                width = if (selected) 1.dp else 0.5.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { selectedCat = cat },
                        ) {
                            Text(
                                text = "${cat.glyph} ${stringResource(labelRes)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                maxLines = 1,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Checkbox(
                        checked = convertGcj02,
                        onCheckedChange = { convertGcj02 = it },
                    )
                    Text(
                        stringResource(R.string.poi_gcj02_toggle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable { convertGcj02 = !convertGcj02 },
                    )
                }
                if (importStatus.isNotBlank()) {
                    Text(
                        importStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (importIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
                if (ranked.isEmpty()) {
                    Text(
                        stringResource(R.string.poi_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ranked.forEach { entry ->
                            val item = entry.item
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onSelectTarget(NavTarget(item.name, item.latitude, item.longitude))
                                    },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = "${item.category.glyph} ${item.name}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val sourceText = if (item.source == OfflinePoiSource.FAVORITE) {
                                            stringResource(R.string.poi_source_fav)
                                        } else {
                                            stringResource(R.string.poi_source_gpx, item.sourceLabel)
                                        }
                                        val metrics = buildList {
                                            entry.distanceMeters?.let { add(formatDistance(it, unitSystem)) }
                                            entry.bearingDegrees?.let { add("${it.roundToInt()}° ${azimuthDirection(it)}") }
                                            entry.elevationDeltaMeters?.let { delta ->
                                                val sign = if (delta >= 0) "+" else ""
                                                add("Δ$sign${formatAltitude(delta, unitSystem)}")
                                            }
                                            add(sourceText)
                                        }.joinToString(" · ")
                                        Text(
                                            text = metrics,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.poi_btn_nav),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(start = 4.dp),
                                        )
                                        if (item.source == OfflinePoiSource.FAVORITE) {
                                            val favId = item.id.removePrefix("fav:")
                                            Text(
                                                text = "×",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.error,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable {
                                                        com.gogogo.appgo.data.FavoritePlacesStore.remove(context, favId)
                                                        scope.launch { allItems = OfflinePoiRepository.loadAll(context) }
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        importLauncher.launch(
                            arrayOf(
                                "application/gpx+xml",
                                "application/vnd.google-earth.kml+xml",
                                "application/geo+json",
                                "application/json",
                                "text/xml",
                                "application/octet-stream",
                            )
                        )
                    },
                ) {
                    Text(stringResource(R.string.poi_import_btn))
                }
                if (allItems.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { exportLauncher.launch("AppGo_POIs.gpx") },
                    ) {
                        Text(stringResource(R.string.poi_export_btn))
                    }
                }
                OutlinedButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        },
    )
}
