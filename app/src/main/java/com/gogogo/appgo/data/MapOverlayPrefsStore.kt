package com.gogogo.appgo.data

import android.content.Context
import com.gogogo.appgo.domain.navigation.GpxNamePreset
import com.gogogo.appgo.domain.navigation.GpxNameToken
import com.gogogo.appgo.domain.navigation.GpxNameTokenType
import com.gogogo.appgo.ui.common.TrackMapBasemap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single source of truth for persisted map overlay & UI drawer preferences across tab switches
 * and app restarts. Backed by SharedPreferences + live StateFlow for instant cross-screen sync.
 */
object MapOverlayPrefsStore {
    private const val PREFS_NAME = "appgo_map_ui_prefs"

    private const val KEY_CONTOURS_VISIBLE = "contours_visible"

    // Record module
    private const val KEY_REC_BASEMAP = "rec_basemap"
    private const val KEY_REC_HEADING_UP = "rec_heading_up"
    private const val KEY_REC_MAP_TOOLS_EXP = "rec_map_tools_exp"
    private const val KEY_REC_SHEET_EXP = "rec_sheet_exp"
    private const val KEY_REC_NAMING_EXP = "rec_naming_exp"
    private const val KEY_REC_BUILDER_EXP = "rec_builder_exp"
    private const val KEY_REC_TIME_EXP = "rec_time_exp"
    private const val KEY_REC_CUSTOM_SAMPLING_EXP = "rec_custom_sampling_exp"
    private const val KEY_REC_REF_DRAWER_EXP = "rec_ref_drawer_exp"
    private const val KEY_REC_ACTIVITY = "rec_activity"
    private const val KEY_REC_CUSTOM_TOKENS = "rec_custom_tokens"
    private const val KEY_REC_KEEP_SCREEN_ON = "rec_keep_screen_on"
    private const val KEY_REC_HUD_TOOLS_EXP = "rec_hud_tools_exp"

    // Navigation module
    private const val KEY_NAV_BASEMAP = "nav_basemap"
    private const val KEY_NAV_HEADING_UP = "nav_heading_up"
    private const val KEY_NAV_AUTO_ZOOM = "nav_auto_zoom"
    private const val KEY_NAV_MAP_TOOLS_EXP = "nav_map_tools_exp"
    private const val KEY_NAV_SHEET_EXP = "nav_sheet_exp"
    private const val KEY_NAV_HUD_TOOLS_EXP = "nav_hud_tools_exp"

    private val _contoursVisibleFlow = MutableStateFlow(true)
    val contoursVisibleFlow: StateFlow<Boolean> = _contoursVisibleFlow.asStateFlow()
    @Volatile private var contoursLoaded = false

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun ensureContoursLoaded(context: Context) {
        if (contoursLoaded) return
        synchronized(this) {
            if (!contoursLoaded) {
                _contoursVisibleFlow.value = prefs(context).getBoolean(KEY_CONTOURS_VISIBLE, true)
                contoursLoaded = true
            }
        }
    }

    fun isContoursVisible(context: Context): Boolean {
        ensureContoursLoaded(context)
        return _contoursVisibleFlow.value
    }

    fun setContoursVisible(context: Context, visible: Boolean) {
        contoursLoaded = true
        _contoursVisibleFlow.value = visible
        prefs(context).edit().putBoolean(KEY_CONTOURS_VISIBLE, visible).apply()
    }

    // --- Record module ---
    fun getRecordBasemap(context: Context): TrackMapBasemap =
        parseBasemap(prefs(context).getString(KEY_REC_BASEMAP, null))

    fun setRecordBasemap(context: Context, basemap: TrackMapBasemap) {
        prefs(context).edit().putString(KEY_REC_BASEMAP, basemap.name).apply()
    }

