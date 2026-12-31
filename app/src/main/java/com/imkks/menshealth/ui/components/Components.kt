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
import androidx.compose.foundation.layout.wrapContentHeight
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
 * Aurora canvas: obsidian base, one static top aurora bloom and an edge
 * vignette so cards sit in depth instead of on a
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
            .background(Aurora.Obsidian),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Base vertical wash: deep ember at top fading to ink.
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Aurora.EmberDeep, Aurora.ObsidianRaised, Aurora.Obsidian),
                    startY = 0f,
                    endY = size.height * 0.75f,
                ),
            )
            // One top aurora bloom (crimson) — the light source everything
            // sits under. Deliberately the only bloom: the orb/terrain
            // moment must stay brighter than the chrome.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Aurora.Glow.copy(alpha = 0.10f * glow),
                        Aurora.Glow.copy(alpha = 0.03f * glow),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.0f),
                    radius = size.width * 0.95f,
                ),
                radius = size.width * 0.95f,
                center = Offset(size.width * 0.5f, size.height * 0.0f),
            )
            // Vignette: edges fall back to ink, centre keeps the light.
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Aurora.Obsidian.copy(alpha = 0.4f)),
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
        listOf(Aurora.Signal.copy(alpha = 0.45f), Aurora.HairlineAccent, Aurora.Hairline)
    } else {
        // Specular top edge .20 fading to .06 sides / .03 bottom.
        listOf(
            Color.White.copy(alpha = 0.20f),
            Color.White.copy(alpha = 0.06f),
            Color.White.copy(alpha = 0.03f),
        )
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
                        Color.White.copy(alpha = 0.20f),
                        Color.Transparent,
                    ),
                ),
            ),
    )
}

/**
 * Translucent glass card: aurora shows through a top-light gradient fill,
 * gradient hairline edge, top highlight line, soft neutral shadow.
 * Clickable cards get press-scale + signal ripple. [accent] swaps the edge to
 * signal for the one selected/hero-adjacent card on a screen — not every card.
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
    var cardModifier = modifier.shadow(
        elevation = if (strong) AuroraElevation.Hero else AuroraElevation.Card,
        shape = shape,
        clip = false,
        ambientColor = Color.Black.copy(alpha = 0.55f),
        spotColor = Color.Black.copy(alpha = 0.55f),
    )
    if (onClick != null) cardModifier = cardModifier.pressScale(interactionSource)
    cardModifier = cardModifier
        .clip(shape)
        .background(glassBrush(strong))
        .border(width = 1.dp, brush = glassBorderBrush(accent), shape = shape)
    if (onClick != null) {
        cardModifier = cardModifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(color = Color.White.copy(alpha = 0.12f)),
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
 * Glass chip. Selected = crimson-to-signal tone shift (one accent family) with a
 * check (or [icon]) and ink label; unselected = quiet glass. 48dp target.
 */
@Composable
fun GlassChip(
    text: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    // onClick stays last: existing call sites use trailing-lambda syntax.
    // Null = quiet meta pill: no button role, ripple, or press feedback,
    // so TalkBack never announces a dead control.
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(AuroraRadius.Pill)
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(if (onClick != null) Modifier.pressScale(interactionSource) else Modifier)
            .clip(shape)
            .background(
                if (selected) {
                    Brush.verticalGradient(listOf(Aurora.Crimson, Aurora.Crimson))
                } else {
                    glassBrush(strong = false)
                },
            )
            .then(
                if (selected) {
                    Modifier
                } else {
                    Modifier.border(1.dp, glassBorderBrush(), shape)
                },
            )
            .then(
                if (onClick != null) {
                    Modifier
                        .semantics {
                            role = Role.Button
                            this.selected = selected
                        }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(color = Color.White.copy(alpha = 0.12f)),
                            onClick = onClick,
                        )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val glyph = icon
        if (glyph != null) {
            Icon(
                imageVector = glyph,
                contentDescription = null,
                tint = if (selected) Aurora.OnAccent else Aurora.TextMuted,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Aurora.OnAccent else Aurora.TextPrimary,
        )
    }
}

/** Primary CTA: solid crimson, signal hairline, soft elevation, press-scale. */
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
    Box(modifier = modifier) {
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .then(
                if (enabled) {
                    Modifier.shadow(
                        elevation = AuroraElevation.Cta,
                        shape = RoundedCornerShape(AuroraRadius.Cta),
                        clip = false,
                        ambientColor = Aurora.Glow.copy(alpha = 0.55f),
                        spotColor = Aurora.Glow.copy(alpha = 0.55f),
                    )
                } else {
                    Modifier
                },
            )
            .pressScale(interactionSource),
        shape = RoundedCornerShape(AuroraRadius.Cta),
        colors = ButtonDefaults.buttonColors(
            containerColor = Aurora.Crimson,
            contentColor = Aurora.OnAccent,
            disabledContainerColor = Aurora.GlassFill,
            disabledContentColor = Aurora.TextMuted,
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = AuroraElevation.Cta,
            pressedElevation = 2.dp,
            disabledElevation = 0.dp,
        ),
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
            style = MaterialTheme.typography.labelLarge,
        )
    }
    if (enabled) {
        // Top inset highlight along the pill's upper edge.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 28.dp)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.35f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
    }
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
            .height(52.dp)
            .pressScale(interactionSource),
        shape = RoundedCornerShape(AuroraRadius.Cta),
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
                tint = Aurora.TextMuted,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/**
 * Streak + freeze pill. Amber is used here and nowhere else (streak flame);
 * the freeze snowflake stays neutral. Real flame/snowflake glyphs come from
 * material-icons-extended.
 */
