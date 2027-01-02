package com.gogogo.appgo.domain.safety

import kotlin.math.abs

data class BaroSample(
    val timestampMillis: Long,
    val pressureHpa: Float,
)

enum class BaroStormSensitivity(
    val stormDropHpa: Float,
    val warnDropHpa: Float,
    val label: String,
) {
    HIGH(stormDropHpa = 3.0f, warnDropHpa = 1.5f, label = "3 hPa"),
    STANDARD(stormDropHpa = 4.0f, warnDropHpa = 2.0f, label = "4 hPa"),
    CONSERVATIVE(stormDropHpa = 6.0f, warnDropHpa = 3.0f, label = "6 hPa"),
}

enum class BaroTrendLevel {
    COLLECTING,
    STABLE,
    RISING,
    FALLING_WARN,
    STORM_ALERT,
}

data class BarometricTrend(
    val level: BaroTrendLevel = BaroTrendLevel.COLLECTING,
    val deltaHpa: Float? = null,
    val windowMinutes: Int = 0,
    val label: String = "采样中",
    val advice: String = "需持续采集约 15 分钟以判断气压走势",
    val samples: List<BaroSample> = emptyList(),
)

/**
 * Pure local barometric pressure trend analyzer for offline weather/storm warnings.
 * Classic mountaineering heuristic: a drop of >= 4 hPa within 3 hours signals an approaching front or storm.
 */
object BarometricTrendAnalyzer {
    private const val MIN_SAMPLE_INTERVAL_MS = 5 * 60_000L
    private const val MAX_HISTORY_MS = 6 * 60 * 60_000L
    private const val MIN_WINDOW_MS = 15 * 60_000L
    private const val TARGET_WINDOW_MS = 3 * 60 * 60_000L

    fun recordSample(
        existing: List<BaroSample>,
        timestampMillis: Long,
        pressureHpa: Float,
        minIntervalMs: Long = MIN_SAMPLE_INTERVAL_MS,
    ): List<BaroSample> {
        if (!pressureHpa.isFinite() || pressureHpa !in 300f..1150f) return existing
        val cutoff = timestampMillis - MAX_HISTORY_MS
        val trimmed = existing.filter { it.timestampMillis >= cutoff && it.timestampMillis <= timestampMillis }
        val last = trimmed.lastOrNull()
        if (last != null && (timestampMillis - last.timestampMillis) < minIntervalMs) {
            return trimmed
        }
        return trimmed + BaroSample(timestampMillis, pressureHpa)
    }

    fun analyze(
        samples: List<BaroSample>,
        nowMillis: Long = samples.lastOrNull()?.timestampMillis ?: 0L,
        sensitivity: BaroStormSensitivity = BaroStormSensitivity.STANDARD,
    ): BarometricTrend {
        if (samples.size < 2) {
            return BarometricTrend(samples = samples)
        }
        val latest = samples.last()
        val targetTime = nowMillis - TARGET_WINDOW_MS
        // Choose the sample closest to 3h ago (preferring >= 15m old)
        val reference = samples
            .filter { latest.timestampMillis - it.timestampMillis >= MIN_WINDOW_MS }
            .minByOrNull { abs(it.timestampMillis - targetTime) }
            ?: return BarometricTrend(samples = samples)

        val spanMs = latest.timestampMillis - reference.timestampMillis
        val spanMinutes = (spanMs / 60_000L).toInt().coerceAtLeast(1)
        val delta = latest.pressureHpa - reference.pressureHpa
        // Scale short windows cautiously to a 3-hour rate only for alert classification when >= 60m
        val normalized3hDelta = if (spanMs >= 60 * 60_000L) {
            delta * (TARGET_WINDOW_MS.toFloat() / spanMs.toFloat())
        } else {
            delta
        }

        val (level, label, advice) = when {
            normalized3hDelta <= -sensitivity.stormDropHpa -> Triple(
                BaroTrendLevel.STORM_ALERT,
                "气压骤降",
                "约 ${spanMinutes} 分钟下降 ${"%.1f".format(abs(delta))} hPa，警惕强风雷暴或急剧降温，建议评估下撤或避险",
            )
            normalized3hDelta <= -sensitivity.warnDropHpa -> Triple(
                BaroTrendLevel.FALLING_WARN,
                "气压下降",
                "约 ${spanMinutes} 分钟下降 ${"%.1f".format(abs(delta))} hPa，天气可能转坏，请留意云层与风速变化",
            )
            normalized3hDelta >= 2.0f -> Triple(
                BaroTrendLevel.RISING,
                "气压上升",
                "约 ${spanMinutes} 分钟上升 ${"%.1f".format(delta)} hPa，天气趋势趋好或趋于稳定",
            )
            else -> Triple(
                BaroTrendLevel.STABLE,
                "气压平稳",
                "近 ${spanMinutes} 分钟变化 ${"%+.1f".format(delta)} hPa，暂无明显锋面信号",
            )
        }

        return BarometricTrend(
            level = level,
            deltaHpa = delta,
            windowMinutes = spanMinutes,
            label = label,
            advice = advice,
            samples = samples,
        )
    }

    fun encode(samples: List<BaroSample>): String =
        samples.joinToString(";") { "${it.timestampMillis}:${"%.2f".format(it.pressureHpa)}" }

    fun decode(raw: String?): List<BaroSample> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(";").mapNotNull { token ->
            val parts = token.split(":")
            if (parts.size != 2) return@mapNotNull null
            val ts = parts[0].toLongOrNull() ?: return@mapNotNull null
            val p = parts[1].toFloatOrNull()?.takeIf { it.isFinite() && it in 300f..1150f } ?: return@mapNotNull null
            BaroSample(ts, p)
        }
    }
}
