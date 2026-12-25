package com.imkks.menshealth.ui.components

import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.imkks.menshealth.ui.theme.AuroraMotion
import kotlinx.coroutines.delay

/**
 * Aurora motion helpers. One easing curve ([AuroraMotion.Easing]), a few
 * durations, no looping/bouncy motion. Every helper honours reduced motion:
 * when the system animator duration scale is 0 (Settings > Accessibility /
 * Developer options "Animator duration scale: off", the platform signal
 * Android exposes for reduced motion), entrances render in place, presses
 * don't scale, and value animations snap.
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
 * Animate a float with the Aurora curve, snapping under reduced motion.
 * Use for progress, orb intensity, ring sweeps — values that explain change.
 */
@Composable
fun rememberAuroraFloat(
    target: Float,
    durationMillis: Int = AuroraMotion.StandardMs,
    label: String = "auroraFloat",
): Float {
    val reduced = rememberReducedMotion()
    val value by animateFloatAsState(
        targetValue = target,
        animationSpec = if (reduced) {
            snap()
        } else {
            tween(durationMillis = durationMillis, easing = AuroraMotion.Easing)
        },
        label = label,
    )
    return value
}

/**
 * Entrance: fade + [AuroraMotion.EntranceRiseDp] rise, staggered by [index]
 * (45ms steps, capped so long lists don't crawl). Apply to the screen's main
 * blocks in reading order — one entrance per screen, not every row flying in
 * from a different side. No-op under reduced motion.
 *
 * Usage: `GlassCard(modifier = Modifier.entranceFadeRise(index = 1)) { ... }`
 */
@Composable
fun Modifier.entranceFadeRise(index: Int = 0): Modifier {
    if (rememberReducedMotion()) return this
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val steps = index.coerceIn(0, AuroraMotion.MaxStaggerItems)
        if (steps > 0) delay(steps * AuroraMotion.StaggerMs.toLong())
        started = true
    }
    val progress by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(
            durationMillis = AuroraMotion.EnterMs,
            easing = AuroraMotion.Easing,
        ),
        label = "entranceFadeRise",
    )
    return this.graphicsLayer {
        alpha = progress
        translationY = (1f - progress) * AuroraMotion.EntranceRiseDp.dp.toPx()
    }
}

/**
 * Press feedback: scale to [pressedScale] while pressed. Pass the same
 * [interactionSource] to the clickable/Button so both observe one press:
 *
 * ```
 * val source = remember { MutableInteractionSource() }
 * Box(Modifier.pressScale(source).clickable(source, ripple()) { ... })
 * ```
 *
 * The built-in components (GlassCard, GlassChip, CTAs) already wire this.
 * No-op under reduced motion.
 */
@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = AuroraMotion.PressScale,
): Modifier {
    if (rememberReducedMotion()) return this
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = tween(
            durationMillis = AuroraMotion.PressMs,
            easing = AuroraMotion.Easing,
        ),
        label = "pressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
