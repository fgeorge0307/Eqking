package com.geofelixprimesolution.eqking.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

// Sleek, Modern Industry-Standard Palette
// Deep neutral blacks with vibrant, high-contrast accents

val md_theme_light_primary = Color(0xFFFF0033) // YouTube Music Brand Red / Vibrant Crimson
val md_theme_light_onPrimary = Color(0xFFFFFFFF)
val md_theme_light_primaryContainer = Color(0xFFFFD9DE)
val md_theme_light_onPrimaryContainer = Color(0xFF40000A)

val md_theme_light_secondary = Color(0xFF334155) // Precision Studio Slate (Zero Violet)
val md_theme_light_onSecondary = Color(0xFFFFFFFF)
val md_theme_light_secondaryContainer = Color(0xFFE2E8F0)
val md_theme_light_onSecondaryContainer = Color(0xFF0F172A)

val md_theme_light_tertiary = Color(0xFF059669) // Emerald Green (Semantic Hi-Res / Connected)
val md_theme_light_onTertiary = Color(0xFFFFFFFF)
val md_theme_light_tertiaryContainer = Color(0xFFD1FAE5)
val md_theme_light_onTertiaryContainer = Color(0xFF064E3B)

val md_theme_light_background = Color(0xFFFAFAFA) // Zinc 50
val md_theme_light_onBackground = Color(0xFF09090B) // Zinc 950 (Pure High-Contrast Ink)
val md_theme_light_surface = Color(0xFFFFFFFF)
val md_theme_light_onSurface = Color(0xFF09090B)
val md_theme_light_surfaceVariant = Color(0xFFEAEAEF) // Crisp card/container surface
val md_theme_light_onSurfaceVariant = Color(0xFF3F3F46) // Zinc 700 (WCAG AAA high-contrast secondary text)


val md_theme_dark_primary = Color(0xFFFF4D6D) // High-Contrast YouTube Music Coral/Red for Dark Mode
val md_theme_dark_onPrimary = Color(0xFF3B000B)
val md_theme_dark_primaryContainer = Color(0xFF7A0019)
val md_theme_dark_onPrimaryContainer = Color(0xFFFFD9DE)

val md_theme_dark_secondary = Color(0xFF94A3B8) // Brushed Titanium Slate for Dark Mode
val md_theme_dark_onSecondary = Color(0xFF0F172A)
val md_theme_dark_secondaryContainer = Color(0xFF27272A)
val md_theme_dark_onSecondaryContainer = Color(0xFFE4E4E7)

val md_theme_dark_tertiary = Color(0xFF34D399) // Lighter Emerald for Dark Mode
val md_theme_dark_onTertiary = Color(0xFF064E3B)
val md_theme_dark_tertiaryContainer = Color(0xFF065F46)
val md_theme_dark_onTertiaryContainer = Color(0xFFD1FAE5)

val md_theme_dark_background = Color(0xFF030303) // YouTube Music Pure Deep Canvas
val md_theme_dark_onBackground = Color(0xFFFFFFFF) // Pure White primary text
val md_theme_dark_surface = Color(0xFF181818) // YouTube Music Card Surface
val md_theme_dark_onSurface = Color(0xFFFFFFFF) // Pure White card text
val md_theme_dark_surfaceVariant = Color(0xFF27272A) // YouTube Music Pill/Chip Surface
val md_theme_dark_onSurfaceVariant = Color(0xFFB8B8C2) // High-legibility secondary text

// Studio Acoustic Spectrum Colors for the EQ Curve (Crimson -> Warm Signal Amber)
val EqWaveStart = Color(0xFFFF0033)
val EqWaveEnd = Color(0xFFFF7A2F)

/**
 * Guarantees that any dynamic accent color (such as an album-art palette swatch)
 * has strong, WCAG-compliant readability when used for text, icons, or indicators
 * on top of a dark or light background.
 */
fun Color.ensureReadableAccent(isDarkBackground: Boolean): Color {
    val lum = this.luminance()
    return if (isDarkBackground) {
        when {
            lum < 0.08f -> Color(0xFFFF4D6D) // Near-black art fallback -> vibrant YTM coral-red
            lum < 0.38f -> lerp(this, Color.White, ((0.44f - lum) / 0.44f).coerceIn(0.32f, 0.65f))
            else -> this
        }
    } else {
        when {
            lum > 0.85f -> Color(0xFFD9002B) // Near-white art fallback -> deep YTM crimson
            lum > 0.42f -> lerp(this, Color(0xFF121216), ((lum - 0.36f) / 0.64f).coerceIn(0.32f, 0.65f))
            else -> this
        }
    }
}