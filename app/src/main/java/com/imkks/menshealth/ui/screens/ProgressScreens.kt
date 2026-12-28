package com.imkks.menshealth.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.ui.graphics.Brush
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.imkks.menshealth.content.ChallengeItem
import com.imkks.menshealth.content.KnowledgeItem
import com.imkks.menshealth.domain.CalculatorResultRecord
import com.imkks.menshealth.domain.ChallengeState
import com.imkks.menshealth.domain.GoalCheckin
import com.imkks.menshealth.domain.KnowledgeAttempt
import com.imkks.menshealth.domain.PelvicTestRecord
import com.imkks.menshealth.domain.PlanEngine
import com.imkks.menshealth.domain.Profile
import com.imkks.menshealth.domain.ProgressLogic
import com.imkks.menshealth.domain.SessionRecord
import com.imkks.menshealth.domain.StreakState
import com.imkks.menshealth.domain.StrengthScore
import com.imkks.menshealth.ui.components.AuroraCanvas
import com.imkks.menshealth.ui.components.GlassCard
import com.imkks.menshealth.ui.components.AuroraProgressBar
import com.imkks.menshealth.ui.components.GlassChip
import com.imkks.menshealth.ui.components.HeroCard
import com.imkks.menshealth.ui.components.IconBadge
import com.imkks.menshealth.ui.theme.AuroraRadius
import com.imkks.menshealth.ui.components.PrimaryCta
import com.imkks.menshealth.ui.components.ScreenHeader
import com.imkks.menshealth.ui.components.SectionTitle
import com.imkks.menshealth.ui.components.StreakPill
import com.imkks.menshealth.ui.components.WeekRing
import com.imkks.menshealth.ui.components.rememberBundledCover
import com.imkks.menshealth.ui.theme.Aurora
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

// ---------------------------------------------------------------------------
// Progress (Stitch batch 4: proof, not vanity — every chart is real data,
// missed days are neutral, no red X anywhere).
// ---------------------------------------------------------------------------

private fun progressToday(): Long = LocalDate.now().toEpochDay()

@Composable
private fun ProgressScaffold(content: @Composable () -> Unit) {
    AuroraCanvas(intensity = 0.55f) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp, top = 24.dp, bottom = 110.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { content() }
        }
    }
}

/** Vertical stack inside the scaffold's single item, 16dp rhythm. */
@Composable
private fun ProgressStack(content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { content() }
}

/**
 * Quiet entry row inside one grouped card — rows, not seven identical
 * cards. The group card is the surface; hairlines show the grouping.
 */
@Composable
private fun EntryRow(
    title: String,
    subtitle: String,
    expanded: Boolean? = null,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .then(
                if (expanded != null) {
                    Modifier.semantics {
                        stateDescription = if (expanded) "Expanded" else "Collapsed"
                    }
                } else {
                    Modifier
                },
            )
            .padding(vertical = 12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Aurora.TextPrimary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = Aurora.TextMuted,
            )
        }
        Icon(
            imageVector = when (expanded) {
                true -> Icons.Filled.KeyboardArrowUp
                false -> Icons.Filled.KeyboardArrowDown
                null -> Icons.AutoMirrored.Filled.KeyboardArrowRight
            },
            // State lives on the row node (stateDescription), not here.
            contentDescription = null,
            tint = Aurora.TextMuted,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun EntryDivider() {
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun MutedText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = Aurora.TextMuted,
    )
}

// -- Progress home -----------------------------------------------------------

