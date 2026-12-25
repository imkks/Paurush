package com.imkks.menshealth.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.imkks.menshealth.ui.theme.Aurora
import com.imkks.menshealth.ui.theme.AuroraElevation
import com.imkks.menshealth.ui.theme.AuroraMotion
import com.imkks.menshealth.ui.theme.AuroraRadius
import com.imkks.menshealth.ui.theme.AuroraSpacing
import kotlin.math.cos
import kotlin.math.sin

/**
 * Aurora canvas: ink-navy base with static radial aurora blooms, a faint
 * diagonal sheen and an edge vignette so cards sit in depth instead of on a
 * flat fill. Static gradients are intentional — no backdrop blur / Haze. The
 * translucent glass fills below let the aurora show through, which reads as
 * glass at near-zero GPU cost, works on every API level (no API 31 blur
 * fallback needed), and avoids scrolling-list blur jank.
 *
 * [intensity] scales bloom strength: 1f default, ~0.6f for quiet system
 * screens, ~1.15f behind a hero/player moment.
 */
@Composable
fun AuroraCanvas(
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
    content: @Composable BoxScope.() -> Unit,
) {
    val glow = intensity.coerceIn(0f, 1.3f)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Aurora.Ink),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Base vertical wash: deep navy-teal at top fading to ink.
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Aurora.Deep, Aurora.InkRaised, Aurora.Ink),
                    startY = 0f,
                    endY = size.height * 0.75f,
                ),
            )
            // Top aurora bloom (teal) — the light source everything sits under.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Aurora.Teal.copy(alpha = 0.42f * glow),
                        Aurora.Teal.copy(alpha = 0.12f * glow),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.85f, size.height * 0.02f),
                    radius = size.width * 0.95f,
                ),
                radius = size.width * 0.95f,
                center = Offset(size.width * 0.85f, size.height * 0.02f),
            )
            // Hero bloom (mint), upper-left behind the first card.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Aurora.Mint.copy(alpha = 0.26f * glow),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.1f, size.height * 0.34f),
                    radius = size.width * 0.8f,
                ),
                radius = size.width * 0.8f,
                center = Offset(size.width * 0.1f, size.height * 0.34f),
            )
            // Faint lower bloom so lower cards are not flat dark.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Aurora.Teal.copy(alpha = 0.15f * glow),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.9f, size.height * 0.85f),
                    radius = size.width * 0.75f,
                ),
                radius = size.width * 0.75f,
                center = Offset(size.width * 0.9f, size.height * 0.85f),
            )
            // Diagonal sheen: a whisper of light raking across the canvas.
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Aurora.Mint.copy(alpha = 0.045f * glow),
                        Color.Transparent,
                    ),
                    start = Offset(0f, size.height * 0.15f),
                    end = Offset(size.width, size.height * 0.55f),
                ),
            )
            // Vignette: edges fall back to ink, centre keeps the light.
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Aurora.Ink.copy(alpha = 0.55f)),
                    center = Offset(size.width * 0.5f, size.height * 0.42f),
                    radius = size.maxDimension * 0.85f,
                ),
            )
        }
        content()
    }
}

/** Vertical top-light gradient shared by glass surfaces. */
internal fun glassBrush(strong: Boolean): Brush = Brush.verticalGradient(
    colors = if (strong) {
        listOf(Aurora.GlassHeroFill, Aurora.GlassStrongFill, Aurora.GlassFill)
    } else {
        listOf(Aurora.GlassSheenTop, Aurora.GlassFill, Aurora.GlassSheenBottom)
    },
)

/** Hairline edge that catches light at the top and settles at the bottom. */
internal fun glassBorderBrush(accent: Boolean = false): Brush = Brush.verticalGradient(
    colors = if (accent) {
        listOf(Aurora.Mint.copy(alpha = 0.65f), Aurora.HairlineMint, Aurora.Hairline)
    } else {
        listOf(Color.White.copy(alpha = 0.38f), Aurora.HairlineStrong, Aurora.Hairline)
    },
)

/** 1dp highlight along the top inner edge — the "cut glass" line. */
@Composable
internal fun BoxScope.GlassTopHighlight(horizontalInset: Dp = 28.dp) {
    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .padding(horizontal = horizontalInset)
            .height(1.dp)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.45f),
                        Color.Transparent,
                    ),
                ),
            ),
    )
}

