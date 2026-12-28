package com.imkks.menshealth.domain

import kotlin.math.ceil

/**
 * Pure logic for the fitness dose player, breathing dose/completion, and
 * Today suggestion eligibility (logic-gap audit §3/§6/§8). No Android or
 * Compose types here so every rule is unit-testable on the JVM.
 *
 * Fitness dose comes from the original plan payload pivot
 * (`repeat + duration + bilateral + hold_at/hold_duration`, proven in
 * get-plan-tab.json). `duration` is the TOTAL seconds for the exercise
 * across both sides when bilateral (e.g. Side Plank: repeat 1, bilateral,
 * duration 60, hold 29s per side; Donkey Kicks: 12/side, duration 24 =
 * 1s per rep across 24 reps). The audit flagged total-vs-per-side as
 * inconsistent in the original; total is the reading consistent with the
 * program sums (Abdomen Σ240s, Leg Σ660s, Body Σ438s, Stretching Σ560s).
 */

// ---------------------------------------------------------------------------
// Fitness dose
// ---------------------------------------------------------------------------

/** Structured dose for one exercise in a body program. */
data class ExerciseDose(
    val name: String,
    /** Reps per side when [bilateral], otherwise total reps. */
    val repeat: Int,
    /** Total seconds for the exercise, across both sides if bilateral. */
    val durationSec: Int,
    val bilateral: Boolean = false,
    /** Seconds into each side at which the hold starts, if any. */
    val holdAtSec: Int? = null,
    /** Hold length per side, if any. */
    val holdDurationSec: Int? = null,
    /** Bundled exercise animation frame dir (e.g. "media/exercise-frames/childs-pose"), empty if none. */
    val animationPath: String = "",
    /** Bundled exercise thumbnail coverPath (e.g. "media/exercise-frames/cat-cow/8.webp", the animation max-stretch frame), empty if none. */
    val thumbPath: String = "",
) {
    val sides: Int get() = if (bilateral) 2 else 1
    val hasHold: Boolean get() = (holdDurationSec ?: 0) > 0

    /** Human dose label, e.g. "12 reps / side · ~72s", "Hold 29s / side". */
    val doseLabel: String
        get() = buildString {
            if (hasHold && repeat <= 1) {
                append("Hold ${holdDurationSec}s")
                if (bilateral) append(" / side")
            } else {
                append("$repeat reps")
                if (bilateral) append(" / side")
                if (hasHold) append(" · hold ${holdDurationSec}s")
            }
            append(" · ~${durationSec}s")
        }
}

enum class FitnessSegmentKind { WORK, HOLD, CHANGE_SIDES, TRANSITION }

/**
 * One timed step of a fitness program. The player walks these in order;
 * [seconds] is the auto-pace for the step (reps are spread evenly across
 * a WORK segment, see [repAt]).
 */
data class FitnessSegment(
    /** Index into the program's exercise list this segment belongs to.
     *  For TRANSITION this is the exercise being moved TO. */
    val exerciseIndex: Int,
    val kind: FitnessSegmentKind,
    val seconds: Int,
    /** 0 = first/only side, 1 = second side (bilateral only). */
    val side: Int = 0,
    /** Reps to perform during this segment (0 for holds/pauses). */
    val reps: Int = 0,
)

/** Pause to swap sides on a bilateral exercise. */
const val CHANGE_SIDES_SEC = 5

/** Rest / next-exercise splash between exercises (original: ~3s). */
const val FITNESS_TRANSITION_SEC = 3

/**
 * Sequence ALL exercises of a program into timed segments:
 * per exercise, one WORK (or lead-in/HOLD/tail) block per side, a
 * CHANGE_SIDES pause between sides only when bilateral, and a
 * [FITNESS_TRANSITION_SEC] TRANSITION before every exercise except the
 * first. No sets — the original dose has none.
 */
