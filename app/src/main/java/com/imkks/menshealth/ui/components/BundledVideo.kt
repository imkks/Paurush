package com.imkks.menshealth.ui.components

import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.imkks.menshealth.ui.theme.Aurora

/**
 * Muted, looping bundled MP4 player backed by a SurfaceView + MediaPlayer
 * opening directly from APK assets (`assets.openFd(assetPath)`).
 *
 * Switching [assetPath] tears down and recreates the player cleanly.
 * Honours both [paused] and the host lifecycle (pauses on ON_PAUSE, resumes
 * on ON_RESUME when not paused). Any open/decode failure invokes [onError]
 * so callers can fall back to the LivingOrb without disrupting the screen.
 */
@Composable
fun BundledVideoBox(
    assetPath: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    paused: Boolean = false,
    onError: () -> Unit = {},
) {
    key(assetPath) {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        val playerRef = remember { arrayOfNulls<MediaPlayer>(1) }
        var prepared by remember { mutableStateOf(false) }
        val latestPaused by rememberUpdatedState(paused)
        val latestOnError by rememberUpdatedState(onError)

        fun releasePlayer() {
            prepared = false
            val player = playerRef[0] ?: return
            playerRef[0] = null
            try {
                if (player.isPlaying) player.pause()
            } catch (_: Exception) {
            }
            try {
                player.release()
            } catch (_: Exception) {
            }
        }

        LaunchedEffect(paused, prepared) {
            val player = playerRef[0] ?: return@LaunchedEffect
            if (!prepared) return@LaunchedEffect
            try {
                if (paused) {
                    if (player.isPlaying) player.pause()
                } else {
                    if (!player.isPlaying) player.start()
                }
            } catch (_: Exception) {
            }
        }

        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> try {
                        if (playerRef[0]?.isPlaying == true) playerRef[0]?.pause()
                    } catch (_: Exception) {
                    }
                    Lifecycle.Event.ON_RESUME -> try {
                        if (prepared && !latestPaused && playerRef[0]?.isPlaying == false) {
                            playerRef[0]?.start()
                        }
                    } catch (_: Exception) {
                    }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                releasePlayer()
            }
        }

        val shape = RoundedCornerShape(20.dp)
        Box(
            modifier = modifier
                .clip(shape)
                .background(Aurora.EmberDeep)
                .border(1.dp, Aurora.GlassBorder, shape)
                .semantics { this.contentDescription = contentDescription },
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                if (playerRef[0] != null) return
                                try {
                                    val player = MediaPlayer()
                                    playerRef[0] = player
                                    context.assets.openFd(assetPath).use { fd ->
                                        player.setDataSource(
                                            fd.fileDescriptor,
                                            fd.startOffset,
                                            fd.length,
                                        )
                                    }
                                    player.setSurface(holder.surface)
                                    player.isLooping = true
                                    player.setVolume(0f, 0f)
                                    player.setOnPreparedListener { mp ->
                                        prepared = true
                                        if (!latestPaused) {
                                            mp.start()
                                        } else {
                                            // Render frame 0 so paused view isn't blank.
                                            mp.seekTo(1)
                                        }
                                    }
                                    player.setOnErrorListener { _, _, _ ->
                                        releasePlayer()
                                        latestOnError()
                                        true
                                    }
                                    player.prepareAsync()
                                } catch (_: Exception) {
                                    releasePlayer()
                                    latestOnError()
                                }
                            }

                            override fun surfaceChanged(
                                holder: SurfaceHolder,
                                format: Int,
                                width: Int,
                                height: Int,
                            ) = Unit

                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                releasePlayer()
                            }
                        })
                    }
                },
            )
        }
    }
}
