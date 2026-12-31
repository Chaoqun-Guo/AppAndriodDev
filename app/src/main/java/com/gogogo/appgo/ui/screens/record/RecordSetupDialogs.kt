package com.gogogo.appgo.ui.screens.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.navigation.GpxNameToken

@Composable
internal fun AutoSetupDialog(
    initialPeriodInput: String,
    initialFrequencyInput: String,
    effectiveIntervalMillis: Long,
    onPeriodSecondsChange: (Int) -> Unit,
    onFrequencyChange: (Int) -> Unit,
    onStartAutoRecord: () -> Unit,
    onBack: () -> Unit,
) {
    var periodInput by remember(initialPeriodInput) { mutableStateOf(initialPeriodInput) }
    var frequencyInput by remember(initialFrequencyInput) { mutableStateOf(initialFrequencyInput) }
    AlertDialog(
        onDismissRequest = onBack,
        title = { Text(stringResource(R.string.rec_auto_setup_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = periodInput,
                        onValueChange = {
                            periodInput = it
                            it.toIntOrNull()?.let(onPeriodSecondsChange)
                        },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text(stringResource(R.string.rec_period_sec)) },
                    )
                    OutlinedTextField(
                        value = frequencyInput,
                        onValueChange = {
                            frequencyInput = it
                            it.toIntOrNull()?.let(onFrequencyChange)
                        },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text(stringResource(R.string.rec_freq_per_period)) },
                    )
                }
                Text(
                    stringResource(R.string.rec_auto_interval_hint, "%.1f".format(effectiveIntervalMillis / 1000.0)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = onStartAutoRecord) {
                Text(stringResource(R.string.rec_auto_start_bg))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onBack) {
                Text(stringResource(R.string.rec_btn_back))
            }
        },
    )
}

@Composable
internal fun CustomLiteralTokenDialog(
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rec_custom_lit_title)) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.rec_custom_lit_hint)) },
            )
        },
        confirmButton = {
            Button(
                enabled = input.isNotBlank(),
                onClick = { onAdd(input.trim()) },
            ) { Text(stringResource(R.string.rec_custom_lit_add)) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
internal fun SaveGpxPresetDialog(
    customTokens: List<GpxNameToken>,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var nameInput by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rec_save_preset_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(R.string.rec_save_preset_combo, customTokens.joinToString(" + ") { it.displayLabel() }),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.rec_save_preset_hint)) },
                )
            }
        },
        confirmButton = {
            Button(
                enabled = nameInput.isNotBlank(),
                onClick = { onSave(nameInput.trim()) },
            ) { Text(stringResource(R.string.rec_save_preset_btn)) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
