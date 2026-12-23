package com.imkks.menshealth

import com.imkks.menshealth.domain.CueMode
import com.imkks.menshealth.session.FocusChange
import com.imkks.menshealth.session.InterruptionAction
import com.imkks.menshealth.session.InterruptionPolicy
import com.imkks.menshealth.session.PauseReason
import com.imkks.menshealth.session.SessionStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class InterruptionPolicyTest {

    private fun focus(
        change: FocusChange,
        status: SessionStatus = SessionStatus.RUNNING,
        pauseReason: PauseReason? = null,
        autoResumeEligible: Boolean = false,
        cueMode: CueMode = CueMode.TONES,
    ) = InterruptionPolicy.onFocusChange(
        change, status, pauseReason, autoResumeEligible, cueMode,
    )

    private fun call(
        inCall: Boolean,
        status: SessionStatus = SessionStatus.RUNNING,
        pauseReason: PauseReason? = null,
        autoResumeEligible: Boolean = false,
    ) = InterruptionPolicy.onCallState(inCall, status, pauseReason, autoResumeEligible)

    @Test
    fun transientLoss_autoPausesInEveryCueMode() {
        for (mode in CueMode.entries) {
            assertEquals(
                InterruptionAction.Pause(PauseReason.AUDIO_FOCUS, autoResume = true),
                focus(FocusChange.LOSS_TRANSIENT, cueMode = mode),
            )
        }
    }

    @Test
    fun permanentLoss_pausesOnlyTonesAndNeverAutoResumes() {
        assertEquals(
            InterruptionAction.Pause(PauseReason.AUDIO_FOCUS, autoResume = false),
            focus(FocusChange.LOSS, cueMode = CueMode.TONES),
        )
        // Vibration/silent hold no focus: user's media must not pause us.
        assertEquals(
            InterruptionAction.None,
            focus(FocusChange.LOSS, cueMode = CueMode.VIBRATION),
        )
        assertEquals(
            InterruptionAction.None,
            focus(FocusChange.LOSS, cueMode = CueMode.SILENT),
        )
    }

    @Test
    fun canDuck_keepsGoing() {
        for (mode in CueMode.entries) {
            assertEquals(
                InterruptionAction.None,
                focus(FocusChange.LOSS_TRANSIENT_CAN_DUCK, cueMode = mode),
            )
        }
    }

    @Test
    fun focusGain_resumesOnlyEligibleAutoPause() {
        assertEquals(
            InterruptionAction.Resume,
            focus(
                FocusChange.GAIN,
                status = SessionStatus.PAUSED,
                pauseReason = PauseReason.AUDIO_FOCUS,
                autoResumeEligible = true,
            ),
        )
        // Permanent-loss pause: not eligible, manual resume only.
        assertEquals(
            InterruptionAction.None,
            focus(
                FocusChange.GAIN,
                status = SessionStatus.PAUSED,
                pauseReason = PauseReason.AUDIO_FOCUS,
                autoResumeEligible = false,
            ),
        )
        // User pause is never auto-resumed.
        assertEquals(
            InterruptionAction.None,
            focus(
                FocusChange.GAIN,
                status = SessionStatus.PAUSED,
                pauseReason = PauseReason.USER,
                autoResumeEligible = true,
            ),
        )
        // Call pause is owned by the call channel, not focus gain.
        assertEquals(
            InterruptionAction.None,
            focus(
                FocusChange.GAIN,
                status = SessionStatus.PAUSED,
                pauseReason = PauseReason.CALL,
                autoResumeEligible = true,
            ),
        )
    }

    @Test
    fun focusLossWhilePaused_doesNothing() {
        // Already paused by the user: a focus change must not convert the
        // pause into an auto-resumable one.
        assertEquals(
            InterruptionAction.None,
            focus(
                FocusChange.LOSS_TRANSIENT,
                status = SessionStatus.PAUSED,
                pauseReason = PauseReason.USER,
            ),
        )
        assertEquals(
            InterruptionAction.None,
            focus(
                FocusChange.LOSS,
                status = SessionStatus.PAUSED,
                pauseReason = PauseReason.CALL,
                autoResumeEligible = true,
            ),
        )
    }

    @Test
    fun callStart_autoPausesAndCallEndResumes() {
        assertEquals(
            InterruptionAction.Pause(PauseReason.CALL, autoResume = true),
            call(inCall = true),
        )
        assertEquals(
            InterruptionAction.Resume,
            call(
                inCall = false,
                status = SessionStatus.PAUSED,
                pauseReason = PauseReason.CALL,
                autoResumeEligible = true,
            ),
        )
    }

    @Test
    fun callEnd_neverResumesUserOrFocusPause() {
        assertEquals(
            InterruptionAction.None,
            call(
                inCall = false,
                status = SessionStatus.PAUSED,
                pauseReason = PauseReason.USER,
            ),
        )
        assertEquals(
            InterruptionAction.None,
            call(
                inCall = false,
                status = SessionStatus.PAUSED,
                pauseReason = PauseReason.AUDIO_FOCUS,
                autoResumeEligible = true,
            ),
        )
        // User converted the call pause to a deliberate hold.
        assertEquals(
            InterruptionAction.None,
            call(
                inCall = false,
                status = SessionStatus.PAUSED,
                pauseReason = PauseReason.CALL,
                autoResumeEligible = false,
            ),
        )
    }

    @Test
    fun callStartWhilePaused_doesNothing() {
        assertEquals(
            InterruptionAction.None,
            call(
                inCall = true,
                status = SessionStatus.PAUSED,
                pauseReason = PauseReason.USER,
            ),
        )
        assertEquals(
            InterruptionAction.None,
            call(inCall = false), // running, no call: steady state
        )
    }
}
