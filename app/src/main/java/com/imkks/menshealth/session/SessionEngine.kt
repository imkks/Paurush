package com.imkks.menshealth.session

import com.imkks.menshealth.domain.CueMode
import com.imkks.menshealth.domain.Phase
import com.imkks.menshealth.domain.PhaseStep
import com.imkks.menshealth.domain.PlayerEngine
import com.imkks.menshealth.domain.Prescription
import com.imkks.menshealth.domain.SessionRecord
import com.imkks.menshealth.domain.SessionType
import kotlin.math.ceil

/**
 * Pure, Android-free session state machine for a guided Kegel session.
 *
 * This is the ticking core that [SessionService] owns so the phase engine,
 * cues and haptics keep running with the screen off. It wraps the existing
 * [PlayerEngine] step list (DONE filtered out, exactly as the player screen
 * did) and is advanced with real elapsed milliseconds by the service's
 * deadline loop, so pause/resume preserves the exact position inside a
 * phase (sub-second), and a delayed tick catches up across as many phases
 * as it needs to without losing squeeze counts.
 *
 * Record semantics intentionally mirror the old in-screen player:
 *  - completed: squeezes = planned total, longestHold = prescription hold;
 *  - ended early: squeezes = completed squeeze/flick phases, longestHold
 *    includes the whole seconds of a partially-held squeeze;
 *  - durationSec = whole seconds of *active* (unpaused) training time —
 *    the get-ready countdown is not training and never counts toward it;
 *  - type is QUICK_60 only when quickSeconds == 60.
 *
 * Get-ready (logic-gap audit §2): every session opens with a short
 * [SessionConfig.getReadySeconds] countdown (default 3s, skippable via
 * [SessionStateMachine.skipGetReady]) before the first squeeze, matching
 * the original's 3s splash. It lives in this state machine — not the UI —
 * so it pauses/resumes/interrupts exactly like any phase and keeps
 * working screen-off in the service. Snapshot phase is [Phase.GET_READY]
 * while it runs; [SessionUiState.timeLeftSec] includes it (it is time
 * until done), [SessionUiState.elapsedSec] does not.
 *
 * Exactly-once persistence: [SessionConfig.runId] doubles as the
 * [SessionRecord.id]. The service saves the record itself when the session
 * finishes (so completion counts even if the UI is gone), and if the UI
 * later reports the same record through the existing onFinish callback,
 * AppRepository.addSession inserts with OnConflictStrategy.REPLACE, so the
 * same row is replaced instead of duplicated. runId is the start epoch
 * millis, which cannot collide with auto-generated ids in practice
 * (SQLite continues auto-increment above the largest existing id).
 */

enum class SessionStatus { STARTING, RUNNING, PAUSED, FINISHED, ENDED, DISCARDED }

enum class PauseReason { USER, AUDIO_FOCUS, CALL }

data class SessionConfig(
    val runId: Long,
    val prescription: Prescription,
    val quickSeconds: Int?,
    val cueMode: CueMode,
    /** Neutral notification wording (no phase names) when true. */
    val discreet: Boolean = true,
    /** Get-ready countdown before the first squeeze; 0 disables it. */
    val getReadySeconds: Int = DEFAULT_GET_READY_SECONDS,
) {
    companion object {
        const val DEFAULT_GET_READY_SECONDS = 3
    }
    val title: String
        get() = if (quickSeconds != null) "${quickSeconds}s quick session" else prescription.name
}

/** Immutable snapshot the UI and the notification render from. */
data class SessionUiState(
    val runId: Long,
    val status: SessionStatus,
    val title: String,
    val level: Int,
    val cueMode: CueMode,
    val quickSeconds: Int?,
    val phase: Phase,
    val rep: Int,
    val totalReps: Int,
    /** Whole seconds left in the current phase, ceil — matches old UI. */
    val secondsLeft: Int,
    /** 0f..1f through the current phase (smooth, was step-wise in UI). */
    val phaseProgress: Float,
    val elapsedSec: Int,
    val timeLeftSec: Int,
    val squeezesDone: Int,
    val totalSqueezes: Int,
    val pauseReason: PauseReason? = null,
    /** Index into the training step list (0 during get-ready). */
    val stepIndex: Int = 0,
    /** Full length of the current phase in seconds (get-ready included). */
    val phaseSeconds: Int = 0,
) {
    val isActive: Boolean
        get() = status == SessionStatus.STARTING ||
            status == SessionStatus.RUNNING ||
            status == SessionStatus.PAUSED
    val isPaused: Boolean get() = status == SessionStatus.PAUSED
    val isGetReady: Boolean get() = phase == Phase.GET_READY
}

