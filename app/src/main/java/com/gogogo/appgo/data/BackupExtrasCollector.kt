package com.gogogo.appgo.data

import android.content.Context
import com.gogogo.appgo.domain.navigation.GpxNamePreset
import com.gogogo.appgo.domain.navigation.SavedGpxPreset
import com.gogogo.appgo.model.AppSettings
import com.gogogo.appgo.model.UserProfile
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single source of truth collecting all non-secret app config entries for both
 * manual/cloud backups ([com.gogogo.appgo.ui.coordinator.SafetyCommsCoordinator])
 * and scheduled background backups ([com.gogogo.appgo.service.PeriodicCloudBackupJobService]).
 * Never includes encrypted SMTP/WebDAV passwords or API secrets.
 */
object BackupExtrasCollector {

    fun collectFromState(
        context: Context,
        settings: AppSettings,
        profile: UserProfile,
        savedGpxPresets: List<SavedGpxPreset>,
    ): Map<String, ByteArray> {
        val configJson = JSONObject().apply {
            put("themeMode", settings.themeMode.name)
            put("unitSystem", settings.unitSystem.name)
            put("useTrueNorth", settings.useTrueNorth)
            put("compassAutoCalibrationEnabled", settings.compassAutoCalibrationEnabled)
            put("compassCalibrationOffsetDegrees", settings.compassCalibrationOffsetDegrees.toDouble())
            put("visibleMetrics", JSONArray(settings.visibleMetrics.map { it.name }))
            put("offRouteAlertEnabled", settings.offRouteAlertEnabled)
            put("offRouteThresholdMeters", settings.offRouteThresholdMeters)
            put("voiceMilestonesEnabled", settings.voiceMilestonesEnabled)
            put("panelRefreshIntervalSeconds", settings.panelRefreshIntervalSeconds)
            put("bottomNavOrder", JSONArray(settings.bottomNavOrder))
            put("savedGpxPresets", GpxNamePreset.encodePresets(savedGpxPresets))
            put("profileHeightCm", profile.heightCm)
            put("profileWeightKg", profile.weightKg)
            put("profileAge", profile.age)
            put("profilePreferences", profile.preferences)
            put("shareRecipientEmails", JSONArray(profile.shareRecipientEmails))
            put("emergencyPhones", JSONArray(profile.emergencyPhones))
        }
        return collectSharedStores(context, configJson)
    }

    fun collectFromPrefs(context: Context): Map<String, ByteArray> {
        val sPrefs = context.getSharedPreferences("appgo_settings", Context.MODE_PRIVATE)
        val configJson = JSONObject().apply {
            sPrefs.getString("app_theme_mode", null)?.let { put("themeMode", it) }
            sPrefs.getString("app_unit_system", null)?.let { put("unitSystem", it) }
            put("useTrueNorth", sPrefs.getBoolean("use_true_north", false))
            put("compassAutoCalibrationEnabled", sPrefs.getBoolean("compass_auto_calibration_enabled", false))
            put("compassCalibrationOffsetDegrees", sPrefs.getFloat("compass_calibration_offset_deg", 0f).toDouble())
            sPrefs.getString("visible_metrics", null)?.takeIf { it.isNotBlank() }?.let { raw ->
                put("visibleMetrics", JSONArray(raw.split(",").filter { it.isNotBlank() }))
            }
            put("offRouteAlertEnabled", sPrefs.getBoolean("off_route_alert_enabled", true))
            put("offRouteThresholdMeters", sPrefs.getInt("off_route_threshold_meters", 35))
            put("voiceMilestonesEnabled", sPrefs.getBoolean("voice_milestones_enabled", false))
            put("panelRefreshIntervalSeconds", sPrefs.getInt("panel_refresh_interval_sec", 2))
            sPrefs.getString("bottom_nav_order", null)?.takeIf { it.isNotBlank() }?.let { raw ->
                put("bottomNavOrder", JSONArray(raw.split(",").filter { it.isNotBlank() }))
            }
            sPrefs.getString("saved_gpx_presets", null)?.takeIf { it.isNotBlank() }?.let { raw ->
                put("savedGpxPresets", raw)
            }
            put("profileHeightCm", sPrefs.getInt("profile_height_cm", 175))
            put("profileWeightKg", sPrefs.getInt("profile_weight_kg", 70))
            put("profileAge", sPrefs.getInt("profile_age", 30))
            put("profilePreferences", sPrefs.getString("profile_preferences", "").orEmpty())
            val emails = sPrefs.getString("profile_share_recipients", "").orEmpty()
                .split(";").map { it.trim() }.filter { it.isNotEmpty() }
            put("shareRecipientEmails", JSONArray(emails))
            val phones = sPrefs.getString("profile_emergency_phones", "").orEmpty()
                .split(";").map { it.trim() }.filter { it.isNotEmpty() }
            put("emergencyPhones", JSONArray(phones))
        }
        return collectSharedStores(context, configJson)
    }

