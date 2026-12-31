package com.gogogo.appgo.ui.screens.history

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.data.GpxTrackDetail
import com.gogogo.appgo.domain.navigation.TrackCleanResult
import com.gogogo.appgo.domain.share.TrackReportFormatter
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.theme.appSemanticColors
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun TrimTrackDialog(
    detail: GpxTrackDetail,
    initialRange: ClosedFloatingPointRange<Float>,
    onDismiss: () -> Unit,
    onConfirm: (Float, Float) -> Unit,
) {
    var trimRange by remember(initialRange) { mutableStateOf(initialRange) }
    val startIdx = (trimRange.start * detail.points.lastIndex).toInt().coerceIn(0, detail.points.lastIndex)
    val endIdx = (trimRange.endInclusive * detail.points.lastIndex).toInt().coerceIn(startIdx + 1, detail.points.lastIndex)
    val keptCount = (endIdx - startIdx + 1).coerceAtLeast(2)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.det_trim_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(
                        R.string.det_trim_range,
                        (trimRange.start * 100).roundToInt(),
                        (trimRange.endInclusive * 100).roundToInt(),
                        keptCount,
                        detail.points.size,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                RangeSlider(
                    value = trimRange,
                    onValueChange = { next ->
                        if (next.endInclusive - next.start >= 0.05f) {
                            trimRange = next
                        }
                    },
                    valueRange = 0f..1f,
                )
                Text(
                    stringResource(R.string.det_trim_note, detail.fileName.removeSuffix(".gpx")),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(trimRange.start, trimRange.endInclusive) }) {
                Text(stringResource(R.string.det_trim_save))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
internal fun ConfirmCleanTrackDialog(
    detail: GpxTrackDetail,
    cleanPreview: TrackCleanResult,
    unitSystem: UnitSystem,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val beforeAlts = detail.points.mapNotNull { it.altitudeMeters?.takeIf(Double::isFinite) }
    val afterAlts = cleanPreview.cleanedPoints.mapNotNull { it.altitudeMeters?.takeIf(Double::isFinite) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.det_clean_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(
                        R.string.det_clean_body_v2,
                        cleanPreview.removedSpikes,
                        cleanPreview.removedDuplicates,
                        cleanPreview.repairedAltitudeSpikes,
                        cleanPreview.cleanedPoints.size,
                    ),
                )
                if (cleanPreview.repairedAltitudeSpikes > 0 && beforeAlts.isNotEmpty() && afterAlts.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = appSemanticColors().safeBg,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.det_clean_alt_preview,
                                formatAltitude(beforeAlts.min(), unitSystem),
                                formatAltitude(beforeAlts.max(), unitSystem),
                                formatAltitude(afterAlts.min(), unitSystem),
                                formatAltitude(afterAlts.max(), unitSystem),
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = appSemanticColors().safe,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) { Text(stringResource(R.string.det_clean_confirm)) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
internal fun TripReportDialog(
    detail: GpxTrackDetail,
    unitSystem: UnitSystem,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val shareRes = LocalResources.current
    val cfg = LocalConfiguration.current
    val isZh = remember(cfg) {
        val locale = if (cfg.locales.isEmpty) Locale.getDefault() else cfg.locales[0]
        locale.language.startsWith("zh")
    }
    val reportText = remember(detail, unitSystem, isZh) {
        TrackReportFormatter.format(
            detail = detail,
            unitSystem = unitSystem,
            isZh = isZh,
        )
    }
    var copied by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.report_dialog_title)) },
        text = {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
            ) {
                Text(
                    text = reportText,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, reportText)
                    }
                    runCatching {
                        ctx.startActivity(
                            Intent.createChooser(sendIntent, shareRes.getString(R.string.report_share_chooser)),
                        )
                    }
                },
            ) { Text(stringResource(R.string.action_share)) }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("AppGo Trip Report", reportText))
                        copied = true
                    },
                ) { Text(stringResource(if (copied) R.string.report_copied else R.string.report_copy_btn)) }
                OutlinedButton(onClick = onDismiss) {
                    Text(stringResource(R.string.det_close))
                }
            }
        },
    )
}