@Composable
fun ProgressHomeScreen(
    profile: Profile,
    sessions: List<SessionRecord>,
    tests: List<PelvicTestRecord>,
    streak: StreakState,
    restDays: Set<Long>,
    strength: StrengthScore,
    onAvatar: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenBadges: () -> Unit,
    onOpenChallenges: () -> Unit,
    onOpenKnowledge: () -> Unit,
    onOpenWeeklyReview: () -> Unit,
    onOpenGoalCheckin: () -> Unit,
    /** For the day-8 challenge gate (already-joined is never locked out). */
    challengeStates: Map<String, ChallengeState> = emptyMap(),
    /** Self-assessment calculators entry; hidden when null. */
    onOpenCalculators: (() -> Unit)? = null,
    /** Real calculator history for the check-in delta card. */
    calculatorResults: List<CalculatorResultRecord> = emptyList(),
    /** Slug → display name from the calculator bundle. */
    calculatorTitles: Map<String, String> = emptyMap(),
) {
    val today = remember { progressToday() }
    var showHowCalculated by remember { mutableStateOf(false) }
    val week = remember(sessions, today) { ProgressLogic.lastSevenDays(sessions, today) }
    val weekMinutes = week.sumOf { it.seconds } / 60
    val sortedTests = remember(tests) { tests.sortedBy { it.epochDay } }
    val badges = remember(profile, sessions, tests, streak) {
        ProgressLogic.badges(profile, sessions, tests, streak)
    }
    val earnedCount = badges.count { it.earned }
    val challengeUnlock = remember(sessions, today, challengeStates) {
        ProgressLogic.challengeUnlock(sessions, today, challengeStates.values)
    }
    val levelName = PlanEngine.prescriptions
        .getOrNull(profile.level.coerceIn(1, PlanEngine.prescriptions.size) - 1)?.name ?: ""
    // Honest delta: same published formula over logged data up to four
    // weeks ago vs today (level held at today's, so this is purely the
    // training/hold/volume you logged in between).
    val strengthDelta28 = remember(profile, sessions, tests, today, strength) {
        val cutoff = today - 28
        val before = PlanEngine.strengthScore(
            profile,
            sessions.filter { it.epochDay <= cutoff },
            tests.filter { it.epochDay <= cutoff },
        ).score
        strength.score - before
    }
    val trainedDaysTotal = remember(sessions) {
        sessions.filter { it.completed }.map { it.epochDay }.toSet().size
    }
    val proofLine = when {
        trainedDaysTotal == 0 -> "First session starts your baseline."
        strengthDelta28 > 0 -> "+$strengthDelta28 · 4 weeks"
        else -> "$trainedDaysTotal trained ${if (trainedDaysTotal == 1) "day" else "days"} · logged only"
    }
    // Streak + totals said once, here in the hero — no pill row, no
    // totals card repeating them below.
    val heroLine = "${streak.currentStreak}-day streak · " +
        "longest ${streak.longestStreak} · " +
        "${streak.freezesAvailable} ${if (streak.freezesAvailable == 1) "freeze" else "freezes"} · " +
        "${ProgressLogic.totalCompletedSessions(sessions)} sessions · " +
        "${ProgressLogic.totalTrainedMinutes(sessions)} min"
    var moreChecks by remember { mutableStateOf(false) }

    ProgressScaffold {
        ProgressStack {
            ScreenHeader(
                title = "Your proof",
                subtitle = "Level ${profile.level} $levelName · ${profile.goal.label} goal",
                onAvatar = onAvatar,
            )

            // Streak hero (Stitch): 44sp numeral + week dots.
            Entrance(index = 0) {
                HeroCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${streak.currentStreak}",
                            style = MaterialTheme.typography.displayMedium,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "day streak",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Aurora.TextMuted,
                            modifier = Modifier.weight(1f),
                        )
                        IconBadge(
                            icon = Icons.Outlined.LocalFireDepartment,
                            size = 44.dp,
                            accent = true,
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    val monday = LocalDate.ofEpochDay(today)
                        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val letters = listOf("M", "T", "W", "T", "F", "S", "S")
                        for (offset in 0..6) {
                            val day = monday.plusDays(offset.toLong())
                            val epochDay = day.toEpochDay()
                            val trained = epochDay in streak.trainedDays
                            val isToday = epochDay == today
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clearAndSetSemantics {
                                    contentDescription =
                                        "${day.dayOfWeek.name.lowercase()} " +
                                            if (trained) "trained" else "not trained"
                                },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (trained) Aurora.Crimson
                                            else Aurora.GlassFill,
                                        )
                                        .border(
                                            width = if (isToday) 2.dp else 1.dp,
                                            color = if (isToday) {
                                                Aurora.Signal
                                            } else {
                                                Aurora.HairlineStrong
                                            },
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (trained) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = Aurora.OnAccent,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    } else if (isToday) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(Aurora.Signal),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = letters[offset],
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Aurora.TextMuted,
                                )
                            }
                        }
                    }
                }
            }

            // Proof story hero: the orb is the score, the sentence is
            // the story, both from logged data only.
            Entrance(index = 0) {
                GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        RitualOrb(
                            score = strength.score,
                            label = "${strength.score}",
                            sublabel = "of 100",
                            size = 216.dp,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = proofLine,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Aurora.TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = heroLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Aurora.TextMuted,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        TextButton(onClick = { showHowCalculated = true }) {
                            Text(text = "How calculated", color = Aurora.TextMuted)
                        }
                    }
                }
            }

            // Minutes, last 7 days (real series; planned rest labelled).
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Minutes this week",
                        style = MaterialTheme.typography.titleMedium,
                        color = Aurora.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "$weekMinutes min",
                        style = MaterialTheme.typography.titleMedium,
                        color = Aurora.TextPrimary,
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                MinutesBarChart(week = week, restDays = restDays)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "${ProgressLogic.totalTrainedMinutes(sessions)} min total",
                    "Level ${profile.level}",
                    "${ProgressLogic.totalCompletedSessions(sessions)} sessions",
                ).forEach { label ->
                    GlassCard(
                        modifier = Modifier.weight(1f),
                        contentPadding = 12.dp,
                        cornerRadius = AuroraRadius.Pill,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = Aurora.TextMuted,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Next real badge.
            val nextBadge = badges.filter { !it.earned }
                .maxByOrNull { it.fraction }
            if (nextBadge != null) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenBadges,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(icon = Icons.Outlined.EmojiEvents, size = 44.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = nextBadge.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = Aurora.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${nextBadge.progress} of ${nextBadge.target}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Aurora.TextMuted,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    AuroraProgressBar(
                        progress = nextBadge.fraction,
                        contentDescription =
                            "${nextBadge.title}: ${nextBadge.progress} of ${nextBadge.target}",
                    )
                }
            }

            // Pelvic test trend.
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Longest hold",
                    style = MaterialTheme.typography.titleMedium,
                    color = Aurora.TextPrimary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                if (sortedTests.isEmpty()) {
                    MutedText("No test yet. First test = baseline.")
                } else {
                    val first = sortedTests.first()
                    val last = sortedTests.last()
                    val holdDelta = last.longestHoldSec - first.longestHoldSec
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AnimatedCount(
                            value = last.longestHoldSec,
                            style = MaterialTheme.typography.displaySmall,
                            suffix = "s",
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = when {
                                    sortedTests.size == 1 -> "baseline"
                                    holdDelta > 0 -> "+${holdDelta}s vs first"
                                    holdDelta < 0 -> "${holdDelta}s vs first"
                                    else -> "steady vs first"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (holdDelta > 0) Aurora.Signal else Aurora.TextPrimary,
                            )
                            MutedText(
                                "${sortedTests.size} " +
                                    "${if (sortedTests.size == 1) "test" else "tests"} · " +
                                    "${first.longestHoldSec}s → ${last.longestHoldSec}s",
                            )
                        }
                    }
                    // Under four tests the delta above is the content;
                    // a two-point line would be decoration.
                    if (sortedTests.size >= 4) {
                        Spacer(modifier = Modifier.height(16.dp))
                        HoldTrendChart(tests = sortedTests)
                    }
                }
            }

            // Calculator check-ins: latest result per calculator, with the
            // real change since the previous run of the same check.
            if (calculatorResults.isNotEmpty()) {
                val bySlug = calculatorResults.groupBy { it.slug }
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Check-ins",
                        style = MaterialTheme.typography.titleLarge,
                        color = Aurora.TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    bySlug.entries
                        .sortedByDescending { (_, runs) -> runs.maxOf { it.epochDay } }
                        .take(4)
                        .forEachIndexed { index, (slug, runs) ->
                            val sorted = runs.sortedBy { it.epochDay }
                            val latest = sorted.last()
                            val previous = sorted.dropLast(1).lastOrNull()
                            if (index > 0) Spacer(modifier = Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = calculatorTitles[slug]
                                            ?: slug.replace('-', ' ')
                                                .replaceFirstChar { it.uppercase() },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Aurora.TextPrimary,
                                    )
                                    MutedText(
                                        buildString {
                                            if (latest.score != null &&
                                                latest.maxScore != null
                                            ) {
                                                append(
                                                    "${latest.score}/${latest.maxScore} · ",
                                                )
                                            }
                                            append(latest.tierName)
                                            append(" · ${sorted.size} ")
                                            append(if (sorted.size == 1) "run" else "runs")
                                        },
                                    )
                                }
                                if (previous?.score != null && latest.score != null) {
                                    val delta = latest.score - previous.score
                                    Text(
                                        text = when {
                                            delta > 0 -> "+$delta"
                                            delta < 0 -> "$delta"
                                            else -> "0"
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        // Direction is not good/bad for every
                                        // check, so the delta stays neutral.
                                        color = Aurora.TextPrimary,
                                    )
                                }
                            }
                        }
                    Spacer(modifier = Modifier.height(12.dp))
                    MutedText(
                        "Self-check, not diagnosis. Persistent symptoms → doctor.",
                    )
                }
            }

            // Entry rows: 3 visible, the rest under More checks.
            // Subtitles are real counts, not explanations.
            val activeChallenges = challengeStates.values.count {
                it.joinedEpochDay != null
            }
            val moreCount = 3 + if (onOpenCalculators != null) 1 else 0
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                EntryRow(
                    title = "Streak calendar",
                    subtitle = "$trainedDaysTotal trained " +
                        if (trainedDaysTotal == 1) "day" else "days",
                    onClick = onOpenCalendar,
                )
                EntryDivider()
                EntryRow(
                    title = "Challenges",
                    subtitle = when {
                        !challengeUnlock.unlocked ->
                            "Opens day ${challengeUnlock.unlockDay} · " +
                                "you: day ${challengeUnlock.journeyDay}"
                        activeChallenges > 0 -> "$activeChallenges active"
                        else -> "1 check-in/day"
                    },
                    onClick = onOpenChallenges,
                )
                EntryDivider()
                EntryRow(
                    title = "Weekly review",
                    subtitle = "$weekMinutes min · last 7 days",
                    onClick = onOpenWeeklyReview,
                )
                EntryDivider()
                EntryRow(
                    title = "More checks",
                    subtitle = "$moreCount more",
                    expanded = moreChecks,
                    onClick = { moreChecks = !moreChecks },
                )
                if (moreChecks) {
                    EntryDivider()
                    EntryRow(
                        title = "Badges",
                        subtitle = "$earnedCount/${badges.size} earned",
                        onClick = onOpenBadges,
                    )
                    EntryDivider()
                    EntryRow(
                        title = "Knowledge check",
                        subtitle = "8 questions · pass " +
                            "${ProgressLogic.knowledgePassMark(8)}",
                        onClick = onOpenKnowledge,
                    )
                    if (onOpenCalculators != null) {
                        EntryDivider()
                        EntryRow(
                            title = "Calculators",
                            subtitle = if (calculatorResults.isEmpty()) {
                                "On-device · ~2 min"
                            } else {
                                "${calculatorResults.size} " +
                                    if (calculatorResults.size == 1) "run" else "runs"
                            },
                            onClick = onOpenCalculators,
                        )
                    }
                    EntryDivider()
                    EntryRow(
                        title = "Goal check-in",
                        subtitle = "3 scales · every 2 weeks",
                        onClick = onOpenGoalCheckin,
                    )
                }
            }
        }
    }

    if (showHowCalculated) {
        AlertDialog(
            onDismissRequest = { showHowCalculated = false },
            title = { Text("How calculated") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(
                        "Level" to 25,
                        "Days" to 30,
                        "Hold" to 25,
                        "Sessions" to 20,
                    ).forEach { (label, points) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = label,
                                modifier = Modifier.width(72.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Aurora.GlassFill),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(points / 30f)
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Aurora.Crimson),
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(text = "$points")
                        }
                    }
                    Text("Logged work only.")
                }
            },
            confirmButton = {
                TextButton(onClick = { showHowCalculated = false }) {
                    Text("Got it", color = Aurora.TextPrimary)
                }
            },
            containerColor = Aurora.EmberDeep,
            titleContentColor = Aurora.TextPrimary,
            textContentColor = Aurora.TextMuted,
        )
    }
}

