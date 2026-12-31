package com.imkks.menshealth.session

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.imkks.menshealth.MainActivity
import com.imkks.menshealth.MensHealthApp
import com.imkks.menshealth.domain.CueMode
import com.imkks.menshealth.domain.Phase
import com.imkks.menshealth.domain.Prescription
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service that owns a guided Kegel session so it keeps running
 * — phase ticking, tone/vibration cues, pause/resume/end — with the screen
 * off or the app backgrounded. Before this, the player screen ticked its
 * own timer and the session effectively died with the screen.
 *
 * Foreground-service type: `specialUse` on Android 14+ (subtype declared
 * in the manifest), falling back to `mediaPlayback` on Android 10–13
 * where specialUse does not exist. A timed exercise session with
 * incidental cue audio is not media playback — in VIBRATION/SILENT mode
 * it plays no media at all — so claiming mediaPlayback on modern Android
 * would be the wrong declaration; specialUse is the honest type for a
 * user-started session that must continue screen-off. It needs no runtime
 * permission beyond the normal FOREGROUND_SERVICE_SPECIAL_USE.
 *
 * Wake lock: partial, held only while running or auto-paused by an
 * interruption, released on user pause/finish, and always acquired with a
 * timeout of remaining session time + buffer so it can never leak. A
 * foreground service alone does not keep the CPU awake screen-off, and
 * cues must land on phase boundaries.
 *
 * Interruptions: see [InterruptionPolicy]. Audio focus is requested only
 * in TONES mode (transient gain; other media pauses for the session and
 * resumes after). VIBRATION/SILENT hold no focus, so the user's
 * music/podcast is untouched; calls are still caught in every mode by
 * polling AudioManager.mode (no phone-state permission needed) in the
 * tick loop.
 *
 * Persistence: on finish/end the service saves the [com.imkks.menshealth.domain.SessionRecord]
 * itself before publishing the outcome, so a session completed screen-off
 * counts even if the UI never returns. Record id = runId makes the UI's
 * later onFinish save a REPLACE of the same row, not a duplicate.
 *
 * Limits: START_NOT_STICKY — if the system kills the process despite the
 * foreground service, the in-progress session is lost (state resets to
 * null; nothing half-saved). Restart recovery from a persisted snapshot
 * is a possible follow-up, not implemented.
 */