/**
 * Translucent glass card: aurora shows through a top-light gradient fill,
 * gradient hairline edge, top highlight line, soft neutral shadow.
 * Clickable cards get press-scale + mint ripple. [accent] swaps the edge to
 * mint for the one selected/hero-adjacent card on a screen — not every card.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = AuroraSpacing.CardPadding,
    cornerRadius: Dp = AuroraRadius.Xl,
    accent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    var cardModifier = modifier
        .shadow(
            elevation = if (strong) AuroraElevation.Hero else AuroraElevation.Card,
            shape = shape,
            clip = false,
            ambientColor = Aurora.Ink,
            spotColor = Color.Black.copy(alpha = 0.65f),
        )
    if (onClick != null) cardModifier = cardModifier.pressScale(interactionSource)
    cardModifier = cardModifier
        .clip(shape)
        .background(glassBrush(strong))
        .border(width = 1.dp, brush = glassBorderBrush(accent), shape = shape)
    if (onClick != null) {
        cardModifier = cardModifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(color = Aurora.Mint),
            role = Role.Button,
            onClick = onClick,
        )
    }
    Box(modifier = cardModifier) {
        GlassTopHighlight()
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

/**
 * Glass chip. Selected = teal-to-mint tone shift (one accent family) with a
 * check (or [icon]) and ink label; unselected = quiet glass. 48dp target.
 */
@Composable
fun GlassChip(
    text: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    // onClick stays last: existing call sites use trailing-lambda syntax.
    onClick: () -> Unit = {},
) {
    val shape = RoundedCornerShape(AuroraRadius.Pill)
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .shadow(
                elevation = if (selected) AuroraElevation.Chip else 0.dp,
                shape = shape,
                clip = false,
                ambientColor = Aurora.Ink,
                spotColor = Aurora.Teal.copy(alpha = 0.45f),
            )
            .pressScale(interactionSource)
            .clip(shape)
            .background(
                if (selected) {
                    Brush.horizontalGradient(listOf(Aurora.Teal, Aurora.Mint))
                } else {
                    glassBrush(strong = false)
                },
            )
            .border(
                width = 1.dp,
                brush = glassBorderBrush(accent = selected),
                shape = shape,
            )
            .semantics {
                role = Role.Button
                this.selected = selected
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = Aurora.Mint),
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val glyph = icon ?: if (selected) Icons.Filled.Check else null
        if (glyph != null) {
            Icon(
                imageVector = glyph,
                contentDescription = null,
                tint = if (selected) Aurora.Ink else Aurora.Mint,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Aurora.Ink else Aurora.TextPrimary,
        )
    }
}

