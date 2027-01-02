package com.gogogo.appgo.ui.coordinator

import androidx.core.content.edit
import android.content.SharedPreferences
import com.gogogo.appgo.data.SecureSecretStore
import com.gogogo.appgo.model.AppSettings
import com.gogogo.appgo.model.AppThemeMode
import com.gogogo.appgo.model.RecordingMetric
import com.gogogo.appgo.model.ServiceIntegrationConfig
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.model.UserProfile
import com.gogogo.appgo.ui.AppUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

/**
 * Domain coordinator encapsulating persisted app settings, user profile, theme mode,
 * bottom navigation ordering, and secure Android Keystore credential storage.
 */
class SettingsCoordinator(
    private val prefs: SharedPreferences,
    private val uiState: MutableStateFlow<AppUiState>,
) {
    private val defaultNavOrder = listOf("PANEL", "NAV", "WEATHER", "HOME", "RECORD", "PROFILE")

    fun normalizeBottomNavOrder(raw: List<String>): List<String> {
        val valid = defaultNavOrder.toSet()
        val picked = raw.map { it.trim().uppercase(Locale.ROOT) }.filter { it in valid }.distinct()
        return picked + defaultNavOrder.filterNot { it in picked }
    }

    fun reorderBottomNav(newOrder: List<String>) {
        val normalized = normalizeBottomNavOrder(newOrder)
        uiState.update { it.copy(settings = it.settings.copy(bottomNavOrder = normalized)) }
        persistSettings()
    }

    fun resetBottomNavOrder() {
        uiState.update {
            it.copy(settings = it.settings.copy(bottomNavOrder = defaultNavOrder))
        }
        persistSettings()
    }

    fun setThemeMode(mode: AppThemeMode) {
        uiState.update { it.copy(settings = it.settings.copy(themeMode = mode)) }
        persistSettings()
    }

    fun setUnitSystem(unitSystem: UnitSystem) {
        uiState.update { it.copy(settings = it.settings.copy(unitSystem = unitSystem)) }
        persistSettings()
    }

    fun setUseTrueNorth(useTrueNorth: Boolean) {
        uiState.update { it.copy(settings = it.settings.copy(useTrueNorth = useTrueNorth)) }
        persistSettings()
    }

    fun setPanelRefreshIntervalSeconds(seconds: Int): Int {
        val clamped = seconds.coerceIn(1, 30)
        uiState.update { it.copy(settings = it.settings.copy(panelRefreshIntervalSeconds = clamped)) }
        persistSettings()
        return clamped
    }

    fun updateProfile(profile: UserProfile) {
        val cleaned = profile.copy(
            shareRecipientEmails = profile.shareRecipientEmails
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct(),
            emergencyPhones = profile.emergencyPhones
                .map { it.trim().replace(" ", "") }
                .filter { it.isNotBlank() }
                .distinct()
                .take(10),
        )
        uiState.update { it.copy(profile = cleaned) }
        persistProfile()
    }

    fun loadSettings() {
        val themeMode = runCatching {
            AppThemeMode.valueOf(
                prefs.getString("app_theme_mode", AppThemeMode.SYSTEM.name) ?: AppThemeMode.SYSTEM.name,
            )
        }.getOrElse { AppThemeMode.SYSTEM }
        val unitSystem = runCatching {
            UnitSystem.valueOf(
                prefs.getString("app_unit_system", UnitSystem.METRIC.name) ?: UnitSystem.METRIC.name,
            )
        }.getOrElse { UnitSystem.METRIC }
        val useTrueNorth = prefs.getBoolean("use_true_north", true)
        val offRouteAlertEnabled = prefs.getBoolean("off_route_alert_enabled", true)
        val offRouteThresholdMeters = prefs.getInt("off_route_threshold_meters", 20).coerceIn(10, 200)
        val voiceMilestonesEnabled = prefs.getBoolean("voice_milestones_enabled", false)
        val metricsRaw = prefs.getString("visible_metrics", null)
        val metrics = metricsRaw
            ?.split(",")
            ?.mapNotNull { name -> RecordingMetric.entries.find { it.name == name } }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
            ?: AppSettings().visibleMetrics

        val mapApiKey = SecureSecretStore.decrypt(prefs.getString("map_api_key", "") ?: "")
        val mapUseSystemService = prefs.getBoolean("map_use_system_service", true)
        val mapEnabled = prefs.getBoolean("map_enabled", false) && mapApiKey.isNotBlank()
        val weatherApiKey = SecureSecretStore.decrypt(prefs.getString("weather_api_key", "") ?: "")
        val weatherEnabled = prefs.getBoolean("weather_enabled", false) && weatherApiKey.isNotBlank()
        val shareApiKey = SecureSecretStore.decrypt(prefs.getString("share_api_key", "") ?: "")
        val shareEnabled = prefs.getBoolean("share_enabled", false) && shareApiKey.isNotBlank()
        val smtpHost = prefs.getString("smtp_host", "") ?: ""
        val smtpPort = prefs.getInt("smtp_port", 587).coerceIn(1, 65535)
        val smtpUsername = prefs.getString("smtp_username", "") ?: ""
        val smtpPassword = SecureSecretStore.decrypt(prefs.getString("smtp_password", "") ?: "")
        val smtpFromEmail = prefs.getString("smtp_from_email", "") ?: ""
        val smtpUseTls = prefs.getBoolean("smtp_use_tls", true)
        val smtpEnabled = prefs.getBoolean("smtp_enabled", false)
        val panelRefreshIntervalSeconds = prefs.getInt("panel_refresh_interval_sec", 2).coerceIn(1, 30)
        val compassAutoCalibrationEnabled = prefs.getBoolean("compass_auto_calibration_enabled", true)
        val bottomNavOrder = normalizeBottomNavOrder(
            prefs.getString("bottom_nav_order", null)
                ?.split(",")
                ?.map { it.trim().uppercase(Locale.ROOT) }
                ?: emptyList(),
        )
        val compassCalibrationOffsetDegrees = prefs.getFloat("compass_calibration_offset_deg", 0f)

        uiState.update {
            it.copy(
                offRouteAlertEnabled = offRouteAlertEnabled,
                offRouteThresholdMeters = offRouteThresholdMeters,
                settings = AppSettings(
                    themeMode = themeMode,
                    unitSystem = unitSystem,
                    useTrueNorth = useTrueNorth,
                    offRouteAlertEnabled = offRouteAlertEnabled,
                    offRouteThresholdMeters = offRouteThresholdMeters,
                    voiceMilestonesEnabled = voiceMilestonesEnabled,
                    visibleMetrics = metrics,
                    panelRefreshIntervalSeconds = panelRefreshIntervalSeconds,
                    compassAutoCalibrationEnabled = compassAutoCalibrationEnabled,
                    compassCalibrationOffsetDegrees = compassCalibrationOffsetDegrees,
                    bottomNavOrder = bottomNavOrder,
                    serviceIntegration = ServiceIntegrationConfig(
                        mapUseSystemService = mapUseSystemService,
                        mapApiKey = mapApiKey,
                        mapEnabled = mapEnabled,
                        weatherApiKey = weatherApiKey,
                        weatherEnabled = weatherEnabled,
                        shareApiKey = shareApiKey,
                        shareEnabled = shareEnabled,
                        smtpHost = smtpHost,
                        smtpPort = smtpPort,
                        smtpUsername = smtpUsername,
                        smtpPassword = smtpPassword,
                        smtpFromEmail = smtpFromEmail,
                        smtpUseTls = smtpUseTls,
                        smtpEnabled = smtpEnabled,
                    ),
                ),
            )
        }
    }

    fun loadProfile() {
        val recipients = prefs.getString("profile_share_recipients", null)
            ?.split(";")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.distinct()
            ?: emptyList()
        val phones = prefs.getString("profile_emergency_phones", null)
            ?.split(";")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.distinct()
            ?: emptyList()
        uiState.update {
            it.copy(
                profile = it.profile.copy(
                    heightCm = prefs.getInt("profile_height_cm", it.profile.heightCm).coerceIn(100, 240),
                    weightKg = prefs.getInt("profile_weight_kg", it.profile.weightKg).coerceIn(30, 200),
                    age = prefs.getInt("profile_age", it.profile.age).coerceIn(10, 110),
                    preferences = prefs.getString("profile_preferences", it.profile.preferences) ?: it.profile.preferences,
                    shareRecipientEmails = recipients,
                    emergencyPhones = phones,
                ),
            )
        }
    }

    fun persistSettings() {
        val settings = uiState.value.settings
        prefs.edit {
            putString("app_theme_mode", settings.themeMode.name)
            putString("app_unit_system", settings.unitSystem.name)
            putBoolean("use_true_north", settings.useTrueNorth)
            putBoolean("off_route_alert_enabled", settings.offRouteAlertEnabled)
            putInt("off_route_threshold_meters", settings.offRouteThresholdMeters)
            putBoolean("voice_milestones_enabled", settings.voiceMilestonesEnabled)
            putString("visible_metrics", settings.visibleMetrics.joinToString(",") { it.name })
            putInt("panel_refresh_interval_sec", settings.panelRefreshIntervalSeconds)
            putBoolean("compass_auto_calibration_enabled", settings.compassAutoCalibrationEnabled)
            putFloat("compass_calibration_offset_deg", settings.compassCalibrationOffsetDegrees)
            putString("bottom_nav_order", normalizeBottomNavOrder(settings.bottomNavOrder).joinToString(","))
            putString("smtp_host", settings.serviceIntegration.smtpHost)
            putInt("smtp_port", settings.serviceIntegration.smtpPort)
            putString("smtp_username", settings.serviceIntegration.smtpUsername)
            val encryptedSmtpPassword = SecureSecretStore.encryptOrNull(settings.serviceIntegration.smtpPassword)
            if (encryptedSmtpPassword != null) {
                putString("smtp_password", encryptedSmtpPassword)
            }
            putString("smtp_from_email", settings.serviceIntegration.smtpFromEmail)
            putBoolean("smtp_use_tls", settings.serviceIntegration.smtpUseTls)
            putBoolean("smtp_enabled", settings.serviceIntegration.smtpEnabled)
        }
    }

    fun persistProfile() {
        val profile = uiState.value.profile
        prefs.edit {
            putInt("profile_height_cm", profile.heightCm.coerceIn(100, 240))
            putInt("profile_weight_kg", profile.weightKg.coerceIn(30, 200))
            putInt("profile_age", profile.age.coerceIn(10, 110))
            putString("profile_preferences", profile.preferences)
            putString("profile_share_recipients", profile.shareRecipientEmails.joinToString(";"))
            putString("profile_emergency_phones", profile.emergencyPhones.joinToString(";"))
        }
    }
}
