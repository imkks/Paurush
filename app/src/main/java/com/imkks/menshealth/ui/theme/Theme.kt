package com.imkks.menshealth.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imkks.menshealth.domain.ThemeMode

/**
 * Aurora design tokens (adopted direction: Today V2 Aurora + Living Orb V2).
 *
 * Direction in one line: a quiet ink-navy instrument panel at night, lit by
 * one teal aurora — chrome stays near-neutral and hairlined, richness lives
 * in exactly two moments (the Living Orb and the hero card), amber exists
 * only as the streak flame.
 *
 * Layering model (dark): Ink canvas -> Deep wash -> glass fills (faint /
 * standard / strong / hero) -> hairline edge -> top-light sheen. Depth comes
 * from surface steps + hairlines + one soft neutral shadow, never from
 * coloured glows spread over the chrome.
 */
object Aurora {
    // ---- Ink-navy ramp (tinted neutrals, darkest to raised) ----
    val Ink = Color(0xFF050B14)          // canvas base
    val InkRaised = Color(0xFF081426)    // canvas step above Ink (sheets, nav)
    val Deep = Color(0xFF0A1B2E)         // deep navy-teal, gradient partner
    val DeepSoft = Color(0xFF0E2438)     // raised navy surface
    val DeepHigh = Color(0xFF14304A)     // highest navy surface step

    // ---- Aurora signal (the one accent family) ----
    val Teal = Color(0xFF14B8A6)         // primary signal / CTA
    val TealDeep = Color(0xFF0F766E)     // teal darkened for light surfaces
    val Mint = Color(0xFF6EE7C8)         // aurora highlight / progress
    val MintSoft = Color(0xFFA7F3D0)     // palest mint, large fills / orb core

    // ---- Reserved semantic colours ----
    val Amber = Color(0xFFF5B544)        // streak flame only
    val AmberSoft = Color(0xFFFCD9A0)    // flame halo / freeze-adjacent warmth
    val Danger = Color(0xFFF87171)       // destructive / error, toned to palette
    val Success = Mint                   // completion reads as aurora, not green

    // ---- Text roles (three, no more) ----
    val TextPrimary = Color(0xFFF2F7F5)
    // Contrast (WCAG relative luminance, computed): 0xFFC2D6D6 is ~8.0:1 on
    // GlassFill composited over Deep and ~4.9:1 on glass over the brightest
    // mint aurora bloom. The previous 0xFF9FB4B5 was 5.6:1 / 3.4:1 — fine on
    // Deep alone, below 4.5:1 where a bloom sits behind a card.
    val TextMuted = Color(0xFFC2D6D6)
    // Decorative / large-text only (>=18sp or non-essential meta): ~4.9:1 on
    // Deep but drops under a bright bloom, so never body copy.
    val TextFaint = Color(0xFF8FA8A8)

    // ---- Glass depth layers (white alpha over the aurora canvas) ----
    val GlassFillFaint = Color(0x0FFFFFFF)   // 6%  — inset wells, tracks
    val GlassFill = Color(0x14FFFFFF)        // 8%  — standard card, flat
    val GlassStrongFill = Color(0x24FFFFFF)  // 14% — selected / raised card
    val GlassHeroFill = Color(0x2EFFFFFF)    // 18% — hero moment only
    /** Top-light sheen stops, hero surfaces only (light falls from above). */
    val GlassSheenTop = Color(0x1AFFFFFF)    // 10%
    val GlassSheenBottom = Color(0x05FFFFFF) // 2%

    // ---- Hairlines (quiet: 8% divider, 12% card edge) ----
    val Hairline = Color(0x14FFFFFF)         // 8%  — quiet divider / track
    val HairlineStrong = Color(0x1FFFFFFF)   // 12% — card edge (was GlassBorder)
    val GlassBorder = HairlineStrong         // legacy name, kept source-compatible
    val HairlineMint = Color(0x526EE7C8)     // mint at 32% — selected / hero edge