/** Primary CTA: solid teal, mint hairline, soft elevation, press-scale. */
@Composable
fun PrimaryCta(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    // onClick last for trailing-lambda call sites; existing calls are named.
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        // 56dp height: comfortably above the 48dp minimum touch target.
        modifier = modifier
            .height(56.dp)
            .pressScale(interactionSource),
        shape = RoundedCornerShape(AuroraRadius.Pill),
        colors = ButtonDefaults.buttonColors(
            containerColor = Aurora.Teal,
            contentColor = Aurora.Ink,
            disabledContainerColor = Aurora.GlassFill,
            disabledContentColor = Aurora.TextMuted,
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = AuroraElevation.Cta,
            pressedElevation = 2.dp,
            disabledElevation = 0.dp,
        ),
        border = BorderStroke(1.dp, Aurora.Mint.copy(alpha = 0.55f)),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Secondary CTA: quiet glass outline next to a [PrimaryCta]. Same height. */
@Composable
fun SecondaryCta(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .height(56.dp)
            .pressScale(interactionSource),
        shape = RoundedCornerShape(AuroraRadius.Pill),
        colors = ButtonDefaults.buttonColors(
            containerColor = Aurora.GlassFill,
            contentColor = Aurora.TextPrimary,
            disabledContainerColor = Aurora.GlassFillFaint,
            disabledContentColor = Aurora.TextFaint,
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            disabledElevation = 0.dp,
        ),
        border = BorderStroke(1.dp, Aurora.HairlineStrong),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Aurora.Mint,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * Streak + freeze pill. Amber is used here and nowhere else (streak flame);
 * the freeze is a mint snowflake. Real flame/snowflake glyphs come from
 * material-icons-extended.
 */
@Composable
fun StreakPill(streak: Int, freezes: Int, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(AuroraRadius.Pill)
    Row(
        modifier = modifier
            .shadow(
                elevation = AuroraElevation.Chip,
                shape = shape,
                clip = false,
                ambientColor = Aurora.Ink,
                spotColor = Color.Black.copy(alpha = 0.5f),
            )
            .clip(shape)
            .background(glassBrush(strong = false))
            .border(width = 1.dp, brush = glassBorderBrush(), shape = shape)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .clearAndSetSemantics {
                contentDescription =
                    "$streak day streak, $freezes ${if (freezes == 1) "freeze" else "freezes"} available"
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.LocalFireDepartment,
            contentDescription = null,
            tint = Aurora.Amber,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = "$streak",
            style = MaterialTheme.typography.titleMedium,
            color = Aurora.TextPrimary,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Icon(
            imageVector = Icons.Filled.AcUnit,
            contentDescription = null,
            tint = Aurora.Mint,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = "$freezes ${if (freezes == 1) "freeze" else "freezes"}",
            style = MaterialTheme.typography.labelMedium,
            color = Aurora.TextMuted,
        )
    }
}

/** Week progress ring with "done/total" (e.g. "4/7") centred. */
@Composable
fun WeekRing(
    done: Int,
    total: Int,
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    strokeWidth: Dp = 8.dp,
) {
    val safeTotal = total.coerceAtLeast(1)
    ProgressRing(
        progress = done.toFloat() / safeTotal.toFloat(),
        modifier = modifier,
        size = size,
        strokeWidth = strokeWidth,
        label = "$done/$total",
        contentDescription = "$done of $total days this week",
    )
}

/**
 * Section header: mint tick + title (+ optional subtitle / quiet action).
 * Sentence case, hierarchy from size and colour — no tracked uppercase.
 */
@Composable
fun SectionTitle(
    text: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(AuroraRadius.Xs))
                .background(
                    Brush.verticalGradient(listOf(Aurora.Mint, Aurora.Teal)),
                ),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge,
                color = Aurora.TextPrimary,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Aurora.TextMuted,
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            val interactionSource = remember { MutableInteractionSource() }
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = Aurora.Mint,
                modifier = Modifier
                    .pressScale(interactionSource)
                    .clip(RoundedCornerShape(AuroraRadius.Pill))
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(color = Aurora.Mint),
                        role = Role.Button,
                        onClick = onAction,
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
    }
}

/**
 * Living Orb (Player V2): layered radial core + halo + ticked phase ring +
 * specular highlight. [intensity] 0..1 drives the squeeze/relax breathing
 * (scale + core brightness); [strength] 0..1 is the longer-arc signal —
 * overall orb size/brightness from real progress (e.g. session completion or
 * streak strength) so the orb visibly grows as the user gets stronger.
 * [phaseProgress] 0..1 drives the ring sweep and lit ticks.
 *
 * No blur/Haze and no looping animation: gradients + value animation give
 * the depth at near-zero cost on every API level, and reduced motion snaps
 * values so the orb simply holds its state.
 */
@Composable
fun LivingOrb(
    phaseProgress: Float,
    intensity: Float,
    label: String,
    sublabel: String,
    modifier: Modifier = Modifier,
    /** TalkBack label; defaults to "label sublabel" (phase + cue). */
    contentDescription: String? = null,
    /** 0..1 long-arc strength: grows and brightens the whole orb. */
    strength: Float = 0.5f,
) {
    val animatedIntensity = rememberAuroraFloat(
        target = intensity.coerceIn(0f, 1f),
        durationMillis = AuroraMotion.OrbMs,
        label = "orbIntensity",
    )
    val animatedStrength = rememberAuroraFloat(
        target = strength.coerceIn(0f, 1f),
        durationMillis = AuroraMotion.ProgressMs,
        label = "orbStrength",
    )
    val animatedProgress = rememberAuroraFloat(
        target = phaseProgress.coerceIn(0f, 1f),
        durationMillis = AuroraMotion.StandardMs,
        label = "orbProgress",
    )
    Box(
        modifier = modifier
            .size(260.dp)
            // clearAndSet: orb is one node for TalkBack, not label+sublabel twice.
            .clearAndSetSemantics {
                this.contentDescription = contentDescription ?: "$label $sublabel"
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f
            // Strength scales the whole presence: 0.88x at 0, 1.0x at 1.
            val presence = 0.88f + 0.12f * animatedStrength
            // Outer halo, brightening with intensity and strength.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Aurora.Teal.copy(
                            alpha = (0.22f + 0.28f * animatedIntensity) *
                                (0.7f + 0.5f * animatedStrength),
                        ),
                        Aurora.Mint.copy(alpha = 0.08f * animatedStrength),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = maxRadius,
                ),
                radius = maxRadius,
                center = center,
            )
            // Core: bright mint centre fading to deep teal edge; grows with
            // intensity (breath) and strength (long arc). Gradient centre is
            // offset up-left so light appears to fall from above.
            val coreRadius = maxRadius * presence *
                (0.50f + 0.17f * animatedIntensity + 0.05f * animatedStrength)
            val lightCenter = Offset(
                center.x - coreRadius * 0.28f,
                center.y - coreRadius * 0.32f,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Aurora.MintSoft.copy(alpha = 0.85f + 0.15f * animatedIntensity),
                        Aurora.Mint.copy(alpha = 0.80f + 0.20f * animatedIntensity),
                        Aurora.Teal.copy(alpha = 0.88f),
                        Aurora.Deep.copy(alpha = 0.92f),
                    ),
                    center = lightCenter,
                    radius = coreRadius * 1.35f,
                ),
                radius = coreRadius,
                center = center,
            )
            // Specular highlight: small soft white kiss at the light point.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.35f + 0.25f * animatedIntensity),
                        Color.Transparent,
                    ),
                    center = lightCenter,
                    radius = coreRadius * 0.42f,
                ),
                radius = coreRadius * 0.42f,
                center = lightCenter,
            )
            // Inner rim: hairline where core meets halo.
            drawCircle(
                color = Aurora.Mint.copy(alpha = 0.35f + 0.3f * animatedStrength),
                radius = coreRadius,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
            // Phase ring track + sweep.
            val ringRadius = maxRadius * 0.86f
            val strokeWidth = 6.dp.toPx()
            val arcSize = Size(ringRadius * 2f, ringRadius * 2f)
            val topLeft = Offset(center.x - ringRadius, center.y - ringRadius)
            drawArc(
                color = Aurora.Hairline,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
            if (animatedProgress > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(Aurora.Teal, Aurora.Mint, Aurora.MintSoft, Aurora.Teal),
                        center = center,
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
            // Minute ticks outside the ring; lit mint up to phase progress.
            val tickOuter = maxRadius * 0.965f
            val tickInner = maxRadius * 0.925f
            val tickCount = 60
            for (i in 0 until tickCount) {
                val fraction = i.toFloat() / tickCount
                val angle = Math.toRadians(-90.0 + fraction * 360.0)
                val lit = fraction <= animatedProgress
                drawLine(
                    color = if (lit) {
                        Aurora.Mint.copy(alpha = 0.75f)
                    } else {
                        Aurora.Hairline
                    },
                    start = Offset(
                        center.x + (tickInner * cos(angle)).toFloat(),
                        center.y + (tickInner * sin(angle)).toFloat(),
                    ),
                    end = Offset(
                        center.x + (tickOuter * cos(angle)).toFloat(),
                        center.y + (tickOuter * sin(angle)).toFloat(),
                    ),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 48.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.headlineMedium,
                color = Aurora.Ink,
                textAlign = TextAlign.Center,
            )
            if (sublabel.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = Aurora.Ink.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    onAvatar: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(glassBrush(strong = false))
                    .border(width = 1.dp, brush = glassBorderBrush(), shape = CircleShape),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Aurora.TextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = Aurora.TextPrimary,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Aurora.TextMuted,
                )
            }
        }
        if (onAvatar != null) {
            // Explicit 48dp target; avatar sits in a mint-ringed glass disc.
            IconButton(
                onClick = onAvatar,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(glassBrush(strong = true))
                    .border(width = 1.dp, brush = glassBorderBrush(accent = true), shape = CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Filled.AccountCircle,
                    contentDescription = "Profile",
                    tint = Aurora.Mint,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
    }
}
