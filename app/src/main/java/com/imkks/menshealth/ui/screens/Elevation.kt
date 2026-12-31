package com.imkks.menshealth.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imkks.menshealth.ui.components.GlassCard
import com.imkks.menshealth.ui.components.entranceFadeRise
import com.imkks.menshealth.ui.theme.Aurora
import com.imkks.menshealth.ui.theme.AuroraMotion

/**
 * Shared elevation layer for the main screens: one rich moment per screen,
 * quiet chrome everywhere else. Everything here is presentation only —
 * callers pass real numbers; nothing here invents data.
 *
 * Motion respects the system "remove animations" setting
 * (ANIMATOR_DURATION_SCALE == 0) via ui/components/Motion.kt: entrances
 * and counters settle instantly. One motion system, token durations.
 */
@Composable
fun rememberReducedMotion(): Boolean =
    com.imkks.menshealth.ui.components.rememberReducedMotion()

/**
 * Gentle entrance, staggered by [index]. Thin wrapper over the one motion
 * system ([entranceFadeRise]: AuroraMotion.EnterMs, StaggerMs steps, 12dp
 * rise, Aurora easing, no-op under reduced motion) so existing call sites
 * keep their shape without a second set of values.
 */
@Composable
fun Entrance(
    index: Int = 0,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.entranceFadeRise(index = index)) { content() }
}

/**
 * Quiet context label above a hero: sentence case as written, Medium,
 * muted. Names the state ("Rest day", "Done for today") — no uppercase
 * tracked eyebrow template.
 */
@Composable
fun RitualEyebrow(
    text: String,
    color: Color = Aurora.TextMuted,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        letterSpacing = 0.2.sp,
        fontWeight = FontWeight.Medium,
    )
}

/** Number that counts up to its real value (instant under reduced motion). */
@Composable
fun AnimatedCount(
    value: Int,
    style: TextStyle,
    color: Color = Aurora.TextPrimary,
    suffix: String = "",
) {
    val reduced = rememberReducedMotion()
    val animated by animateIntAsState(
        targetValue = value,
        animationSpec = if (reduced) {
            snap()
        } else {
            tween(
                durationMillis = AuroraMotion.ProgressMs,
                easing = AuroraMotion.Easing,
            )
        },
        label = "animatedCount",
    )
    Text(text = "$animated$suffix", style = style, color = color)
}

/**
 * The ritual orb as a *record*, not decoration: core size and brightness
 * scale with the real strength [score] (0–100; null = no score yet, a dim
 * seed orb), and the ring sweep is exactly score/100. The number sits in
 * the centre so the visual never claims more than the data.
 */
@Composable
fun RitualOrb(
    score: Int?,
    label: String,
    sublabel: String,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp,
    contentDescription: String? = null,
) {
    val reduced = rememberReducedMotion()
    val fraction = ((score ?: 0).coerceIn(0, 100)) / 100f
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = if (reduced) {
            snap()
        } else {
            tween(
                durationMillis = AuroraMotion.ProgressMs,
                easing = AuroraMotion.Easing,
            )
        },
        label = "ritualOrbFraction",
    )
    Box(
        modifier = modifier
            .size(size)
            .clearAndSetSemantics {
                this.contentDescription = contentDescription
                    ?: (score?.let { "Strength score $it of 100. $label $sublabel" }
                        ?: "$label $sublabel")
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val maxRadius = this.size.minDimension / 2f
            // Halo: brighter as the score grows.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Aurora.Glow.copy(alpha = 0.20f + 0.16f * animatedFraction),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = maxRadius,
                ),
                radius = maxRadius,
                center = center,
            )
            // Core: a seed at score 0, filling the ring by score 100.
            val coreRadius = maxRadius * (0.58f + 0.14f * animatedFraction)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Aurora.Signal,
                        Aurora.Crimson,
                        Aurora.Ruby,
                        Aurora.OrbDeep,
                    ),
                    center = Offset(
                        center.x - coreRadius * 0.30f,
                        center.y - coreRadius * 0.38f,
                    ),
                    radius = coreRadius * 1.45f,
                ),
                radius = coreRadius,
                center = center,
            )
            listOf(0.72f, 0.82f).forEachIndexed { i, f ->
                drawCircle(
                    color = Aurora.Signal.copy(alpha = if (i == 0) 0.16f else 0.09f),
                    radius = maxRadius * f,
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.30f),
                        Color.Transparent,
                    ),
                    center = Offset(
                        center.x - coreRadius * 0.30f,
                        center.y - coreRadius * 0.38f,
                    ),
                    radius = coreRadius * 0.40f,
                ),
                radius = coreRadius * 0.40f,
                center = Offset(
                    center.x - coreRadius * 0.30f,
                    center.y - coreRadius * 0.38f,
                ),
            )
            // Score ring.
            val ringRadius = maxRadius * 0.88f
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
            if (animatedFraction > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(Aurora.Crimson, Aurora.Signal, Aurora.Crimson),
                        center = center,
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * animatedFraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 40.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.displayMedium,
                color = Aurora.OnAccent,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.SemiBold,
            )
            if (sublabel.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = Aurora.TextMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** One quiet proof line: a real fact, checked, never a claim. */
@Composable
fun ProofLine(text: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Aurora.GlassFill)
                .border(1.dp, Aurora.Hairline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = Aurora.TextMuted,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = Aurora.TextMuted,
        )
    }
}

/**
 * Quiet art tile: one flat raised surface + hairline + icon, the same on
 * every card. [seed] is kept for call-site compatibility; it no longer
 * picks a rotating gradient palette (decoration per card).
 */
@Composable
fun GradientArtTile(
    icon: ImageVector,
    seed: Int,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    iconSize: Dp = 24.dp,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Aurora.EmberSoft)
            .border(1.dp, Aurora.Hairline, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Aurora.TextPrimary,
            modifier = Modifier.size(iconSize),
        )
    }
}

/** Empty state with a face: icon medallion, honest copy, optional action. */
@Composable
fun EmptyMoment(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    GlassCard(modifier = modifier) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Aurora.GlassFill)
                    .border(1.dp, Aurora.Hairline, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Aurora.TextMuted,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = Aurora.TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = Aurora.TextMuted,
                textAlign = TextAlign.Center,
            )
            if (action != null) {
                Spacer(modifier = Modifier.height(16.dp))
                action()
            }
        }
    }
}
