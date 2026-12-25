package com.gogogo.appgo.domain.navigation

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class GpxNameTemplate(val label: String) {
    DATE("日期"),
    DATE_TIME("日期时间"),
    LOCATION("地点"),
    DATE_LOCATION("日期+地点"),
}

/**
 * Pure Kotlin helper for generating outdoor GPX file name presets
 * such as "20261225_徒步", "20261225_1354_徒步", "中国_北京_徒步", or "20261225_北京_徒步".
 */
object GpxNamePreset {

    val ACTIVITY_TAGS = listOf("徒步", "跑步", "骑行", "越野", "攀登", "露营")

    private val DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)
    private val DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm", Locale.US)

    fun build(
        template: GpxNameTemplate,
        dateTime: LocalDateTime,
        addressText: String,
        activityTag: String,
        fallbackLat: Double? = null,
        fallbackLon: Double? = null,
    ): String {
        val tag = sanitize(activityTag).ifBlank { "轨迹" }
        val (country, city) = extractLocationParts(addressText, fallbackLat, fallbackLon)
        return when (template) {
            GpxNameTemplate.DATE -> "${dateTime.format(DATE_FMT)}_$tag"
            GpxNameTemplate.DATE_TIME -> "${dateTime.format(DATE_TIME_FMT)}_$tag"
            GpxNameTemplate.LOCATION -> {
                val locParts = listOf(country, city).filter { it.isNotBlank() }
                if (locParts.isEmpty()) "${dateTime.format(DATE_FMT)}_$tag"
                else "${locParts.joinToString("_")}_$tag"
            }
            GpxNameTemplate.DATE_LOCATION -> {
                val cityPart = city.ifBlank { country }
                if (cityPart.isBlank()) "${dateTime.format(DATE_FMT)}_$tag"
                else "${dateTime.format(DATE_FMT)}_${cityPart}_$tag"
            }
        }
    }

    /**
     * Best-effort extraction of (country, provinceOrCity) from Geocoder address strings
     * in either Chinese ("中国北京市海淀区...") or comma/space-separated international formats
     * ("Zermatt, Valais, Switzerland").
     */
    fun extractLocationParts(
        rawAddress: String,
        fallbackLat: Double? = null,
        fallbackLon: Double? = null,
    ): Pair<String, String> {
        val text = rawAddress.trim()
        // Ignore raw coordinate fallback labels like "经纬度 39.90000, 116.40000"
        val isCoordLabel = text.startsWith("经纬度") || text.isBlank()
        if (!isCoordLabel) {
            // Chinese compact address pattern: e.g. 中国北京市海淀区 / 中国广东省深圳市南山区
            val zhCountry = if (text.startsWith("中国")) "中国" else ""
            val rest = text.removePrefix("中国").trimStart(',', ' ', '，')
            if (zhCountry.isNotEmpty() || text.any { it in '\u4e00'..'\u9fa5' }) {
                val matchCity = Regex("""^([^省市自治区特别行政区]{2,8}(?:省|市|自治区|特别行政区))([^市区县州盟]{1,8}(?:市|州|盟|区))?""").find(rest)
                val first = matchCity?.groupValues?.getOrNull(1).orEmpty()
                val second = matchCity?.groupValues?.getOrNull(2).orEmpty()
                val city = when {
                    second.isNotBlank() && first.endsWith("省") -> second.removeSuffix("市").removeSuffix("区")
                    first.isNotBlank() -> first.removeSuffix("市").removeSuffix("省").removeSuffix("特别行政区")
                    else -> rest.take(6)
                }
                return sanitize(zhCountry) to sanitize(city)
            }

            // Comma-separated international format: "City, Region, Country"
            val parts = text.split(',', '，').map { it.trim() }.filter { it.isNotBlank() }
            if (parts.size >= 2) {
                val country = sanitize(parts.last())
                val city = sanitize(parts.first())
                return country to city
            }
            return "" to sanitize(text.take(10))
        }

        if (fallbackLat != null && fallbackLon != null && fallbackLat.isFinite() && fallbackLon.isFinite()) {
            val latStr = String.format(Locale.US, "%.2f", fallbackLat).replace('.', 'p').replace('-', 'm')
            val lonStr = String.format(Locale.US, "%.2f", fallbackLon).replace('.', 'p').replace('-', 'm')
            return "" to "${latStr}_${lonStr}"
        }
        return "" to ""
    }

    private fun sanitize(input: String): String = input
        .trim()
        .replace(Regex("[^a-zA-Z0-9_\\-\\u4e00-\\u9fa5]"), "_")
        .replace(Regex("_+"), "_")
        .trim('_')
}
