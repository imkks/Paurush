package com.imkks.menshealth.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.imkks.menshealth.domain.ThemeMode

/**
 * Aurora glass palette (adopted direction: Today V2 Aurora + Living Orb V2).
 * Deep ink-navy canvas, teal/mint aurora as the single signal colour,
 * amber reserved only for the streak flame.
 */
object Aurora {
    val Ink = Color(0xFF050B14)          // canvas base
    val Deep = Color(0xFF0A1B2E)         // deep navy-teal, gradient partner
    val Teal = Color(0xFF14B8A6)         // primary signal / CTA
    val Mint = Color(0xFF6EE7C8)         // aurora highlight / progress
    val Amber = Color(0xFFF5B544)        // streak flame only
    val TextPrimary = Color(0xFFF2F7F5)
    // Contrast (WCAG relative luminance, computed): 0xFFC2D6D6 is ~8.0:1 on
    // GlassFill composited over Deep and ~4.9:1 on glass over the brightest
    // mint aurora bloom. The previous 0xFF9FB4B5 was 5.6:1 / 3.4:1 — fine on
    // Deep alone, below 4.5:1 where a bloom sits behind a card.
    val TextMuted = Color(0xFFC2D6D6)
    val GlassFill = Color(0x1FFFFFFF)        // translucent card fill over aurora
    val GlassStrongFill = Color(0x33FFFFFF)  // hero / selected fill
    val GlassBorder = Color(0x40FFFFFF)      // inner-highlight-ish 1dp edge
}

private val AuroraDarkScheme = darkColorScheme(
    primary = Aurora.Teal,
    onPrimary = Aurora.Ink,
    primaryContainer = Aurora.Deep,
    onPrimaryContainer = Aurora.Mint,
    secondary = Aurora.Mint,
    onSecondary = Aurora.Ink,
    tertiary = Aurora.Amber,
    onTertiary = Aurora.Ink,
    background = Aurora.Ink,
    onBackground = Aurora.TextPrimary,
    surface = Aurora.Deep,
    onSurface = Aurora.TextPrimary,
    surfaceVariant = Aurora.Deep,
    onSurfaceVariant = Aurora.TextMuted,
    outline = Aurora.GlassBorder,
    outlineVariant = Aurora.GlassBorder,
)

// Typeface decision: Stitch mockups used Inter, but no bundled font / licence
// file ships with this repo, so we deliberately use the system sans
// (FontFamily.Default). Revisit only if Inter is added with its licence.
private val AuroraTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 36.sp, lineHeight = 42.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 28.sp, lineHeight = 34.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp, lineHeight = 28.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp, lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp, lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp, lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 16.sp, lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 14.sp, lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 12.sp, lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp, lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium,
        fontSize = 11.sp, lineHeight = 16.sp,
    ),
)

/**
 * Pearl-mist light scheme. NOTE (honest scope): most screens read [Aurora]
 * colours directly and AuroraCanvas always paints the dark aurora, so LIGHT /
 * SYSTEM currently only restyle Material components that use colorScheme
 * (dialogs, switches, text fields, buttons without explicit colours). A true
 * light theme needs the screens/canvas migrated off Aurora constants — do
 * not present LIGHT as finished until that migration happens.
 */
private val PearlLightScheme = lightColorScheme(
    primary = Color(0xFF0F766E),          // deep teal, readable on pearl
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCCEBE4),
    onPrimaryContainer = Color(0xFF063F39),
    secondary = Color(0xFF0E7490),
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFFB45309),         // amber, darkened for light bg
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF2F6F4),       // pearl mist
    onBackground = Color(0xFF10201D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF10201D),
    surfaceVariant = Color(0xFFE3EEEA),
    onSurfaceVariant = Color(0xFF3D5450),
    outline = Color(0xFF8AA8A2),
    outlineVariant = Color(0xFFC9DAD5),
)

@Composable
fun MensHealthTheme(
    mode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) AuroraDarkScheme else PearlLightScheme,
        typography = AuroraTypography,
        content = content,
    )
}
