package com.imkks.menshealth.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.imkks.menshealth.content.ProgramItem
import com.imkks.menshealth.domain.CueMode
import com.imkks.menshealth.domain.DailyPlan
import com.imkks.menshealth.domain.ExerciseDose
import com.imkks.menshealth.domain.FitnessSegmentKind
import com.imkks.menshealth.domain.PlanEngine
import com.imkks.menshealth.domain.Profile
import com.imkks.menshealth.domain.SessionRecord
import com.imkks.menshealth.domain.SessionType
import com.imkks.menshealth.domain.StreakState
import com.imkks.menshealth.domain.SuggestionInputs
import com.imkks.menshealth.domain.SuggestionKind
import com.imkks.menshealth.domain.breathPatternById
import com.imkks.menshealth.domain.breathPatternSpecs
import com.imkks.menshealth.domain.breathingCompleted
import com.imkks.menshealth.domain.breathingCycles
import com.imkks.menshealth.domain.breathingDoseSec
import com.imkks.menshealth.domain.fitnessCompleted
import com.imkks.menshealth.domain.fitnessDoseSec
import com.imkks.menshealth.domain.fitnessSegments
import com.imkks.menshealth.domain.programDifficultyLabel
import com.imkks.menshealth.domain.repAt
import com.imkks.menshealth.domain.todaySuggestion
import com.imkks.menshealth.session.BreathingGong
import com.imkks.menshealth.session.SessionCues
import com.imkks.menshealth.ui.components.AuroraCanvas
import com.imkks.menshealth.ui.components.AuroraProgressBar
import com.imkks.menshealth.ui.components.BundledVideoBox
import com.imkks.menshealth.ui.components.GlassCard
import com.imkks.menshealth.ui.components.GlassChip
import com.imkks.menshealth.ui.components.LivingOrb
import com.imkks.menshealth.ui.components.PrimaryCta
import com.imkks.menshealth.ui.components.SecondaryCta
import com.imkks.menshealth.ui.components.ScreenHeader
import com.imkks.menshealth.ui.components.SectionTitle
import com.imkks.menshealth.ui.components.StreakPill
import com.imkks.menshealth.ui.components.rememberBundledCover
import com.imkks.menshealth.ui.theme.Aurora
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.ceil
import kotlinx.coroutines.delay

// ---------------------------------------------------------------------------
// Worker C UI-local models & helpers (must-haves #1-UI, #4-UI, #7).
// COORDINATOR: reconcile with Worker A domain APIs when they land — these
// are deliberately small, pure, and shaped to be replaced 1:1.
// ---------------------------------------------------------------------------

/** Active (joined, not ended) challenge as shown on Today. */
data class TodayChallengeUi(
    val id: String,
    val title: String,
    val dayNumber: Int,
    val totalDays: Int,
    val checkinsDone: Int,
    val checkedInToday: Boolean,
)

/** Real resume candidate (podcast/article/guide) as shown on Today. */
data class TodayResumeUi(
    val id: String,
    val title: String,
    val subtitle: String,
    /** 0f..1f listened/read fraction. */
    val progress: Float,
    /** Bundled coverPath for real artwork; falls back to AuroraTile when blank. */
    val coverPath: String = "",
)

enum class TodaySuggestionKind { BREATHING, FITNESS, TEST, KNOWLEDGE }

data class TodaySuggestionUi(
    val kind: TodaySuggestionKind,
    val title: String,
    val body: String,
)

/**
 * One eligibility-aware suggestion per day (audit §3): breathing, a body
 * program, knowledge, and the pelvic test rotate by date among whatever
 * is actually eligible — the test only when ≥7 days since the last one
 * (or the level gate is waiting on it, never the day after a test), and
 * nothing already done today. Null when everything is done: Today then
 * shows no suggestion card and the hero stays the one primary CTA.
 * Pure rules live in domain/FitnessBreathingLogic.kt.
 */
fun todaySuggestionUi(inputs: SuggestionInputs): TodaySuggestionUi? =
    when (todaySuggestion(inputs)) {
        SuggestionKind.BREATHING -> TodaySuggestionUi(
            TodaySuggestionKind.BREATHING,
            "Two minutes of breathing",
            "Counts toward today, just like a session.",
        )
        SuggestionKind.FITNESS -> TodaySuggestionUi(
            TodaySuggestionKind.FITNESS,
            "A body program",
            "Abdomen, legs, full body or stretching — counts toward today.",
        )
        SuggestionKind.TEST -> TodaySuggestionUi(
            TodaySuggestionKind.TEST,
            "Check your longest hold",
            if (inputs.levelGateNeedsTest) {
                "Your sessions are done — a quick pelvic test is the " +
                    "last step to the next level."
            } else {
                "A quick pelvic test turns effort into proof."
            },
        )
        SuggestionKind.KNOWLEDGE -> TodaySuggestionUi(
            TodaySuggestionKind.KNOWLEDGE,
            "One-minute knowledge check",
            "See what you actually know — no score shaming.",
        )
        null -> null
    }

/**
 * UI-local overtraining gate (must-have #4-UI): warn before an *extra*
 * session once today's planned sessions are already done (a planned rest
 * day counts as planned = 0, so any completed session makes the next one
 * extra). COORDINATOR: replace with Worker A's domain rule (consecutive
 * days / weekly load) when available; call sites already funnel through
 * this single check.
 */
fun shouldWarnOvertraining(
    completedToday: Int,
    plannedToday: Int,
    isRestDay: Boolean,
    loadRestSuggested: Boolean = false,
): Boolean =
    loadRestSuggested ||
        completedToday >= plannedToday.coerceAtLeast(1) ||
        (isRestDay && completedToday >= 1)

/**
 * Warning before an extra session: rest is the recommendation, proceeding
 * is always allowed, and resting today is one tap. No guilt copy.
 */
@Composable
fun OvertrainingWarningDialog(
    completedToday: Int,
    plannedToday: Int,
    onProceedAnyway: () -> Unit,
    onRestToday: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("That's already a full day") },
        text = {
            Text(
                if (plannedToday <= 0) {
                    "Today is a planned rest day and you've already trained. " +
                        "Extra squeezes don't speed progress — recovery is " +
                        "where the muscle adapts. Resting keeps your streak safe."
                } else {
                    "You've done $completedToday of $plannedToday planned " +
                        "sessions today. Extra squeezes don't speed progress " +
                        "— recovery is where the muscle adapts. Resting for " +
                        "the rest of today keeps your streak safe."
                },
            )
        },
        confirmButton = {
            TextButton(onClick = onProceedAnyway) {
                Text("Proceed anyway", color = Aurora.TextPrimary)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onRestToday) {
                    Text("Rest today", color = Aurora.TextPrimary)
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = Aurora.TextMuted)
                }
            }
        },
        containerColor = Aurora.Deep,
        titleContentColor = Aurora.TextPrimary,
        textContentColor = Aurora.TextMuted,
    )
}

/**
 * Level-up celebration (must-have #1-UI). [earned] = true is for the
 * domain progression gate (COORDINATOR: trigger from Worker A's level-up
 * event); earned = false is the neutral confirmation after an explicit
 * override switch from the level path, and never claims it was earned.
 */
@Composable
fun LevelUpCelebrationDialog(
    level: Int,
    levelName: String,
    earned: Boolean = false,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LivingOrb(
                    phaseProgress = 1f,
                    intensity = if (earned) 1f else 0.6f,
                    label = "L$level",
                    sublabel = levelName,
                    modifier = Modifier.size(170.dp),
                    contentDescription = "Level $level, $levelName",
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "Level $level · $levelName",
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        },
        text = {
            Text(
                if (earned) {
                    "You earned this — your sessions now follow Level $level " +
                        "· $levelName. Same anchor, " +
                        "${PlanEngine.sessionDurationLabel(level)}, a " +
                        "little more challenge."
                } else {
                    "Your sessions now follow Level $level · $levelName. " +
                        "You can switch back anytime from the level path — " +
                        "no penalty, no lost progress."
                },
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = Aurora.TextPrimary)
            }
        },
        containerColor = Aurora.Deep,
        titleContentColor = Aurora.TextPrimary,
        textContentColor = Aurora.TextMuted,
    )
}