    fun getRecordHeadingUp(context: Context): Boolean = prefs(context).getBoolean(KEY_REC_HEADING_UP, false)
    fun setRecordHeadingUp(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_REC_HEADING_UP, enabled).apply()
    }

    fun getRecordMapToolsExpanded(context: Context): Boolean = prefs(context).getBoolean(KEY_REC_MAP_TOOLS_EXP, false)
    fun setRecordMapToolsExpanded(context: Context, expanded: Boolean) {
        prefs(context).edit().putBoolean(KEY_REC_MAP_TOOLS_EXP, expanded).apply()
    }

    fun getRecordSheetExpanded(context: Context): Boolean = prefs(context).getBoolean(KEY_REC_SHEET_EXP, false)
    fun setRecordSheetExpanded(context: Context, expanded: Boolean) {
        prefs(context).edit().putBoolean(KEY_REC_SHEET_EXP, expanded).apply()
    }

    fun getRecordNamingExpanded(context: Context): Boolean = prefs(context).getBoolean(KEY_REC_NAMING_EXP, false)
    fun setRecordNamingExpanded(context: Context, expanded: Boolean) {
        prefs(context).edit().putBoolean(KEY_REC_NAMING_EXP, expanded).apply()
    }

    fun getRecordBuilderExpanded(context: Context): Boolean = prefs(context).getBoolean(KEY_REC_BUILDER_EXP, false)
    fun setRecordBuilderExpanded(context: Context, expanded: Boolean) {
        prefs(context).edit().putBoolean(KEY_REC_BUILDER_EXP, expanded).apply()
    }

    fun getRecordTimeExpanded(context: Context): Boolean = prefs(context).getBoolean(KEY_REC_TIME_EXP, false)
    fun setRecordTimeExpanded(context: Context, expanded: Boolean) {
        prefs(context).edit().putBoolean(KEY_REC_TIME_EXP, expanded).apply()
    }

    fun getRecordCustomSamplingExpanded(context: Context): Boolean = prefs(context).getBoolean(KEY_REC_CUSTOM_SAMPLING_EXP, false)
    fun setRecordCustomSamplingExpanded(context: Context, expanded: Boolean) {
        prefs(context).edit().putBoolean(KEY_REC_CUSTOM_SAMPLING_EXP, expanded).apply()
    }

    fun getRecordRefDrawerExpanded(context: Context): Boolean = prefs(context).getBoolean(KEY_REC_REF_DRAWER_EXP, false)
    fun setRecordRefDrawerExpanded(context: Context, expanded: Boolean) {
        prefs(context).edit().putBoolean(KEY_REC_REF_DRAWER_EXP, expanded).apply()
    }

    fun getRecordActivity(context: Context): String {
        val raw = prefs(context).getString(KEY_REC_ACTIVITY, null)
        return if (raw != null && raw in GpxNamePreset.ACTIVITY_TAGS) raw else GpxNamePreset.ACTIVITY_TAGS.first()
    }

    fun setRecordActivity(context: Context, activity: String) {
        prefs(context).edit().putString(KEY_REC_ACTIVITY, activity).apply()
    }

    fun getRecordCustomTokens(context: Context): List<GpxNameToken> =
        decodeTokens(prefs(context).getString(KEY_REC_CUSTOM_TOKENS, null))

    fun setRecordCustomTokens(context: Context, tokens: List<GpxNameToken>) {
        prefs(context).edit().putString(KEY_REC_CUSTOM_TOKENS, encodeTokens(tokens)).apply()
    }

    fun getRecordKeepScreenOn(context: Context): Boolean = prefs(context).getBoolean(KEY_REC_KEEP_SCREEN_ON, false)
    fun setRecordKeepScreenOn(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_REC_KEEP_SCREEN_ON, enabled).apply()
    }

    fun getRecordHudToolsExpanded(context: Context): Boolean = prefs(context).getBoolean(KEY_REC_HUD_TOOLS_EXP, false)
    fun setRecordHudToolsExpanded(context: Context, expanded: Boolean) {
        prefs(context).edit().putBoolean(KEY_REC_HUD_TOOLS_EXP, expanded).apply()
    }

    // --- Navigation module ---
    fun getNavBasemap(context: Context): TrackMapBasemap =
        parseBasemap(prefs(context).getString(KEY_NAV_BASEMAP, null))

    fun setNavBasemap(context: Context, basemap: TrackMapBasemap) {
        prefs(context).edit().putString(KEY_NAV_BASEMAP, basemap.name).apply()
    }

    fun getNavHeadingUp(context: Context): Boolean = prefs(context).getBoolean(KEY_NAV_HEADING_UP, false)
    fun setNavHeadingUp(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_NAV_HEADING_UP, enabled).apply()
    }

    fun getNavAutoZoom(context: Context): Boolean = prefs(context).getBoolean(KEY_NAV_AUTO_ZOOM, true)
    fun setNavAutoZoom(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_NAV_AUTO_ZOOM, enabled).apply()
    }

    fun getNavMapToolsExpanded(context: Context): Boolean = prefs(context).getBoolean(KEY_NAV_MAP_TOOLS_EXP, false)
    fun setNavMapToolsExpanded(context: Context, expanded: Boolean) {
        prefs(context).edit().putBoolean(KEY_NAV_MAP_TOOLS_EXP, expanded).apply()
    }

    fun getNavSheetExpanded(context: Context): Boolean = prefs(context).getBoolean(KEY_NAV_SHEET_EXP, false)
    fun setNavSheetExpanded(context: Context, expanded: Boolean) {
        prefs(context).edit().putBoolean(KEY_NAV_SHEET_EXP, expanded).apply()
    }

    fun getNavHudToolsExpanded(context: Context): Boolean = prefs(context).getBoolean(KEY_NAV_HUD_TOOLS_EXP, false)
    fun setNavHudToolsExpanded(context: Context, expanded: Boolean) {
        prefs(context).edit().putBoolean(KEY_NAV_HUD_TOOLS_EXP, expanded).apply()
    }

    // --- Pure testable helpers ---
    fun defaultTokens(): List<GpxNameToken> = listOf(
        GpxNameToken(GpxNameTokenType.DATE),
        GpxNameToken(GpxNameTokenType.LOCATION),
        GpxNameToken(GpxNameTokenType.ACTIVITY),
    )

    fun parseBasemap(raw: String?): TrackMapBasemap {
        if (raw.isNullOrBlank()) return TrackMapBasemap.OPENTOPO_HIKING
        val match = TrackMapBasemap.entries.firstOrNull { it.name == raw }
        return if (match != null && match != TrackMapBasemap.OFFLINE_CANVAS) match else TrackMapBasemap.OPENTOPO_HIKING
    }

    fun encodeTokens(tokens: List<GpxNameToken>): String {
        val arr = JSONArray()
        tokens.forEach { tok ->
            arr.put(
                JSONObject().apply {
                    put("k", tok.type.key)
                    if (tok.customText.isNotEmpty()) put("c", tok.customText)
                }
            )
        }
        return arr.toString()
    }

    fun decodeTokens(raw: String?): List<GpxNameToken> {
        if (raw.isNullOrBlank()) return defaultTokens()
        return runCatching {
            val arr = JSONArray(raw)
            val parsed = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val type = GpxNameTokenType.fromKey(obj.optString("k")) ?: continue
                    val custom = obj.optString("c", "")
                    add(GpxNameToken(type, custom))
                }
            }
            parsed.ifEmpty { defaultTokens() }
        }.getOrElse { defaultTokens() }
    }
}
