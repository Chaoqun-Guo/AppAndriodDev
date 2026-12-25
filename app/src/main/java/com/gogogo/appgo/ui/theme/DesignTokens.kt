package com.gogogo.appgo.ui.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Unified 4dp/8dp grid spacing tokens.
 * Design intent: eliminate magic dp literals and enforce balanced outdoor visual rhythm.
 */
object AppSpacing {
    val None = 0.dp
    val XXS = 2.dp
    val XS = 4.dp
    val SM = 8.dp
    val MD = 12.dp
    val LG = 16.dp
    val XL = 24.dp
    val XXL = 32.dp
    val ScreenHorizontal = 16.dp
    val ScreenVertical = 12.dp
    val CardPadding = 12.dp
    val SectionGap = 12.dp
}

/**
 * Unified corner radius & Material 3 Shape scale.
 * Design intent: crisp concentric nesting (outer card 16dp, inner panel 12dp, control 10dp, chip 8dp).
 */
object AppRadii {
    val XS = 4.dp
    val SM = 8.dp
    val Control = 10.dp
    val MD = 12.dp
    val LG = 16.dp
    val XL = 20.dp
    val Pill = 999.dp
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(AppRadii.XS),
    small = RoundedCornerShape(AppRadii.SM),
    medium = RoundedCornerShape(AppRadii.MD),
    large = RoundedCornerShape(AppRadii.LG),
    extraLarge = RoundedCornerShape(AppRadii.XL),
)

/**
 * Unified interaction sizing & elevation tokens (preferring tonal elevation over heavy drop shadows).
 */
object AppDimensions {
    /** Material 3 / WCAG minimum recommended interactive touch target. */
    val MinTouchTarget = 48.dp
    /** Balanced compact button visual height (`labelLarge` 14sp reads cleanly without empty bloat). */
    val CompactButtonHeight = 40.dp
    val IconBadgeSize = 32.dp
    val IconSizeSmall = 16.dp
    val IconSizeMedium = 20.dp
    val MapControlVisualSize = 36.dp
    /** Tonal elevation steps replacing dark shadow halos across Light & OLED Dark themes. */
    val TonalCard = 1.dp
    val TonalFloating = 3.dp
    val TonalDialog = 6.dp
}

/**
 * Material Motion durations and emphasized easing curves.
 * Design intent: responsive, brisk outdoor feedback without sluggish animations.
 */
object AppMotion {
    const val DurationFastMs = 150
    const val DurationMediumMs = 240
    const val DurationSlowMs = 320

    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    val StandardEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    /**
     * Material 3 Fade-Through transition for bottom-navigation tabs.
     * Design intent: outgoing screen finishes fading out (70ms) BEFORE incoming screen
     * begins fading in (delay 70ms, duration 150ms) — eliminating overlapping alpha ghosting
     * and MapLibre SurfaceView/TextureView bleed on OLED Dark displays.
     */
    fun tabTransition(@Suppress("UNUSED_PARAMETER") forward: Boolean): ContentTransform =
        fadeIn(
            animationSpec = tween(
                durationMillis = DurationFastMs,
                delayMillis = 70,
                easing = EmphasizedDecelerate,
            ),
        ) togetherWith fadeOut(
            animationSpec = tween(
                durationMillis = 70,
                easing = EmphasizedAccelerate,
            ),
        )
}