fun fitnessSegments(doses: List<ExerciseDose>): List<FitnessSegment> {
    val segments = mutableListOf<FitnessSegment>()
    doses.forEachIndexed { index, dose ->
        if (index > 0) {
            segments += FitnessSegment(
                exerciseIndex = index,
                kind = FitnessSegmentKind.TRANSITION,
                seconds = FITNESS_TRANSITION_SEC,
            )
        }
        val perSide = splitEvenly(dose.durationSec.coerceAtLeast(dose.sides), dose.sides)
        for (side in 0 until dose.sides) {
            if (side > 0) {
                segments += FitnessSegment(
                    exerciseIndex = index,
                    kind = FitnessSegmentKind.CHANGE_SIDES,
                    seconds = CHANGE_SIDES_SEC,
                    side = side,
                )
            }
            val sideSec = perSide[side]
            if (dose.hasHold) {
                // hold_at is a lead-in before the hold within each side
                // (Plank: hold_at 2 + hold 29 in a 30s side — clamp so the
                // side never overruns its prescribed duration).
                val leadIn = (dose.holdAtSec ?: 0).coerceIn(0, sideSec)
                val hold = (dose.holdDurationSec ?: 0).coerceIn(0, sideSec - leadIn)
                val tail = sideSec - leadIn - hold
                if (leadIn > 0) {
                    segments += FitnessSegment(
                        index, FitnessSegmentKind.WORK, leadIn, side,
                        reps = if (dose.repeat > 1) dose.repeat else 0,
                    )
                }
                if (hold > 0) {
                    segments += FitnessSegment(
                        index, FitnessSegmentKind.HOLD, hold, side,
                    )
                }
                if (tail > 0) {
                    segments += FitnessSegment(
                        index, FitnessSegmentKind.WORK, tail, side,
                        reps = if (leadIn == 0 && dose.repeat > 1) dose.repeat else 0,
                    )
                }
                if (leadIn == 0 && hold == 0 && tail == 0) {
                    segments += FitnessSegment(index, FitnessSegmentKind.WORK, sideSec, side)
                }
            } else {
                segments += FitnessSegment(
                    index, FitnessSegmentKind.WORK, sideSec, side,
                    reps = dose.repeat.coerceAtLeast(1),
                )
            }
        }
    }
    return segments
}

/** Split [total] into [parts] near-equal integers summing to [total]. */
private fun splitEvenly(total: Int, parts: Int): List<Int> {
    val base = total / parts
    val remainder = total % parts
    return List(parts) { if (it < remainder) base + 1 else base }
}

/** Total planned seconds for a program, transitions included. */
fun fitnessPlannedSec(doses: List<ExerciseDose>): Int =
    fitnessSegments(doses).sumOf { it.seconds }

/** Exercise-only seconds (no transitions/change-sides), for "~X min" copy. */
fun fitnessDoseSec(doses: List<ExerciseDose>): Int = doses.sumOf { it.durationSec }

/**
 * 1-based rep the user should be on [elapsedInSegmentSec] seconds into a
 * WORK segment (reps spread evenly across the segment). 0 when the
 * segment has no reps (hold/pause).
 */
fun repAt(segment: FitnessSegment, elapsedInSegmentSec: Int): Int {
    if (segment.reps <= 0 || segment.seconds <= 0) return 0
    val elapsed = elapsedInSegmentSec.coerceIn(0, segment.seconds)
    return (elapsed * segment.reps / segment.seconds + 1).coerceAtMost(segment.reps)
}

/**
 * Honest fitness completion: finishing every exercise (none skipped)
 * counts, and so does reaching ≥80% of the planned dose before ending
 * early (same bar as breathing). Anything less is a partial session —
 * logged with its actual duration, but no streak credit.
 */
fun fitnessCompleted(
    plannedSec: Int,
    actualSec: Int,
    exercisesDone: Int,
    exercisesTotal: Int,
): Boolean {
    if (exercisesTotal > 0 && exercisesDone >= exercisesTotal) return true
    if (plannedSec <= 0) return false
    return actualSec * 5 >= plannedSec * 4
}

/** Difficulty label for the seed's 1..3 program difficulty. */
fun programDifficultyLabel(difficulty: Int): String = when (difficulty) {
    1 -> "Gentle"
    2 -> "Moderate"
    3 -> "Challenging"
    else -> "Difficulty $difficulty"
}

// ---------------------------------------------------------------------------
// Breathing patterns, dose, completion
// ---------------------------------------------------------------------------

