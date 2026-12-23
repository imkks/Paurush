package com.imkks.menshealth

import com.imkks.menshealth.domain.Phase
import com.imkks.menshealth.domain.PlanEngine
import com.imkks.menshealth.domain.PlayerEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerEngineTest {

    @Test
    fun steps_level1_squeezeRelaxPairsThenDone() {
        val p = PlanEngine.prescriptions[0] // 4s/4s × 12, 1 set, no flicks
        val steps = PlayerEngine.stepsFor(p)
        assertEquals(25, steps.size) // 12 squeeze + 12 relax + done
        assertEquals(Phase.SQUEEZE, steps[0].phase)
        assertEquals(4, steps[0].seconds)
        assertEquals(1, steps[0].rep)
        assertEquals(12, steps[0].totalReps)
        assertEquals(Phase.RELAX, steps[1].phase)
        assertEquals(4, steps[1].seconds)
        assertEquals(Phase.DONE, steps.last().phase)
        assertEquals(0, steps.last().seconds)
        assertTrue(steps.none { it.phase == Phase.REST || it.phase == Phase.FLICK })
        assertEquals(96, PlayerEngine.totalSeconds(steps))
        assertEquals(p.durationSec, PlayerEngine.totalSeconds(steps))
    }

    @Test
    fun steps_multiSet_restBetweenSetsAndFlicksAtEnd() {
        val p = PlanEngine.prescriptions[2] // L3: 6s/4s × 10 × 2 sets, 8 flicks
        val steps = PlayerEngine.stepsFor(p)

        val rests = steps.filter { it.phase == Phase.REST }
        // Between sets, plus a rest before the flick block.
        assertEquals(2, rests.size)
        assertEquals(PlayerEngine.REST_BETWEEN_SETS_SEC, rests[0].seconds)
        assertEquals(10, rests[0].rep) // after rep 10 of 20
        assertEquals(20, rests[0].totalReps)
        assertEquals(PlayerEngine.REST_BEFORE_FLICKS_SEC, rests[1].seconds)
        assertEquals(20, rests[1].rep)

        val flicks = steps.filter { it.phase == Phase.FLICK }
        assertEquals(8, flicks.size)
        assertTrue(flicks.all { it.seconds == 1 && it.totalReps == 8 })
        assertEquals((1..8).toList(), flicks.map { it.rep })
        // Flicks come after all main reps, before DONE.
        val firstFlickIndex = steps.indexOfFirst { it.phase == Phase.FLICK }
        assertTrue(steps.drop(firstFlickIndex).none { it.phase == Phase.SQUEEZE })

        assertEquals(Phase.DONE, steps.last().phase)
        assertEquals(1, steps.count { it.phase == Phase.DONE })
        // Timed total = prescription duration + set rest + flick rest.
        assertEquals(
            p.durationSec + PlayerEngine.REST_BETWEEN_SETS_SEC +
                PlayerEngine.REST_BEFORE_FLICKS_SEC,
            PlayerEngine.totalSeconds(steps),
        )
        // Flicks never start straight off the last relax.
        val beforeFlicks = steps[firstFlickIndex - 1]
        assertEquals(Phase.REST, beforeFlicks.phase)
        assertEquals(PlayerEngine.REST_BEFORE_FLICKS_SEC, beforeFlicks.seconds)
    }

    @Test
    fun steps_allPrescriptions_squeezeCountAndDurationMatch() {
        for (p in PlanEngine.prescriptions) {
            val steps = PlayerEngine.stepsFor(p)
            val squeezes = steps.count { it.phase == Phase.SQUEEZE || it.phase == Phase.FLICK }
            assertEquals("level ${p.level} squeezes", p.totalSqueezes, squeezes)
            assertEquals(
                "level ${p.level} duration",
                p.durationSec +
                    PlayerEngine.REST_BETWEEN_SETS_SEC * (p.sets - 1) +
                    if (p.quickFlicks > 0) PlayerEngine.REST_BEFORE_FLICKS_SEC else 0,
                PlayerEngine.totalSeconds(steps),
            )
            // Get-ready is a session-machine state, never a step.
            assertTrue(steps.none { it.phase == Phase.GET_READY })
            // Main reps are numbered 1..sets×reps in order.
            val squeezeReps = steps.filter { it.phase == Phase.SQUEEZE }.map { it.rep }
            assertEquals((1..p.sets * p.reps).toList(), squeezeReps)
        }
    }

    @Test
    fun steps_quick60_scalesRepsToFitAbout60s() {
        val l1 = PlanEngine.prescriptions[0] // 8s cycle -> 7 reps = 56s
        val steps = PlayerEngine.stepsFor(l1, quickSeconds = 60)
        assertEquals(7, steps.count { it.phase == Phase.SQUEEZE })
        assertEquals(56, PlayerEngine.totalSeconds(steps))
        assertTrue(steps.none { it.phase == Phase.REST || it.phase == Phase.FLICK })
        assertEquals(Phase.DONE, steps.last().phase)
        assertEquals(7, steps.last().totalReps)

        val l5 = PlanEngine.prescriptions[4] // 15s cycle -> 4 reps = 60s
        val l5Steps = PlayerEngine.stepsFor(l5, quickSeconds = 60)
        assertEquals(4, l5Steps.count { it.phase == Phase.SQUEEZE })
        assertEquals(60, PlayerEngine.totalSeconds(l5Steps))
    }

    @Test
    fun steps_quick_neverExceedsPrescription_andAtLeastOneRep() {
        val l1 = PlanEngine.prescriptions[0]
        // A generous quick budget caps at the prescribed reps.
        val capped = PlayerEngine.stepsFor(l1, quickSeconds = 600)
        assertEquals(12, capped.count { it.phase == Phase.SQUEEZE })
        // A tiny budget still gives one full rep.
        val tiny = PlayerEngine.stepsFor(l1, quickSeconds = 5)
        assertEquals(1, tiny.count { it.phase == Phase.SQUEEZE })
        assertEquals(8, PlayerEngine.totalSeconds(tiny))
    }

    @Test
    fun steps_quickNullOrNonPositive_isNormalSession() {
        val p = PlanEngine.prescriptions[1]
        assertEquals(PlayerEngine.stepsFor(p), PlayerEngine.stepsFor(p, quickSeconds = null))
        assertEquals(PlayerEngine.stepsFor(p), PlayerEngine.stepsFor(p, quickSeconds = 0))
    }
}
