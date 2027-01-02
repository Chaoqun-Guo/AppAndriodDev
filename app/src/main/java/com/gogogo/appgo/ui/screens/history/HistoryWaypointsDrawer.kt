package com.gogogo.appgo.ui.screens.history

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.gogogo.appgo.R
import com.gogogo.appgo.data.TargetGuidanceStore
import com.gogogo.appgo.domain.navigation.NavTarget
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.model.WaypointCategory
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.common.formatDateTime
import java.io.File

/**
 * Collapsible `<wpt>` waypoint list drawer inside Track Detail, with safe downsampled photo
 * preview, one-tap compass target guidance, and edit/delete actions.
 */
@Composable
internal fun HistoryWaypointsDrawer(
    waypoints: List<GpsWaypoint>,
    unitSystem: UnitSystem,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateWaypoint: (Int, String, WaypointCategory, String) -> Unit,
    onDeleteWaypoint: (Int) -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var previewPhotoFile by remember { mutableStateOf<Pair<String, File>?>(null) }
    var editingWptIndex by remember { mutableStateOf<Int?>(null) }
    var editWptName by remember { mutableStateOf("") }
    var editWptNote by remember { mutableStateOf("") }
    var editWptCategory by remember { mutableStateOf(WaypointCategory.CAMP) }
    var deletingWptIndex by remember { mutableStateOf<Int?>(null) }

    CollapsibleSectionCard(
        title = stringResource(R.string.det_wpt_title),
        subtitle = stringResource(R.string.det_wpt_sub, waypoints.size),
        expanded = expanded,
        onToggle = onToggleExpanded,
    ) {
        waypoints.forEachIndexed { idx, wpt ->
            val photoFile = wpt.photoFileName?.let { name ->
                val f = File(File(context.filesDir, "waypoint_photos"), File(name).name)
                if (f.exists() && f.isFile) f else null
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${wpt.category.label} · ${wpt.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        wpt.altitudeMeters?.let {
                            Text(formatAltitude(it, unitSystem), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (wpt.note.isNotBlank()) {
                        Text(wpt.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "${"%.5f".format(wpt.latitude)}, ${"%.5f".format(wpt.longitude)}" +
                            if (wpt.timestampMillis > 0L) " · ${formatDateTime(wpt.timestampMillis)}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                    ) {
                        OutlinedButton(
                            onClick = {
                                val label = wpt.name.ifBlank { wpt.category.label }
                                TargetGuidanceStore.save(
                                    context,
                                    NavTarget(name = label, latitude = wpt.latitude, longitude = wpt.longitude),
                                )
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.wpt_set_target_toast, label),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(stringResource(R.string.wpt_set_target_btn), style = MaterialTheme.typography.labelSmall)
                        }
                        if (photoFile != null) {
                            OutlinedButton(
                                onClick = { previewPhotoFile = wpt.name to photoFile },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(stringResource(R.string.det_wpt_view_photo), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                editingWptIndex = idx
                                editWptName = wpt.name
                                editWptNote = wpt.note
                                editWptCategory = wpt.category
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(stringResource(R.string.wpt_edit), style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = { deletingWptIndex = idx },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                stringResource(R.string.wpt_delete),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }

    editingWptIndex?.let { idx ->
        AlertDialog(
            onDismissRequest = { editingWptIndex = null },
            title = { Text(stringResource(R.string.wpt_edit_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editWptName,
                        onValueChange = { editWptName = it },
                        label = { Text(stringResource(R.string.wpt_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        WaypointCategory.entries.forEach { cat ->
                            AssistChip(
                                onClick = { editWptCategory = cat },
                                label = { Text(cat.label) },
                                border = if (editWptCategory == cat) {
                                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                } else AssistChipDefaults.assistChipBorder(enabled = true),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = editWptNote,
                        onValueChange = { editWptNote = it },
                        label = { Text(stringResource(R.string.wpt_note_label)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateWaypoint(idx, editWptName, editWptCategory, editWptNote)
                        editingWptIndex = null
                    },
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { editingWptIndex = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    deletingWptIndex?.let { idx ->
        val targetName = waypoints.getOrNull(idx)?.name ?: ""
        AlertDialog(
            onDismissRequest = { deletingWptIndex = null },
            title = { Text(stringResource(R.string.wpt_delete_title)) },
            text = { Text(stringResource(R.string.wpt_delete_body, targetName)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteWaypoint(idx)
                        deletingWptIndex = null
                    },
                ) { Text(stringResource(R.string.wpt_delete)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { deletingWptIndex = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    previewPhotoFile?.let { (title, file) ->
        val bmp = remember(file.absolutePath) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 960 || bounds.outHeight / sample > 960) sample *= 2
                BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = sample },
                )
            }.getOrNull()
        }
        Dialog(onDismissRequest = { previewPhotoFile = null }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.det_wpt_photo_title, title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(340.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                    } else {
                        Text(stringResource(R.string.det_wpt_photo_err), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    OutlinedButton(onClick = { previewPhotoFile = null }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.det_close))
                    }
                }
            }
        }
    }
}
