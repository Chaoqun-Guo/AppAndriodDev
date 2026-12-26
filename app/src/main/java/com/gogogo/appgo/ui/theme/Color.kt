package com.gogogo.appgo.ui.theme

import androidx.compose.ui.graphics.Color

// Outdoor high-contrast forest-green / neutral slate / amber palette (no lavender cast)
val ForestPrimaryLight = Color(0xFF1B5E20)
val ForestOnPrimaryLight = Color(0xFFFFFFFF)
val ForestContainerLight = Color(0xFFD7EBD8)
val ForestOnContainerLight = Color(0xFF0A2E0D)

val TrailSecondaryLight = Color(0xFF3E4E48)
val TrailOnSecondaryLight = Color(0xFFFFFFFF)
val TrailContainerLight = Color(0xFFDDE5DF)
val TrailOnContainerLight = Color(0xFF16221C)

val AmberTertiaryLight = Color(0xFFD84315)
val OutdoorBackgroundLight = Color(0xFFF3F6F3)
val OutdoorSurfaceLight = Color(0xFFF3F6F3)
val OutdoorSurfaceLowestLight = Color(0xFFFFFFFF)
val OutdoorSurfaceLowLight = Color(0xFFEDF2ED)
val OutdoorSurfaceContainerLight = Color(0xFFE6ECE7)
val OutdoorSurfaceHighLight = Color(0xFFDFE6E0)
val OutdoorSurfaceHighestLight = Color(0xFFD8E0D9)
val OutdoorOnSurfaceLight = Color(0xFF161D17)
val OutdoorOnSurfaceVariantLight = Color(0xFF4A574D)
val OutdoorOutlineLight = Color(0xFF728075)
val OutdoorOutlineVariantLight = Color(0xFFC5D0C7)

// True dark OLED-friendly outdoor palette (power saving + anti-glare)
val ForestPrimaryDark = Color(0xFF81C784)
val ForestOnPrimaryDark = Color(0xFF0A2E0D)
val ForestContainerDark = Color(0xFF1E4621)
val ForestOnContainerDark = Color(0xFFC8E6C9)

val TrailSecondaryDark = Color(0xFFAEBCB3)
val TrailOnSecondaryDark = Color(0xFF19241E)
val TrailContainerDark = Color(0xFF28342D)
val TrailOnContainerDark = Color(0xFFD7E4DC)

val AmberTertiaryDark = Color(0xFFFFB74D)
val OutdoorBackgroundDark = Color(0xFF0A0E0B)
val OutdoorSurfaceDark = Color(0xFF0E130F)
// Slightly elevated above dark background so cards remain crisply legible on OLED displays
val OutdoorSurfaceLowestDark = Color(0xFF151C16)
val OutdoorSurfaceLowDark = Color(0xFF19211A)
val OutdoorSurfaceContainerDark = Color(0xFF1A221C)
val OutdoorSurfaceHighDark = Color(0xFF222B24)
val OutdoorSurfaceHighestDark = Color(0xFF2A352C)
val OutdoorOnSurfaceDark = Color(0xFFE6EFE7)
val OutdoorOnSurfaceVariantDark = Color(0xFFA8B7AA)
val OutdoorOutlineDark = Color(0xFF6A786C)
val OutdoorOutlineVariantDark = Color(0xFF334036)

/** Adaptive outdoor semantic colors tuned for high contrast in both Light and OLED Dark modes. */
data class AppSemanticColors(
    val safe: Color,
    val safeBg: Color,
    val cool: Color,
    val coolBg: Color,
    val warn: Color,
    val warnBg: Color,
    val danger: Color,
    val dangerBg: Color,
    val neutral: Color,
    val neutralBg: Color,
    val contourMinor: Color,
    val contourMajor: Color,
    val routeRef: Color,
    val trackPrimary: Color,
    val compassNorth: Color,
    val compassNorthShadow: Color,
    val compassLock: Color,
    val highlightAccent: Color,
    val highlightBorder: Color,
    val overlayScrim: Color,
    val sosSurface: Color,
)

val LightSemanticColors = AppSemanticColors(
    safe = Color(0xFF2E7D32),
    safeBg = Color(0x1A2E7D32),
    cool = Color(0xFF0277BD),
    coolBg = Color(0x180277BD),
    warn = Color(0xFFD84315),
    warnBg = Color(0x1AEF6C00),
    danger = Color(0xFFC62828),
    dangerBg = Color(0x1CC62828),
    neutral = Color(0xFF455A64),
    neutralBg = Color(0x14607D8B),
    contourMinor = Color(0xFF8D5524),
    contourMajor = Color(0xFF7A4419),
    routeRef = Color(0xFFEF6C00),
    trackPrimary = Color(0xFF1565C0),
    compassNorth = Color(0xFFD32F2F),
    compassNorthShadow = Color(0xFF9E1B1B),
    compassLock = Color(0xFFE69B3A),
    highlightAccent = Color(0xFFFFB300),
    highlightBorder = Color(0xFF161D17),
    overlayScrim = Color(0x18000000),
    sosSurface = Color(0xFFC62828),
)

val DarkSemanticColors = AppSemanticColors(
    safe = Color(0xFF81C784),
    safeBg = Color(0x2866BB6A),
    cool = Color(0xFF4FC3F7),
    coolBg = Color(0x264FC3F7),
    warn = Color(0xFFFFB74D),
    warnBg = Color(0x26FFB74D),
    danger = Color(0xFFEF9A9A),
    dangerBg = Color(0x2AEF5350),
    neutral = Color(0xFFB0BEC5),
    neutralBg = Color(0x2490A4AE),
    contourMinor = Color(0xFFA66B36),
    contourMajor = Color(0xFF7A4419),
    routeRef = Color(0xFFFF9800),
    trackPrimary = Color(0xFF64B5F6),
    compassNorth = Color(0xFFEF5350),
    compassNorthShadow = Color(0xFFC62828),
    compassLock = Color(0xFFFFB74D),
    highlightAccent = Color(0xFFFFD54F),
    highlightBorder = Color(0xFF161D17),
    overlayScrim = Color(0x33000000),
    sosSurface = Color(0xFFB71C1C),
)