@Composable
private fun MinutesBarChart(week: List<ProgressLogic.DayMinutes>, restDays: Set<Long>) {
    val maxSeconds = maxOf(week.maxOfOrNull { it.seconds } ?: 0, 60)
    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .semantics {
                    contentDescription = "Minutes trained each of the last 7 days: " +
                        week.joinToString { "${it.seconds / 60}" }
                },
        ) {
            val slot = size.width / week.size
            val barWidth = slot * 0.52f
            // Muted baseline the bars sit on.
            drawLine(
                color = Aurora.Hairline,
                start = Offset(0f, size.height - 0.5.dp.toPx()),
                end = Offset(size.width, size.height - 0.5.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
            )
            week.forEachIndexed { i, day ->
                val x = slot * i + (slot - barWidth) / 2f
                if (day.seconds > 0) {
                    val barHeight = ((day.seconds.toFloat() / maxSeconds) * size.height)
                        .coerceAtLeast(barWidth)
                    // Flat bars, radius 4dp; today is the one signal bar.
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            listOf(Aurora.Ember, Aurora.Crimson),
                        ),
                        topLeft = Offset(x, size.height - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                    )
                } else {
                    // Empty day: quiet tick, never a failure mark. A
                    // planned rest day ticks crimson; the weekday label
                    // below stays the weekday either way.
                    drawRoundRect(
                        color = if (day.epochDay in restDays) {
                            Aurora.Signal.copy(alpha = 0.5f)
                        } else {
                            Aurora.GlassBorder
                        },
                        topLeft = Offset(x, size.height - 4.dp.toPx()),
                        size = Size(barWidth, 4.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            week.forEach { day ->
                val date = LocalDate.ofEpochDay(day.epochDay)
                val label = date.dayOfWeek
                    .getDisplayName(JavaTextStyle.NARROW, Locale.getDefault())
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = Aurora.TextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun HoldTrendChart(tests: List<PelvicTestRecord>) {
    val maxHold = maxOf(tests.maxOf { it.longestHoldSec }, 1)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(96.dp)
            .semantics {
                contentDescription = "Longest hold per test: " +
                    tests.joinToString { "${it.longestHoldSec} seconds" }
            },
    ) {
        val padX = 8.dp.toPx()
        val padY = 10.dp.toPx()
        fun point(i: Int, hold: Int): Offset {
            val x = if (tests.size == 1) size.width / 2f
            else padX + (size.width - 2 * padX) * i / (tests.size - 1)
            val y = size.height - padY -
                (size.height - 2 * padY) * (hold.toFloat() / maxHold)
            return Offset(x, y)
        }
        if (tests.size > 1) {
            val path = Path()
            tests.forEachIndexed { i, t ->
                val p = point(i, t.longestHoldSec)
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            drawPath(path, color = Aurora.Signal, style = Stroke(width = 3.dp.toPx()))
        }
        tests.forEachIndexed { i, t ->
            drawCircle(
                color = if (i == tests.lastIndex) Aurora.Rose else Aurora.Signal,
                radius = 5.dp.toPx(),
                center = point(i, t.longestHoldSec),
            )
        }
    }
}

// -- Streak calendar ---------------------------------------------------------

@Composable
fun StreakCalendarScreen(
    sessions: List<SessionRecord>,
    restDays: Set<Long>,
    streak: StreakState,
    todayEpochDay: Long,
    onBack: () -> Unit,
) {
    val today = remember(todayEpochDay) { LocalDate.ofEpochDay(todayEpochDay) }
    val month = remember(today) { YearMonth.from(today) }
    val firstDay = month.atDay(1)
    val leadingBlanks = firstDay.dayOfWeek.value - 1 // Monday-first grid
    val daysInMonth = month.lengthOfMonth()
    val states = remember(sessions, restDays, streak, todayEpochDay) {
        ProgressLogic.dayStates(
            fromEpochDay = firstDay.toEpochDay(),
            toEpochDay = month.atEndOfMonth().toEpochDay(),
            todayEpochDay = todayEpochDay,
            sessions = sessions,
            restDays = restDays,
            freezeDays = streak.freezesUsedDays,
        )
    }
    val monthLabel = remember(month) {
        month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
    }

    ProgressScaffold {
        ProgressStack {
            ScreenHeader(
                title = "Streak calendar",
                subtitle = monthLabel,
                onBack = onBack,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StreakPill(streak = streak.currentStreak, freezes = streak.freezesAvailable)
                GlassChip(text = "Longest ${streak.longestStreak} days")
            }
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = Aurora.TextMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                val cells: List<LocalDate?> =
                    List(leadingBlanks) { null } +
                        (1..daysInMonth).map { month.atDay(it) }
                cells.chunked(7).forEach { rowCells ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    ) {
                        rowCells.forEach { date ->
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (date != null) {
                                    CalendarCell(
                                        dayOfMonth = date.dayOfMonth,
                                        state = states[date.toEpochDay()]
                                            ?: ProgressLogic.DayState.MISSED,
                                        isToday = date.toEpochDay() == todayEpochDay,
                                    )
                                }
                            }
                        }
                        // Pad a short final row so cells stay aligned.
                        repeat(7 - rowCells.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle("Legend")
                Spacer(modifier = Modifier.height(12.dp))
                LegendRow(ProgressLogic.DayState.TRAINED, "Trained")
                LegendRow(ProgressLogic.DayState.REST, "Planned rest")
                LegendRow(ProgressLogic.DayState.FREEZE, "Freeze used")
                LegendRow(ProgressLogic.DayState.MISSED, "Missed")
                LegendRow(ProgressLogic.DayState.TODAY, "Today")
            }
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle("Freezes")
                Spacer(modifier = Modifier.height(8.dp))
                MutedText(
                    "${streak.freezesAvailable} available · " +
                        "${streak.bankedFreezes} banked · " +
                        if (streak.weeklyFreezeAvailable) {
                            "free freeze ready"
                        } else {
                            "free freeze used · new one Monday"
                        },
                )
            }
        }
    }
}

@Composable
private fun CalendarCell(
    dayOfMonth: Int,
    state: ProgressLogic.DayState,
    isToday: Boolean,
) {
    val fill = when (state) {
        ProgressLogic.DayState.TRAINED -> Aurora.Crimson
        ProgressLogic.DayState.REST -> Color.Transparent
        ProgressLogic.DayState.FREEZE -> Color.Transparent
        ProgressLogic.DayState.MISSED -> Color.Transparent
        ProgressLogic.DayState.FUTURE -> Color.Transparent
        ProgressLogic.DayState.TODAY -> Color.Transparent
    }
    val textColor = when (state) {
        ProgressLogic.DayState.TRAINED -> Aurora.OnAccent
        ProgressLogic.DayState.FUTURE -> Aurora.TextMuted.copy(alpha = 0.45f)
        ProgressLogic.DayState.MISSED -> Aurora.TextMuted
        else -> Aurora.TextPrimary
    }
    var modifier = Modifier
        .size(40.dp)
        .clip(CircleShape)
        .background(fill)
    if (isToday) {
        modifier = modifier.border(2.dp, Aurora.Signal, CircleShape)
    } else if (state == ProgressLogic.DayState.FREEZE) {
        modifier = modifier.border(1.dp, Aurora.Signal, CircleShape)
    } else if (state == ProgressLogic.DayState.MISSED ||
        state == ProgressLogic.DayState.FUTURE ||
        state == ProgressLogic.DayState.REST
    ) {
        modifier = modifier.border(1.dp, Aurora.GlassBorder, CircleShape)
    }
    Box(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = "Day $dayOfMonth, ${state.name.lowercase()}" +
                if (isToday) ", today" else ""
        },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "$dayOfMonth",
            style = MaterialTheme.typography.labelLarge,
            color = textColor,
        )
    }
}

@Composable
private fun LegendRow(state: ProgressLogic.DayState, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        // 16dp dot in the cell's own treatment — not a numbered cell.
        var dot = Modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(
                when (state) {
                    ProgressLogic.DayState.TRAINED -> Aurora.Crimson
                    else -> Color.Transparent
                },
            )
        dot = when (state) {
            ProgressLogic.DayState.TODAY ->
                dot.border(2.dp, Aurora.Signal, CircleShape)
            ProgressLogic.DayState.FREEZE ->
                dot.border(1.dp, Aurora.Signal, CircleShape)
            ProgressLogic.DayState.TRAINED -> dot
            else -> dot.border(1.dp, Aurora.GlassBorder, CircleShape)
        }
        Box(modifier = dot)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Aurora.TextPrimary,
        )
    }
}

// -- Badges ------------------------------------------------------------------

@Composable
fun BadgesScreen(
    profile: Profile,
    sessions: List<SessionRecord>,
    tests: List<PelvicTestRecord>,
    streak: StreakState,
    onBack: () -> Unit,
) {
    val badges = remember(profile, sessions, tests, streak) {
        ProgressLogic.badges(profile, sessions, tests, streak)
    }
    val earned = badges.filter { it.earned }
    val ahead = badges.filter { !it.earned }

    ProgressScaffold {
        ProgressStack {
            ScreenHeader(
                title = "Badges",
                subtitle = "${earned.size}/${badges.size} earned",
                onBack = onBack,
            )
            if (earned.isNotEmpty()) {
                SectionTitle("Earned")
                earned.forEach { badge -> BadgeCard(badge) }
            }
            if (ahead.isNotEmpty()) {
                SectionTitle("Ahead")
                ahead.forEach { badge -> BadgeCard(badge) }
            }
            if (earned.isEmpty()) {
                MutedText("First badge: first session.")
            }
        }
    }
}

@Composable
private fun BadgeCard(badge: ProgressLogic.BadgeProgress) {
    GlassCard(modifier = Modifier.fillMaxWidth(), accent = badge.earned) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (badge.earned) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Aurora.Crimson),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = Aurora.OnAccent,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                } else {
                    // Unearned: the signature ring miniaturised, arc =
                    // real progress toward this badge.
                    Canvas(modifier = Modifier.size(48.dp)) {
                        val stroke = 4.dp.toPx()
                        val inset = stroke / 2f
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        drawArc(
                            color = Aurora.Hairline,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = stroke),
                        )
                        if (badge.fraction > 0f) {
                            drawArc(
                                color = Aurora.Signal,
                                startAngle = -90f,
                                sweepAngle = 360f * badge.fraction.coerceIn(0f, 1f),
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = stroke),
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = badge.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Aurora.TextPrimary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                MutedText(badge.description)
                if (!badge.earned) {
                    Spacer(modifier = Modifier.height(12.dp))
                    ProgressBar(fraction = badge.fraction)
                    Spacer(modifier = Modifier.height(8.dp))
                    MutedText("${badge.progress} of ${badge.target}")
                }
            }
        }
    }
}

