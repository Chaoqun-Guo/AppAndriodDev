package com.gogogo.appgo.ui.screens.profile

import androidx.core.content.edit
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.checklist.GearChecklist
import com.gogogo.appgo.domain.checklist.GearItem
import com.gogogo.appgo.domain.checklist.GearTemplate
import com.gogogo.appgo.ui.theme.AppRadii
import com.gogogo.appgo.ui.theme.appSemanticColors
import java.util.Locale

private const val GEAR_PREFS = "appgo_gear_checklist"
private const val KEY_ITEMS = "items_json"
private const val KEY_TEMPLATE = "active_template"

/**
 * Offline persistent pre-hike gear & supplies checklist drawer inside Profile -> Pre-Hike.
 */
@Composable
internal fun GearChecklistSection(
    expanded: Boolean,
    onToggleExpanded: (Boolean) -> Unit,
    tracks: List<com.gogogo.appgo.model.GpsLogFileItem> = emptyList(),
) {
    val context = LocalContext.current
    val sem = appSemanticColors()
    val prefs = remember(context) { context.getSharedPreferences(GEAR_PREFS, Context.MODE_PRIVATE) }
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    val isZh = remember(cfg) {
        val locale = if (cfg.locales.isEmpty) Locale.getDefault() else cfg.locales[0]
        locale.language.startsWith("zh")
    }

    var activeTemplate by remember {
        val saved = prefs.getString(KEY_TEMPLATE, GearTemplate.DAY_HIKE.name)
        mutableStateOf(GearTemplate.entries.firstOrNull { it.name == saved } ?: GearTemplate.DAY_HIKE)
    }
    var items by remember {
        val loaded = GearChecklist.fromJson(prefs.getString(KEY_ITEMS, null))
        mutableStateOf(loaded.ifEmpty { GearChecklist.defaultItems(activeTemplate, isZh) })
    }
    var newItemText by remember { mutableStateOf("") }

    fun persist(next: List<GearItem>, tpl: GearTemplate = activeTemplate) {
        items = next
        activeTemplate = tpl
        prefs.edit {
            putString(KEY_ITEMS, GearChecklist.toJson(next))
            putString(KEY_TEMPLATE, tpl.name)
        }
    }

    fun submitNewItem() {
        if (newItemText.isBlank()) return
        persist(GearChecklist.addCustom(items, newItemText))
        newItemText = ""
    }

    val (checkedCount, totalCount) = GearChecklist.progress(items)
    val allChecked = totalCount > 0 && checkedCount == totalCount

    SettingsDrawerRow(
        icon = ProfileIconKind.BARS,
        iconTint = if (allChecked) sem.safe else MaterialTheme.colorScheme.primary,
        title = stringResource(R.string.gear_title),
        subtitle = stringResource(R.string.gear_subtitle, checkedCount, totalCount),
        badgeText = if (allChecked) stringResource(R.string.gear_badge_done) else "$checkedCount/$totalCount",
        badgeFg = if (allChecked) sem.safe else sem.neutral,
        badgeBg = if (allChecked) sem.safeBg else sem.neutralBg,
        expanded = expanded,
        onToggle = { onToggleExpanded(!expanded) },
    ) {
        LinearProgressIndicator(
            progress = { if (totalCount > 0) checkedCount.toFloat() / totalCount.toFloat() else 0f },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = if (allChecked) sem.safe else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )

        // Scene template switchers + reset
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                GearTemplate.DAY_HIKE to R.string.gear_tpl_day,
                GearTemplate.OVERNIGHT to R.string.gear_tpl_overnight,
                GearTemplate.WINTER_ALPINE to R.string.gear_tpl_winter,
            ).forEach { (tpl, labelRes) ->
                val selected = activeTemplate == tpl
                AssistChip(
                    onClick = { persist(GearChecklist.defaultItems(tpl, isZh), tpl) },
                    label = { Text(stringResource(labelRes)) },
                    border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    else AssistChipDefaults.assistChipBorder(enabled = true),
                )
            }
            AssistChip(
                onClick = { persist(GearChecklist.resetAll(items)) },
                label = { Text(stringResource(R.string.gear_reset)) },
            )
        }

        // Gear items list
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEach { item ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadii.Control))
                        .clickable { persist(GearChecklist.toggle(items, item.id)) },
                    shape = RoundedCornerShape(AppRadii.Control),
                    color = if (item.checked) sem.safeBg else MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = item.checked,
                            onCheckedChange = { persist(GearChecklist.toggle(items, item.id)) },
                        )
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (item.checked) FontWeight.Normal else FontWeight.Medium,
                            color = if (item.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "✕",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { persist(GearChecklist.remove(items, item.id)) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        // Inline add custom gear item
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = newItemText,
                onValueChange = { newItemText = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(AppRadii.Control),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submitNewItem() }),
                placeholder = { Text(stringResource(R.string.gear_add_hint), style = MaterialTheme.typography.bodySmall) },
            )
            CompactActionButton(
                enabled = newItemText.isNotBlank(),
                onClick = { submitNewItem() },
            ) { Text(stringResource(R.string.gear_add_btn), style = MaterialTheme.typography.labelLarge) }
        }
        GearMileageCard(tracks = tracks)
    }
}
