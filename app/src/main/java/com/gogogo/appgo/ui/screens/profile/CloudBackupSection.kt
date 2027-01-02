package com.gogogo.appgo.ui.screens.profile

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.gogogo.appgo.R
import com.gogogo.appgo.data.WebDavBackupHelper
import com.gogogo.appgo.data.WebDavBackupItem
import com.gogogo.appgo.data.WebDavConfig
import com.gogogo.appgo.ui.AppUiState
import com.gogogo.appgo.ui.theme.appSemanticColors
import java.time.LocalDate

private const val GOOGLE_DRIVE_PACKAGE = "com.google.android.apps.docs"
private val GOOGLE_DRIVE_INITIAL_URI: Uri = "content://com.google.android.apps.docs.storage/document/root".toUri()

private enum class BackupTab { LOCAL, GDRIVE, WEBDAV }

private class CreateZipWithOptionalDriveHint(
    private val preferGoogleDrive: Boolean,
) : ActivityResultContracts.CreateDocument("application/zip") {
    override fun createIntent(context: Context, input: String): Intent {
        return super.createIntent(context, input).apply {
            if (preferGoogleDrive && isGoogleDriveInstalled(context)) {
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, GOOGLE_DRIVE_INITIAL_URI)
            }
        }
    }
}

private class OpenZipWithOptionalDriveHint(
    private val preferGoogleDrive: Boolean,
) : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent {
        return super.createIntent(context, input).apply {
            if (preferGoogleDrive && isGoogleDriveInstalled(context)) {
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, GOOGLE_DRIVE_INITIAL_URI)
            }
        }
    }
}

private fun isGoogleDriveInstalled(context: Context): Boolean = runCatching {
    context.packageManager.getPackageInfo(GOOGLE_DRIVE_PACKAGE, PackageManager.GET_ACTIVITIES)
    true
}.getOrDefault(false)

