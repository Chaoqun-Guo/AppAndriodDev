package com.gogogo.appgo.ui.coordinator

import androidx.core.content.edit
import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Patterns
import com.gogogo.appgo.data.AppBackupManager
import com.gogogo.appgo.domain.share.SmtpEmailSender
import com.gogogo.appgo.model.AppThemeMode
import com.gogogo.appgo.model.ServiceIntegrationConfig
import com.gogogo.appgo.ui.AppUiState
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Domain coordinator encapsulating emergency SOS email sending, SMTP configuration
 * & test dispatch, and SAF local ZIP backup/restore with Zip-Slip protection.
 */
class SafetyCommsCoordinator(
    private val app: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<AppUiState>,
    private val persistSettings: () -> Unit,
    private val buildSosMessage: () -> String,
    private val onBackupRestored: () -> Unit,
) {
    fun updateSmtpHost(value: String) = updateServiceSettings { it.copy(smtpHost = value.trim()) }

    fun updateSmtpPort(value: Int) = updateServiceSettings { it.copy(smtpPort = value.coerceIn(1, 65535)) }

    fun updateSmtpUsername(value: String) = updateServiceSettings { it.copy(smtpUsername = value.trim()) }

    fun updateSmtpPassword(value: String) = updateServiceSettings { it.copy(smtpPassword = value) }

    fun updateSmtpFromEmail(value: String) = updateServiceSettings { it.copy(smtpFromEmail = value.trim()) }

    fun setSmtpUseTls(enabled: Boolean) = updateServiceSettings { it.copy(smtpUseTls = enabled) }

    fun setSmtpEnabled(enabled: Boolean) = updateServiceSettings { it.copy(smtpEnabled = enabled && it.smtpConfigured) }

    private fun updateServiceSettings(transform: (ServiceIntegrationConfig) -> ServiceIntegrationConfig) {
        uiState.update { state ->
            val current = state.settings.serviceIntegration
            val changed = transform(current)
            val updated = changed.copy(
                mapEnabled = changed.mapEnabled && changed.mapApiKey.isNotBlank(),
                weatherEnabled = changed.weatherEnabled && changed.weatherApiKey.isNotBlank(),
                shareEnabled = changed.shareEnabled && changed.shareApiKey.isNotBlank(),
                smtpEnabled = changed.smtpEnabled && changed.smtpConfigured,
            )
            state.copy(settings = state.settings.copy(serviceIntegration = updated))
        }
        persistSettings()
    }

    fun sendSosEmail() {
        val state = uiState.value
        val smtp = state.settings.serviceIntegration
        val recipients = validRecipients(state)
        if (!smtp.smtpConfigured) {
            uiState.update {
                it.copy(shareEmailStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.sos_mail_need_smtp), shareEmailStatusIsError = true)
            }
            return
        }
        if (recipients.isEmpty()) {
            uiState.update {
                it.copy(shareEmailStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.sos_mail_need_contacts), shareEmailStatusIsError = true)
            }
            return
        }
        if (state.shareEmailSending) return
        dispatchEmail(
            smtp = smtp,
            recipients = recipients,
            subject = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.sos_mail_subject),
            body = buildSosMessage(),
            pendingMsg = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.sos_mail_sending),
            successMsg = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.sos_mail_sent, recipients.size),
            failPrefix = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.sos_mail_fail_prefix),
            failFallback = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.sos_mail_fail_hint),
        )
    }

    fun sendTestSmtpEmail() {
        val state = uiState.value
        val smtp = state.settings.serviceIntegration
        val recipients = validRecipients(state)
        if (!smtp.smtpConfigured) {
            uiState.update {
                it.copy(shareEmailStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.smtp_need_full), shareEmailStatusIsError = true)
            }
            return
        }
        if (recipients.isEmpty()) {
            uiState.update {
                it.copy(shareEmailStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.smtp_need_contacts), shareEmailStatusIsError = true)
            }
            return
        }
        if (state.shareEmailSending) return
        dispatchEmail(
            smtp = smtp,
            recipients = recipients,
            subject = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.smtp_test_subject),
            body = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.smtp_test_body),
            pendingMsg = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.smtp_test_sending),
            successMsg = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.smtp_test_sent, recipients.size),
            failPrefix = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.smtp_test_fail_prefix),
            failFallback = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.coord_err_unknown),
        )
    }

    private fun validRecipients(state: AppUiState): List<String> =
        state.profile.shareRecipientEmails
            .map { it.trim() }
            .filter { it.isNotBlank() && Patterns.EMAIL_ADDRESS.matcher(it).matches() }
            .distinct()

    private fun dispatchEmail(
        smtp: ServiceIntegrationConfig,
        recipients: List<String>,
        subject: String,
        body: String,
        pendingMsg: String,
        successMsg: String,
        failPrefix: String,
        failFallback: String,
    ) {
        uiState.update {
            it.copy(shareEmailSending = true, shareEmailStatus = pendingMsg, shareEmailStatusIsError = false)
        }
        scope.launch(Dispatchers.IO) {
            val result = SmtpEmailSender.send(
                host = smtp.smtpHost,
                port = smtp.smtpPort,
                useTls = smtp.smtpUseTls,
                username = smtp.smtpUsername,
                password = smtp.smtpPassword,
                fromEmail = smtp.smtpFromEmail,
                toEmails = recipients,
                subject = subject,
                body = body,
            )
            uiState.update {
                if (result.isSuccess) {
                    it.copy(shareEmailSending = false, shareEmailStatus = successMsg, shareEmailStatusIsError = false)
                } else {
                    it.copy(
                        shareEmailSending = false,
                        shareEmailStatus = "$failPrefix: ${result.exceptionOrNull()?.message ?: failFallback}",
                        shareEmailStatusIsError = true,
                    )
                }
            }
        }
    }

    private fun buildBackupExtras(): Map<String, ByteArray> {
        val state = uiState.value
        val configJson = JSONObject().apply {
            put("themeMode", state.settings.themeMode.name)
            put("unitSystem", state.settings.unitSystem.name)
            put("useTrueNorth", state.settings.useTrueNorth)
            put("compassAutoCalibrationEnabled", state.settings.compassAutoCalibrationEnabled)
            put("compassCalibrationOffsetDegrees", state.settings.compassCalibrationOffsetDegrees.toDouble())
            put("visibleMetrics", JSONArray(state.settings.visibleMetrics.map { it.name }))
            put("offRouteAlertEnabled", state.settings.offRouteAlertEnabled)
            put("offRouteThresholdMeters", state.settings.offRouteThresholdMeters)
            put("voiceMilestonesEnabled", state.settings.voiceMilestonesEnabled)
            put("panelRefreshIntervalSeconds", state.settings.panelRefreshIntervalSeconds)
            put("bottomNavOrder", JSONArray(state.settings.bottomNavOrder))
            put("savedGpxPresets", com.gogogo.appgo.domain.navigation.GpxNamePreset.encodePresets(state.savedGpxPresets))
            put("profileHeightCm", state.profile.heightCm)
            put("profileWeightKg", state.profile.weightKg)
            put("profileAge", state.profile.age)
            put("profilePreferences", state.profile.preferences)
            put("shareRecipientEmails", JSONArray(state.profile.shareRecipientEmails))
        }
        val extras = mutableMapOf("app_config.json" to configJson.toString().toByteArray(Charsets.UTF_8))
        val mapUiPrefs = app.getSharedPreferences("appgo_map_ui_prefs", Context.MODE_PRIVATE).all
        if (mapUiPrefs.isNotEmpty()) {
            val mapObj = JSONObject()
            mapUiPrefs.forEach { (k, v) ->
                when (v) {
                    is Boolean -> mapObj.put(k, v)
                    is String -> mapObj.put(k, v)
                    is Int -> mapObj.put(k, v)
                    is Long -> mapObj.put(k, v)
                    is Float -> mapObj.put(k, v.toDouble())
                }
            }
            extras["map_ui_prefs.json"] = mapObj.toString().toByteArray(Charsets.UTF_8)
        }
        val langTag = app.getSharedPreferences("appgo_language_prefs", Context.MODE_PRIVATE)
            .getString("selected_locale_tag", "").orEmpty()
        if (langTag.isNotBlank()) {
            extras["language_prefs.json"] = JSONObject().put("selected_locale_tag", langTag).toString().toByteArray(Charsets.UTF_8)
        }
        val weatherPrefs = app.getSharedPreferences("region_weather_cache", Context.MODE_PRIVATE)
        weatherPrefs.getString("favorite_weather_locations_json", null)?.takeIf { it.isNotBlank() }?.let { favRaw ->
            extras["weather_favorites.json"] = favRaw.toByteArray(Charsets.UTF_8)
        }
        // Include offline barometric QNH calibration, compass target, and gear checklist (excludes active alarms & secrets)
        com.gogogo.appgo.data.BarometricCalibrationStore.getCustomQnhOrNull(app)?.let { qnh ->
            extras["baro_cal.json"] = JSONObject().put("qnh_hpa", qnh).toString().toByteArray(Charsets.UTF_8)
        }
        com.gogogo.appgo.data.TargetGuidanceStore.get(app)?.let { tgt ->
            extras["nav_target.json"] = JSONObject()
                .put("name", tgt.name)
                .put("lat", tgt.latitude)
                .put("lon", tgt.longitude)
                .toString()
                .toByteArray(Charsets.UTF_8)
        }
        val favPlaces = com.gogogo.appgo.data.FavoritePlacesStore.getAll(app)
        if (favPlaces.isNotEmpty()) {
            extras["favorite_places.json"] = com.gogogo.appgo.data.FavoritePlacesStore.encodeJson(favPlaces)
                .toByteArray(Charsets.UTF_8)
        }
        val gearPrefs = app.getSharedPreferences("appgo_gear_checklist", Context.MODE_PRIVATE)
        gearPrefs.getString("items_json", null)?.takeIf { it.isNotBlank() }?.let { itemsRaw ->
            extras["gear_checklist.json"] = JSONObject()
                .put("items_json", itemsRaw)
                .put("active_template", gearPrefs.getString("active_template", "DAY_HIKE") ?: "DAY_HIKE")
                .toString()
                .toByteArray(Charsets.UTF_8)
        }
        return extras
    }

    private fun restoreFromBackupStream(input: java.io.InputStream): com.gogogo.appgo.data.BackupSummary {
        val restoredConfigs = mutableMapOf<String, String>()
        val summary = input.use {
            AppBackupManager.restoreFromZip(
                app.filesDir,
                it,
                onConfigEntry = { name, bytes -> restoredConfigs[name] = bytes.decodeToString() },
            ).getOrThrow()
        }
        restoredConfigs["app_config.json"]?.let { applyRestoredAppConfig(it) }
        restoredConfigs["weather_favorites.json"]?.let { favRaw ->
            app.getSharedPreferences("region_weather_cache", Context.MODE_PRIVATE).edit {
                putString("favorite_weather_locations_json", favRaw)
            }
        }
        restoredConfigs["baro_cal.json"]?.let { raw ->
            runCatching {
                val qnh = JSONObject(raw).optDouble("qnh_hpa", Double.NaN)
                if (qnh.isFinite()) com.gogogo.appgo.data.BarometricCalibrationStore.saveQnh(app, qnh)
            }
        }
        restoredConfigs["nav_target.json"]?.let { raw ->
            runCatching {
                val o = JSONObject(raw)
                val lat = o.optDouble("lat", Double.NaN)
                val lon = o.optDouble("lon", Double.NaN)
                if (lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0) {
                    com.gogogo.appgo.data.TargetGuidanceStore.save(
                        app,
                        com.gogogo.appgo.domain.navigation.NavTarget(o.optString("name", ""), lat, lon),
                    )
                }
            }
        }
        restoredConfigs["gear_checklist.json"]?.let { raw ->
            runCatching {
                val o = JSONObject(raw)
                val itemsJson = o.optString("items_json", "")
                if (itemsJson.isNotBlank()) {
                    app.getSharedPreferences("appgo_gear_checklist", Context.MODE_PRIVATE).edit {
                        putString("items_json", itemsJson)
                        putString("active_template", o.optString("active_template", "DAY_HIKE"))
                    }
                }
            }
        }
        restoredConfigs["favorite_places.json"]?.let { raw ->
            runCatching { com.gogogo.appgo.data.FavoritePlacesStore.replaceAllFromJson(app, raw) }
        }
        restoredConfigs["map_ui_prefs.json"]?.let { raw ->
            runCatching {
                val o = JSONObject(raw)
                app.getSharedPreferences("appgo_map_ui_prefs", Context.MODE_PRIVATE).edit {
                    val keys = o.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        when (val v = o.opt(k)) {
                            is Boolean -> putBoolean(k, v)
                            is String -> putString(k, v)
                            is Int -> putInt(k, v)
                            is Long -> putLong(k, v)
                            is Double -> if (v.isFinite()) putFloat(k, v.toFloat())
                        }
                    }
                }
            }
        }
        restoredConfigs["language_prefs.json"]?.let { raw ->
            runCatching {
                val tag = JSONObject(raw).optString("selected_locale_tag", "")
                if (tag.isNotBlank()) {
                    app.getSharedPreferences("appgo_language_prefs", Context.MODE_PRIVATE).edit {
                        putString("selected_locale_tag", tag)
                    }
                    // On API 33+, LocaleManager updates applicationLocales immediately without needing an Activity
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        com.gogogo.appgo.ui.theme.AppLanguageHelper.applyLanguage(app, tag)
                    }
                }
            }
        }
        return summary
    }

    private fun ls(resId: Int, vararg args: Any): String =
        com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, resId, *args)

    fun updateWebDavConfig(config: com.gogogo.appgo.data.WebDavConfig) {
        val saved = com.gogogo.appgo.data.WebDavConfigStore.save(app, config)
        uiState.update {
            if (saved) {
                it.copy(cloudBackupConfig = config)
            } else {
                it.copy(
                    cloudBackupConfig = config,
                    cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_err_keystore),
                    cloudBackupStatusIsError = true,
                )
            }
        }
    }

    fun testWebDavConnection() {
        val cfg = uiState.value.cloudBackupConfig
        if (!cfg.isConfigured) {
            uiState.update {
                it.copy(cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_err_unconfigured), cloudBackupStatusIsError = true)
            }
            return
        }
        if (uiState.value.cloudBackupBusy) return
        uiState.update {
            it.copy(cloudBackupBusy = true, cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_testing), cloudBackupStatusIsError = false)
        }
        scope.launch(Dispatchers.IO) {
            com.gogogo.appgo.data.WebDavBackupClient.testConnection(cfg)
                .onSuccess { count ->
                    val list = com.gogogo.appgo.data.WebDavBackupClient.listBackups(cfg).getOrDefault(emptyList())
                    uiState.update {
                        it.copy(
                            cloudBackupBusy = false,
                            cloudBackupItems = list,
                            cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_test_ok, count),
                            cloudBackupStatusIsError = false,
                        )
                    }
                }
                .onFailure { err ->
                    uiState.update {
                        it.copy(
                            cloudBackupBusy = false,
                            cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_test_fail, err.message ?: ls(com.gogogo.appgo.R.string.coord_err_unknown)),
                            cloudBackupStatusIsError = true,
                        )
                    }
                }
        }
    }

    fun refreshCloudBackups() {
        val cfg = uiState.value.cloudBackupConfig
        if (!cfg.isConfigured) {
            uiState.update {
                it.copy(cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_err_unconfigured), cloudBackupStatusIsError = true)
            }
            return
        }
        if (uiState.value.cloudBackupBusy) return
        uiState.update {
            it.copy(cloudBackupBusy = true, cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_listing), cloudBackupStatusIsError = false)
        }
        scope.launch(Dispatchers.IO) {
            com.gogogo.appgo.data.WebDavBackupClient.listBackups(cfg)
                .onSuccess { list ->
                    uiState.update {
                        it.copy(
                            cloudBackupBusy = false,
                            cloudBackupItems = list,
                            cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_list_ok, list.size),
                            cloudBackupStatusIsError = false,
                        )
                    }
                }
                .onFailure { err ->
                    uiState.update {
                        it.copy(
                            cloudBackupBusy = false,
                            cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_list_fail, err.message ?: ls(com.gogogo.appgo.R.string.coord_err_unknown)),
                            cloudBackupStatusIsError = true,
                        )
                    }
                }
        }
    }

    fun backupToCloud() {
        val cfg = uiState.value.cloudBackupConfig
        if (!cfg.isConfigured) {
            uiState.update {
                it.copy(cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_err_unconfigured), cloudBackupStatusIsError = true)
            }
            return
        }
        if (uiState.value.cloudBackupBusy) return
        uiState.update {
            it.copy(cloudBackupBusy = true, cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_uploading), cloudBackupStatusIsError = false)
        }
        scope.launch(Dispatchers.IO) {
            val fileName = com.gogogo.appgo.data.WebDavBackupHelper.buildBackupFileName()
            val tempZip = java.io.File(app.cacheDir, fileName)
            val result = runCatching {
                val extras = buildBackupExtras()
                val summary = tempZip.outputStream().use { out ->
                    AppBackupManager.exportToZip(app.filesDir, out, extraConfigEntries = extras).getOrThrow()
                }
                com.gogogo.appgo.data.WebDavBackupClient.uploadBackup(cfg, fileName, tempZip).getOrThrow()
                summary
            }
            runCatching { tempZip.delete() }
            result.onSuccess { summary ->
                val policy = com.gogogo.appgo.data.WebDavConfigStore.loadAutoPolicy(app)
                var list = com.gogogo.appgo.data.WebDavBackupClient.listBackups(cfg).getOrDefault(uiState.value.cloudBackupItems)
                var prunedCount = 0
                if (policy.maxRetainedCount > 0 && list.size > policy.maxRetainedCount) {
                    val expired = com.gogogo.appgo.data.BackupRetentionPolicy.selectExpired(list, policy.maxRetainedCount)
                    expired.forEach { oldItem ->
                        if (com.gogogo.appgo.data.WebDavBackupClient.deleteBackup(cfg, oldItem).isSuccess) {
                            prunedCount += 1
                        }
                    }
                    if (prunedCount > 0) {
                        list = com.gogogo.appgo.data.WebDavBackupClient.listBackups(cfg).getOrDefault(list)
                    }
                }
                val baseMsg = ls(
                    com.gogogo.appgo.R.string.cloud_upload_ok,
                    fileName,
                    summary.gpxCount,
                    summary.photoCount,
                    summary.configCount,
                )
                val finalMsg = if (prunedCount > 0) {
                    baseMsg + " · " + ls(com.gogogo.appgo.R.string.cloud_pruned_suffix, prunedCount)
                } else baseMsg
                uiState.update {
                    it.copy(
                        cloudBackupBusy = false,
                        cloudBackupItems = list,
                        cloudBackupStatus = finalMsg,
                        cloudBackupStatusIsError = false,
                    )
                }
            }.onFailure { err ->
                uiState.update {
                    it.copy(
                        cloudBackupBusy = false,
                        cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_upload_fail, err.message ?: ls(com.gogogo.appgo.R.string.coord_err_unknown)),
                        cloudBackupStatusIsError = true,
                    )
                }
            }
        }
    }

    fun autoBackupAfterRecordingIfEligible() {
        val cfg = uiState.value.cloudBackupConfig
        val policy = com.gogogo.appgo.data.WebDavConfigStore.loadAutoPolicy(app)
        if (!policy.autoBackupOnFinish || !cfg.isConfigured || uiState.value.cloudBackupBusy) return
        if (policy.wifiOnly) {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            val unmetered = caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
            if (!unmetered) {
                uiState.update {
                    it.copy(
                        cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_auto_skip_metered),
                        cloudBackupStatusIsError = false,
                    )
                }
                return
            }
        }
        backupToCloud()
    }

    fun restoreFromCloud(item: com.gogogo.appgo.data.WebDavBackupItem) {
        val cfg = uiState.value.cloudBackupConfig
        if (!cfg.isConfigured || uiState.value.cloudBackupBusy) return
        uiState.update {
            it.copy(cloudBackupBusy = true, cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_restoring, item.fileName), cloudBackupStatusIsError = false)
        }
        scope.launch(Dispatchers.IO) {
            val tempZip = java.io.File(app.cacheDir, "restore_${item.fileName}")
            val result = runCatching {
                com.gogogo.appgo.data.WebDavBackupClient.downloadBackup(cfg, item, tempZip).getOrThrow()
                tempZip.inputStream().use { restoreFromBackupStream(it) }
            }
            runCatching { tempZip.delete() }
            result.onSuccess { summary ->
                persistSettings()
                uiState.update {
                    it.copy(
                        cloudBackupBusy = false,
                        cloudBackupStatus = ls(
                            com.gogogo.appgo.R.string.cloud_restore_ok,
                            summary.gpxCount,
                            summary.photoCount,
                            summary.configCount,
                        ),
                        cloudBackupStatusIsError = false,
                    )
                }
                onBackupRestored()
            }.onFailure { err ->
                uiState.update {
                    it.copy(
                        cloudBackupBusy = false,
                        cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_restore_fail, err.message ?: ls(com.gogogo.appgo.R.string.restore_err_corrupt)),
                        cloudBackupStatusIsError = true,
                    )
                }
            }
        }
    }

    fun deleteCloudBackup(item: com.gogogo.appgo.data.WebDavBackupItem) {
        val cfg = uiState.value.cloudBackupConfig
        if (!cfg.isConfigured || uiState.value.cloudBackupBusy) return
        uiState.update {
            it.copy(cloudBackupBusy = true, cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_deleting), cloudBackupStatusIsError = false)
        }
        scope.launch(Dispatchers.IO) {
            com.gogogo.appgo.data.WebDavBackupClient.deleteBackup(cfg, item)
                .onSuccess {
                    uiState.update {
                        it.copy(
                            cloudBackupBusy = false,
                            cloudBackupItems = it.cloudBackupItems.filterNot { existing -> existing.fileName == item.fileName },
                            cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_delete_ok, item.fileName),
                            cloudBackupStatusIsError = false,
                        )
                    }
                }
                .onFailure { err ->
                    uiState.update {
                        it.copy(
                            cloudBackupBusy = false,
                            cloudBackupStatus = ls(com.gogogo.appgo.R.string.cloud_delete_fail, err.message ?: ls(com.gogogo.appgo.R.string.coord_err_unknown)),
                            cloudBackupStatusIsError = true,
                        )
                    }
                }
        }
    }

    fun exportBackupToUri(uri: Uri) {
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                val extras = buildBackupExtras()
                val out = app.contentResolver.openOutputStream(uri)
                    ?: error(ls(com.gogogo.appgo.R.string.backup_err_open_out))
                out.use { AppBackupManager.exportToZip(app.filesDir, it, extraConfigEntries = extras).getOrThrow() }
            }
            result.onSuccess { summary ->
                uiState.update {
                    it.copy(
                        backupStatus = ls(com.gogogo.appgo.R.string.backup_ok, summary.gpxCount, summary.photoCount, summary.configCount),
                        backupStatusIsError = false,
                    )
                }
            }.onFailure { err ->
                uiState.update {
                    it.copy(
                        backupStatus = ls(com.gogogo.appgo.R.string.backup_fail, err.message ?: ls(com.gogogo.appgo.R.string.coord_err_unknown)),
                        backupStatusIsError = true,
                    )
                }
            }
        }
    }

    fun restoreBackupFromUri(uri: Uri) {
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                val input = app.contentResolver.openInputStream(uri)
                    ?: error(ls(com.gogogo.appgo.R.string.backup_err_open_in))
                restoreFromBackupStream(input)
            }
            result.onSuccess { summary ->
                persistSettings()
                uiState.update {
                    it.copy(
                        backupStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(
                            app,
                            com.gogogo.appgo.R.string.restore_ok,
                            summary.gpxCount,
                            summary.photoCount,
                            summary.configCount,
                        ),
                        backupStatusIsError = false,
                    )
                }
                onBackupRestored()
            }.onFailure { err ->
                uiState.update {
                    it.copy(
                        backupStatus = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(
                            app,
                            com.gogogo.appgo.R.string.restore_fail,
                            err.message ?: com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(app, com.gogogo.appgo.R.string.restore_err_corrupt),
                        ),
                        backupStatusIsError = true,
                    )
                }
            }
        }
    }

    private fun applyRestoredAppConfig(rawJson: String) {
        runCatching {
            val o = JSONObject(rawJson)
            uiState.update { state ->
                val theme = o.optString("themeMode").takeIf { it.isNotBlank() }?.let {
                    runCatching { AppThemeMode.valueOf(it) }.getOrNull()
                } ?: state.settings.themeMode
                val unitSystem = o.optString("unitSystem").takeIf { it.isNotBlank() }?.let {
                    runCatching { com.gogogo.appgo.model.UnitSystem.valueOf(it) }.getOrNull()
                } ?: state.settings.unitSystem
                val navArr = o.optJSONArray("bottomNavOrder")
                val navOrder = if (navArr != null && navArr.length() > 0) {
                    buildList { for (i in 0 until navArr.length()) add(navArr.optString(i)) }.filter { it.isNotBlank() }
                } else state.settings.bottomNavOrder
                val emailArr = o.optJSONArray("shareRecipientEmails")
                val emails = if (emailArr != null) {
                    buildList { for (i in 0 until emailArr.length()) add(emailArr.optString(i)) }.filter { it.isNotBlank() }
                } else state.profile.shareRecipientEmails
                val metricsArr = o.optJSONArray("visibleMetrics")
                val metrics = if (metricsArr != null && metricsArr.length() > 0) {
                    buildList {
                        for (i in 0 until metricsArr.length()) {
                            runCatching {
                                com.gogogo.appgo.model.RecordingMetric.valueOf(metricsArr.optString(i))
                            }.getOrNull()?.let { add(it) }
                        }
                    }.toSet().ifEmpty { state.settings.visibleMetrics }
                } else state.settings.visibleMetrics
                val presetsRaw = o.optString("savedGpxPresets", "")
                val presets = if (presetsRaw.isNotBlank()) {
                    app.getSharedPreferences("appgo_settings", Context.MODE_PRIVATE).edit {
                        putString("saved_gpx_presets", presetsRaw)
                    }
                    com.gogogo.appgo.domain.navigation.GpxNamePreset.decodePresets(presetsRaw)
                } else state.savedGpxPresets
                val calOffset = o.optDouble("compassCalibrationOffsetDegrees", state.settings.compassCalibrationOffsetDegrees.toDouble())
                state.copy(
                    settings = state.settings.copy(
                        themeMode = theme,
                        unitSystem = unitSystem,
                        useTrueNorth = o.optBoolean("useTrueNorth", state.settings.useTrueNorth),
                        compassAutoCalibrationEnabled = o.optBoolean("compassAutoCalibrationEnabled", state.settings.compassAutoCalibrationEnabled),
                        compassCalibrationOffsetDegrees = if (calOffset.isFinite()) calOffset.toFloat() else state.settings.compassCalibrationOffsetDegrees,
                        visibleMetrics = metrics,
                        offRouteAlertEnabled = o.optBoolean("offRouteAlertEnabled", state.settings.offRouteAlertEnabled),
                        offRouteThresholdMeters = o.optInt("offRouteThresholdMeters", state.settings.offRouteThresholdMeters).coerceIn(10, 200),
                        voiceMilestonesEnabled = o.optBoolean("voiceMilestonesEnabled", state.settings.voiceMilestonesEnabled),
                        panelRefreshIntervalSeconds = o.optInt("panelRefreshIntervalSeconds", state.settings.panelRefreshIntervalSeconds).coerceIn(1, 30),
                        bottomNavOrder = navOrder.ifEmpty { state.settings.bottomNavOrder },
                    ),
                    savedGpxPresets = presets,
                    profile = state.profile.copy(
                        heightCm = o.optInt("profileHeightCm", state.profile.heightCm).coerceIn(100, 240),
                        weightKg = o.optInt("profileWeightKg", state.profile.weightKg).coerceIn(30, 200),
                        age = o.optInt("profileAge", state.profile.age).coerceIn(10, 110),
                        preferences = o.optString("profilePreferences", state.profile.preferences),
                        shareRecipientEmails = emails,
                    ),
                )
            }
        }
    }
}
