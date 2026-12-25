package com.imkks.menshealth.session

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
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

/** Breathing gong tracks bundled under assets/media/audio/gongs/. */
enum class BreathingGong { FOUR_SEVEN_EIGHT, DIAPHRAGM, KEGEL_4_8, NOSTRIL, PURSED_LIPS }

/**
 * Bundled cue assets (assets/media/audio/, see docs/assets-inventory.md
 * for provenance). Pure path mapping, unit-testable. The original app's
 * voice cues: squeeze-start, relax, exercise-start, challenge-complete,
 * a count tick, and spoken English counts 1–20. There is no spoken
 * "rest" cue in the original, so REST uses the soft count tick.
 */
object CueAssets {
    private const val CUES = "media/audio/cues"
    private const val GONGS = "media/audio/gongs"

    fun phaseAsset(phase: Phase): String = when (phase) {
        Phase.GET_READY -> "$CUES/get-ready.mp3"
        Phase.SQUEEZE -> "$CUES/squeeze.mp3"
        Phase.RELAX -> "$CUES/relax.mp3"
        Phase.REST -> "$CUES/tick.mp3"
        Phase.FLICK -> "$CUES/flick.mp3"
        Phase.DONE -> "$CUES/complete.mp3"
    }

    /** Spoken English count for 1–20; null outside that range. */
    fun countAsset(count: Int): String? =
        if (count in 1..20) {
            "$CUES/count-${count.toString().padStart(2, '0')}.mp3"
        } else {
            null
        }

    fun gongAsset(gong: BreathingGong): String = when (gong) {
        BreathingGong.FOUR_SEVEN_EIGHT -> "$GONGS/478.mp3"
        BreathingGong.DIAPHRAGM -> "$GONGS/diaphragm.mp3"
        BreathingGong.KEGEL_4_8 -> "$GONGS/kegel-breathing-4-8.mp3"
        BreathingGong.NOSTRIL -> "$GONGS/nostril.mp3"
        BreathingGong.PURSED_LIPS -> "$GONGS/pursed-lips.mp3"
    }
}