@Composable
private fun ProgressBar(fraction: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Aurora.GlassFill),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(
                    Brush.horizontalGradient(listOf(Aurora.Crimson, Aurora.Ember)),
                ),
        )
    }
}

// -- Challenges --------------------------------------------------------------

@Composable
fun ChallengeListScreen(
    challenges: List<ChallengeItem>,
    states: Map<String, ChallengeState>,
    todayEpochDay: Long,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    // D8 gate (ProgressLogic.challengeUnlock), passed by AppNav.
    // Null (previews/tests) is treated as unlocked.
    unlock: ProgressLogic.ChallengeUnlock? = null,
) {
    ProgressScaffold {
        ProgressStack {
            ScreenHeader(
                title = "Challenges",
                subtitle = "1 check-in/day",
                onBack = onBack,
            )
            if (unlock != null && !unlock.unlocked) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Challenges open on day ${unlock.unlockDay}",
                        style = MaterialTheme.typography.titleMedium,
                        color = Aurora.TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    MutedText("You: day ${unlock.journeyDay}")
                }
            }
            if (challenges.isEmpty()) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    MutedText("No challenges yet.")
                }
            }
            challenges.forEach { challenge ->
                val progress = ProgressLogic.challengeProgress(
                    challenge.days, states[challenge.id], todayEpochDay,
                )
                val cover by rememberBundledCover(challenge.coverPath)
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpen(challenge.id) },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val coverBitmap = cover
                        if (coverBitmap != null) {
                            val coverShape = RoundedCornerShape(12.dp)
                            Image(
                                bitmap = coverBitmap,
                                contentDescription = "${challenge.title} cover",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(coverShape)
                                    .border(1.dp, Aurora.GlassBorder, coverShape),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = challenge.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = Aurora.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            MutedText(
                                when {
                                    progress.completed ->
                                        "Completed" +
                                            if (progress.timesCompleted > 1) {
                                                " (${progress.timesCompleted} times)"
                                            } else {
                                                ""
                                            }
                                    progress.joined && progress.ended ->
                                        "Ended · ${progress.checkinsDone}/" +
                                            "${progress.totalDays} check-ins"
                                    progress.joined ->
                                        "Day ${progress.dayNumber}/${progress.totalDays} · " +
                                            "${progress.checkinsDone}/" +
                                            "${progress.requiredCheckins} check-ins"
                                    progress.archivedRuns > 0 ->
                                        "${challenge.days} days · done before"
                                    unlock != null && !unlock.unlocked ->
                                        "${challenge.days} days · opens day ${unlock.unlockDay}"
                                    else -> "${challenge.days} days"
                                },
                            )
                        }
                        Icon(
                            imageVector =
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Aurora.TextMuted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (progress.joined) {
                        Spacer(modifier = Modifier.height(12.dp))
                        ProgressBar(fraction = progress.fraction)
                    }
                }
            }
        }
    }
}

