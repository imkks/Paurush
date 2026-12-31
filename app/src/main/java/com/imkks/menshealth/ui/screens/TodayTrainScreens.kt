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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TrendingUp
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import androidx.compose.ui.unit.sp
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
import com.imkks.menshealth.content.BundledMedia
import com.imkks.menshealth.domain.visibleBreathPatterns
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
import com.imkks.menshealth.ui.components.ExerciseAnimationBox
import com.imkks.menshealth.ui.components.GlassCard
import com.imkks.menshealth.ui.components.GlassChip
import com.imkks.menshealth.ui.components.GlassIconButton
import com.imkks.menshealth.ui.components.HeroCard
import com.imkks.menshealth.ui.components.IconBadge
import com.imkks.menshealth.ui.components.SegmentedControl
import com.imkks.menshealth.ui.components.LivingOrb
import com.imkks.menshealth.ui.components.PrimaryCta
import com.imkks.menshealth.ui.components.SecondaryCta
import com.imkks.menshealth.ui.components.ScreenHeader
import com.imkks.menshealth.ui.components.SectionTitle
import com.imkks.menshealth.ui.components.StreakPill
import com.imkks.menshealth.ui.components.rememberBundledCover
import com.imkks.menshealth.ui.theme.Aurora
import com.imkks.menshealth.ui.theme.AuroraRadius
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
 * Eligibility-aware suggestion mapping (pure rules in
 * domain/FitnessBreathingLogic.kt). Today no longer shows the rotating
 * card — each kind lives on Train/Progress; only the level-gate test
 * line stays in the hero. Kept as the typed mapping for callers/tests.
 */
