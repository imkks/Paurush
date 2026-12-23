package com.imkks.menshealth.media

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.imkks.menshealth.MainActivity
import com.imkks.menshealth.MensHealthApp
import com.imkks.menshealth.domain.LibraryItemState
import com.imkks.menshealth.domain.LibraryLogic
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Background podcast playback (Media3): owns the ExoPlayer + MediaSession
 * so audio keeps playing with the screen off / after leaving the player,
 * with lock-screen and notification controls from the media session.
 * [PodcastPlayerScreen] is now just a MediaController client of this
 * service; disposing the screen releases the controller, not playback.
 *
 * The service also owns the things that must survive the screen:
 *  - resume position: persisted to the library state every few seconds
 *    while playing, and on pause/end, keyed by mediaId (= podcast id).
 *    Same write semantics as AppNav's onPosition (merged progress,
 *    completed at >=95%, saved flag preserved), so the two writers agree.
 *  - sleep timer: set/queried by the UI through custom session commands,
 *    enforced here even with the UI gone. Reset when the episode changes.
 *  - speed: lives on the player, so it persists across screens/episodes
 *    until changed; the UI adopts the current speed when it reconnects.
 *
 * Placeholder honesty is unchanged: this service only ever plays a URI
 * the UI resolved (verified download or real stream). It invents no
 * media, and with the placeholder manifest the UI never connects.
 *
 * Not provided: lock-screen "next episode". The next episode's playable
 * URI (download vs stream) is resolved in AppNav per episode, so the
 * service has no honest queue to advance into; in-app "Play next" is
 * preserved and replaces the loaded item through the controller.
 */
@OptIn(markerClass = [UnstableApi::class])
@SuppressLint("UnsafeOptInUsageError") // Media3 unstable APIs, opted in above
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var persistJob: Job? = null
    private var sleepJob: Job? = null
    private val sleepTimer = SleepTimerState()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                startPersistLoop()
            } else {
                persistJob?.cancel()
                persistPosition()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                // End-of-episode sleep mode stops here by definition.
                sleepTimer.clear()
                sleepJob?.cancel()
                persistPosition()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // A sleep timer belongs to the episode it was set on.
            sleepTimer.clear()
            sleepJob?.cancel()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            // Keep CPU/network awake for screen-off streaming; uses the
            // WAKE_LOCK permission. ExoPlayer releases it when paused.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            // Lock-screen / headset seek jumps match the in-app ±15s.
            .setSeekBackIncrementMs(SEEK_INCREMENT_MS)
            .setSeekForwardIncrementMs(SEEK_INCREMENT_MS)
            .build()
        player.addListener(playerListener)

        val sessionActivity = PendingIntent.getActivity(
            this,
            REQUEST_SESSION_ACTIVITY,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .setCallback(sessionCallback)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    // onTaskRemoved: MediaSessionService default is already right — keep
    // playing in the background if playback is ongoing, stop if paused.

    override fun onDestroy() {
        persistJob?.cancel()
        sleepJob?.cancel()
        mediaSession?.run {
            player.removeListener(playerListener)
            player.release()
            release()
        }
        mediaSession = null
        scope.cancel()
        super.onDestroy()
    }

    // -- Sleep timer custom commands ---------------------------------------

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val defaultResult = super.onConnect(session, controller)
            val sessionCommands = defaultResult.availableSessionCommands.buildUpon()
                .add(SessionCommand(COMMAND_SET_SLEEP_TIMER, Bundle.EMPTY))
                .add(SessionCommand(COMMAND_GET_SLEEP_TIMER, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            return when (customCommand.customAction) {
                COMMAND_SET_SLEEP_TIMER -> {
                    setSleepTimer(args.getInt(EXTRA_SLEEP_MODE_MINUTES, 0))
                    Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS, sleepTimerExtras()),
                    )
                }
                COMMAND_GET_SLEEP_TIMER -> Futures.immediateFuture(
                    SessionResult(SessionResult.RESULT_SUCCESS, sleepTimerExtras()),
                )
                else -> Futures.immediateFuture(
                    SessionResult(SessionError.ERROR_NOT_SUPPORTED),
                )
            }
        }
    }

    private fun sleepTimerExtras(): Bundle = Bundle().apply {
        putInt(EXTRA_SLEEP_MODE_MINUTES, sleepTimer.modeMinutes)
        putInt(EXTRA_SLEEP_REMAINING_SEC, sleepTimer.remainingSec)
    }

    private fun setSleepTimer(modeMinutes: Int) {
        sleepTimer.set(modeMinutes)
        sleepJob?.cancel()
        if (modeMinutes <= 0) return
        sleepJob = scope.launch {
            var lastTickMs = System.currentTimeMillis()
            while (isActive && sleepTimer.isActive) {
                delay(SLEEP_TICK_MS)
                val now = System.currentTimeMillis()
                val deltaMs = now - lastTickMs
                lastTickMs = now
                val player = mediaSession?.player ?: break
                if (sleepTimer.tick(deltaMs, player.isPlaying)) {
                    player.pause()
                    break
                }
            }
        }
    }

    // -- Resume-position persistence ----------------------------------------

    private fun startPersistLoop() {
        persistJob?.cancel()
        persistJob = scope.launch {
            while (isActive) {
                delay(PERSIST_INTERVAL_MS)
                persistPosition()
            }
        }
    }

    /**
     * Save (position, progress) for the loaded episode. Read-modify-write
     * so the saved flag and merged progress survive; identical semantics
     * to AppNav's onPosition handler.
     */
    private fun persistPosition() {
        val player = mediaSession?.player ?: return
        val mediaId = player.currentMediaItem?.mediaId?.takeIf { it.isNotBlank() } ?: return
        val durationMs = player.duration
        if (durationMs <= 0L) return
        val positionMs = player.currentPosition.coerceIn(0L, durationMs)
        val positionSec = (positionMs / 1000L).toInt()
        val fraction = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        val repository = (application as MensHealthApp).repository
        scope.launch {
            runCatching {
                val existing = repository.libraryState.first()[mediaId]
                repository.saveLibraryState(
                    LibraryItemState(
                        itemId = mediaId,
                        itemType = "podcast",
                        saved = existing?.saved ?: false,
                        progress = LibraryLogic.mergedProgress(
                            existing?.progress ?: 0f,
                            fraction,
                        ),
                        positionSec = positionSec,
                        completed = fraction >= COMPLETED_FRACTION,
                        updatedEpochDay = LocalDate.now().toEpochDay(),
                    ),
                )
            }
        }
    }

    companion object {
        const val COMMAND_SET_SLEEP_TIMER = "com.imkks.menshealth.media.SET_SLEEP_TIMER"
        const val COMMAND_GET_SLEEP_TIMER = "com.imkks.menshealth.media.GET_SLEEP_TIMER"
        const val EXTRA_SLEEP_MODE_MINUTES = "sleepModeMinutes"
        const val EXTRA_SLEEP_REMAINING_SEC = "sleepRemainingSec"

        private const val REQUEST_SESSION_ACTIVITY = 4301
        private const val SEEK_INCREMENT_MS = 15_000L
        private const val PERSIST_INTERVAL_MS = 5_000L
        private const val SLEEP_TICK_MS = 1_000L
        private const val COMPLETED_FRACTION = 0.95f
    }
}