@Composable
fun ChallengeDetailScreen(
    challenge: ChallengeItem,
    state: ChallengeState?,
    todayEpochDay: Long,
    onJoin: () -> Unit,
    // Toggles today's check-in (check in / undo) via
    // AppRepository.toggleChallengeCheckin.
    onCheckin: () -> Unit,
    // Archives the run to history (challenge_runs), never deletes.
    onLeave: () -> Unit,
    onBack: () -> Unit,
    // D8 gate, passed by AppNav; null treated as unlocked.
    unlock: ProgressLogic.ChallengeUnlock? = null,
    // Advice/benefits from the seed payload; null/empty hides them.
    advice: ProgressLogic.ChallengeAdvice? = null,
) {
    val progress = ProgressLogic.challengeProgress(challenge.days, state, todayEpochDay)
    val checkinDays = state?.checkinDays ?: emptySet()
    val joinedDay = state?.joinedEpochDay
    val locked = unlock != null && !unlock.unlocked && !progress.joined
    var showLeaveConfirm by remember { mutableStateOf(false) }
    val heroCover by rememberBundledCover(challenge.coverPath)

    ProgressScaffold {
        ProgressStack {
            ScreenHeader(title = challenge.title, onBack = onBack)
            val heroBitmap = heroCover
            if (heroBitmap != null) {
                val shape = RoundedCornerShape(18.dp)
                Image(
                    bitmap = heroBitmap,
                    contentDescription = "${challenge.title} cover",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .clip(shape)
                        .border(1.dp, Aurora.GlassBorder, shape),
                )
            }
            GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeekRing(done = progress.checkinsDone, total = progress.totalDays)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                progress.completed -> "Challenge complete"
                                progress.joined ->
                                    "Day ${progress.dayNumber} of ${progress.totalDays}"
                                else -> "${challenge.days} days · 1 check-in/day"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        MutedText(challenge.description)
                    }
                }
                if (progress.joined && joinedDay != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    // Day dots: filled = checked in, ring = today, quiet = ahead/missed.
                    (0 until progress.totalDays).chunked(10).forEach { rowDays ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 4.dp),
                        ) {
                            rowDays.forEach { offset ->
                                val day = joinedDay + offset
                                val checked = day in checkinDays
                                var dot = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (checked) Aurora.Crimson else Color.Transparent,
                                    )
                                dot = if (day == todayEpochDay && !checked) {
                                    dot.border(2.dp, Aurora.Signal, CircleShape)
                                } else if (!checked) {
                                    dot.border(1.dp, Aurora.GlassBorder, CircleShape)
                                } else {
                                    dot
                                }
                                Box(
                                    modifier = dot.semantics {
                                        contentDescription = "Day ${offset + 1}" +
                                            if (checked) ", checked in" else ""
                                    },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (checked) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = Aurora.OnAccent,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (advice != null && !advice.isEmpty) {
                if (advice.benefits.isNotEmpty()) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        SectionTitle("Why it helps")
                        Spacer(modifier = Modifier.height(8.dp))
                        advice.benefits.forEach { benefit -> BulletRow(benefit) }
                    }
                }
                if (advice.advice.isNotEmpty()) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        SectionTitle("How to do it")
                        Spacer(modifier = Modifier.height(8.dp))
                        advice.advice.forEach { tip -> BulletRow(tip) }
                    }
                }
            }

            if (progress.archivedRuns > 0) {
                MutedText(
                    "History: ${progress.archivedRuns} " +
                        "${if (progress.archivedRuns == 1) "run" else "runs"}" +
                        if (progress.timesCompleted > 0) {
                            " · completed ${progress.timesCompleted}×"
                        } else {
                            ""
                        },
                )
            }

            when {
                progress.completed -> {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${progress.checkinsDone}/${progress.totalDays} " +
                                "check-ins · bar ${progress.requiredCheckins}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Aurora.TextPrimary,
                        )
                    }
                    PrimaryCta(
                        text = "Join again",
                        onClick = onJoin,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MutedText("Fresh ${progress.totalDays} days, starts today.")
                    if (progress.canUncheckToday) {
                        TextButton(onClick = onCheckin) {
                            Text(
                                text = "Undo today's check-in",
                                color = Aurora.TextMuted,
                            )
                        }
                    }
                }
                locked -> {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Opens on day ${unlock!!.unlockDay}",
                            style = MaterialTheme.typography.titleMedium,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        MutedText("You: day ${unlock.journeyDay}")
                    }
                    PrimaryCta(
                        text = "Join challenge",
                        onClick = {},
                        modifier = Modifier.fillMaxWidth(),
                        enabled = false,
                    )
                }
                !progress.joined -> {
                    PrimaryCta(
                        text = "Join challenge",
                        onClick = onJoin,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MutedText(
                        "${progress.requiredCheckins}/${progress.totalDays} " +
                            "check-ins. Miss a day? Nothing lost.",
                    )
                }
                progress.checkedInToday -> {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = Aurora.Signal,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = if (progress.completionThresholdMet) {
                                    "Checked in · ${progress.checkinsDone}/" +
                                        "${progress.requiredCheckins} needed"
                                } else {
                                    "Checked in today"
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = Aurora.TextPrimary,
                            )
                        }
                    }
                    if (progress.canUncheckToday) {
                        TextButton(onClick = onCheckin) {
                            Text(
                                text = "Undo today's check-in",
                                color = Aurora.TextMuted,
                            )
                        }
                    }
                }
                progress.ended -> {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        MutedText(
                            "Ended · ${progress.checkinsDone}/${progress.totalDays} " +
                                "check-ins · bar ${progress.requiredCheckins}",
                        )
                    }
                    PrimaryCta(
                        text = "Join again",
                        onClick = onJoin,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> {
                    PrimaryCta(
                        text = "Check in for today",
                        onClick = onCheckin,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (progress.joined && !progress.completed && !progress.ended) {
                TextButton(onClick = { showLeaveConfirm = true }) {
                    Text(text = "Leave challenge", color = Aurora.TextMuted)
                }
            }
        }
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text("Leave this challenge?") },
            text = {
                Text(
                    "${progress.checkinsDone} check-ins stay in history.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveConfirm = false
                        onLeave()
                    },
                ) { Text("Leave", color = Aurora.TextPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirm = false }) {
                    Text("Stay", color = Aurora.TextMuted)
                }
            },
            containerColor = Aurora.EmberDeep,
            titleContentColor = Aurora.TextPrimary,
            textContentColor = Aurora.TextMuted,
        )
    }
}

