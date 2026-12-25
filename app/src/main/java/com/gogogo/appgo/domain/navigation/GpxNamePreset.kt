package com.gogogo.appgo.domain.navigation

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

enum class GpxNameTemplate(val label: String) {
    DATE("日期"),
    DATE_TIME("日期时间"),
    LOCATION("地点"),
    DATE_LOCATION("日期+地点"),
}

/**
 * Modular token types that users can freely combine in any order to build GPX filenames,
 * e.g. [DATE, TIME, LOCATION, CUSTOM("西山环线"), ACTIVITY].
 */
enum class GpxNameTokenType(val label: String, val key: String) {
    DATE("日期", "DATE"),
    TIME("时间", "TIME"),
    LOCATION("地点", "LOC"),
    ACTIVITY("活动", "ACT"),
    ALTITUDE("海拔", "ALT"),
    CUSTOM("自定义", "CUSTOM");

    companion object {
        fun fromKey(key: String): GpxNameTokenType? =
            entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
    }
}

data class GpxNameToken(
    val type: GpxNameTokenType,
    val customText: String = "",
) {
    fun displayLabel(): String =
        if (type == GpxNameTokenType.CUSTOM) customText.ifBlank { "自定义" } else type.label
}

data class SavedGpxPreset(
    val name: String,
    val tokens: List<GpxNameToken>,
)

/**
 * Pure Kotlin helper for composing modular outdoor GPX file names and persisting
 * user-defined custom token templates & reusable literal strings.
 */
object GpxNamePreset {

    val ACTIVITY_TAGS = listOf("徒步", "跑步", "骑行", "越野", "攀登", "露营")

    private val DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)
    private val TIME_FMT = DateTimeFormatter.ofPattern("HHmm", Locale.US)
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
     * Composes a GPX filename stem from an arbitrary user-ordered list of [tokens].
     */
    fun buildFromTokens(
        tokens: List<GpxNameToken>,
        dateTime: LocalDateTime,
        addressText: String,
        activityTag: String,
        altitudeMeters: Double? = null,
        fallbackLat: Double? = null,
        fallbackLon: Double? = null,
        separator: String = "_",
    ): String {
        val (_, city) = extractLocationParts(addressText, fallbackLat, fallbackLon)
        val parts = tokens.mapNotNull { token ->
            when (token.type) {
                GpxNameTokenType.DATE -> dateTime.format(DATE_FMT)
                GpxNameTokenType.TIME -> dateTime.format(TIME_FMT)
                GpxNameTokenType.LOCATION -> city.ifBlank { null }
                GpxNameTokenType.ACTIVITY -> sanitize(activityTag).ifBlank { null }
                GpxNameTokenType.ALTITUDE -> altitudeMeters?.takeIf { it.isFinite() }?.let { "${it.roundToInt()}m" }
                GpxNameTokenType.CUSTOM -> sanitize(token.customText).ifBlank { null }
            }
        }
        return if (parts.isEmpty()) {
            "${dateTime.format(DATE_FMT)}_${sanitize(activityTag).ifBlank { "轨迹" }}"
        } else {
            parts.joinToString(separator)
        }
    }

    /** Compact serialization for storing custom presets in SharedPreferences (no external JSON dep). */
    fun encodePresets(presets: List<SavedGpxPreset>): String =
        presets.joinToString(";;") { preset ->
            val safeName = preset.name.replace(Regex("[;:|,]"), " ").trim()
            val encodedTokens = preset.tokens.joinToString(",") { tok ->
                if (tok.type == GpxNameTokenType.CUSTOM) {
                    "CUSTOM:${tok.customText.replace(Regex("[;:|,]"), "_").trim()}"
                } else {
                    tok.type.key
                }
            }
            "$safeName|$encodedTokens"
        }

    fun decodePresets(raw: String?): List<SavedGpxPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(";;").mapNotNull { entry ->
            val sep = entry.indexOf('|')
            if (sep <= 0) return@mapNotNull null
            val name = entry.substring(0, sep).trim()
            val tokensRaw = entry.substring(sep + 1)
            val tokens = tokensRaw.split(",").mapNotNull { piece ->
                if (piece.startsWith("CUSTOM:")) {
                    val txt = piece.removePrefix("CUSTOM:").trim()
                    if (txt.isNotEmpty()) GpxNameToken(GpxNameTokenType.CUSTOM, txt) else null
                } else {
                    GpxNameTokenType.fromKey(piece)?.let { GpxNameToken(it) }
                }
            }
            if (name.isNotBlank() && tokens.isNotEmpty()) SavedGpxPreset(name, tokens) else null
        }
    }

    fun extractLocationParts(
        rawAddress: String,
        fallbackLat: Double? = null,
        fallbackLon: Double? = null,
    ): Pair<String, String> {
        val text = rawAddress.trim()
        val isCoordLabel = text.startsWith("经纬度") || text.isBlank()
        if (!isCoordLabel) {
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
