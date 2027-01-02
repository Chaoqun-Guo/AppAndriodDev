package com.gogogo.appgo.ui.screens

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.gogogo.appgo.domain.weather.OutdoorWeatherAdvisory
import com.gogogo.appgo.ui.theme.appSemanticColors

internal enum class WxSeverity(val label: String) {
    SAFE("适宜"),
    COOL("偏凉"),
    WARN("注意"),
    DANGER("警戒"),
    UNKNOWN("--"),
}

@Composable
internal fun WxSeverity.fg(): Color {
    val sem = appSemanticColors()
    return when (this) {
        WxSeverity.SAFE -> sem.safe
        WxSeverity.COOL -> sem.cool
        WxSeverity.WARN -> sem.warn
        WxSeverity.DANGER -> sem.danger
        WxSeverity.UNKNOWN -> sem.neutral
    }
}

@Composable
internal fun WxSeverity.bg(): Color {
    val sem = appSemanticColors()
    return when (this) {
        WxSeverity.SAFE -> sem.safeBg
        WxSeverity.COOL -> sem.coolBg
        WxSeverity.WARN -> sem.warnBg
        WxSeverity.DANGER -> sem.dangerBg
        WxSeverity.UNKNOWN -> sem.neutralBg
    }
}

internal fun wxTempSeverity(tempC: Float?): WxSeverity = when {
    tempC == null -> WxSeverity.UNKNOWN
    tempC <= 0f || tempC >= 35f -> WxSeverity.DANGER
    tempC >= 30f -> WxSeverity.WARN
    tempC < 10f -> WxSeverity.COOL
    else -> WxSeverity.SAFE
}

internal fun wxRainSeverity(mm: Float?): WxSeverity = when {
    mm == null -> WxSeverity.UNKNOWN
    mm >= 10f -> WxSeverity.DANGER
    mm >= 2f -> WxSeverity.WARN
    mm > 0.1f -> WxSeverity.COOL
    else -> WxSeverity.SAFE
}

internal fun wxWindSeverity(mps: Float?): WxSeverity = when {
    mps == null -> WxSeverity.UNKNOWN
    mps >= 10.8f -> WxSeverity.DANGER
    mps >= 5.5f -> WxSeverity.WARN
    else -> WxSeverity.SAFE
}

internal fun wxUvSeverity(uv: Float?): WxSeverity = when {
    uv == null -> WxSeverity.UNKNOWN
    uv >= 8f -> WxSeverity.DANGER
    uv >= 5f -> WxSeverity.WARN
    else -> WxSeverity.SAFE
}

internal fun isZhLocale(context: android.content.Context): Boolean =
    context.resources.configuration.locales[0].language.startsWith("zh", ignoreCase = true)

internal fun localizeWxLabel(raw: String, isZh: Boolean): String {
    if (isZh) return raw
    return raw
        .replace("大部晴朗", "Mostly Clear")
        .replace("雷暴伴冰雹", "Thunderstorm & Hail")
        .replace("冻毛毛雨", "Freezing Drizzle")
        .replace("雷阵雨", "Thunderstorm")
        .replace("毛毛雨", "Drizzle")
        .replace("多云", "Cloudy")
        .replace("晴", "Clear")
        .replace("阴", "Overcast")
        .replace("雾", "Fog")
        .replace("冻雨", "Freezing Rain")
        .replace("小雨", "Light Rain")
        .replace("中雨", "Moderate Rain")
        .replace("大雨", "Heavy Rain")
        .replace("阵雨", "Showers")
        .replace("小雪", "Light Snow")
        .replace("中雪", "Moderate Snow")
        .replace("大雪", "Heavy Snow")
        .replace("阵雪", "Snow Showers")
        .replace("未知", "Unknown")
        .replace("实时天气", "Live")
        .replace("等待联网更新", "Offline · Waiting")
}

