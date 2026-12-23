package com.imkks.menshealth.session

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.imkks.menshealth.domain.CueMode
import com.imkks.menshealth.domain.Phase

/**
 * Pure hold-pulse waveform sizing (unit-testable, no Android).
 *
 * The original pulsed a medium impact every 100 ms through the whole
 * hold (audit §2) — eyes-free, but a battery and annoyance cost. Ours:
 * one short pulse every [CYCLE_MS] (90 ms on, 510 ms off), medium
 * amplitude, sized to the hold's remaining time so the waveform stops
 * itself at phase end even if a tick is delayed. A 10s hold is ~17
 * short pulses instead of ~100.
 */
object HoldPulsePattern {
    const val PULSE_MS = 90L
    const val GAP_MS = 510L
    const val CYCLE_MS = PULSE_MS + GAP_MS
    const val AMPLITUDE = 140
    const val FLICK_AMPLITUDE = 255
    const val FLICK_MS = 180L

    /** Number of pulses that fit in [durationMs] (first pulse at t=0). */
    fun pulseCount(durationMs: Long): Int =
        if (durationMs <= 0L) 0 else ((durationMs - 1L) / CYCLE_MS + 1L).toInt()

    /**
     * Waveform timings for [durationMs]: [0, pulse, gap, pulse, …],
     * truncated so total length never exceeds the hold. Empty when
     * there is nothing to pulse.
     */
    fun timings(durationMs: Long): LongArray {
        if (durationMs <= 0L) return LongArray(0)
        val out = mutableListOf(0L)
        var remaining = durationMs
        while (remaining > 0L) {
            val on = minOf(PULSE_MS, remaining)
            out += on
            remaining -= on
            if (remaining <= 0L) break
            val off = minOf(GAP_MS, remaining)
            out += off
            remaining -= off
        }
        return out.toLongArray()
    }

    /** Amplitudes matching [timings]: 0 for waits/gaps, [AMPLITUDE] on. */
    fun amplitudes(durationMs: Long): IntArray {
        val timings = timings(durationMs)
        return IntArray(timings.size) { index ->
            // Index 0 is the initial wait; odd indices are pulses.
            if (index % 2 == 1) AMPLITUDE else 0
        }
    }
}

/**
 * Rotating helper cues (audit §2: one static cue per phase → 2–3 that
 * rotate). Pure and deterministic: the cue for a phase advances with
 * the step index, so consecutive reps teach something slightly
 * different without randomness or state. Get-ready rotates by the
 * countdown second instead (pass seconds-left as [stepIndex]).
 */
object HelperCues {

    private val cues: Map<Phase, List<String>> = mapOf(
        Phase.GET_READY to listOf(
            "Settle in. Shoulders down, jaw soft.",
            "Find the lift — up and in, never pushing down.",
            "Breathe out slowly. First squeeze is coming.",
        ),
        Phase.SQUEEZE to listOf(
            "Lift and hold. Keep breathing.",
            "Up and in — stomach, buttocks and thighs stay soft.",
            "Hold steady. A gentle lift beats a strained one.",
        ),
        Phase.RELAX to listOf(
            "Let go completely. Soft belly, soft jaw.",
            "Feel the drop — the release is half the training.",
            "Full release. Nothing to hold onto here.",
        ),
        Phase.REST to listOf(
            "Rest. Breathe easy — recovery is part of the plan.",
            "Shake it out gently. Next set when the timer says.",
            "Easy breathing. Let the muscle fully reset.",
        ),
        Phase.FLICK to listOf(
            "Quick lift, quick release.",
            "Fast on, fast off — light and snappy.",
            "Flick it up, let it drop. No holding.",
        ),
        Phase.DONE to listOf("Done."),
    )

    fun cuesFor(phase: Phase): List<String> = cues[phase] ?: listOf("Done.")

    fun cueFor(phase: Phase, stepIndex: Int): String {
        val list = cuesFor(phase)
        val index = ((stepIndex % list.size) + list.size) % list.size
        return list[index]
    }
}

/**
 * Phase cues, owned by the session service so they fire with the screen
 * off. One cue source, no doubles with the screen.
 *
 * Hold feel (audit §2): in VIBRATION mode a squeeze is not a single
 * phase-start buzz — [startHoldPulse] runs a repeating short pulse
 * through the whole hold ([HoldPulsePattern]), a flick is one heavy
 * pulse, relax/rest/get-ready are single soft pulses. The service
 * drives the pulse lifecycle from state transitions: start on entering
 * a running squeeze (sized to the time left, so resume mid-hold pulses
 * only the remainder), [stopAll] on pause/end/interruption/finish.
 * In TONES mode phases beep as before (no continuous tone — that would
 * be unbearable); SILENT never cues.
 *
 * Cues are best-effort: any audio/vibrator failure is swallowed, never a
 * reason to break the session.
 */