@Composable
internal fun BackupAndRestoreSection(
    uiState: AppUiState,
    onExportBackupToUri: (Uri) -> Unit,
    onRestoreBackupFromUri: (Uri) -> Unit,
    onUpdateWebDavConfig: (WebDavConfig) -> Unit,
    onTestWebDavConnection: () -> Unit,
    onRefreshCloudBackups: () -> Unit,
    onBackupToCloud: () -> Unit,
    onRestoreFromCloud: (WebDavBackupItem) -> Unit,
    onDeleteCloudBackup: (WebDavBackupItem) -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val sem = appSemanticColors()
    val webDavCfg = uiState.cloudBackupConfig
    val driveInstalled = remember(context) { isGoogleDriveInstalled(context) }

    var expanded by rememberSaveable { mutableStateOf(false) }
    var activeTab by rememberSaveable { mutableStateOf(BackupTab.LOCAL) }

    val localExportLauncher = rememberLauncherForActivityResult(
        contract = CreateZipWithOptionalDriveHint(preferGoogleDrive = false),
    ) { uri -> if (uri != null) onExportBackupToUri(uri) }
    val localRestoreLauncher = rememberLauncherForActivityResult(
        contract = OpenZipWithOptionalDriveHint(preferGoogleDrive = false),
    ) { uri -> if (uri != null) onRestoreBackupFromUri(uri) }

    val driveExportLauncher = rememberLauncherForActivityResult(
        contract = CreateZipWithOptionalDriveHint(preferGoogleDrive = true),
    ) { uri -> if (uri != null) onExportBackupToUri(uri) }
    val driveRestoreLauncher = rememberLauncherForActivityResult(
        contract = OpenZipWithOptionalDriveHint(preferGoogleDrive = true),
    ) { uri -> if (uri != null) onRestoreBackupFromUri(uri) }

    val badgeText = if (webDavCfg.isConfigured) {
        stringResource(R.string.cloud_badge_configured)
    } else if (driveInstalled) {
        stringResource(R.string.backup_tab_gdrive)
    } else null

    SettingsDrawerRow(
        icon = ProfileIconKind.CLOUD,
        iconTint = if (webDavCfg.isConfigured || driveInstalled) sem.safe else MaterialTheme.colorScheme.primary,
        title = stringResource(R.string.backup_hub_title),
        subtitle = stringResource(R.string.backup_hub_subtitle),
        badgeText = badgeText,
        badgeFg = if (webDavCfg.isConfigured || driveInstalled) sem.safe else sem.neutral,
        badgeBg = if (webDavCfg.isConfigured || driveInstalled) sem.safeBg else sem.neutralBg,
        expanded = expanded,
        onToggle = { expanded = !expanded },
    ) {
        // Unified 3-way segmented tab rail
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BackupTabChip(
                    label = stringResource(R.string.backup_tab_local),
                    selected = activeTab == BackupTab.LOCAL,
                    modifier = Modifier.weight(1f),
                    onClick = { activeTab = BackupTab.LOCAL },
                )
                BackupTabChip(
                    label = stringResource(R.string.backup_tab_gdrive),
                    selected = activeTab == BackupTab.GDRIVE,
                    modifier = Modifier.weight(1.15f),
                    onClick = { activeTab = BackupTab.GDRIVE },
                )
                BackupTabChip(
                    label = stringResource(R.string.backup_tab_webdav),
                    selected = activeTab == BackupTab.WEBDAV,
                    modifier = Modifier.weight(1f),
                    onClick = { activeTab = BackupTab.WEBDAV },
                )
            }
        }

        when (activeTab) {
            BackupTab.LOCAL -> {
                LocalBackupTabContent(
                    status = uiState.backupStatus,
                    isError = uiState.backupStatusIsError,
                    onExport = {
                        val dateTag = LocalDate.now().toString().replace("-", "")
                        localExportLauncher.launch("AppGo_backup_$dateTag.zip")
                    },
                    onRestore = {
                        localRestoreLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                    },
                )
            }
            BackupTab.GDRIVE -> {
                GoogleDriveTabContent(
                    driveInstalled = driveInstalled,
                    status = uiState.backupStatus,
                    isError = uiState.backupStatusIsError,
                    onBackup = {
                        val dateTag = LocalDate.now().toString().replace("-", "")
                        driveExportLauncher.launch("AppGo_backup_$dateTag.zip")
                    },
                    onRestore = {
                        driveRestoreLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                    },
                    onOpenDriveApp = {
                        val launch = context.packageManager.getLaunchIntentForPackage(GOOGLE_DRIVE_PACKAGE)
                        if (launch != null) {
                            runCatching { context.startActivity(launch) }.onFailure {
                                Toast.makeText(context, resources.getString(R.string.gdrive_open_fail), Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(context, resources.getString(R.string.gdrive_open_fail), Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
            BackupTab.WEBDAV -> {
                WebDavTabContent(
                    uiState = uiState,
                    onUpdateConfig = onUpdateWebDavConfig,
                    onTestConnection = onTestWebDavConnection,
                    onRefreshList = onRefreshCloudBackups,
                    onBackupNow = onBackupToCloud,
                    onRestoreItem = onRestoreFromCloud,
                    onDeleteItem = onDeleteCloudBackup,
                )
            }
        }
    }
}

@Composable
private fun BackupTabChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(9.dp),
        color = if (selected) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = if (selected) 1.dp else 0.dp,
        border = if (selected) BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant) else null,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LocalBackupTabContent(
    status: String,
    isError: Boolean,
    onExport: () -> Unit,
    onRestore: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(R.string.backup_payload_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                stringResource(R.string.backup_payload_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CompactActionButton(
            modifier = Modifier.weight(1f),
            onClick = onExport,
        ) { Text(stringResource(R.string.profile_backup_export), style = MaterialTheme.typography.labelLarge) }
        CompactOutlinedButton(
            modifier = Modifier.weight(1f),
            onClick = onRestore,
        ) { Text(stringResource(R.string.profile_backup_restore), style = MaterialTheme.typography.labelLarge) }
    }
    if (status.isNotBlank()) {
        BackupStatusBanner(text = status, isError = isError)
    }
    Text(
        stringResource(R.string.profile_backup_note),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun GoogleDriveTabContent(
    driveInstalled: Boolean,
    status: String,
    isError: Boolean,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onOpenDriveApp: () -> Unit,
) {
    val sem = appSemanticColors()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = if (driveInstalled) sem.safeBg else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, if (driveInstalled) sem.safe.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(
                    if (driveInstalled) R.string.gdrive_status_installed else R.string.gdrive_status_fallback,
                ),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (driveInstalled) sem.safe else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                stringResource(R.string.gdrive_card_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    CompactActionButton(
        modifier = Modifier.fillMaxWidth(),
        onClick = onBackup,
    ) { Text(stringResource(R.string.gdrive_btn_backup), style = MaterialTheme.typography.labelLarge) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CompactOutlinedButton(
            modifier = Modifier.weight(1f),
            onClick = onRestore,
        ) { Text(stringResource(R.string.gdrive_btn_restore), style = MaterialTheme.typography.labelLarge, maxLines = 1) }
        if (driveInstalled) {
            CompactOutlinedButton(
                modifier = Modifier.weight(1f),
                onClick = onOpenDriveApp,
            ) { Text(stringResource(R.string.gdrive_btn_open_app), style = MaterialTheme.typography.labelLarge, maxLines = 1) }
        }
    }
    if (status.isNotBlank()) {
        BackupStatusBanner(text = status, isError = isError)
    }
    Text(
        stringResource(R.string.gdrive_hint_pick),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun WebDavTabContent(
    uiState: AppUiState,
    onUpdateConfig: (WebDavConfig) -> Unit,
    onTestConnection: () -> Unit,
    onRefreshList: () -> Unit,
    onBackupNow: () -> Unit,
    onRestoreItem: (WebDavBackupItem) -> Unit,
    onDeleteItem: (WebDavBackupItem) -> Unit,
) {
    val sem = appSemanticColors()
    val cfg = uiState.cloudBackupConfig
    // Local draft state avoids invoking hardware Keystore AES-GCM encryption on every keystroke
    // and prevents cursor jumps / stale overwrites while typing.
    var draftServerUrl by remember { mutableStateOf(cfg.serverUrl) }
    var draftRemoteDir by remember { mutableStateOf(cfg.remoteDir) }
    var draftUsername by remember { mutableStateOf(cfg.username) }
    var draftPassword by remember { mutableStateOf(cfg.password) }
    var lastPushedConfig by remember { mutableStateOf(cfg) }
    val draftConfig = WebDavConfig(
        serverUrl = draftServerUrl,
        remoteDir = draftRemoteDir,
        username = draftUsername,
        password = draftPassword,
    )
    // Sync draft only when cfg changes externally (not from our own debounced push)
    androidx.compose.runtime.LaunchedEffect(cfg) {
        if (cfg != lastPushedConfig) {
            draftServerUrl = cfg.serverUrl
            draftRemoteDir = cfg.remoteDir
            draftUsername = cfg.username
            draftPassword = cfg.password
            lastPushedConfig = cfg
        }
    }
    val latestDraftConfig by androidx.compose.runtime.rememberUpdatedState(draftConfig)
    val latestCfg by androidx.compose.runtime.rememberUpdatedState(cfg)
    val latestOnUpdateConfig by androidx.compose.runtime.rememberUpdatedState(onUpdateConfig)
    fun flushDraft() {
        val target = latestDraftConfig
        if (target != latestCfg) {
            lastPushedConfig = target
            latestOnUpdateConfig(target)
        }
    }
    androidx.compose.runtime.LaunchedEffect(draftServerUrl, draftRemoteDir, draftUsername, draftPassword) {
        if (draftConfig != cfg) {
            kotlinx.coroutines.delay(500)
            flushDraft()
        }
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { flushDraft() }
    }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<WebDavBackupItem?>(null) }
    var pendingDelete by remember { mutableStateOf<WebDavBackupItem?>(null) }

    val selectedPreset = when {
        draftServerUrl.startsWith(WebDavConfig.PRESET_JIANGUOYUN, ignoreCase = true) -> "JIANGUOYUN"
        draftServerUrl.contains("remote.php/dav", ignoreCase = true) -> "NEXTCLOUD"
        else -> "CUSTOM"
    }

    // Compact server preset selector
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf(
            Triple("JIANGUOYUN", R.string.cloud_preset_jianguoyun, WebDavConfig.PRESET_JIANGUOYUN),
            Triple("NEXTCLOUD", R.string.cloud_preset_nextcloud, "https://your-nextcloud.example.com/remote.php/dav/files/USER/"),
            Triple("CUSTOM", R.string.cloud_preset_custom, ""),
        ).forEach { (key, labelRes, presetUrl) ->
            val active = selectedPreset == key
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        if (key == "CUSTOM") {
                            if (selectedPreset != "CUSTOM") {
                                draftServerUrl = ""
                                val updated = draftConfig.copy(serverUrl = "")
                                lastPushedConfig = updated
                                onUpdateConfig(updated)
                            }
                        } else {
                            draftServerUrl = presetUrl
                            val updated = draftConfig.copy(serverUrl = presetUrl)
                            lastPushedConfig = updated
                            onUpdateConfig(updated)
                        }
                    },
                shape = RoundedCornerShape(8.dp),
                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }

    // Grouped credentials card
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.cloud_section_conn),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = draftServerUrl,
                onValueChange = { draftServerUrl = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                label = { Text(stringResource(R.string.cloud_server_label)) },
                placeholder = { Text(stringResource(R.string.cloud_server_placeholder)) },
            )
            if (WebDavBackupHelper.isInsecureRemoteHttp(draftServerUrl)) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = sem.warnBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        stringResource(R.string.cloud_http_warning),
                        style = MaterialTheme.typography.labelSmall,
                        color = sem.warn,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
            OutlinedTextField(
                value = draftRemoteDir,
                onValueChange = { draftRemoteDir = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.cloud_dir_label)) },
            )
            OutlinedTextField(
                value = draftUsername,
                onValueChange = { draftUsername = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                label = { Text(stringResource(R.string.cloud_user_label)) },
            )
            OutlinedTextField(
                value = draftPassword,
                onValueChange = { draftPassword = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                label = { Text(stringResource(R.string.cloud_pass_label)) },
                trailingIcon = {
                    TextButton(onClick = { passwordVisible = !passwordVisible }) {
                        Text(
                            stringResource(if (passwordVisible) R.string.cloud_pass_toggle_hide else R.string.cloud_pass_toggle_show),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                },
            )
        }
    }

    CompactActionButton(
        modifier = Modifier.fillMaxWidth(),
        enabled = draftConfig.isConfigured && !uiState.cloudBackupBusy,
        onClick = {
            flushDraft()
            onBackupNow()
        },
    ) { Text(stringResource(R.string.cloud_btn_backup_now), style = MaterialTheme.typography.labelLarge) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CompactOutlinedButton(
            modifier = Modifier.weight(1f),
            enabled = draftConfig.isConfigured && !uiState.cloudBackupBusy,
            onClick = {
                flushDraft()
                onTestConnection()
            },
        ) { Text(stringResource(R.string.cloud_btn_test), style = MaterialTheme.typography.labelLarge) }
        CompactOutlinedButton(
            modifier = Modifier.weight(1f),
            enabled = draftConfig.isConfigured && !uiState.cloudBackupBusy,
            onClick = {
                flushDraft()
                onRefreshList()
            },
        ) { Text(stringResource(R.string.cloud_btn_refresh), style = MaterialTheme.typography.labelLarge) }
    }

    if (uiState.cloudBackupStatus.isNotBlank()) {
        BackupStatusBanner(text = uiState.cloudBackupStatus, isError = uiState.cloudBackupStatusIsError)
    }

    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
    Text(
        stringResource(R.string.cloud_list_title, uiState.cloudBackupItems.size),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
    )
    if (uiState.cloudBackupItems.isEmpty()) {
        Text(
            stringResource(R.string.cloud_list_empty),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            uiState.cloudBackupItems.forEach { item ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                item.fileName.removePrefix("AppGo_backup_").removeSuffix(".zip"),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                listOfNotNull(
                                    WebDavBackupHelper.formatBytes(item.sizeBytes).takeIf { item.sizeBytes > 0L },
                                    item.lastModified.takeIf { it.isNotBlank() },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        CompactOutlinedButton(
                            enabled = !uiState.cloudBackupBusy,
                            onClick = { pendingRestore = item },
                        ) { Text(stringResource(R.string.cloud_btn_restore), style = MaterialTheme.typography.labelMedium) }
                        CompactOutlinedButton(
                            enabled = !uiState.cloudBackupBusy,
                            onClick = { pendingDelete = item },
                        ) { Text(stringResource(R.string.action_delete), color = sem.danger, style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }
        }
    }

    val autoCtx = LocalContext.current
    var autoPolicy by remember { mutableStateOf(com.gogogo.appgo.data.WebDavConfigStore.loadAutoPolicy(autoCtx)) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.cloud_auto_section_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.cloud_auto_on_finish),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                androidx.compose.material3.Switch(
                    checked = autoPolicy.autoBackupOnFinish,
                    onCheckedChange = { checked ->
                        val next = autoPolicy.copy(autoBackupOnFinish = checked)
                        autoPolicy = next
                        com.gogogo.appgo.data.WebDavConfigStore.saveAutoPolicy(autoCtx, next)
                    },
                )
            }
            if (autoPolicy.autoBackupOnFinish || autoPolicy.periodicDays > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.cloud_auto_wifi_only),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    androidx.compose.material3.Switch(
                        checked = autoPolicy.wifiOnly,
                        onCheckedChange = { checked ->
                            val next = autoPolicy.copy(wifiOnly = checked)
                            autoPolicy = next
                            com.gogogo.appgo.data.WebDavConfigStore.saveAutoPolicy(autoCtx, next)
                            com.gogogo.appgo.service.PeriodicCloudBackupScheduler.sync(autoCtx)
                        },
                    )
                }
            }
            Text(
                stringResource(R.string.cloud_periodic_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                com.gogogo.appgo.data.AutoBackupPolicy.PERIODIC_PRESETS.forEach { days ->
                    val selected = autoPolicy.periodicDays == days
                    val label = when (days) {
                        1 -> stringResource(R.string.cloud_periodic_daily)
                        7 -> stringResource(R.string.cloud_periodic_weekly)
                        else -> stringResource(R.string.cloud_periodic_off)
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val next = autoPolicy.copy(periodicDays = days)
                                autoPolicy = next
                                com.gogogo.appgo.data.WebDavConfigStore.saveAutoPolicy(autoCtx, next)
                                com.gogogo.appgo.service.PeriodicCloudBackupScheduler.sync(autoCtx)
                            },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(
                            if (selected) 1.dp else 0.5.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Text(
                stringResource(R.string.cloud_retention_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                com.gogogo.appgo.data.AutoBackupPolicy.RETAINED_PRESETS.forEach { limit ->
                    val selected = autoPolicy.maxRetainedCount == limit
                    val label = if (limit == 0) {
                        stringResource(R.string.cloud_retention_unlimited)
                    } else {
                        stringResource(R.string.cloud_retention_count, limit)
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val next = autoPolicy.copy(maxRetainedCount = limit)
                                autoPolicy = next
                                com.gogogo.appgo.data.WebDavConfigStore.saveAutoPolicy(autoCtx, next)
                            },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(
                            if (selected) 1.dp else 0.5.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }

    Text(
        stringResource(R.string.cloud_privacy_note),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    pendingRestore?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(stringResource(R.string.cloud_restore_title)) },
            text = { Text(stringResource(R.string.cloud_restore_body, target.fileName)) },
            confirmButton = {
                Button(onClick = {
                    pendingRestore = null
                    onRestoreItem(target)
                }) { Text(stringResource(R.string.cloud_btn_restore)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingRestore = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.cloud_delete_title)) },
            text = { Text(stringResource(R.string.cloud_delete_body, target.fileName)) },
            confirmButton = {
                Button(onClick = {
                    pendingDelete = null
                    onDeleteItem(target)
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun BackupStatusBanner(text: String, isError: Boolean) {
    val sem = appSemanticColors()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = if (isError) MaterialTheme.colorScheme.errorContainer else sem.safeBg,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (isError) MaterialTheme.colorScheme.onErrorContainer else sem.safe,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}
