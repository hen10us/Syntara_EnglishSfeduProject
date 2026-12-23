package ru.sfedu.syntara.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Brand & Botanical Teal Palette (High contrast, avoids generic purple defaults)
val TealPrimaryLight = Color(0xFF0D7377)
val TealOnPrimaryLight = Color(0xFFFFFFFF)
val TealPrimaryContainerLight = Color(0xFFCFF3F2)
val TealOnPrimaryContainerLight = Color(0xFF002022)

val TerracottaSecondaryLight = Color(0xFFD95D39)
val TerracottaOnSecondaryLight = Color(0xFFFFFFFF)
val TerracottaSecondaryContainerLight = Color(0xFFFFDBD0)
val TerracottaOnSecondaryContainerLight = Color(0xFF3A0B00)

val AmberTertiaryLight = Color(0xFFB57B00)
val AmberOnTertiaryLight = Color(0xFFFFFFFF)
val AmberTertiaryContainerLight = Color(0xFFFFE5A8)
val AmberOnTertiaryContainerLight = Color(0xFF2B1A00)

val BackgroundLight = Color(0xFFF5F8F7)
val SurfaceLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFE5EEEC)
val SurfaceContainerHighLight = Color(0xFFECF3F1)
val OnSurfaceLight = Color(0xFF0F1D1E)
val OnSurfaceVariantLight = Color(0xFF425456)
val OutlineLight = Color(0xFF6F8183)
val OutlineVariantLight = Color(0xFFCBD8D6)

val ErrorLight = Color(0xFFB91C1C)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFEE2E2)
val OnErrorContainerLight = Color(0xFF450A0A)

// OLED-Friendly Dark Palette
val TealPrimaryDark = Color(0xFF53D6CE)
val TealOnPrimaryDark = Color(0xFF003738)
val TealPrimaryContainerDark = Color(0xFF004F52)
val TealOnPrimaryContainerDark = Color(0xFFCFF3F2)

val TerracottaSecondaryDark = Color(0xFFFFA588)
val TerracottaOnSecondaryDark = Color(0xFF5A1A06)
val TerracottaSecondaryContainerDark = Color(0xFF7C2B12)
val TerracottaOnSecondaryContainerDark = Color(0xFFFFDBD0)

val AmberTertiaryDark = Color(0xFFF5C451)
val AmberOnTertiaryDark = Color(0xFF422C00)
val AmberTertiaryContainerDark = Color(0xFF5F4100)
val AmberOnTertiaryContainerDark = Color(0xFFFFE5A8)

val BackgroundDark = Color(0xFF0C1213)
val SurfaceDark = Color(0xFF131D1F)
val SurfaceVariantDark = Color(0xFF1D2B2E)
val SurfaceContainerHighDark = Color(0xFF192528)
val OnSurfaceDark = Color(0xFFE4ECEC)
val OnSurfaceVariantDark = Color(0xFFA6B8BA)
val OutlineDark = Color(0xFF738789)
val OutlineVariantDark = Color(0xFF2B3C3F)

val ErrorDark = Color(0xFFF87171)
val OnErrorDark = Color(0xFF5F0B0B)
val ErrorContainerDark = Color(0xFF7F1D1D)
val OnErrorContainerDark = Color(0xFFFEE2E2)

/**
 * Extended semantic color tokens beyond the standard Material 3 color scheme.
 */
@Immutable
data class LexiExtendedColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val streakFlame: Color,
    val heroStart: Color,
    val heroEnd: Color
)

/** Extended semantic colors for the light theme. */
val LightLexiExtendedColors = LexiExtendedColors(
    success = Color(0xFF15803D),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFDCFCE7),
    onSuccessContainer = Color(0xFF052E16),
    warning = Color(0xFFB45309),
    warningContainer = Color(0xFFFEF3C7),
    onWarningContainer = Color(0xFF451A03),
    info = Color(0xFF0369A1),
    infoContainer = Color(0xFFE0F2FE),
    onInfoContainer = Color(0xFF082F49),
    streakFlame = Color(0xFFE85D2A),
    heroStart = Color(0xFF0D7377),
    heroEnd = Color(0xFF145369)
)

/** Extended semantic colors for the OLED-friendly dark theme. */
val DarkLexiExtendedColors = LexiExtendedColors(
    success = Color(0xFF4ADE80),
    onSuccess = Color(0xFF052E16),
    successContainer = Color(0xFF14532D),
    onSuccessContainer = Color(0xFFDCFCE7),
    warning = Color(0xFFFBBF24),
    warningContainer = Color(0xFF78350F),
    onWarningContainer = Color(0xFFFEF3C7),
    info = Color(0xFF38BDF8),
    infoContainer = Color(0xFF0C4A6E),
    onInfoContainer = Color(0xFFE0F2FE),
    streakFlame = Color(0xFFFF8A5B),
    heroStart = Color(0xFF0E5A5E),
    heroEnd = Color(0xFF123B4D)
)

/** CompositionLocal providing the active [LexiExtendedColors] palette. */
val LocalLexiColors = staticCompositionLocalOf { LightLexiExtendedColors }
