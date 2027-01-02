package com.gogogo.appgo.ui.screens.history

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.toColorInt
import com.gogogo.appgo.R
import com.gogogo.appgo.data.GpsLogRepositoryProvider
import com.gogogo.appgo.domain.history.GalleryWaypointItem
import com.gogogo.appgo.domain.history.WaypointGalleryCollector
import com.gogogo.appgo.model.GpsLogFileItem
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.model.WaypointCategory
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.theme.AppRadii
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Offline gallery aggregating all `<wpt>` waypoints and linked photos across recorded GPX files.
 */
@Composable
fun WaypointGalleryDialog(
    files: List<GpsLogFileItem>,
    unitSystem: UnitSystem,
    onOpenTrack: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var loading by remember(files) { mutableStateOf(true) }
    var allItems by remember(files) { mutableStateOf<List<GalleryWaypointItem>>(emptyList()) }
    var selectedCategory by remember { mutableStateOf<WaypointCategory?>(null) }
    var photosOnly by remember { mutableStateOf(false) }
    var previewItem by remember { mutableStateOf<GalleryWaypointItem?>(null) }

    LaunchedEffect(files) {
        loading = true
        val collected = withContext(Dispatchers.IO) {
            val repo = GpsLogRepositoryProvider.get(context)
            val result = mutableListOf<GalleryWaypointItem>()
            files.forEach { file ->
                val detail = repo.readFileDetail(file.name).getOrNull() ?: return@forEach
                if (detail.waypoints.isNotEmpty()) {
                    val label = detail.trackName.ifBlank { file.name.removeSuffix(".gpx") }
                    detail.waypoints.forEach { wpt ->
                        result.add(GalleryWaypointItem(file.name, label, wpt))
                    }
                }
            }
            WaypointGalleryCollector.sortNewestFirst(result)
        }
        allItems = collected
        loading = false
    }

    val categoryCounts = remember(allItems) { WaypointGalleryCollector.countByCategory(allItems) }
    val photoCount = remember(allItems) { allItems.count { it.hasPhoto } }
    val filteredItems = remember(allItems, selectedCategory, photosOnly) {
        WaypointGalleryCollector.filterItems(allItems, selectedCategory, photosOnly)
    }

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
                    .heightIn(max = 680.dp)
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
                            text = stringResource(R.string.wpt_gallery_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.wpt_gallery_subtitle, allItems.size, photoCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.det_close))
                    }
                }

                when {
                    loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                        }
                    }
                    allItems.isEmpty() -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = cs.surfaceContainerLow,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.wpt_gallery_empty_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = stringResource(R.string.wpt_gallery_empty_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    else -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterChip(
                                selected = selectedCategory == null && !photosOnly,
                                onClick = {
                                    selectedCategory = null
                                    photosOnly = false
                                },
                                label = { Text("${stringResource(R.string.wpt_gallery_all)} ${allItems.size}") },
                            )
                            if (photoCount > 0) {
                                FilterChip(
                                    selected = photosOnly,
                                    onClick = { photosOnly = !photosOnly },
                                    label = { Text("${stringResource(R.string.wpt_gallery_photos)} $photoCount") },
                                )
                            }
                            categoryCounts.entries.sortedByDescending { it.value }.forEach { (cat, count) ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                    label = { Text("${cat.label} $count") },
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (filteredItems.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.wpt_gallery_filter_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 16.dp),
                                )
                            } else {
                                filteredItems.forEach { item ->
                                    val thumb = remember(item.waypoint.photoFileName) {
                                        decodeWaypointPhoto(context.filesDir, item.waypoint.photoFileName, maxPx = 220)
                                    }
                                    val dotColor = remember(item.waypoint.category.colorHex) {
                                        Color(item.waypoint.category.colorHex.toColorInt())
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { previewItem = item },
                                        shape = RoundedCornerShape(12.dp),
                                        color = cs.surfaceContainerLow,
                                        border = BorderStroke(0.75.dp, cs.outlineVariant.copy(alpha = 0.6f)),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            if (thumb != null) {
                                                Image(
                                                    bitmap = thumb.asImageBitmap(),
                                                    contentDescription = item.waypoint.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(56.dp)
                                                        .clip(RoundedCornerShape(8.dp)),
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(CircleShape)
                                                        .background(dotColor.copy(alpha = 0.16f)),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(14.dp)
                                                            .clip(CircleShape)
                                                            .background(dotColor),
                                                    )
                                                }
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = item.waypoint.name.ifBlank { item.waypoint.category.label },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "${item.waypoint.category.label} · ${item.trackLabel}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = cs.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                val altText = item.waypoint.altitudeMeters?.let { formatAltitude(it, unitSystem) }
                                                val coordText = String.format(Locale.US, "%.4f, %.4f", item.waypoint.latitude, item.waypoint.longitude)
                                                Text(
                                                    text = if (altText != null) "$altText · $coordText" else coordText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = cs.onSurfaceVariant,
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
    }

    previewItem?.let { item ->
        val fullPhoto = remember(item.waypoint.photoFileName) {
            decodeWaypointPhoto(context.filesDir, item.waypoint.photoFileName, maxPx = 960)
        }
        val dotColor = remember(item.waypoint.category.colorHex) {
            Color(item.waypoint.category.colorHex.toColorInt())
        }
        AlertDialog(
            onDismissRequest = { previewItem = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Text(
                        text = item.waypoint.name.ifBlank { item.waypoint.category.label },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (fullPhoto != null) {
                        Image(
                            bitmap = fullPhoto.asImageBitmap(),
                            contentDescription = item.waypoint.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                    }
                    Text(
                        text = "${item.waypoint.category.label} · ${item.trackLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                    )
                    val altText = item.waypoint.altitudeMeters?.let { formatAltitude(it, unitSystem) } ?: "--"
                    Text(
                        text = "${stringResource(R.string.wpt_gallery_elev_coords, altText)} ${String.format(Locale.US, "%.5f, %.5f", item.waypoint.latitude, item.waypoint.longitude)}",
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (item.waypoint.note.isNotBlank()) {
                        Text(
                            text = item.waypoint.note,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        previewItem = null
                        onDismiss()
                        onOpenTrack(item.fileName)
                    },
                ) {
                    Text(stringResource(R.string.wpt_gallery_open_track))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { previewItem = null }) {
                    Text(stringResource(R.string.det_close))
                }
            },
        )
    }
}

private fun decodeWaypointPhoto(filesDir: File, rawName: String?, maxPx: Int): Bitmap? {
    val safeName = rawName?.takeIf { it.isNotBlank() }?.let { File(it).name } ?: return null
    val file = File(File(filesDir, "waypoint_photos"), safeName)
    if (!file.exists() || !file.isFile) return null
    return runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var sample = 1
        while (opts.outWidth / sample > maxPx || opts.outHeight / sample > maxPx) sample *= 2
        BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )
    }.getOrNull()
}
