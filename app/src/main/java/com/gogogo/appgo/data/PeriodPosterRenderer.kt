package com.gogogo.appgo.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import com.gogogo.appgo.domain.stats.PeriodSummary
import com.gogogo.appgo.domain.stats.TrackActivityCategory
import com.gogogo.appgo.model.UnitSystem
import com.gogogo.appgo.ui.common.formatAltitude
import com.gogogo.appgo.ui.common.formatDistance
import com.gogogo.appgo.ui.common.formatDuration
import java.io.File
import java.io.FileOutputStream

/**
 * Renders a 1080×1440 OLED dark-forest outdoor period summary poster PNG (Month/Quarter/Year/All)
 * and launches Android's share sheet via FileProvider (zero cloud uploads or external SDKs).
 */
object PeriodPosterRenderer {

    fun renderPosterPng(
        context: Context,
        summary: PeriodSummary,
        unitSystem: UnitSystem,
        isZh: Boolean,
    ): File {
        val width = 1080
        val height = 1440
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                "#0B110C".toColorInt(),
                "#132016".toColorInt(),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val accentGreen = "#81C784".toColorInt()
        val accentBlue = "#60A5FA".toColorInt()
        val textWhite = "#EAF2EB".toColorInt()
        val textMuted = "#9EB0A1".toColorInt()
        val cardFill = "#172219".toColorInt()
        val borderStroke = "#2E3E31".toColorInt()

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardFill }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderStroke
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentGreen
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.18f
        }
        canvas.drawText("APPGO OUTDOOR", 72f, 108f, brandPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textWhite
            textSize = 62f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(summary.titleLabel.take(20), 72f, 192f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 30f
        }
        val sub = if (isZh) "离线本地统计 · 共 ${summary.trackCount} 条轨迹" else "Offline local stats · ${summary.trackCount} tracks"
        canvas.drawText(sub, 72f, 246f, subPaint)

        // 2×2 KPI Hero Grid
        val kpis = listOf(
            (if (isZh) "累计里程" else "Total Distance") to formatDistance(summary.totalDistanceMeters, unitSystem),
            (if (isZh) "累计爬升" else "Total Climb") to formatAltitude(summary.totalElevationGainMeters, unitSystem),
            (if (isZh) "累计时长" else "Total Time") to if (summary.totalDurationSeconds > 0) formatDuration(summary.totalDurationSeconds) else "--",
            (if (isZh) "记录次数" else "Activities") to "${summary.trackCount}",
        )
        val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 26f
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textWhite
            textSize = 50f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val gap = 22f
        val boxW = (width - 144f - gap) / 2f
        val boxH = 166f
        kpis.forEachIndexed { idx, (label, value) ->
            val col = idx % 2
            val row = idx / 2
            val left = 72f + col * (boxW + gap)
            val top = 286f + row * (boxH + gap)
            val rect = RectF(left, top, left + boxW, top + boxH)
            canvas.drawRoundRect(rect, 24f, 24f, cardPaint)
            canvas.drawRoundRect(rect, 24f, 24f, strokePaint)
            canvas.drawText(label, left + 32f, top + 58f, lblPaint)
            canvas.drawText(value, left + 32f, top + 124f, valPaint)
        }

        // Distance Trend Bar Chart Card
        val trendRect = RectF(72f, 668f, width - 72f, 922f)
        canvas.drawRoundRect(trendRect, 24f, 24f, cardPaint)
        canvas.drawRoundRect(trendRect, 24f, 24f, strokePaint)
        canvas.drawText(if (isZh) "里程趋势" else "Distance Trend", 106f, 720f, lblPaint)

        val buckets = summary.trendBuckets
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val trendLblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = if (buckets.size > 6) 20f else 24f
            textAlign = Paint.Align.CENTER
        }
        val trendValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentGreen
            textSize = if (buckets.size > 6) 18f else 22f
            textAlign = Paint.Align.CENTER
        }
        if (buckets.isNotEmpty()) {
            val maxBucket = buckets.maxOf { it.second }.coerceAtLeast(1.0)
            val chartLeft = 106f
            val chartRight = width - 106f
            val chartBottom = 860f
            val chartMaxH = 102f
            val slotW = (chartRight - chartLeft) / buckets.size.toFloat()
            val barW = (slotW * 0.56f).coerceAtMost(72f)
            buckets.forEachIndexed { idx, (label, meters) ->
                val cx = chartLeft + slotW * (idx + 0.5f)
                val frac = (meters / maxBucket).toFloat().coerceIn(0f, 1f)
                val h = if (meters > 0.0) (chartMaxH * frac).coerceAtLeast(10f) else 6f
                barPaint.color = if (meters > 0.0) accentGreen else "#253428".toColorInt()
                canvas.drawRoundRect(
                    RectF(cx - barW / 2f, chartBottom - h, cx + barW / 2f, chartBottom),
                    10f,
                    10f,
                    barPaint,
                )
                if (meters > 0.0 && buckets.size <= 6) {
                    val shortDist = formatDistance(meters, unitSystem)
                    canvas.drawText(shortDist, cx, chartBottom - h - 10f, trendValPaint)
                }
                canvas.drawText(label, cx, chartBottom + 34f, trendLblPaint)
            }
        } else {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textMuted
                textSize = 26f
            }
            canvas.drawText(if (isZh) "暂无里程数据" else "No distance data yet", 106f, 818f, emptyPaint)
        }

        // Category breakdown bar card
        val catRect = RectF(72f, 952f, width - 72f, 1172f)
        canvas.drawRoundRect(catRect, 24f, 24f, cardPaint)
        canvas.drawRoundRect(catRect, 24f, 24f, strokePaint)
        canvas.drawText(if (isZh) "活动类型分布" else "Activity Breakdown", 106f, 1000f, lblPaint)

        val entries = summary.categoryCounts.entries.sortedByDescending { it.value }.take(4)
        val maxCount = entries.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1
        val barColors = listOf(accentGreen, accentBlue, "#F59E0B".toColorInt(), "#F87171".toColorInt())
        val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textWhite
            textSize = 26f
        }
        entries.forEachIndexed { idx, (cat, count) ->
            val y = 1046f + idx * 36f
            val name = when (cat) {
                TrackActivityCategory.HIKE -> if (isZh) "徒步" else "Hike"
                TrackActivityCategory.BIKE -> if (isZh) "骑行" else "Bike"
                TrackActivityCategory.RUN -> if (isZh) "跑步" else "Run"
                TrackActivityCategory.DRIVE -> if (isZh) "驾车" else "Drive"
                TrackActivityCategory.OTHER -> if (isZh) "其他" else "Other"
            }
            canvas.drawText(name, 106f, y, rowPaint)
            val barLeft = 236f
            val maxBarW = width - 406f
            val frac = count.toFloat() / maxCount.toFloat()
            barPaint.color = "#253428".toColorInt()
            canvas.drawRoundRect(RectF(barLeft, y - 20f, barLeft + maxBarW, y + 3f), 11f, 11f, barPaint)
            barPaint.color = barColors[idx % barColors.size]
            canvas.drawRoundRect(RectF(barLeft, y - 20f, barLeft + (maxBarW * frac).coerceAtLeast(20f), y + 3f), 11f, 11f, barPaint)
            canvas.drawText("$count", barLeft + maxBarW + 24f, y, rowPaint)
        }

        // Highlights card
        val hiRect = RectF(72f, 1202f, width - 72f, 1336f)
        canvas.drawRoundRect(hiRect, 24f, 24f, cardPaint)
        canvas.drawRoundRect(hiRect, 24f, 24f, strokePaint)
        val hiLabel = if (isZh) "单次最长：" else "Longest: "
        val hiVal = summary.longestTrackName?.let {
            "$it (${formatDistance(summary.longestTrackMeters, unitSystem)})"
        } ?: "--"
        val climbLabel = if (isZh) "单次最多爬升：" else "Biggest Climb: "
        val climbVal = summary.highestClimbName?.let {
            "$it (+${formatAltitude(summary.highestClimbMeters, unitSystem)})"
        } ?: "--"
        canvas.drawText((hiLabel + hiVal).take(32), 106f, 1256f, rowPaint)
        canvas.drawText((climbLabel + climbVal).take(32), 106f, 1304f, rowPaint)

        // Footer
        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 24f
        }
        canvas.drawText("Generated offline by AppGo (Apache-2.0)", 72f, 1384f, footPaint)

        val outDir = File(context.filesDir, "gps_exports").apply { mkdirs() }
        val outFile = File(outDir, "AppGo_summary_${summary.period.name.lowercase()}_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        bitmap.recycle()
        return outFile
    }

    fun sharePoster(context: Context, file: File, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }
}
