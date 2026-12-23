package com.imkks.menshealth.media

import kotlin.math.abs

/**
 * Pure, Android-free decisions for background podcast playback, extracted
 * so they are unit-tested without a device. [PlaybackService] owns the
 * player and the sleep timer; [PodcastPlayerScreen] connects to it with a
 * MediaController and applies these decisions when it (re)opens.
 */
object PodcastPlaybackLogic {

    /** Playback speeds offered by the player UI, in cycle order. */
    val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
    val SPEED_LABELS = listOf("0.75×", "1×", "1.25×", "1.5×", "2×")

    enum class OpenDecision {
        /** Same episode already loaded in the service: adopt it as-is. */
        ADOPT,

        /** Same episode loaded but finished: replay from the start. */
        ADOPT_REPLAY,

        /** Different (or no) episode loaded: load the requested one. */
        REPLACE,
    }

    /**
     * What opening the player for [targetId]/[targetUri] should do given
     * what the service currently has loaded. URI must match too: the same
     * episode could be loaded from a stream and later opened from a fresh
     * download (or vice versa), and the local file should win.
     */
    fun decideOnOpen(
        currentMediaId: String?,
        currentUri: String?,
        currentEnded: Boolean,
        targetId: String,
        targetUri: String,
    ): OpenDecision = when {
        currentMediaId != targetId || currentUri != targetUri -> OpenDecision.REPLACE
        currentEnded -> OpenDecision.ADOPT_REPLAY
        else -> OpenDecision.ADOPT
    }

    /**
     * Where a freshly loaded episode should start. A saved position at
     * (or effectively at) the end means the episode was completed, so
     * replay from 0 instead of opening onto the final seconds and
     * instantly ending — the old in-screen player seeked to the saved
     * position unconditionally.
     */
    fun resolveStartPositionSec(savedPositionSec: Int, durationSec: Int): Int = when {
        savedPositionSec <= 0 -> 0
        durationSec > 0 && savedPositionSec >= durationSec - END_MARGIN_SEC -> 0
        else -> savedPositionSec
    }

    private const val END_MARGIN_SEC = 5

    /** Index into [SPEEDS] nearest to the service player's current speed. */
    fun nearestSpeedIndex(speed: Float): Int =
        SPEEDS.indices.minByOrNull { abs(SPEEDS[it] - speed) } ?: 1

    /**
     * Next sleep-timer mode in the UI cycle: off -> 10 -> 20 -> 30 ->
     * end of episode (-1) -> off. Same cycle as the old in-screen timer.
     */
    fun nextSleepMode(currentModeMinutes: Int): Int = when (currentModeMinutes) {
        0 -> 10
        10 -> 20
        20 -> 30
        30 -> SleepTimerState.MODE_END_OF_EPISODE
        else -> 0
    }
}

/**
 * Sleep timer state, owned by [PlaybackService] so it keeps working after
 * the player screen is left (the old timer was a LaunchedEffect in the
 * screen and died with it).
 *
 * Modes: 0 = off, -1 = end of episode, >0 = minutes. The minutes
 * countdown only runs while audio is actually playing — pausing the
 * episode pauses the countdown, matching the old in-screen behaviour.
 */
class SleepTimerState {

    var modeMinutes: Int = 0
        private set
    var remainingMs: Long = 0L
        private set

    val isActive: Boolean get() = modeMinutes != 0
    val remainingSec: Int get() = ((remainingMs + 999L) / 1000L).toInt().coerceAtLeast(0)

    fun set(modeMinutes: Int) {
        this.modeMinutes = modeMinutes
        remainingMs = if (modeMinutes > 0) modeMinutes * 60_000L else 0L
    }

    fun clear() = set(0)

    /**
     * Advance the countdown by [deltaMs] of wall time. Returns true when
     * the timer expires and playback should pause. End-of-episode mode
     * never expires here: the episode ending is itself the stop, and the
     * service clears the timer then.
     */
    fun tick(deltaMs: Long, isPlaying: Boolean): Boolean {
        if (modeMinutes <= 0 || !isPlaying || deltaMs <= 0L) return false
        remainingMs -= deltaMs
        if (remainingMs > 0L) return false
        clear()
        return true
    }

    companion object {
        const val MODE_END_OF_EPISODE = -1
    }
}
