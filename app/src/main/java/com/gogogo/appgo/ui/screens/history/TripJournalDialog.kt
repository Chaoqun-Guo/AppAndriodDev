package com.gogogo.appgo.ui.screens.history

import android.content.Context
import android.content.Intent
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.edit
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.journal.TripJournalEntry
import com.gogogo.appgo.domain.journal.TripJournalStore
import com.gogogo.appgo.model.GpsLogFileItem
import com.gogogo.appgo.ui.theme.AppLanguageHelper
import com.gogogo.appgo.ui.theme.AppRadii
import java.time.LocalDate
import java.util.Locale

private const val PREFS_TRIP_JOURNAL = "appgo_trip_journal"
private const val KEY_ENTRIES = "entries_json"

/**
 * Offline multi-day trip & camp journal dialog with track quick-fill and Markdown export/share.
 */
@Composable
fun TripJournalDialog(
    recentTracks: List<GpsLogFileItem>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val prefs = remember(context) { context.getSharedPreferences(PREFS_TRIP_JOURNAL, Context.MODE_PRIVATE) }
    var entries by remember { mutableStateOf(TripJournalStore.fromJson(prefs.getString(KEY_ENTRIES, null))) }

    var title by remember { mutableStateOf("") }
    var weather by remember { mutableStateOf("") }
    var camp by remember { mutableStateOf("") }
    var water by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var distKm by remember { mutableStateOf(0.0) }
    var climbM by remember { mutableStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }

    fun persist(next: List<TripJournalEntry>) {
        entries = next
        prefs.edit { putString(KEY_ENTRIES, TripJournalStore.toJson(next)) }
    }

    val shareTitle = stringResource(R.string.journal_share_btn)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 20.dp),
            shape = RoundedCornerShape(AppRadii.XL),
            color = cs.surfaceContainerLowest,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 700.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.journal_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(R.string.journal_subtitle, entries.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    if (entries.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                val langTag = AppLanguageHelper.currentLanguageTag(context)
                                val isZh = if (langTag.isNotBlank()) langTag.startsWith("zh", true)
                                else Locale.getDefault().language.equals("zh", true)
                                val md = TripJournalStore.formatMarkdown(entries, isZh)
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, md)
                                }
                                context.startActivity(Intent.createChooser(intent, shareTitle))
                            },
                        ) { Text(shareTitle) }
                    }
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.det_close)) }
                }

                // Quick-fill from recorded GPX tracks
                val validRecent = remember(recentTracks) {
                    recentTracks.filter { it.totalDistanceMeters > 10.0 }.take(5)
                }
                if (validRecent.isNotEmpty()) {
                    Text(stringResource(R.string.journal_fill_hint), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        validRecent.forEach { t ->
                            AssistChip(
                                onClick = {
                                    title = t.name.removeSuffix(".gpx")
                                    distKm = t.totalDistanceMeters / 1000.0
                                    climbM = t.totalElevationGainMeters.toInt()
                                },
                                label = { Text(t.name.removeSuffix(".gpx").take(14), style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.journal_field_title)) },
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = weather,
                        onValueChange = { weather = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text(stringResource(R.string.journal_field_weather)) },
                    )
                    OutlinedTextField(
                        value = camp,
                        onValueChange = { camp = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text(stringResource(R.string.journal_field_camp)) },
                    )
                }
                OutlinedTextField(
                    value = water,
                    onValueChange = { water = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.journal_field_water)) },
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                    label = { Text(stringResource(R.string.journal_field_note)) },
                )
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = title.isNotBlank(),
                    onClick = {
                        val entry = TripJournalEntry(
                            id = "tj_${System.currentTimeMillis()}",
                            title = title.trim(),
                            dateLabel = LocalDate.now().toString(),
                            distanceKm = distKm,
                            climbMeters = climbM,
                            weatherNote = weather.trim(),
                            campStatus = camp.trim(),
                            waterSupply = water.trim(),
                            notes = note.trim(),
                            updatedAtMs = System.currentTimeMillis(),
                        )
                        persist(listOf(entry) + entries)
                        title = ""
                        weather = ""
                        camp = ""
                        water = ""
                        note = ""
                        distKm = 0.0
                        climbM = 0
                    },
                ) {
                    Text(stringResource(R.string.journal_add_btn))
                }

                if (entries.isNotEmpty()) {
                    HorizontalDivider()
                    val totalDist = entries.sumOf { it.distanceKm }
                    val totalClimb = entries.sumOf { it.climbMeters }
                    Text(
                        text = stringResource(
                            R.string.journal_totals_fmt,
                            entries.size,
                            String.format(Locale.US, "%.2f", totalDist),
                            totalClimb,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary,
                    )
                    if (entries.size >= 2) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.journal_search_hint), style = MaterialTheme.typography.bodySmall) },
                        )
                    }
                    val q = searchQuery.trim().lowercase()
                    val shownEntries = remember(entries, q) {
                        if (q.isBlank()) entries else entries.filter { e ->
                            listOf(e.title, e.dateLabel, e.weatherNote, e.campStatus, e.waterSupply, e.notes)
                                .any { it.lowercase().contains(q) }
                        }
                    }
                    shownEntries.forEach { e ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = cs.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "${e.title} · ${e.dateLabel}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        "×",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = cs.onSurfaceVariant,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable { persist(entries.filterNot { it.id == e.id }) }
                                            .padding(horizontal = 6.dp),
                                    )
                                }
                                if (e.distanceKm > 0.0 || e.climbMeters > 0) {
                                    Text(
                                        String.format(Locale.US, "%.2f km · +%d m", e.distanceKm, e.climbMeters),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.primary,
                                    )
                                }
                                val meta = listOfNotNull(
                                    e.weatherNote.takeIf { it.isNotBlank() },
                                    e.campStatus.takeIf { it.isNotBlank() },
                                    e.waterSupply.takeIf { it.isNotBlank() },
                                ).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(meta, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                }
                                if (e.notes.isNotBlank()) {
                                    Text(e.notes, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