@Composable
private fun BulletRow(text: String) {
    Row(
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(top = 8.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(Aurora.Crimson),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = Aurora.TextMuted,
            modifier = Modifier.weight(1f),
        )
    }
}

// -- Knowledge check ---------------------------------------------------------

@Composable
fun KnowledgeCheckScreen(
    questions: List<KnowledgeItem>,
    attempts: List<KnowledgeAttempt>,
    onFinish: (score: Int, total: Int) -> Unit,
    onBack: () -> Unit,
) {
    var index by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<Int?>(null) }
    var revealed by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    val answers = remember { mutableStateListOf<Int?>() }
    val best = remember(attempts) { ProgressLogic.bestKnowledgeAttempt(attempts) }

    fun reset() {
        index = 0
        selected = null
        revealed = false
        finished = false
        answers.clear()
    }

    ProgressScaffold {
        ProgressStack {
            ScreenHeader(
                title = "Knowledge check",
                subtitle = ProgressLogic.currentKnowledgeGroup.label + " · " +
                    (best?.let { "Best ${it.score}/${it.total}" }
                        ?: "Pass mark ${ProgressLogic.knowledgePassMark(questions.size)}" +
                        " of ${questions.size}"),
                onBack = onBack,
            )
            when {
                questions.isEmpty() -> GlassCard(modifier = Modifier.fillMaxWidth()) {
                    MutedText("No questions yet.")
                }
                finished -> {
                    val score = ProgressLogic.knowledgeScore(questions, answers)
                    val result = ProgressLogic.knowledgeResult(score, questions.size)
                    GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
                        Text(
                            text = "$score of ${questions.size}",
                            style = MaterialTheme.typography.displaySmall,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = result.headline,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (result.passed) Aurora.Signal else Aurora.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        MutedText(result.nextStep)
                    }
                    if (result.passed) {
                        PrimaryCta(
                            text = "Done",
                            onClick = onBack,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TextButton(onClick = { reset() }) {
                            Text(text = "Retake", color = Aurora.TextMuted)
                        }
                    } else {
                        PrimaryCta(
                            text = "Try again",
                            onClick = { reset() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TextButton(onClick = onBack) {
                            Text(text = "Done", color = Aurora.TextMuted)
                        }
                    }
                }
                else -> {
                    val question = questions[index]
                    MutedText("Question ${index + 1} of ${questions.size}")
                    ProgressBar(fraction = index.toFloat() / questions.size)
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = question.question,
                            style = MaterialTheme.typography.titleLarge,
                            color = Aurora.TextPrimary,
                        )
                    }
                    question.options.forEachIndexed { optionIndex, option ->
                        val isSelected = selected == optionIndex
                        val isCorrect = optionIndex == question.correctIndex
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            accent = isSelected,
                            onClick = if (revealed) null else ({ selected = optionIndex }),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = option,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Aurora.TextPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                if (revealed && isCorrect) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Correct answer",
                                        tint = Aurora.Signal,
                                        modifier = Modifier.size(20.dp),
                                    )
                                } else if (revealed && isSelected) {
                                    Text(
                                        text = "Your pick",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Aurora.TextMuted,
                                    )
                                }
                            }
                        }
                    }
                    if (revealed) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = if (selected == question.correctIndex) {
                                    "Correct."
                                } else {
                                    "Not quite."
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected == question.correctIndex) {
                                    Aurora.Signal
                                } else {
                                    Aurora.TextPrimary
                                },
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            MutedText(question.feedback)
                        }
                        PrimaryCta(
                            text = if (index == questions.lastIndex) "See result" else "Next",
                            onClick = {
                                if (index == questions.lastIndex) {
                                    finished = true
                                    onFinish(
                                        ProgressLogic.knowledgeScore(questions, answers),
                                        questions.size,
                                    )
                                } else {
                                    index++
                                    selected = null
                                    revealed = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        PrimaryCta(
                            text = "Check answer",
                            onClick = {
                                if (selected != null) {
                                    // Record once per question, in order.
                                    while (answers.size <= index) answers.add(null)
                                    answers[index] = selected
                                    revealed = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (selected == null) {
                            MutedText("Pick one.")
                        }
                    }
                }
            }
        }
    }
}

