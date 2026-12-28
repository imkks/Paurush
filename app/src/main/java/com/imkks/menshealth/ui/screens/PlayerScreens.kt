package com.imkks.menshealth.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.imkks.menshealth.content.BundledMedia
import com.imkks.menshealth.domain.CueMode
import com.imkks.menshealth.domain.Difficulty
import com.imkks.menshealth.domain.Phase
import com.imkks.menshealth.domain.PlanEngine
import com.imkks.menshealth.domain.PlayerEngine
import com.imkks.menshealth.domain.PelvicTestRecord
import com.imkks.menshealth.domain.Prescription
import com.imkks.menshealth.domain.Profile
import com.imkks.menshealth.domain.SessionRecord
import com.imkks.menshealth.domain.SessionType
import com.imkks.menshealth.domain.StreakState
import com.imkks.menshealth.session.HelperCues
import com.imkks.menshealth.session.PauseReason
import com.imkks.menshealth.session.SessionController
import com.imkks.menshealth.session.SessionStatus
import com.imkks.menshealth.ui.components.AuroraCanvas
import com.imkks.menshealth.ui.components.BundledVideoBox
import com.imkks.menshealth.ui.components.rememberBundledCover
import com.imkks.menshealth.ui.components.GlassCard
import com.imkks.menshealth.ui.components.GlassChip
import com.imkks.menshealth.ui.components.GlassIconButton
import com.imkks.menshealth.ui.components.LivingOrb
import com.imkks.menshealth.ui.components.PrimaryCta
import com.imkks.menshealth.ui.components.SecondaryCta
import com.imkks.menshealth.ui.components.ScreenHeader
import com.imkks.menshealth.ui.theme.Aurora
import com.imkks.menshealth.ui.theme.AuroraMotion
import kotlinx.coroutines.delay

// ---------------------------------------------------------------------------
// Shared small helpers
// ---------------------------------------------------------------------------

private fun formatClock(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    return "${safe / 60}:${(safe % 60).toString().padStart(2, '0')}"
}

@Composable
private fun MutedText(text: String, modifier: Modifier = Modifier, center: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = Aurora.TextMuted,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
        modifier = modifier,
    )
}

@Composable
private fun PrimaryText(text: String, modifier: Modifier = Modifier, center: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = Aurora.TextPrimary,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
        modifier = modifier,
    )
}

// ---------------------------------------------------------------------------
// Kegel player (Living Orb)
// ---------------------------------------------------------------------------

private fun phaseLabel(phase: Phase): String = when (phase) {
    Phase.GET_READY -> "Get ready"
    Phase.SQUEEZE -> "Squeeze"
    Phase.RELAX -> "Relax"
    Phase.REST -> "Rest"
    Phase.FLICK -> "Quick flick"
    Phase.DONE -> "Done"
}

private fun phaseIntensity(phase: Phase): Float = when (phase) {
    Phase.GET_READY -> 0.45f
    Phase.SQUEEZE -> 1f
    Phase.FLICK -> 0.8f
    Phase.RELAX -> 0.25f
    Phase.REST -> 0.15f
    Phase.DONE -> 0.5f
}

/**
 * Player display modes: Orb (breathing light), Anatomy (bundled pelvic-floor
 * animation), and Timer (minimal eyes-on-the-clock countdown).
 */
enum class PlayerDisplayMode { ORB, ANATOMY, TIMER }

private const val DISPLAY_PREFS = "player_display"
private const val DISPLAY_PREFS_KEY = "displayMode"

