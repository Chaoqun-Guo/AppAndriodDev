package com.gogogo.appgo.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.gogogo.appgo.ui.common.formatDateTime
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.common.formatDuration
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Renders a high-contrast 1080×1440 offline outdoor track summary share poster PNG
 * using pure native Android Canvas/Bitmap (zero cloud uploads or third-party SDKs).
 */
object TrackPosterRenderer {

    fun renderPosterPng(
        context: Context,
        detail: GpxTrackDetail,
        locationLabel: String = "",
    ): File {
        val width = 1080
        val height = 1440
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // OLED dark forest gradient backdrop
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                Color.parseColor("#0B110C"),
                Color.parseColor("#132016"),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Accent brand pill
        val accentGreen = Color.parseColor("#81C784")
        val textWhite = Color.parseColor("#EAF2EB")
        val textMuted = Color.parseColor("#9EB0A1")
        val cardFill = Color.parseColor("#172219")
        val borderStroke = Color.parseColor("#2E3E31")

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentGreen
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.18f
        }
        canvas.drawText("APPGO OUTDOOR", 72f, 98f, brandPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textWhite
            textSize = 62f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val safeTitle = detail.trackName.take(18)
        canvas.drawText(safeTitle, 72f, 180f, titlePaint)

        val subParts = buildList {
            detail.startTimeMillis?.let { add(formatDateTime(it)) }
            if (locationLabel.isNotBlank()) add(locationLabel.take(22))
            add("WGS-84")
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 30f
        }
        canvas.drawText(subParts.joinToString(" · "), 72f, 232f, subPaint)

        // Track silhouette card
        val mapRect = RectF(72f, 282f, width - 72f, 820f)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardFill }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderStroke
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(mapRect, 32f, 32f, cardPaint)
        canvas.drawRoundRect(mapRect, 32f, 32f, strokePaint)