class SessionCues(context: Context, private val cueMode: CueMode) {

    private val appContext: Context = context.applicationContext

    private val toneGenerator: ToneGenerator? = if (cueMode == CueMode.TONES) {
        try {
            ToneGenerator(AudioManager.STREAM_MUSIC, 60)
        } catch (e: Exception) {
            null
        }
    } else {
        null
    }

    /** True while a hold pulse waveform is (believed to be) running. */
    private var holdPulseActive = false

    fun cueForPhase(phase: Phase) {
        when (cueMode) {
            CueMode.SILENT -> Unit
            CueMode.TONES -> {
                try {
                    val tone = when (phase) {
                        Phase.SQUEEZE, Phase.FLICK -> ToneGenerator.TONE_PROP_BEEP
                        else -> ToneGenerator.TONE_PROP_BEEP2
                    }
                    toneGenerator?.startTone(tone, 180)
                } catch (e: Exception) {
                    // Audio is a cue, never a reason to break the session.
                }
            }
            CueMode.VIBRATION -> {
                try {
                    when (phase) {
                        // The continuous pulse is started by the service's
                        // state sync (it knows the exact time left); a
                        // phase-start buzz here would double the first pulse.
                        Phase.SQUEEZE -> Unit
                        // Single heavy pulse, like the original's squeeze.
                        Phase.FLICK -> vibrateOneShot(
                            HoldPulsePattern.FLICK_MS,
                            HoldPulsePattern.FLICK_AMPLITUDE,
                        )
                        Phase.RELAX -> vibrateOneShot(60L, 90)
                        Phase.GET_READY -> vibrateOneShot(50L, 80)
                        Phase.REST -> vibrateOneShot(40L, 70)
                        Phase.DONE -> Unit
                    }
                } catch (e: Exception) {
                    // Missing VIBRATE permission etc. must not break the player.
                }
            }
        }
    }

    /** Completion cue: a small two-pulse "done", distinct from phases. */
    fun cueCompleted() {
        when (cueMode) {
            CueMode.SILENT -> Unit
            CueMode.TONES -> {
                try {
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 300)
                } catch (e: Exception) {
                    // Best-effort, as above.
                }
            }
            CueMode.VIBRATION -> {
                try {
                    vibrator()?.vibrate(
                        VibrationEffect.createWaveform(
                            longArrayOf(0, 120, 80, 180),
                            intArrayOf(0, 160, 0, 200),
                            -1,
                        ),
                    )
                    holdPulseActive = false
                } catch (e: Exception) {
                    // Best-effort, as above.
                }
            }
        }
    }

    /**
     * Start (or restart) the continuous hold pulse for [remainingMs].
     * No-op outside VIBRATION mode. Restarting replaces the waveform, so
     * resume-after-pause pulses exactly the time left in the hold.
     */
    fun startHoldPulse(remainingMs: Long) {
        if (cueMode != CueMode.VIBRATION || remainingMs <= 0L) return
        try {
            val timings = HoldPulsePattern.timings(remainingMs)
            if (timings.isEmpty()) return
            vibrator()?.vibrate(
                VibrationEffect.createWaveform(
                    timings,
                    HoldPulsePattern.amplitudes(remainingMs),
                    -1,
                ),
            )
            holdPulseActive = true
        } catch (e: Exception) {
            holdPulseActive = false
        }
    }

    /**
     * Stop any running cue immediately: hold pulse cancelled, tone cut.
     * Called on pause, end, interruption and finish so vibration never
     * leaks past the state that asked for it.
     */
    fun stopAll() {
        if (cueMode == CueMode.VIBRATION) {
            try {
                vibrator()?.cancel()
            } catch (e: Exception) {
                // Nothing sensible to do if cancel itself fails.
            }
        }
        holdPulseActive = false
        try {
            toneGenerator?.stopTone()
        } catch (e: Exception) {
            // Best-effort, as above.
        }
    }

    val isHoldPulseActive: Boolean get() = holdPulseActive

    private fun vibrateOneShot(durationMs: Long, amplitude: Int) {
        vibrator()?.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
    }

    private fun vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    /**
     * Release resources. [stopCues] false lets a just-fired completion
     * waveform finish on its own (it is system-side and self-ending);
     * every other exit stops cues immediately.
     */
    fun release(stopCues: Boolean = true) {
        if (stopCues) stopAll()
        try {
            toneGenerator?.release()
        } catch (e: Exception) {
            // Nothing sensible to do if release itself fails.
        }
    }
}
