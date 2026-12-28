package com.imkks.menshealth.media

import android.content.ComponentName
import android.os.Bundle
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.imkks.menshealth.content.PodcastItem
import com.imkks.menshealth.ui.components.AuroraCanvas
import com.imkks.menshealth.ui.components.GlassCard
import com.imkks.menshealth.ui.components.GlassChip
import com.imkks.menshealth.ui.components.PrimaryCta
import com.imkks.menshealth.ui.components.rememberBundledCover
import com.imkks.menshealth.ui.components.ScreenHeader
import com.imkks.menshealth.ui.theme.Aurora
import java.io.File
import java.util.Locale
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay

/**
 * Podcast player (Stitch batch3 03-podcast-player): bundled cover art
 * (aurora typography tile fallback),
 * scrub slider, ±15s, play/pause, speed cycle, sleep timer, up-next.
 *
 * Playback source, in order: [localFilePath] (a verified download) wins;
 * otherwise [streamUrl] streams. With neither — e.g. the placeholder
 * manifest before the Cloudflare publish — the screen shows an honest
 * unavailable state instead of fake playback.
 *
 * Ownership: PlaybackService owns the player; this screen connects with
 * a MediaController and releases only the controller on dispose, so
 * leaving the screen (or locking the phone) keeps audio playing with
 * lock-screen controls. Reopening adopts the loaded episode instead of
 * restarting it; speed and the sleep timer live in the service and are
 * synced back on connect. The placeholder/unavailable path above never
 * connects, so placeholder behaviour is unchanged.
 *
 * [onPosition] reports (positionSec, progress 0f..1f) throttled to ~1/sec
 * while playing, plus once on pause/dispose, for library resume state.
 * [onCompleted] fires once when playback reaches the end.
 */
@Composable
fun PodcastPlayerScreen(
    podcast: PodcastItem,
    localFilePath: String?,
    streamUrl: String?,
    manifestPlaceholder: Boolean,
    startPositionSec: Int,
    nextPodcast: PodcastItem?,
    onPosition: (Int, Float) -> Unit,
    onCompleted: () -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    val localFile = remember(localFilePath) {
        localFilePath?.takeIf { it.isNotBlank() }?.let { File(it) }
            ?.takeIf { it.isFile && it.length() > 0 }
    }
    val sourceUri: String? = when {
        localFile != null -> "file://${localFile.path}"
        !manifestPlaceholder && !streamUrl.isNullOrBlank() -> streamUrl
        else -> null
    }

    if (sourceUri == null) {
        PodcastUnavailable(podcast = podcast, placeholder = manifestPlaceholder, onBack = onBack)
        return
    }

    PodcastPlayerContent(
        podcast = podcast,
        sourceUri = sourceUri,
        downloaded = localFile != null,
        startPositionSec = startPositionSec,
        nextPodcast = nextPodcast,
        onPosition = onPosition,
        onCompleted = onCompleted,
        onBack = onBack,
        onNext = onNext,
    )
}

