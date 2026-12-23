package com.imkks.menshealth

import com.imkks.menshealth.domain.Phase
import com.imkks.menshealth.session.HelperCues
import com.imkks.menshealth.session.HoldPulsePattern
import com.imkks.menshealth.ui.screens.ResetCleanup
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Player feel: hold-pulse waveform, rotating cues, reset file cleanup. */
class PlayerFeelTest {

    // -- Continuous hold pulse ----------------------------------------------

    @Test
    fun holdPulse_pulsesThroughWholeHold() {
        // 4s hold: pulses at 0, 600, 1200, … 3600 = 7 pulses.
        assertEquals(7, HoldPulsePattern.pulseCount(4_000))
        val timings = HoldPulsePattern.timings(4_000)
        val amplitudes = HoldPulsePattern.amplitudes(4_000)
        assertEquals(timings.size, amplitudes.size)
        // Waveform never outlives the hold.
        assertEquals(4_000L, timings.sum())
        // First entry is the zero wait; pulses are short, gaps long.
        assertEquals(0L, timings[0])
        assertEquals(HoldPulsePattern.PULSE_MS, timings[1])
        assertEquals(HoldPulsePattern.GAP_MS, timings[2])
        // Amplitudes: medium on pulses, silent on waits/gaps.
        assertEquals(0, amplitudes[0])
        assertEquals(HoldPulsePattern.AMPLITUDE, amplitudes[1])
        assertEquals(0, amplitudes[2])
        assertTrue(HoldPulsePattern.AMPLITUDE in 1..254)
    }

    @Test
    fun holdPulse_batterySaneVsOriginal() {
        // Original: medium impact every 100ms -> ~100 pulses in a 10s
        // hold. Ours is an order of magnitude fewer, still continuous.
        val ours = HoldPulsePattern.pulseCount(10_000)
        assertTrue(ours in 10..20)
        assertTrue(HoldPulsePattern.CYCLE_MS >= 500)
    }

    @Test
    fun holdPulse_shortAndEmptyHolds() {
        assertEquals(0, HoldPulsePattern.pulseCount(0))
        assertTrue(HoldPulsePattern.timings(0).isEmpty())
        assertTrue(HoldPulsePattern.amplitudes(-5).isEmpty())
        // 300ms remainder (resume near hold end): one truncated pulse.
        assertEquals(1, HoldPulsePattern.pulseCount(300))
        assertEquals(300L, HoldPulsePattern.timings(300).sum())
        // Exactly one cycle: pulse + gap, no trailing extra pulse.
        assertEquals(1, HoldPulsePattern.pulseCount(HoldPulsePattern.CYCLE_MS))
        assertEquals(2, HoldPulsePattern.pulseCount(HoldPulsePattern.CYCLE_MS + 1))
    }

    @Test
    fun flick_singleHeavyPulse() {
        assertEquals(255, HoldPulsePattern.FLICK_AMPLITUDE)
        assertTrue(HoldPulsePattern.FLICK_MS in 100..300)
    }

    // -- Rotating helper cues -------------------------------------------------

    @Test
    fun helperCues_twoToThreePerPhaseAndRotate() {
        for (phase in Phase.entries) {
            val cues = HelperCues.cuesFor(phase)
            if (phase == Phase.DONE) {
                assertEquals(1, cues.size)
            } else {
                assertTrue("$phase cues", cues.size in 2..3)
                assertEquals("$phase cues distinct", cues.size, cues.distinct().size)
            }
        }
        // Consecutive reps teach different lines; rotation wraps.
        val first = HelperCues.cueFor(Phase.SQUEEZE, 0)
        val second = HelperCues.cueFor(Phase.SQUEEZE, 2)
        assertFalse(first == second)
        assertEquals(
            first,
            HelperCues.cueFor(Phase.SQUEEZE, HelperCues.cuesFor(Phase.SQUEEZE).size),
        )
        // Negative indices (defensive) still resolve.
        assertTrue(HelperCues.cueFor(Phase.RELAX, -1).isNotBlank())
    }

    // -- Reset deletes downloaded files ---------------------------------------

    @Test
    fun resetCleanup_deletesDownloadsTreeOnly() {
        val filesDir = Files.createTempDirectory("menshealth-reset").toFile()
        try {
            val downloads = ResetCleanup.downloadsDir(filesDir)
            val nested = File(downloads, "pack-a/sub").apply { mkdirs() }
            File(nested, "video.mp4").writeText("media")
            File(downloads, "audio.mp3.part").writeText("partial")
            val keep = File(filesDir, "profile.txt").apply { writeText("keep") }

            assertTrue(ResetCleanup.deleteDownloadedFiles(filesDir))
            assertFalse(downloads.exists())
            assertTrue(keep.exists())
            // Idempotent: already-absent is success.
            assertTrue(ResetCleanup.deleteDownloadedFiles(filesDir))
        } finally {
            filesDir.deleteRecursively()
        }
    }
}