// ---------------------------------------------------------------------------
// Today (Aurora V2)
// ---------------------------------------------------------------------------

@Composable
fun TodayScreen(
    profile: Profile,
    plan: DailyPlan,
    streak: StreakState,
    weekDone: Int,
    tipTitle: String,
    tipBody: String,
    onStart: () -> Unit,
    onQuick60: () -> Unit,
    onOpenTip: () -> Unit,
    onAvatar: () -> Unit,
    // Must-have #7 composition; all optional and hidden when absent.
    activeChallenge: TodayChallengeUi? = null,
    onChallengeCheckin: () -> Unit = {},
    onOpenChallenge: (String) -> Unit = {},
    continueListening: TodayResumeUi? = null,
    onContinueListening: (String) -> Unit = {},
    continueReading: TodayResumeUi? = null,
    onContinueReading: (String) -> Unit = {},
    onSuggestion: (TodaySuggestionKind) -> Unit = {},
    onRestToday: () -> Unit = {},
    loadRestSuggested: Boolean = false,
    // Suggestion eligibility (audit §3). Defaults keep the card sensible
    // before AppNav passes real history; see todaySuggestionUi.
    lastTestEpochDay: Long? = null,
    levelGateNeedsTest: Boolean = false,
    breathingDoneToday: Boolean = false,
    fitnessDoneToday: Boolean = false,
    knowledgeDoneToday: Boolean = false,
    /** Today's tip already opened (TipReadStore); shows a quiet "Read". */
    tipRead: Boolean = false,
    /**
     * Real strength score (PlanEngine.strengthScore) driving the ritual
     * orb's size/brightness. Null = not wired; orb shows a dim seed.
     */
    strengthScore: Int? = null,
) {
    val today = remember(plan.epochDay) { LocalDate.ofEpochDay(plan.epochDay) }
    val dateLabel = remember(today) {
        today.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()))
    }
    val doneToday = plan.sessionsDone >= plan.sessionsPlanned.coerceAtLeast(1)
    val trainedToday = plan.epochDay in streak.trainedDays

    // Must-have #4-UI: every Today start path funnels through the
    // overtraining gate; the pending action runs only on "Proceed anyway".
    var pendingStart by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun gatedStart(action: () -> Unit) {
        if (shouldWarnOvertraining(
                plan.sessionsDone, plan.sessionsPlanned, plan.isRestDay,
                loadRestSuggested,
            )
        ) {
            pendingStart = action
        } else {
            action()
        }
    }

    AuroraCanvas {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp, top = 24.dp, bottom = 112.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                ScreenHeader(
                    title = "Today",
                    subtitle = dateLabel,
                    onAvatar = onAvatar,
                )
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StreakPill(
                        streak = streak.currentStreak,
                        freezes = streak.freezesAvailable,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Anchor · " + profile.anchor.label.lowercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = Aurora.TextMuted,
                    )
                }
            }
            item {
                // The ritual hero: orb sized/lit by the real strength
                // score, one Start, one proof line. Everything else on
                // Today is quiet chrome below this.
                Entrance(index = 0) {
                GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        RitualEyebrow(
                            when {
                                plan.isRestDay -> "Today · rest"
                                doneToday -> "Today · complete"
                                plan.isReEntry -> "Back after a break"
                                else -> "Today's session"
                            },
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        RitualOrb(
                            score = strengthScore,
                            label = strengthScore?.toString() ?: "—",
                            sublabel = if (strengthScore != null) {
                                "strength score"
                            } else {
                                "your score grows here"
                            },
                            size = 208.dp,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        when {
                            plan.isRestDay -> {
                                Text(
                                    text = "Recovery counts too",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Aurora.TextPrimary,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = plan.note.ifBlank {
                                        "No session planned today. " +
                                            "Tomorrow: Level ${plan.prescription.level} " +
                                            "${plan.prescription.name}, " +
                                            "${durationLabel(plan.prescription.durationSec)}."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Aurora.TextMuted,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                GlassChip(text = "Train anyway") { gatedStart(onStart) }
                            }
                            doneToday -> {
                                Text(
                                    text = "Done for today",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Aurora.TextPrimary,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "${plan.sessionsDone} of ${plan.sessionsPlanned} " +
                                        "sessions complete. Tomorrow: Level " +
                                        "${plan.prescription.level} ${plan.prescription.name}, " +
                                        "${durationLabel(plan.prescription.durationSec)}, " +
                                        "${plan.prescription.totalSqueezes} squeezes.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Aurora.TextMuted,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                GlassChip(text = "Train again") { gatedStart(onStart) }
                            }
                            else -> {
                                Text(
                                    text = "Level ${plan.prescription.level} · " +
                                        plan.prescription.name,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Aurora.TextPrimary,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "${durationLabel(plan.prescription.durationSec)} · " +
                                        "${plan.prescription.totalSqueezes} squeezes · " +
                                        "${plan.prescription.holdSec}s holds",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Aurora.TextMuted,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                                if (plan.sessionsPlanned > 1) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Session ${plan.sessionsDone + 1} of " +
                                            "${plan.sessionsPlanned} today",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Aurora.TextMuted,
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                PrimaryCta(
                                    text = "Start session",
                                    onClick = { gatedStart(onStart) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        ProofLine(
                            text = when {
                                trainedToday -> "Banked today"
                                streak.currentStreak > 0 ->
                                    "${streak.currentStreak}-day streak · anchor: " +
                                        profile.anchor.label.lowercase()
                                else ->
                                    "Private by design — this stays on your phone"
                            },
                        )
                    }
                }
                }
            }
            item {
                Entrance(index = 1) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "This week",
                        style = MaterialTheme.typography.titleMedium,
                        color = Aurora.TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = when {
                            weekDone >= 7 -> "A full week — nicely done"
                            trainedToday ->
                                "You're at ${weekDone.coerceIn(0, 7)} of 7 this week"
                            plan.isRestDay ->
                                "Rest is part of the plan. You're at " +
                                    "${weekDone.coerceIn(0, 7)} of 7"
                            else ->
                                "Today puts you at " +
                                    "${(weekDone + 1).coerceAtMost(7)} of 7"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Aurora.TextMuted,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    WeekDots(today = today, streak = streak)
                }
                }
            }
            if (!doneToday && !plan.isRestDay) {
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { gatedStart(onQuick60) },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Only have 60 seconds?",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Aurora.TextPrimary,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "A short session counts fully. " +
                                        "Bad days included",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Aurora.TextMuted,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Aurora.TextFaint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            // Must-have #7: active challenge (only when joined), real resume
            // cards (hidden when none), one rotating suggestion. The hero
            // above stays the single primary CTA; these are quiet rows.
            if (activeChallenge != null) {
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onOpenChallenge(activeChallenge.id) },
                    ) {
                        Text(
                            text = "Challenge",
                            style = MaterialTheme.typography.labelLarge,
                            color = Aurora.TextMuted,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = activeChallenge.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Day ${activeChallenge.dayNumber} of " +
                                "${activeChallenge.totalDays} · " +
                                "${activeChallenge.checkinsDone} check-ins",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Aurora.TextMuted,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        AuroraProgressBar(
                            progress = if (activeChallenge.totalDays > 0) {
                                activeChallenge.checkinsDone.toFloat() /
                                    activeChallenge.totalDays.toFloat()
                            } else {
                                0f
                            },
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        if (activeChallenge.checkedInToday) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = Aurora.Mint,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Checked in today",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Aurora.TextPrimary,
                                )
                            }
                        } else {
                            GlassChip(
                                text = "Check in for today",
                                onClick = onChallengeCheckin,
                            )
                        }
                    }
                }
            }
            if (continueListening != null) {
                item {
                    ResumeCard(
                        label = "Continue listening",
                        resume = continueListening,
                        isAudio = true,
                        onClick = { onContinueListening(continueListening.id) },
                    )
                }
            }
            if (continueReading != null) {
                item {
                    ResumeCard(
                        label = "Continue reading",
                        resume = continueReading,
                        isAudio = false,
                        onClick = { onContinueReading(continueReading.id) },
                    )
                }
            }
            val suggestion = todaySuggestionUi(
                SuggestionInputs(
                    epochDay = plan.epochDay,
                    lastTestEpochDay = lastTestEpochDay,
                    levelGateNeedsTest = levelGateNeedsTest,
                    breathingDoneToday = breathingDoneToday,
                    fitnessDoneToday = fitnessDoneToday,
                    knowledgeDoneToday = knowledgeDoneToday,
                ),
            )
            if (suggestion != null) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSuggestion(suggestion.kind) },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Optional",
                                style = MaterialTheme.typography.labelLarge,
                                color = Aurora.TextMuted,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = suggestion.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = Aurora.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = suggestion.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = Aurora.TextMuted,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Aurora.TextFaint,
                        modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            }
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    // No tip today: informational only, not a dead tap target.
                    onClick = onOpenTip.takeIf { tipTitle.isNotBlank() },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Day tip",
                            style = MaterialTheme.typography.labelLarge,
                            color = Aurora.TextMuted,
                        )
                        if (tipRead) {
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = "Read",
                                style = MaterialTheme.typography.labelMedium,
                                color = Aurora.TextFaint,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = tipTitle.ifBlank { "No tip today" },
                        style = MaterialTheme.typography.titleMedium,
                        color = Aurora.TextPrimary,
                    )
                    if (tipTitle.isBlank() && tipBody.isBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "A new tip lands tomorrow. Your session " +
                                "above is the main thing today.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Aurora.TextMuted,
                        )
                    }
                    if (tipBody.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = tipBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Aurora.TextMuted,
                        )
                    }
                }
            }
        }
    }

    pendingStart?.let { action ->
        OvertrainingWarningDialog(
            completedToday = plan.sessionsDone,
            plannedToday = plan.sessionsPlanned,
            onProceedAnyway = {
                pendingStart = null
                action()
            },
            onRestToday = {
                pendingStart = null
                onRestToday()
            },
            onDismiss = { pendingStart = null },
        )
    }
}

