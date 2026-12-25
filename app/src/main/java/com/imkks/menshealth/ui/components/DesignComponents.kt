package com.imkks.menshealth.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.imkks.menshealth.ui.theme.Aurora
import com.imkks.menshealth.ui.theme.AuroraElevation
import com.imkks.menshealth.ui.theme.AuroraMotion
import com.imkks.menshealth.ui.theme.AuroraRadius
import com.imkks.menshealth.ui.theme.AuroraSpacing

/**
 * Richer building blocks for the screen lane, all on the Aurora tokens:
 * hero card, progress ring/bar, section header, empty state, stat tile,
 * glass list row, icon badge/button, tag pill, segmented control, divider.
 * Drive every value from real data; missing data gets [EmptyState], never
 * invented numbers.
 */

/**
 * The one rich moment on a screen: hero glass with its own aurora bloom
 * clipped inside, mint edge, deeper shadow. Use once per screen at most.
 */
@Composable
fun HeroCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = AuroraSpacing.HeroPadding,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(AuroraRadius.Hero)
    val interactionSource = remember { MutableInteractionSource() }
    var heroModifier = modifier.shadow(
        elevation = AuroraElevation.Hero,
        shape = shape,
        clip = false,
        ambientColor = Aurora.Ink,
        spotColor = Aurora.Teal.copy(alpha = 0.35f),
    )
    if (onClick != null) heroModifier = heroModifier.pressScale(interactionSource)
    heroModifier = heroModifier
        .clip(shape)
        .background(glassBrush(strong = true))
        .border(width = 1.dp, brush = glassBorderBrush(accent = true), shape = shape)
    if (onClick != null) {
        heroModifier = heroModifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(color = Aurora.Mint),
            role = Role.Button,
            onClick = onClick,
        )
    }
    Box(modifier = heroModifier) {
        // Aurora bloom living inside the hero, top-right light source.
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Aurora.Mint.copy(alpha = 0.34f),
                        Aurora.Teal.copy(alpha = 0.14f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.88f, size.height * 0.05f),
                    radius = size.width * 0.75f,
                ),
                radius = size.width * 0.75f,
                center = Offset(size.width * 0.88f, size.height * 0.05f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Aurora.Teal.copy(alpha = 0.20f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.05f, size.height * 1.0f),
                    radius = size.width * 0.65f,
                ),
                radius = size.width * 0.65f,
                center = Offset(size.width * 0.05f, size.height * 1.0f),
            )
        }
        GlassTopHighlight(horizontalInset = 36.dp)
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

/**
 * Progress ring: hairline track, teal-to-mint sweep with rounded caps and a
 * soft end-cap glow dot, animated on the Aurora curve (snaps under reduced
 * motion). [label]/[sublabel] centre inside; pass real values only.
 */
@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    strokeWidth: Dp = 10.dp,
    label: String? = null,
    sublabel: String? = null,
    contentDescription: String? = null,
) {
    val fraction = progress.coerceIn(0f, 1f)
    val animated = rememberAuroraFloat(
        target = fraction,
        durationMillis = AuroraMotion.ProgressMs,
        label = "progressRing",
    )
    Box(
        modifier = modifier
            .size(size)
            .clearAndSetSemantics {
                this.contentDescription = contentDescription
                    ?: label?.let { "$it, ${(fraction * 100).toInt()} percent" }
                    ?: "${(fraction * 100).toInt()} percent"
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // `size` param (Dp) shadows DrawScope.size — capture px size first.
            val canvasSize = this.size
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(canvasSize.width - stroke, canvasSize.height - stroke)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = Aurora.Hairline,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            if (animated > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(Aurora.Teal, Aurora.Mint, Aurora.MintSoft, Aurora.Teal),
                        center = center,
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * animated,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                // End-cap glow dot at the sweep head.
                val angle = Math.toRadians(-90.0 + 360.0 * animated)
                val radius = (canvasSize.minDimension - stroke) / 2f
                val head = Offset(
                    center.x + (radius * kotlin.math.cos(angle)).toFloat(),
                    center.y + (radius * kotlin.math.sin(angle)).toFloat(),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Aurora.MintSoft.copy(alpha = 0.85f),
                            Color.Transparent,
                        ),
                        center = head,
                        radius = stroke * 1.1f,
                    ),
                    radius = stroke * 1.1f,
                    center = head,
                )
            }
        }
        if (label != null || sublabel != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (label != null) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        color = Aurora.TextPrimary,
                        textAlign = TextAlign.Center,
                    )
                }
                if (sublabel != null) {
                    Text(
                        text = sublabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = Aurora.TextMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Linear aurora progress: hairline track, teal-to-mint fill, rounded caps. */
@Composable
fun AuroraProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    contentDescription: String? = null,
) {
    val fraction = progress.coerceIn(0f, 1f)
    val animated = rememberAuroraFloat(
        target = fraction,
        durationMillis = AuroraMotion.ProgressMs,
        label = "auroraProgressBar",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(AuroraRadius.Pill))
            .background(Aurora.GlassFillFaint)
            .border(1.dp, Aurora.Hairline, RoundedCornerShape(AuroraRadius.Pill))
            .clearAndSetSemantics {
                this.contentDescription = contentDescription
                    ?: "${(fraction * 100).toInt()} percent"
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
            },
    ) {
        if (animated > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated)
                    .height(height)
                    .clip(RoundedCornerShape(AuroraRadius.Pill))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Aurora.Teal, Aurora.Mint),
                        ),
                    ),
            )
        }
    }
}