@Composable
fun PlayerScreen(
    prescription: Prescription,
    quickSeconds: Int?,
    cueMode: CueMode,
    onFinish: (SessionRecord) -> Unit,
    onExit: () -> Unit,
    /**
     * Neutral session-notification wording. Coordinator: pass
     * profile.discreetNotifications from AppNav; default is discreet.
     */
    discreetNotifications: Boolean = true,
    /**
     * Find-your-muscle guide entry (get-ready link, paused link, and the
     * "Didn't understand" early-leave path). Coordinator wiring: pass
     * `{ nav.navigate("findmuscle") }` from AppNav — ideally popping the
     * player route for the early-leave path, since that session has
     * ended. Null hides the links; the reason is still recorded.
     */
    onFindMuscle: (() -> Unit)? = null,
    /**
     * Display mode. Null (default) uses the locally persisted choice
     * (SharedPreferences "player_display"); coordinator wiring: move to
     * Profile + pass initial/onChange here when the profile gains a
     * field — the local store already survives restarts meanwhile.
     */
    initialDisplayMode: PlayerDisplayMode? = null,
    onDisplayModeChange: ((PlayerDisplayMode) -> Unit)? = null,
) {
    // The session itself lives in SessionService (foreground service) so
    // phases, cues and haptics continue screen-off. This screen only
    // renders SessionController.state and sends pause/resume/end commands;
    // leaving it (back, lock, swipe-away) no longer stops the session —
    // re-entering binds to the running session instead of restarting it.
    val steps = remember(prescription, quickSeconds) {
        PlayerEngine.stepsFor(prescription, quickSeconds)
            .filter { it.phase != Phase.DONE }
    }
    val context = LocalContext.current
    val sessionState by SessionController.state.collectAsState()
    val outcome by SessionController.outcome.collectAsState()

    var boundRunId by rememberSaveable { mutableLongStateOf(0L) }
    var startFailed by rememberSaveable { mutableStateOf(false) }
    var showEndDialog by rememberSaveable { mutableStateOf(false) }
    var dialogPaused by rememberSaveable { mutableStateOf(false) }
    var finishedHandled by rememberSaveable { mutableStateOf(false) }
    var showDisplayDialog by rememberSaveable { mutableStateOf(false) }
    var displayDialogPaused by rememberSaveable { mutableStateOf(false) }
    // Early-leave "Didn't understand": end first (record saved by the
    // service), then route to the guide instead of the complete screen.
    var pendingGuide by rememberSaveable { mutableStateOf(false) }

    val displayPrefs = remember(context) {
        context.getSharedPreferences(DISPLAY_PREFS, android.content.Context.MODE_PRIVATE)
    }
    var displayModeName by rememberSaveable {
        mutableStateOf(
            initialDisplayMode?.name
                ?: displayPrefs.getString(DISPLAY_PREFS_KEY, null)
                ?: PlayerDisplayMode.ORB.name,
        )
    }
    val displayMode = PlayerDisplayMode.entries
        .firstOrNull { it.name == displayModeName } ?: PlayerDisplayMode.ORB

    fun setDisplayMode(mode: PlayerDisplayMode) {
        displayModeName = mode.name
        displayPrefs.edit().putString(DISPLAY_PREFS_KEY, mode.name).apply()
        onDisplayModeChange?.invoke(mode)
    }

    // Bind-or-start on entry. boundRunId survives rotation; a fresh entry
    // with a session already running binds to it (startIfIdle returns the
    // active runId) rather than starting a second session.
    LaunchedEffect(Unit) {
        if (steps.isNotEmpty() && boundRunId == 0L && !finishedHandled) {
            val runId = SessionController.startIfIdle(
                context = context,
                prescription = prescription,
                quickSeconds = quickSeconds,
                cueMode = cueMode,
                discreet = discreetNotifications,
            )
            if (runId == null) startFailed = true else boundRunId = runId
        }
    }

    // Terminal outcome for the session this screen is bound to. The
    // service already saved the record; onFinish re-saves the same row id
    // (REPLACE, no duplicate) and navigates to the complete screen. This
    // also fires when the session finished screen-off and the user
    // returns to the player afterwards.
    LaunchedEffect(outcome, boundRunId, pendingGuide) {
        val result = outcome
        if (result != null && boundRunId != 0L && result.runId == boundRunId &&
            !finishedHandled
        ) {
            finishedHandled = true
            SessionController.consumeOutcome(result.runId)
            when {
                // "Didn't understand": record already saved by the
                // service; teach, don't celebrate-screen.
                pendingGuide && onFindMuscle != null -> onFindMuscle()
                result.discarded -> onExit()
                else -> result.record?.let(onFinish)
            }
        }
    }

    fun openEndDialog() {
        // The dialog stops the clock, as before — now via the service.
        if (sessionState?.status == SessionStatus.RUNNING) {
            dialogPaused = true
            SessionController.pause(context)
        }
        showEndDialog = true
    }

    fun closeEndDialog(resume: Boolean) {
        showEndDialog = false
        if (resume && dialogPaused) SessionController.resume(context)
        dialogPaused = false
    }

    // Display-mode picker auto-pauses like the original's modal (and
    // like the end dialog): opening it holds the clock, closing resumes
    // only if this dialog was the thing that paused.
    fun openDisplayDialog() {
        if (sessionState?.status == SessionStatus.RUNNING) {
            displayDialogPaused = true
            SessionController.pause(context)
        }
        showDisplayDialog = true
    }

    fun closeDisplayDialog() {
        showDisplayDialog = false
        if (displayDialogPaused) SessionController.resume(context)
        displayDialogPaused = false
    }

    val reducedMotion = rememberReducedMotion()
    val state = sessionState
    val paused = state?.isPaused == true
    val phase = state?.phase ?: steps.firstOrNull()?.phase ?: Phase.DONE
    val secondsLeft = state?.secondsLeft ?: (steps.firstOrNull()?.seconds ?: 0)
    val squeezesDone = state?.squeezesDone ?: 0
    val displayCueMode = state?.cueMode ?: cueMode
    val orbScale by animateFloatAsState(
        targetValue = if (paused || reducedMotion) {
            1f
        } else {
            0.96f + 0.07f * phaseIntensity(phase)
        },
        animationSpec = tween(
            durationMillis = if (reducedMotion) 0 else AuroraMotion.OrbMs,
            easing = AuroraMotion.Easing,
        ),
        label = "orbScale",
    )

    AuroraCanvas {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(
                    icon = Icons.Filled.Close,
                    contentDescription = "End session",
                    onClick = { if (steps.isEmpty()) onExit() else openEndDialog() },
                )
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val totalSets = if (quickSeconds != null) 1 else prescription.sets
                    val currentSet = if (state == null || prescription.reps <= 0) {
                        1
                    } else {
                        (((state.rep.coerceAtLeast(1) - 1) / prescription.reps) + 1)
                            .coerceIn(1, totalSets.coerceAtLeast(1))
                    }
                    Text(
                        text = if (state == null) {
                            state?.title ?: prescription.name
                        } else if (totalSets > 1) {
                            "${phaseLabel(phase)} · Set $currentSet of $totalSets"
                        } else {
                            "${phaseLabel(phase)} · Rep ${state.rep.coerceAtLeast(1)} of " +
                                "${state.totalReps.coerceAtLeast(1)}"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = Aurora.TextMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics {
                            liveRegion = LiveRegionMode.Polite
                        },
                    )
                }
                GlassIconButton(
                    icon = Icons.Filled.Tune,
                    contentDescription = "Display: " + when (displayMode) {
                        PlayerDisplayMode.ORB -> "Orb"
                        PlayerDisplayMode.ANATOMY -> "Anatomy"
                        PlayerDisplayMode.TIMER -> "Timer"
                    },
                    onClick = { openDisplayDialog() },
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (steps.isEmpty()) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    PrimaryText("No steps in this session.")
                    Spacer(modifier = Modifier.height(8.dp))
                    MutedText("Pick another session.")
                }
                Spacer(modifier = Modifier.height(20.dp))
                PrimaryCta(text = "Back", onClick = onExit, modifier = Modifier.fillMaxWidth())
                return@Column
            }

            if (state == null) {
                // Starting, wrapping up (outcome about to navigate), or the
                // service died / could not start. Never fake a session.
                val wrappingUp = finishedHandled || outcome?.runId == boundRunId
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    PrimaryText(
                        when {
                            wrappingUp -> "Wrapping up…"
                            startFailed -> "Couldn't start the session."
                            boundRunId == 0L -> "Starting…"
                            else -> "This session stopped."
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    MutedText(
                        when {
                            wrappingUp -> "Saving what you did."
                            startFailed ->
                                "Couldn't start. Go back, retry."
                            boundRunId == 0L -> "One moment."
                            else ->
                                "Stopped by the system. Nothing saved."
                        },
                    )
                }
                if (!wrappingUp && boundRunId != 0L) {
                    Spacer(modifier = Modifier.height(20.dp))
                    PrimaryCta(
                        text = "Start again",
                        onClick = {
                            finishedHandled = false
                            startFailed = false
                            val runId = SessionController.startIfIdle(
                                context = context,
                                prescription = prescription,
                                quickSeconds = quickSeconds,
                                cueMode = cueMode,
                                discreet = discreetNotifications,
                            )
                            if (runId == null) {
                                startFailed = true
                                boundRunId = 0L
                            } else {
                                boundRunId = runId
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (!wrappingUp && boundRunId != 0L) {
                    SecondaryCta(
                        text = "Back",
                        onClick = onExit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    PrimaryCta(
                        text = "Back",
                        onClick = onExit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                return@Column
            }

            // Get-ready: tap the display to skip straight to squeezing.
            Box(
                modifier = Modifier
                    .clickable(
                        enabled = state.isGetReady && !paused,
                        onClickLabel = "Skip get ready",
                        role = Role.Button,
                    ) {
                        SessionController.skipGetReady(context)
                    },
                contentAlignment = Alignment.Center,
            ) {
                when (displayMode) {
                    PlayerDisplayMode.ORB -> LivingOrb(
                        modifier = Modifier
                            .size(300.dp)
                            .graphicsLayer {
                                // The orb breathes with the phase: swell on
                                // squeeze, settle on release. Reduced motion
                                // holds it still (intensity still lights it).
                                scaleX = orbScale
                                scaleY = orbScale
                            },
                        phaseProgress = state.phaseProgress,
                        intensity = if (paused) 0.3f else phaseIntensity(phase),
                        label = when {
                            paused -> "Paused"
                            state.isGetReady -> "Get ready"
                            else -> phaseLabel(phase)
                        },
                        timer = formatClock(secondsLeft),
                        sublabel = when {
                            paused -> when (state.pauseReason) {
                                PauseReason.CALL -> "Call in progress"
                                PauseReason.AUDIO_FOCUS -> "Audio interrupted"
                                else -> ""
                            }
                            state.isGetReady -> "Tap to start now"
                            else -> ""
                        },
                    )
                    PlayerDisplayMode.ANATOMY -> {
                        var anatomyFailed by remember { mutableStateOf(false) }
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            strong = true,
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                if (!anatomyFailed) {
                                    BundledVideoBox(
                                        assetPath = BundledMedia.EXERCISE_DEMO_VIDEO,
                                        contentDescription = "Pelvic floor lift and release animation",
                                        paused = paused || state.isGetReady || phase == Phase.REST,
                                        onError = { anatomyFailed = true },
                                        modifier = Modifier
                                            .width(196.dp)
                                            .height(294.dp),
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                }
                                Text(
                                    text = when {
                                        paused -> "Paused"
                                        state.isGetReady -> "Get ready · ${secondsLeft}s"
                                        phase == Phase.SQUEEZE -> "Squeeze · ${secondsLeft}s"
                                        phase == Phase.FLICK -> "Quick flick · ${secondsLeft}s"
                                        else -> "${phaseLabel(phase)} · ${secondsLeft}s"
                                    },
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Aurora.TextPrimary,
                                    textAlign = TextAlign.Center,
                                )
                                if (state.isGetReady && !paused) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    MutedText("Tap to start now", center = true)
                                }
                            }
                        }
                    }
                    PlayerDisplayMode.TIMER -> GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        strong = true,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = when {
                                    paused -> "Paused"
                                    state.isGetReady -> "Get ready"
                                    else -> phaseLabel(phase)
                                },
                                style = MaterialTheme.typography.headlineSmall,
                                color = Aurora.TextMuted,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "$secondsLeft",
                                style = MaterialTheme.typography.displayLarge,
                                color = Aurora.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            MutedText(
                                when {
                                    paused -> when (state.pauseReason) {
                                        PauseReason.CALL -> "Call in progress"
                                        PauseReason.AUDIO_FOCUS -> "Audio interrupted"
                                        else -> "Tap resume when ready"
                                    }
                                    state.isGetReady -> "Tap to start now"
                                    else -> "${formatClock(state.timeLeftSec)} left in session"
                                },
                                center = true,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            // Set dots: filled = done sets, glowing = current set.
            val totalSets = if (quickSeconds != null) 1 else prescription.sets
            if (totalSets > 1) {
                val currentSet = if (prescription.reps <= 0) {
                    1
                } else {
                    (((state.rep.coerceAtLeast(1) - 1) / prescription.reps) + 1)
                        .coerceIn(1, totalSets)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.semantics {
                        contentDescription = "Set $currentSet of $totalSets"
                    },
                ) {
                    repeat(totalSets) { index ->
                        val isCurrent = index + 1 == currentSet
                        Box(
                            modifier = Modifier
                                .size(if (isCurrent) 10.dp else 8.dp)
                                .then(
                                    if (isCurrent) {
                                        Modifier.shadow(
                                            elevation = 8.dp,
                                            shape = CircleShape,
                                            clip = false,
                                            ambientColor = Aurora.Glow,
                                            spotColor = Aurora.Glow,
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .clip(CircleShape)
                                .background(
                                    when {
                                        index + 1 < currentSet -> Aurora.Crimson
                                        isCurrent -> Aurora.Signal
                                        else -> Aurora.HairlineStrong
                                    },
                                ),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
            Text(
                text = "Rep ${state.rep.coerceAtLeast(1)} of " +
                    "${state.totalReps.coerceAtLeast(1)} · " +
                    "${formatClock(state.timeLeftSec)} left",
                style = MaterialTheme.typography.bodyMedium,
                color = Aurora.TextMuted,
            )
            Spacer(modifier = Modifier.height(24.dp))
            // Centred pause/resume glass pill; cue sits below it.
            if (paused) {
                PrimaryCta(
                    text = "Resume",
                    icon = Icons.Filled.PlayArrow,
                    onClick = { SessionController.resume(context) },
                    modifier = Modifier.width(200.dp),
                )
            } else {
                SecondaryCta(
                    text = "Pause",
                    icon = Icons.Filled.Pause,
                    onClick = { SessionController.pause(context) },
                    modifier = Modifier.width(200.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = HelperCues.cueFor(
                    phase,
                    if (state.isGetReady) secondsLeft else state.stepIndex,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = Aurora.TextMuted,
                textAlign = TextAlign.Center,
            )
            if ((state.isGetReady || paused) && onFindMuscle != null) {
                Spacer(modifier = Modifier.height(12.dp))
                GlassChip(
                    text = "Find your muscle",
                    onClick = {
                        if (!paused) SessionController.pause(context)
                        onFindMuscle()
                    },
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            GlassChip(text = "End session", onClick = { openEndDialog() })
            Spacer(modifier = Modifier.height(12.dp))
            MutedText(
                when (state.pauseReason) {
                    PauseReason.CALL, PauseReason.AUDIO_FOCUS ->
                        "Resumes when the interruption ends."
                    else -> "Pause anytime. Lock screen OK."
                },
                center = true,
            )
        }
    }

    if (showEndDialog && !finishedHandled) {
        AlertDialog(
            onDismissRequest = { closeEndDialog(resume = true) },
            title = { Text("End this session?") },
            text = {
                Column {
                    Text(
                        "Why stop? Tunes tomorrow.",
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    listOf(
                        "Too hard",
                        "Didn't understand",
                        "No time",
                        "Discomfort",
                        "Just stopping",
                    ).forEach { reason ->
                        TextButton(
                            onClick = {
                                showEndDialog = false
                                dialogPaused = false
                                // "Didn't understand" is a teachable
                                // moment: end (saved), then the guide
                                // instead of the complete screen.
                                if (reason == "Didn't understand") {
                                    pendingGuide = true
                                }
                                // Outcome effect forwards the saved
                                // record to onFinish (or the guide).
                                SessionController.end(context, reason)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                if (reason == "Didn't understand" &&
                                    onFindMuscle != null
                                ) {
                                    "Didn't understand — guide"
                                } else {
                                    reason
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (squeezesDone == 0 && (state?.elapsedSec ?: 0) < 5) {
                        TextButton(
                            onClick = {
                                showEndDialog = false
                                dialogPaused = false
                                finishedHandled = true
                                SessionController.discard(context)
                                onExit()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "Leave without saving",
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { closeEndDialog(resume = true) }) {
                    Text("Keep going")
                }
            },
        )
    }

    if (showDisplayDialog && !finishedHandled) {
        AlertDialog(
            onDismissRequest = { closeDisplayDialog() },
            title = { Text("Display") },
            text = {
                Column {
                    Text("Paused while you choose.")
                    Spacer(modifier = Modifier.height(12.dp))
                    listOf(
                        PlayerDisplayMode.ORB to "Orb",
                        PlayerDisplayMode.ANATOMY to "Anatomy",
                        PlayerDisplayMode.TIMER to "Timer",
                    ).forEach { (mode, label) ->
                        TextButton(
                            onClick = {
                                setDisplayMode(mode)
                                closeDisplayDialog()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                label + if (mode == displayMode) " · current" else "",
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { closeDisplayDialog() }) {
                    Text("Keep going")
                }
            },
        )
    }
}

/** One counted-up record figure for the complete screen (no card chrome). */
@Composable
private fun RecordStat(
    value: Int,
    label: String,
    modifier: Modifier = Modifier,
    suffix: String = "",
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedCount(
            value = value,
            style = MaterialTheme.typography.headlineMedium,
            suffix = suffix,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Aurora.TextMuted,
            textAlign = TextAlign.Center,
        )
    }
}

// ---------------------------------------------------------------------------
// Session complete (peak-end)
// ---------------------------------------------------------------------------

@Composable
fun CompleteScreen(
    record: SessionRecord,
    sessions: List<SessionRecord>,
    streak: StreakState,
    anchorLabel: String,
    tomorrowNote: String,
    onDifficulty: (Difficulty) -> Unit,
    onDone: () -> Unit,
    /** For the honest strength-score delta sentence; null hides it. */
    profile: Profile? = null,
    tests: List<PelvicTestRecord> = emptyList(),
) {
    var selectedName by rememberSaveable(record.id, record.epochDay) {
        mutableStateOf(record.difficulty?.name)
    }
    // Difficulty only tunes Kegel holds: breathing/body/test sessions and
    // ended-early sessions are never asked to rate hold difficulty.
    val showDifficulty = record.completed &&
        (record.type == SessionType.KEGEL || record.type == SessionType.QUICK_60)
    val scoreDeltaSentence = if (
        showDifficulty && selectedName == Difficulty.EASY.name && profile != null
    ) {
        PlanEngine.scoreDeltaSentence(
            PlanEngine.strengthScoreDelta(profile, record, sessions, tests),
        )
    } else {
        null
    }

    AuroraCanvas {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(12.dp))
            // The record moment: what you just did, counted up in the open.
            Entrance(index = 0) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    RitualEyebrow(
                        if (record.completed) "Recorded · complete" else "Recorded",
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    LivingOrb(
                        phaseProgress = 1f,
                        intensity = if (record.completed) 0.85f else 0.45f,
                        label = if (record.squeezes > 0) {
                            record.squeezes.toString()
                        } else {
                            "Done"
                        },
                        sublabel = if (record.completed) {
                            "Session complete"
                        } else {
                            "Session ended"
                        },
                        modifier = Modifier.size(228.dp),
                        contentDescription =
                            if (record.completed) "Session complete" else "Session ended",
                    )
                }
            }
            Spacer(modifier = Modifier.height(20.dp))

            Entrance(index = 1) {
                Text(
                    text = PlanEngine.completionSentence(record, sessions, streak),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Aurora.TextPrimary,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            Entrance(index = 2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (record.squeezes > 0) {
                        RecordStat(
                            value = record.squeezes,
                            label = "squeezes",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (record.longestHoldSec > 0) {
                        RecordStat(
                            value = record.longestHoldSec,
                            label = "longest hold",
                            suffix = "s",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (record.durationSec > 0) {
                        RecordStat(
                            value = record.durationSec,
                            label = "seconds trained",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            if (streak.currentStreak > 0) {
                Spacer(modifier = Modifier.height(16.dp))
                ProofLine(
                    text = "${streak.currentStreak}-day streak",
                )
            }
            Spacer(modifier = Modifier.height(24.dp))

            if (showDifficulty) GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "How did that feel?",
                    style = MaterialTheme.typography.titleMedium,
                    color = Aurora.TextPrimary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                MutedText("Tunes tomorrow.")
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(
                        Difficulty.EASY to "Easy",
                        Difficulty.RIGHT to "Right",
                        Difficulty.HARD to "Hard",
                    ).forEach { (difficulty, label) ->
                        GlassChip(
                            text = label,
                            selected = selectedName == difficulty.name,
                            onClick = {
                                selectedName = difficulty.name
                                onDifficulty(difficulty)
                            },
                        )
                    }
                }
                if (scoreDeltaSentence != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    MutedText(scoreDeltaSentence)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                RitualEyebrow("Tomorrow")
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Same anchor, next step",
                    style = MaterialTheme.typography.titleLarge,
                    color = Aurora.TextPrimary,
                )
                if (tomorrowNote.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    PrimaryText(tomorrowNote)
                }
                if (anchorLabel.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    MutedText("$anchorLabel tomorrow.")
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
            PrimaryCta(text = "Done", onClick = onDone, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

// ---------------------------------------------------------------------------
// Pelvic muscle test
// ---------------------------------------------------------------------------

private enum class PelvicTestStage { INTRO, COUNTDOWN, HOLDING, RESULT }

@Composable
fun PelvicTestScreen(
    lastHoldSec: Int?,
    trend: List<Int>,
    onRecord: (Int) -> Unit,
    onBack: () -> Unit,
) {
    var stageName by rememberSaveable { mutableStateOf(PelvicTestStage.INTRO.name) }
    val stage = PelvicTestStage.valueOf(stageName)
    var countdown by rememberSaveable { mutableIntStateOf(3) }
    var holdSeconds by rememberSaveable { mutableIntStateOf(0) }
    var saved by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(stage, countdown) {
        if (stage == PelvicTestStage.COUNTDOWN) {
            delay(1000)
            if (countdown > 1) {
                countdown -= 1
            } else {
                holdSeconds = 0
                stageName = PelvicTestStage.HOLDING.name
            }
        }
    }
    LaunchedEffect(stage, holdSeconds) {
        if (stage == PelvicTestStage.HOLDING) {
            delay(1000)
            holdSeconds += 1
        }
    }

    fun startTest() {
        countdown = 3
        holdSeconds = 0
        saved = false
        stageName = PelvicTestStage.COUNTDOWN.name
    }

    AuroraCanvas {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ScreenHeader(
                title = "Your Sunday test",
                subtitle = "Weekly max hold",
                onBack = onBack,
            )
            Spacer(modifier = Modifier.height(16.dp))

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = when {
                        lastHoldSec != null -> "Last test: ${lastHoldSec}s"
                        trend.isNotEmpty() -> "Last test: ${trend.last()}s"
                        else -> "No test yet"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = Aurora.TextPrimary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                MutedText(
                    when {
                        trend.isEmpty() ->
                            "Sets your baseline."
                        trend.size == 1 -> "Trend: ${trend.first()}s so far."
                        else -> {
                            val delta = trend.last() - trend.first()
                            val deltaText = when {
                                delta > 0 -> "+${delta}s vs first"
                                delta < 0 -> "${delta}s vs first"
                                else -> "steady vs first"
                            }
                            "Trend: " + trend.joinToString(" → ") { "${it}s" } +
                                " · $deltaText"
                        }
                    },
                )
                if (trend.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    val maxTrend = trend.max().coerceAtLeast(1)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        trend.takeLast(12).forEach { value ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height((12 + 44 * value / maxTrend).dp)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(Aurora.Crimson),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            when (stage) {
                PelvicTestStage.INTRO -> {
                    var testVideoFailed by remember { mutableStateOf(false) }
                    if (!testVideoFailed) {
                        BundledVideoBox(
                            assetPath = BundledMedia.FIND_MUSCLE_TEST_VIDEO,
                            contentDescription = "Pelvic floor test form animation",
                            onError = { testVideoFailed = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.25f),
                        )
                    } else {
                        LivingOrb(
                            phaseProgress = 0f,
                            intensity = 0.35f,
                            label = "Ready?",
                            sublabel = "Lift and hold",
                            modifier = Modifier.size(220.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    PrimaryText(
                        "Lift. Hold. Tap when you release.",
                        center = true,
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    PrimaryCta(
                        text = "Start test",
                        onClick = { startTest() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                PelvicTestStage.COUNTDOWN -> {
                    LivingOrb(
                        phaseProgress = (3 - countdown).toFloat() / 3f,
                        intensity = 0.5f,
                        label = "$countdown",
                        sublabel = "Get ready…",
                        modifier = Modifier.size(220.dp),
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    MutedText("Breathe out. Lift on zero.", center = true)
                }
                PelvicTestStage.HOLDING -> {
                    LivingOrb(
                        phaseProgress = (holdSeconds.toFloat() / 30f).coerceIn(0f, 1f),
                        intensity = (0.45f + holdSeconds / 40f).coerceIn(0f, 1f),
                        label = "${holdSeconds}s",
                        sublabel = "Hold · breathe",
                        modifier = Modifier.size(220.dp),
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    PrimaryCta(
                        text = "I released",
                        onClick = { stageName = PelvicTestStage.RESULT.name },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                PelvicTestStage.RESULT -> {
                    LivingOrb(
                        phaseProgress = 1f,
                        intensity = 0.65f,
                        label = "${holdSeconds}s",
                        sublabel = "Longest hold",
                        modifier = Modifier.size(220.dp),
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    PrimaryText(
                        when {
                            holdSeconds == 0 ->
                                "Released instantly. Guide first, then retest."
                            lastHoldSec != null && holdSeconds > lastHoldSec ->
                                "New best: ${holdSeconds}s, up from ${lastHoldSec}s."
                            else -> "${holdSeconds}s. Logged."
                        },
                        center = true,
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    if (!saved) {
                        PrimaryCta(
                            text = "Save result",
                            onClick = {
                                saved = true
                                onRecord(holdSeconds)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = Aurora.Signal,
                                modifier = Modifier.size(20.dp),
                            )
                            PrimaryText("Saved.")
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    GlassChip(text = "Test again", onClick = { startTest() })
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Pain? Stop. Don't bear down. Breathe.",
                    style = MaterialTheme.typography.titleSmall,
                    color = Aurora.TextPrimary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                MutedText("Self-check, not diagnosis. Persistent symptoms → doctor.")
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

// ---------------------------------------------------------------------------
// Find your muscle guide
// ---------------------------------------------------------------------------

private data class MuscleStep(
    val title: String,
    val body: String,
    val orbLabel: String,
    val orbSublabel: String,
    val intensity: Float,
)

private val muscleSteps = listOf(
    MuscleStep(
        title = "Find it",
        body = "Notice the stop-the-flow muscle. Don't train that way.",
        orbLabel = "Find it",
        orbSublabel = "Identification only",
        intensity = 0.4f,
    ),
    MuscleStep(
        title = "Lift, don't push",
        body = "Lift up and in. Nothing else moves. Breathe.",
        orbLabel = "Lift",
        orbSublabel = "Don't push",
        intensity = 0.95f,
    ),
    MuscleStep(
        title = "Feel the release",
        body = "Release fully. Release is half of it.",
        orbLabel = "Release",
        orbSublabel = "Let it drop",
        intensity = 0.2f,
    ),
    MuscleStep(
        title = "Check yourself",
        body = "Lift 3s. Release 3s. Felt both? You've got it.",
        orbLabel = "Lift · release",
        orbSublabel = "3s on, 3s off",
        intensity = 0.7f,
    ),
)

@Composable
fun FindMuscleScreen(
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var videoFailed by rememberSaveable { mutableStateOf(false) }
    val current = muscleSteps[step.coerceIn(0, muscleSteps.lastIndex)]
    val isLast = step >= muscleSteps.lastIndex

    AuroraCanvas {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ScreenHeader(
                title = "Find your muscle",
                subtitle = "Step ${step + 1} of ${muscleSteps.size}",
                onBack = onBack,
            )
            Spacer(modifier = Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                muscleSteps.indices.forEach { index ->
                    Box(
                        modifier = Modifier
                            .width(if (index == step) 24.dp else 8.dp)
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (index <= step) Aurora.Crimson else Aurora.HairlineStrong,
                            ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            // Where it is: mannequin x-ray (generated, non-explicit).
            // Original story clips below stay as the step visuals.
            val anatomy by rememberBundledCover(BundledMedia.ANATOMY_XRAY)
            anatomy?.let { bitmap ->
                Image(
                    bitmap = bitmap,
                    contentDescription = "Pelvic floor location inside the body",
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(190.dp)
                        .clip(RoundedCornerShape(16.dp)),
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            val stepVideo = BundledMedia.PM_STORY_VIDEOS
                .getOrElse(step) { BundledMedia.FIND_MUSCLE_VIDEO }
            var stepVideoFailed by remember(stepVideo) { mutableStateOf(false) }
            if (!videoFailed && !stepVideoFailed) {
                // Dedicated per-step pelvic-floor story clip (muted loop),
                // falling back to the orb card on any decode failure.
                BundledVideoBox(
                    assetPath = stepVideo,
                    contentDescription =
                        "Animation of the pelvic floor lifting up and in, then releasing",
                    onError = { stepVideoFailed = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.1f),
                )
                Spacer(modifier = Modifier.height(12.dp))
                MutedText(
                    "Up and in. Full release. Everything else soft.",
                    center = true,
                )
            } else {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    strong = true,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LivingOrb(
                            phaseProgress = (step + 1).toFloat() / muscleSteps.size.toFloat(),
                            intensity = current.intensity,
                            label = current.orbLabel,
                            sublabel = current.orbSublabel,
                            modifier = Modifier.size(210.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = current.title,
                style = MaterialTheme.typography.headlineSmall,
                color = Aurora.TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(12.dp))
            PrimaryText(current.body, center = true)

            Spacer(modifier = Modifier.height(28.dp))
            PrimaryCta(
                text = if (isLast) "I can feel it" else "Next",
                onClick = { if (isLast) onDone() else step += 1 },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!isLast) {
                    GlassChip(text = "I can feel it", onClick = onDone)
                }
                GlassChip(
                    text = "Again",
                    onClick = { step = 0 },
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            MutedText(
                "Pain? Stop. Don't bear down. Breathe.",
                center = true,
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
