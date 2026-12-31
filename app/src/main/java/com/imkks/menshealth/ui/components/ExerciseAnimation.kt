package com.imkks.menshealth.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.imkks.menshealth.ui.theme.Aurora
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Frame-cycling exercise animation: 8 static WebP frames under
 * `assets/<assetDir>/1.webp..8.webp`, decoded with BitmapFactory so it
 * works on minSdk 26 (AnimatedImageDrawable needs API 28).
 *
 * Sequence: enter the pose -> deepen the stretch -> hold max, then
 * ping-pong back. [paused] or reduced motion shows the max-stretch
 * frame (frame 8) statically. Frames render Fit inside the caller's
 * box on black, so portrait frames (garland/sumo) letterbox instead
 * of cropping the body.
 */
@Composable
fun ExerciseAnimationBox(
    assetDir: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    paused: Boolean = false,
    onError: () -> Unit = {},
) {
    val context = LocalContext.current
    val reducedMotion = rememberReducedMotion()
    var frames by remember(assetDir) { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var frameIndex by remember(assetDir) { mutableIntStateOf(0) }

    LaunchedEffect(assetDir) {
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                (1..FRAME_COUNT).map { i ->
                    context.assets.open("$assetDir/$i.webp").use { input ->
                        BitmapFactory.decodeStream(input)?.asImageBitmap()
                            ?: error("decode failed: $assetDir/$i.webp")
                    }
                }
            }.getOrNull()
        }
        if (decoded == null) onError() else frames = decoded
    }

    val still = paused || reducedMotion
    LaunchedEffect(frames, still) {
        if (frames.isEmpty()) return@LaunchedEffect
        if (still) {
            frameIndex = frames.lastIndex
            return@LaunchedEffect
        }
        // Ping-pong: 0..7 then 6..1, holding longest at max stretch.
        val sequence = (0 until FRAME_COUNT) + (FRAME_COUNT - 2 downTo 1)
        var step = 0
        while (true) {
            val index = sequence[step % sequence.size]
            frameIndex = index
            delay(FRAME_DELAYS_MS[index])
            step++
        }
    }

    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color.Black)
            .border(1.dp, Aurora.GlassBorder, shape)
            .semantics { this.contentDescription = contentDescription },
    ) {
        frames.getOrNull(frameIndex)?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private const val FRAME_COUNT = 8

/** Per-frame dwell: quick entry, slower deepen, long hold at max. */
private val FRAME_DELAYS_MS = longArrayOf(300, 300, 300, 400, 400, 400, 700, 900)