/** Quiet resume row for Today (real data only; caller hides when none). */
@Composable
private fun ResumeCard(
    label: String,
    resume: TodayResumeUi,
    isAudio: Boolean,
    onClick: () -> Unit,
) {
    val cover by rememberBundledCover(resume.coverPath)
    GlassCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val bitmap = cover
            if (bitmap != null) {
                val shape = RoundedCornerShape(14.dp)
                Image(
                    bitmap = bitmap,
                    contentDescription = "${resume.title} cover",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(shape)
                        .border(1.dp, Aurora.GlassBorder, shape),
                )
            } else {
                AuroraTile(modifier = Modifier.size(52.dp))
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = Aurora.TextMuted,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = resume.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Aurora.TextPrimary,
                    maxLines = 2,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = resume.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Aurora.TextMuted,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Icon(
                imageVector = if (isAudio) {
                    Icons.Filled.PlayArrow
                } else {
                    Icons.AutoMirrored.Filled.KeyboardArrowRight
                },
                contentDescription = null,
                tint = Aurora.TextFaint,
            modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        AuroraProgressBar(progress = resume.progress)
    }
}

/** Mon–Sun dots for the week containing [today], driven by real streak data. */
@Composable
private fun WeekDots(today: LocalDate, streak: StreakState) {
    val monday = remember(today) {
        today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val letters = listOf("M", "T", "W", "T", "F", "S", "S")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        for (offset in 0..6) {
            val day = monday.plusDays(offset.toLong())
            val epochDay = day.toEpochDay()
            val trained = epochDay in streak.trainedDays
            val rested = epochDay in streak.restDays
            val frozen = epochDay in streak.freezesUsedDays
            val isToday = day == today
            val stateLabel = when {
                trained -> "trained"
                frozen -> "freeze used"
                rested -> "rest day"
                isToday -> "today, not yet trained"
                else -> "no session"
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.semantics {
                    contentDescription = "${day.dayOfWeek.name.lowercase()} $stateLabel"
                },
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                trained -> Aurora.Teal
                                frozen -> Aurora.Mint.copy(alpha = 0.35f)
                                rested -> Aurora.GlassStrongFill
                                else -> Aurora.GlassFill
                            },
                        )
                        .border(
                            width = if (isToday) 2.dp else 1.dp,
                            color = if (isToday) Aurora.Mint else Aurora.GlassBorder,
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        trained -> Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = Aurora.Ink,
                            modifier = Modifier.size(20.dp),
                        )
                        frozen -> Text(
                            text = "F",
                            style = MaterialTheme.typography.labelMedium,
                            color = Aurora.TextMuted,
                        )
                        rested -> Text(
                            text = "–",
                            style = MaterialTheme.typography.labelMedium,
                            color = Aurora.TextMuted,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = letters[offset],
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isToday) Aurora.TextPrimary else Aurora.TextMuted,
                    fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Train (Batch 2)
// ---------------------------------------------------------------------------

private data class BodyProgram(
    val id: String,
    val name: String,
    val exercises: Int,
    val difficulty: Int,
    /** Exercise-only seconds from the seed dose. */
    val doseSec: Int,
    val coverPath: String,
)

// Mirrors the 2 curated pelvic-health routines in assets/content_seed.json.
private val BodyPrograms = listOf(
    BodyProgram(
        id = "pelvic_release",
        name = "Pelvic Release & Mobility",
        exercises = 5,
        difficulty = 1,
        doseSec = 296,
        coverPath = "programs/pelvic-release.webp",
    ),
    BodyProgram(
        id = "pelvic_core",
        name = "Pelvic Core & Glute Foundation",
        exercises = 6,
        difficulty = 2,
        doseSec = 290,
        coverPath = "programs/pelvic-core.webp",
    ),
)

@Composable
fun TrainScreen(
    profile: Profile,
    plan: DailyPlan,
    streak: StreakState,
    lastTestHold: Int?,
    onContinue: () -> Unit,
    onQuick: (Int) -> Unit,
    onBreathing: () -> Unit,
    onProgram: (String) -> Unit,
    // Pattern chips preselect the routed pattern (audit §6 chip bug).
    // AppNav routes this to breathing/{pattern}.
    onBreathingPattern: (String) -> Unit = { onBreathing() },
    onTest: () -> Unit,
    onFindMuscle: () -> Unit,
    onLevelPath: () -> Unit,
    onRestToday: () -> Unit = {},
    loadRestSuggested: Boolean = false,
) {
    // Must-have #4-UI: Continue / Train anyway / Train again and the quick
    // chips funnel through the overtraining gate. Breathing, body programs,
    // test and guide are not gated (gentle / not extra kegel load).
    var pendingStart by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun gatedStart(action: () -> Unit) {
        if (shouldWarnOvertraining(
                plan.sessionsDone, plan.sessionsPlanned, plan.isRestDay,
                loadRestSuggested,
            )
        ) {
            pendingStart = action
        } else {
            action()
        }
    }
    val planned = plan.sessionsPlanned.coerceAtLeast(1)

    AuroraCanvas {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp, top = 24.dp, bottom = 112.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                ScreenHeader(
                    title = "Train",
                    subtitle = "Level ${profile.level} · ${profile.goal.label} · " +
                        profile.anchor.label,
                )
            }
            item {
                Entrance(index = 0) {
                GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
                    RitualEyebrow(
                        when {
                            plan.isRestDay -> "Rest day"
                            plan.sessionsDone >= planned -> "Done for today"
                            plan.isReEntry -> "Back after a break"
                            else -> "Today's session"
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Level ${plan.prescription.level} · " +
                            plan.prescription.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Aurora.TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    // Journey terrain: five summits, lit up to your level.
                    LevelTerrain(currentLevel = plan.prescription.level)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "${plan.sessionsDone} of $planned sessions today · " +
                            "${durationLabel(plan.prescription.durationSec)} · " +
                            "${plan.prescription.totalSqueezes} squeezes",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Aurora.TextMuted,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    PrimaryCta(
                        text = when {
                            plan.isRestDay -> "Train anyway"
                            plan.sessionsDone >= planned -> "Train again"
                            else -> "Continue"
                        },
                        onClick = { gatedStart(onContinue) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                }
            }
            item {
                Column {
                    SectionTitle(text = "Quick session")
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Every option counts fully",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Aurora.TextMuted,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        GlassChip(text = "60 seconds", onClick = { gatedStart { onQuick(60) } })
                        GlassChip(text = "2 minutes", onClick = { gatedStart { onQuick(120) } })
                        GlassChip(text = "5 minutes", onClick = { gatedStart { onQuick(300) } })
                    }
                }
            }
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable(onClick = onBreathing),
                    ) {
                        GradientArtTile(
                            icon = Icons.Filled.Spa,
                            seed = 7,
                            modifier = Modifier.size(56.dp),
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Breathing",
                                style = MaterialTheme.typography.titleMedium,
                                color = Aurora.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "About two minutes, and finishing " +
                                    "the dose counts",
                                style = MaterialTheme.typography.bodySmall,
                                color = Aurora.TextMuted,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Aurora.TextFaint,
                        modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Each chip routes to breathing with that pattern
                        // preselected (ids from breathPatternSpecs).
                        for (pattern in breathPatternSpecs) {
                            GlassChip(
                                text = pattern.name,
                                onClick = { onBreathingPattern(pattern.id) },
                            )
                        }
                    }
                }
            }
            item {
                Column {
                    SectionTitle(text = "Body programs")
                    Spacer(modifier = Modifier.height(12.dp))
                    for (rowStart in BodyPrograms.indices step 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            for (index in rowStart until minOf(rowStart + 2, BodyPrograms.size)) {
                                val program = BodyPrograms[index]
                                val programCover by rememberBundledCover(program.coverPath)
                                GlassCard(
                                    modifier = Modifier.weight(1f),
                                    onClick = { onProgram(program.id) },
                                ) {
                                    val coverBitmap = programCover
                                    if (coverBitmap != null) {
                                        val tileShape = RoundedCornerShape(12.dp)
                                        Image(
                                            bitmap = coverBitmap,
                                            contentDescription = "${program.name} cover",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(92.dp)
                                                .clip(tileShape)
                                                .border(1.dp, Aurora.GlassBorder, tileShape),
                                        )
                                    } else {
                                        GradientArtTile(
                                            icon = when (program.id) {
                                                "pelvic_core" -> Icons.Filled.FitnessCenter
                                                else -> Icons.Filled.SelfImprovement
                                            },
                                            seed = program.id.hashCode(),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(92.dp),
                                            iconSize = 24.dp,
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = program.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Aurora.TextPrimary,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (program.exercises > 0) {
                                            "${program.exercises} exercises · " +
                                                "~${ceil(program.doseSec / 60.0).toInt()} min · " +
                                                programDifficultyLabel(program.difficulty)
                                        } else {
                                            "No exercises yet"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Aurora.TextMuted,
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        repeat(3) { dot ->
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (dot < program.difficulty) {
                                                            Aurora.Teal
                                                        } else {
                                                            Aurora.HairlineStrong
                                                        },
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (rowStart + 2 < BodyPrograms.size) {
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }
            }
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onTest,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.MonitorHeart,
                            contentDescription = null,
                            tint = Aurora.TextMuted,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pelvic muscle test",
                                style = MaterialTheme.typography.titleMedium,
                                color = Aurora.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (lastTestHold != null) {
                                    "Last longest hold: ${lastTestHold}s · " +
                                        "retest on Sunday"
                                } else {
                                    "No test yet · your first test sets your baseline"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Aurora.TextMuted,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Aurora.TextFaint,
                        modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onFindMuscle,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            tint = Aurora.TextMuted,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Find your muscle",
                                style = MaterialTheme.typography.titleMedium,
                                color = Aurora.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "A short guide to feeling the right lift.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Aurora.TextMuted,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Aurora.TextFaint,
                        modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onLevelPath,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.ShowChart,
                            contentDescription = null,
                            tint = Aurora.TextMuted,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Level path",
                                style = MaterialTheme.typography.titleMedium,
                                color = Aurora.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "You're on Level ${profile.level} · " +
                                    "${streak.currentStreak}-day streak",
                                style = MaterialTheme.typography.bodySmall,
                                color = Aurora.TextMuted,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Aurora.TextFaint,
                        modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }

    pendingStart?.let { action ->
        OvertrainingWarningDialog(
            completedToday = plan.sessionsDone,
            plannedToday = plan.sessionsPlanned,
            onProceedAnyway = {
                pendingStart = null
                action()
            },
            onRestToday = {
                pendingStart = null
                onRestToday()
            },
            onDismiss = { pendingStart = null },
        )
    }
}

/**
 * Journey terrain: five summits rising left→right, lit up to
 * [currentLevel], the current summit ringed. Pure presentation of the
 * real level — no invented altitude numbers.
 */
@Composable
private fun LevelTerrain(currentLevel: Int, modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .semantics {
                contentDescription = "Level $currentLevel of 5 on the journey path"
            },
    ) {
        val levels = 5
        val stepX = size.width / levels
        fun summit(i: Int): Offset {
            val x = stepX * i + stepX / 2f
            val y = size.height * (0.82f - 0.13f * i)
            return Offset(x, y)
        }
        // Ridge line.
        var prev = Offset(0f, size.height * 0.9f)
        for (i in 0 until levels) {
            val peak = summit(i)
            val valley = Offset(peak.x + stepX / 2f, peak.y + size.height * 0.16f)
            val lit = i + 1 <= currentLevel
            drawLine(
                color = if (lit) Aurora.Mint.copy(alpha = 0.85f)
                else Aurora.GlassBorder,
                start = prev,
                end = peak,
                strokeWidth = 3.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
            if (i < levels - 1) {
                drawLine(
                    color = if (i + 2 <= currentLevel) {
                        Aurora.Mint.copy(alpha = 0.85f)
                    } else {
                        Aurora.GlassBorder
                    },
                    start = peak,
                    end = valley,
                    strokeWidth = 3.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                prev = valley
            }
        }
        // Summit nodes, growing with level.
        for (i in 0 until levels) {
            val peak = summit(i)
            val level = i + 1
            val radius = (7 + level * 2).dp.toPx() / 2f + 4.dp.toPx()
            when {
                level < currentLevel -> drawCircle(
                    color = Aurora.Teal, radius = radius, center = peak,
                )
                level == currentLevel -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Aurora.Mint.copy(alpha = 0.55f), Color.Transparent,
                            ),
                            center = peak,
                            radius = radius * 2.6f,
                        ),
                        radius = radius * 2.6f,
                        center = peak,
                    )
                    drawCircle(color = Aurora.Mint, radius = radius, center = peak)
                    drawCircle(
                        color = Aurora.TextPrimary,
                        radius = radius + 4.dp.toPx(),
                        center = peak,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = 2.dp.toPx(),
                        ),
                    )
                }
                else -> drawCircle(
                    color = Aurora.GlassStrongFill, radius = radius, center = peak,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Level path
// ---------------------------------------------------------------------------

private data class LevelInfo(val level: Int, val name: String, val description: String)

private val Levels = listOf(
    LevelInfo(1, "Foundation", "Short holds, finding the lift, building the habit."),
    LevelInfo(2, "Building", "Longer holds and more reps as control grows."),
    LevelInfo(3, "Strength", "Stronger squeezes with quick flicks mixed in."),
    LevelInfo(4, "Endurance", "Endurance holds and steady release control."),
    LevelInfo(5, "Mastery", "The full program — strength, speed and control."),
)

/**
 * Level detail/confirm (must-have #1-UI). Previewing NEVER changes the
 * user's level: the only way to move is the explicit
 * "Switch to this level (override)" action. A one-off preview session is
 * offered separately and also leaves the level untouched.
 * COORDINATOR: [onSwitchLevel] is where Worker A's progression gate /
 * override recording hooks in.
 */
@Composable
fun LevelPreviewDialog(
    currentLevel: Int,
    previewLevel: Int,
    onSwitchLevel: (Int) -> Unit,
    onPreviewSession: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val info = Levels.firstOrNull { it.level == previewLevel } ?: return
    val prescription = PlanEngine.previewPrescription(previewLevel)
    val isCurrent = previewLevel == currentLevel
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Level ${info.level} · ${info.name}") },
        text = {
            Column {
                Text(info.description)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "${prescription.sets} × ${prescription.reps} reps · " +
                        "${prescription.holdSec}s holds · " +
                        "${prescription.totalSqueezes} squeezes · " +
                        durationLabel(prescription.durationSec),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    when {
                        isCurrent ->
                            "You're on this level. Previewing a session " +
                                "changes nothing."
                        previewLevel > currentLevel ->
                            "Previewing changes nothing — your level stays " +
                                "Level $currentLevel. Switching is an override: " +
                                "your plan jumps here immediately, earned or " +
                                "not, and you can switch back anytime."
                        else ->
                            "Previewing changes nothing — your level stays " +
                                "Level $currentLevel. Switching back is " +
                                "always allowed; easier days are part of " +
                                "training, not a step backwards."
                    },
                )
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                if (!isCurrent) {
                    TextButton(onClick = { onSwitchLevel(previewLevel) }) {
                        Text(
                            "Switch to this level (override)",
                            color = Aurora.TextPrimary,
                        )
                    }
                }
                TextButton(onClick = { onPreviewSession(previewLevel) }) {
                    Text("Preview a session", color = Aurora.TextPrimary)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Aurora.TextMuted)
            }
        },
        containerColor = Aurora.Deep,
        titleContentColor = Aurora.TextPrimary,
        textContentColor = Aurora.TextMuted,
    )
}

@Composable
fun LevelPathScreen(
    currentLevel: Int,
    onSwitchLevel: (Int) -> Unit = {},
    onPreviewSession: (Int) -> Unit = {},
    onBack: () -> Unit,
    eligibility: PlanEngine.LevelUpEligibility? = null,
    onLevelUp: () -> Unit = {},
) {
    // Preview opens the detail/confirm dialog only — it must never
    // silently set the level (the old behaviour this replaces).
    var previewLevel by remember { mutableStateOf<Int?>(null) }
    AuroraCanvas {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp, top = 24.dp, bottom = 112.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                ScreenHeader(
                    title = "Level path",
                    subtitle = "Preview any level — switching is always your explicit choice",
                    onBack = onBack,
                )
            }
            item {
                // The journey at a glance: terrain lit to your real level.
                Entrance(index = 0) {
                    GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
                        RitualEyebrow("Current level")
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Level $currentLevel of ${Levels.size} · " +
                                (Levels.firstOrNull { it.level == currentLevel }?.name ?: ""),
                            style = MaterialTheme.typography.headlineSmall,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        LevelTerrain(currentLevel = currentLevel)
                    }
                }
            }
            if (eligibility != null && eligibility.nextLevel != null) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth(), strong = eligibility.eligible) {
                        RitualEyebrow(
                            if (eligibility.eligible) "Earned" else "Next level",
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            if (eligibility.eligible) {
                                "You've earned Level ${eligibility.nextLevel}"
                            } else {
                                "Next: Level ${eligibility.nextLevel}"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        eligibility.reasons.forEach { reason ->
                            ProofLine(text = reason)
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        if (eligibility.eligible) {
                            Spacer(modifier = Modifier.height(8.dp))
                            PrimaryCta(
                                text = "Level up to ${eligibility.nextLevel}",
                                onClick = onLevelUp,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
            items(Levels.size) { index ->
                val info = Levels[index]
                val isCurrent = info.level == currentLevel
                val isNext = info.level == currentLevel + 1
                val isDone = info.level < currentLevel
                Row(modifier = Modifier.fillMaxWidth()) {
                    // Terrain rail: path line through growing summit nodes.
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(52.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(16.dp)
                                .background(
                                    if (index == 0) Color.Transparent
                                    else if (isDone || isCurrent) Aurora.Teal
                                    else Aurora.GlassBorder,
                                ),
                        )
                        Box(
                            modifier = Modifier
                                .size((40 + info.level * 4).dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isCurrent -> Aurora.Mint
                                        isDone -> Aurora.Teal
                                        else -> Aurora.GlassStrongFill
                                    },
                                )
                                .border(
                                    width = if (isCurrent) 2.dp else 1.dp,
                                    color = if (isCurrent) Aurora.TextPrimary
                                    else Aurora.GlassBorder,
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isDone) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = Aurora.Ink,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                Text(
                                    text = "${info.level}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isCurrent) Aurora.Ink
                                    else Aurora.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .weight(1f)
                                .background(
                                    if (index == Levels.lastIndex) Color.Transparent
                                    else if (isDone) Aurora.Teal
                                    else Aurora.GlassBorder,
                                ),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    GlassCard(
                        modifier = Modifier.weight(1f),
                        strong = isCurrent,
                    ) {
                        Text(
                            text = "Level ${info.level} · ${info.name}",
                            style = MaterialTheme.typography.titleLarge,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = info.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Aurora.TextMuted,
                        )
                        when {
                            isCurrent -> {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "You're here",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Aurora.TextPrimary,
                                )
                            }
                            isNext -> {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Next — you're close",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Aurora.TextMuted,
                                )
                            }
                            isDone -> {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Completed",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Aurora.TextMuted,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        GlassChip(
                            text = if (isCurrent) "Preview this level" else "Preview now",
                            onClick = { previewLevel = info.level },
                        )
                    }
                }
            }
        }
    }

    previewLevel?.let { level ->
        LevelPreviewDialog(
            currentLevel = currentLevel,
            previewLevel = level,
            onSwitchLevel = { chosen ->
                previewLevel = null
                onSwitchLevel(chosen)
            },
            onPreviewSession = { chosen ->
                previewLevel = null
                onPreviewSession(chosen)
            },
            onDismiss = { previewLevel = null },
        )
    }
}

// ---------------------------------------------------------------------------
// Quick session picker
// ---------------------------------------------------------------------------

private data class QuickOption(
    val seconds: Int,
    val title: String,
    val description: String,
    val recommended: Boolean = false,
)

private val QuickOptions = listOf(
    QuickOption(60, "60 seconds", "The bad-day session. Short, and it counts fully."),
    QuickOption(120, "2 minutes", "The everyday session — a full set of holds.", recommended = true),
    QuickOption(300, "5 minutes", "A deeper session when you have the time."),
)

@Composable
fun QuickPickerScreen(
    anchorLabel: String,
    onPick: (Int) -> Unit,
    onBack: () -> Unit,
) {
    var selected by remember { mutableIntStateOf(120) }

    AuroraCanvas {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp, top = 24.dp, bottom = 112.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                ScreenHeader(
                    title = "How much time do you have?",
                    subtitle = "Every option counts fully",
                    onBack = onBack,
                )
            }
            item {
                Text(
                    text = "Anchor · " + anchorLabel.lowercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = Aurora.TextMuted,
                )
            }
            items(QuickOptions.size) { index ->
                val option = QuickOptions[index]
                val isSelected = selected == option.seconds
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    strong = isSelected,
                    onClick = { selected = option.seconds },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = option.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Aurora.TextPrimary,
                                )
                                if (option.recommended) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Recommended",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Aurora.TextMuted,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = option.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Aurora.TextMuted,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) Aurora.Teal else Aurora.GlassFill,
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) Aurora.Mint
                                    else Aurora.GlassBorder,
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected",
                                    tint = Aurora.Ink,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
            item {
                Spacer(modifier = Modifier.height(8.dp))
                PrimaryCta(
                    text = when (selected) {
                        60 -> "Start 60-second session"
                        300 -> "Start 5-minute session"
                        else -> "Start 2-minute session"
                    },
                    onClick = { onPick(selected) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Shared private helpers
// ---------------------------------------------------------------------------

/** Abstract aurora placeholder tile (no stock imagery, layout-final). */
@Composable
private fun AuroraTile(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .border(width = 1.dp, color = Aurora.GlassBorder, shape = shape),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Aurora.Deep, Aurora.Teal.copy(alpha = 0.7f)),
                    start = Offset(0f, size.height),
                    end = Offset(size.width, 0f),
                ),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Aurora.Mint.copy(alpha = 0.35f), Color.Transparent),
                    center = Offset(size.width * 0.75f, size.height * 0.25f),
                    radius = size.width * 0.7f,
                ),
                radius = size.width * 0.7f,
                center = Offset(size.width * 0.75f, size.height * 0.25f),
            )
        }
    }
}

private fun durationLabel(durationSec: Int): String = when {
    durationSec < 60 -> "$durationSec seconds"
    durationSec % 60 == 0 -> {
        val minutes = durationSec / 60
        if (minutes == 1) "1 minute" else "$minutes minutes"
    }
    else -> "about ${ceil(durationSec / 60.0).toInt()} minutes"
}

// ---------------------------------------------------------------------------
// Breathing session (audit §6: time dose, honest completion, preselect)
// Routed from AppNav (breathing / breathing/{pattern}); replaces the
// old PlayerScreens breathing screen, deleted in integration.
// ---------------------------------------------------------------------------

private fun clockLabel(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

@Composable
private fun LaneMutedText(text: String, center: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = Aurora.TextMuted,
        textAlign = if (center) {
            androidx.compose.ui.text.style.TextAlign.Center
        } else {
            androidx.compose.ui.text.style.TextAlign.Start
        },
    )
}

/** Bundled gong for a pattern id; box is our own pattern and has no
 *  original gong track, so it stays silent rather than borrowing one. */
private fun breathingGongFor(patternId: String): BreathingGong? = when (patternId) {
    "4-7-8" -> BreathingGong.FOUR_SEVEN_EIGHT
    "diaphragm" -> BreathingGong.DIAPHRAGM
    "kegel-4-8" -> BreathingGong.KEGEL_4_8
    "alternate-nostril" -> BreathingGong.NOSTRIL
    "pursed-lips" -> BreathingGong.PURSED_LIPS
    else -> null
}

/**
 * Breathing player dosed by time (~2 minutes per pattern, whole cycles).
 * Completion is honest: only the full dose or ≥80% of it records
 * `completed = true` (streak credit); ending earlier records an
 * incomplete session with its actual duration, after a confirm that
 * says so plainly. [initialPatternId] preselects the routed pattern
 * (Train chips); the picker locks once started.
 *
 * In audible cue mode ([CueMode.TONES]) the pattern's bundled gong
 * track loops for the dose (SessionCues.cueBreathingGong): it pauses
 * with the player/end-confirm, resumes in place, and stops on finish
 * or leaving the screen. VIBRATION/SILENT never play audio.
 */
@Composable
fun BreathingSessionScreen(
    initialPatternId: String? = null,
    level: Int = 1,
    cueMode: CueMode = CueMode.VIBRATION,
    onFinish: (SessionRecord) -> Unit,
    onBack: () -> Unit,
) {
    var patternId by rememberSaveable {
        mutableStateOf(breathPatternById(initialPatternId).id)
    }
    val pattern = breathPatternById(patternId)
    val cycles = breathingCycles(pattern)
    val doseSec = breathingDoseSec(pattern)

    var started by rememberSaveable { mutableStateOf(false) }
    var paused by rememberSaveable { mutableStateOf(false) }
    var cycle by rememberSaveable { mutableIntStateOf(1) }
    var phaseIndex by rememberSaveable { mutableIntStateOf(0) }
    var secondsLeft by rememberSaveable {
        mutableIntStateOf(pattern.phases[0].seconds)
    }
    var elapsed by rememberSaveable { mutableIntStateOf(0) }
    var complete by rememberSaveable { mutableStateOf(false) }
    var finished by rememberSaveable { mutableStateOf(false) }
    var showEndConfirm by rememberSaveable { mutableStateOf(false) }
    var resumeAfterConfirm by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    val cues = remember(cueMode) { SessionCues(context, cueMode) }
    var gongStarted by remember { mutableStateOf(false) }
    DisposableEffect(cues) {
        onDispose { cues.release() }
    }

    val phase = pattern.phases[phaseIndex.coerceIn(0, pattern.phases.lastIndex)]

    fun finishOnce(completed: Boolean) {
        if (finished) return
        finished = true
        cues.stopBreathingGong()
        gongStarted = false
        onFinish(
            SessionRecord(
                epochDay = LocalDate.now().toEpochDay(),
                type = SessionType.BREATHING,
                level = level,
                squeezes = 0,
                longestHoldSec = 0,
                durationSec = elapsed,
                completed = completed,
                endReason = if (completed) null else "ended_early",
            ),
        )
    }

    fun advanceOneSecond() {
        if (finished || complete) return
        elapsed += 1
        if (secondsLeft > 1) {
            secondsLeft -= 1
            return
        }
        if (phaseIndex < pattern.phases.lastIndex) {
            phaseIndex += 1
            secondsLeft = pattern.phases[phaseIndex].seconds
        } else if (cycle < cycles) {
            cycle += 1
            phaseIndex = 0
            secondsLeft = pattern.phases[0].seconds
        } else {
            complete = true
            paused = false
        }
    }

    LaunchedEffect(started, paused, cycle, phaseIndex, secondsLeft, complete, finished) {
        if (started && !paused && !complete && !finished && !showEndConfirm) {
            delay(1000)
            advanceOneSecond()
        }
    }

    // Gong follows the player state exactly: start (looping) on Start,
    // pause in place on Pause/end-confirm, resume in place, stop on
    // complete/finish. Leaving the screen releases cues (dispose above).
    LaunchedEffect(started, paused, complete, finished, showEndConfirm, pattern.id) {
        if (cueMode != CueMode.TONES) return@LaunchedEffect
        when {
            complete || finished -> {
                cues.stopBreathingGong()
                gongStarted = false
            }
            started && !paused && !showEndConfirm -> {
                val gong = breathingGongFor(pattern.id)
                if (gong != null && (!gongStarted || !cues.resumeBreathingGong())) {
                    cues.cueBreathingGong(gong, loop = true)
                    gongStarted = true
                }
            }
            started -> cues.pauseBreathingGong()
        }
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
                title = "Breathing",
                subtitle = "About ${durationLabel(doseSec)} · counts toward today",
                onBack = {
                    cues.stopBreathingGong()
                    onBack()
                },
            )
            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (item in breathPatternSpecs) {
                    GlassChip(
                        text = item.name,
                        selected = item.id == pattern.id,
                        onClick = {
                            if (!started) {
                                patternId = item.id
                                phaseIndex = 0
                                cycle = 1
                                secondsLeft = item.phases[0].seconds
                            }
                        },
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            LaneMutedText(pattern.detail, center = true)
            if (started && !complete) {
                Spacer(modifier = Modifier.height(4.dp))
                LaneMutedText("Pattern locks once you start.", center = true)
            }

            Spacer(modifier = Modifier.height(20.dp))

            LivingOrb(
                phaseProgress = when {
                    complete -> 1f
                    !started -> 0f
                    else -> ((phase.seconds - secondsLeft).toFloat() /
                        phase.seconds.toFloat()).coerceIn(0f, 1f)
                },
                intensity = when {
                    complete -> 0.6f
                    !started || paused -> 0.35f
                    else -> phase.intensity
                },
                label = when {
                    complete -> "Done"
                    !started -> pattern.name
                    paused -> "Paused"
                    else -> phase.label
                },
                sublabel = when {
                    complete -> "$cycles rounds · ${clockLabel(elapsed)}"
                    !started -> "Tap start when ready"
                    paused -> "Tap resume"
                    else -> "${secondsLeft}s"
                },
            )

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Round ${cycle.coerceAtMost(cycles)} of $cycles · " +
                    "${clockLabel(elapsed)} of ~${clockLabel(doseSec)}",
                style = MaterialTheme.typography.bodyMedium,
                color = Aurora.TextMuted,
            )
            Spacer(modifier = Modifier.height(12.dp))
            AuroraProgressBar(
                progress = if (doseSec > 0) {
                    elapsed.toFloat() / doseSec.toFloat()
                } else {
                    0f
                },
            )
            Spacer(modifier = Modifier.height(8.dp))
            LaneMutedText(
                when {
                    complete -> "Nice and slow. That counts toward today."
                    breathingCompleted(elapsed, doseSec) ->
                        "You've done enough for this to count toward today — " +
                            "finish the rounds or stop here."
                    else ->
                        "Follow the orb. Shoulders down, jaw soft. This counts " +
                            "toward today once you're through most of the dose."
                },
                center = true,
            )

            Spacer(modifier = Modifier.height(28.dp))

            if (complete) {
                PrimaryCta(
                    text = "Done",
                    onClick = { finishOnce(completed = true) },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // One primary: Start/Resume. Pause while running is
                    // chrome, so it drops to secondary weight.
                    if (!started || paused) {
                        PrimaryCta(
                            text = if (!started) "Start" else "Resume",
                            onClick = {
                                started = true
                                paused = false
                            },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        SecondaryCta(
                            text = "Pause",
                            onClick = { paused = true },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (started) {
                        GlassChip(
                            text = "Finish",
                            onClick = {
                                if (breathingCompleted(elapsed, doseSec)) {
                                    finishOnce(completed = true)
                                } else {
                                    resumeAfterConfirm = !paused
                                    paused = true
                                    showEndConfirm = true
                                }
                            },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showEndConfirm) {
        AlertDialog(
            onDismissRequest = {
                showEndConfirm = false
                if (resumeAfterConfirm) paused = false
            },
            title = { Text("End breathing early?") },
            text = {
                Text(
                    "You're at ${clockLabel(elapsed)} of about " +
                        "${clockLabel(doseSec)}. Ending now saves this as an " +
                        "incomplete session — it won't count toward today or " +
                        "your streak yet. No penalty either way.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEndConfirm = false
                        finishOnce(completed = false)
                    },
                ) {
                    Text("End anyway", color = Aurora.TextPrimary)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showEndConfirm = false
                        if (resumeAfterConfirm) paused = false
                    },
                ) {
                    Text("Keep going", color = Aurora.TextPrimary)
                }
            },
            containerColor = Aurora.Deep,
            titleContentColor = Aurora.TextPrimary,
            textContentColor = Aurora.TextMuted,
        )
    }
}

// ---------------------------------------------------------------------------
// Body program detail + fitness player (audit §8)
// Routed from AppNav (program/{name} / fitness/{program}); replaces
// the old placeholder program/fitness screens, deleted in integration.
// ---------------------------------------------------------------------------

/** Program detail with real cover, exercise thumbnails, and structured dose. */
@Composable
fun BodyProgramDetailScreen(
    program: ProgramItem,
    onStart: () -> Unit,
    onBack: () -> Unit,
) {
    val heroCover by rememberBundledCover(program.coverPath)
    AuroraCanvas {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            ScreenHeader(
                title = program.name,
                subtitle = "${program.doses.size} exercises · " +
                    "~${ceil(program.doseDurationSec / 60.0).toInt()} min · " +
                    programDifficultyLabel(program.difficulty),
                onBack = onBack,
            )
            Spacer(modifier = Modifier.height(16.dp))

            val heroBitmap = heroCover
            if (heroBitmap != null) {
                val heroShape = RoundedCornerShape(18.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .clip(heroShape)
                        .border(1.dp, Aurora.GlassBorder, heroShape),
                ) {
                    Image(
                        bitmap = heroBitmap,
                        contentDescription = "${program.name} cover",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Aurora.Ink.copy(alpha = 0.78f)),
                                ),
                            ),
                    )
                    Text(
                        text = "Guided offline demos · paced reps & holds",
                        style = MaterialTheme.typography.labelLarge,
                        color = Aurora.TextPrimary,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (program.doses.isEmpty()) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No exercises in this program yet.",
                            style = MaterialTheme.typography.titleMedium,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LaneMutedText("Check back once the program content lands.")
                    }
                }
                program.doses.forEachIndexed { index, dose ->
                    val thumb by rememberBundledCover(dose.thumbPath)
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val thumbBitmap = thumb
                            if (thumbBitmap != null) {
                                val thumbShape = RoundedCornerShape(12.dp)
                                Image(
                                    bitmap = thumbBitmap,
                                    contentDescription = "${dose.name} preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(thumbShape)
                                        .border(1.dp, Aurora.GlassBorder, thumbShape),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Aurora.GlassStrongFill),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Aurora.TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = dose.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Aurora.TextPrimary,
                                )
                                LaneMutedText(dose.doseLabel)
                            }
                            if (dose.bilateral || dose.hasHold) {
                                Text(
                                    text = if (dose.bilateral) "Both sides" else "Hold",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Aurora.TextMuted,
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            Spacer(modifier = Modifier.height(16.dp))
            PrimaryCta(
                text = if (program.doses.isEmpty()) {
                    "No exercises yet"
                } else {
                    "Start program"
                },
                onClick = onStart,
                modifier = Modifier.fillMaxWidth(),
                enabled = program.doses.isNotEmpty(),
            )
        }
    }
}

/**
 * Fitness player that sequences ALL exercises in the program at their
 * prescribed dose (audit §8): auto-paced reps, bilateral change-sides
 * only when the exercise is bilateral, hold pauses, ~3s next-exercise
 * transitions, pause / skip-exercise / end-early. Finishing (or reaching
 * ≥80% of the planned dose) logs a completed BODY session; ending
 * earlier logs a partial BODY session with its actual duration and no
 * streak credit. Exactly one record is emitted via [onFinish].
 */
@Composable
fun FitnessProgramPlayerScreen(
    programName: String,
    doses: List<ExerciseDose>,
    level: Int = 1,
    onFinish: (SessionRecord) -> Unit,
    onBack: () -> Unit,
) {
    val segments = remember(doses) { fitnessSegments(doses) }
    val plannedSec = remember(segments) { segments.sumOf { it.seconds } }

    var started by rememberSaveable { mutableStateOf(false) }
    var paused by rememberSaveable { mutableStateOf(false) }
    var segmentIndex by rememberSaveable { mutableIntStateOf(0) }
    var secondsLeft by rememberSaveable {
        mutableIntStateOf(segments.firstOrNull()?.seconds ?: 0)
    }
    var elapsed by rememberSaveable { mutableIntStateOf(0) }
    var exercisesDone by rememberSaveable { mutableIntStateOf(0) }
    var exercisesSkipped by rememberSaveable { mutableIntStateOf(0) }
    var complete by rememberSaveable { mutableStateOf(false) }
    var finished by rememberSaveable { mutableStateOf(false) }
    var showEndConfirm by rememberSaveable { mutableStateOf(false) }
    var resumeAfterConfirm by rememberSaveable { mutableStateOf(false) }

    val segment = segments.getOrNull(segmentIndex)
    val currentDose = segment?.let { doses.getOrNull(it.exerciseIndex) }
    val countsTowardToday = fitnessCompleted(
        plannedSec = plannedSec,
        actualSec = elapsed,
        exercisesDone = exercisesDone,
        exercisesTotal = doses.size,
    )

    fun finishOnce(completed: Boolean, endReason: String?) {
        if (finished) return
        finished = true
        onFinish(
            SessionRecord(
                epochDay = LocalDate.now().toEpochDay(),
                type = SessionType.BODY,
                level = level,
                squeezes = 0,
                longestHoldSec = 0,
                durationSec = elapsed,
                completed = completed,
                endReason = endReason,
            ),
        )
    }

    fun moveTo(index: Int) {
        if (index >= segments.size) {
            complete = true
            paused = false
        } else {
            segmentIndex = index
            secondsLeft = segments[index].seconds
        }
    }

    fun advanceOneSecond() {
        if (finished || complete) return
        val current = segments.getOrNull(segmentIndex) ?: run {
            complete = true
            return
        }
        elapsed += 1
        if (secondsLeft > 1) {
            secondsLeft -= 1
            return
        }
        val next = segments.getOrNull(segmentIndex + 1)
        // An exercise is done when its last work/hold segment ends
        // (the following segment is a transition, another exercise, or
        // the end of the program).
        if (current.kind != FitnessSegmentKind.TRANSITION &&
            (next == null || next.exerciseIndex != current.exerciseIndex)
        ) {
            exercisesDone += 1
        }
        moveTo(segmentIndex + 1)
    }

    fun skipExercise() {
        val current = segments.getOrNull(segmentIndex) ?: return
        if (complete || finished) return
        exercisesSkipped += 1
        val nextIndex = segments.indexOfFirst {
            it.exerciseIndex > current.exerciseIndex
        }
        if (nextIndex < 0) {
            complete = true
            paused = false
        } else {
            moveTo(nextIndex)
        }
    }

    LaunchedEffect(started, paused, segmentIndex, secondsLeft, complete, finished) {
        if (started && !paused && !complete && !finished && !showEndConfirm) {
            delay(1000)
            advanceOneSecond()
        }
    }

    val plannedElapsed = if (segment == null) {
        plannedSec
    } else {
        segments.take(segmentIndex).sumOf { it.seconds } +
            (segment.seconds - secondsLeft).coerceAtLeast(0)
    }
    val exerciseNumber = when {
        doses.isEmpty() -> 0
        complete -> doses.size
        else -> ((segment?.exerciseIndex ?: 0) + 1).coerceAtMost(doses.size)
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
                title = programName,
                subtitle = if (doses.isEmpty()) {
                    "No exercises yet"
                } else {
                    "Exercise $exerciseNumber of ${doses.size} · " +
                        clockLabel(elapsed)
                },
                onBack = onBack,
            )
            Spacer(modifier = Modifier.height(16.dp))

            val activeVideoPath = currentDose?.videoPath.orEmpty()
            var videoFailed by remember(activeVideoPath) { mutableStateOf(false) }
            val stageHeadline = when {
                complete -> "Done"
                doses.isEmpty() -> "No exercises"
                !started -> currentDose?.name ?: programName
                paused -> "Paused"
                segment?.kind == FitnessSegmentKind.HOLD -> "Hold · ${currentDose?.name ?: ""}"
                segment?.kind == FitnessSegmentKind.CHANGE_SIDES -> "Change sides"
                segment?.kind == FitnessSegmentKind.TRANSITION -> "Next up · ${currentDose?.name ?: ""}"
                else -> currentDose?.name ?: programName
            }
            val stageSublabel = when {
                complete -> "${clockLabel(elapsed)} · " +
                    "$exercisesDone of ${doses.size} exercises"
                doses.isEmpty() -> "Nothing to play yet"
                !started ->
                    "~${ceil(fitnessDoseSec(doses) / 60.0).toInt()} min · " +
                        "tap start when ready"
                paused -> "Tap resume"
                segment?.kind == FitnessSegmentKind.HOLD ->
                    "${secondsLeft}s hold"
                segment?.kind == FitnessSegmentKind.CHANGE_SIDES ->
                    "Other side in ${secondsLeft}s"
                segment?.kind == FitnessSegmentKind.TRANSITION ->
                    "Starting in ${secondsLeft}s"
                segment != null && segment.reps > 0 ->
                    "Rep ${repAt(segment, segment.seconds - secondsLeft)} " +
                        "of ${segment.reps} · ${secondsLeft}s"
                else -> "${secondsLeft}s"
            }

            GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (!complete && activeVideoPath.isNotBlank() && !videoFailed) {
                        BundledVideoBox(
                            assetPath = activeVideoPath,
                            contentDescription = "${currentDose?.name ?: programName} exercise demo",
                            paused = paused || showEndConfirm,
                            onError = { videoFailed = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.52f),
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stageHeadline,
                            style = MaterialTheme.typography.headlineSmall,
                            color = Aurora.TextPrimary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stageSublabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = Aurora.Mint,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    } else {
                        LivingOrb(
                            phaseProgress = when {
                                complete -> 1f
                                !started || segment == null -> 0f
                                else -> ((segment.seconds - secondsLeft).toFloat() /
                                    segment.seconds.toFloat()).coerceIn(0f, 1f)
                            },
                            intensity = when {
                                complete -> 0.6f
                                !started || paused -> 0.3f
                                segment?.kind == FitnessSegmentKind.HOLD -> 0.85f
                                segment?.kind == FitnessSegmentKind.WORK -> 0.75f
                                else -> 0.4f
                            },
                            label = stageHeadline,
                            sublabel = stageSublabel,
                            modifier = Modifier.size(210.dp),
                            contentDescription = when {
                                complete -> "$programName complete"
                                else -> "${currentDose?.name ?: programName}, " +
                                    "exercise $exerciseNumber of ${doses.size}"
                            },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (doses.isNotEmpty()) {
                Text(
                    text = buildList {
                        add("Exercise $exerciseNumber of ${doses.size}")
                        if (currentDose != null && !complete) {
                            add(currentDose.doseLabel)
                            if (currentDose.bilateral && segment != null &&
                                segment.kind != FitnessSegmentKind.TRANSITION
                            ) {
                                add("Side ${segment.side + 1} of 2")
                            }
                        }
                        add(
                            "${clockLabel(plannedElapsed)} of " +
                                "~${clockLabel(plannedSec)}",
                        )
                    }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Aurora.TextMuted,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(12.dp))
                AuroraProgressBar(
                    progress = if (plannedSec > 0) {
                        plannedElapsed.toFloat() / plannedSec.toFloat()
                    } else {
                        0f
                    },
                )
                Spacer(modifier = Modifier.height(12.dp))
                LaneMutedText(
                    when {
                        complete && countsTowardToday ->
                            "Program done — that counts toward today." +
                                if (exercisesSkipped > 0) {
                                    " ($exercisesSkipped skipped.)"
                                } else {
                                    ""
                                }
                        complete ->
                            "Program ended. This saves as a partial session " +
                                "and won't count toward today's streak."
                        segment?.kind == FitnessSegmentKind.CHANGE_SIDES ->
                            "Swap sides — same exercise, other side."
                        segment?.kind == FitnessSegmentKind.TRANSITION ->
                            "Rest a breath. Next: ${currentDose?.name ?: ""}."
                        segment?.kind == FitnessSegmentKind.HOLD ->
                            "Hold steady and keep breathing."
                        currentDose?.bilateral == true ->
                            "One side at a time — we'll prompt the swap."
                        else -> "Steady pace — the counter keeps time for you."
                    },
                    center = true,
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            when {
                doses.isEmpty() -> {
                    PrimaryCta(
                        text = "Back",
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                complete -> {
                    PrimaryCta(
                        text = "Done",
                        onClick = {
                            finishOnce(
                                completed = countsTowardToday,
                                endReason = if (countsTowardToday) {
                                    null
                                } else {
                                    "ended_early"
                                },
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!started || paused) {
                            PrimaryCta(
                                text = if (!started) "Start program" else "Resume",
                                onClick = {
                                    started = true
                                    paused = false
                                },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            SecondaryCta(
                                text = "Pause",
                                onClick = { paused = true },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (started) {
                            GlassChip(text = "Skip exercise", onClick = { skipExercise() })
                        }
                    }
                    if (started) {
                        Spacer(modifier = Modifier.height(12.dp))
                        GlassChip(
                            text = "End early",
                            onClick = {
                                resumeAfterConfirm = !paused
                                paused = true
                                showEndConfirm = true
                            },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showEndConfirm) {
        AlertDialog(
            onDismissRequest = {
                showEndConfirm = false
                if (resumeAfterConfirm) paused = false
            },
            title = { Text("End program early?") },
            text = {
                Text(
                    if (countsTowardToday) {
                        "You've done $exercisesDone of ${doses.size} exercises " +
                            "in ${clockLabel(elapsed)} — enough for this to " +
                            "count toward today. Ending now saves it as a " +
                            "completed body session."
                    } else {
                        "You've done $exercisesDone of ${doses.size} exercises " +
                            "in ${clockLabel(elapsed)}. Ending now saves this " +
                            "as a partial session with your actual time — it " +
                            "won't count toward today's streak yet. " +
                            "No penalty either way."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEndConfirm = false
                        finishOnce(
                            completed = countsTowardToday,
                            endReason = if (countsTowardToday) {
                                null
                            } else {
                                "ended_early"
                            },
                        )
                    },
                ) {
                    Text("End anyway", color = Aurora.TextPrimary)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showEndConfirm = false
                        if (resumeAfterConfirm) paused = false
                    },
                ) {
                    Text("Keep going", color = Aurora.TextPrimary)
                }
            },
            containerColor = Aurora.Deep,
            titleContentColor = Aurora.TextPrimary,
            textContentColor = Aurora.TextMuted,
        )
    }
}
