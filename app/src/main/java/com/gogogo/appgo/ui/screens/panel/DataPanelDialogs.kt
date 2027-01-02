package com.gogogo.appgo.ui.screens.panel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gogogo.appgo.R
import com.gogogo.appgo.data.TargetGuidanceStore
import com.gogogo.appgo.domain.navigation.NavTarget
import com.gogogo.appgo.domain.navigation.TargetGuidanceCalculator
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.ui.common.MapLibreTrackView
import com.gogogo.appgo.ui.common.TrackMapBasemap
import com.gogogo.appgo.ui.common.localizedLabel
import com.gogogo.appgo.ui.theme.AppRadii

/**
 * Dialog for picking/entering a compass straight-line target coordinate or POI.
 */
@Composable
internal fun DataPanelTargetDialog(
    currentLatLon: Pair<Double, Double>?,
    activeTarget: NavTarget?,
    targetNameInput: String,
    targetCoordInput: String,
    targetInputError: String,
    onTargetNameChange: (String) -> Unit,
    onTargetCoordChange: (String) -> Unit,
    onTargetErrorChange: (String) -> Unit,
    onOpenPoiPicker: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tgt_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenPoiPicker()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.poi_btn_open))
                }
                if (currentLatLon != null) {
                    OutlinedButton(
                        onClick = {
                            val label = targetNameInput.trim().ifBlank {
                                resources.getString(R.string.tgt_default_camp)
                            }
                            TargetGuidanceStore.save(
                                context,
                                NavTarget(
                                    name = label,
                                    latitude = currentLatLon.first,
                                    longitude = currentLatLon.second,
                                ),
                            )
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.tgt_set_current_btn))
                    }
                }
                OutlinedTextField(
                    value = targetNameInput,
                    onValueChange = { onTargetNameChange(it.take(40)) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.tgt_name_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = targetCoordInput,
                    onValueChange = {
                        onTargetCoordChange(it)
                        onTargetErrorChange("")
                    },
                    singleLine = true,
                    label = { Text(stringResource(R.string.tgt_coord_label)) },
                    placeholder = { Text("39.9845, 116.1832") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (targetInputError.isNotBlank()) {
                    Text(targetInputError, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
                if (activeTarget != null) {
                    TextButton(
                        onClick = {
                            TargetGuidanceStore.clear(context)
                            onDismiss()
                        },
                    ) {
                        Text(stringResource(R.string.tgt_clear_btn), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = TargetGuidanceCalculator.parseCoordinateOrGeoUri(targetCoordInput, targetNameInput)
                    if (parsed == null) {
                        onTargetErrorChange(resources.getString(R.string.tgt_error_invalid))
                    } else {
                        TargetGuidanceStore.save(context, parsed)
                        onDismiss()
                    }
                },
            ) { Text(stringResource(R.string.tgt_apply_btn)) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

/**
 * Full-screen preview dialog for inspecting live GPS position and reference track on MapLibre.
 */
@Composable
internal fun DataPanelMapPreviewDialog(
    livePoints: List<GpsTrackPoint>,
    referencePoints: List<GpsTrackPoint>,
    currentLatLon: Pair<Double, Double>?,
    basemap: TrackMapBasemap,
    onBasemapChange: (TrackMapBasemap) -> Unit,
    onDismiss: () -> Unit,
) {
    var recenterTrigger by remember { mutableIntStateOf(0) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.76f),
            shape = RoundedCornerShape(AppRadii.LG),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.panel_live_map_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.det_close)) }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TrackMapBasemap.entries
                        .filter { it != TrackMapBasemap.OFFLINE_CANVAS }
                        .forEach { bm ->
                            AssistChip(
                                onClick = { onBasemapChange(bm) },
                                label = { Text(bm.localizedLabel()) },
                                border = if (basemap == bm) {
                                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                } else AssistChipDefaults.assistChipBorder(enabled = true),
                            )
                        }
                    AssistChip(onClick = { recenterTrigger += 1 }, label = { Text(stringResource(R.string.rec_map_recenter)) })
                }
                MapLibreTrackView(
                    points = livePoints,
                    basemap = basemap,
                    referencePoints = referencePoints,
                    currentLocation = currentLatLon,
                    autoFollowCamera = false,
                    recenterTrigger = recenterTrigger,
                    showControls = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(AppRadii.MD)),
                )
                Text(
                    basemap.attribution,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun LocationRowCell(label: String, value: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
internal fun CompactInfoBox(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    sub: String,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
