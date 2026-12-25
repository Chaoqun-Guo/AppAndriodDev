package com.gogogo.appgo.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.gogogo.appgo.model.AppThemeMode

val LocalAppSemanticColors = staticCompositionLocalOf { LightSemanticColors }

@Composable
fun appSemanticColors(): AppSemanticColors = LocalAppSemanticColors.current

private val OutdoorDarkColorScheme = darkColorScheme(
    primary = ForestPrimaryDark,
    onPrimary = ForestOnPrimaryDark,
    primaryContainer = ForestContainerDark,
    onPrimaryContainer = ForestOnContainerDark,
    secondary = TrailSecondaryDark,
    onSecondary = TrailOnSecondaryDark,
    secondaryContainer = TrailContainerDark,
    onSecondaryContainer = TrailOnContainerDark,
    tertiary = AmberTertiaryDark,
    background = OutdoorBackgroundDark,
    surface = OutdoorSurfaceDark,
    surfaceVariant = OutdoorSurfaceHighDark,
    surfaceContainerLowest = OutdoorSurfaceLowestDark,
    surfaceContainerLow = OutdoorSurfaceLowDark,
    surfaceContainer = OutdoorSurfaceContainerDark,
    surfaceContainerHigh = OutdoorSurfaceHighDark,
    surfaceContainerHighest = OutdoorSurfaceHighestDark,
    onBackground = OutdoorOnSurfaceDark,
    onSurface = OutdoorOnSurfaceDark,
    onSurfaceVariant = OutdoorOnSurfaceVariantDark,
    outline = OutdoorOutlineDark,
    outlineVariant = OutdoorOutlineVariantDark,
)

private val OutdoorLightColorScheme = lightColorScheme(
    primary = ForestPrimaryLight,
    onPrimary = ForestOnPrimaryLight,
    primaryContainer = ForestContainerLight,
    onPrimaryContainer = ForestOnContainerLight,
    secondary = TrailSecondaryLight,
    onSecondary = TrailOnSecondaryLight,
    secondaryContainer = TrailContainerLight,
    onSecondaryContainer = TrailOnContainerLight,
    tertiary = AmberTertiaryLight,
    background = OutdoorBackgroundLight,
    surface = OutdoorSurfaceLight,
    surfaceVariant = OutdoorSurfaceHighLight,
    surfaceContainerLowest = OutdoorSurfaceLowestLight,
    surfaceContainerLow = OutdoorSurfaceLowLight,
    surfaceContainer = OutdoorSurfaceContainerLight,
    surfaceContainerHigh = OutdoorSurfaceHighLight,
    surfaceContainerHighest = OutdoorSurfaceHighestLight,
    onBackground = OutdoorOnSurfaceLight,
    onSurface = OutdoorOnSurfaceLight,
    onSurfaceVariant = OutdoorOnSurfaceVariantLight,
    outline = OutdoorOutlineLight,
    outlineVariant = OutdoorOutlineVariantLight,
)

@Composable
fun AppGoTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) {
                val dyn = dynamicDarkColorScheme(context)
                // Preserve crisp card tonal separation on OLED dark (dynamicDarkColorScheme sets lowest == background == #000)
                dyn.copy(
                    surfaceContainerLowest = dyn.surfaceContainerLow,
                    surfaceContainer = dyn.surfaceContainerHigh,
                )
            } else {
                dynamicLightColorScheme(context)
            }
        }
        darkTheme -> OutdoorDarkColorScheme
        else -> OutdoorLightColorScheme
    }

    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
            window.isNavigationBarContrastEnforced = false
        }
    }

    CompositionLocalProvider(LocalAppSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content,
        )
    }
}