data class BreathPhaseSpec(
    val label: String,
    val seconds: Int,
    /** Orb intensity 0..1 for this phase (UI hint, kept with the spec). */
    val intensity: Float,
)

data class BreathPatternSpec(
    /** Stable route id, e.g. "box", "alternate-nostril". */
    val id: String,
    val name: String,
    val detail: String,
    val phases: List<BreathPhaseSpec>,
    /** Rollout stage: 1 launch, 2/3 later, 0 disabled (kept, hidden). */
    val stage: Int = 3,
    /** Bundled cover asset, when generated art exists. */
    val coverPath: String = "",
) {
    val cycleSec: Int get() = phases.sumOf { it.seconds }
}

/**
 * Pattern set: the original's five (4-7-8, diaphragm, kegel-breathing
 * 4-8, alternate-nostril, pursed-lips) plus box, which we already ship.
 * 4-7-8 and 4-8 timings are name-implied (proven); pursed-lips 2/4 and
 * diaphragm 4/6 are our existing timings; alternate-nostril phase values
 * were server-owned in the original, so 4s in / 4s out alternating sides
 * is our labelled choice.
 */
val breathPatternSpecs: List<BreathPatternSpec> = listOf(
    BreathPatternSpec(
        id = "4-7-8",
        name = "4-7-8",
        detail = "In for 4, hold for 7, out for 8. The classic wind-down.",
        phases = listOf(
            BreathPhaseSpec("Breathe in", 4, 1f),
            BreathPhaseSpec("Hold", 7, 0.7f),
            BreathPhaseSpec("Breathe out", 8, 0.25f),
        ),
        stage = 2,
    ),
    BreathPatternSpec(
        id = "box",
        name = "Box 4-4-4-4",
        detail = "In, hold, out, hold — four counts each. Steady and even.",
        phases = listOf(
            BreathPhaseSpec("Breathe in", 4, 1f),
            BreathPhaseSpec("Hold", 4, 0.7f),
            BreathPhaseSpec("Breathe out", 4, 0.25f),
            BreathPhaseSpec("Hold", 4, 0.4f),
        ),
        stage = 3,
    ),
    BreathPatternSpec(
        id = "kegel-4-8",
        name = "Kegel breathing 4-8",
        detail = "Breathe in and gently squeeze for 4, release and breathe " +
            "out slowly for 8. Pelvic floor and breath, together.",
        phases = listOf(
            BreathPhaseSpec("Breathe in · squeeze", 4, 1f),
            BreathPhaseSpec("Release · breathe out", 8, 0.25f),
        ),
        stage = 1,
        coverPath = "media/stage/breathing-kegel-4-8.webp",
    ),
    BreathPatternSpec(
        id = "alternate-nostril",
        name = "Alternate nostril",
        detail = "Close your right nostril: in through the left for 4, " +
            "switch, out through the right for 4 — then reverse. " +
            "Four counts each way.",
        phases = listOf(
            BreathPhaseSpec("In · left nostril", 4, 1f),
            BreathPhaseSpec("Out · right nostril", 4, 0.25f),
            BreathPhaseSpec("In · right nostril", 4, 1f),
            BreathPhaseSpec("Out · left nostril", 4, 0.25f),
        ),
        stage = 3,
    ),
    BreathPatternSpec(
        id = "pursed-lips",
        name = "Pursed-lips",
        detail = "In through your nose for 2, out slowly through pursed lips for 4.",
        phases = listOf(
            BreathPhaseSpec("Breathe in", 2, 1f),
            BreathPhaseSpec("Breathe out slowly", 4, 0.25f),
        ),
        stage = 3,
    ),
    BreathPatternSpec(
        id = "diaphragm",
        name = "Diaphragm",
        detail = "Hand on your belly. Breathe low and slow — in for 4, out for 6.",
        phases = listOf(
            BreathPhaseSpec("Breathe in", 4, 1f),
            BreathPhaseSpec("Breathe out", 6, 0.25f),
        ),
        stage = 1,
        coverPath = "media/stage/breathing-diaphragm.webp",
    ),
)

/** Stage-visible patterns for pickers; full list stays routable. */
val visibleBreathPatterns: List<BreathPatternSpec>
    get() = breathPatternSpecs.filter {
        com.imkks.menshealth.content.ContentStage.isVisible(it.stage)
    }

