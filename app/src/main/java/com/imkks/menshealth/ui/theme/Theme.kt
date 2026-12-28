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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imkks.menshealth.R
import com.imkks.menshealth.domain.ThemeMode

/**
 * Aurora design tokens — black + red liquid glass (Stitch project
 * "Paurush — Black Red Liquid Glass", projects/5267662886826511256).
 *
 * Direction in one line: an obsidian instrument panel at night, lit by one
 * crimson aurora — chrome stays near-neutral warm glass, richness lives in
 * exactly two moments (the Living Orb and the hero card), amber exists only
 * as the streak flame.
 *
 * Two reds on purpose: [Crimson] is a fill under white text (dark enough
 * for AA), [Signal] is bright red ink/icons/progress on black. Error is
 * orange-shifted ([Error]) so destructive never reads as the brand action,
 * and missed/failed states stay neutral glass + words, never red.
 *
 * Layering model (dark): Obsidian canvas -> EmberDeep wash -> glass fills
 * (faint / standard / strong / hero) -> hairline edge -> top-light sheen.
 * Fake glass by design: layered white alpha + specular top edge + crimson
 * bloom behind the hero only; no backdrop blur/Haze, API 26+ safe.
 */
object Aurora {
    // ---- Obsidian ramp (warm-tinted neutrals, darkest to raised) ----
    val Obsidian = Color(0xFF050506)       // canvas base (canvas only — never text on accent)
    val ObsidianRaised = Color(0xFF0D0D0F) // canvas step above Obsidian (sheets, nav)
    val EmberDeep = Color(0xFF140B0E)      // barely-warm black wash, dialog container
    val EmberSoft = Color(0xFF1C1114)      // raised warm surface, art tile
    val EmberHigh = Color(0xFF2A171C)      // highest warm surface step

    // ---- Crimson signal family (the one accent) ----
    val Crimson = Color(0xFFE1062C)        // primary fill / CTA / selected; white label
    val Ruby = Color(0xFF9E0B25)           // gradient end, pressed, light-mode primary
    val Signal = Color(0xFFFF3B4E)         // bright red ink: icons, progress, today
    val Glow = Color(0xFFFF2E4D)           // aurora bloom behind hero/orb only
    val Ember = Color(0xFFFF5A3C)          // tiny highlights, ring/bar gradient tip
    val Rose = Color(0xFFFF8FA3)           // orb mid-core, accent text on strong glass
    val PaleRose = Color(0xFFFFC2CB)       // orb core centre (obsidian label sits on this)
    /** Text/icons on a Crimson fill. White on Crimson is 4.93:1 (AA);
     *  obsidian on Crimson is 4.14:1 and warm-white 4.39:1 — both fail body. */
    val OnAccent = Color(0xFFFFFFFF)

    // ---- Reserved semantic colours ----
    val Amber = Color(0xFFF5B544)          // streak flame + calculator WARN only
    val AmberSoft = Color(0xFFFCD9A0)      // flame halo warmth
    val Error = Color(0xFFFF7A45)          // destructive/error: orange, outlined/text, never solid crimson
    val Success = Rose                     // completion = pale rose + check + words, never hue alone

    // ---- Text roles (three, no more) ----
    val TextPrimary = Color(0xFFF5F1EE)    // warm off-white, 18.1:1 on Obsidian
    val TextMuted = Color(0xFFE7BCBA)      // rose muted (Stitch); 11.9:1 on Obsidian, 10.1:1 on #1C1B1D
    // Decorative / large-text only (>=18sp or non-essential meta): 7.8:1 on
    // Obsidian but drops over bloom/glass, so never body copy.
    val TextFaint = Color(0xFFC9A3A1)      // faint rose, large/meta only

    // ---- Glass depth layers (white alpha over the obsidian canvas) ----
    val GlassFillFaint = Color(0x0AFFFFFF)   // 4%  — inset wells, tracks
    val GlassFill = Color(0x0FFFFFFF)        // 6%  — standard card (Stitch flat glass)
    val GlassStrongFill = Color(0x12FFFFFF)  // 7%  — selected / raised card
    val GlassHeroFill = Color(0x14FFFFFF)    // 8%  — hero moment only
    /** Top-light sheen stops wired into glassBrush (light falls from above). */
    val GlassSheenTop = Color(0x12FFFFFF)    // 7%
    val GlassSheenBottom = Color(0x08FFFFFF) // 3%