    private fun collectSharedStores(context: Context, configJson: JSONObject): Map<String, ByteArray> {
        val extras = mutableMapOf("app_config.json" to configJson.toString().toByteArray(Charsets.UTF_8))
        val mapUiPrefs = context.getSharedPreferences("appgo_map_ui_prefs", Context.MODE_PRIVATE).all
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
        val langTag = context.getSharedPreferences("appgo_language_prefs", Context.MODE_PRIVATE)
            .getString("selected_locale_tag", "").orEmpty()
        if (langTag.isNotBlank()) {
            extras["language_prefs.json"] = JSONObject()
                .put("selected_locale_tag", langTag)
                .toString()
                .toByteArray(Charsets.UTF_8)
        }
        val weatherPrefs = context.getSharedPreferences("region_weather_cache", Context.MODE_PRIVATE)
        weatherPrefs.getString("favorite_weather_locations_json", null)?.takeIf { it.isNotBlank() }?.let { favRaw ->
            extras["weather_favorites.json"] = favRaw.toByteArray(Charsets.UTF_8)
        }
        val customQnh = BarometricCalibrationStore.getCustomQnhOrNull(context)
        val stormSens = BarometricCalibrationStore.loadSensitivity(context)
        extras["baro_cal.json"] = JSONObject().apply {
            if (customQnh != null) put("qnh_hpa", customQnh)
            put("storm_sensitivity", stormSens.name)
        }.toString().toByteArray(Charsets.UTF_8)
        TargetGuidanceStore.get(context)?.let { tgt ->
            extras["nav_target.json"] = JSONObject()
                .put("name", tgt.name)
                .put("lat", tgt.latitude)
                .put("lon", tgt.longitude)
                .toString()
                .toByteArray(Charsets.UTF_8)
        }
        val favPlaces = FavoritePlacesStore.getAll(context)
        if (favPlaces.isNotEmpty()) {
            extras["favorite_places.json"] = FavoritePlacesStore.encodeJson(favPlaces).toByteArray(Charsets.UTF_8)
        }
        val gearPrefs = context.getSharedPreferences("appgo_gear_checklist", Context.MODE_PRIVATE)
        val gearItemsRaw = gearPrefs.getString("items_json", null)?.takeIf { it.isNotBlank() }
        val mileageItemsRaw = gearPrefs.getString("mileage_items_json", null)?.takeIf { it.isNotBlank() }
        if (gearItemsRaw != null || mileageItemsRaw != null) {
            extras["gear_checklist.json"] = JSONObject().apply {
                if (gearItemsRaw != null) put("items_json", gearItemsRaw)
                if (mileageItemsRaw != null) put("mileage_items_json", mileageItemsRaw)
                put("active_template", gearPrefs.getString("active_template", "DAY_HIKE") ?: "DAY_HIKE")
            }.toString().toByteArray(Charsets.UTF_8)
        }
        val journalRaw = context.getSharedPreferences("appgo_trip_journal", Context.MODE_PRIVATE)
            .getString("entries_json", null)?.takeIf { it.isNotBlank() }
        if (journalRaw != null) {
            extras["trip_journal.json"] = journalRaw.toByteArray(Charsets.UTF_8)
        }
        val hrPrefs = context.getSharedPreferences("appgo_hr_alert_prefs", Context.MODE_PRIVATE)
        if (hrPrefs.contains("enabled") || hrPrefs.contains("ceiling_bpm")) {
            extras["hr_alert_prefs.json"] = JSONObject().apply {
                put("enabled", hrPrefs.getBoolean("enabled", false))
                put("ceiling_bpm", hrPrefs.getInt("ceiling_bpm", com.gogogo.appgo.domain.sensor.HeartRateAlertEvaluator.DEFAULT_MAX_BPM))
            }.toString().toByteArray(Charsets.UTF_8)
        }
        return extras
    }
}
