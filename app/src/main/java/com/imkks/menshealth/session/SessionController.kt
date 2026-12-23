package com.imkks.menshealth.session

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.imkks.menshealth.domain.CueMode
import com.imkks.menshealth.domain.Prescription
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * UI-facing API for the screen-off Kegel session.
 *
 * The session itself (phase ticking, cues, notification, persistence) is
 * owned by [SessionService], a foreground service, so it survives the
 * screen turning off, the user leaving the player, and the activity being
 * swiped away. This object is the same-process bridge:
 *
 *  - [state] — live snapshot to render (null = no session). The player
 *    screen collects this instead of ticking its own timer.
 *  - [outcome] — terminal result, published after the service has saved
 *    the record. The player forwards it to the existing onFinish callback
 *    (which re-saves the same row id, a REPLACE, and navigates to the
 *    complete screen), then calls [consumeOutcome]. If the UI never sees
 *    it, the session still counts — the service already saved it.
 *  - commands — [startIfIdle], [pause], [resume], [skipGetReady], [end],
 *    [discard] send intents to the service; the notification actions send
 *    the same intents, so UI and notification can never disagree.
 *
 * Integration points for the coordinator:
 *  - PlayerScreen is already wired to this API (bind-or-start on entry,
 *    pause/resume/end/discard, outcome -> onFinish). Its only new input
 *    is `discreetNotifications: Boolean = true`; pass
 *    `profile.discreetNotifications` from AppNav to honour the setting
 *    (default keeps notification wording neutral).
 *  - Starting must happen while the app is in the foreground (Android 12+
 *    foreground-service start restrictions). The player screen satisfies
 *    this; do not call [startIfIdle] from a receiver/worker.
 *  - Breathing / fitness / pelvic-test players are not covered; they
 *    still tick in-screen. Extending this service to them is a follow-up.
 */
object SessionController {

    private val _state = MutableStateFlow<SessionUiState?>(null)
    val state: StateFlow<SessionUiState?> = _state.asStateFlow()

    private val _outcome = MutableStateFlow<SessionOutcome?>(null)
    val outcome: StateFlow<SessionOutcome?> = _outcome.asStateFlow()

    /**
     * Start a session, or bind to the one already running (re-entering the
     * player mid-session, or a session started earlier and left running
     * screen-off). Returns the runId to bind to, or null if the service
     * could not be started. A stale outcome from a previous session is
     * cleared when a new session starts; that record was already saved by
     * the service, so nothing is lost.
     */
    fun startIfIdle(
        context: Context,
        prescription: Prescription,
        quickSeconds: Int?,
        cueMode: CueMode,
        discreet: Boolean = true,
        getReadySeconds: Int = SessionConfig.DEFAULT_GET_READY_SECONDS,
    ): Long? {
        _state.value?.takeIf { it.isActive }?.let { return it.runId }

        val config = SessionConfig(
            runId = System.currentTimeMillis(),
            prescription = prescription,
            quickSeconds = quickSeconds,
            cueMode = cueMode,
            discreet = discreet,
            getReadySeconds = getReadySeconds,
        )
        if (SessionStateMachine(config).steps.isEmpty()) return null

        _outcome.value = null
        // Publish a STARTING snapshot synchronously so the UI renders the
        // first phase immediately; the service replaces it within a frame.
        _state.value = initialUiState(config)
        return try {
            ContextCompat.startForegroundService(
                context,
                SessionService.startIntent(context, config),
            )
            config.runId
        } catch (e: Exception) {
            // FGS start refused (e.g. called from background). Honest
            // failure: no session, UI shows its stopped state.
            _state.value = null
            null
        }
    }

    fun pause(context: Context) = send(context, SessionService.ACTION_PAUSE)

    fun resume(context: Context) = send(context, SessionService.ACTION_RESUME)

    /** Skip the get-ready countdown straight to the first squeeze. */
    fun skipGetReady(context: Context) =
        send(context, SessionService.ACTION_SKIP_GET_READY)

    /** End early with a reason from the in-app picker. Always saves. */
    fun end(context: Context, reason: String) =
        send(context, SessionService.ACTION_END) { putExtra(SessionService.EXTRA_REASON, reason) }

    /** Abandon without saving ("leave without saving"). */
    fun discard(context: Context) = send(context, SessionService.ACTION_DISCARD)

    /** Clear a handled outcome so it is not delivered twice. */
    fun consumeOutcome(runId: Long) {
        if (_outcome.value?.runId == runId) _outcome.value = null
    }

    private fun send(context: Context, action: String, extras: Intent.() -> Unit = {}) {
        try {
            context.startService(
                Intent(context, SessionService::class.java).setAction(action).apply(extras),
            )
        } catch (e: Exception) {
            // Service not running (already finished/died): command is moot.
            // State/outcome flows already reflect the truth.
        }
    }

    // -- Service-side publishing (same process only) ---------------------

    internal fun publishState(state: SessionUiState?) {
        _state.value = state
    }

    internal fun publishOutcome(outcome: SessionOutcome) {
        _state.value = null
        _outcome.value = outcome
    }
}
