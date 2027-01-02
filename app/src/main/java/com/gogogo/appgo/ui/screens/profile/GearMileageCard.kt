package com.gogogo.appgo.ui.screens.profile

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.checklist.GearMileageItem
import com.gogogo.appgo.domain.checklist.GearMileageTracker
import com.gogogo.appgo.model.GpsLogFileItem
import com.gogogo.appgo.ui.theme.AppRadii
import com.gogogo.appgo.ui.theme.appSemanticColors

private const val KEY_MILEAGE_ITEMS = "mileage_items_json"

/**
 * Compact offline gear wear & mileage tracker computed strictly from recorded GPX tracks.
 */
@Composable
internal fun GearMileageCard(
    tracks: List<GpsLogFileItem>,
) {
    val context = LocalContext.current
    val sem = appSemanticColors()
    val prefs = remember(context) { context.getSharedPreferences("appgo_gear_checklist", Context.MODE_PRIVATE) }
    var items by remember { mutableStateOf(GearMileageTracker.fromJson(prefs.getString(KEY_MILEAGE_ITEMS, null))) }
    var nameInput by remember { mutableStateOf("") }
    var limitInput by remember { mutableStateOf("600") }
    var selectedCategory by remember { mutableStateOf("ALL") }

    val categoryOptions = listOf(
        "ALL" to stringResource(R.string.gear_mileage_cat_all),
        "HIKE" to stringResource(R.string.gear_mileage_cat_hike),
        "BIKE" to stringResource(R.string.gear_mileage_cat_bike),
        "RUN" to stringResource(R.string.gear_mileage_cat_run),
    )

    val alertCount = remember(items, tracks) {
        items.count { item ->
            val p = GearMileageTracker.computeProgress(item, tracks)
            p.isWarning || p.isOverLimit
        }
    }

    fun persist(next: List<GearMileageItem>) {
        items = next
        prefs.edit { putString(KEY_MILEAGE_ITEMS, GearMileageTracker.toJson(next)) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.gear_mileage_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            if (alertCount > 0) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = sem.warnBg,
                ) {
                    Text(
                        text = stringResource(R.string.gear_mileage_alert_count, alertCount),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = sem.warn,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
        if (items.isEmpty()) {
            Text(
                text = stringResource(R.string.gear_mileage_empty),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            items.forEach { item ->
                val prog = remember(item, tracks) { GearMileageTracker.computeProgress(item, tracks) }
                val barColor = when {
                    prog.isOverLimit -> sem.danger
                    prog.isWarning -> sem.warn
                    else -> MaterialTheme.colorScheme.primary
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                val catLabel = categoryOptions.firstOrNull { it.first == item.categoryFilter }?.second
                                    ?: item.categoryFilter
                                val remainKm = (prog.limitKm - prog.usedKm).coerceAtLeast(0.0)
                                Text(
                                    text = stringResource(
                                        R.string.gear_mileage_meta,
                                        catLabel,
                                        "%.1f".format(remainKm),
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.gear_mileage_ratio,
                                        "%.1f".format(prog.usedKm),
                                        "%.0f".format(prog.limitKm),
                                    ),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (prog.isOverLimit || prog.isWarning) barColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (prog.isOverLimit || prog.isWarning) FontWeight.Bold else FontWeight.Normal,
                                )
                                Text(
                                    text = stringResource(R.string.gear_mileage_reset_btn),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable {
                                            persist(
                                                items.map { existing ->
                                                    if (existing.id == item.id) {
                                                        existing.copy(startEpochMillis = System.currentTimeMillis())
                                                    } else {
                                                        existing
                                                    }
                                                },
                                            )
                                        }
                                        .padding(horizontal = 4.dp),
                                )
                                Text(
                                    text = "×",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { persist(items.filterNot { it.id == item.id }) }
                                        .padding(horizontal = 4.dp),
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { prog.ratio.coerceIn(0f, 1f) },
                            color = barColor,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        when {
                            prog.isOverLimit -> {
                                Text(
                                    text = stringResource(R.string.gear_mileage_over_warn),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = sem.danger,
                                )
                            }
                            prog.isWarning -> {
                                Text(
                                    text = stringResource(R.string.gear_mileage_near_warn),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = sem.warn,
                                )
                            }
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            categoryOptions.forEach { (code, label) ->
                FilterChip(
                    selected = selectedCategory == code,
                    onClick = { selectedCategory = code },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                modifier = Modifier.weight(1.4f),
                singleLine = true,
                shape = RoundedCornerShape(AppRadii.Control),
                placeholder = { Text(stringResource(R.string.gear_mileage_name_hint), style = MaterialTheme.typography.bodySmall) },
            )
            OutlinedTextField(
                value = limitInput,
                onValueChange = { limitInput = it.filter { ch -> ch.isDigit() }.take(5) },
                modifier = Modifier.weight(0.8f),
                singleLine = true,
                shape = RoundedCornerShape(AppRadii.Control),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                placeholder = { Text("km", style = MaterialTheme.typography.bodySmall) },
            )
            CompactActionButton(
                enabled = nameInput.isNotBlank() && (limitInput.toDoubleOrNull() ?: 0.0) >= 1.0,
                onClick = {
                    val limit = limitInput.toDoubleOrNull()?.coerceIn(1.0, 50_000.0) ?: 600.0
                    val next = items + GearMileageItem(
                        id = "gm_${System.currentTimeMillis()}",
                        name = nameInput.trim(),
                        startEpochMillis = System.currentTimeMillis(),
                        limitKm = limit,
                        categoryFilter = selectedCategory,
                    )
                    persist(next)
                    nameInput = ""
                },
            ) {
                Text(stringResource(R.string.gear_add_btn), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