// -- Weekly review -----------------------------------------------------------

@Composable
fun WeeklyReviewScreen(
    profile: Profile,
    sessions: List<SessionRecord>,
    tests: List<PelvicTestRecord>,
    streak: StreakState,
    todayEpochDay: Long,
    onKeepAnchor: () -> Unit,
    onChangeAnchor: () -> Unit,
    onBack: () -> Unit,
) {
    // Rest days are not in this signature; streak carries them.
    val review = remember(sessions, tests, streak, todayEpochDay) {
        ProgressLogic.weeklyReview(sessions, tests, streak, streak.restDays, todayEpochDay)
    }
    var anchorKept by remember { mutableStateOf(false) }

    ProgressScaffold {
        ProgressStack {
            ScreenHeader(
                title = "Weekly review",
                subtitle = "Week of " + LocalDate.ofEpochDay(review.weekStartEpochDay)
                    .format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())),
                onBack = onBack,
            )
            GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeekRing(done = review.trainedDays, total = 7)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${review.trainedDays} of 7 days trained",
                            style = MaterialTheme.typography.titleLarge,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        MutedText(
                            "${review.minutes} min · ${review.sessionsDone} sessions" +
                                if (review.plannedRestDays > 0) {
                                    " · ${review.plannedRestDays} rest"
                                } else {
                                    ""
                                },
                        )
                        if (review.previousWeekMinutes > 0) {
                            MutedText("${review.minutes} min vs ${review.previousWeekMinutes} last week")
                        }
                    }
                }
            }
            if (review.bestHoldSec > 0) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Longest hold: ${review.bestHoldSec}s",
                        style = MaterialTheme.typography.titleMedium,
                        color = Aurora.TextPrimary,
                    )
                    if (review.previousBestHoldSec > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        MutedText("vs ${review.previousBestHoldSec}s last week")
                    }
                }
            }
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle("Insight")
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = review.insight,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Aurora.TextPrimary,
                )
            }
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle("Your anchor")
                Spacer(modifier = Modifier.height(8.dp))
                MutedText("Anchor: ${profile.anchor.label.lowercase()}")
                Spacer(modifier = Modifier.height(16.dp))
                if (anchorKept) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = Aurora.Signal,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Anchor kept.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Aurora.TextPrimary,
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PrimaryCta(
                            text = "Keep anchor",
                            onClick = {
                                anchorKept = true
                                onKeepAnchor()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        GlassChip(text = "Change anchor", onClick = onChangeAnchor)
                    }
                }
            }
        }
    }
}