@Composable
private fun PodcastPlayerContent(
    podcast: PodcastItem,
    sourceUri: String,
    downloaded: Boolean,
    startPositionSec: Int,
    nextPodcast: PodcastItem?,
    onPosition: (Int, Float) -> Unit,
    onCompleted: () -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    val context = LocalContext.current
    val latestOnPosition by rememberUpdatedState(onPosition)
    val latestOnCompleted by rememberUpdatedState(onCompleted)

    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableIntStateOf(0) }
    var durationMs by remember {
        mutableIntStateOf((podcast.durationSec.coerceAtLeast(0)) * 1000)
    }
    var speedIndex by remember { mutableIntStateOf(1) } // 1.0x, synced from service
    var sleepMinutes by remember { mutableIntStateOf(0) } // 0 = off, -1 = end of episode
    var sleepRemainingSec by remember { mutableIntStateOf(0) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var connectFailed by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var completedFired by remember { mutableStateOf(false) }

    // Playback lives in PlaybackService; this screen is a MediaController
    // client. Leaving the screen releases the controller only — audio,
    // lock-screen controls, sleep timer and resume saving continue in
    // the service.
    var controller by remember { mutableStateOf<MediaController?>(null) }

    fun reportPosition() {
        val c = controller ?: return
        val posSec = (c.currentPosition / 1000L).toInt().coerceAtLeast(0)
        val dur = c.duration
        val progress = if (dur > 0) {
            (c.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        latestOnPosition(posSec, progress)
    }

    fun syncSleepTimer(c: MediaController) {
        val future = c.sendCustomCommand(
            SessionCommand(PlaybackService.COMMAND_GET_SLEEP_TIMER, Bundle.EMPTY),
            Bundle.EMPTY,
        )
        future.addListener(
            {
                try {
                    val extras = future.get().extras
                    sleepMinutes = extras.getInt(PlaybackService.EXTRA_SLEEP_MODE_MINUTES, 0)
                    sleepRemainingSec =
                        extras.getInt(PlaybackService.EXTRA_SLEEP_REMAINING_SEC, 0)
                } catch (e: Exception) {
                    // Sleep display is best-effort; service still enforces.
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    DisposableEffect(podcast.id, sourceUri) {
        val token = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java),
        )
        val future = MediaController.Builder(context, token).buildAsync()
        var disposed = false
        future.addListener(
            {
                try {
                    val connected = future.get()
                    if (disposed) connected.release() else controller = connected
                } catch (e: Exception) {
                    if (!disposed) connectFailed = true
                }
            },
            ContextCompat.getMainExecutor(context),
        )
        onDispose {
            disposed = true
            reportPosition()
            MediaController.releaseFuture(future)
            controller = null
        }
    }

    // On connect: adopt the episode if the service already has it loaded
    // (returning to the player mid-playback), replay it if it finished,
    // otherwise load it at the saved resume position. Opening the player
    // plays, as before.
    LaunchedEffect(controller) {
        val c = controller ?: return@LaunchedEffect
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing) {
                    reportPosition()
                    // The service may have paused us (sleep timer): sync
                    // the chip with its authoritative timer state.
                    syncSleepTimer(c)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (c.duration > 0) durationMs = c.duration.toInt()
                if (playbackState == Player.STATE_ENDED && !completedFired) {
                    completedFired = true
                    isPlaying = false
                    latestOnPosition(
                        (durationMs / 1000).coerceAtLeast(0),
                        1f,
                    )
                    latestOnCompleted()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isPlaying = false
                errorText = "Playback failed. Check your connection and try again."
            }
        }
        c.addListener(listener)
        try {
            val current = c.currentMediaItem
            when (
                PodcastPlaybackLogic.decideOnOpen(
                    currentMediaId = current?.mediaId,
                    currentUri = current?.localConfiguration?.uri?.toString(),
                    currentEnded = c.playbackState == Player.STATE_ENDED,
                    targetId = podcast.id,
                    targetUri = sourceUri,
                )
            ) {
                PodcastPlaybackLogic.OpenDecision.REPLACE -> {
                    completedFired = false
                    // New episode: service resets its sleep timer on the
                    // transition; mirror that locally instead of querying.
                    sleepMinutes = 0
                    sleepRemainingSec = 0
                    c.setMediaItem(
                        MediaItem.Builder()
                            .setMediaId(podcast.id)
                            .setUri(sourceUri)
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setTitle(podcast.title)
                                    .setArtist(podcast.category)
                                    .setAlbumTitle("Men's Health")
                                    .setIsPlayable(true)
                                    .build(),
                            )
                            .build(),
                    )
                    val startSec = PodcastPlaybackLogic.resolveStartPositionSec(
                        savedPositionSec = startPositionSec,
                        durationSec = podcast.durationSec,
                    )
                    if (startSec > 0) c.seekTo(startSec * 1000L)
                    c.prepare()
                    c.play()
                }
                PodcastPlaybackLogic.OpenDecision.ADOPT_REPLAY -> {
                    completedFired = false
                    c.seekTo(0L)
                    c.prepare()
                    c.play()
                    syncSleepTimer(c)
                }
                PodcastPlaybackLogic.OpenDecision.ADOPT -> {
                    if (!c.isPlaying) c.play()
                    syncSleepTimer(c)
                }
            }
            isPlaying = c.isPlaying
            positionMs = c.currentPosition.toInt().coerceAtLeast(0)
            if (c.duration > 0) durationMs = c.duration.toInt()
            speedIndex = PodcastPlaybackLogic.nearestSpeedIndex(c.playbackParameters.speed)
            awaitCancellation()
        } finally {
            c.removeListener(listener)
        }
    }

    // Position ticker: drives the slider/clock and throttled resume saves
    // while the screen is open. (The service also persists position in
    // the background, so leaving loses nothing.)
    LaunchedEffect(controller) {
        val c = controller ?: return@LaunchedEffect
        var ticks = 0
        while (true) {
            delay(250)
            if (!scrubbing) {
                positionMs = c.currentPosition.toInt().coerceAtLeast(0)
            }
            if (c.duration > 0) durationMs = c.duration.toInt()
            ticks++
            if (isPlaying && ticks % 4 == 0) reportPosition()
        }
    }

    // Sleep countdown is display-only here; PlaybackService enforces the
    // pause, including after this screen is left.
    LaunchedEffect(sleepMinutes, isPlaying) {
        if (sleepMinutes > 0 && isPlaying) {
            while (sleepRemainingSec > 0) {
                delay(1000)
                sleepRemainingSec -= 1
            }
        }
    }

    val safeDurationMs = durationMs.coerceAtLeast(1)
    val shownFraction = if (scrubbing) {
        scrubFraction
    } else {
        (positionMs.toFloat() / safeDurationMs.toFloat()).coerceIn(0f, 1f)
    }
    val shownPositionSec = (shownFraction * safeDurationMs / 1000f).toInt()

    AuroraCanvas {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ScreenHeader(
                title = "Now playing",
                subtitle = when {
                    connectFailed -> "Player unavailable"
                    controller == null -> "Connecting to player…"
                    downloaded -> "Downloaded · plays offline"
                    else -> "Streaming"
                },
                onBack = onBack,
            )

            CoverTile(podcast = podcast)

            Column {
                Text(
                    text = podcast.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Aurora.TextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = podcast.category,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Aurora.TextMuted,
                )
            }

            if (connectFailed) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Couldn't connect to the player. " +
                            "Go back and try again.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Aurora.TextPrimary,
                    )
                    Spacer(Modifier.height(12.dp))
                    PrimaryCta(
                        text = "Back",
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (errorText != null) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Aurora.TextPrimary,
                    )
                    Spacer(Modifier.height(12.dp))
                    PrimaryCta(
                        text = "Retry",
                        onClick = {
                            errorText = null
                            controller?.prepare()
                            controller?.play()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Scrub slider + clocks.
            Column {
                Slider(
                    value = shownFraction,
                    onValueChange = { fraction ->
                        scrubbing = true
                        scrubFraction = fraction.coerceIn(0f, 1f)
                    },
                    onValueChangeFinished = {
                        controller?.seekTo((scrubFraction * safeDurationMs).toLong())
                        positionMs = (scrubFraction * safeDurationMs).toInt()
                        scrubbing = false
                        reportPosition()
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = Aurora.Signal,
                        activeTrackColor = Aurora.Crimson,
                        inactiveTrackColor = Aurora.GlassBorder,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Seek" },
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = formatClockSec(shownPositionSec),
                        style = MaterialTheme.typography.labelMedium,
                        color = Aurora.TextMuted,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "-${formatClockSec(((safeDurationMs / 1000) - shownPositionSec).coerceAtLeast(0))}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Aurora.TextMuted,
                    )
                }
            }

            // Transport: -15s · play/pause · +15s. Skip amounts stay text
            // (exact, no glyph guessing); play/pause are real icons.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TransportTextButton(label = "-15s", description = "Back 15 seconds") {
                    val c = controller ?: return@TransportTextButton
                    c.seekTo((c.currentPosition - 15_000L).coerceAtLeast(0L))
                    positionMs = c.currentPosition.toInt().coerceAtLeast(0)
                    reportPosition()
                }
                Spacer(Modifier.width(20.dp))
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(Aurora.Crimson)
                        .clickable(role = Role.Button) {
                            val c = controller ?: return@clickable
                            if (c.isPlaying) c.pause() else c.play()
                        }
                        .semantics {
                            contentDescription = if (isPlaying) "Pause" else "Play"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isPlaying) {
                        Icon(
                            imageVector = Icons.Filled.Pause,
                            contentDescription = null,
                            tint = Aurora.OnAccent,
                            modifier = Modifier.size(38.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = Aurora.OnAccent,
                            modifier = Modifier.size(38.dp),
                        )
                    }
                }
                Spacer(Modifier.width(20.dp))
                TransportTextButton(label = "+15s", description = "Forward 15 seconds") {
                    val c = controller ?: return@TransportTextButton
                    val target = c.currentPosition + 15_000L
                    c.seekTo(
                        if (c.duration > 0) minOf(target, c.duration) else target,
                    )
                    positionMs = c.currentPosition.toInt().coerceAtLeast(0)
                    reportPosition()
                }
            }

            // Speed + sleep timer chips. Speed lives on the service
            // player (persists across screens); the sleep timer is set on
            // the service via custom command and enforced there.
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassChip(
                    text = "Speed ${PodcastPlaybackLogic.SPEED_LABELS[speedIndex]}",
                    selected = speedIndex != 1,
                ) {
                    speedIndex = (speedIndex + 1) % PodcastPlaybackLogic.SPEEDS.size
                    controller?.setPlaybackSpeed(PodcastPlaybackLogic.SPEEDS[speedIndex])
                }
                GlassChip(
                    text = when {
                        sleepMinutes == 0 -> "Sleep timer"
                        sleepMinutes < 0 -> "Sleep: end"
                        else -> "Sleep ${formatClockSec(sleepRemainingSec)}"
                    },
                    selected = sleepMinutes != 0,
                ) {
                    sleepMinutes = PodcastPlaybackLogic.nextSleepMode(sleepMinutes)
                    sleepRemainingSec = if (sleepMinutes > 0) sleepMinutes * 60 else 0
                    controller?.sendCustomCommand(
                        SessionCommand(
                            PlaybackService.COMMAND_SET_SLEEP_TIMER,
                            Bundle.EMPTY,
                        ),
                        Bundle().apply {
                            putInt(PlaybackService.EXTRA_SLEEP_MODE_MINUTES, sleepMinutes)
                        },
                    )
                }
            }
            if (sleepMinutes < 0) {
                Text(
                    text = "Playback stops at the end of this episode.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Aurora.TextMuted,
                )
            }

            if (nextPodcast != null) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Up next",
                        style = MaterialTheme.typography.labelLarge,
                        color = Aurora.Signal,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = nextPodcast.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Aurora.TextPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${nextPodcast.category} · ${formatClockSec(nextPodcast.durationSec)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Aurora.TextMuted,
                    )
                    Spacer(Modifier.height(14.dp))
                    PrimaryCta(
                        text = "Play next",
                        onClick = {
                            reportPosition()
                            onNext()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun PodcastUnavailable(
    podcast: PodcastItem,
    placeholder: Boolean,
    onBack: () -> Unit,
) {
    AuroraCanvas {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ScreenHeader(title = "Now playing", onBack = onBack)
            CoverTile(podcast = podcast)
            Text(
                text = podcast.title,
                style = MaterialTheme.typography.titleLarge,
                color = Aurora.TextPrimary,
            )
            GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
                Text(
                    text = "Not available yet",
                    style = MaterialTheme.typography.titleMedium,
                    color = Aurora.TextPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (placeholder) {
                        "The library server isn't configured yet, so this episode " +
                            "can't stream or download. It will play here once the " +
                            "library is published — nothing is wrong with your phone."
                    } else {
                        "This episode isn't downloaded and no stream is available " +
                            "right now. Download it from Downloads & storage, then " +
                            "it will play here offline."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Aurora.TextMuted,
                )
                Spacer(Modifier.height(16.dp))
                PrimaryCta(
                    text = "Back",
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Episode cover: the real bundled WebP art (assets/media/covers/podcasts/,
 * via [rememberBundledCover]) full-bleed with a bottom scrim carrying
 * category/title/duration. While it loads or if the asset is missing,
 * the aurora typography tile shows instead — never a blank box.
 */
@Composable
private fun CoverTile(podcast: PodcastItem) {
    val cover by rememberBundledCover(podcast.coverPath)
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp)
            .clip(shape)
            .background(Aurora.EmberDeep)
            .border(1.dp, Aurora.GlassBorder, shape),
        contentAlignment = Alignment.BottomStart,
    ) {
        val bitmap = cover
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "${podcast.title} cover",
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
            )
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Aurora.Obsidian.copy(alpha = 0.82f)),
                            startY = 110f,
                        ),
                    ),
            )
        }
        Column(Modifier.padding(24.dp)) {
            Text(
                text = podcast.category.uppercase(Locale.US),
                style = MaterialTheme.typography.labelMedium,
                color = Aurora.Signal,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = podcast.title,
                style = MaterialTheme.typography.headlineSmall,
                color = Aurora.TextPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = formatClockSec(podcast.durationSec),
                style = MaterialTheme.typography.labelMedium,
                color = if (bitmap != null) {
                    Aurora.TextPrimary.copy(alpha = 0.85f)
                } else {
                    Aurora.TextMuted
                },
            )
        }
    }
}

@Composable
private fun TransportTextButton(
    label: String,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(60.dp)
            .clip(CircleShape)
            .background(Aurora.GlassFill)
            .border(1.dp, Aurora.GlassBorder, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = Aurora.TextPrimary,
            textAlign = TextAlign.Center,
        )
    }
}

private fun formatClockSec(totalSec: Int): String {
    val sec = totalSec.coerceAtLeast(0)
    return if (sec >= 3600) {
        String.format(Locale.US, "%d:%02d:%02d", sec / 3600, (sec % 3600) / 60, sec % 60)
    } else {
        String.format(Locale.US, "%d:%02d", sec / 60, sec % 60)
    }
}
