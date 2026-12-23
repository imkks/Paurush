package com.imkks.menshealth.session

import com.imkks.menshealth.domain.CueMode

/**
 * Pure interruption policy for a running Kegel session: what to do when
 * audio focus changes or a call starts/ends. Kept Android-free so every
 * branch is unit-tested; [SessionService] only translates platform events
 * (AudioManager focus constants, AudioManager.mode) into these inputs and
 * applies the returned action to the [SessionStateMachine].
 *
 * Policy, and why:
 *  - Transient focus loss (incoming call ringing, alarm, assistant):
 *    auto-pause in every cue mode and auto-resume on focus gain. The user
 *    cannot follow cues through an interruption like that.
 *  - Permanent focus loss (another app started media playback): only
 *    auto-pause in TONES mode, where our cue audio genuinely conflicts,
 *    and do not auto-resume (focus was taken, not borrowed; the service
 *    abandons its request and the user resumes manually). In
 *    VIBRATION/SILENT mode the session deliberately holds no audio focus,
 *    so the user's music/podcast keeps playing and the session continues.
 *  - Can-duck loss (navigation prompt etc.): keep going. Tone cues are
 *    180 ms beeps; ducking does not make them unusable, and pausing a
 *    hold for every prompt would wreck the session.
 *  - Focus gain: resume only an auto-pause that is still eligible. A
 *    user pause is never auto-resumed.
 *  - Call state (AudioManager.mode IN_CALL / IN_COMMUNICATION / RINGTONE,
 *    which needs no phone-state permission): auto-pause in every cue
 *    mode — including VIBRATION/SILENT, which hold no audio focus and so
 *    would otherwise never hear about the call — and auto-resume when
 *    the call ends, again only if still eligible.
 *
 * Interaction between the two channels is safe by construction: whichever
 * pauses first owns the pause reason; the other channel's events are
 * no-ops while paused, and only the owning channel's "over" event (focus
 * gain / call end) can auto-resume.
 */

enum class FocusChange { LOSS, LOSS_TRANSIENT, LOSS_TRANSIENT_CAN_DUCK, GAIN }

sealed interface InterruptionAction {
    data class Pause(val reason: PauseReason, val autoResume: Boolean) : InterruptionAction
    data object Resume : InterruptionAction
    data object None : InterruptionAction
}

object InterruptionPolicy {

    fun onFocusChange(
        change: FocusChange,
        status: SessionStatus,
        pauseReason: PauseReason?,
        autoResumeEligible: Boolean,
        cueMode: CueMode,
    ): InterruptionAction = when (change) {
        FocusChange.LOSS_TRANSIENT ->
            if (status == SessionStatus.RUNNING) {
                InterruptionAction.Pause(PauseReason.AUDIO_FOCUS, autoResume = true)
            } else {
                InterruptionAction.None
            }

        FocusChange.LOSS ->
            if (status == SessionStatus.RUNNING && cueMode == CueMode.TONES) {
                InterruptionAction.Pause(PauseReason.AUDIO_FOCUS, autoResume = false)
            } else {
                InterruptionAction.None
            }

        FocusChange.LOSS_TRANSIENT_CAN_DUCK -> InterruptionAction.None

        FocusChange.GAIN ->
            if (status == SessionStatus.PAUSED &&
                pauseReason == PauseReason.AUDIO_FOCUS &&
                autoResumeEligible
            ) {
                InterruptionAction.Resume
            } else {
                InterruptionAction.None
            }
    }

    fun onCallState(
        inCall: Boolean,
        status: SessionStatus,
        pauseReason: PauseReason?,
        autoResumeEligible: Boolean,
    ): InterruptionAction = when {
        inCall && status == SessionStatus.RUNNING ->
            InterruptionAction.Pause(PauseReason.CALL, autoResume = true)

        !inCall &&
            status == SessionStatus.PAUSED &&
            pauseReason == PauseReason.CALL &&
            autoResumeEligible ->
            InterruptionAction.Resume

        else -> InterruptionAction.None
    }
}