@Composable
fun StreakPill(streak: Int, freezes: Int, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(AuroraRadius.Pill)
    Row(
        modifier = modifier
            .clip(shape)
            .background(Aurora.GlassFill)
            .border(width = 1.dp, color = Aurora.Hairline, shape = shape)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clearAndSetSemantics {
                contentDescription =
                    "$streak day streak, $freezes ${if (freezes == 1) "freeze" else "freezes"} available"
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.LocalFireDepartment,
            contentDescription = null,
            tint = Aurora.TextMuted,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "$streak",
            style = MaterialTheme.typography.titleMedium,
            color = Aurora.TextPrimary,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Icon(
            imageVector = Icons.Filled.AcUnit,
            contentDescription = null,
            tint = Aurora.TextMuted,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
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
 * Section header: signal tick + title (+ optional subtitle / quiet action).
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
                color = Aurora.TextPrimary,
                modifier = Modifier
                    // 48dp minimum touch target (was ~36dp of text+padding);
                    // wrapContentHeight keeps the label optically centred.
                    .heightIn(min = 48.dp)
                    .wrapContentHeight(Alignment.CenterVertically)
                    .pressScale(interactionSource)
                    .clip(RoundedCornerShape(AuroraRadius.Sm))
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(color = Color.White.copy(alpha = 0.12f)),
                        role = Role.Button,
                        onClick = onAction,
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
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
    /** Optional big tabular timer under the phase label (Player). */
    timer: String? = null,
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
            .clearAndSetSemantics {
                this.contentDescription = contentDescription
                    ?: listOf(label, timer.orEmpty(), sublabel)
                        .filter { it.isNotBlank() }.joinToString(" ")
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f
            val presence = 0.88f + 0.12f * animatedStrength
            // Hero-local aurora, centred on the orb.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Aurora.Glow.copy(
                            alpha = (0.22f + 0.14f * animatedIntensity) *
                                (0.7f + 0.5f * animatedStrength),
                        ),
                        Aurora.Crimson.copy(alpha = 0.10f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = maxRadius,
                ),
                radius = maxRadius,
                center = center,
            )
            val coreRadius = maxRadius * presence *
                (0.54f + 0.13f * animatedIntensity + 0.05f * animatedStrength)
            // Static ripple rings (still under reduced motion by design).
            listOf(0.72f, 0.82f).forEachIndexed { i, f ->
                drawCircle(
                    color = Aurora.Signal.copy(alpha = if (i == 0) 0.16f else 0.09f),
                    radius = maxRadius * f,
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            val lightCenter = Offset(
                center.x - coreRadius * 0.30f,
                center.y - coreRadius * 0.38f,
            )
            // Deep-red glass core (Stitch inversion): saturated centre,
            // ruby falloff, near-black red edge. White text sits on this.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Aurora.Signal,
                        Aurora.Crimson,
                        Aurora.Ruby,
                        Aurora.OrbDeep,
                    ),
                    center = lightCenter,
                    radius = coreRadius * 1.45f,
                ),
                radius = coreRadius,
                center = center,
            )
            // Specular kiss at the light point.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.28f + 0.18f * animatedIntensity),
                        Color.Transparent,
                    ),
                    center = lightCenter,
                    radius = coreRadius * 0.40f,
                ),
                radius = coreRadius * 0.40f,
                center = lightCenter,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = coreRadius,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
            // Phase ring: thin 3.5dp, no tick marks.
            val ringRadius = maxRadius * 0.90f
            val strokeWidth = 3.5.dp.toPx()
            val arcSize = Size(ringRadius * 2f, ringRadius * 2f)
            val topLeft = Offset(center.x - ringRadius, center.y - ringRadius)
            drawArc(
                color = Aurora.Signal.copy(alpha = 0.18f),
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
                        colors = listOf(Aurora.Crimson, Aurora.Signal, Aurora.Ember, Aurora.Crimson),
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
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 40.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.headlineMedium,
                color = Aurora.OnAccent,
                textAlign = TextAlign.Center,
            )
            if (timer != null) {
                Text(
                    text = timer,
                    style = MaterialTheme.typography.displayMedium,
                    color = Aurora.OnAccent,
                    textAlign = TextAlign.Center,
                )
            }
            if (sublabel.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Aurora.TextMuted,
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
                    modifier = Modifier.size(24.dp),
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
            // Explicit 48dp target; avatar sits in a signal-ringed glass disc.
            IconButton(
                onClick = onAvatar,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(glassBrush(strong = false))
                    .border(width = 1.dp, brush = glassBorderBrush(), shape = CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Filled.AccountCircle,
                    contentDescription = "Profile",
                    tint = Aurora.TextMuted,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
