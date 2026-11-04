package com.geofelixprimesolution.eqking.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.geofelixprimesolution.eqking.R

// ─── Josefin Sans — bundled local fonts (offline-first, no GMS dependency) ───
val JosefinSans = FontFamily(
    Font(R.font.josefin_sans_light,    FontWeight.Light),
    Font(R.font.josefin_sans_regular,  FontWeight.Normal),
    Font(R.font.josefin_sans_medium,   FontWeight.Medium),
    Font(R.font.josefin_sans_semibold, FontWeight.SemiBold),
    Font(R.font.josefin_sans_bold,     FontWeight.Bold)
)

/**
 * Provides the active screen-adaptive font scale multiplier across the Compose tree.
 * Used by [rememberDynamicTypography] and [dynamicSp] so all text scales smoothly across
 * compact phones (320dp–360dp), standard phones (390dp–430dp), foldables (600dp+), and tablets (840dp+).
 */
val LocalDynamicFontScale = staticCompositionLocalOf { 1f }

/**
 * Converts a base number into a screen-size-adaptive [TextUnit] in `sp`.
 */
@Composable
fun Number.dynamicSp(): TextUnit = (this.toFloat() * LocalDynamicFontScale.current).sp

/**
 * Computes a continuous responsive typography multiplier from the active window dimensions
 * and harmonizes with the OS accessibility `fontScale` so single-line pills and EQ controls
 * never clip on compact screens while scaling up cleanly on large phones, foldables, and tablets.
 */
fun computeDynamicFontScale(
    screenWidthDp: Int,
    screenHeightDp: Int,
    smallestScreenWidthDp: Int,
    systemFontScale: Float
): Float {
    val shortEdge = if (smallestScreenWidthDp > 0) {
        minOf(smallestScreenWidthDp, minOf(screenWidthDp, screenHeightDp))
    } else {
        minOf(screenWidthDp, screenHeightDp)
    }.coerceAtLeast(280)
    val longEdge = maxOf(screenWidthDp, screenHeightDp).coerceAtLeast(480)

    // 1. Width-based responsive scale factor (392dp reference phone baseline = 1.0f)
    val widthScale = when {
        shortEdge < 340 -> 0.84f + ((shortEdge - 280).coerceAtLeast(0) / 60f) * 0.06f   // 0.84x .. 0.90x
        shortEdge < 392 -> 0.90f + ((shortEdge - 340) / 52f) * 0.10f                    // 0.90x .. 1.00x
        shortEdge < 440 -> 1.00f + ((shortEdge - 392) / 48f) * 0.06f                    // 1.00x .. 1.06x
        shortEdge < 600 -> 1.06f + ((shortEdge - 440) / 160f) * 0.09f                   // 1.06x .. 1.15x
        shortEdge < 840 -> 1.15f + ((shortEdge - 600) / 240f) * 0.10f                   // 1.15x .. 1.25x (Foldables / Medium Tablets)
        else            -> (1.25f + ((shortEdge - 840) / 400f) * 0.10f).coerceAtMost(1.35f) // 1.25x .. 1.35x (Large Tablets / Desktop)
    }

    // 2. Height guard for compact split-screen or short windows so vertical stacks never overflow
    val heightFactor = when {
        longEdge < 600 -> 0.90f
        longEdge < 700 -> 0.95f
        else           -> 1.00f
    }

    // 3. Damped accessibility font-scale harmonization so extreme OS fontScale (>1.3x) doesn't break layouts
    val safeSysScale = systemFontScale.coerceIn(0.85f, 1.60f)
    val dampedSysAdjustment = if (safeSysScale > 1.15f) {
        (1.15f + (safeSysScale - 1.15f) * 0.35f) / safeSysScale
    } else {
        1.0f
    }

    return (widthScale * heightFactor * dampedSysAdjustment).coerceIn(0.80f, 1.35f)
}

private fun TextStyle.scaleBy(factor: Float): TextStyle = copy(
    fontSize = (fontSize.value * factor).sp,
    lineHeight = (lineHeight.value * factor).sp
)

/**
 * Builds a complete Material 3 [Typography] scaled by [scaleFactor].
 */
fun createScaledTypography(scaleFactor: Float = 1f): Typography = Typography(
    displayLarge = BaseTypography.displayLarge.scaleBy(scaleFactor),
    displayMedium = BaseTypography.displayMedium.scaleBy(scaleFactor),
    displaySmall = BaseTypography.displaySmall.scaleBy(scaleFactor),
    headlineLarge = BaseTypography.headlineLarge.scaleBy(scaleFactor),
    headlineMedium = BaseTypography.headlineMedium.scaleBy(scaleFactor),
    headlineSmall = BaseTypography.headlineSmall.scaleBy(scaleFactor),
    titleLarge = BaseTypography.titleLarge.scaleBy(scaleFactor),
    titleMedium = BaseTypography.titleMedium.scaleBy(scaleFactor),
    titleSmall = BaseTypography.titleSmall.scaleBy(scaleFactor),
    bodyLarge = BaseTypography.bodyLarge.scaleBy(scaleFactor),
    bodyMedium = BaseTypography.bodyMedium.scaleBy(scaleFactor),
    bodySmall = BaseTypography.bodySmall.scaleBy(scaleFactor),
    labelLarge = BaseTypography.labelLarge.scaleBy(scaleFactor),
    labelMedium = BaseTypography.labelMedium.scaleBy(scaleFactor),
    labelSmall = BaseTypography.labelSmall.scaleBy(scaleFactor)
)

/**
 * Remembers a dynamically scaled [Typography] and its scale factor for the current screen configuration.
 */
@Composable
fun rememberDynamicTypography(): Pair<Typography, Float> {
    val config = LocalConfiguration.current
    val fontScale = LocalDensity.current.fontScale
    return remember(
        config.screenWidthDp,
        config.screenHeightDp,
        config.smallestScreenWidthDp,
        fontScale
    ) {
        val scale = computeDynamicFontScale(
            screenWidthDp = config.screenWidthDp,
            screenHeightDp = config.screenHeightDp,
            smallestScreenWidthDp = config.smallestScreenWidthDp,
            systemFontScale = fontScale
        )
        createScaledTypography(scale) to scale
    }
}

// Baseline Material 3 Typography system enforcing Josefin Sans with proper weight hierarchy.
private val BaseTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = JosefinSans,
        fontWeight = FontWeight.Light,
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.25).sp
    ),
    displayMedium = TextStyle(
        fontFamily = JosefinSans,
        fontWeight = FontWeight.Light,
        fontSize = 45.sp,
        lineHeight = 52.sp,
        letterSpacing = 0.sp
    ),
    displaySmall = TextStyle(
        fontFamily = JosefinSans,
        fontWeight = FontWeight.Normal,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = 0.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = JosefinSans,
        fontWeight = FontWeight.Normal,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = JosefinSans,
        fontWeight = FontWeight.Normal,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = JosefinSans,
        fontWeight = FontWeight.Normal,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = JosefinSans,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = JosefinSans,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp
    ),
    titleSmall = TextStyle(
        fontFamily = JosefinSans,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = JosefinSans,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = JosefinSans,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp
    ),
    bodySmall = TextStyle(
        fontFamily = JosefinSans,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelLarge = TextStyle(
        fontFamily = JosefinSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = JosefinSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    ),
    labelSmall = TextStyle(
        fontFamily = JosefinSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    )
)

val Typography: Typography = BaseTypography
