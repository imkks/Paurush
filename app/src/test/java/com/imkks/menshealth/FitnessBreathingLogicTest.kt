package com.imkks.menshealth

import com.imkks.menshealth.domain.ExerciseDose
import com.imkks.menshealth.domain.FitnessSegmentKind
import com.imkks.menshealth.domain.SuggestionInputs
import com.imkks.menshealth.domain.SuggestionKind
import com.imkks.menshealth.domain.breathPatternById
import com.imkks.menshealth.domain.breathPatternSpecs
import com.imkks.menshealth.domain.breathingCompleted
import com.imkks.menshealth.domain.breathingCycles
import com.imkks.menshealth.domain.breathingDoseSec
import com.imkks.menshealth.domain.eligibleSuggestions
import com.imkks.menshealth.domain.fitnessCompleted
import com.imkks.menshealth.domain.fitnessDoseSec
import com.imkks.menshealth.domain.fitnessPlannedSec
import com.imkks.menshealth.domain.fitnessSegments
import com.imkks.menshealth.domain.programDifficultyLabel
import com.imkks.menshealth.domain.repAt
import com.imkks.menshealth.domain.testSuggestionEligible
import com.imkks.menshealth.domain.todaySuggestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Audit §3/§6/§8: fitness dose sequencing, breathing dose/completion,
 *  Today suggestion eligibility. */
class FitnessBreathingLogicTest {

    // Seed-shaped fixtures (get-plan-tab.json pivot values).
    private val abdomen = listOf(
        ExerciseDose("Double Heel Taps", repeat = 10, durationSec = 50),
        ExerciseDose("Pelvic Tilt", repeat = 10, durationSec = 40),
        ExerciseDose("Sit-Up", repeat = 10, durationSec = 40),
    )
    private val donkeyKicks = ExerciseDose(
        "Donkey Kicks", repeat = 12, durationSec = 24, bilateral = true,
    )
    private val plank = ExerciseDose(
        "Plank", repeat = 1, durationSec = 30,
        holdAtSec = 2, holdDurationSec = 29,
    )
    private val sidePlank = ExerciseDose(
        "Side Plank", repeat = 1, durationSec = 60, bilateral = true,
        holdAtSec = 1, holdDurationSec = 29,
    )

    // -- Fitness sequencing --------------------------------------------------

    @Test
    fun `sequences all exercises with transitions between, none before first`() {
        val segments = fitnessSegments(abdomen)
        assertEquals(
            listOf(
                FitnessSegmentKind.WORK,
                FitnessSegmentKind.TRANSITION,
                FitnessSegmentKind.WORK,
                FitnessSegmentKind.TRANSITION,
                FitnessSegmentKind.WORK,
            ),
            segments.map { it.kind },
        )
        assertEquals(listOf(0, 1, 1, 2, 2), segments.map { it.exerciseIndex })
        // Transitions are the ~3s next-exercise rest.
        assertTrue(
            segments.filter { it.kind == FitnessSegmentKind.TRANSITION }
                .all { it.seconds == 3 },
        )
        assertEquals(50 + 3 + 40 + 3 + 40, fitnessPlannedSec(abdomen))
        assertEquals(130, fitnessDoseSec(abdomen))
    }

    @Test
    fun `work segments carry prescribed reps and duration, no sets`() {
        val work = fitnessSegments(abdomen)
            .filter { it.kind == FitnessSegmentKind.WORK }
        assertEquals(listOf(10, 10, 10), work.map { it.reps })
        assertEquals(listOf(50, 40, 40), work.map { it.seconds })
    }

    @Test
    fun `bilateral splits duration across sides with one change-sides pause`() {
        val segments = fitnessSegments(listOf(donkeyKicks))
        assertEquals(
            listOf(
                FitnessSegmentKind.WORK,
                FitnessSegmentKind.CHANGE_SIDES,
                FitnessSegmentKind.WORK,
            ),
            segments.map { it.kind },
        )
        val work = segments.filter { it.kind == FitnessSegmentKind.WORK }
        // duration is the total across sides: 24s = 12s + 12s, 12 reps each.
        assertEquals(listOf(12, 12), work.map { it.seconds })
        assertEquals(listOf(12, 12), work.map { it.reps })
        assertEquals(listOf(0, 1), work.map { it.side })
    }

    @Test
    fun `non-bilateral never gets a change-sides pause`() {
        val segments = fitnessSegments(abdomen + plank)
        assertTrue(segments.none { it.kind == FitnessSegmentKind.CHANGE_SIDES })
    }

    @Test
    fun `odd bilateral duration splits without losing seconds`() {
        val dose = ExerciseDose("Odd", repeat = 5, durationSec = 25, bilateral = true)
        val work = fitnessSegments(listOf(dose))
            .filter { it.kind == FitnessSegmentKind.WORK }
        assertEquals(25, work.sumOf { it.seconds })
    }

