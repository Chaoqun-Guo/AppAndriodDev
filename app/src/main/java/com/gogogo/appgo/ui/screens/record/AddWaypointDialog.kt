package com.gogogo.appgo.ui.screens.record

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.gogogo.appgo.R
import com.gogogo.appgo.model.WaypointCategory
import com.gogogo.appgo.ui.theme.appSemanticColors
import java.io.File

@Composable
internal fun AddWaypointDialog(
    latitude: Double?,
    longitude: Double?,
    altitude: Double?,
    onDismiss: () -> Unit,
    onSave: (WaypointCategory, String, String, String?) -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var category by remember { mutableStateOf(WaypointCategory.WATER) }
    var name by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var pendingPhotoName by remember { mutableStateOf<String?>(null) }
    var capturedPhotoName by remember { mutableStateOf<String?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        if (success && pendingPhotoName != null) {
            capturedPhotoName = pendingPhotoName
        } else {
            pendingPhotoName?.let { File(File(context.filesDir, "waypoint_photos"), it).delete() }
            pendingPhotoName = null
        }
    }

    val launchCamera: () -> Unit = {
        runCatching {
            val dir = File(context.filesDir, "waypoint_photos").apply { mkdirs() }
            val fileName = "wpt_${System.currentTimeMillis()}.jpg"
            val photoFile = File(dir, fileName)
            pendingPhotoName = fileName
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile,
            )
            takePictureLauncher.launch(uri)
        }.onFailure {
            pendingPhotoName = null
            Toast.makeText(
                context,
                resources.getString(
                    R.string.wp_cam_err,
                    it.message ?: resources.getString(R.string.wp_cam_err_unknown),
                ),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            Toast.makeText(context, resources.getString(R.string.wp_cam_no_perm), Toast.LENGTH_SHORT).show()
        }
    }
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotBlank()) {
                note = if (note.isBlank()) spoken else "$note $spoken"
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.wp_dialog_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(
                        R.string.wp_dialog_loc,
                        latitude?.let { "%.6f".format(it) } ?: "--",
                        longitude?.let { "%.6f".format(it) } ?: "--",
                    ) + (altitude?.let { " · ${"%.0f".format(it)}m" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WaypointCategory.entries.forEach { cat ->
                        AssistChip(
                            onClick = { category = cat },
                            label = { Text(cat.label) },
                            border = if (category == cat) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.wp_dialog_name_lbl, category.label)) },
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                    label = { Text(stringResource(R.string.wp_dialog_note_lbl)) },
                    placeholder = { Text(stringResource(R.string.wp_dialog_note_ph)) },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                launchCamera()
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                    ) {
                        Text(stringResource(if (capturedPhotoName != null) R.string.wp_dialog_photo_retake else R.string.wp_dialog_photo_take))
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                                )
                                putExtra(
                                    RecognizerIntent.EXTRA_PROMPT,
                                    resources.getString(R.string.wp_voice_prompt),
                                )
                            }
                            runCatching { speechLauncher.launch(intent) }.onFailure {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.wp_voice_unavailable),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    ) {
                        Text(stringResource(R.string.wp_voice_btn), maxLines = 1)
                    }
                    if (capturedPhotoName != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = appSemanticColors().safeBg,
                        ) {
                            Text(
                                stringResource(R.string.wp_dialog_photo_ok),
                                color = appSemanticColors().safe,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            capturedPhotoName?.let { File(File(context.filesDir, "waypoint_photos"), it).delete() }
                            onDismiss()
                        },
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = latitude != null && longitude != null,
                        onClick = { onSave(category, name, note, capturedPhotoName) },
                    ) {
                        Text(stringResource(R.string.wp_dialog_save))
                    }
                }
            }
        }
    }
}