    // ---- Hairlines (quiet: 8% divider, 12% card edge) ----
    val Hairline = Color(0x0FFFFFFF)         // 6%  — quiet divider / track
    val HairlineStrong = Color(0x1FFFFFFF)   // 12% — standalone edge; glass brush fades .20/.06/.03
    val GlassBorder = HairlineStrong         // legacy name, kept source-compatible
    val HairlineAccent = Color(0x66FF3B4E)   // Signal at 40% — selected / hero edge

    val Scrim = Color(0x99000000)            // modal dim, black 60%
    val NavSurface = Color(0xFF201F21)       // floating pill nav (used at 80% alpha)
    val OrbDeep = Color(0xFF4A0412)          // deep-red orb core edge
}

/** Corner radii. Nested rule: inner = outer - padding between them. */
object AuroraRadius {
    val Xs: Dp = 8.dp      // small controls, ticks
    val Sm: Dp = 12.dp     // inset wells, icon badges (squircle-ish)
    val Md: Dp = 16.dp     // list rows, stat tiles' inner elements
    val Lg: Dp = 24.dp     // compact cards / rows
    val Xl: Dp = 32.dp     // standard glass card (Stitch)
    val Hero: Dp = 32.dp   // hero moment (Stitch)
    val Cta: Dp = 999.dp   // primary/secondary actions are pills (Stitch)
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
    val CardPadding: Dp = 24.dp     // standard glass card
    val HeroPadding: Dp = 24.dp
    val SectionGap: Dp = 24.dp      // between sections on a screen
    val RowGap: Dp = 8.dp           // between sibling rows
    val TitleToBody: Dp = 8.dp      // section header -> its content
}

/** Soft neutral shadows; depth on dark is mostly surface steps + hairlines. */
object AuroraElevation {
    // Dark depth is surface step + hairline; shadow only on hero + CTA.
    val Card: Dp = 6.dp     // soft grounding shadow on every glass card
    val Hero: Dp = 14.dp
    val Cta: Dp = 12.dp    // crimson glow shadow under primary CTA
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

private val ObsidianDarkScheme = darkColorScheme(
    primary = Aurora.Crimson,
    onPrimary = Aurora.OnAccent,
    primaryContainer = Aurora.EmberSoft,
    onPrimaryContainer = Aurora.Rose,
    secondary = Aurora.Signal,
    onSecondary = Aurora.Obsidian,
    secondaryContainer = Aurora.EmberSoft,
    onSecondaryContainer = Aurora.PaleRose,
    tertiary = Aurora.Amber,
    onTertiary = Aurora.Obsidian,
    tertiaryContainer = Aurora.EmberSoft,
    onTertiaryContainer = Aurora.AmberSoft,
    background = Aurora.Obsidian,
    onBackground = Aurora.TextPrimary,
    surface = Aurora.EmberDeep,
    onSurface = Aurora.TextPrimary,
    surfaceVariant = Aurora.EmberSoft,
    onSurfaceVariant = Aurora.TextMuted,
    surfaceTint = Aurora.Crimson,
    surfaceBright = Aurora.EmberHigh,
    surfaceDim = Aurora.Obsidian,
    surfaceContainerLowest = Aurora.Obsidian,
    surfaceContainerLow = Aurora.ObsidianRaised,
    surfaceContainer = Aurora.EmberDeep,
    surfaceContainerHigh = Aurora.EmberSoft,
    surfaceContainerHighest = Aurora.EmberHigh,
    inverseSurface = Aurora.TextPrimary,
    inverseOnSurface = Aurora.Obsidian,
    inversePrimary = Aurora.Ruby,
    error = Aurora.Error,
    onError = Aurora.Obsidian,
    errorContainer = Color(0xFF33140B),
    onErrorContainer = Color(0xFFFFD9C7),
    outline = Aurora.HairlineStrong,
    outlineVariant = Aurora.Hairline,
    scrim = Aurora.Scrim,
)

// Space Grotesk (display/headlines) + Manrope (body/labels), both SIL
// OFL 1.1 — see docs/licenses/SPACE-GROTESK-OFL-1.1.txt and
// MANROPE-OFL-1.1.txt. Tabular figures ("tnum") on numeric-facing styles
// keep counts, timers and streaks rock-steady.
private val SpaceGroteskFamily = FontFamily(
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_semibold, FontWeight.SemiBold),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)
private val ManropeFamily = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
)