class SessionService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null

    private var machine: SessionStateMachine? = null
    private var cues: SessionCues? = null
    private var finishing = false

    private var wakeLock: PowerManager.WakeLock? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var audioFocusHeld = false

    /**
     * Set when the user manually resumes during a call: don't immediately
     * re-auto-pause on the next tick. Cleared when the call ends.
     */
    private var callPauseSuppressed = false

    /**
     * Set when get-ready is skipped while paused: the first squeeze's
     * phase cue is owed on resume (it must not fire while paused).
     */
    private var pendingPhaseCue: Phase? = null

    private var lastNotifiedKey: String? = null

    /** Last (stepIndex, secondsLeft) for which a spoken countdown fired. */
    private var lastCountdownKey: String? = null

    private val audioManager: AudioManager?
        get() = getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        val m = machine ?: return@OnAudioFocusChangeListener
        val focusChange = when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> FocusChange.LOSS
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> FocusChange.LOSS_TRANSIENT
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ->
                FocusChange.LOSS_TRANSIENT_CAN_DUCK
            AudioManager.AUDIOFOCUS_GAIN -> FocusChange.GAIN
            else -> return@OnAudioFocusChangeListener
        }
        if (focusChange == FocusChange.LOSS) {
            // Focus was taken, not borrowed: abandon so a later GAIN
            // cannot auto-resume a session the user must resume manually.
            abandonAudioFocus()
        }
        applyInterruption(
            InterruptionPolicy.onFocusChange(
                change = focusChange,
                status = m.status,
                pauseReason = m.pauseReason,
                autoResumeEligible = m.autoResumeEligible,
                cueMode = m.config.cueMode,
            ),
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val config = configFromIntent(intent)
                if (config == null) {
                    // Started via startForegroundService: must still go
                    // foreground before stopping, or the system crashes us.
                    startForegroundWith(buildNotification(null))
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (machine?.isActive == true && !finishing) {
                    // Already running: bind to it, never restart mid-session.
                    publishAndNotify()
                    return START_NOT_STICKY
                }
                startSession(config)
            }
            ACTION_PAUSE -> {
                val m = machine
                if (m == null || finishing) return stopIfIdle()
                if (m.pause(PauseReason.USER)) afterStateChange()
            }
            ACTION_RESUME -> {
                val m = machine
                if (m == null || finishing) return stopIfIdle()
                if (isInCall()) callPauseSuppressed = true
                if (m.resume()) {
                    requestAudioFocusIfTones()
                    // A phase cue owed from a paused get-ready skip fires
                    // now; the hold pulse itself is (re)started by
                    // afterStateChange's cue sync, sized to the remainder.
                    pendingPhaseCue?.let { cues?.cueForPhase(it) }
                    pendingPhaseCue = null
                    afterStateChange()
                }
            }
            ACTION_SKIP_GET_READY -> {
                val m = machine
                if (m == null || finishing) return stopIfIdle()
                val events = m.skipGetReady()
                if (events.isNotEmpty()) {
                    if (m.status == SessionStatus.RUNNING) {
                        handleEvents(events)
                    } else {
                        // Paused: first phase waits at its start; owe its
                        // cue on resume instead of firing it now.
                        pendingPhaseCue = events
                            .filterIsInstance<SessionEvent.PhaseStarted>()
                            .lastOrNull()?.phase
                        afterStateChange()
                    }
                }
            }
            ACTION_END -> {
                val m = machine
                if (m == null || finishing) return stopIfIdle()
                val fromNotification = intent.getBooleanExtra(EXTRA_FROM_NOTIFICATION, false)
                val outcome = m.end(
                    reason = intent.getStringExtra(EXTRA_REASON)
                        ?: if (fromNotification) "Just stopping" else null,
                    epochDay = LocalDate.now().toEpochDay(),
                    discardIfBarelyStarted = fromNotification,
                )
                if (outcome != null) finishWith(outcome) else stopIfIdle()
            }
            ACTION_DISCARD -> {
                val m = machine
                if (m == null || finishing) return stopIfIdle()
                val outcome = m.discard()
                if (outcome != null) finishWith(outcome) else stopIfIdle()
            }
            else -> return stopIfIdle()
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Deliberately keep running: swiping the app away must not kill a
        // session the user started. The notification remains the control.
    }

    override fun onDestroy() {
        tickJob?.cancel()
        releaseWakeLock()
        abandonAudioFocus()
        cues?.release()
        cues = null
        val m = machine
        if (m != null && m.isActive && !finishing) {
            // Killed mid-session despite the FGS: session is lost, say so
            // honestly by clearing state instead of leaving a frozen UI.
            if (SessionController.state.value?.runId == m.config.runId) {
                SessionController.publishState(null)
            }
        }
        machine = null
        scope.cancel()
        super.onDestroy()
    }

    // -- Session lifecycle ------------------------------------------------

    private fun startSession(config: SessionConfig) {
        finishing = false
        callPauseSuppressed = false
        pendingPhaseCue = null
        lastNotifiedKey = null
        lastCountdownKey = null
        val m = SessionStateMachine(config)
        machine = m
        cues?.release()
        cues = SessionCues(this, config.cueMode)

        // Go foreground first, before any other work (5s system deadline).
        startForegroundWith(buildNotification(m.snapshot()))

        requestAudioFocusIfTones()
        handleEvents(m.start())
        afterStateChange()
        startTickLoop()
    }

    private fun startTickLoop() {
        tickJob?.cancel()
        tickJob = scope.launch {
            var lastTickMs = SystemClock.elapsedRealtime()
            while (isActive) {
                val m = machine ?: break
                if (!m.isActive || finishing) break
                val wasRunning = m.status == SessionStatus.RUNNING
                delay(nextSleepMs(m))
                val now = SystemClock.elapsedRealtime()
                val deltaMs = now - lastTickMs
                lastTickMs = now
                if (finishing) break
                // Only count time that was spent running for the whole
                // sleep: a pause/resume landing mid-sleep discards at
                // most one sleep interval (<=250 ms) instead of counting
                // paused time as active or jumping the phase.
                if (wasRunning && m.status == SessionStatus.RUNNING) {
                    val events = m.advance(deltaMs)
                    if (events.isNotEmpty()) handleEvents(events)
                    if (finishing) break
                    maybeCueHoldCountdown(m)
                }
                checkCallState()
                publishAndNotify()
            }
        }
    }

    /**
     * Sleep until the next moment something visible happens: phase end,
     * next whole elapsed second, or the 500 ms call-state poll — whichever
     * is first. Deadline-based via elapsedRealtime deltas, so tick timing
     * does not drift.
     */
    private fun nextSleepMs(m: SessionStateMachine): Long {
        if (m.status != SessionStatus.RUNNING) return CALL_POLL_MS
        val toNextSecond = 1000L - (m.elapsedMs % 1000L)
        return minOf(m.activePhaseRemainingMs, toNextSecond, TICK_CAP_MS)
            .coerceIn(10L, TICK_CAP_MS)
    }

    private fun handleEvents(events: List<SessionEvent>) {
        if (events.any { it is SessionEvent.GetReadyStarted }) {
            cues?.cueForPhase(Phase.GET_READY)
        }
        // Cue only the latest phase when a delayed tick crossed several.
        // A squeeze's continuous pulse is started by afterStateChange's
        // cue sync below, sized to the exact time left in the hold.
        val latestPhase = events.filterIsInstance<SessionEvent.PhaseStarted>().lastOrNull()
        if (latestPhase != null) {
            lastCountdownKey = null
            cues?.cueForPhase(latestPhase.phase)
        }
        if (events.any { it is SessionEvent.Completed }) {
            val outcome = machine?.completedOutcome(LocalDate.now().toEpochDay())
            if (outcome != null) {
                finishWith(outcome)
                return
            }
        }
        afterStateChange()
    }

    /**
     * Spoken final-3-second countdown ("3, 2, 1") during holds of 5s or
     * longer in audible mode, so eyes-free sessions tell you when a long
     * squeeze is about to end without overlapping the ~2s "Squeeze" cue.
     */
    private fun maybeCueHoldCountdown(m: SessionStateMachine) {
        if (m.isGetReady || m.status != SessionStatus.RUNNING) return
        val step = m.currentStep ?: return
        if (step.phase != Phase.SQUEEZE || step.seconds < 5) return
        val leftSec = ((m.phaseRemainingMs + 999L) / 1000L).toInt()
        if (leftSec !in 1..3) return
        val key = "${m.snapshot().stepIndex}:$leftSec"
        if (key == lastCountdownKey) return
        lastCountdownKey = key
        cues?.cueCount(leftSec)
    }

    private fun finishWith(outcome: SessionOutcome) {
        if (finishing) return
        finishing = true
        tickJob?.cancel()
        releaseWakeLock()
        abandonAudioFocus()
        pendingPhaseCue = null
        // Natural completion gets its done-cue, allowed to play out;
        // ending early / discarding stops every cue immediately so no
        // hold pulse leaks past the session.
        val completed = outcome.record?.completed == true
        if (completed) cues?.cueCompleted()
        cues?.release(stopCues = !completed)
        cues = null
        scope.launch {
            // Save before publishing: completion counts even with no UI.
            // If the save somehow fails, the outcome still reaches the UI,
            // whose onFinish save (same row id) is the backstop.
            val record = outcome.record
            if (record != null) {
                runCatching {
                    (application as MensHealthApp).repository.addSession(record)
                }
            }
            SessionController.publishOutcome(outcome)
            machine = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun stopIfIdle(): Int {
        if (machine?.isActive != true && !finishing) stopSelf()
        return START_NOT_STICKY
    }

    // -- Interruptions ------------------------------------------------------

    private fun checkCallState() {
        val m = machine ?: return
        val inCall = isInCall()
        if (!inCall) callPauseSuppressed = false
        if (inCall && callPauseSuppressed) return
        applyInterruption(
            InterruptionPolicy.onCallState(
                inCall = inCall,
                status = m.status,
                pauseReason = m.pauseReason,
                autoResumeEligible = m.autoResumeEligible,
            ),
        )
    }

    private fun isInCall(): Boolean = when (audioManager?.mode) {
        AudioManager.MODE_IN_CALL,
        AudioManager.MODE_IN_COMMUNICATION,
        AudioManager.MODE_RINGTONE,
        -> true
        else -> false
    }

    private fun applyInterruption(action: InterruptionAction) {
        val m = machine ?: return
        val changed = when (action) {
            is InterruptionAction.Pause -> m.pause(action.reason, action.autoResume)
            InterruptionAction.Resume -> m.resumeIfAutoPaused()
            InterruptionAction.None -> false
        }
        if (changed) {
            if (action is InterruptionAction.Resume) {
                pendingPhaseCue?.let { cues?.cueForPhase(it) }
                pendingPhaseCue = null
            }
            afterStateChange()
        }
    }

    private fun requestAudioFocusIfTones() {
        val m = machine ?: return
        if (m.config.cueMode != CueMode.TONES || audioFocusHeld) return
        val manager = audioManager ?: return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setOnAudioFocusChangeListener(
                focusChangeListener,
                Handler(Looper.getMainLooper()),
            )
            .build()
        audioFocusRequest = request
        // If focus is denied (e.g. call ongoing) the session still starts;
        // the call-state poll auto-pauses it. Tones are best-effort.
        audioFocusHeld =
            manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        val request = audioFocusRequest ?: return
        audioFocusRequest = null
        audioFocusHeld = false
        try {
            audioManager?.abandonAudioFocusRequest(request)
        } catch (e: Exception) {
            // Focus bookkeeping must never crash the session.
        }
    }

    // -- Wake lock ------------------------------------------------------------

    /**
     * Held while running or auto-paused (so auto-resume is prompt),
     * released on user pause/finish. Always time-bounded to the remaining
     * session + buffer; re-acquired only on state transitions, never
     * refreshed by the tick loop.
     */
    private fun syncWakeLock() {
        val m = machine
        val shouldHold = m != null && !finishing &&
            (m.status == SessionStatus.RUNNING ||
                (m.status == SessionStatus.PAUSED && m.autoResumeEligible))
        if (shouldHold && m != null) {
            val lock = wakeLock ?: run {
                val power = getSystemService(Context.POWER_SERVICE) as? PowerManager
                power?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)?.apply {
                    setReferenceCounted(false)
                }.also { wakeLock = it }
            }
            if (lock != null && !lock.isHeld) {
                lock.acquire(m.totalRemainingMs + WAKE_LOCK_BUFFER_MS)
            }
        } else {
            releaseWakeLock()
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (e: Exception) {
            // Already released/expired: nothing to do.
        }
    }

    // -- State + notification -------------------------------------------------

    private fun afterStateChange() {
        syncWakeLock()
        syncCues()
        publishAndNotify()
    }

    /**
     * Continuous-hold-pulse lifecycle, driven purely by state: a running
     * squeeze pulses for exactly its remaining time (entering the phase,
     * resuming mid-hold, and delayed ticks landing mid-hold all size it
     * correctly); any pause — user, call, audio focus — stops it at
     * once. Other running phases leave one-shot cues alone (the pulse
     * waveform is self-ending at hold end). Finish/end/discard stop
     * cues in [finishWith].
     */
    private fun syncCues() {
        val m = machine ?: return
        if (finishing) return
        when {
            m.status == SessionStatus.RUNNING &&
                !m.isGetReady &&
                m.currentStep?.phase == Phase.SQUEEZE ->
                cues?.startHoldPulse(m.phaseRemainingMs)
            m.status == SessionStatus.PAUSED -> cues?.stopAll()
            else -> Unit
        }
    }

    private fun publishAndNotify() {
        val m = machine ?: return
        if (finishing) return
        val snapshot = m.snapshot()
        SessionController.publishState(snapshot)
        val key = listOf(
            snapshot.status, snapshot.phase, snapshot.secondsLeft,
            snapshot.timeLeftSec, snapshot.pauseReason, snapshot.rep,
        ).joinToString("|")
        if (key != lastNotifiedKey) {
            lastNotifiedKey = key
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.notify(NOTIFICATION_ID, buildNotification(snapshot))
        }
    }

    private fun startForegroundWith(notification: Notification) {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            else -> startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(state: SessionUiState?): Notification {
        ensureChannel()
        val discreet = machine?.config?.discreet ?: true
        val title: String
        val body: String
        if (state == null) {
            title = "Session in progress"
            body = "Starting…"
        } else if (discreet) {
            // Neutral wording, like discreet reminders: no phase names on
            // the lock screen.
            title = "Session in progress"
            body = when {
                state.isPaused -> "Paused · ${formatClock(state.timeLeftSec)} left"
                state.isGetReady -> "Starting in ${state.secondsLeft}s · " +
                    "${formatClock(state.timeLeftSec)} total"
                else -> "${formatClock(state.timeLeftSec)} left · " +
                    "Rep ${state.rep.coerceAtLeast(1)} of ${state.totalReps.coerceAtLeast(1)}"
            }
        } else {
            title = state.title
            body = when {
                state.isPaused -> "Paused · ${formatClock(state.timeLeftSec)} left"
                state.isGetReady -> "Get ready · ${state.secondsLeft}s · " +
                    "${formatClock(state.timeLeftSec)} total"
                else -> "${phaseLabel(state.phase)} · " +
                    "Rep ${state.rep.coerceAtLeast(1)} of ${state.totalReps.coerceAtLeast(1)} · " +
                    "${formatClock(state.timeLeftSec)} left"
            }
        }

        val contentIntent = PendingIntent.getActivity(
            this,
            REQUEST_CONTENT,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setColor(0xFFE1062C.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (state != null && state.isActive) {
            if (state.isPaused) {
                builder.addAction(
                    android.R.drawable.ic_media_play,
                    "Resume",
                    servicePendingIntent(ACTION_RESUME, REQUEST_RESUME),
                )
            } else {
                builder.addAction(
                    android.R.drawable.ic_media_pause,
                    "Pause",
                    servicePendingIntent(ACTION_PAUSE, REQUEST_PAUSE),
                )
            }
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "End",
                servicePendingIntent(ACTION_END, REQUEST_END) {
                    putExtra(EXTRA_FROM_NOTIFICATION, true)
                },
            )
        }
        return builder.build()
    }

    private fun servicePendingIntent(
        action: String,
        requestCode: Int,
        extras: Intent.() -> Unit = {},
    ): PendingIntent = PendingIntent.getService(
        this,
        requestCode,
        Intent(this, SessionService::class.java).setAction(action).apply(extras),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun ensureChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                // Neutral in every mode: channel name/description are
                // visible in system Settings regardless of discreet mode.
                "Session in progress",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Shows while a timed session is running, " +
                    "with pause and end controls"
                setShowBadge(false)
            },
        )
    }

    private fun phaseLabel(phase: Phase): String = when (phase) {
        Phase.GET_READY -> "Get ready"
        Phase.SQUEEZE -> "Squeeze"
        Phase.RELAX -> "Relax"
        Phase.REST -> "Rest"
        Phase.FLICK -> "Quick flick"
        Phase.DONE -> "Done"
    }

    private fun formatClock(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        return "${safe / 60}:${(safe % 60).toString().padStart(2, '0')}"
    }

    companion object {
        const val ACTION_START = "com.imkks.menshealth.session.START"
        const val ACTION_PAUSE = "com.imkks.menshealth.session.PAUSE"
        const val ACTION_RESUME = "com.imkks.menshealth.session.RESUME"
        const val ACTION_END = "com.imkks.menshealth.session.END"
        const val ACTION_DISCARD = "com.imkks.menshealth.session.DISCARD"
        const val ACTION_SKIP_GET_READY = "com.imkks.menshealth.session.SKIP_GET_READY"

        const val EXTRA_REASON = "reason"
        const val EXTRA_FROM_NOTIFICATION = "fromNotification"

        private const val CHANNEL_ID = "mens_health_session"
        private const val NOTIFICATION_ID = 4201
        private const val REQUEST_CONTENT = 4202
        private const val REQUEST_PAUSE = 4203
        private const val REQUEST_RESUME = 4204
        private const val REQUEST_END = 4205
        private const val CALL_POLL_MS = 500L
        private const val TICK_CAP_MS = 250L
        private const val WAKE_LOCK_BUFFER_MS = 30_000L
        private const val WAKE_LOCK_TAG = "MensHealth:session"

        fun startIntent(context: Context, config: SessionConfig): Intent =
            Intent(context, SessionService::class.java).apply {
                action = ACTION_START
                putExtra("runId", config.runId)
                putExtra("level", config.prescription.level)
                putExtra("name", config.prescription.name)
                putExtra("holdSec", config.prescription.holdSec)
                putExtra("relaxSec", config.prescription.relaxSec)
                putExtra("reps", config.prescription.reps)
                putExtra("sets", config.prescription.sets)
                putExtra("quickFlicks", config.prescription.quickFlicks)
                putExtra("quickSeconds", config.quickSeconds ?: -1)
                putExtra("cueMode", config.cueMode.name)
                putExtra("discreet", config.discreet)
                putExtra("getReadySeconds", config.getReadySeconds)
            }

        private fun configFromIntent(intent: Intent): SessionConfig? {
            val runId = intent.getLongExtra("runId", 0L)
            if (runId <= 0L) return null
            val cueMode = runCatching {
                CueMode.valueOf(intent.getStringExtra("cueMode") ?: CueMode.VIBRATION.name)
            }.getOrDefault(CueMode.VIBRATION)
            return SessionConfig(
                runId = runId,
                prescription = Prescription(
                    level = intent.getIntExtra("level", 1),
                    name = intent.getStringExtra("name") ?: "Session",
                    holdSec = intent.getIntExtra("holdSec", 4),
                    relaxSec = intent.getIntExtra("relaxSec", 4),
                    reps = intent.getIntExtra("reps", 1),
                    sets = intent.getIntExtra("sets", 1),
                    quickFlicks = intent.getIntExtra("quickFlicks", 0),
                ),
                quickSeconds = intent.getIntExtra("quickSeconds", -1).takeIf { it > 0 },
                cueMode = cueMode,
                discreet = intent.getBooleanExtra("discreet", true),
                getReadySeconds = intent.getIntExtra(
                    "getReadySeconds", SessionConfig.DEFAULT_GET_READY_SECONDS,
                ),
            )
        }
    }
}