        // Subtle graticule lines inside map card
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1FFFFFFF")
            strokeWidth = 1.5f
        }
        for (i in 1..4) {
            val gx = mapRect.left + mapRect.width() * i / 5f
            val gy = mapRect.top + mapRect.height() * i / 5f
            canvas.drawLine(gx, mapRect.top, gx, mapRect.bottom, gridPaint)
            canvas.drawLine(mapRect.left, gy, mapRect.right, gy, gridPaint)
        }

        // Draw track silhouette
        val pts = detail.points
        if (pts.size >= 2) {
            val pad = 64f
            val minLat = pts.minOf { it.latitude }
            val maxLat = pts.maxOf { it.latitude }
            val minLon = pts.minOf { it.longitude }
            val maxLon = pts.maxOf { it.longitude }
            val midLatRad = Math.toRadians((minLat + maxLat) / 2.0)
            val cosLat = cos(midLatRad).coerceAtLeast(0.2)
            val lonSpan = ((maxLon - minLon) * cosLat).coerceAtLeast(1e-5)
            val latSpan = (maxLat - minLat).coerceAtLeast(1e-5)
            val availW = mapRect.width() - pad * 2f
            val availH = mapRect.height() - pad * 2f
            val scale = minOf(availW / lonSpan.toFloat(), availH / latSpan.toFloat())
            val drawW = lonSpan.toFloat() * scale
            val drawH = latSpan.toFloat() * scale
            val offX = mapRect.left + (mapRect.width() - drawW) / 2f
            val offY = mapRect.top + (mapRect.height() - drawH) / 2f

            fun px(lon: Double) = offX + ((lon - minLon) * cosLat).toFloat() * scale
            fun py(lat: Double) = offY + drawH - (lat - minLat).toFloat() * scale

            val trackPath = Path()
            pts.forEachIndexed { idx, p ->
                val x = px(p.longitude)
                val y = py(p.latitude)
                if (idx == 0 || idx in detail.segmentBreakIndices) trackPath.moveTo(x, y) else trackPath.lineTo(x, y)
            }
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#4481C784")
                style = Paint.Style.STROKE
                strokeWidth = 22f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentGreen
                style = Paint.Style.STROKE
                strokeWidth = 8f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawPath(trackPath, glowPaint)
            canvas.drawPath(trackPath, linePaint)

            val startPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#66BB6A") }
            val endPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EF5350") }
            canvas.drawCircle(px(pts.first().longitude), py(pts.first().latitude), 14f, startPaint)
            canvas.drawCircle(px(pts.last().longitude), py(pts.last().latitude), 14f, endPaint)
        }

        // 2×2 core stats grid
        val etaText = GpxAnalytics.estimateNaismithSeconds(
            detail.totalDistanceMeters,
            detail.elevationGainMeters,
        )?.let { GpxAnalytics.formatCompactDuration(it) } ?: "--"

        val stats = listOf(
            "总距离" to formatDistance(detail.totalDistanceMeters),
            "总时长" to formatDuration(detail.durationSeconds),
            "累计爬升" to "${detail.elevationGainMeters.roundToInt()} m",
            "预估徒步" to etaText,
        )
        val cellGap = 24f
        val cellW = (width - 144f - cellGap) / 2f
        val cellH = 128f
        val statStartY = 856f
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textMuted; textSize = 26f }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textWhite
            textSize = 46f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        stats.forEachIndexed { i, (label, value) ->
            val col = i % 2
            val row = i / 2
            val left = 72f + col * (cellW + cellGap)
            val top = statStartY + row * (cellH + cellGap)
            val r = RectF(left, top, left + cellW, top + cellH)
            canvas.drawRoundRect(r, 24f, 24f, cardPaint)
            canvas.drawRoundRect(r, 24f, 24f, strokePaint)
            canvas.drawText(label, left + 28f, top + 48f, labelPaint)
            canvas.drawText(value, left + 28f, top + 102f, valuePaint)
        }

        // Elevation sparkline card
        val eleRect = RectF(72f, 1168f, width - 72f, 1344f)
        canvas.drawRoundRect(eleRect, 24f, 24f, cardPaint)
        canvas.drawRoundRect(eleRect, 24f, 24f, strokePaint)
        val eles = detail.points.mapNotNull { it.altitudeMeters?.takeIf { e -> e.isFinite() } }
        val eleRangeLabel = if (eles.size >= 2) {
            "海拔剖面 · ${eles.min().roundToInt()}m ~ ${eles.max().roundToInt()}m"
        } else {
            "海拔剖面 · 暂无高程数据"
        }
        canvas.drawText(eleRangeLabel, eleRect.left + 28f, eleRect.top + 42f, labelPaint)
        if (eles.size >= 2) {
            val minE = eles.min()
            val maxE = eles.max()
            val rangeE = (maxE - minE).coerceAtLeast(1.0)
            val chartLeft = eleRect.left + 28f
            val chartRight = eleRect.right - 28f
            val chartTop = eleRect.top + 58f
            val chartBottom = eleRect.bottom - 24f
            val line = Path()
            val fill = Path()
            eles.forEachIndexed { idx, e ->
                val x = chartLeft + (chartRight - chartLeft) * idx / (eles.size - 1).toFloat()
                val y = chartBottom - ((e - minE) / rangeE).toFloat() * (chartBottom - chartTop)
                if (idx == 0) {
                    line.moveTo(x, y)
                    fill.moveTo(x, chartBottom)
                    fill.lineTo(x, y)
                } else {
                    line.lineTo(x, y)
                    fill.lineTo(x, y)
                }
            }
            fill.lineTo(chartRight, chartBottom)
            fill.close()
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, chartTop, 0f, chartBottom,
                    Color.parseColor("#5581C784"),
                    Color.parseColor("#0081C784"),
                    Shader.TileMode.CLAMP,
                )
            }
            val eleStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentGreen
                style = Paint.Style.STROKE
                strokeWidth = 4f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawPath(fill, fillPaint)
            canvas.drawPath(line, eleStroke)
        }

        // Footer watermark
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7E9181")
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "Generated offline by AppGo · ${detail.points.size} track pts · ${detail.waypoints.size} waypoints",
            width / 2f,
            1404f,
            footerPaint,
        )

        val exportsDir = File(context.filesDir, "gps_exports").apply { mkdirs() }
        val safeFileBase = detail.fileName.removeSuffix(".gpx").replace(Regex("[^a-zA-Z0-9_\\-\\u4e00-\\u9fa5]"), "_")
        val outFile = File(exportsDir, "poster_${safeFileBase}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        bitmap.recycle()
        return outFile
    }
}