// -- Comeback ----------------------------------------------------------------

@Composable
fun ComebackScreen(
    daysAway: Int,
    streak: StreakState,
    profile: Profile,
    onLightSession: () -> Unit,
    onRestToday: () -> Unit,
    onDismiss: () -> Unit,
) {
    ProgressScaffold {
        ProgressStack {
            ScreenHeader(
                title = "Back today",
                subtitle = "$daysAway days away",
            )
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle("Still yours")
                Spacer(modifier = Modifier.height(12.dp))
                ComebackCheckRow("Level ${profile.level}")
                ComebackCheckRow("Longest streak: ${streak.longestStreak} days")
                ComebackCheckRow(
                    "${streak.freezesAvailable} " +
                        if (streak.freezesAvailable == 1) "freeze" else "freezes",
                )
            }
            MutedText("Light today. Counts in full.")
            PrimaryCta(
                text = "Light session (60s)",
                onClick = onLightSession,
                modifier = Modifier.fillMaxWidth(),
            )
            GlassCard(modifier = Modifier.fillMaxWidth(), onClick = onRestToday) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.DateRange,
                        contentDescription = null,
                        tint = Aurora.TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Rest today instead",
                            style = MaterialTheme.typography.titleMedium,
                            color = Aurora.TextPrimary,
                        )
                    }
                }
            }
            TextButton(onClick = onDismiss) {
                Text(text = "Not now", color = Aurora.TextMuted)
            }
        }
    }
}

@Composable
private fun ComebackCheckRow(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = null,
            tint = Aurora.Signal,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = Aurora.TextPrimary,
        )
    }
}

// -- Goal check-in -----------------------------------------------------------

@Composable
fun GoalCheckinScreen(
    checkins: List<GoalCheckin>,
    onSave: (control: Int, confidence: Int, urinary: Int) -> Unit,
    onBack: () -> Unit,
) {
    var control by remember { mutableIntStateOf(0) }
    var confidence by remember { mutableIntStateOf(0) }
    var urinary by remember { mutableIntStateOf(0) }
    var saved by remember { mutableStateOf(false) }
    val sorted = remember(checkins) { checkins.sortedBy { it.epochDay } }
    val last = sorted.lastOrNull()

    ProgressScaffold {
        ProgressStack {
            ScreenHeader(
                title = "Goal check-in",
                subtitle = "Every 2 weeks",
                onBack = onBack,
            )
            if (saved) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = Aurora.Signal,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Saved.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Aurora.TextPrimary,
                        )
                    }
                }
                PrimaryCta(
                    text = "Done",
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                MutedText("Last 2 weeks, 1–5. Your trend only.")
                ScaleCard(
                    title = "Control",
                    hint = "Day to day",
                    value = control,
                    previous = last?.control,
                    onChange = { control = it },
                )
                ScaleCard(
                    title = "Confidence",
                    hint = "Day to day",
                    value = confidence,
                    previous = last?.confidence,
                    onChange = { confidence = it },
                )
                ScaleCard(
                    title = "Urinary health",
                    hint = "Leaks · urgency",
                    value = urinary,
                    previous = last?.urinary,
                    onChange = { urinary = it },
                )
                PrimaryCta(
                    text = "Save check-in",
                    onClick = {
                        if (control > 0 && confidence > 0 && urinary > 0) {
                            onSave(control, confidence, urinary)
                            saved = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (control == 0 || confidence == 0 || urinary == 0) {
                    MutedText("Rate all three to save.")
                }
            }
            if (sorted.isNotEmpty()) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    SectionTitle("Trend")
                    Spacer(modifier = Modifier.height(8.dp))
                    sorted.takeLast(6).forEach { checkin ->
                        val date = LocalDate.ofEpochDay(checkin.epochDay)
                            .format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                        ) {
                            Text(
                                text = date,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Aurora.TextMuted,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "Control ${checkin.control} · " +
                                    "Confidence ${checkin.confidence} · " +
                                    "Urinary ${checkin.urinary}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Aurora.TextPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScaleCard(
    title: String,
    hint: String,
    value: Int,
    previous: Int?,
    onChange: (Int) -> Unit,
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Aurora.TextPrimary,
                )
                MutedText(hint)
            }
            if (previous != null) {
                GlassChip(text = "Last: $previous")
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            (1..5).forEach { n ->
                val selected = value == n
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) Aurora.Crimson else Aurora.GlassFill)
                        .border(
                            1.dp,
                            if (selected) Aurora.Signal else Aurora.GlassBorder,
                            RoundedCornerShape(12.dp),
                        )
                        .semantics {
                            role = Role.RadioButton
                            this.selected = selected
                            contentDescription = "$title $n of 5"
                        }
                        .clickable { onChange(n) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "$n",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) Aurora.OnAccent else Aurora.TextPrimary,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            MutedText("1 · struggling")
            Spacer(modifier = Modifier.weight(1f))
            MutedText("5 · steady")
        }
    }
}
