package com.gogogo.appgo.ui.screens.record

import android.content.SharedPreferences
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.navigation.GpxNamePreset
import com.gogogo.appgo.domain.navigation.GpxNameTemplate
import com.gogogo.appgo.domain.navigation.GpxNameToken
import com.gogogo.appgo.domain.navigation.GpxNameTokenType
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.common.CollapsibleSectionCard
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Collapsible GPX track naming, template tags, activity chips, and custom token preset builder.
 */
@Composable
internal fun RecordNamingPresetCard(
    uiState: AppUiState,
    previewName: String,
    settingsPrefs: SharedPreferences,
    namingDrawerExpanded: Boolean,
    onToggleNamingDrawer: () -> Unit,
    builderExpanded: Boolean,
    onToggleBuilder: () -> Unit,
    timeDrawerExpanded: Boolean,
    onToggleTimeDrawer: () -> Unit,
    selectedTemplate: GpxNameTemplate,
    onSelectTemplate: (GpxNameTemplate) -> Unit,
    selectedActivity: String,
    onSelectActivity: (String) -> Unit,
    customTokens: List<GpxNameToken>,
    onCustomTokensChange: (List<GpxNameToken>) -> Unit,
    onApplyTokens: (List<GpxNameToken>) -> Unit,
    onOpenCustomLiteralDialog: () -> Unit,
    onOpenSavePresetDialog: () -> Unit,
    onFileNameChange: (String) -> Unit,
    onDateTimeChange: (LocalDateTime) -> Unit,
    onCreateFile: () -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
) {
    CollapsibleSectionCard(
        title = stringResource(R.string.rec_naming_title),
        subtitle = stringResource(R.string.rec_saves_as, previewName),
        expanded = namingDrawerExpanded,
        onToggle = onToggleNamingDrawer,
    ) {
        OutlinedTextField(
            value = uiState.gpsLogFileName,
            onValueChange = onFileNameChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            label = { Text(stringResource(R.string.record_gpx_name_label)) },
            placeholder = { Text(previewName.removeSuffix(".gpx")) },
        )
        Text(
            stringResource(R.string.rec_templates_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            GpxNameTemplate.entries.forEach { tpl ->
                val tplDisplay = when (tpl) {
                    GpxNameTemplate.DATE -> stringResource(R.string.tmpl_date)
                    GpxNameTemplate.DATE_TIME -> stringResource(R.string.tmpl_date_time)
                    GpxNameTemplate.LOCATION -> stringResource(R.string.tmpl_location)
                    GpxNameTemplate.DATE_LOCATION -> stringResource(R.string.tmpl_date_location)
                }
                AssistChip(
                    onClick = {
                        onSelectTemplate(tpl)
                        settingsPrefs.edit { putString("last_gpx_name_template", tpl.name) }
                        val now = LocalDateTime.now()
                        onDateTimeChange(now)
                        onFileNameChange(
                            GpxNamePreset.build(
                                template = tpl,
                                dateTime = now,
                                addressText = uiState.currentAddressText,
                                activityTag = selectedActivity,
                                fallbackLat = uiState.currentLatitude,
                                fallbackLon = uiState.currentLongitude,
                            ),
                        )
                    },
                    label = { Text(tplDisplay) },
                    border = if (selectedTemplate == tpl) {
                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    } else AssistChipDefaults.assistChipBorder(enabled = true),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            GpxNamePreset.ACTIVITY_TAGS.forEach { tag ->
                val tagDisplay = when (tag) {
                    "徒步" -> stringResource(R.string.act_hike)
                    "跑步" -> stringResource(R.string.act_run)
                    "骑行" -> stringResource(R.string.act_bike)
                    "越野" -> stringResource(R.string.act_trail)
                    "攀登" -> stringResource(R.string.act_climb)
                    "露营" -> stringResource(R.string.act_camp)
                    else -> tag
                }
                AssistChip(
                    onClick = {
                        onSelectActivity(tag)
                        onFileNameChange(
                            GpxNamePreset.build(
                                template = selectedTemplate,
                                dateTime = uiState.gpsLogDateTime,
                                addressText = uiState.currentAddressText,
                                activityTag = tag,
                                fallbackLat = uiState.currentLatitude,
                                fallbackLon = uiState.currentLongitude,
                            ),
                        )
                    },
                    label = { Text(tagDisplay) },
                    border = if (selectedActivity == tag) {
                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    } else AssistChipDefaults.assistChipBorder(enabled = true),
                )
            }
        }
        if (uiState.savedGpxPresets.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                uiState.savedGpxPresets.forEach { preset ->
                    AssistChip(
                        onClick = {
                            onCustomTokensChange(preset.tokens)
                            onApplyTokens(preset.tokens)
                        },
                        label = { Text("★ ${preset.name}") },
                        border = AssistChipDefaults.assistChipBorder(enabled = true),
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggleBuilder)
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.rec_custom_tokens, customTokens.joinToString(" + ") { it.displayLabel() }),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            Text(
                stringResource(if (builderExpanded) R.string.rec_hide else R.string.rec_edit),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        AnimatedVisibility(visible = builderExpanded) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        customTokens.forEachIndexed { idx, tok ->
                            AssistChip(
                                onClick = {
                                    val next = customTokens.filterIndexed { i, _ -> i != idx }
                                    onCustomTokensChange(next)
                                    onApplyTokens(next)
                                },
                                label = { Text("${tok.displayLabel()} ×") },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            GpxNameTokenType.DATE,
                            GpxNameTokenType.TIME,
                            GpxNameTokenType.LOCATION,
                            GpxNameTokenType.ACTIVITY,
                            GpxNameTokenType.ALTITUDE,
                        ).forEach { type ->
                            AssistChip(
                                onClick = {
                                    val next = customTokens + GpxNameToken(type)
                                    onCustomTokensChange(next)
                                    onApplyTokens(next)
                                },
                                label = { Text("+ ${type.label}") },
                                border = AssistChipDefaults.assistChipBorder(enabled = true),
                            )
                        }
                        AssistChip(
                            onClick = onOpenCustomLiteralDialog,
                            label = { Text(stringResource(R.string.rec_add_custom_word)) },
                            border = AssistChipDefaults.assistChipBorder(enabled = true),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            modifier = Modifier.weight(1f),
                            enabled = customTokens.isNotEmpty(),
                            onClick = { onApplyTokens(customTokens) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) { Text(stringResource(R.string.rec_apply_tokens)) }
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            enabled = customTokens.isNotEmpty(),
                            onClick = onOpenSavePresetDialog,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) { Text(stringResource(R.string.rec_save_preset)) }
                    }
                    if (uiState.savedGpxPresets.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            uiState.savedGpxPresets.forEach { preset ->
                                AssistChip(
                                    onClick = { onDeleteCustomPreset(preset.name) },
                                    label = { Text(stringResource(R.string.rec_delete_preset_chip, preset.name)) },
                                    border = AssistChipDefaults.assistChipBorder(enabled = true),
                                )
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggleTimeDrawer)
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.rec_timestamp, uiState.gpsLogDateTime.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(if (timeDrawerExpanded) R.string.rec_hide else R.string.rec_more),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        AnimatedVisibility(visible = timeDrawerExpanded) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = { onDateTimeChange(LocalDateTime.now()) },
                ) { Text(stringResource(R.string.rec_refresh_time)) }
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = onCreateFile,
                ) { Text(stringResource(R.string.rec_precreate_file)) }
            }
        }
    }
}
