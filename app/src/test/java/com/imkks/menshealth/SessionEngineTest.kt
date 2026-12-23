package com.imkks.menshealth

import com.imkks.menshealth.domain.CueMode
import com.imkks.menshealth.domain.Phase
import com.imkks.menshealth.domain.Prescription
import com.imkks.menshealth.domain.SessionType
import com.imkks.menshealth.session.PauseReason
import com.imkks.menshealth.session.SessionConfig
import com.imkks.menshealth.session.SessionEvent
import com.imkks.menshealth.session.SessionStateMachine
import com.imkks.menshealth.session.SessionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionEngineTest {

    // 4s squeeze / 4s relax x 2 reps, 1 set, no flicks = 16s total.
    private val prescription = Prescription(
        level = 1, name = "Foundation", holdSec = 4, relaxSec = 4,
        reps = 2, sets = 1, quickFlicks = 0,
    )

    private fun machine(
        quickSeconds: Int? = null,
        p: Prescription = prescription,
        // Legacy phase tests run without the countdown; get-ready has
        // its own tests below with the production default.
        getReadySeconds: Int = 0,
    ) = SessionStateMachine(
        SessionConfig(
            runId = 123_456L,
            prescription = p,
            quickSeconds = quickSeconds,
            cueMode = CueMode.VIBRATION,
            getReadySeconds = getReadySeconds,
        ),
    )

    @Test
    fun start_cuesOpeningSqueezeOnce() {
        val m = machine()
        assertEquals(
            listOf(SessionEvent.PhaseStarted(0, Phase.SQUEEZE, 4)),
            m.start(),
        )
        assertTrue(m.start().isEmpty())
        val snap = m.snapshot()
        assertEquals(SessionStatus.RUNNING, snap.status)
        assertEquals(Phase.SQUEEZE, snap.phase)
        assertEquals(4, snap.secondsLeft)
        assertEquals(16, snap.timeLeftSec)
        assertEquals(2, snap.totalSqueezes)
    }

    @Test
    fun advance_walksPhasesAndCountsSqueezes() {
        val m = machine()
        m.start()
        // 4s: first squeeze done, relax begins.
        var events = m.advance(4_000)
        assertEquals(listOf(SessionEvent.PhaseStarted(1, Phase.RELAX, 4)), events)
        assertEquals(1, m.squeezesDone)
        assertEquals(4, m.longestHoldSec)
        // Mid-relax snapshot: ceil seconds, smooth progress.
        m.advance(1_500)
        val snap = m.snapshot()
        assertEquals(3, snap.secondsLeft) // 2.5s left -> ceil 3
        assertEquals(5, snap.elapsedSec)
        assertEquals(11, snap.timeLeftSec) // 10.5s -> ceil 11
        // Run to the end.
        events = m.advance(60_000)
        assertTrue(events.last() is SessionEvent.Completed)
        assertEquals(SessionStatus.FINISHED, m.status)
        // Overshoot is capped: elapsed is exactly the session length.
        assertEquals(16_000L, m.elapsedMs)
    }

    @Test
    fun advance_delayedTickCatchesUpAcrossPhases() {
        val m = machine()
        m.start()
        // One 9s tick crosses squeeze+relax into the second squeeze.
        val events = m.advance(9_000)
        assertEquals(
            listOf(
                SessionEvent.PhaseStarted(1, Phase.RELAX, 4),
                SessionEvent.PhaseStarted(2, Phase.SQUEEZE, 4),
            ),
            events,
        )
        assertEquals(1, m.squeezesDone)
        assertEquals(3, m.snapshot().secondsLeft)
    }

    @Test
    fun pauseResume_preservesExactPhasePosition() {
        val m = machine()
        m.start()
        m.advance(2_500) // 1.5s left in the squeeze
        assertTrue(m.pause(PauseReason.USER))
        // Time passing while paused changes nothing.
        assertTrue(m.advance(30_000).isEmpty())
        assertEquals(1_500L, m.phaseRemainingMs)
        assertEquals(2, m.snapshot().secondsLeft)
        assertTrue(m.resume())
        m.advance(1_500)
        assertEquals(Phase.RELAX, m.snapshot().phase)
        assertEquals(1, m.squeezesDone)
        assertEquals(4_000L, m.elapsedMs)
    }

    @Test
    fun userPauseWhileAutoPaused_blocksAutoResume() {
        val m = machine()
        m.start()
        assertTrue(m.pause(PauseReason.CALL, autoResume = true))
        assertTrue(m.autoResumeEligible)
        // User presses pause during the call: deliberate hold now.
        assertTrue(m.pause(PauseReason.USER))
        assertEquals(PauseReason.USER, m.pauseReason)
        assertFalse(m.autoResumeEligible)
        assertFalse(m.resumeIfAutoPaused())
        assertEquals(SessionStatus.PAUSED, m.status)
        // Manual resume still works.
        assertTrue(m.resume())
    }

    @Test
    fun completedOutcome_recordMatchesOldPlayerSemantics() {
        val m = machine()
        m.start()
        m.advance(16_000)
        val outcome = m.completedOutcome(epochDay = 20_000L)!!
        assertFalse(outcome.discarded)
        val record = outcome.record!!
        assertEquals(123_456L, record.id) // runId doubles as row id
        assertEquals(20_000L, record.epochDay)
        assertEquals(SessionType.KEGEL, record.type)
        assertEquals(2, record.squeezes)
        assertEquals(4, record.longestHoldSec)
        assertEquals(16, record.durationSec)
        assertTrue(record.completed)
        assertNull(record.endReason)
    }

    @Test
    fun endEarly_recordCountsPartialHoldAndReason() {
        val m = machine()
        m.start()
        m.advance(4_000) // squeeze 1 done
        m.advance(4_000) // relax done
        m.advance(2_700) // 2.7s into squeeze 2
        val outcome = m.end("Too hard", epochDay = 20_000L, discardIfBarelyStarted = false)!!
        val record = outcome.record!!
        assertFalse(record.completed)
        assertEquals("Too hard", record.endReason)
        assertEquals(1, record.squeezes)
        assertEquals(4, record.longestHoldSec) // max(completed 4, partial 2)
        assertEquals(10, record.durationSec) // floor(10.7)
        assertEquals(SessionStatus.ENDED, m.status)
        // Terminal: further commands are no-ops.
        assertNull(m.end("No time", 20_000L, discardIfBarelyStarted = false))
        assertNull(m.discard())
    }

    @Test
    fun endFromNotification_barelyStartedDiscards() {
        val m = machine()
        m.start()
        m.advance(3_000) // no squeeze completed, under 5s
        val outcome = m.end(
            "Just stopping", epochDay = 20_000L, discardIfBarelyStarted = true,
        )!!
        assertTrue(outcome.discarded)
        assertNull(outcome.record)
        assertEquals(SessionStatus.DISCARDED, m.status)
    }

    @Test
    fun endFromNotification_afterProgressSaves() {
        val m = machine()
        m.start()
        m.advance(4_000) // one squeeze done
        val outcome = m.end(
            "Just stopping", epochDay = 20_000L, discardIfBarelyStarted = true,
        )!!
        assertFalse(outcome.discarded)
        assertEquals(1, outcome.record!!.squeezes)
    }

    @Test
    fun endFromPicker_barelyStartedStillSaves() {
        val m = machine()
        m.start()
        m.advance(2_000)
        val outcome = m.end("No time", epochDay = 20_000L, discardIfBarelyStarted = false)!!
        assertFalse(outcome.discarded)
        assertEquals(0, outcome.record!!.squeezes)
        assertEquals(2, outcome.record!!.longestHoldSec) // partial hold
        assertEquals(2, outcome.record!!.durationSec)
    }

    @Test
    fun discard_neverSaves() {
        val m = machine()
        m.start()
        m.advance(9_000)
        val outcome = m.discard()!!
        assertTrue(outcome.discarded)
        assertNull(outcome.record)
    }

    @Test
    fun quick60_typeAndScaledReps() {
        val m = machine(quickSeconds = 60)
        // 8s cycle: 60s budget would fit 7 reps but prescription caps at 2.
        assertEquals(2, m.totalSqueezes)
        m.start()
        m.advance(16_000)
        val record = m.completedOutcome(epochDay = 20_000L)!!.record!!
        assertEquals(SessionType.QUICK_60, record.type)
        assertEquals("60s quick session", m.config.title)
    }

    @Test
    fun flicksAndRest_countedInTotalSqueezes() {
        val p = Prescription(
            level = 3, name = "Build", holdSec = 2, relaxSec = 2,
            reps = 1, sets = 2, quickFlicks = 3,
        )
        val m = machine(p = p)
        // 2 main squeezes + 3 flicks; rest between sets included in time.
        assertEquals(5, m.totalSqueezes)
        m.start()
        m.advance(1_000_000)
        assertEquals(SessionStatus.FINISHED, m.status)
        assertEquals(5, m.squeezesDone)
        // 2 sets x 4s + 10s set rest + 5s rest before flicks + 3 flicks x 2s.
        assertEquals(29_000L, m.elapsedMs)
        val record = m.completedOutcome(epochDay = 1L)!!.record!!
        assertEquals(5, record.squeezes)
        assertEquals(2, record.longestHoldSec)
    }

    // -- Get-ready countdown ------------------------------------------------

    @Test
    fun getReady_countsDownBeforeFirstSqueezeAndIsNotTrainingTime() {
        val m = machine(getReadySeconds = 3)
        assertEquals(listOf(SessionEvent.GetReadyStarted), m.start())
        var snap = m.snapshot()
        assertEquals(Phase.GET_READY, snap.phase)
        assertTrue(snap.isGetReady)
        assertEquals(3, snap.secondsLeft)
        assertEquals(19, snap.timeLeftSec) // 3 get-ready + 16 training
        assertEquals(0, snap.elapsedSec)

        // 2s in: still getting ready, no squeezes, no elapsed training.
        assertTrue(m.advance(2_000).isEmpty())
        snap = m.snapshot()
        assertEquals(Phase.GET_READY, snap.phase)
        assertEquals(1, snap.secondsLeft)
        assertEquals(0L, m.elapsedMs)

        // Crossing into training emits the first squeeze exactly once.
        val events = m.advance(1_000)
        assertEquals(
            listOf(SessionEvent.PhaseStarted(0, Phase.SQUEEZE, 4)),
            events,
        )
        assertEquals(Phase.SQUEEZE, m.snapshot().phase)
        assertEquals(0L, m.elapsedMs)

        // Whole session: recorded duration excludes the countdown.
        m.advance(16_000)
        val record = m.completedOutcome(epochDay = 20_000L)!!.record!!
        assertEquals(16, record.durationSec)
        assertEquals(2, record.squeezes)
    }

    @Test
    fun getReady_delayedTickCatchesUpIntoTraining() {
        val m = machine(getReadySeconds = 3)
        m.start()
        // One 8s tick: 3 get-ready + 4 squeeze + 1 relax.
        val events = m.advance(8_000)
        assertEquals(
            listOf(
                SessionEvent.PhaseStarted(0, Phase.SQUEEZE, 4),
                SessionEvent.PhaseStarted(1, Phase.RELAX, 4),
            ),
            events,
        )
        assertEquals(1, m.squeezesDone)
        assertEquals(5_000L, m.elapsedMs)
    }

    @Test
    fun getReady_skipStartsImmediately() {
        val m = machine(getReadySeconds = 3)
        m.start()
        m.advance(1_000)
        assertEquals(
            listOf(SessionEvent.PhaseStarted(0, Phase.SQUEEZE, 4)),
            m.skipGetReady(),
        )
        assertEquals(Phase.SQUEEZE, m.snapshot().phase)
        assertEquals(4, m.snapshot().secondsLeft)
        // Nothing left to skip.
        assertTrue(m.skipGetReady().isEmpty())
    }

    @Test
    fun getReady_skipWhilePausedWaitsAtFirstSqueeze() {
        val m = machine(getReadySeconds = 3)
        m.start()
        assertTrue(m.pause(PauseReason.USER))
        assertTrue(m.advance(10_000).isEmpty()) // paused countdown holds
        assertEquals(3, m.snapshot().secondsLeft)
        m.skipGetReady()
        assertEquals(Phase.SQUEEZE, m.snapshot().phase)
        assertEquals(SessionStatus.PAUSED, m.status)
        assertTrue(m.resume())
        m.advance(4_000)
        assertEquals(1, m.squeezesDone)
    }

    @Test
    fun getReady_endEarlySavesZeroTraining() {
        val m = machine(getReadySeconds = 3)
        m.start()
        m.advance(2_000)
        val outcome = m.end(
            "Didn't understand", epochDay = 20_000L,
            discardIfBarelyStarted = false,
        )!!
        val record = outcome.record!!
        assertEquals("Didn't understand", record.endReason)
        assertEquals(0, record.squeezes)
        assertEquals(0, record.durationSec)
        assertEquals(0, record.longestHoldSec)
    }

    @Test
    fun getReady_disabledStartsWithSqueeze() {
        val m = machine(getReadySeconds = 0)
        assertEquals(
            listOf(SessionEvent.PhaseStarted(0, Phase.SQUEEZE, 4)),
            m.start(),
        )
        assertFalse(m.snapshot().isGetReady)
    }
}
