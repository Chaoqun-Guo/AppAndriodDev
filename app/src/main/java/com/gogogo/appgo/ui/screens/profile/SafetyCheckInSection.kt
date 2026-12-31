package com.gogogo.appgo.ui.screens.profile

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.safety.SafetyCheckInStatus
import com.gogogo.appgo.domain.safety.SafetyCheckInTimer
import com.gogogo.appgo.service.SafetyCheckInScheduler
import com.gogogo.appgo.ui.theme.AppRadii
import com.gogogo.appgo.ui.theme.appSemanticColors
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Offline overdue-return safety check-in timer drawer inside Profile -> Pre-Hike.
 * Syncs with AlarmManager via SafetyCheckInScheduler and ticks live while active.
 */
@Composable
internal fun SafetyCheckInSection(
    expanded: Boolean,
    onToggleExpanded: (Boolean) -> Unit,
    notificationGranted: Boolean,
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val sem = appSemanticColors()
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    val isZh = remember(cfg) {
        val locale = if (cfg.locales.isEmpty) Locale.getDefault() else cfg.locales[0]
        locale.language.startsWith("zh")
    }

    var state by remember { mutableStateOf(SafetyCheckInScheduler.load(context)) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedMinutes by rememberSaveable { mutableIntStateOf(180) }
    var noteInput by rememberSaveable { mutableStateOf(state.note) }

    // Tick every second while active so countdown & overdue state stay live.
    LaunchedEffect(state.active, state.targetEpochMillis) {
        if (!state.active) return@LaunchedEffect
        while (true) {
            state = SafetyCheckInScheduler.load(context)
            nowMillis = System.currentTimeMillis()
            if (!state.active) break
            delay(1_000L)
        }
    }

    // Refresh once when user expands the drawer in case a notification action mutated prefs.
    LaunchedEffect(expanded) {
        if (expanded) {
            state = SafetyCheckInScheduler.load(context)
            nowMillis = System.currentTimeMillis()
        }
    }

    val status = SafetyCheckInTimer.status(state, nowMillis)
    val remaining = SafetyCheckInTimer.remainingMillis(state, nowMillis)
    val countdownText = SafetyCheckInTimer.formatCountdown(remaining)
    val targetClock = if (state.active) {
        SafetyCheckInTimer.formatTargetClock(state.targetEpochMillis, nowMillis)
    } else ""

    val (iconTint, badgeText, badgeFg, badgeBg, subtitle) = when (status) {
        SafetyCheckInStatus.INACTIVE -> Quintuple(
            MaterialTheme.colorScheme.onSurfaceVariant,
            stringResource(R.string.checkin_badge_off),
            sem.neutral,
            sem.neutralBg,
            stringResource(R.string.checkin_subtitle_off),
        )
        SafetyCheckInStatus.ACTIVE -> Quintuple(
            sem.safe,
            countdownText,
            sem.safe,
            sem.safeBg,
            stringResource(R.string.checkin_subtitle_active, targetClock),
        )
        SafetyCheckInStatus.WARNING -> Quintuple(
            sem.warn,
            countdownText,
            sem.warn,
            sem.warnBg,
            stringResource(R.string.checkin_subtitle_warning, targetClock),
        )
        SafetyCheckInStatus.OVERDUE -> Quintuple(
            sem.danger,
            countdownText,
            sem.danger,
            sem.dangerBg,
            stringResource(R.string.checkin_subtitle_overdue, targetClock),
        )
    }

    SettingsDrawerRow(
        icon = ProfileIconKind.SHIELD,
        iconTint = iconTint,
        title = stringResource(R.string.checkin_title),
        subtitle = subtitle,
        badgeText = badgeText,
        badgeFg = badgeFg,
        badgeBg = badgeBg,
        expanded = expanded,
        onToggle = { onToggleExpanded(!expanded) },
    ) {
        if (!notificationGranted) {
            Surface(
                shape = RoundedCornerShape(AppRadii.Control),
                color = sem.warnBg,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.checkin_notif_perm_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = sem.warn,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }

        if (!state.active) {
            Text(
                text = stringResource(R.string.checkin_duration_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(60, 120, 180, 240, 360, 480).forEach { mins ->
                    val selected = selectedMinutes == mins
                    AssistChip(
                        onClick = { selectedMinutes = mins },
                        label = {
                            Text(
                                text = stringResource(R.string.checkin_hours_chip, mins / 60),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        else AssistChipDefaults.assistChipBorder(enabled = true),
                    )
                }
            }
            OutlinedTextField(
                value = noteInput,
                onValueChange = { noteInput = it.take(80) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(AppRadii.Control),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                label = { Text(stringResource(R.string.checkin_note_label)) },
                placeholder = { Text(stringResource(R.string.checkin_note_hint), style = MaterialTheme.typography.bodySmall) },
            )
            CompactActionButton(
                onClick = {
                    val next = SafetyCheckInScheduler.start(context, selectedMinutes, noteInput)
                    nowMillis = System.currentTimeMillis()
                    state = next
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.checkin_action_start), style = MaterialTheme.typography.labelLarge)
            }
            Text(
                text = stringResource(R.string.checkin_offline_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val statusColor = when (status) {
                SafetyCheckInStatus.OVERDUE -> sem.danger
                SafetyCheckInStatus.WARNING -> sem.warn
                else -> sem.safe
            }
            val statusBg = when (status) {
                SafetyCheckInStatus.OVERDUE -> sem.dangerBg
                SafetyCheckInStatus.WARNING -> sem.warnBg
                else -> sem.safeBg
            }
            Surface(
                shape = RoundedCornerShape(AppRadii.Control),
                color = statusBg,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = when (status) {
                                SafetyCheckInStatus.OVERDUE -> stringResource(R.string.checkin_state_overdue)
                                SafetyCheckInStatus.WARNING -> stringResource(R.string.checkin_state_warning)
                                else -> stringResource(R.string.checkin_state_active)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor,
                        )
                        Text(
                            text = countdownText,
                            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { SafetyCheckInTimer.progressFraction(state, nowMillis) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = statusColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                    Text(
                        text = buildString {
                            append(stringResource(R.string.checkin_target_clock, targetClock))
                            if (state.note.isNotBlank()) {
                                append(" · ")
                                append(state.note)
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompactOutlinedButton(
                    onClick = {
                        val next = SafetyCheckInScheduler.extend(context, 30)
                        nowMillis = System.currentTimeMillis()
                        state = next
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.checkin_action_extend_30), style = MaterialTheme.typography.labelLarge)
                }
                CompactActionButton(
                    onClick = {
                        val msg = SafetyCheckInTimer.formatSafeCheckInMessage(
                            note = state.note,
                            nowMillis = System.currentTimeMillis(),
                            isZh = isZh,
                        )
                        state = SafetyCheckInScheduler.cancel(context)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, msg)
                        }
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(shareIntent, resources.getString(R.string.checkin_share_chooser))
                            )
                        }
                    },
                    modifier = Modifier.weight(1.4f),
                ) {
                    Text(stringResource(R.string.checkin_action_safe), style = MaterialTheme.typography.labelLarge)
                }
                CompactOutlinedButton(
                    onClick = { state = SafetyCheckInScheduler.cancel(context) },
                ) {
                    Text(stringResource(R.string.checkin_action_cancel), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E,
)
