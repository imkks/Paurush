package com.imkks.menshealth

import com.imkks.menshealth.media.PodcastPlaybackLogic
import com.imkks.menshealth.media.SleepTimerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastPlaybackLogicTest {

    @Test
    fun decideOnOpen_adoptsSameEpisodeSameUri() {
        assertEquals(
            PodcastPlaybackLogic.OpenDecision.ADOPT,
            PodcastPlaybackLogic.decideOnOpen(
                currentMediaId = "ep1",
                currentUri = "file:///a.mp3",
                currentEnded = false,
                targetId = "ep1",
                targetUri = "file:///a.mp3",
            ),
        )
    }

    @Test
    fun decideOnOpen_replaysFinishedEpisode() {
        assertEquals(
            PodcastPlaybackLogic.OpenDecision.ADOPT_REPLAY,
            PodcastPlaybackLogic.decideOnOpen(
                currentMediaId = "ep1",
                currentUri = "file:///a.mp3",
                currentEnded = true,
                targetId = "ep1",
                targetUri = "file:///a.mp3",
            ),
        )
    }

    @Test
    fun decideOnOpen_replacesDifferentEpisodeOrSource() {
        // Different episode (Play next / picking another).
        assertEquals(
            PodcastPlaybackLogic.OpenDecision.REPLACE,
            PodcastPlaybackLogic.decideOnOpen(
                currentMediaId = "ep1",
                currentUri = "file:///a.mp3",
                currentEnded = false,
                targetId = "ep2",
                targetUri = "file:///b.mp3",
            ),
        )
        // Same episode, but now downloaded: local file wins over stream.
        assertEquals(
            PodcastPlaybackLogic.OpenDecision.REPLACE,
            PodcastPlaybackLogic.decideOnOpen(
                currentMediaId = "ep1",
                currentUri = "https://example.com/a.mp3",
                currentEnded = false,
                targetId = "ep1",
                targetUri = "file:///a.mp3",
            ),
        )
        // Nothing loaded yet.
        assertEquals(
            PodcastPlaybackLogic.OpenDecision.REPLACE,
            PodcastPlaybackLogic.decideOnOpen(
                currentMediaId = null,
                currentUri = null,
                currentEnded = false,
                targetId = "ep1",
                targetUri = "file:///a.mp3",
            ),
        )
    }

    @Test
    fun resolveStartPosition_resumesMidEpisodeReplaysCompleted() {
        assertEquals(0, PodcastPlaybackLogic.resolveStartPositionSec(0, 1800))
        assertEquals(600, PodcastPlaybackLogic.resolveStartPositionSec(600, 1800))
        // At/near the end = completed: replay from the start.
        assertEquals(0, PodcastPlaybackLogic.resolveStartPositionSec(1800, 1800))
        assertEquals(0, PodcastPlaybackLogic.resolveStartPositionSec(1797, 1800))
        // Unknown duration: trust the saved position.
        assertEquals(600, PodcastPlaybackLogic.resolveStartPositionSec(600, 0))
    }

    @Test
    fun nearestSpeedIndex_snapsToOfferedSpeeds() {
        assertEquals(1, PodcastPlaybackLogic.nearestSpeedIndex(1f))
        assertEquals(3, PodcastPlaybackLogic.nearestSpeedIndex(1.5f))
        assertEquals(0, PodcastPlaybackLogic.nearestSpeedIndex(0.8f))
        assertEquals(4, PodcastPlaybackLogic.nearestSpeedIndex(2.5f))
    }

    @Test
    fun nextSleepMode_cyclesOffMinutesEndOff() {
        assertEquals(10, PodcastPlaybackLogic.nextSleepMode(0))
        assertEquals(20, PodcastPlaybackLogic.nextSleepMode(10))
        assertEquals(30, PodcastPlaybackLogic.nextSleepMode(20))
        assertEquals(-1, PodcastPlaybackLogic.nextSleepMode(30))
        assertEquals(0, PodcastPlaybackLogic.nextSleepMode(-1))
    }

    @Test
    fun sleepTimer_countsDownOnlyWhilePlaying() {
        val timer = SleepTimerState()
        timer.set(10)
        assertTrue(timer.isActive)
        assertEquals(600, timer.remainingSec)
        // Paused playback pauses the countdown.
        assertFalse(timer.tick(60_000, isPlaying = false))
        assertEquals(600, timer.remainingSec)
        assertFalse(timer.tick(59_000, isPlaying = true))
        assertEquals(541, timer.remainingSec)
    }

    @Test
    fun sleepTimer_expiresOnceAndClears() {
        val timer = SleepTimerState()
        timer.set(10)
        assertFalse(timer.tick(599_000, isPlaying = true))
        assertTrue(timer.tick(1_000, isPlaying = true))
        assertFalse(timer.isActive)
        assertEquals(0, timer.modeMinutes)
        // No second expiry.
        assertFalse(timer.tick(60_000, isPlaying = true))
    }

    @Test
    fun sleepTimer_endOfEpisodeNeverExpiresByTime() {
        val timer = SleepTimerState()
        timer.set(SleepTimerState.MODE_END_OF_EPISODE)
        assertTrue(timer.isActive)
        assertFalse(timer.tick(3_600_000, isPlaying = true))
        assertTrue(timer.isActive)
        timer.clear()
        assertFalse(timer.isActive)
    }
}