internal fun localizeDaylightCountdown(label: String, isZh: Boolean): String {
    if (isZh) return label
    return label
        .replace("距日落", "Sunset in")
        .replace("距日出", "Sunrise in")
        .replace("已日落", "Past sunset")
        .replace("日出前", "Before sunrise")
}

internal fun localizeAdvisory(advice: OutdoorWeatherAdvisory, isZh: Boolean): OutdoorWeatherAdvisory {
    if (isZh) return advice
    val title = when (advice.title) {
        "雷暴风险" -> "Thunderstorm Risk"
        "强风警示" -> "High Wind Alert"
        "阵风注意" -> "Gusty Winds"
        "降水概率高" -> "High Rain Chance"
        "低温防失温" -> "Cold / Hypothermia"
        "高温补水" -> "Heat & Hydration"
        "强紫外线" -> "High UV"
        "能见度偏低" -> "Low Visibility"
        "低温结冰" -> "Freezing / Ice Risk"
        "注意降雨" -> "Rain Expected"
        "强降水风险" -> "Heavy Rain Risk"
        "适宜户外" -> "Good Conditions"
        else -> advice.title
    }
    val detail = when (advice.title) {
        "雷暴风险" -> "Thunderstorms possible in next 12h. Avoid ridges, lone trees & exposed peaks."
        "强风警示" -> "Strong winds detected. Secure tent lines and watch for wind chill on passes."
        "阵风注意" -> "Noticeable wind chill. Bring a windproof outer layer."
        "降水概率高" -> "High chance of rain in next 6h. Pack rain gear and avoid low creek beds."
        "低温防失温" -> "Cold temperatures ahead. Stay insulated and keep base layers dry."
        "高温补水" -> "High temperatures. Increase water and electrolyte intake."
        "强紫外线" -> "High UV index. Use sunscreen, hat, and sunglasses."
        "能见度偏低" -> "Low visibility. Enable offline GPS track navigation."
        "低温结冰" -> "Sub-zero low expected; watch for icy trails early/late."
        "注意降雨" -> "Rain likely; bring waterproof layers."
        "强降水风险" -> "Heavy precipitation expected; avoid creek crossings."
        "适宜户外" -> "Weather looks steady overall. Stay alert for local mountain shifts."
        else -> advice.detail
    }
    return advice.copy(title = title, detail = detail)
}

internal fun wxEmoji(label: String, isNight: Boolean = false): String = when {
    label.contains("雷") -> "⛈"
    label.contains("雪") -> "❄"
    label.contains("雨") -> "🌧"
    label.contains("雾") -> "🌫"
    label.contains("阴") -> "☁"
    label.contains("多云") -> if (isNight) "☁" else "⛅"
    label.contains("晴") -> if (isNight) "🌙" else "☀"
    else -> if (isNight) "🌙" else "🌤"
}

/**
 * Returns `true` when [hhMm] falls strictly before [sunrise] or at/after [sunset].
 * Falls back to `false` if sunrise/sunset strings are unavailable.
 */
internal fun isNightClockTime(hhMm: String, sunrise: String, sunset: String): Boolean {
    fun parseMin(raw: String): Int? {
        val parts = raw.trim().split(":")
        if (parts.size < 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }
    val cur = parseMin(hhMm) ?: return false
    val sr = parseMin(sunrise) ?: return false
    val ss = parseMin(sunset) ?: return false
    return cur < sr || cur >= ss
}

internal fun computeDaylightDuration(sunrise: String, sunset: String): String {
    val sr = sunrise.split(":")
    val ss = sunset.split(":")
    if (sr.size != 2 || ss.size != 2) return "--"
    val srMin = (sr[0].toIntOrNull() ?: return "--") * 60 + (sr[1].toIntOrNull() ?: return "--")
    val ssMin = (ss[0].toIntOrNull() ?: return "--") * 60 + (ss[1].toIntOrNull() ?: return "--")
    val diff = ssMin - srMin
    if (diff <= 0) return "--"
    return "${diff / 60}h ${diff % 60}m"
}