/**
 * Terminal result of a session. [record] is null only for a discard
 * ("leave without saving", or ending from the notification before anything
 * was done). The service persists [record] before publishing the outcome.
 */
data class SessionOutcome(
    val runId: Long,
    val record: SessionRecord?,
    val discarded: Boolean,
)

sealed interface SessionEvent {
    /** The get-ready countdown began (opening event when enabled). */
    data object GetReadyStarted : SessionEvent

    /**
     * A training phase began. [seconds] is the phase's full length, so
     * cue code can size a continuous hold pulse without re-deriving it.
     */
    data class PhaseStarted(
        val stepIndex: Int,
        val phase: Phase,
        val seconds: Int = 0,
    ) : SessionEvent

    data object Completed : SessionEvent
}

/** Snapshot shown between the UI asking to start and the service ticking. */
fun initialUiState(config: SessionConfig): SessionUiState =
    SessionStateMachine(config).snapshot(statusOverride = SessionStatus.STARTING)

class SessionStateMachine(
    val config: SessionConfig,
    steps: List<PhaseStep> = PlayerEngine.stepsFor(config.prescription, config.quickSeconds)
        .filter { it.phase != Phase.DONE },
) {
    val steps: List<PhaseStep> = steps

    var status: SessionStatus = SessionStatus.RUNNING
        private set
    var pauseReason: PauseReason? = null
        private set

    /**
     * True only while paused by an interruption that may auto-resume
     * (transient focus loss / call). A user pause — including pressing
     * pause while auto-paused — clears this, so nothing resumes a session
     * the user deliberately held.
     */
    var autoResumeEligible: Boolean = false
        private set

    var stepIndex: Int = 0
        private set
    var phaseRemainingMs: Long = (steps.firstOrNull()?.seconds ?: 0) * 1000L
        private set

    /** Milliseconds of get-ready left; 0 once training has begun. */
    var getReadyRemainingMs: Long =
        config.getReadySeconds.coerceAtLeast(0) * 1000L
        private set

    val isGetReady: Boolean get() = getReadyRemainingMs > 0L && isActive

    /** Remaining ms in whatever is on screen now (get-ready or phase). */
    val activePhaseRemainingMs: Long
        get() = if (getReadyRemainingMs > 0L) getReadyRemainingMs else phaseRemainingMs
    var elapsedMs: Long = 0L
        private set
    var squeezesDone: Int = 0
        private set
    var longestHoldSec: Int = 0
        private set
    var endReason: String? = null
        private set

    val totalSqueezes: Int =
        steps.count { it.phase == Phase.SQUEEZE || it.phase == Phase.FLICK }
    val currentStep: PhaseStep? get() = steps.getOrNull(stepIndex)
    val isActive: Boolean
        get() = status == SessionStatus.RUNNING || status == SessionStatus.PAUSED

    /** Active milliseconds still to run, get-ready + current phase + later. */
    val totalRemainingMs: Long
        get() {
            if (!isActive || currentStep == null) return 0L
            val laterMs = steps.drop(stepIndex + 1).sumOf { it.seconds } * 1000L
            return getReadyRemainingMs + phaseRemainingMs + laterMs
        }

    private var started = false

    /** Cue event for the opening (get-ready, or first phase). Idempotent. */
    fun start(): List<SessionEvent> {
        if (started || steps.isEmpty()) return emptyList()
        started = true
        return if (getReadyRemainingMs > 0L) {
            listOf(SessionEvent.GetReadyStarted)
        } else {
            listOf(SessionEvent.PhaseStarted(0, steps[0].phase, steps[0].seconds))
        }
    }

    /**
     * Skip the rest of the get-ready countdown (tap-to-start). Works
     * running or paused; when paused the first phase simply waits at its
     * start. Returns the first phase's start event, or empty when there
     * is no get-ready to skip.
     */
    fun skipGetReady(): List<SessionEvent> {
        if (!isActive || getReadyRemainingMs <= 0L || steps.isEmpty()) {
            return emptyList()
        }
        getReadyRemainingMs = 0L
        started = true
        return listOf(SessionEvent.PhaseStarted(0, steps[0].phase, steps[0].seconds))
    }

    /**
     * Advance active time by [deltaMs] (real elapsed time from the
     * service loop). No-op unless RUNNING. Returns phase-start events in
     * order plus [SessionEvent.Completed] at the end; the service cues
     * only the latest phase when a delayed tick crosses several.
     */
    fun advance(deltaMs: Long): List<SessionEvent> {
        if (status != SessionStatus.RUNNING || deltaMs <= 0L || steps.isEmpty()) {
            return emptyList()
        }
        val events = mutableListOf<SessionEvent>()
        var remaining = deltaMs
        // Get-ready first: consumed like a phase, but it is not training
        // time, so elapsedMs (and the saved duration) excludes it.
        if (getReadyRemainingMs > 0L) {
            val consume = minOf(remaining, getReadyRemainingMs)
            getReadyRemainingMs -= consume
            remaining -= consume
            if (getReadyRemainingMs > 0L) return events
            started = true
            events += SessionEvent.PhaseStarted(0, steps[0].phase, steps[0].seconds)
            if (remaining <= 0L) return events
        }
        while (remaining > 0L && status == SessionStatus.RUNNING) {
            val step = currentStep ?: break
            val consume = minOf(remaining, phaseRemainingMs)
            elapsedMs += consume
            phaseRemainingMs -= consume
            remaining -= consume
            if (phaseRemainingMs > 0L) break
            // Phase finished.
            when (step.phase) {
                Phase.SQUEEZE -> {
                    squeezesDone += 1
                    longestHoldSec = maxOf(longestHoldSec, step.seconds)
                }
                Phase.FLICK -> squeezesDone += 1
                else -> Unit
            }
            if (stepIndex >= steps.lastIndex) {
                status = SessionStatus.FINISHED
                pauseReason = null
                autoResumeEligible = false
                events += SessionEvent.Completed
            } else {
                stepIndex += 1
                phaseRemainingMs = steps[stepIndex].seconds.coerceAtLeast(1) * 1000L
                events += SessionEvent.PhaseStarted(
                    stepIndex, steps[stepIndex].phase, steps[stepIndex].seconds,
                )
            }
        }
        return events
    }

    /**
     * Pause. From RUNNING: pauses with [reason]. From an interruption
     * pause, a USER pause converts it to a deliberate hold (no
     * auto-resume). Other combinations are ignored. Returns true if the
     * pause state changed.
     */
    fun pause(reason: PauseReason, autoResume: Boolean = false): Boolean {
        return when {
            status == SessionStatus.RUNNING -> {
                status = SessionStatus.PAUSED
                pauseReason = reason
                autoResumeEligible = autoResume && reason != PauseReason.USER
                true
            }
            status == SessionStatus.PAUSED &&
                reason == PauseReason.USER &&
                pauseReason != PauseReason.USER -> {
                pauseReason = PauseReason.USER
                autoResumeEligible = false
                true
            }
            else -> false
        }
    }

    /** Manual resume from any pause. Exact phase position is preserved. */
    fun resume(): Boolean {
        if (status != SessionStatus.PAUSED) return false
        status = SessionStatus.RUNNING
        pauseReason = null
        autoResumeEligible = false
        return true
    }

    /** Resume only if an interruption auto-paused us and may auto-resume. */
    fun resumeIfAutoPaused(): Boolean {
        if (status != SessionStatus.PAUSED || !autoResumeEligible) return false
        return resume()
    }

    /**
     * End early with a reason. When [discardIfBarelyStarted] is true (the
     * notification End action) and nothing was done yet — no completed
     * squeeze and under 5 active seconds, mirroring the UI's "leave
     * without saving" rule — the session is discarded instead of saved.
     * The in-app reason picker passes false: picking a reason always saves.
     */
    fun end(
        reason: String?,
        epochDay: Long,
        discardIfBarelyStarted: Boolean,
    ): SessionOutcome? {
        if (!isActive) return null
        if (discardIfBarelyStarted && squeezesDone == 0 && elapsedMs < 5_000L) {
            return discard()
        }
        endReason = reason
        status = SessionStatus.ENDED
        pauseReason = null
        autoResumeEligible = false
        return SessionOutcome(
            runId = config.runId,
            record = buildRecord(epochDay = epochDay, completed = false),
            discarded = false,
        )
    }

    /** Abandon without saving ("leave without saving"). */
    fun discard(): SessionOutcome? {
        if (!isActive) return null
        status = SessionStatus.DISCARDED
        pauseReason = null
        autoResumeEligible = false
        return SessionOutcome(runId = config.runId, record = null, discarded = true)
    }

    /** Outcome for a naturally completed session; null unless FINISHED. */
    fun completedOutcome(epochDay: Long): SessionOutcome? {
        if (status != SessionStatus.FINISHED) return null
        return SessionOutcome(
            runId = config.runId,
            record = buildRecord(epochDay = epochDay, completed = true),
            discarded = false,
        )
    }

    fun buildRecord(epochDay: Long, completed: Boolean): SessionRecord {
        val step = currentStep
        val partialHoldSec = if (!completed && step?.phase == Phase.SQUEEZE) {
            ((step.seconds * 1000L - phaseRemainingMs) / 1000L).toInt().coerceAtLeast(0)
        } else {
            0
        }
        return SessionRecord(
            // runId as row id: service save + UI onFinish replace one row.
            id = config.runId,
            epochDay = epochDay,
            type = if (config.quickSeconds == 60) SessionType.QUICK_60 else SessionType.KEGEL,
            level = config.prescription.level,
            squeezes = if (completed) totalSqueezes else squeezesDone,
            longestHoldSec = if (completed) {
                config.prescription.holdSec
            } else {
                maxOf(longestHoldSec, partialHoldSec)
            },
            durationSec = (elapsedMs / 1000L).toInt(),
            completed = completed,
            endReason = if (completed) null else endReason,
        )
    }

    fun snapshot(statusOverride: SessionStatus? = null): SessionUiState {
        val step = currentStep
        val inGetReady = getReadyRemainingMs > 0L && step != null &&
            status != SessionStatus.FINISHED
        val phaseSeconds = if (inGetReady) {
            config.getReadySeconds.coerceAtLeast(0)
        } else {
            step?.seconds ?: 0
        }
        val phaseMs = phaseSeconds * 1000L
        val remainingMs = if (inGetReady) getReadyRemainingMs else phaseRemainingMs
        return SessionUiState(
            runId = config.runId,
            status = statusOverride ?: status,
            title = config.title,
            level = config.prescription.level,
            cueMode = config.cueMode,
            quickSeconds = config.quickSeconds,
            phase = when {
                step == null -> Phase.DONE
                inGetReady -> Phase.GET_READY
                else -> step.phase
            },
            rep = step?.rep ?: totalSqueezes,
            totalReps = step?.totalReps ?: totalSqueezes,
            secondsLeft = if (step == null) {
                0
            } else {
                ceil(remainingMs / 1000.0).toInt().coerceAtLeast(0)
            },
            phaseProgress = if (phaseMs <= 0L) {
                0f
            } else {
                (1f - remainingMs.toFloat() / phaseMs.toFloat()).coerceIn(0f, 1f)
            },
            elapsedSec = (elapsedMs / 1000L).toInt(),
            timeLeftSec = ceil(totalRemainingMs / 1000.0).toInt().coerceAtLeast(0),
            squeezesDone = squeezesDone,
            totalSqueezes = totalSqueezes,
            pauseReason = pauseReason,
            stepIndex = stepIndex,
            phaseSeconds = phaseSeconds,
        )
    }
}