fun breathPatternById(id: String?): BreathPatternSpec =
    breathPatternSpecs.firstOrNull { it.id == id }
        ?: visibleBreathPatterns.firstOrNull()
        ?: breathPatternSpecs.first()

/** Breathing is dosed by time (~2 minutes), not a fixed cycle count. */
const val BREATHING_TARGET_SEC = 120

/** Whole cycles needed to reach at least [targetSec] (never under-dose). */
fun breathingCycles(
    pattern: BreathPatternSpec,
    targetSec: Int = BREATHING_TARGET_SEC,
): Int {
    if (pattern.cycleSec <= 0) return 1
    return ceil(targetSec.toDouble() / pattern.cycleSec).toInt().coerceAtLeast(1)
}

/** Full prescribed dose in seconds for [pattern]. */
fun breathingDoseSec(
    pattern: BreathPatternSpec,
    targetSec: Int = BREATHING_TARGET_SEC,
): Int = breathingCycles(pattern, targetSec) * pattern.cycleSec

/**
 * Honest breathing completion: only a full dose, or ≥80% of it, counts
 * as completed (and earns streak credit). Ending earlier is recorded as
 * incomplete with its actual duration — no credit, no shame.
 */
fun breathingCompleted(elapsedSec: Int, doseSec: Int): Boolean {
    if (doseSec <= 0) return false
    return elapsedSec * 5 >= doseSec * 4
}

// ---------------------------------------------------------------------------
// Today suggestion eligibility
// ---------------------------------------------------------------------------

enum class SuggestionKind { BREATHING, FITNESS, TEST, KNOWLEDGE }

/**
 * Inputs for the one rotating Today suggestion. All fields are real,
 * already-logged facts supplied by the caller; nothing is inferred here.
 */
data class SuggestionInputs(
    val epochDay: Long,
    /** Epoch day of the most recent pelvic test, null if never tested. */
    val lastTestEpochDay: Long? = null,
    /** True when the level-up gate's session count is met and only the
     *  pelvic test is still missing (PlanEngine eligibility). */
    val levelGateNeedsTest: Boolean = false,
    val breathingDoneToday: Boolean = false,
    val fitnessDoneToday: Boolean = false,
    val knowledgeDoneToday: Boolean = false,
)

/** Minimum days between pelvic tests before Today suggests another. */
const val TEST_SUGGESTION_MIN_GAP_DAYS = 7L

/**
 * Pelvic test eligibility: never tested (baseline), or ≥7 days since the
 * last test, or the level gate is waiting on it — but never the day
 * after a test, gate or not (a retest that soon proves nothing).
 */
fun testSuggestionEligible(inputs: SuggestionInputs): Boolean {
    val last = inputs.lastTestEpochDay ?: return true
    val daysSince = inputs.epochDay - last
    if (daysSince >= TEST_SUGGESTION_MIN_GAP_DAYS) return true
    return inputs.levelGateNeedsTest && daysSince >= 2
}

/** Every suggestion kind that makes sense today, in rotation order. */
fun eligibleSuggestions(inputs: SuggestionInputs): List<SuggestionKind> = buildList {
    if (!inputs.breathingDoneToday) add(SuggestionKind.BREATHING)
    if (!inputs.fitnessDoneToday) add(SuggestionKind.FITNESS)
    if (!inputs.knowledgeDoneToday) add(SuggestionKind.KNOWLEDGE)
    if (testSuggestionEligible(inputs)) add(SuggestionKind.TEST)
}

/**
 * The one suggestion for today, or null when everything is already done
 * (Today then shows no suggestion card — the hero stays the only CTA).
 * A level gate waiting on a test takes priority; otherwise the choice
 * rotates by date among what's eligible, stable within the day.
 */
fun todaySuggestion(inputs: SuggestionInputs): SuggestionKind? {
    val eligible = eligibleSuggestions(inputs)
    if (eligible.isEmpty()) return null
    if (inputs.levelGateNeedsTest && SuggestionKind.TEST in eligible) {
        return SuggestionKind.TEST
    }
    val index = Math.floorMod(inputs.epochDay, eligible.size.toLong()).toInt()
    return eligible[index]
}