    @Test
    fun `hold exercise pauses at hold_at for hold_duration, clamped to dose`() {
        val segments = fitnessSegments(listOf(plank))
        // hold_at 2 + hold 29 in a 30s dose: hold clamps to 28, no tail.
        assertEquals(
            listOf(FitnessSegmentKind.WORK, FitnessSegmentKind.HOLD),
            segments.map { it.kind },
        )
        assertEquals(2, segments[0].seconds)
        assertEquals(28, segments[1].seconds)
        assertEquals(30, segments.sumOf { it.seconds })
        assertEquals(0, segments[1].reps)
    }

    @Test
    fun `bilateral hold repeats per side with change-sides between`() {
        val segments = fitnessSegments(listOf(sidePlank))
        assertEquals(
            listOf(
                FitnessSegmentKind.WORK, FitnessSegmentKind.HOLD,
                FitnessSegmentKind.CHANGE_SIDES,
                FitnessSegmentKind.WORK, FitnessSegmentKind.HOLD,
            ),
            segments.map { it.kind },
        )
        val holds = segments.filter { it.kind == FitnessSegmentKind.HOLD }
        assertEquals(listOf(29, 29), holds.map { it.seconds })
        assertEquals(listOf(0, 1), holds.map { it.side })
    }

    @Test
    fun `rep pacing spreads reps evenly and clamps`() {
        val segment = fitnessSegments(listOf(abdomen[0])).single()
        assertEquals(1, repAt(segment, 0))
        assertEquals(1, repAt(segment, 4)) // 10 reps / 50s = 5s per rep
        assertEquals(2, repAt(segment, 5))
        assertEquals(10, repAt(segment, 49))
        assertEquals(10, repAt(segment, 50))
        assertEquals(10, repAt(segment, 999))
        val hold = fitnessSegments(listOf(plank))
            .first { it.kind == FitnessSegmentKind.HOLD }
        assertEquals(0, repAt(hold, 10))
    }

    @Test
    fun `empty program sequences to nothing`() {
        assertTrue(fitnessSegments(emptyList()).isEmpty())
        assertEquals(0, fitnessPlannedSec(emptyList()))
    }

    @Test
    fun `fitness completion needs all exercises or 80 percent of dose`() {
        // All exercises done counts even if paced faster than planned.
        assertTrue(fitnessCompleted(600, actualSec = 300, exercisesDone = 6, exercisesTotal = 6))
        // ≥80% of planned dose counts when ending early.
        assertTrue(fitnessCompleted(600, actualSec = 480, exercisesDone = 5, exercisesTotal = 6))
        assertFalse(fitnessCompleted(600, actualSec = 479, exercisesDone = 5, exercisesTotal = 6))
        // Skipping everything quickly never counts.
        assertFalse(fitnessCompleted(600, actualSec = 30, exercisesDone = 0, exercisesTotal = 6))
        assertFalse(fitnessCompleted(0, actualSec = 0, exercisesDone = 0, exercisesTotal = 0))
    }

    @Test
    fun `difficulty labels cover the seed scale`() {
        assertEquals("Gentle", programDifficultyLabel(1))
        assertEquals("Moderate", programDifficultyLabel(2))
        assertEquals("Challenging", programDifficultyLabel(3))
    }

    @Test
    fun `dose labels state reps, sides and holds honestly`() {
        assertEquals("12 reps / side · ~24s", donkeyKicks.doseLabel)
        assertEquals("Hold 29s / side · ~60s", sidePlank.doseLabel)
        assertEquals("10 reps · ~50s", abdomen[0].doseLabel)
    }

    // -- Breathing -------------------------------------------------------------

    @Test
    fun `pattern set includes original five plus box`() {
        assertEquals(
            listOf(
                "4-7-8", "box", "kegel-4-8",
                "alternate-nostril", "pursed-lips", "diaphragm",
            ),
            breathPatternSpecs.map { it.id },
        )
        // Unknown / missing route arg falls back to 4-7-8, never crashes.
        assertEquals("kegel-4-8", breathPatternById(null).id)
        assertEquals("kegel-4-8", breathPatternById("nope").id)
        assertEquals("box", breathPatternById("box").id)
    }

    @Test
    fun `kegel breathing is 4 in squeeze, 8 out release`() {
        val pattern = breathPatternById("kegel-4-8")
        assertEquals(listOf(4, 8), pattern.phases.map { it.seconds })
        assertTrue(pattern.phases[0].label.contains("squeeze"))
        assertTrue(pattern.phases[1].label.contains("Release"))
    }

