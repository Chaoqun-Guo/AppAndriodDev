package com.gogogo.appgo.data

import androidx.core.content.edit
import android.content.Context
import com.gogogo.appgo.domain.safety.BarometricAltimeterCalibrator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared process-wide store for the user's manual barometric QNH calibration.
 * Keeps Data Panel hero altitude, barometer trend strip, and background GpsRecordingService
 * synchronized immediately whenever the user calibrates or resets QNH.
 */
object BarometricCalibrationStore {
    private const val PREFS_NAME = "appgo_baro_cal"
    private const val KEY_QNH_HPA = "qnh_hpa"
    private const val KEY_SENSITIVITY = "storm_sensitivity"

    fun loadSensitivity(context: Context): com.gogogo.appgo.domain.safety.BaroStormSensitivity {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SENSITIVITY, null)
        return com.gogogo.appgo.domain.safety.BaroStormSensitivity.entries
            .firstOrNull { it.name == raw }
            ?: com.gogogo.appgo.domain.safety.BaroStormSensitivity.STANDARD
    }

    fun saveSensitivity(
        context: Context,
        sensitivity: com.gogogo.appgo.domain.safety.BaroStormSensitivity,
    ) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit { putString(KEY_SENSITIVITY, sensitivity.name) }
    }

    private val _customQnhFlow = MutableStateFlow<Double?>(null)
    val customQnhFlow: StateFlow<Double?> = _customQnhFlow.asStateFlow()

    @Volatile
    private var loaded = false

    fun loadQnh(context: Context): Double {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getFloat(KEY_QNH_HPA, BarometricAltimeterCalibrator.STANDARD_SEA_LEVEL_HPA.toFloat()).toDouble()
            .coerceIn(BarometricAltimeterCalibrator.MIN_VALID_QNH_HPA, BarometricAltimeterCalibrator.MAX_VALID_QNH_HPA)
        _customQnhFlow.value = if (BarometricAltimeterCalibrator.isCustomCalibrated(raw)) raw else null
        loaded = true
        return raw
    }

    fun getCustomQnhOrNull(context: Context): Double? {
        if (!loaded) loadQnh(context)
        return _customQnhFlow.value
    }

    fun saveQnh(context: Context, qnhHpa: Double) {
        val clamped = qnhHpa.coerceIn(
            BarometricAltimeterCalibrator.MIN_VALID_QNH_HPA,
            BarometricAltimeterCalibrator.MAX_VALID_QNH_HPA,
        )
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit {
            putFloat(KEY_QNH_HPA, clamped.toFloat())
        }
        _customQnhFlow.value = if (BarometricAltimeterCalibrator.isCustomCalibrated(clamped)) clamped else null
        loaded = true
    }

    fun reset(context: Context) {
        saveQnh(context, BarometricAltimeterCalibrator.STANDARD_SEA_LEVEL_HPA)
    }
}