private fun auroraStyle(
    weight: FontWeight,
    size: Int,
    lineHeight: Int,
    tracking: Double = 0.0,
    tabular: Boolean = false,
    display: Boolean = false,
) = TextStyle(
    fontFamily = if (display) SpaceGroteskFamily else ManropeFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp,
    fontFeatureSettings = if (tabular) "tnum" else null,
)

private val AuroraTypography = Typography(
    displayLarge = auroraStyle(FontWeight.Bold, 52, 56, tracking = -1.5, tabular = true, display = true),
    displayMedium = auroraStyle(FontWeight.Bold, 44, 48, tracking = -1.3, tabular = true, display = true),
    displaySmall = auroraStyle(FontWeight.Bold, 36, 40, tracking = -0.8, tabular = true, display = true),
    headlineLarge = auroraStyle(FontWeight.SemiBold, 32, 38, tracking = -0.5, tabular = true, display = true),
    headlineMedium = auroraStyle(FontWeight.SemiBold, 28, 34, tracking = -0.4, tabular = true, display = true),
    headlineSmall = auroraStyle(FontWeight.SemiBold, 24, 30, tracking = -0.3, tabular = true, display = true),
    titleLarge = auroraStyle(FontWeight.SemiBold, 20, 26, display = true),
    titleMedium = auroraStyle(FontWeight.SemiBold, 16, 22, tabular = true),
    titleSmall = auroraStyle(FontWeight.SemiBold, 14, 20, tabular = true),
    bodyLarge = auroraStyle(FontWeight.Normal, 16, 24, tabular = true),
    bodyMedium = auroraStyle(FontWeight.Normal, 14, 21, tabular = true),
    bodySmall = auroraStyle(FontWeight.Normal, 12, 18, tabular = true),
    labelLarge = auroraStyle(FontWeight.SemiBold, 14, 18, tabular = true),
    labelMedium = auroraStyle(FontWeight.Medium, 12, 16, tracking = 0.2, tabular = true),
    labelSmall = auroraStyle(FontWeight.Medium, 12, 16, tracking = 0.4, tabular = true),
)

private val AuroraShapes = Shapes(
    extraSmall = RoundedCornerShape(AuroraRadius.Xs),
    small = RoundedCornerShape(AuroraRadius.Sm),
    medium = RoundedCornerShape(AuroraRadius.Md),
    large = RoundedCornerShape(AuroraRadius.Xl),
    extraLarge = RoundedCornerShape(AuroraRadius.Hero),
)

/**
 * Pale-rose light scheme. NOTE (honest scope): most screens read [Aurora]
 * colours directly and AuroraCanvas always paints the dark obsidian, so
 * LIGHT / SYSTEM currently only restyle Material components that use
 * colorScheme (dialogs, switches, text fields, buttons without explicit
 * colours). A true light theme needs the screens/canvas migrated off
 * Aurora constants — do not present LIGHT as finished until that happens.
 */
private val RoseLightScheme = lightColorScheme(
    primary = Aurora.Ruby,                // deep ruby, readable on pale rose
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF9E3E6),
    onPrimaryContainer = Color(0xFF5C0716),
    secondary = Color(0xFFA30D28),
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFFB45309),         // amber, darkened for light bg
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F2F2),       // pale rose mist
    onBackground = Color(0xFF201416),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF201416),
    surfaceVariant = Color(0xFFF3E4E6),
    onSurfaceVariant = Color(0xFF5A4548),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBF6F6),
    surfaceContainer = Color(0xFFF7F2F2),
    surfaceContainerHigh = Color(0xFFF3E9EA),
    surfaceContainerHighest = Color(0xFFEFE0E2),
    error = Color(0xFFB3401E),
    onError = Color(0xFFFFFFFF),
    outline = Color(0xFFA88A8E),
    outlineVariant = Color(0xFFDEC9CC),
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
        colorScheme = if (dark) ObsidianDarkScheme else RoseLightScheme,
        typography = AuroraTypography,
        shapes = AuroraShapes,
        content = content,
    )
}