    @Test
    fun `alternate nostril alternates sides at 4 counts each way`() {
        val pattern = breathPatternById("alternate-nostril")
        assertEquals(listOf(4, 4, 4, 4), pattern.phases.map { it.seconds })
        assertEquals(
            listOf(
                "In · left nostril", "Out · right nostril",
                "In · right nostril", "Out · left nostril",
            ),
            pattern.phases.map { it.label },
        )
    }

    @Test
    fun `dose is about two minutes of whole cycles for every pattern`() {
        for (pattern in breathPatternSpecs) {
            val dose = breathingDoseSec(pattern)
            assertTrue(
                "${pattern.id} dose $dose under-dosed",
                dose >= 120,
            )
            assertTrue(
                "${pattern.id} dose $dose over-dosed",
                dose < 120 + pattern.cycleSec,
            )
            assertEquals(dose, breathingCycles(pattern) * pattern.cycleSec)
        }
        // Spot checks (was: fixed 4 cycles = 76/64/24/40s).
        assertEquals(7, breathingCycles(breathPatternById("4-7-8"))) // 133s
        assertEquals(8, breathingCycles(breathPatternById("box"))) // 128s
        assertEquals(20, breathingCycles(breathPatternById("pursed-lips"))) // 120s
        assertEquals(10, breathingCycles(breathPatternById("kegel-4-8"))) // 120s
    }

    @Test
    fun `breathing completion only at full or 80 percent of dose`() {
        assertFalse(breathingCompleted(elapsedSec = 1, doseSec = 120))
        assertFalse(breathingCompleted(elapsedSec = 95, doseSec = 120))
        assertTrue(breathingCompleted(elapsedSec = 96, doseSec = 120)) // exactly 80%
        assertTrue(breathingCompleted(elapsedSec = 120, doseSec = 120))
        assertFalse(breathingCompleted(elapsedSec = 0, doseSec = 0))
    }

    // -- Today suggestion eligibility -------------------------------------------

    @Test
    fun `fitness is in the rotation and rotation is stable within a day`() {
        val seen = (0L..30L).map { day ->
            todaySuggestion(SuggestionInputs(epochDay = day, lastTestEpochDay = day))
        }.toSet()
        assertTrue(SuggestionKind.FITNESS in seen)
        assertTrue(SuggestionKind.BREATHING in seen)
        assertTrue(SuggestionKind.KNOWLEDGE in seen)
        // Tested today: test never suggested.
        assertFalse(SuggestionKind.TEST in seen)
        val inputs = SuggestionInputs(epochDay = 100, lastTestEpochDay = 100)
        assertEquals(todaySuggestion(inputs), todaySuggestion(inputs))
    }

    @Test
    fun `pelvic test suggested only after 7 days, never the day after`() {
        fun eligible(daysSince: Long, gate: Boolean = false) =
            testSuggestionEligible(
                SuggestionInputs(
                    epochDay = 100,
                    lastTestEpochDay = 100 - daysSince,
                    levelGateNeedsTest = gate,
                ),
            )
        assertFalse(eligible(0))
        assertFalse(eligible(1)) // no nag day after test
        assertFalse(eligible(6))
        assertTrue(eligible(7))
        assertTrue(eligible(30))
        // Never tested: baseline is eligible.
        assertTrue(
            testSuggestionEligible(SuggestionInputs(epochDay = 100)),
        )
    }

    @Test
    fun `level gate needing a test overrides the gap but not next-day nag`() {
        fun eligible(daysSince: Long) = testSuggestionEligible(
            SuggestionInputs(
                epochDay = 100,
                lastTestEpochDay = 100 - daysSince,
                levelGateNeedsTest = true,
            ),
        )
        assertFalse(eligible(0))
        assertFalse(eligible(1))
        assertTrue(eligible(2))
        assertTrue(eligible(6))
    }

    @Test
    fun `gate-waiting test takes priority over rotation`() {
        val inputs = SuggestionInputs(
            epochDay = 100,
            lastTestEpochDay = 90,
            levelGateNeedsTest = true,
        )
        assertEquals(SuggestionKind.TEST, todaySuggestion(inputs))
    }

    @Test
    fun `done-today kinds drop out and all-done yields no suggestion`() {
        val inputs = SuggestionInputs(
            epochDay = 100,
            lastTestEpochDay = 100,
            breathingDoneToday = true,
            fitnessDoneToday = true,
        )
        assertEquals(listOf(SuggestionKind.KNOWLEDGE), eligibleSuggestions(inputs))
        assertEquals(SuggestionKind.KNOWLEDGE, todaySuggestion(inputs))

        val allDone = inputs.copy(knowledgeDoneToday = true)
        assertTrue(eligibleSuggestions(allDone).isEmpty())
        assertNull(todaySuggestion(allDone))
    }
}