    val Scrim = Color(0x8C02060C)            // modal dim over aurora
}

/** Corner radii. Nested rule: inner = outer - padding between them. */
object AuroraRadius {
    val Xs: Dp = 8.dp      // small controls, ticks
    val Sm: Dp = 12.dp     // inset wells, icon badges (squircle-ish)
    val Md: Dp = 16.dp     // list rows, stat tiles' inner elements
    val Lg: Dp = 20.dp     // stat tiles, compact cards
    val Xl: Dp = 20.dp     // standard glass card
    val Hero: Dp = 24.dp   // hero moment
    val Cta: Dp = 16.dp    // primary/secondary actions (not pills)
    val Pill: Dp = 999.dp  // chips only
}

/** 4dp-grid spacing. Inside a group < between groups < between sections. */
object AuroraSpacing {
    val Xxs: Dp = 4.dp
    val Xs: Dp = 8.dp
    val Sm: Dp = 12.dp
    val Md: Dp = 16.dp
    val Lg: Dp = 20.dp
    val Xl: Dp = 24.dp
    val Xxl: Dp = 32.dp
    val Huge: Dp = 40.dp

    val ScreenPadding: Dp = 20.dp   // page edge
    val CardPadding: Dp = 20.dp     // standard glass card
    val HeroPadding: Dp = 24.dp
    val SectionGap: Dp = 28.dp      // between sections on a screen
    val RowGap: Dp = 12.dp          // between sibling cards/rows
    val TitleToBody: Dp = 8.dp      // section header -> its content
}

/** Soft neutral shadows; depth on dark is mostly surface steps + hairlines. */
object AuroraElevation {
    // Dark depth is surface step + hairline; shadow only on hero + CTA.
    val Card: Dp = 0.dp
    val Hero: Dp = 8.dp
    val Cta: Dp = 4.dp
    val Chip: Dp = 0.dp
}

/**
 * Motion language: one easing curve, four durations, no loops, no bounce.
 * Entrance = short fade + 12dp rise, staggered by [StaggerMs] per item.
 * Press = tiny scale-down. Everything honours reduced motion (animator
 * duration scale == 0) via the helpers in ui/components/Motion.kt.
 */
object AuroraMotion {
    const val PressMs = 120
    const val StandardMs = 260
    const val EnterMs = 420
    const val OrbMs = 450
    const val ProgressMs = 600
    const val StaggerMs = 45
    const val MaxStaggerItems = 8
    const val PressScale = 0.97f
    const val EntranceRiseDp = 12f

    /** Emphasised-decelerate: fast start, long gentle settle. The one curve. */
    val Easing: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
}

private val AuroraDarkScheme = darkColorScheme(
    primary = Aurora.Teal,
    onPrimary = Aurora.Ink,
    primaryContainer = Aurora.DeepSoft,
    onPrimaryContainer = Aurora.Mint,
    secondary = Aurora.Mint,
    onSecondary = Aurora.Ink,
    secondaryContainer = Aurora.DeepSoft,
    onSecondaryContainer = Aurora.MintSoft,
    tertiary = Aurora.Amber,
    onTertiary = Aurora.Ink,
    tertiaryContainer = Aurora.DeepSoft,
    onTertiaryContainer = Aurora.AmberSoft,
    background = Aurora.Ink,
    onBackground = Aurora.TextPrimary,
    surface = Aurora.Deep,
    onSurface = Aurora.TextPrimary,
    surfaceVariant = Aurora.DeepSoft,
    onSurfaceVariant = Aurora.TextMuted,
    surfaceTint = Aurora.Teal,
    surfaceBright = Aurora.DeepHigh,
    surfaceDim = Aurora.Ink,
    surfaceContainerLowest = Aurora.Ink,
    surfaceContainerLow = Aurora.InkRaised,
    surfaceContainer = Aurora.Deep,
    surfaceContainerHigh = Aurora.DeepSoft,
    surfaceContainerHighest = Aurora.DeepHigh,
    inverseSurface = Aurora.TextPrimary,
    inverseOnSurface = Aurora.Ink,
    inversePrimary = Aurora.TealDeep,
    error = Aurora.Danger,
    onError = Aurora.Ink,
    errorContainer = Color(0xFF3A1620),
    onErrorContainer = Color(0xFFFECDD3),
    outline = Aurora.HairlineStrong,
    outlineVariant = Aurora.Hairline,
    scrim = Aurora.Scrim,
)

