package com.gogogo.appgo.data

import androidx.core.content.edit
import android.content.Context
import com.gogogo.appgo.domain.navigation.NavTarget
import org.json.JSONArray
import org.json.JSONObject

data class RoutePlannerDraft(
    val plannerMode: Boolean = false,
    val profile: BRouterProfile = BRouterProfile.HIKING_MOUNTAIN,
    val start: NavTarget? = null,
    val vias: List<NavTarget?> = emptyList(),
    val end: NavTarget? = null,
    val loopEnabled: Boolean = false,
)

/**
 * Local persistent draft for the Navigation screen's mode and multi-stop route planner,
 * so switching tabs or backgrounding the app never discards a user's carefully picked stops.
 */
object RoutePlannerDraftStore {
    private const val PREFS_NAME = "appgo_nav_planner_draft"
    private const val KEY_JSON = "draft_json"

    fun load(context: Context): RoutePlannerDraft {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_JSON, null)
        return decodeJson(raw)
    }

    fun save(context: Context, draft: RoutePlannerDraft) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit {
            putString(KEY_JSON, encodeJson(draft))
        }
    }

    fun encodeJson(draft: RoutePlannerDraft): String = JSONObject().apply {
        put("plannerMode", draft.plannerMode)
        put("profile", draft.profile.name)
        put("loop", draft.loopEnabled)
        draft.start?.let { put("start", encodeTarget(it)) }
        draft.end?.let { put("end", encodeTarget(it)) }
        val arr = JSONArray()
        draft.vias.take(5).forEach { via ->
            arr.put(if (via != null) encodeTarget(via) else JSONObject.NULL)
        }
        put("vias", arr)
    }.toString()

    fun decodeJson(raw: String?): RoutePlannerDraft {
        if (raw.isNullOrBlank()) return RoutePlannerDraft()
        return runCatching {
            val o = JSONObject(raw)
            val prof = runCatching { BRouterProfile.valueOf(o.optString("profile", "")) }
                .getOrDefault(BRouterProfile.HIKING_MOUNTAIN)
            val viasArr = o.optJSONArray("vias")
            val vias = if (viasArr != null) {
                buildList {
                    for (i in 0 until viasArr.length().coerceAtMost(5)) {
                        val el = viasArr.opt(i)
                        add(if (el is JSONObject) decodeTarget(el) else null)
                    }
                }
            } else emptyList()
            RoutePlannerDraft(
                plannerMode = o.optBoolean("plannerMode", false),
                profile = prof,
                start = o.optJSONObject("start")?.let { decodeTarget(it) },
                vias = vias,
                end = o.optJSONObject("end")?.let { decodeTarget(it) },
                loopEnabled = o.optBoolean("loop", false),
            )
        }.getOrDefault(RoutePlannerDraft())
    }

    private fun encodeTarget(t: NavTarget): JSONObject = JSONObject().apply {
        put("name", t.name.take(40))
        put("lat", t.latitude)
        put("lon", t.longitude)
    }

    private fun decodeTarget(o: JSONObject): NavTarget? {
        val lat = o.optDouble("lat", Double.NaN)
        val lon = o.optDouble("lon", Double.NaN)
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return NavTarget(o.optString("name", ""), lat, lon)
    }
}
