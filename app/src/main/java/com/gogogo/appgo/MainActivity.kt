package com.gogogo.appgo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.gogogo.appgo.ui.theme.AppMotion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gogogo.appgo.ui.AppViewModel
import com.gogogo.appgo.ui.common.SosDialog
import com.gogogo.appgo.ui.screens.DataPanelScreen
import com.gogogo.appgo.ui.screens.HomeScreen
import com.gogogo.appgo.ui.screens.ProfileScreen
import com.gogogo.appgo.ui.screens.RecordingScreen
import com.gogogo.appgo.ui.screens.WeatherScreen
import com.gogogo.appgo.ui.theme.AppGoTheme

class MainActivity : ComponentActivity() {
    private val pendingIncomingIntent = mutableStateOf<Intent?>(null)

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.gogogo.appgo.ui.theme.AppLanguageHelper.wrapBaseContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.gogogo.appgo.data.CrashLogStore.install(filesDir)
        com.gogogo.appgo.data.AppLogger.install(filesDir)
        com.gogogo.appgo.data.BRouterConfigStore.apply(this)
        com.gogogo.appgo.service.PeriodicCloudBackupScheduler.sync(this)
        pendingIncomingIntent.value = intent
        enableEdgeToEdge()
        setContent {
            val incoming by pendingIncomingIntent
            AppGoApp(
                incomingIntent = incoming,
                onIncomingIntentConsumed = { pendingIncomingIntent.value = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingIncomingIntent.value = intent
    }
}

@Composable
fun AppGoApp(
    viewModel: AppViewModel = viewModel(),
    incomingIntent: Intent? = null,
    onIncomingIntentConsumed: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.PANEL) }
    var permissionRequestedOnce by rememberSaveable { mutableStateOf(false) }
    var sosDialogVisible by remember { mutableStateOf(false) }
    val bottomDestinations = orderedBottomDestinations(uiState.settings.bottomNavOrder)
    val saveableStateHolder = rememberSaveableStateHolder()

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (result[Manifest.permission.ACCESS_COARSE_LOCATION] == true)
        viewModel.onLocationPermissionResult(granted)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        viewModel.refreshPermissionStatuses()
        viewModel.startAutoGpsRecording()
    }

    val singlePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        viewModel.onAppResumed()
    }
    var pendingBgLocationDisclosure by remember { mutableStateOf(false) }

    val openAppSettings = {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        context.startActivity(intent)
    }

    val openBatterySettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        runCatching { context.startActivity(intent) }.onFailure { openAppSettings() }
    }

    val startAutoRecordWithNotificationCheck = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startAutoGpsRecording()
        }
    }

    val requestLocationPermission = {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            )
        )
    }

    LaunchedEffect(incomingIntent) {
        val intent = incomingIntent ?: return@LaunchedEffect
        if (intent.getBooleanExtra(com.gogogo.appgo.service.SafetyCheckInScheduler.EXTRA_OPEN_SOS, false)) {
            sosDialogVisible = true
            onIncomingIntentConsumed()
            return@LaunchedEffect
        }
        val data = intent.data
        if (intent.action == Intent.ACTION_VIEW && data != null) {
            when (data.scheme?.lowercase()) {
                "geo" -> {
                    val target = com.gogogo.appgo.domain.navigation.TargetGuidanceCalculator
                        .parseCoordinateOrGeoUri(data.toString())
                    if (target != null) {
                        com.gogogo.appgo.data.TargetGuidanceStore.save(context, target)
                        currentDestination = AppDestination.PANEL
                    }
                }
                "content", "file" -> {
                    viewModel.importGpsLogFileFromUri(data, false)
                    currentDestination = AppDestination.RECORD
                }
            }
        }
        onIncomingIntentConsumed()
    }

    LaunchedEffect(Unit) {
        if (!permissionRequestedOnce && !uiState.hasLocationPermission) {
            permissionRequestedOnce = true
            requestLocationPermission()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()
    var pendingDeleteNames by remember { mutableStateOf<Set<String>>(emptySet()) }
    val showNotice: (String) -> Unit = { msg ->
        uiScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
        }
    }
    val requestUndoableDelete: (String) -> Unit = { fileName ->
        pendingDeleteNames = pendingDeleteNames + fileName
        val label = fileName.removeSuffix(".gpx")
        val msg = resources.getString(R.string.history_deleted_single, label)
        val undoLabel = resources.getString(R.string.action_undo)
        uiScope.launch {
            val result = snackbarHostState.showSnackbar(
                message = msg,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short,
            )
            pendingDeleteNames = pendingDeleteNames - fileName
            if (result != SnackbarResult.ActionPerformed) {
                viewModel.deleteGpsLogFile(fileName)
            }
        }
    }
    val requestUndoableBatchDelete: (List<String>) -> Unit = { fileNames ->
        val batch = fileNames.distinct()
        if (batch.isNotEmpty()) {
            pendingDeleteNames = pendingDeleteNames + batch
            val msg = if (batch.size == 1) {
                resources.getString(R.string.history_deleted_single, batch.first().removeSuffix(".gpx"))
            } else {
                resources.getString(R.string.history_deleted_batch, batch.size)
            }
            val undoLabel = resources.getString(R.string.action_undo)
            uiScope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = msg,
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Long,
                )
                pendingDeleteNames = pendingDeleteNames - batch.toSet()
                if (result != SnackbarResult.ActionPerformed) {
                    batch.forEach { viewModel.deleteGpsLogFile(it) }
                }
            }
        }
    }
    AppGoTheme(
        themeMode = uiState.settings.themeMode,
        dynamicColor = true,
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                CompactBottomNavBar(
                    destinations = bottomDestinations,
                    currentDestination = currentDestination,
                    onSelect = { currentDestination = it },
                )
            },
        ) { innerPadding ->
            AnimatedContent(
                targetState = currentDestination,
                transitionSpec = {
                    val fromIdx = bottomDestinations.indexOf(initialState)
                    val toIdx = bottomDestinations.indexOf(targetState)
                    AppMotion.tabTransition(forward = toIdx >= fromIdx)
                },
                label = "main-tab-motion",
            ) { destination ->
            saveableStateHolder.SaveableStateProvider(destination) {
            when (destination) {
                AppDestination.HOME -> HomeScreen(
                    modifier = Modifier.padding(innerPadding),
                    uiState = uiState,
                    onRequestLocationPermission = requestLocationPermission,
                    onFileNameChange = viewModel::updateGpsLogFileName,
                    onDateTimeChange = viewModel::updateGpsLogDateTime,
                    onCreateFile = viewModel::createGpsLogFile,
                    onEnterMode = viewModel::enterRecordMode,
                    onStepChange = viewModel::setGpsRecordStep,
                    onManualRecord = viewModel::appendManualGpsPoint,
                    onStartAutoRecord = startAutoRecordWithNotificationCheck,
                    onToggleAutoRecord = {
                        if (uiState.gpsLogAutoRunning) {
                            viewModel.stopAutoGpsRecording()
                        } else {
                            startAutoRecordWithNotificationCheck()
                        }
                    },
                    onPeriodSecondsChange = viewModel::setGpsLogPeriodSeconds,
                    onFrequencyChange = viewModel::setGpsLogFrequencyPerPeriod,
                    onToggleOffRouteAlert = viewModel::setOffRouteAlertEnabled,
                    onClearReferenceRoute = viewModel::clearReferenceRoute,
                    onDownloadRouteCorridor = viewModel::downloadCorridorForReferenceRoute,
                    onStartTrackBack = viewModel::startTrackBackFromCurrent,
                    onOpenSosDialog = { sosDialogVisible = true },
                    onAddWaypoint = viewModel::addGpsWaypoint,
                    onEnablePowerSaving = viewModel::enablePowerSavingSampling,
                    onFinishRecording = {
                        val checkInActive = com.gogogo.appgo.service.SafetyCheckInScheduler.load(context).active
                        viewModel.finishGpsRecording()
                        if (checkInActive) {
                            val msg = resources.getString(R.string.checkin_finish_reminder)
                            val actionLbl = resources.getString(R.string.checkin_action_safe)
                            uiScope.launch {
                                val res = snackbarHostState.showSnackbar(
                                    message = msg,
                                    actionLabel = actionLbl,
                                    duration = SnackbarDuration.Long,
                                )
                                if (res == SnackbarResult.ActionPerformed) {
                                    com.gogogo.appgo.service.SafetyCheckInScheduler.cancel(context)
                                }
                            }
                        }
                    },
                    onSaveCustomPreset = viewModel::saveCustomGpxPreset,
                    onDeleteCustomPreset = viewModel::deleteCustomGpxPreset,
                    onOpenOfflineMaps = { currentDestination = AppDestination.PROFILE },
                )

                AppDestination.RECORD -> RecordingScreen(
                    modifier = Modifier.padding(innerPadding),
                    uiState = uiState,
                    onRefreshFiles = viewModel::refreshGpsLogFiles,
                    onSelectFile = viewModel::selectGpsLogFile,
                    onOpenDetail = viewModel::openGpsLogDetail,
                    onCloseDetail = viewModel::closeGpsLogDetail,
                    onResumeFile = { fileName ->
                        viewModel.closeGpsLogDetail()
                        viewModel.resumeRecordingFile(fileName)
                        currentDestination = AppDestination.HOME
                    },
                    onUseAsReferenceRoute = { fileName ->
                        viewModel.setReferenceRoute(fileName)
                        currentDestination = AppDestination.NAV
                    },
                    onUseAsReverseReferenceRoute = { trackName, pts ->
                        val label = resources.getString(R.string.nav_reverse_route_name, trackName)
                        viewModel.startAdHocNavigation(label, pts.reversed())
                        currentDestination = AppDestination.NAV
                    },
                    onNavigateToTrackStart = { trackName, lat, lon ->
                        val label = resources.getString(R.string.history_start_target_name, trackName)
                        com.gogogo.appgo.data.TargetGuidanceStore.save(
                            context,
                            com.gogogo.appgo.domain.navigation.NavTarget(label, lat, lon),
                        )
                        currentDestination = AppDestination.NAV
                    },
                    onDownloadTrailOfflineMap = viewModel::downloadOfflineRegion,
                    onRenameFile = viewModel::renameGpsLogFile,
                    onShareFile = viewModel::shareGpsLogFile,
                    onCleanTrack = viewModel::cleanGpxTrack,
                    onTrimTrack = viewModel::trimGpsLogTrack,
                    onMergeTracks = viewModel::mergeGpsLogTracks,
                    onSharePoster = viewModel::shareTrackPoster,
                    onExportFile = viewModel::exportGpsLogFile,
                    onExportFileToUri = viewModel::exportGpsLogFileToUri,
                    onDeleteFile = requestUndoableDelete,
                    onBatchDeleteFiles = requestUndoableBatchDelete,
                    hiddenFileNames = pendingDeleteNames,
                    onImportPathChange = viewModel::updateGpsLogImportPath,
                    onImportFile = viewModel::importGpsLogFile,
                    onImportFileFromUri = viewModel::importGpsLogFileFromUri,
                    onUpdateWaypoint = viewModel::updateHistoryWaypoint,
                    onDeleteWaypoint = viewModel::deleteHistoryWaypoint,
                )

                AppDestination.NAV -> com.gogogo.appgo.ui.screens.navigation.NavigationScreen(
                    modifier = Modifier.padding(innerPadding),
                    uiState = uiState,
                    onSelectReferenceRoute = viewModel::setReferenceRoute,
                    onStartAdHocNavigation = viewModel::startAdHocNavigation,
                    onClearReferenceRoute = viewModel::clearReferenceRoute,
                    onStartTrackBack = viewModel::startTrackBackFromCurrent,
                    onToggleOffRouteAlert = viewModel::setOffRouteAlertEnabled,
                    onToggleVoiceMilestones = viewModel::setVoiceMilestonesEnabled,
                    onDownloadRouteCorridor = viewModel::downloadCorridorForReferenceRoute,
                    onOpenSosDialog = { sosDialogVisible = true },
                )

                AppDestination.PANEL -> DataPanelScreen(
                    modifier = Modifier.padding(innerPadding),
                    uiState = uiState,
                    onRequestLocationPermission = requestLocationPermission,
                    onOpenSosDialog = { sosDialogVisible = true },
                    onAutoCalibrationEnabledChange = viewModel::setCompassAutoCalibrationEnabled,
                    onToggleCalibrationMode = viewModel::setCompassCalibrationMode,
                    onCalibrateSetNorth = viewModel::calibrateCompassSetCurrentAsNorth,
                    onResetCalibration = viewModel::resetCompassCalibration,
                    onUseTrueNorthChange = viewModel::setUseTrueNorth,
                    onShowMessage = showNotice,
                )

                AppDestination.WEATHER -> WeatherScreen(
                    modifier = Modifier.padding(innerPadding),
                    uiState = uiState,
                    onSelectRegion = viewModel::selectWeatherRegion,
                    onSelectFavorite = viewModel::selectFavoriteWeatherLocation,
                    onSearchQueryChange = viewModel::updateWeatherSearchQuery,
                    onSearchSubmit = { viewModel.searchWeatherLocations() },
                    onOpenSearchResult = viewModel::openSearchResultWeather,
                    onSavePreviewAsFavorite = viewModel::savePreviewWeatherAsFavorite,
                    onRefreshPreview = viewModel::refreshPreviewWeather,
                    onRemoveFavorite = viewModel::removeFavoriteWeatherLocation,
                    onRefreshCurrent = viewModel::refreshWeatherNow,
                    onRefreshRegion = viewModel::refreshRegionWeather,
                    onRefreshFavorite = viewModel::refreshFavoriteWeatherLocation,
                    onRefreshAllRegions = viewModel::refreshAllRegionWeathers,
                    onNavigateToLocation = { name, lat, lon ->
                        com.gogogo.appgo.data.TargetGuidanceStore.save(
                            context,
                            com.gogogo.appgo.domain.navigation.NavTarget(name, lat, lon),
                        )
                        currentDestination = AppDestination.NAV
                    },
                )

                AppDestination.PROFILE -> ProfileScreen(
                    modifier = Modifier.padding(innerPadding),
                    uiState = uiState,
                    onUpdateProfile = viewModel::updateProfile,
                    onRequestSinglePermission = { perm ->
                        if (perm == Manifest.permission.ACCESS_BACKGROUND_LOCATION) {
                            pendingBgLocationDisclosure = true
                        } else {
                            singlePermissionLauncher.launch(perm)
                        }
                    },
                    onOpenAppSettings = openAppSettings,
                    onOpenBatterySettings = openBatterySettings,
                    onRefreshOfflineRegions = viewModel::refreshOfflineRegions,
                    onDownloadOfflineRegion = viewModel::downloadOfflineRegion,
                    onPauseOfflineDownload = viewModel::pauseOfflineMapDownload,
                    onPauseOfflineRegion = viewModel::pauseOfflineRegion,
                    onResumeOfflineRegion = viewModel::resumeOfflineRegion,
                    onRenameOfflineRegion = viewModel::renameOfflineRegion,
                    onDeleteOfflineRegion = viewModel::deleteOfflineRegion,
                    onThemeModeChange = viewModel::setThemeMode,
                    onUnitSystemChange = viewModel::setUnitSystem,
                    onUseTrueNorthChange = viewModel::setUseTrueNorth,
                    appSessionStartMillis = viewModel.appSessionStartMillis,
                    onOffRouteAlertEnabledChange = viewModel::setOffRouteAlertEnabled,
                    onOffRouteThresholdChange = viewModel::setOffRouteThresholdMeters,
                    onVoiceMilestonesEnabledChange = viewModel::setVoiceMilestonesEnabled,
                    onPreviewVoiceMilestone = viewModel::previewVoiceMilestone,
                    onSmtpHostChange = viewModel::updateSmtpHost,
                    onSmtpPortChange = viewModel::updateSmtpPort,
                    onSmtpUsernameChange = viewModel::updateSmtpUsername,
                    onSmtpPasswordChange = viewModel::updateSmtpPassword,
                    onSmtpFromEmailChange = viewModel::updateSmtpFromEmail,
                    onSmtpUseTlsChange = viewModel::setSmtpUseTls,
                    onSmtpEnabledChange = viewModel::setSmtpEnabled,
                    onSendTestSmtpEmail = viewModel::sendTestSmtpEmail,
                    onPanelRefreshIntervalChange = viewModel::setPanelRefreshIntervalSeconds,
                    onReorderBottomNav = viewModel::reorderBottomNav,
                    onResetBottomNavOrder = viewModel::resetBottomNavOrder,
                    onStartBleHrScan = viewModel::startBleHrScan,
                    onStopBleHrScan = viewModel::stopBleHrScan,
                    onConnectBleHrDevice = viewModel::connectBleHrDevice,
                    onDisconnectBleHrDevice = viewModel::disconnectBleHrDevice,
                    onExportBackupToUri = viewModel::exportBackupToUri,
                    onRestoreBackupFromUri = viewModel::restoreBackupFromUri,
                    onUpdateWebDavConfig = viewModel::updateWebDavConfig,
                    onTestWebDavConnection = viewModel::testWebDavConnection,
                    onRefreshCloudBackups = viewModel::refreshCloudBackups,
                    onBackupToCloud = viewModel::backupToCloud,
                    onRestoreFromCloud = viewModel::restoreFromCloud,
                    onDeleteCloudBackup = viewModel::deleteCloudBackup,
                )
            }
            }
            }
        }

        uiState.pendingRecoveryFileName?.let { recoveryFile ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = viewModel::dismissRecoveryPrompt,
                title = { androidx.compose.material3.Text(stringResource(R.string.recovery_dialog_title)) },
                text = {
                    androidx.compose.material3.Text(
                        stringResource(R.string.recovery_dialog_body, recoveryFile.removeSuffix(".gpx"))
                    )
                },
                confirmButton = {
                    androidx.compose.material3.Button(
                        onClick = {
                            viewModel.resumeRecoveredRecording()
                            currentDestination = AppDestination.HOME
                        },
                    ) { androidx.compose.material3.Text(stringResource(R.string.recovery_action_resume)) }
                },
                dismissButton = {
                    androidx.compose.material3.OutlinedButton(
                        onClick = viewModel::dismissAndFinishRecovery,
                    ) { androidx.compose.material3.Text(stringResource(R.string.recovery_action_finish)) }
                },
            )
        }

        if (pendingBgLocationDisclosure) {
            AlertDialog(
                onDismissRequest = { pendingBgLocationDisclosure = false },
                title = { Text(stringResource(R.string.bg_loc_disclosure_title)) },
                text = { Text(stringResource(R.string.bg_loc_disclosure_body)) },
                confirmButton = {
                    Button(
                        onClick = {
                            pendingBgLocationDisclosure = false
                            singlePermissionLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        },
                    ) { Text(stringResource(R.string.bg_loc_disclosure_confirm)) }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = { pendingBgLocationDisclosure = false },
                    ) { Text(stringResource(R.string.bg_loc_disclosure_cancel)) }
                },
            )
        }

        if (sosDialogVisible) {
            SosDialog(
                message = viewModel.buildCurrentSosMessage(),
                isOffline = uiState.isOffline,
                hasSmtpConfigured = uiState.settings.serviceIntegration.smtpConfigured &&
                    uiState.profile.shareRecipientEmails.isNotEmpty(),
                emailSending = uiState.shareEmailSending,
                emailStatus = uiState.shareEmailStatus,
                emailStatusIsError = uiState.shareEmailStatusIsError,
                emergencyPhones = uiState.profile.emergencyPhones,
                onSendEmail = viewModel::sendSosEmail,
                onDismiss = { sosDialogVisible = false },
            )
        }
    }
}

