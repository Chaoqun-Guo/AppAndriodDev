package com.gogogo.appgo.ui.coordinator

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
                it.copy(shareEmailStatus = "请先在「我的 → SMTP 邮件服务」完成配置", shareEmailStatusIsError = true)
            }
            return
        }
        if (recipients.isEmpty()) {
            uiState.update {
                it.copy(shareEmailStatus = "请先在「我的 → 共享联系人邮箱」添加有效收件人", shareEmailStatusIsError = true)
            }
            return
        }
        if (state.shareEmailSending) return
        dispatchEmail(
            smtp = smtp,
            recipients = recipients,
            subject = "【SOS 求助】AppGo 户外位置共享",
            body = buildSosMessage(),
            pendingMsg = "正在发送求助邮件...",
            successMsg = "求助邮件已发送给 ${recipients.size} 位联系人",
            failPrefix = "发送失败",
            failFallback = "请检查网络或改用短信",
        )
    }

    fun sendTestSmtpEmail() {
        val state = uiState.value
        val smtp = state.settings.serviceIntegration
        val recipients = validRecipients(state)
        if (!smtp.smtpConfigured) {
            uiState.update {
                it.copy(shareEmailStatus = "请先填写完整的 SMTP 配置（主机、端口、账号、密码、发件人）", shareEmailStatusIsError = true)
            }
            return
        }
        if (recipients.isEmpty()) {
            uiState.update {
                it.copy(shareEmailStatus = "请先在上方添加至少一个有效的共享联系人邮箱", shareEmailStatusIsError = true)
            }
            return
        }
        if (state.shareEmailSending) return
        dispatchEmail(
            smtp = smtp,
            recipients = recipients,
            subject = "AppGo SMTP 测试邮件",
            body = "这是一封来自 AppGo 的 SMTP 测试邮件，说明邮件发送配置已正常工作。",
            pendingMsg = "正在发送测试邮件...",
            successMsg = "测试邮件已发送（${recipients.size} 位收件人）",
            failPrefix = "测试邮件发送失败",
            failFallback = "未知错误",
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

    fun exportBackupToUri(uri: Uri) {
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                val state = uiState.value
                val configJson = JSONObject().apply {
                    put("themeMode", state.settings.themeMode.name)
                    put("unitSystem", state.settings.unitSystem.name)
                    put("useTrueNorth", state.settings.useTrueNorth)
                    put("compassAutoCalibrationEnabled", state.settings.compassAutoCalibrationEnabled)
                    put("offRouteAlertEnabled", state.settings.offRouteAlertEnabled)
                    put("offRouteThresholdMeters", state.settings.offRouteThresholdMeters)
                    put("voiceMilestonesEnabled", state.settings.voiceMilestonesEnabled)
                    put("panelRefreshIntervalSeconds", state.settings.panelRefreshIntervalSeconds)
                    put("bottomNavOrder", JSONArray(state.settings.bottomNavOrder))
                    put("profileHeightCm", state.profile.heightCm)
                    put("profileWeightKg", state.profile.weightKg)
                    put("profileAge", state.profile.age)
                    put("profilePreferences", state.profile.preferences)
                    put("shareRecipientEmails", JSONArray(state.profile.shareRecipientEmails))
                }
                val extras = mutableMapOf("app_config.json" to configJson.toString().toByteArray(Charsets.UTF_8))
                val weatherPrefs = app.getSharedPreferences("region_weather_cache", Context.MODE_PRIVATE)
                weatherPrefs.getString("favorite_weather_locations_json", null)?.takeIf { it.isNotBlank() }?.let { favRaw ->
                    extras["weather_favorites.json"] = favRaw.toByteArray(Charsets.UTF_8)
                }
                // Include offline barometric QNH calibration, compass target, and gear checklist (excludes active alarms)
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
                val out = app.contentResolver.openOutputStream(uri) ?: error("无法写入目标文件")
                out.use { AppBackupManager.exportToZip(app.filesDir, it, extraConfigEntries = extras).getOrThrow() }
            }
            result.onSuccess { summary ->
                uiState.update {
                    it.copy(
                        backupStatus = "备份成功：${summary.gpxCount} 条轨迹、${summary.photoCount} 张航点照片、${summary.configCount} 项配置（不含加密密码）",
                        backupStatusIsError = false,
                    )
                }
            }.onFailure { err ->
                uiState.update {
                    it.copy(backupStatus = "备份失败: ${err.message ?: "未知错误"}", backupStatusIsError = true)
                }
            }
        }
    }

    fun restoreBackupFromUri(uri: Uri) {
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                val input = app.contentResolver.openInputStream(uri) ?: error("无法读取备份文件")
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
                    app.getSharedPreferences("region_weather_cache", Context.MODE_PRIVATE)
                        .edit()
                        .putString("favorite_weather_locations_json", favRaw)
                        .apply()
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
                            app.getSharedPreferences("appgo_gear_checklist", Context.MODE_PRIVATE)
                                .edit()
                                .putString("items_json", itemsJson)
                                .putString("active_template", o.optString("active_template", "DAY_HIKE"))
                                .apply()
                        }
                    }
                }
                restoredConfigs["favorite_places.json"]?.let { raw ->
                    runCatching { com.gogogo.appgo.data.FavoritePlacesStore.replaceAllFromJson(app, raw) }
                }
                summary
            }
            result.onSuccess { summary ->
                persistSettings()
                uiState.update {
                    it.copy(
                        backupStatus = "恢复成功：${summary.gpxCount} 条轨迹、${summary.photoCount} 张航点照片、${summary.configCount} 项配置",
                        backupStatusIsError = false,
                    )
                }
                onBackupRestored()
            }.onFailure { err ->
                uiState.update {
                    it.copy(backupStatus = "恢复失败: ${err.message ?: "文件损坏或格式不符"}", backupStatusIsError = true)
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
                state.copy(
                    settings = state.settings.copy(
                        themeMode = theme,
                        unitSystem = unitSystem,
                        useTrueNorth = o.optBoolean("useTrueNorth", state.settings.useTrueNorth),
                        compassAutoCalibrationEnabled = o.optBoolean("compassAutoCalibrationEnabled", state.settings.compassAutoCalibrationEnabled),
                        offRouteAlertEnabled = o.optBoolean("offRouteAlertEnabled", state.settings.offRouteAlertEnabled),
                        offRouteThresholdMeters = o.optInt("offRouteThresholdMeters", state.settings.offRouteThresholdMeters).coerceIn(10, 200),
                        voiceMilestonesEnabled = o.optBoolean("voiceMilestonesEnabled", state.settings.voiceMilestonesEnabled),
                        panelRefreshIntervalSeconds = o.optInt("panelRefreshIntervalSeconds", state.settings.panelRefreshIntervalSeconds).coerceIn(1, 30),
                        bottomNavOrder = navOrder.ifEmpty { state.settings.bottomNavOrder },
                    ),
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
