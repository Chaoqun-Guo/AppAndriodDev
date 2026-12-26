package com.gogogo.appgo.domain.safety

import com.gogogo.appgo.domain.navigation.CoordFormatter
import com.gogogo.appgo.domain.replay.ReplayDomain
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class SosPayload(
    val latitude: Double?,
    val longitude: Double?,
    val altitudeMeters: Double?,
    val accuracyMeters: Float?,
    val addressText: String,
    val isRecording: Boolean,
    val fileName: String?,
    val offRouteDistanceMeters: Double?,
    val isOffline: Boolean,
    val batteryPercent: Int? = null,
    val estimatedRuntimeText: String? = null,
    val pressureHpa: Float? = null,
    val timestampMillis: Long = System.currentTimeMillis(),
)

data class TrackBackGuidance(
    val distanceToStartMeters: Double,
    val bearingToStartDegrees: Float,
    val pointCount: Int,
)

object SosHelper {
    private val timeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    fun formatSosMessage(payload: SosPayload): String {
        val timeText = timeFormatter.format(
            Instant.ofEpochMilli(payload.timestampMillis).atZone(ZoneId.systemDefault())
        )
        return buildString {
            appendLine("【AppGo 户外求助 / 位置共享】")
            appendLine("时间: $timeText")
            if (payload.latitude != null && payload.longitude != null) {
                val latStr = String.format(Locale.US, "%.6f", payload.latitude)
                val lonStr = String.format(Locale.US, "%.6f", payload.longitude)
                appendLine("坐标 (WGS-84): $latStr, $lonStr")
                appendLine("DMS: ${CoordFormatter.formatDms(payload.latitude, payload.longitude)}")
                appendLine("UTM: ${CoordFormatter.formatUtm(payload.latitude, payload.longitude)}")
                appendLine("地图链接: https://www.openstreetmap.org/?mlat=$latStr&mlon=$lonStr#map=16/$latStr/$lonStr")
            } else {
                appendLine("坐标: 暂未获取 GPS 定位")
            }
            payload.altitudeMeters?.takeIf { it.isFinite() }?.let { alt ->
                appendLine("海拔: ${String.format(Locale.US, "%.0f", alt)} m")
            }
            payload.pressureHpa?.takeIf { it.isFinite() && it > 300f }?.let { hpa ->
                appendLine("气压: ${String.format(Locale.US, "%.1f", hpa)} hPa")
            }
            payload.accuracyMeters?.takeIf { it.isFinite() }?.let { acc ->
                appendLine("定位精度: ±${String.format(Locale.US, "%.0f", acc)} m")
            }
            payload.batteryPercent?.takeIf { it in 0..100 }?.let { pct ->
                val runtimePart = payload.estimatedRuntimeText?.takeIf { it.isNotBlank() }?.let { "（预计可续航 $it）" } ?: ""
                appendLine("剩余电量: $pct%$runtimePart")
            }
            if (payload.addressText.isNotBlank()) {
                appendLine("参考位置: ${payload.addressText}")
            }
            if (payload.isRecording && !payload.fileName.isNullOrBlank()) {
                appendLine("当前轨迹: ${payload.fileName}")
            }
            payload.offRouteDistanceMeters?.let { dist ->
                appendLine("距参考路线: ${String.format(Locale.US, "%.0f", dist)} m")
            }
            if (payload.isOffline) {
                appendLine("网络状态: 当前无互联网（通过短信/离线渠道发送）")
            }
        }.trimEnd()
    }

    fun computeTrackBackGuidance(
        currentLat: Double,
        currentLon: Double,
        startLat: Double,
        startLon: Double,
        pointCount: Int,
    ): TrackBackGuidance {
        val dist = ReplayDomain.haversineMeters(currentLat, currentLon, startLat, startLon)
        val bearing = bearingDegrees(currentLat, currentLon, startLat, startLon)
        return TrackBackGuidance(
            distanceToStartMeters = dist,
            bearingToStartDegrees = bearing,
            pointCount = pointCount,
        )
    }

    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lon2 - lon1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        val deg = Math.toDegrees(atan2(y, x))
        return (((deg % 360.0) + 360.0) % 360.0).toFloat()
    }
}
