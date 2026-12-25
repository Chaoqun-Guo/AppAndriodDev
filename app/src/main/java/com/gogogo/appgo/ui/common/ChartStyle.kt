package com.gogogo.appgo.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Unified Design-Token palette for all inline trend charts (pressure, temperature, elevation, HR).
 * Design intent: subtle recessed instrument well inside `surfaceContainerLowest` cards instead of
 * heavy solid gray slabs, preserving crisp contrast in both Light and OLED Dark modes as well as
 * Android 12+ Dynamic Color themes.
 */
@Immutable
data class AppChartColors(
    val surface: Color,
    val border: Color,
    val grid: Color,
    val axisText: Color,
    val badgeBg: Color,
    val dotHaloBg: Color,
)

val ChartCornerShape = RoundedCornerShape(12.dp)

@Composable
fun rememberAppChartColors(): AppChartColors {
    val cs = MaterialTheme.colorScheme
    val isDark = cs.background.luminance() < 0.5f
    val wellSurface = if (isDark) {
        // Deeper OLED recess inside dark tonal cards
        lerp(cs.surfaceContainerLowest, cs.background, 0.58f)
    } else {
        // Airy crisp tint inside light cards (never heavy gray)
        lerp(cs.surfaceContainerLowest, cs.surfaceContainerLow, 0.52f)
    }
    return AppChartColors(
        surface = wellSurface,
        border = cs.outlineVariant.copy(alpha = if (isDark) 0.45f else 0.65f),
        grid = cs.outlineVariant.copy(alpha = if (isDark) 0.36f else 0.52f),
        axisText = cs.onSurfaceVariant,
        badgeBg = if (isDark) cs.surfaceContainerHigh.copy(alpha = 0.88f) else cs.surfaceContainerLowest.copy(alpha = 0.90f),
        dotHaloBg = wellSurface,
    )
}

@Composable
fun chartFrameBorder(colors: AppChartColors): BorderStroke =
    BorderStroke(0.75.dp, colors.border)

/** Draws evenly-spaced dashed horizontal grid lines plus optional vertical quarter guides. */
fun DrawScope.drawChartGrid(
    gridColor: Color,
    topPad: Float,
    usableHeight: Float,
    leftPad: Float = 0f,
    usableWidth: Float = size.width - leftPad,
    horizontalFractions: List<Float> = listOf(0f, 0.5f, 1f),
    verticalFractions: List<Float> = listOf(0.25f, 0.5f, 0.75f),
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
    horizontalFractions.forEachIndexed { idx, frac ->
        val y = topPad + usableHeight * frac
        val isBottom = idx == horizontalFractions.lastIndex && frac == 1f
        drawLine(
            color = if (isBottom) gridColor.copy(alpha = (gridColor.alpha * 1.25f).coerceAtMost(1f)) else gridColor,
            start = Offset(leftPad, y),
            end = Offset(leftPad + usableWidth, y),
            strokeWidth = if (isBottom) 1.2f else 1f,
            pathEffect = if (isBottom) null else dash,
        )
    }
    val vDash = PathEffect.dashPathEffect(floatArrayOf(4f, 8f), 0f)
    val vColor = gridColor.copy(alpha = gridColor.alpha * 0.55f)
    verticalFractions.forEach { frac ->
        val x = leftPad + usableWidth * frac
        drawLine(
            color = vColor,
            start = Offset(x, topPad),
            end = Offset(x, topPad + usableHeight),
            strokeWidth = 1f,
            pathEffect = vDash,
        )
    }
}

/**
 * Draws a compact pill annotation clamped cleanly inside the canvas bounds so peak/valley/current
 * labels never clip off screen edges or disappear over curves.
 */
fun DrawScope.drawChartAnnotationBadge(
    textMeasurer: TextMeasurer,
    text: String,
    anchor: Offset,
    textColor: Color,
    backgroundColor: Color,
    borderColor: Color = textColor.copy(alpha = 0.28f),
    placeAbove: Boolean = true,
    verticalGapPx: Float = 8f,
) {
    val style = TextStyle(
        color = textColor,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 11.sp,
    )
    val layout = textMeasurer.measure(text, style = style, maxLines = 1)
    val padH = 5.dp.toPx()
    val padV = 2.dp.toPx()
    val pillW = layout.size.width + padH * 2f
    val pillH = layout.size.height + padV * 2f

    val preferredY = if (placeAbove) {
        anchor.y - verticalGapPx - pillH
    } else {
        anchor.y + verticalGapPx
    }
    val fallbackY = if (placeAbove) {
        anchor.y + verticalGapPx
    } else {
        anchor.y - verticalGapPx - pillH
    }
    val finalY = when {
        preferredY >= 2f && preferredY + pillH <= size.height - 2f -> preferredY
        fallbackY >= 2f && fallbackY + pillH <= size.height - 2f -> fallbackY
        else -> preferredY.coerceIn(2f, (size.height - pillH - 2f).coerceAtLeast(2f))
    }
    val finalX = (anchor.x - pillW / 2f).coerceIn(2f, (size.width - pillW - 2f).coerceAtLeast(2f))

    drawRoundRect(
        color = backgroundColor,
        topLeft = Offset(finalX, finalY),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
    )
    drawRoundRect(
        color = borderColor,
        topLeft = Offset(finalX, finalY),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.75.dp.toPx()),
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(finalX + padH, finalY + padV),
    )
}
