package com.imkks.menshealth.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.imkks.menshealth.ui.theme.Aurora

/**
 * Aurora canvas: ink-navy base with static radial aurora blooms (top + hero).
 * Static gradients are intentional — no backdrop blur / Haze. The translucent
 * glass fills below let the aurora show through, which reads as glass at
 * near-zero GPU cost, works on every API level (no API 31 blur fallback
 * needed), and avoids scrolling-list blur jank. Live blur was budgeted in the
 * design notes only for hero/nav/player controls; V1 ships the static
 * fallback everywhere for consistency and performance.
 */
@Composable
fun AuroraCanvas(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Aurora.Ink),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Base vertical wash: deep navy-teal at top fading to ink.
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Aurora.Deep, Aurora.Ink),
                    startY = 0f,
                    endY = size.height * 0.7f,
                ),
            )
            // Top aurora bloom (teal).
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Aurora.Teal.copy(alpha = 0.45f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.02f),
                    radius = size.width * 0.95f,
                ),
                radius = size.width * 0.95f,
                center = Offset(size.width * 0.85f, size.height * 0.02f),
            )
            // Hero bloom (mint), upper-left behind the first card.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Aurora.Mint.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(size.width * 0.1f, size.height * 0.34f),
                    radius = size.width * 0.8f,
                ),
                radius = size.width * 0.8f,
                center = Offset(size.width * 0.1f, size.height * 0.34f),
            )
            // Faint lower bloom so lower cards are not flat dark.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Aurora.Teal.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.9f, size.height * 0.85f),
                    radius = size.width * 0.75f,
                ),
                radius = size.width * 0.75f,
                center = Offset(size.width * 0.9f, size.height * 0.85f),
            )
        }
        content()
    }
}

/** Translucent glass card: aurora shows through, 1dp highlight edge, 26dp radius. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    var cardModifier = modifier
        .shadow(elevation = 10.dp, shape = shape, clip = false)
        .clip(shape)
        .background(if (strong) Aurora.GlassStrongFill else Aurora.GlassFill)
        .border(width = 1.dp, color = Aurora.GlassBorder, shape = shape)
    if (onClick != null) {
        cardModifier = cardModifier.clickable(role = Role.Button, onClick = onClick)
    }
    Column(
        modifier = cardModifier.padding(20.dp),
        content = content,
    )
}

@Composable
fun GlassChip(
    text: String,
    selected: Boolean = false,
    onClick: () -> Unit = {},
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            // 48dp minimum touch target (a11y); label stays centred.
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) Aurora.Teal else Aurora.GlassFill)
            .border(
                width = 1.dp,
                color = if (selected) Aurora.Mint else Aurora.GlassBorder,
                shape = shape,
            )
            .semantics {
                role = Role.Button
                this.selected = selected
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Aurora.Ink else Aurora.TextPrimary,
        )
    }
}

@Composable
fun PrimaryCta(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        // 56dp height: comfortably above the 48dp minimum touch target.
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = Aurora.Teal,
            contentColor = Aurora.Ink,
            disabledContainerColor = Aurora.GlassFill,
            disabledContentColor = Aurora.TextMuted,
        ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * Streak + freeze pill. Amber is used here and nowhere else (streak flame).
 * material-icons-core has no flame icon, so a star stands in — do not pull
 * in the extended icon set for one glyph.
 */
@Composable
fun StreakPill(streak: Int, freezes: Int) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(Aurora.GlassFill)
            .border(width = 1.dp, color = Aurora.GlassBorder, shape = shape)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .clearAndSetSemantics {
                contentDescription =
                    "$streak day streak, $freezes ${if (freezes == 1) "freeze" else "freezes"} available"
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = null,
            tint = Aurora.Amber,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "$streak",
            style = MaterialTheme.typography.titleMedium,
            color = Aurora.TextPrimary,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(Aurora.Mint),
        )
        Spacer(modifier = Modifier.width(6.dp))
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
) {
    val safeTotal = total.coerceAtLeast(1)
    val fraction = (done.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(durationMillis = 600),
        label = "weekRing",
    )
    Box(
        modifier = modifier
            .size(72.dp)
            .clearAndSetSemantics { contentDescription = "$done of $total days this week" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 8.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = Aurora.GlassBorder,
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
                        colors = listOf(Aurora.Teal, Aurora.Mint, Aurora.Teal),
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
        Text(
            text = "$done/$total",
            style = MaterialTheme.typography.titleMedium,
            color = Aurora.TextPrimary,
        )
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = Aurora.TextPrimary,
    )
}

/**
 * Living Orb (Player V2): radial-gradient core + halo + phase ring.
 * [intensity] 0..1 drives scale/core brightness (squeeze vs relax);
 * [phaseProgress] 0..1 drives the ring sweep.
 *
 * No blur/Haze: gradients + scale animation give the depth the design needs
 * at near-zero cost and on every API level; backdrop blur would add a
 * dependency and scrolling/player jank risk for no visual gain here.
 * Motion is a gentle animateFloatAsState tween (no infinite animation), so
 * it stays calm; callers honouring reduced-motion can pass a steady
 * intensity and the orb simply holds still.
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
) {
    val animatedIntensity by animateFloatAsState(
        targetValue = intensity.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450),
        label = "orbIntensity",
    )
    val animatedProgress by animateFloatAsState(
        targetValue = phaseProgress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 300),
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
            // Halo.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Aurora.Teal.copy(alpha = 0.35f + 0.25f * animatedIntensity),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = maxRadius,
                ),
                radius = maxRadius,
                center = center,
            )
            // Core: bright mint centre fading to deep teal edge; grows with intensity.
            val coreRadius = maxRadius * (0.52f + 0.16f * animatedIntensity)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Aurora.Mint.copy(alpha = 0.75f + 0.25f * animatedIntensity),
                        Aurora.Teal.copy(alpha = 0.85f),
                        Aurora.Deep.copy(alpha = 0.9f),
                    ),
                    center = center,
                    radius = coreRadius,
                ),
                radius = coreRadius,
                center = center,
            )
            // Phase ring.
            val ringRadius = maxRadius * 0.86f
            val strokeWidth = 6.dp.toPx()
            val arcSize = Size(ringRadius * 2f, ringRadius * 2f)
            val topLeft = Offset(center.x - ringRadius, center.y - ringRadius)
            drawArc(
                color = Aurora.GlassBorder,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
            if (animatedProgress > 0f) {
                drawArc(
                    color = Aurora.Mint,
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
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Aurora.TextPrimary,
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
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
            // Explicit 48dp target around the 36dp avatar glyph.
            IconButton(onClick = onAvatar, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Filled.AccountCircle,
                    contentDescription = "Profile",
                    tint = Aurora.Mint,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
    }
}