// Typeface decision: the Stitch mockups used Inter, but no Inter (or any
// licence-safe bundled font) is present locally in this repo or toolchain —
// checked res/font (absent), the repo tree, and the system font list
// (no Inter installed). Bundling a font binary without its licence file
// would be worse than a deliberate system scale, so we use FontFamily.Default
// (Roboto on Android) with a refined scale: hierarchy from size + colour,
// weights capped at SemiBold, tight tracking only on display/headline,
// tabular figures ("tnum") on numeric-facing styles so counts, timers and
// streaks align in columns and don't jitter while ticking.
// If Inter is later added WITH its OFL licence, swap FontFamily.Default for
// the bundled family here only — every style below already carries the scale.
private fun auroraStyle(
    weight: FontWeight,
    size: Int,
    lineHeight: Int,
    tracking: Double = 0.0,
    tabular: Boolean = false,
) = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp,
    fontFeatureSettings = if (tabular) "tnum" else null,
)

private val AuroraTypography = Typography(
    displayLarge = auroraStyle(FontWeight.SemiBold, 52, 58, tracking = -1.0, tabular = true),
    displayMedium = auroraStyle(FontWeight.SemiBold, 44, 50, tracking = -0.8, tabular = true),
    displaySmall = auroraStyle(FontWeight.SemiBold, 36, 42, tracking = -0.5, tabular = true),
    headlineLarge = auroraStyle(FontWeight.SemiBold, 32, 38, tracking = -0.4, tabular = true),
    headlineMedium = auroraStyle(FontWeight.SemiBold, 28, 34, tracking = -0.3, tabular = true),
    headlineSmall = auroraStyle(FontWeight.Medium, 22, 28, tabular = true),
    titleLarge = auroraStyle(FontWeight.Medium, 20, 26),
    titleMedium = auroraStyle(FontWeight.Medium, 16, 22, tabular = true),
    titleSmall = auroraStyle(FontWeight.Medium, 14, 20, tabular = true),
    bodyLarge = auroraStyle(FontWeight.Normal, 16, 24, tabular = true),
    bodyMedium = auroraStyle(FontWeight.Normal, 14, 21, tabular = true),
    bodySmall = auroraStyle(FontWeight.Normal, 12, 18, tabular = true),
    labelLarge = auroraStyle(FontWeight.Medium, 14, 20, tabular = true),
    labelMedium = auroraStyle(FontWeight.Medium, 12, 16, tracking = 0.2, tabular = true),
    labelSmall = auroraStyle(FontWeight.Medium, 12, 16, tracking = 0.2, tabular = true),
)

private val AuroraShapes = Shapes(
    extraSmall = RoundedCornerShape(AuroraRadius.Xs),
    small = RoundedCornerShape(AuroraRadius.Sm),
    medium = RoundedCornerShape(AuroraRadius.Md),
    large = RoundedCornerShape(AuroraRadius.Xl),
    extraLarge = RoundedCornerShape(AuroraRadius.Hero),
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
    primary = Aurora.TealDeep,            // deep teal, readable on pearl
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
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7FAF8),
    surfaceContainer = Color(0xFFEFF5F2),
    surfaceContainerHigh = Color(0xFFE7F0EC),
    surfaceContainerHighest = Color(0xFFDCE9E4),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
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
        shapes = AuroraShapes,
        content = content,
    )
}
