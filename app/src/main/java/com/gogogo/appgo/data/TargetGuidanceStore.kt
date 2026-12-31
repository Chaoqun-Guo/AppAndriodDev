package com.gogogo.appgo.data

import androidx.core.content.edit
import android.content.Context
import com.gogogo.appgo.domain.navigation.NavTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide persistent store for the user's active compass target coordinate.
 * Synchronizes Data Panel guidance and incoming `geo:` Intent links immediately.
 */
object TargetGuidanceStore {
    private const val PREFS_NAME = "appgo_nav_target"
    private const val KEY_ACTIVE = "active"
    private const val KEY_NAME = "name"
    private const val KEY_LAT = "lat"
    private const val KEY_LON = "lon"

    private val _targetFlow = MutableStateFlow<NavTarget?>(null)
    val targetFlow: StateFlow<NavTarget?> = _targetFlow.asStateFlow()

    @Volatile
    private var loaded = false

    fun load(context: Context): NavTarget? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val active = prefs.getBoolean(KEY_ACTIVE, false)
        val target = if (active) {
            val lat = prefs.getString(KEY_LAT, null)?.toDoubleOrNull()
            val lon = prefs.getString(KEY_LON, null)?.toDoubleOrNull()
            if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                NavTarget(prefs.getString(KEY_NAME, "") ?: "", lat, lon)
            } else null
        } else null
        _targetFlow.value = target
        loaded = true
        return target
    }

    fun get(context: Context): NavTarget? {
        if (!loaded) load(context)
        return _targetFlow.value
    }

    fun save(context: Context, target: NavTarget) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_ACTIVE, true)
            putString(KEY_NAME, target.name.take(40))
            putString(KEY_LAT, target.latitude.toString())
            putString(KEY_LON, target.longitude.toString())
        }
        _targetFlow.value = target
        loaded = true
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit { clear() }
        _targetFlow.value = null
        loaded = true
    }
}
