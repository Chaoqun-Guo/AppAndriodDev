package com.gogogo.appgo.ui.screens.profile

import android.util.Patterns
import androidx.core.content.edit
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.model.UserProfile
import com.gogogo.appgo.service.BleHeartRateDevice
import com.gogogo.appgo.service.BleHrConnectionState
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.theme.appSemanticColors

@Composable
internal fun AccessoriesSection(
    uiState: AppUiState,
    expanded: Boolean,
    onToggleExpanded: (Boolean) -> Unit,
    onStartBleHrScan: () -> Unit,
    onStopBleHrScan: () -> Unit,
    onConnectBleHrDevice: (BleHeartRateDevice) -> Unit,
    onDisconnectBleHrDevice: () -> Unit,
) {
    val sem = appSemanticColors()
    val bleState = uiState.bleHeartRate
    val bleConnected = bleState.connectionState == BleHrConnectionState.CONNECTED

        val bleBadgeText = when (bleState.connectionState) {
            BleHrConnectionState.CONNECTED -> bleState.heartRateBpm?.let { "♥ $it bpm" } ?: stringResource(R.string.ble_hr_connected_badge)
            else -> stringResource(R.string.profile_badge_disconnected)
        }
        SettingsDrawerRow(
            icon = ProfileIconKind.HEART,
            iconTint = if (bleConnected) sem.danger else MaterialTheme.colorScheme.onSurfaceVariant,
            title = stringResource(R.string.profile_accessories_title),
            subtitle = if (bleConnected) stringResource(R.string.profile_ble_sub_connected, bleState.connectedDeviceName)
            else stringResource(R.string.profile_ble_sub_disconnected),
            badgeText = bleBadgeText,
            badgeFg = if (bleConnected) sem.danger else sem.neutral,
            badgeBg = if (bleConnected) sem.dangerBg else sem.neutralBg,
            expanded = expanded,
            onToggle = { onToggleExpanded(!expanded) },
        ) {
            Text(
                stringResource(R.string.acc_ble_subtitle),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (bleState.connectionState == BleHrConnectionState.SCANNING) {
                    CompactOutlinedButton(onClick = onStopBleHrScan, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.ble_hr_stop_scan), style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    CompactActionButton(onClick = onStartBleHrScan, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.ble_hr_scan), style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (bleConnected || bleState.connectionState == BleHrConnectionState.CONNECTING) {
                    CompactOutlinedButton(onClick = onDisconnectBleHrDevice) {
                        Text(stringResource(R.string.action_disconnect), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (bleState.statusMessage.isNotBlank()) {
                Text(
                    bleState.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (bleState.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (bleConnected && bleState.heartRateBpm != null) {
                Surface(shape = RoundedCornerShape(10.dp), color = sem.dangerBg, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.acc_ble_live_hr, bleState.connectedDeviceName.orEmpty()), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "♥ ${bleState.heartRateBpm} bpm",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = sem.danger,
                        )
                    }
                }
            }
            // High heart-rate ceiling alert config (persisted locally)
            val hrCtx = androidx.compose.ui.platform.LocalContext.current
            val hrPrefs = remember(hrCtx) { hrCtx.getSharedPreferences("appgo_hr_alert_prefs", android.content.Context.MODE_PRIVATE) }
            var hrAlertEnabled by remember { mutableStateOf(hrPrefs.getBoolean("enabled", false)) }
            var hrCeiling by remember { mutableStateOf(hrPrefs.getInt("ceiling_bpm", com.gogogo.appgo.domain.sensor.HeartRateAlertEvaluator.DEFAULT_MAX_BPM)) }
            var lastHrAlertMs by remember { mutableStateOf(0L) }
            androidx.compose.runtime.LaunchedEffect(bleState.heartRateBpm, hrAlertEnabled, hrCeiling) {
                val now = System.currentTimeMillis()
                if (com.gogogo.appgo.domain.sensor.HeartRateAlertEvaluator.shouldTriggerAlert(
                        currentBpm = bleState.heartRateBpm,
                        nowMillis = now,
                        enabled = hrAlertEnabled,
                        ceilingBpm = hrCeiling,
                        lastAlertMillis = lastHrAlertMs,
                    )
                ) {
                    lastHrAlertMs = now
                    val vib = hrCtx.getSystemService(android.os.Vibrator::class.java)
                    vib?.vibrate(android.os.VibrationEffect.createOneShot(350L, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.hr_alert_title), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.hr_alert_subtitle, hrCeiling), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = hrAlertEnabled,
                    onCheckedChange = {
                        hrAlertEnabled = it
                        hrPrefs.edit { putBoolean("enabled", it) }
                    },
                )
            }
            if (hrAlertEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(150, 165, 175, 185).forEach { bpm ->
                        val active = hrCeiling == bpm
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                            onClick = {
                                hrCeiling = bpm
                                hrPrefs.edit { putInt("ceiling_bpm", bpm) }
                            },
                        ) {
                            Text(
                                "$bpm",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (bleState.heartRateBpm != null && bleState.heartRateBpm >= hrCeiling) {
                    Text(
                        stringResource(R.string.hr_alert_active_banner, bleState.heartRateBpm, hrCeiling),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = sem.danger,
                    )
                }
            }
            if (bleState.discoveredDevices.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    bleState.discoveredDevices.forEach { dev ->
                        val isCurrent = dev.address == bleState.connectedDeviceAddress && bleConnected
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dev.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        stringResource(R.string.acc_ble_rssi, dev.address, dev.rssi),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                CompactOutlinedButton(
                                    onClick = { if (isCurrent) onDisconnectBleHrDevice() else onConnectBleHrDevice(dev) },
                                ) {
                                    Text(stringResource(if (isCurrent) R.string.action_disconnect else R.string.action_connect), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
}

@Composable
internal fun EmergencyCommsSection(
    uiState: AppUiState,
    expanded: Boolean,
    onToggleExpanded: (Boolean) -> Unit,
    onUpdateProfile: (UserProfile) -> Unit,
    onSmtpHostChange: (String) -> Unit,
    onSmtpPortChange: (Int) -> Unit,
    onSmtpUsernameChange: (String) -> Unit,
    onSmtpPasswordChange: (String) -> Unit,
    onSmtpFromEmailChange: (String) -> Unit,
    onSmtpUseTlsChange: (Boolean) -> Unit,
    onSmtpEnabledChange: (Boolean) -> Unit,
    onSendTestSmtpEmail: () -> Unit,
) {
    val sem = appSemanticColors()
    val resources = androidx.compose.ui.platform.LocalResources.current
    val smtp = uiState.settings.serviceIntegration
    val recipients = uiState.profile.shareRecipientEmails

    var contactsDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var smtpDrawerExpanded by rememberSaveable { mutableStateOf(false) }
    var newEmailInput by remember { mutableStateOf("") }
    var emailError by remember { mutableStateOf("") }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var editingEmailText by remember { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var smtpPortInput by remember(smtp.smtpPort) { mutableStateOf(smtp.smtpPort.toString()) }

        SettingsDrawerRow(
            icon = ProfileIconKind.MAIL,
            iconTint = if (recipients.isNotEmpty() || smtp.smtpActive) sem.safe else MaterialTheme.colorScheme.onSurfaceVariant,
            title = stringResource(R.string.profile_emergency_title),
            subtitle = stringResource(
                R.string.profile_emergency_subtitle,
                recipients.size,
                stringResource(if (smtp.smtpActive) R.string.profile_smtp_on else R.string.profile_smtp_off),
            ),
            badgeText = stringResource(if (smtp.smtpActive) R.string.profile_badge_ready else R.string.profile_badge_unconfigured),
            badgeFg = if (smtp.smtpActive) sem.safe else sem.neutral,
            badgeBg = if (smtp.smtpActive) sem.safeBg else sem.neutralBg,
            expanded = expanded,
            onToggle = { onToggleExpanded(!expanded) },
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsDrawerRow(
                        icon = ProfileIconKind.MAIL,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = stringResource(R.string.profile_contacts_title),
                        subtitle = if (recipients.isEmpty()) stringResource(R.string.em_contacts_empty) else stringResource(R.string.em_contacts_saved, recipients.size),
                        badgeText = if (recipients.isNotEmpty()) stringResource(R.string.em_contacts_badge, recipients.size) else null,
                        badgeFg = sem.safe,
                        badgeBg = sem.safeBg,
                        expanded = contactsDrawerExpanded,
                        onToggle = { contactsDrawerExpanded = !contactsDrawerExpanded },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = newEmailInput,
                                onValueChange = {
                                    newEmailInput = it
                                    emailError = ""
                                },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                label = { Text(stringResource(R.string.profile_contacts_add_label)) },
                            )
                            CompactActionButton(
                                onClick = {
                                    val candidate = newEmailInput.trim()
                                    when {
                                        candidate.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(candidate).matches() -> {
                                            emailError = resources.getString(R.string.em_email_invalid)
                                        }
                                        recipients.any { it.equals(candidate, ignoreCase = true) } -> {
                                            emailError = resources.getString(R.string.em_email_exists)
                                        }
                                        else -> {
                                            onUpdateProfile(uiState.profile.copy(shareRecipientEmails = recipients + candidate))
                                            newEmailInput = ""
                                            emailError = ""
                                        }
                                    }
                                },
                            ) { Text(stringResource(R.string.profile_contacts_add_btn), style = MaterialTheme.typography.labelLarge) }
                        }
                        if (emailError.isNotBlank()) {
                            Text(emailError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        recipients.forEachIndexed { idx, email ->
                            if (editingIndex == idx) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = editingEmailText,
                                        onValueChange = {
                                            editingEmailText = it
                                            emailError = ""
                                        },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                        label = { Text(stringResource(R.string.profile_contacts_edit_label)) },
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val updated = editingEmailText.trim()
                                            if (updated.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(updated).matches()) {
                                                emailError = resources.getString(R.string.em_email_invalid)
                                            } else {
                                                val next = recipients.toMutableList().apply { this[idx] = updated }
                                                onUpdateProfile(uiState.profile.copy(shareRecipientEmails = next))
                                                editingIndex = null
                                                editingEmailText = ""
                                                emailError = ""
                                            }
                                        },
                                    ) { Text(stringResource(R.string.action_save)) }
                                    OutlinedButton(
                                        onClick = {
                                            editingIndex = null
                                            editingEmailText = ""
                                        },
                                    ) { Text(stringResource(R.string.action_cancel)) }
                                }
                            } else {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(email, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            CompactOutlinedButton(
                                                onClick = {
                                                    editingIndex = idx
                                                    editingEmailText = email
                                                },
                                            ) { Text(stringResource(R.string.profile_contacts_edit_btn), style = MaterialTheme.typography.labelLarge) }
                                            CompactOutlinedButton(
                                                onClick = {
                                                    val next = recipients.filterIndexed { i, _ -> i != idx }
                                                    onUpdateProfile(uiState.profile.copy(shareRecipientEmails = next))
                                                },
                                            ) { Text(stringResource(R.string.action_delete), color = sem.danger, style = MaterialTheme.typography.labelLarge) }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        val phones = uiState.profile.emergencyPhones
                        var newPhoneInput by remember { mutableStateOf("") }
                        var phoneError by remember { mutableStateOf("") }
                        Text(
                            stringResource(R.string.em_phone_section),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = newPhoneInput,
                                onValueChange = {
                                    newPhoneInput = it.filter { ch -> ch.isDigit() || ch == '+' || ch == '-' || ch == ' ' }.take(20)
                                    phoneError = ""
                                },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                label = { Text(stringResource(R.string.em_phone_add_label)) },
                            )
                            CompactActionButton(
                                onClick = {
                                    val candidate = newPhoneInput.trim().replace(" ", "")
                                    val digits = candidate.count { it.isDigit() }
                                    when {
                                        digits < 5 -> phoneError = resources.getString(R.string.em_phone_invalid)
                                        phones.any { it == candidate } -> phoneError = resources.getString(R.string.em_phone_exists)
                                        else -> {
                                            onUpdateProfile(uiState.profile.copy(emergencyPhones = phones + candidate))
                                            newPhoneInput = ""
                                            phoneError = ""
                                        }
                                    }
                                },
                            ) { Text(stringResource(R.string.profile_contacts_add_btn), style = MaterialTheme.typography.labelLarge) }
                        }
                        if (phoneError.isNotBlank()) {
                            Text(phoneError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        phones.forEachIndexed { idx, phone ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(phone, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    CompactOutlinedButton(
                                        onClick = {
                                            val next = phones.filterIndexed { i, _ -> i != idx }
                                            onUpdateProfile(uiState.profile.copy(emergencyPhones = next))
                                        },
                                    ) { Text(stringResource(R.string.action_delete), color = sem.danger, style = MaterialTheme.typography.labelLarge) }
                                }
                            }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(start = 54.dp, end = 14.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    SettingsDrawerRow(
                        icon = ProfileIconKind.LOCK,
                        iconTint = if (smtp.smtpActive) sem.safe else MaterialTheme.colorScheme.onSurfaceVariant,
                        title = stringResource(R.string.profile_smtp_title),
                        subtitle = stringResource(R.string.profile_smtp_subtitle),
                        badgeText = stringResource(if (smtp.smtpActive) R.string.em_smtp_on else R.string.em_smtp_off),
                        badgeFg = if (smtp.smtpActive) sem.safe else sem.neutral,
                        badgeBg = if (smtp.smtpActive) sem.safeBg else sem.neutralBg,
                        expanded = smtpDrawerExpanded,
                        onToggle = { smtpDrawerExpanded = !smtpDrawerExpanded },
                    ) {
                        OutlinedTextField(
                            value = smtp.smtpHost,
                            onValueChange = onSmtpHostChange,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text(stringResource(R.string.profile_smtp_host_label)) },
                        )
                        OutlinedTextField(
                            value = smtpPortInput,
                            onValueChange = {
                                smtpPortInput = it
                                it.toIntOrNull()?.let(onSmtpPortChange)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            label = { Text(stringResource(R.string.profile_smtp_port_label)) },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.profile_smtp_tls_toggle))
                            Switch(checked = smtp.smtpUseTls, onCheckedChange = onSmtpUseTlsChange)
                        }
                        OutlinedTextField(
                            value = smtp.smtpUsername,
                            onValueChange = onSmtpUsernameChange,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text(stringResource(R.string.profile_smtp_user_label)) },
                        )
                        OutlinedTextField(
                            value = smtp.smtpPassword,
                            onValueChange = onSmtpPasswordChange,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            label = { Text(stringResource(R.string.profile_smtp_pass_label)) },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.profile_smtp_show_pass), style = MaterialTheme.typography.bodySmall)
                            Switch(checked = passwordVisible, onCheckedChange = { passwordVisible = it })
                        }
                        OutlinedTextField(
                            value = smtp.smtpFromEmail,
                            onValueChange = onSmtpFromEmailChange,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            label = { Text(stringResource(R.string.profile_smtp_from_label)) },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.profile_smtp_enable_toggle))
                            Switch(
                                checked = smtp.smtpEnabled,
                                onCheckedChange = onSmtpEnabledChange,
                                enabled = smtp.smtpConfigured,
                            )
                        }
                        CompactActionButton(
                            onClick = onSendTestSmtpEmail,
                            enabled = !uiState.shareEmailSending,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(if (uiState.shareEmailSending) R.string.em_smtp_sending else R.string.em_smtp_send_test), style = MaterialTheme.typography.labelLarge)
                        }
                        if (uiState.shareEmailStatus.isNotBlank()) {
                            Text(
                                uiState.shareEmailStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (uiState.shareEmailStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
}
