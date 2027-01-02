package com.gogogo.appgo.ui.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.gogogo.appgo.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import com.gogogo.appgo.domain.safety.SosSignalController
import com.gogogo.appgo.ui.theme.appSemanticColors

@Composable
fun SosDialog(
    message: String,
    isOffline: Boolean,
    hasSmtpConfigured: Boolean,
    emailSending: Boolean,
    emailStatus: String,
    emailStatusIsError: Boolean,
    emergencyPhones: List<String> = emptyList(),
    onSendEmail: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val signalController = remember(context) { SosSignalController(context) }
    var torchActive by remember { mutableStateOf(false) }
    var whistleActive by remember { mutableStateOf(false) }
    val sem = appSemanticColors()

    DisposableEffect(signalController) {
        onDispose { signalController.stopAll() }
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.sos_dialog_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = appSemanticColors().danger,
                    )
                    if (isOffline) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = appSemanticColors().dangerBg,
                        ) {
                            Text(
                                stringResource(R.string.sos_offline_badge),
                                color = appSemanticColors().danger,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                if (isOffline) {
                    Text(
                        stringResource(R.string.sos_offline_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = appSemanticColors().danger,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp),
                    )
                }

                // Channel 1: SMS (works even with no mobile data; prefills saved emergency phones!)
                val smsTarget = emergencyPhones.map { it.trim() }.filter { it.isNotBlank() }.joinToString(";")
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SENDTO, "smsto:$smsTarget".toUri()).apply {
                            putExtra("sms_body", message)
                        }
                        runCatching { context.startActivity(intent) }.onFailure {
                            Toast.makeText(context, resources.getString(R.string.sos_no_sms_app), Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = com.gogogo.appgo.ui.theme.appSemanticColors().sosSurface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (emergencyPhones.isNotEmpty()) {
                            stringResource(R.string.sos_send_sms_prefilled, emergencyPhones.size)
                        } else {
                            stringResource(R.string.sos_send_sms)
                        },
                        color = Color.White,
                    )
                }

                // Channel 1b: One-tap emergency dialer (ACTION_DIAL needs zero CALL_PHONE permission)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val primaryPhone = emergencyPhones.firstOrNull()?.takeIf { it.isNotBlank() }
                    val dialTargets = buildList {
                        if (primaryPhone != null) add(resources.getString(R.string.sos_dial_contact) to primaryPhone)
                        add("120" to "120")
                        add("110" to "110")
                        add("112" to "112")
                    }
                    dialTargets.forEach { (label, number) ->
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, sem.danger.copy(alpha = 0.65f)),
                            onClick = {
                                val dial = Intent(Intent.ACTION_DIAL, "tel:$number".toUri())
                                runCatching { context.startActivity(dial) }.onFailure {
                                    Toast.makeText(context, resources.getString(R.string.sos_no_dialer), Toast.LENGTH_SHORT).show()
                                }
                            },
                        ) {
                            Text(
                                text = label,
                                color = sem.danger,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                }

                // Channel 2: Encrypted SMTP email
                Button(
                    onClick = onSendEmail,
                    enabled = !emailSending && hasSmtpConfigured && !isOffline,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        when {
                            emailSending -> stringResource(R.string.sos_email_sending)
                            isOffline -> stringResource(R.string.sos_email_offline)
                            !hasSmtpConfigured -> stringResource(R.string.sos_email_unconfigured)
                            else -> stringResource(R.string.sos_email_send)
                        }
                    )
                }

                if (emailStatus.isNotBlank()) {
                    Text(
                        emailStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (emailStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }

                // Offline physical rescue signals: Morse SOS flashlight & 3 kHz whistle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, if (torchActive) sem.warn else MaterialTheme.colorScheme.outline),
                        onClick = {
                            if (torchActive) {
                                signalController.stopMorseTorch()
                                torchActive = false
                            } else {
                                if (!signalController.hasFlashlight()) {
                                    Toast.makeText(context, resources.getString(R.string.sos_no_torch), Toast.LENGTH_SHORT).show()
                                } else {
                                    torchActive = true
                                    signalController.startMorseTorch {
                                        torchActive = false
                                    }
                                }
                            }
                        },
                    ) {
                        Text(
                            if (torchActive) stringResource(R.string.sos_torch_stop) else stringResource(R.string.sos_torch_start),
                            color = if (torchActive) sem.warn else MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, if (whistleActive) sem.danger else MaterialTheme.colorScheme.outline),
                        onClick = {
                            if (whistleActive) {
                                signalController.stopWhistle()
                                whistleActive = false
                            } else {
                                whistleActive = true
                                signalController.startWhistle()
                            }
                        },
                    ) {
                        Text(
                            if (whistleActive) stringResource(R.string.sos_whistle_stop) else stringResource(R.string.sos_whistle_start),
                            color = if (whistleActive) sem.danger else MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                // Channel 3 & 4: Copy & System Share
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("AppGo SOS", message))
                            Toast.makeText(context, resources.getString(R.string.sos_copied), Toast.LENGTH_SHORT).show()
                        },
                    ) { Text(stringResource(R.string.sos_copy_info)) }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, resources.getString(R.string.sos_share_subject))
                                putExtra(Intent.EXTRA_TEXT, message)
                            }
                            runCatching { context.startActivity(Intent.createChooser(share, resources.getString(R.string.sos_share_chooser))) }
                        },
                    ) { Text(stringResource(R.string.sos_system_share)) }
                }

                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.weather_close))
                }
            }
        }
    }
}