fun todaySuggestionUi(inputs: SuggestionInputs): TodaySuggestionUi? =
    when (todaySuggestion(inputs)) {
        SuggestionKind.BREATHING -> TodaySuggestionUi(
            TodaySuggestionKind.BREATHING,
            "Breathing · 2 min",
            "Counts today.",
        )
        SuggestionKind.FITNESS -> TodaySuggestionUi(
            TodaySuggestionKind.FITNESS,
            "Body program",
            "Counts today.",
        )
        SuggestionKind.TEST -> TodaySuggestionUi(
            TodaySuggestionKind.TEST,
            "Pelvic test",
            if (inputs.levelGateNeedsTest) {
                "Last step to the next level."
            } else {
                "Your longest hold, measured."
            },
        )
        SuggestionKind.KNOWLEDGE -> TodaySuggestionUi(
            TodaySuggestionKind.KNOWLEDGE,
            "Knowledge check · 1 min",
            "See what stuck.",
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
        title = { Text("Done for today. Rest builds it.") },
        text = {
            Text(
                if (plannedToday <= 0) {
                    "Rest day. Recovery builds it."
                } else {
                    "$completedToday/$plannedToday done. Rest builds it."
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
        containerColor = Aurora.EmberDeep,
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
                    "Earned. ${PlanEngine.sessionDurationLabel(level)} sessions now."
                } else {
                    "Now Level $level. Switch back anytime."
                },
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = Aurora.TextPrimary)
            }
        },
        containerColor = Aurora.EmberDeep,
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
    // Retained for caller compatibility; the rotating suggestion card is
    // gone (each kind lives on Train/Progress). Only the level-gate test
    // line below still uses [levelGateNeedsTest].
    lastTestEpochDay: Long? = null,
    levelGateNeedsTest: Boolean = false,
    breathingDoneToday: Boolean = false,
    fitnessDoneToday: Boolean = false,
    knowledgeDoneToday: Boolean = false,
    /** Today's tip already opened (TipReadStore); shows a quiet "Read". */
    tipRead: Boolean = false,
    /**
     * Retained for caller compatibility. Strength score lives on
     * Progress now; the hero orb ring shows today's dose progress.
     */
    strengthScore: Int? = null,
    /** Real journey day (ProgressLogic.journeyDay); 1 before first session. */
    journeyDay: Int = 1,
    /** Real logged total minutes for the stat pill. */
    totalMinutes: Int = 0,
    onOpenReminder: () -> Unit = {},
) {
    val today = remember(plan.epochDay) { LocalDate.ofEpochDay(plan.epochDay) }
    val planned = plan.sessionsPlanned.coerceAtLeast(1)
    val doneToday = plan.sessionsDone >= planned
    var tipExpanded by rememberSaveable(tipTitle) { mutableStateOf(false) }

    // Every Today start path funnels through the overtraining gate; the
    // pending action runs only on "Proceed anyway".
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
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.FitnessCenter,
                            contentDescription = null,
                            tint = Aurora.Signal,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "PAURUSH",
                            style = MaterialTheme.typography.labelLarge,
                            color = Aurora.TextPrimary,
                            letterSpacing = 2.sp,
                            modifier = Modifier.weight(1f),
                        )
                        GlassIconButton(
                            icon = Icons.Outlined.AccountCircle,
                            contentDescription = "Profile",
                            onClick = onAvatar,
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = "DAY ${journeyDay.coerceAtLeast(1)} · LEVEL ${plan.prescription.level}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Aurora.TextMuted,
                        letterSpacing = 1.2.sp,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Stronger.\nEvery day.",
                        style = MaterialTheme.typography.displayMedium,
                        color = Aurora.TextPrimary,
                    )
                }
            }
            item {
                val hero by rememberBundledCover(BundledMedia.TODAY_HERO)
                hero?.let { bitmap ->
                    Image(
                        bitmap = bitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(168.dp)
                            .clip(RoundedCornerShape(AuroraRadius.Md)),
                    )
                }
            }
            // Card 1 of 3: the dose. Orb = level, ring = today's progress,
            // Start is the only loud thing; week dots + 60s chip live here.
            item {
                Entrance(index = 0) {
                HeroCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        RitualOrb(
                            score = when {
                                plan.isRestDay || doneToday -> 100
                                else -> plan.sessionsDone * 100 / planned
                            },
                            label = "${ceil(plan.prescription.durationSec / 60.0).toInt()} min",
                            sublabel = "",
                            size = 192.dp,
                            contentDescription = "Level ${plan.prescription.level}, " +
                                "${plan.prescription.name}. " +
                                "${plan.sessionsDone} of $planned sessions done today",
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        when {
                            plan.isRestDay -> {
                                Text(
                                    text = "Rest day. Recovery builds it.",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Aurora.TextPrimary,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Tomorrow · Level ${plan.prescription.level} · " +
                                        durationLabel(plan.prescription.durationSec),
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
                                    text = "${plan.sessionsDone}/$planned today · " +
                                        "Tomorrow Level ${plan.prescription.level} · " +
                                        durationLabel(plan.prescription.durationSec),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Aurora.TextMuted,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                GlassChip(text = "Train again") { gatedStart(onStart) }
                            }
                            else -> {
                                Text(
                                    text = "Today's ritual · ${plan.prescription.name} · " +
                                        "${plan.prescription.totalSqueezes} squeezes" +
                                        if (planned > 1) {
                                            " · ${plan.sessionsDone + 1}/$planned"
                                        } else {
                                            ""
                                        },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Aurora.TextMuted,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                                if (plan.note.isNotBlank() &&
                                    (plan.isReEntry || plan.note.startsWith("Gentle") ||
                                        plan.note.startsWith("Felt") ||
                                        plan.note.startsWith("Stepping"))
                                ) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = plan.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Aurora.TextMuted,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                PrimaryCta(
                                    text = "Start",
                                    icon = Icons.Filled.PlayArrow,
                                    onClick = { gatedStart(onStart) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        if (levelGateNeedsTest && profile.level < 5) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(role = Role.Button) {
                                        onSuggestion(TodaySuggestionKind.TEST)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MonitorHeart,
                                    contentDescription = null,
                                    tint = Aurora.Signal,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Pelvic test due · unlocks Level " +
                                        "${profile.level + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Aurora.TextPrimary,
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector =
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = Aurora.TextFaint,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TodayStatPill(
                        icon = Icons.Outlined.LocalFireDepartment,
                        text = "${streak.currentStreak} day streak",
                        modifier = Modifier.weight(1f),
                    )
                    TodayStatPill(
                        icon = Icons.Outlined.Schedule,
                        text = "$totalMinutes min total",
                        modifier = Modifier.weight(1f),
                    )
                    TodayStatPill(
                        icon = Icons.Outlined.TrendingUp,
                        text = "Level ${plan.prescription.level}",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (profile.remindersEnabled) {
                item {
                    val hour24 = profile.anchorMinuteOfDay / 60
                    val minute = profile.anchorMinuteOfDay % 60
                    val hour12 = if (hour24 % 12 == 0) 12 else hour24 % 12
                    val amPm = if (hour24 < 12) "AM" else "PM"
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onOpenReminder,
                        contentPadding = 16.dp,
                        cornerRadius = AuroraRadius.Pill,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsNone,
                                contentDescription = null,
                                tint = Aurora.TextMuted,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "${profile.anchor.label} · " +
                                    "$hour12:${minute.toString().padStart(2, '0')} $amPm",
                                style = MaterialTheme.typography.labelLarge,
                                color = Aurora.TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Aurora.TextMuted,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 20.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Week · ${weekDone.coerceIn(0, 7)}/7",
                            style = MaterialTheme.typography.labelLarge,
                            color = Aurora.TextMuted,
                            modifier = Modifier.weight(1f),
                        )
                        if (!plan.isRestDay && !doneToday) {
                            GlassChip(text = "Bad day? 60s") { gatedStart(onQuick60) }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    WeekDots(today = today, streak = streak)
                }
            }
            // Card 2 of 3: one continue row. Listening leads; reading stays
            // reachable as the quiet second line inside the same card.
            val primaryResume = continueListening ?: continueReading
            if (primaryResume != null) {
                item {
                    ResumeCard(
                        label = if (continueListening != null) {
                            "Continue listening"
                        } else {
                            "Continue reading"
                        },
                        resume = primaryResume,
                        isAudio = continueListening != null,
                        onClick = {
                            if (continueListening != null) {
                                onContinueListening(primaryResume.id)
                            } else {
                                onContinueReading(primaryResume.id)
                            }
                        },
                        secondary = continueReading.takeIf {
                            continueListening != null
                        },
                        onSecondaryClick = {
                            continueReading?.let { onContinueReading(it.id) }
                        },
                    )
                }
            }
            // Card 3 of 3: the tip itself. Tap expands it here; Library
            // stays one quiet tap away inside the expanded state.
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = if (tipTitle.isNotBlank()) {
                        { tipExpanded = !tipExpanded }
                    } else {
                        null
                    },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Day tip",
                            style = MaterialTheme.typography.labelLarge,
                            color = Aurora.TextMuted,
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        if (tipRead) {
                            Text(
                                text = "Read",
                                style = MaterialTheme.typography.labelMedium,
                                color = Aurora.TextFaint,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        if (tipTitle.isNotBlank()) {
                            Icon(
                                imageVector = if (tipExpanded) {
                                    Icons.Filled.KeyboardArrowUp
                                } else {
                                    Icons.Filled.KeyboardArrowDown
                                },
                                contentDescription = if (tipExpanded) {
                                    "Collapse tip"
                                } else {
                                    "Expand tip"
                                },
                                tint = Aurora.TextFaint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = tipTitle.ifBlank { "No tip today" },
                        style = MaterialTheme.typography.titleMedium,
                        color = Aurora.TextPrimary,
                    )
                    if (tipExpanded && tipBody.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = tipBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Aurora.TextMuted,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        GlassChip(text = "Open in Library", onClick = onOpenTip)
                    }
                }
            }
            // Conditional side quest, below the tip: one compact row,
            // check-in stays 1 tap in place.
            if (activeChallenge != null) {
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onOpenChallenge(activeChallenge.id) },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeChallenge.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Aurora.TextPrimary,
                                    maxLines = 1,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Day ${activeChallenge.dayNumber}/" +
                                        "${activeChallenge.totalDays} · " +
                                        "${activeChallenge.checkinsDone} check-ins",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Aurora.TextMuted,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            if (activeChallenge.checkedInToday) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Checked in today",
                                    tint = Aurora.Signal,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                GlassChip(
                                    text = "Check in",
                                    onClick = onChallengeCheckin,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        AuroraProgressBar(
                            progress = if (activeChallenge.totalDays > 0) {
                                activeChallenge.checkinsDone.toFloat() /
                                    activeChallenge.totalDays.toFloat()
                            } else {
                                0f
                            },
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

@Composable
private fun TodayStatPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    modifier: Modifier = Modifier,
) {
    GlassCard(
        modifier = modifier,
        contentPadding = 12.dp,
        cornerRadius = AuroraRadius.Pill,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Aurora.TextMuted,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = Aurora.TextMuted,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

/** One continue card for Today (real data only; caller hides when none). */
@Composable
private fun ResumeCard(
    label: String,
    resume: TodayResumeUi,
    isAudio: Boolean,
    onClick: () -> Unit,
    secondary: TodayResumeUi? = null,
    onSecondaryClick: () -> Unit = {},
) {
    val cover by rememberBundledCover(resume.coverPath)
    GlassCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val bitmap = cover
            if (bitmap != null) {
                val shape = RoundedCornerShape(12.dp)
                Image(
                    bitmap = bitmap,
                    contentDescription = "${resume.title} cover",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(shape)
                        .border(1.dp, Aurora.GlassBorder, shape),
                )
            } else {
                AuroraTile(modifier = Modifier.size(48.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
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
                if (resume.subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = resume.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Aurora.TextMuted,
                        maxLines = 1,
                    )
                }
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
        if (secondary != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = onSecondaryClick)
                    .padding(vertical = 8.dp),
            ) {
                Text(
                    text = "Also reading · ${secondary.title}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Aurora.TextMuted,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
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
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription = "${day.dayOfWeek.name.lowercase()} $stateLabel"
                },
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                trained -> Aurora.Crimson
                                frozen -> Aurora.Signal.copy(alpha = 0.35f)
                                rested -> Aurora.GlassStrongFill
                                else -> Aurora.GlassFill
                            },
                        )
                        .border(
                            width = if (isToday) 2.dp else 1.dp,
                            color = if (isToday) Aurora.Signal else Aurora.GlassBorder,
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        trained -> Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = Aurora.OnAccent,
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
        coverPath = "media/exercise-frames/childs-pose/8.webp",
    ),
    BodyProgram(
        id = "pelvic_core",
        name = "Pelvic Core & Glute Foundation",
        exercises = 6,
        difficulty = 2,
        doseSec = 290,
        coverPath = "media/exercise-frames/glute-bridge/8.webp",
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
    // Pattern chips preselect the routed pattern.
    // AppNav routes this to breathing/{pattern}.
    onBreathingPattern: (String) -> Unit = { onBreathing() },
    onTest: () -> Unit,
    onFindMuscle: () -> Unit,
    onLevelPath: () -> Unit,
    onRestToday: () -> Unit = {},
    loadRestSuggested: Boolean = false,
    // Settings avatar, parity with the other tabs. Null until AppNav
    // wires it — never a dead tap target.
    onAvatar: (() -> Unit)? = null,
) {
    // Start row + quick chips funnel through the overtraining gate.
    // Breathing, body programs, test and guide are not gated (gentle /
    // not extra kegel load).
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
    val doneToday = plan.sessionsDone >= planned
    // Beginner-only lesson: gone once tested or past Level 1 (still
    // reachable from onboarding and the player help door).
    val showFindMuscle = profile.level < 2 && lastTestHold == null
    // Stitch segments, honestly mapped: Programs = level plan + body
    // programs, Exercises = breathing/test/guide, Quick = timed sessions.
    var segment by rememberSaveable { mutableIntStateOf(0) }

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
                    subtitle = "${profile.goal.label} · ${profile.anchor.label}",
                    onAvatar = onAvatar,
                )
            }
            item {
                SegmentedControl(
                    options = listOf("Programs", "Exercises", "Quick"),
                    selectedIndex = segment,
                    onSelect = { segment = it },
                )
            }
            // Hero program card: today's level plan, real progress.
            if (segment == 0) {
            item {
                HeroCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            RitualEyebrow(
                                when {
                                    plan.isRestDay -> "Rest day"
                                    doneToday -> "Done"
                                    plan.isReEntry -> "Back after a break"
                                    else -> "Today"
                                },
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Level ${plan.prescription.level} · " +
                                    plan.prescription.name,
                                style = MaterialTheme.typography.headlineSmall,
                                color = Aurora.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${plan.sessionsDone}/$planned · " +
                                    "${durationLabel(plan.prescription.durationSec)} · " +
                                    "${plan.prescription.totalSqueezes} squeezes",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Aurora.TextMuted,
                            )
                        }
                        RitualOrb(
                            score = if (plan.isRestDay || doneToday) {
                                100
                            } else {
                                plan.sessionsDone * 100 / planned
                            },
                            label = "L${plan.prescription.level}",
                            sublabel = "",
                            size = 104.dp,
                            contentDescription = "Level ${plan.prescription.level}",
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    AuroraProgressBar(
                        progress = plan.sessionsDone.toFloat() / planned.toFloat(),
                        contentDescription = "${plan.sessionsDone} of $planned sessions today",
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    if (plan.isRestDay || doneToday) {
                        GlassChip(
                            text = if (plan.isRestDay) "Train anyway" else "Train again",
                        ) { gatedStart(onContinue) }
                    } else {
                        PrimaryCta(
                            text = if (plan.sessionsDone > 0) "Continue" else "Start",
                            icon = Icons.Filled.PlayArrow,
                            onClick = { gatedStart(onContinue) },
                        )
                    }
                }
            }
            }
            if (segment == 2) {
                item {
                    QuietTrainRow(
                        icon = Icons.Outlined.Schedule,
                        title = "Quick squeeze",
                        subtitle = "60 seconds",
                        onClick = { gatedStart { onQuick(60) } },
                    )
                }
                item {
                    QuietTrainRow(
                        icon = Icons.Outlined.Schedule,
                        title = "Slow hold",
                        subtitle = "2 minutes",
                        onClick = { gatedStart { onQuick(120) } },
                    )
                }
                item {
                    QuietTrainRow(
                        icon = Icons.Outlined.Schedule,
                        title = "Deep release",
                        subtitle = "5 minutes",
                        onClick = { gatedStart { onQuick(300) } },
                    )
                }
            }
            if (segment == 1) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable(role = Role.Button, onClick = onBreathing),
                    ) {
                        IconBadge(icon = Icons.Filled.Spa, size = 56.dp)
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Breathing",
                                style = MaterialTheme.typography.titleMedium,
                                color = Aurora.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "2 min · counts today",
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
                        for (pattern in visibleBreathPatterns) {
                            GlassChip(
                                text = pattern.name,
                                onClick = { onBreathingPattern(pattern.id) },
                            )
                        }
                    }
                }
            }
            }
            if (segment == 0) {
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
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(92.dp)
                                                .clip(tileShape)
                                                .background(Color.Black)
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
                                                "~${ceil(program.doseSec / 60.0).toInt()} min"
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
                                                            Aurora.Crimson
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
            }
            // Quiet rows, ranked: proof, journey, beginner lesson.
            if (segment == 1) {
            item {
                QuietTrainRow(
                    icon = Icons.Filled.MonitorHeart,
                    title = "Pelvic test",
                    subtitle = if (lastTestHold != null) {
                        "Longest hold"
                    } else {
                        "Set your baseline"
                    },
                    onClick = onTest,
                ) {
                    Text(
                        text = lastTestHold?.let { "${it}s" } ?: "—",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Aurora.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            }
            if (segment == 0) {
            item {
                QuietTrainRow(
                    icon = Icons.Filled.ShowChart,
                    title = "Level ${profile.level} of 5",
                    subtitle = "${streak.currentStreak}-day streak",
                    onClick = onLevelPath,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(5) { index ->
                            Box(
                                modifier = Modifier
                                    .size(if (index + 1 == profile.level) 12.dp else 8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            index + 1 < profile.level -> Aurora.Crimson
                                            index + 1 == profile.level -> Aurora.Signal
                                            else -> Aurora.HairlineStrong
                                        },
                                    ),
                            )
                        }
                    }
                }
            }
            }
            if (segment == 1 && showFindMuscle) {
                item {
                    QuietTrainRow(
                        icon = Icons.Filled.Person,
                        title = "Find your muscle",
                        subtitle = "Feel the right lift",
                        onClick = onFindMuscle,
                    )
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

/** Quiet tappable row on Train: glass card, icon disc, label, chevron. */
@Composable
private fun QuietTrainRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = 16.dp,
        cornerRadius = AuroraRadius.Xl,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            IconBadge(icon = icon, size = 44.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Aurora.TextPrimary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Aurora.TextMuted,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            trailing()
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Aurora.TextMuted,
                modifier = Modifier.size(20.dp),
            )
        }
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
                color = if (lit) Aurora.Signal.copy(alpha = 0.85f)
                else Aurora.GlassBorder,
                start = prev,
                end = peak,
                strokeWidth = 3.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
            if (i < levels - 1) {
                drawLine(
                    color = if (i + 2 <= currentLevel) {
                        Aurora.Signal.copy(alpha = 0.85f)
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
                    color = Aurora.Crimson, radius = radius, center = peak,
                )
                level == currentLevel -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Aurora.Signal.copy(alpha = 0.55f), Color.Transparent,
                            ),
                            center = peak,
                            radius = radius * 2.6f,
                        ),
                        radius = radius * 2.6f,
                        center = peak,
                    )
                    drawCircle(color = Aurora.Signal, radius = radius, center = peak)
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
    LevelInfo(1, "Foundation", "Short holds. Find the lift."),
    LevelInfo(2, "Building", "Longer holds. More reps."),
    LevelInfo(3, "Strength", "Strong squeezes + flicks."),
    LevelInfo(4, "Endurance", "Long holds. Steady release."),
    LevelInfo(5, "Mastery", "Strength, speed, control."),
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
                        isCurrent -> "Preview only."
                        previewLevel > currentLevel ->
                            "Preview only. Switch = start here now."
                        else -> "Preview only. Easier is allowed."
                    },
                )
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                if (!isCurrent) {
                    TextButton(onClick = { onSwitchLevel(previewLevel) }) {
                        Text(
                            "Switch to this level",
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
        containerColor = Aurora.EmberDeep,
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
                    subtitle = "Preview free. Switch is your call",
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
                                "Earned Level ${eligibility.nextLevel}"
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
                                    else if (isDone || isCurrent) Aurora.Crimson
                                    else Aurora.GlassBorder,
                                ),
                        )
                        Box(
                            modifier = Modifier
                                .size((40 + info.level * 4).dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isCurrent -> Aurora.Signal
                                        isDone -> Aurora.Crimson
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
                                    tint = Aurora.OnAccent,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                Text(
                                    text = "${info.level}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isCurrent) Aurora.Obsidian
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
                                    else if (isDone) Aurora.Crimson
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
                                    text = "Next",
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
    QuickOption(60, "60 seconds", "Bad day. Counts fully."),
    QuickOption(120, "2 minutes", "Full set of holds.", recommended = true),
    QuickOption(300, "5 minutes", "Deeper session."),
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
                    title = "How much time?",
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
                                    if (isSelected) Aurora.Crimson else Aurora.GlassFill,
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) Aurora.Signal
                                    else Aurora.GlassBorder,
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected",
                                    tint = Aurora.OnAccent,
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
                    colors = listOf(Aurora.EmberDeep, Aurora.Crimson.copy(alpha = 0.7f)),
                    start = Offset(0f, size.height),
                    end = Offset(size.width, 0f),
                ),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Aurora.Signal.copy(alpha = 0.35f), Color.Transparent),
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
                subtitle = "~${durationLabel(doseSec)} · counts today",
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
                for (item in visibleBreathPatterns) {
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
                LaneMutedText("Pattern locks at start.", center = true)
            }

            if (pattern.coverPath.isNotBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                val breathingCover by rememberBundledCover(pattern.coverPath)
                breathingCover?.let { bitmap ->
                    Image(
                        bitmap = bitmap,
                        contentDescription = "${pattern.name} cover",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(150.dp)
                            .clip(RoundedCornerShape(AuroraRadius.Md)),
                    )
                }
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
                    complete -> "Done. Counts today."
                    breathingCompleted(elapsed, doseSec) ->
                        "Enough to count. Finish or stop."
                    else ->
                        "Follow the orb. Shoulders down, jaw soft."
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
                    "End now? Partial — won't count today.",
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
            containerColor = Aurora.EmberDeep,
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
                        .background(Color.Black)
                        .border(1.dp, Aurora.GlassBorder, heroShape),
                ) {
                    Image(
                        bitmap = heroBitmap,
                        contentDescription = "${program.name} cover",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Aurora.Obsidian.copy(alpha = 0.78f)),
                                ),
                            ),
                    )
                    Text(
                        text = "Offline demos · paced",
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
                            text = "No exercises yet.",
                            style = MaterialTheme.typography.titleMedium,
                            color = Aurora.TextPrimary,
                        )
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
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(thumbShape)
                                        .background(Color.Black)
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

            val activeAnimationPath = currentDose?.animationPath.orEmpty()
            var videoFailed by remember(activeAnimationPath) { mutableStateOf(false) }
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
                    if (!complete && activeAnimationPath.isNotBlank() && !videoFailed) {
                        ExerciseAnimationBox(
                            assetDir = activeAnimationPath,
                            contentDescription = "${currentDose?.name ?: programName} exercise demo",
                            paused = paused || showEndConfirm,
                            onError = { videoFailed = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f),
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
                            color = Aurora.Signal,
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
                            "Done. Counts today." +
                                if (exercisesSkipped > 0) {
                                    " ($exercisesSkipped skipped.)"
                                } else {
                                    ""
                                }
                        complete ->
                            "Partial. Won't count today."
                        segment?.kind == FitnessSegmentKind.CHANGE_SIDES ->
                            "Swap sides."
                        segment?.kind == FitnessSegmentKind.TRANSITION ->
                            "Rest. Next: ${currentDose?.name ?: ""}."
                        segment?.kind == FitnessSegmentKind.HOLD ->
                            "Hold. Breathe."
                        currentDose?.bilateral == true ->
                            "One side at a time."
                        else -> "Steady pace."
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
                        "End now? Counts as done."
                    } else {
                        "End now? Partial — won't count today."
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
            containerColor = Aurora.EmberDeep,
            titleContentColor = Aurora.TextPrimary,
            textContentColor = Aurora.TextMuted,
        )
    }
}
