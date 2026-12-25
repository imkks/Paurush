package com.imkks.menshealth.ui.screens

import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imkks.menshealth.ui.components.GlassCard
import com.imkks.menshealth.ui.theme.Aurora
import kotlinx.coroutines.delay

/**
 * Shared elevation layer for the main screens: one rich moment per screen,
 * quiet chrome everywhere else. Everything here is presentation only —
 * callers pass real numbers; nothing here invents data.
 *
 * Motion respects the system "remove animations" setting
 * (ANIMATOR_DURATION_SCALE == 0): entrances and counters settle instantly.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

/**
 * Gentle entrance: fade + 14dp rise, staggered by [index]. Reduced motion
 * (or a re-composition after the first pass) shows content immediately.
 */
@Composable
fun Entrance(
    index: Int = 0,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduced = rememberReducedMotion()
    var shown by remember { mutableStateOf(reduced) }
    LaunchedEffect(Unit) {
        if (!reduced) {
            delay((index.coerceIn(0, 6) * 70).toLong())
            shown = true
        }
    }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduced) 0 else 520),
        label = "entrance",
    )
    Box(
        modifier = modifier
            .alpha(progress)
            .graphicsLayer { translationY = (1f - progress) * 14.dp.toPx() },
    ) { content() }
}

/** Letter-spaced mint eyebrow — the quiet label above every hero. */
@Composable
fun RitualEyebrow(text: String, color: Color = Aurora.Mint) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = color,
        letterSpacing = 2.sp,
        fontWeight = FontWeight.Bold,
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
        animationSpec = tween(durationMillis = if (reduced) 0 else 900),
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
        animationSpec = tween(durationMillis = if (reduced) 0 else 1100),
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
                        Aurora.Teal.copy(alpha = 0.22f + 0.38f * animatedFraction),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = maxRadius,
                ),
                radius = maxRadius,
                center = center,
            )
            // Core: a seed at score 0, filling the ring by score 100.
            val coreRadius = maxRadius * (0.42f + 0.34f * animatedFraction)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Aurora.Mint.copy(alpha = 0.55f + 0.45f * animatedFraction),
                        Aurora.Teal.copy(alpha = 0.85f),
                        Aurora.Deep.copy(alpha = 0.92f),
                    ),
                    center = center,
                    radius = coreRadius,
                ),
                radius = coreRadius,
                center = center,
            )
            // Score ring.
            val ringRadius = maxRadius * 0.88f
            val strokeWidth = 7.dp.toPx()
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
            if (animatedFraction > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(Aurora.Teal, Aurora.Mint, Aurora.Teal),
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
                style = MaterialTheme.typography.displaySmall,
                color = Aurora.Ink,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold,
            )
            if (sublabel.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = Aurora.Ink.copy(alpha = 0.78f),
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
                .size(22.dp)
                .clip(CircleShape)
                .background(Aurora.Teal.copy(alpha = 0.25f))
                .border(1.dp, Aurora.Teal.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = Aurora.Mint,
                modifier = Modifier.size(14.dp),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = Aurora.TextMuted,
        )
    }
}

/** Gradient art tile with iconography — cover art without stock imagery. */
@Composable
fun GradientArtTile(
    icon: ImageVector,
    seed: Int,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    iconSize: Dp = 28.dp,
) {
    val palettes = listOf(
        Aurora.Teal to Aurora.Deep,
        Aurora.Mint to Aurora.Teal,
        Color(0xFF0E7490) to Aurora.Ink,
        Aurora.Deep to Aurora.Teal,
        Color(0xFF134E4A) to Aurora.Teal,
    )
    val (start, end) = palettes[(seed and Int.MAX_VALUE) % palettes.size]
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .border(1.dp, Aurora.GlassBorder, shape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(start.copy(alpha = 0.9f), end.copy(alpha = 0.95f)),
                    start = Offset(0f, size.height),
                    end = Offset(size.width, 0f),
                ),
            )
            // Aurora bloom so tiles feel lit, not flat.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Aurora.Mint.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(size.width * 0.78f, size.height * 0.2f),
                    radius = size.width * 0.75f,
                ),
                radius = size.width * 0.75f,
                center = Offset(size.width * 0.78f, size.height * 0.2f),
            )
            // Horizon arc — the "terrain" line shared with the journey path.
            drawArc(
                color = Aurora.Mint.copy(alpha = 0.35f),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(-size.width * 0.25f, size.height * 0.55f),
                size = Size(size.width * 1.5f, size.height * 0.9f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
            )
        }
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
                    .background(Aurora.Teal.copy(alpha = 0.18f))
                    .border(1.dp, Aurora.Teal.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Aurora.Mint,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = Aurora.TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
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