@Composable
private fun CompactBottomNavBar(
    destinations: List<AppDestination>,
    currentDestination: AppDestination,
    onSelect: (AppDestination) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                destinations.forEach { destination ->
                    val selected = destination == currentDestination
                    val contentColor = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelect(destination) },
                            )
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        val label = stringResource(destination.labelRes)
                        Box(
                            modifier = Modifier
                                .width(44.dp)
                                .height(26.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerLowest
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(destination.icon),
                                contentDescription = label,
                                tint = contentColor,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = contentColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

enum class AppDestination(val labelRes: Int, val icon: Int) {
    PANEL(R.string.nav_panel, R.drawable.ic_nav_dashboard),
    NAV(R.string.nav_navigate, R.drawable.ic_nav_navigate),
    WEATHER(R.string.nav_weather, R.drawable.ic_nav_weather),
    HOME(R.string.nav_record, R.drawable.ic_nav_record),
    RECORD(R.string.nav_history, R.drawable.ic_nav_history),
    PROFILE(R.string.nav_profile, R.drawable.ic_nav_profile),
}

private fun orderedBottomDestinations(order: List<String>): List<AppDestination> {
    val mapping = mapOf(
        "PANEL" to AppDestination.PANEL,
        "NAV" to AppDestination.NAV,
        "WEATHER" to AppDestination.WEATHER,
        "HOME" to AppDestination.HOME,
        "RECORD" to AppDestination.RECORD,
        "PROFILE" to AppDestination.PROFILE,
    )
    val defaults = listOf(
        AppDestination.PANEL,
        AppDestination.NAV,
        AppDestination.WEATHER,
        AppDestination.HOME,
        AppDestination.RECORD,
        AppDestination.PROFILE,
    )
    val ordered = order.mapNotNull { mapping[it.uppercase()] }.distinct().toMutableList()
    defaults.forEach { if (!ordered.contains(it)) ordered.add(it) }
    return ordered
}