/** Canonical section header (same rendering as [SectionTitle]). */
@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) = SectionTitle(
    text = title,
    subtitle = subtitle,
    actionLabel = actionLabel,
    onAction = onAction,
    modifier = modifier,
)

/** Glass disc holding one icon — row leading glyphs, empty states, tiles. */
@Composable
fun IconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = Aurora.Mint,
    size: Dp = 44.dp,
    accent: Boolean = false,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(glassBrush(strong = accent))
            .border(
                width = 1.dp,
                brush = glassBorderBrush(accent = accent),
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

/** 48dp glass icon button with press-scale. */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Aurora.TextPrimary,
    selected: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(48.dp)
            .pressScale(interactionSource)
            .clip(CircleShape)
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
                shape = CircleShape,
            )
            .semantics {
                role = Role.Button
                this.selected = selected
                this.contentDescription = contentDescription
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = Aurora.Mint),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) Aurora.Ink else tint,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** Quiet non-interactive pill for meta (duration, level, category). */
@Composable
fun TagPill(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color = Aurora.Mint,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(AuroraRadius.Pill))
            .background(Aurora.GlassFillFaint)
            .border(1.dp, Aurora.Hairline, RoundedCornerShape(AuroraRadius.Pill))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = Aurora.TextMuted,
        )
    }
}

/**
 * Designed empty state: icon in a glass disc, plain title, one honest line
 * of body, optional single action. No invented data, no hype copy.
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AuroraSpacing.Xl, vertical = AuroraSpacing.Xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconBadge(icon = icon, size = 72.dp, accent = true)
        Spacer(modifier = Modifier.height(AuroraSpacing.Md))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = Aurora.TextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(AuroraSpacing.Xs))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = Aurora.TextMuted,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(AuroraSpacing.Lg))
            PrimaryCta(text = actionLabel, onClick = onAction)
        }
    }
}

/**
 * Stat tile: label, one big tabular figure, quiet caption. The number is
 * the design — no sparkline or icon filler unless [icon] means something.
 */
@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    icon: ImageVector? = null,
    accent: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    GlassCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = AuroraSpacing.Md,
        cornerRadius = AuroraRadius.Lg,
        accent = accent,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                IconBadge(icon = icon, size = 32.dp, accent = accent)
                Spacer(modifier = Modifier.width(AuroraSpacing.Xs))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Aurora.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(AuroraSpacing.Xs))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = Aurora.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!caption.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = Aurora.TextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Glass list row: leading icon badge, title/subtitle, trailing value and/or
 * chevron. One row height rhythm across lists; press-scale when clickable.
 */
@Composable
fun GlassListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = Aurora.Mint,
    trailingText: String? = null,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = AuroraSpacing.Md,
        cornerRadius = AuroraRadius.Lg,
    ) {
        Row(
            modifier = Modifier.heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                IconBadge(icon = icon, tint = iconTint)
                Spacer(modifier = Modifier.width(AuroraSpacing.Sm))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Aurora.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Aurora.TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailingText != null) {
                Spacer(modifier = Modifier.width(AuroraSpacing.Sm))
                Text(
                    text = trailingText,
                    style = MaterialTheme.typography.titleMedium,
                    color = Aurora.Mint,
                )
            }
            if (showChevron) {
                Spacer(modifier = Modifier.width(AuroraSpacing.Xxs))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Aurora.TextFaint,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/**
 * Segmented control in a glass trough: selected segment is the teal pill,
 * colour animates on the Aurora curve. For 2-4 short options.
 */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(AuroraRadius.Pill)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Aurora.GlassFillFaint)
            .border(width = 1.dp, brush = glassBorderBrush(), shape = shape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            val container by animateColorAsState(
                targetValue = if (selected) Aurora.Teal else Color.Transparent,
                animationSpec = tween(
                    durationMillis = AuroraMotion.StandardMs,
                    easing = AuroraMotion.Easing,
                ),
                label = "segmentContainer",
            )
            val content by animateColorAsState(
                targetValue = if (selected) Aurora.Ink else Aurora.TextMuted,
                animationSpec = tween(
                    durationMillis = AuroraMotion.StandardMs,
                    easing = AuroraMotion.Easing,
                ),
                label = "segmentContent",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(shape)
                    .background(container)
                    .semantics {
                        role = Role.Button
                        this.selected = selected
                    }
                    .clickable(
                        indication = ripple(color = Aurora.Mint),
                        interactionSource = remember { MutableInteractionSource() },
                    ) { onSelect(index) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option,
                    style = MaterialTheme.typography.labelLarge,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Hairline divider that fades at both edges instead of cutting the glass. */
@Composable
fun AuroraDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Aurora.HairlineStrong,
                        Color.Transparent,
                    ),
                ),
            ),
    )
}