/**
 * Phase cues, owned by the session service so they fire with the screen
 * off. One cue source, no doubles with the screen.
 *
 * Audible cues live in [CueMode.TONES] (the existing audible mode; there
 * is no separate voice mode in the profile): it now plays the bundled
 * voice/tick cues from [CueAssets], falling back to the previous
 * [ToneGenerator] beeps if an asset is missing or playback fails.
 * VIBRATION and SILENT never play audio.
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

    /** Player for the currently sounding bundled cue, if any. */
    private var cuePlayer: MediaPlayer? = null

    fun cueForPhase(phase: Phase) {
        when (cueMode) {
            CueMode.SILENT -> Unit
            CueMode.TONES -> {
                if (!playAsset(CueAssets.phaseAsset(phase), speech = true)) {
                    playTone(
                        when (phase) {
                            Phase.SQUEEZE, Phase.FLICK -> ToneGenerator.TONE_PROP_BEEP
                            else -> ToneGenerator.TONE_PROP_BEEP2
                        },
                        180,
                    )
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

    /**
     * Spoken English count (1–20) for audible mode; a tick tone outside
     * that range or if the asset fails. No-op in VIBRATION/SILENT.
     * Additive: the service may call this per countdown second.
     */
    fun cueCount(count: Int) {
        if (cueMode != CueMode.TONES) return
        val asset = CueAssets.countAsset(count)
        if (asset == null || !playAsset(asset, speech = true)) {
            playTone(ToneGenerator.TONE_PROP_BEEP2, 120)
        }
    }

    /**
     * Breathing gong track for audible mode (10–22 s guided cycle from
     * the original; track length matches the pattern cycle for 4-7-8 /
     * diaphragm / kegel 4-8). With [loop] it repeats for the whole
     * ~2-minute dose instead of falling silent after one cycle — the
     * breathing player loops it and stops it on pause/finish/leave via
     * [pauseBreathingGong]/[stopBreathingGong]. No-op in
     * VIBRATION/SILENT; [stopAll] also cuts it.
     */
    fun cueBreathingGong(gong: BreathingGong, loop: Boolean = false) {
        if (cueMode != CueMode.TONES) return
        if (!playAsset(CueAssets.gongAsset(gong), speech = false, loop = loop)) {
            playTone(ToneGenerator.TONE_PROP_ACK, 300)
        }
    }

    /** Pause the breathing gong in place (player paused). Best-effort. */
    @Synchronized
    fun pauseBreathingGong() {
        try {
            if (cuePlayer?.isPlaying == true) cuePlayer?.pause()
        } catch (e: Exception) {
            // Best-effort, as everywhere in this class.
        }
    }

    /**
     * Resume a paused breathing gong from where it paused. Returns
     * false when there is no live gong player (never started, errored,
     * or already stopped) so the caller can start it afresh.
     */
    @Synchronized
    fun resumeBreathingGong(): Boolean {
        val player = cuePlayer ?: return false
        return try {
            if (!player.isPlaying) player.start()
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Stop the breathing gong now (finish / leave). Best-effort. */
    fun stopBreathingGong() {
        stopCuePlayer()
    }

    /** Completion cue: bundled voice cue, or a two-pulse "done" buzz. */
    fun cueCompleted() {
        when (cueMode) {
            CueMode.SILENT -> Unit
            CueMode.TONES -> {
                if (!playAsset(CueAssets.phaseAsset(Phase.DONE), speech = true)) {
                    playTone(ToneGenerator.TONE_PROP_ACK, 300)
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
     * Stop any running cue immediately: hold pulse cancelled, tone and
     * bundled-cue playback cut. Called on pause, end, interruption and
     * finish so cues never leak past the state that asked for them.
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
        stopCuePlayer()
        try {
            toneGenerator?.stopTone()
        } catch (e: Exception) {
            // Best-effort, as above.
        }
    }

    private fun playTone(tone: Int, durationMs: Int) {
        try {
            toneGenerator?.startTone(tone, durationMs)
        } catch (e: Exception) {
            // Audio is a cue, never a reason to break the session.
        }
    }

    /**
     * Play a bundled asset cue, replacing any cue still sounding (a new
     * phase must never queue behind the previous voice line). Returns
     * false when the asset is missing or playback fails, so the caller
     * falls back to a tone.
     */
    @Synchronized
    private fun playAsset(assetPath: String, speech: Boolean, loop: Boolean = false): Boolean {
        stopCuePlayerLocked()
        return try {
            val player = MediaPlayer()
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(
                        if (speech) {
                            AudioAttributes.CONTENT_TYPE_SPEECH
                        } else {
                            AudioAttributes.CONTENT_TYPE_MUSIC
                        },
                    )
                    .build(),
            )
            appContext.assets.openFd(assetPath).use { fd ->
                player.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            }
            player.isLooping = loop
            player.setOnCompletionListener { finished ->
                synchronized(this) {
                    if (cuePlayer === finished) cuePlayer = null
                }
                try {
                    finished.release()
                } catch (e: Exception) {
                    // Already released; nothing to do.
                }
            }
            player.setOnErrorListener { failed, _, _ ->
                synchronized(this) {
                    if (cuePlayer === failed) cuePlayer = null
                }
                try {
                    failed.release()
                } catch (e: Exception) {
                    // Already released; nothing to do.
                }
                true
            }
            player.prepare()
            player.start()
            cuePlayer = player
            true
        } catch (e: Exception) {
            // Missing asset / codec failure: caller falls back to a tone.
            false
        }
    }

    @Synchronized
    private fun stopCuePlayer() = stopCuePlayerLocked()

    /** Caller must hold this instance's monitor (or be [stopCuePlayer]). */
    private fun stopCuePlayerLocked() {
        val player = cuePlayer ?: return
        cuePlayer = null
        try {
            if (player.isPlaying) player.stop()
        } catch (e: Exception) {
            // Best-effort, as above.
        }
        try {
            player.release()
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
     * cue finish on its own (the waveform is system-side and the voice
     * player releases itself on completion); every other exit stops
     * cues immediately.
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
