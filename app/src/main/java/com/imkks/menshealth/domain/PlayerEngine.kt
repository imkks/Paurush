package com.imkks.menshealth.domain

import kotlin.math.max
import kotlin.math.min

/**
 * One phase of a guided kegel session. [GET_READY] is the pre-session
 * countdown owned by the session state machine; it never appears in a
 * [PlayerEngine.stepsFor] step list.
 */
enum class Phase { GET_READY, SQUEEZE, RELAX, REST, FLICK, DONE }

/**
 * A single timed step for the player.
 *
 * [rep] is 1-based. For SQUEEZE/RELAX/REST it counts main reps across all
 * sets (1..sets×reps) and [totalReps] is that main total. For FLICK steps,
 * [rep] counts flicks (1..quickFlicks) and [totalReps] is the flick total.
 * DONE has [seconds] 0 and [rep] == [totalReps] == main total.
 */
data class PhaseStep(
    val phase: Phase,
    val seconds: Int,
    val rep: Int,
    val totalReps: Int,
)

/**
 * Pure phase sequencer for the kegel player (Redesign Plan §5.1).
 * The UI walks this list with a timer; pause/skip/end-early are UI concerns.
 */
object PlayerEngine {

    /** Rest between sets, in seconds. Not counted in [Prescription.durationSec]. */
    const val REST_BETWEEN_SETS_SEC = 10

    /**
     * Extra rest before the quick-flick block, in seconds (audit §1:
     * flicks always landed last on a fatigued muscle). On top of the last
     * rep's relax, so flicks start after roughly 9–10s of recovery.
     * Not counted in [Prescription.durationSec], like set rest.
     */
    const val REST_BEFORE_FLICKS_SEC = 5

    /**
     * Steps for a prescription:
     * per set, per rep: SQUEEZE (hold) then RELAX; [REST_BETWEEN_SETS_SEC]
     * REST between sets (never after the last set); [REST_BEFORE_FLICKS_SEC]
     * REST, then quick flicks as 1s FLICK squeeze / 1s RELAX pairs;
     * finally one DONE step.
     * Total timed duration ≈ [Prescription.durationSec] + rests.
     *
     * If [quickSeconds] is set (e.g. 60 for the bad-day 60-second session),
     * the session collapses to a single set with reps scaled down to fit
     * roughly that many seconds, no flicks, never more reps than prescribed,
     * and always at least one rep. Non-positive [quickSeconds] means normal.
     */
    fun stepsFor(p: Prescription, quickSeconds: Int? = null): List<PhaseStep> {
        val steps = mutableListOf<PhaseStep>()

        if (quickSeconds != null && quickSeconds > 0) {
            val cycleSec = max(1, p.holdSec + p.relaxSec)
            val repsThatFit = max(1, quickSeconds / cycleSec)
            val reps = min(repsThatFit, max(1, p.sets * p.reps))
            for (rep in 1..reps) {
                steps += PhaseStep(Phase.SQUEEZE, p.holdSec, rep, reps)
                steps += PhaseStep(Phase.RELAX, p.relaxSec, rep, reps)
            }
            steps += PhaseStep(Phase.DONE, 0, reps, reps)
            return steps
        }

        val totalMainReps = p.sets * p.reps
        var rep = 0
        for (set in 1..p.sets) {
            repeat(p.reps) {
                rep++
                steps += PhaseStep(Phase.SQUEEZE, p.holdSec, rep, totalMainReps)
                steps += PhaseStep(Phase.RELAX, p.relaxSec, rep, totalMainReps)
            }
            if (set < p.sets) {
                steps += PhaseStep(Phase.REST, REST_BETWEEN_SETS_SEC, rep, totalMainReps)
            }
        }
        if (p.quickFlicks > 0) {
            steps += PhaseStep(
                Phase.REST, REST_BEFORE_FLICKS_SEC, totalMainReps, totalMainReps,
            )
        }
        for (flick in 1..p.quickFlicks) {
            steps += PhaseStep(Phase.FLICK, 1, flick, p.quickFlicks)
            steps += PhaseStep(Phase.RELAX, 1, flick, p.quickFlicks)
        }
        steps += PhaseStep(Phase.DONE, 0, totalMainReps, totalMainReps)
        return steps
    }

    /** Total timed seconds of a step list (DONE contributes 0). */
    fun totalSeconds(steps: List<PhaseStep>): Int = steps.sumOf { it.seconds }
}
