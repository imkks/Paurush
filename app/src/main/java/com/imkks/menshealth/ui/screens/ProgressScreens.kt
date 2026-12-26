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
import com.imkks.menshealth.ui.components.GlassChip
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
private fun EntryRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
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
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Aurora.TextMuted,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun EntryDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Aurora.Hairline),
    )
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
    val proofSentence = when {
        trainedDaysTotal == 0 ->
            "Your baseline starts with your first session — every point " +
                "after that is logged proof, never an estimate."
        strengthDelta28 > 0 ->
            "+$strengthDelta28 in the last four weeks of logged training. " +
                "That's $trainedDaysTotal trained ${if (trainedDaysTotal == 1) "day" else "days"} " +
                "behind this number."
        else ->
            "Built from $trainedDaysTotal trained " +
                "${if (trainedDaysTotal == 1) "day" else "days"} of logged work. " +
                "The next session moves it."
    }

    ProgressScaffold {
        ProgressStack {
            ScreenHeader(
                title = "Your proof",
                subtitle = "Level ${profile.level} $levelName · ${profile.goal.label} goal",
                onAvatar = onAvatar,
            )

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
                            text = proofSentence,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Aurora.TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(onClick = { showHowCalculated = true }) {
                            Text(text = "How calculated", color = Aurora.TextMuted)
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StreakPill(streak = streak.currentStreak, freezes = streak.freezesAvailable)
                GlassChip(text = "Longest ${streak.longestStreak} days")
            }
            // Minutes, last 7 days (real series; planned rest labelled).
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Minutes, last 7 days",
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

            // Pelvic test trend.
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Longest hold",
                    style = MaterialTheme.typography.titleMedium,
                    color = Aurora.TextPrimary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                if (sortedTests.isEmpty()) {
                    MutedText(
                        "No pelvic tests yet. Your first test sets the baseline " +
                            "everything else is measured against.",
                    )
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
                                    sortedTests.size == 1 -> "your baseline hold"
                                    holdDelta > 0 -> "+${holdDelta}s since your first test"
                                    holdDelta < 0 -> "${holdDelta}s since your first test"
                                    else -> "holding steady since your first test"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (holdDelta > 0) Aurora.Mint else Aurora.TextPrimary,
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
                        "Change is versus your previous run of the same " +
                            "check — self-assessment, not diagnosis.",
                    )
                }
            }

            // Totals — one wide card, two figures, hairline between.
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        AnimatedCount(
                            value = ProgressLogic.totalCompletedSessions(sessions),
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        MutedText("sessions completed")
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(48.dp)
                            .background(Aurora.Hairline),
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        AnimatedCount(
                            value = ProgressLogic.totalTrainedMinutes(sessions),
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        MutedText("minutes trained")
                    }
                }
            }

            // Entry rows grouped in one quiet card.
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                EntryRow(
                    title = "Streak calendar",
                    subtitle = "Trained, rest and freeze days — no red marks",
                    onClick = onOpenCalendar,
                )
                EntryDivider()
                EntryRow(
                    title = "Badges",
                    subtitle = "$earnedCount of ${badges.size} earned, by training only",
                    onClick = onOpenBadges,
                )
                EntryDivider()
                EntryRow(
                    title = "Challenges",
                    subtitle = if (challengeUnlock.unlocked) {
                        "Short daily check-ins, no penalty for a missed day"
                    } else {
                        "Opens on day ${challengeUnlock.unlockDay} — " +
                            "you're on day ${challengeUnlock.journeyDay}"
                    },
                    onClick = onOpenChallenges,
                )
                EntryDivider()
                EntryRow(
                    title = "Knowledge check",
                    subtitle = "What you know about your pelvic floor · " +
                        "pass mark ${ProgressLogic.knowledgePassMark(8)} of 8",
                    onClick = onOpenKnowledge,
                )
                if (onOpenCalculators != null) {
                    EntryDivider()
                    EntryRow(
                        title = "Calculators",
                        subtitle = "On-device self-assessments with your history",
                        onClick = onOpenCalculators,
                    )
                }
                EntryDivider()
                EntryRow(
                    title = "Weekly review",
                    subtitle = "Your week, one insight, anchor check",
                    onClick = onOpenWeeklyReview,
                )
                EntryDivider()
                EntryRow(
                    title = "Goal check-in",
                    subtitle = "Control, confidence and urinary health, every two weeks",
                    onClick = onOpenGoalCheckin,
                )
            }
        }
    }

    if (showHowCalculated) {
        AlertDialog(
            onDismissRequest = { showHowCalculated = false },
            title = { Text("How your score is calculated") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strength.explanation)
                    Text(
                        "Level counts for 25 points, trained days (up to 28) for 30, " +
                            "your best hold (up to 20s) for 25, and completed sessions " +
                            "(up to 60) for 20. Only sessions you actually log move " +
                            "the number — nothing is estimated.",
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showHowCalculated = false }) {
                    Text("Got it", color = Aurora.TextPrimary)
                }
            },
            containerColor = Aurora.Deep,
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
                        .coerceAtLeast(4.dp.toPx())
                    // Flat bars, radius 4dp; today is the one mint bar.
                    drawRoundRect(
                        color = if (i == week.lastIndex) Aurora.Mint else Aurora.Teal,
                        topLeft = Offset(x, size.height - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    )
                } else {
                    // Empty day: quiet tick, never a failure mark. A
                    // planned rest day ticks teal; the weekday label
                    // below stays the weekday either way.
                    drawRoundRect(
                        color = if (day.epochDay in restDays) {
                            Aurora.Teal.copy(alpha = 0.5f)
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
                    .getDisplayName(JavaTextStyle.SHORT, Locale.getDefault())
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
            drawPath(path, color = Aurora.Teal, style = Stroke(width = 3.dp.toPx()))
        }
        tests.forEachIndexed { i, t ->
            drawCircle(
                color = if (i == tests.lastIndex) Aurora.Mint else Aurora.Teal,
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
                LegendRow(ProgressLogic.DayState.REST, "Planned rest — streak safe")
                LegendRow(ProgressLogic.DayState.FREEZE, "Freeze used — streak kept")
                LegendRow(ProgressLogic.DayState.MISSED, "Missed — life happens")
                LegendRow(ProgressLogic.DayState.TODAY, "Today")
            }
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle("Freezes")
                Spacer(modifier = Modifier.height(8.dp))
                MutedText(PlanEngine.freezeSummary(streak))
                Spacer(modifier = Modifier.height(8.dp))
                MutedText(
                    if (streak.weeklyFreezeAvailable) {
                        "This week (Mon–Sun): free freeze available" +
                            if (streak.bankedFreezes > 0) {
                                " · ${streak.bankedFreezes} banked"
                            } else {
                                ""
                            } + "."
                    } else {
                        "This week (Mon–Sun): free freeze used" +
                            if (streak.bankedFreezes > 0) {
                                " · ${streak.bankedFreezes} banked still held"
                            } else {
                                " · a new free freeze arrives Monday"
                            } + "."
                    },
                )
            }
            MutedText("Never miss twice. Back today is what counts.")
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
        ProgressLogic.DayState.TRAINED -> Aurora.Teal
        ProgressLogic.DayState.REST -> Color.Transparent
        ProgressLogic.DayState.FREEZE -> Color.Transparent
        ProgressLogic.DayState.MISSED -> Color.Transparent
        ProgressLogic.DayState.FUTURE -> Color.Transparent
        ProgressLogic.DayState.TODAY -> Color.Transparent
    }
    val textColor = when (state) {
        ProgressLogic.DayState.TRAINED -> Aurora.Ink
        ProgressLogic.DayState.FUTURE -> Aurora.TextMuted.copy(alpha = 0.45f)
        ProgressLogic.DayState.MISSED -> Aurora.TextMuted
        else -> Aurora.TextPrimary
    }
    var modifier = Modifier
        .size(40.dp)
        .clip(CircleShape)
        .background(fill)
    if (isToday) {
        modifier = modifier.border(2.dp, Aurora.Mint, CircleShape)
    } else if (state == ProgressLogic.DayState.FREEZE) {
        modifier = modifier.border(1.dp, Aurora.Mint, CircleShape)
    } else if (state == ProgressLogic.DayState.MISSED ||
        state == ProgressLogic.DayState.FUTURE ||
        state == ProgressLogic.DayState.REST
    ) {
        modifier = modifier.border(1.dp, Aurora.GlassBorder, CircleShape)
    }
    Box(
        modifier = modifier.semantics {
            contentDescription = "Day $dayOfMonth, ${state.name.lowercase()}"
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
                    ProgressLogic.DayState.TRAINED -> Aurora.Teal
                    else -> Color.Transparent
                },
            )
        dot = when (state) {
            ProgressLogic.DayState.TODAY ->
                dot.border(2.dp, Aurora.Mint, CircleShape)
            ProgressLogic.DayState.FREEZE ->
                dot.border(1.dp, Aurora.Mint, CircleShape)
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
                subtitle = "Earned by training, never bought",
                onBack = onBack,
            )
            if (earned.isNotEmpty()) {
                SectionTitle("Earned")
                earned.forEach { badge -> BadgeCard(badge) }
            }
            if (ahead.isNotEmpty()) {
                SectionTitle("Ahead of you")
                ahead.forEach { badge -> BadgeCard(badge) }
            }
            if (earned.isEmpty()) {
                MutedText("Your first session earns the first badge. It is closer than it feels.")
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
                            .background(Aurora.Teal),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = Aurora.Ink,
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
                                color = Aurora.Teal,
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
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Aurora.GlassFill),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Aurora.Teal),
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
                subtitle = "One check-in a day. Miss one, no penalty.",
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
                    MutedText(
                        unlock.reason + " Browse what's coming — joining " +
                            "opens then, once the daily rhythm is set.",
                    )
                }
            }
            if (challenges.isEmpty()) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    MutedText("No challenges available right now.")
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
                                        "Completed — nicely done" +
                                            if (progress.timesCompleted > 1) {
                                                " (${progress.timesCompleted} times)"
                                            } else {
                                                ""
                                            }
                                    progress.joined && progress.ended ->
                                        "Ended with ${progress.checkinsDone} of " +
                                            "${progress.totalDays} check-ins — join again anytime"
                                    progress.joined ->
                                        "Day ${progress.dayNumber} of ${progress.totalDays} · " +
                                            "${progress.checkinsDone} of " +
                                            "${progress.requiredCheckins} check-ins to complete"
                                    progress.archivedRuns > 0 ->
                                        "${challenge.days} days · done before — " +
                                            "history kept, join again anytime"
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
                                else -> "${challenge.days} days, one check-in a day"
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
                                        if (checked) Aurora.Teal else Color.Transparent,
                                    )
                                dot = if (day == todayEpochDay && !checked) {
                                    dot.border(2.dp, Aurora.Mint, CircleShape)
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
                                            tint = Aurora.Ink,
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
                    "History: ${progress.archivedRuns} previous " +
                        "${if (progress.archivedRuns == 1) "run" else "runs"} kept" +
                        if (progress.timesCompleted > 0) {
                            " · completed ${progress.timesCompleted} " +
                                if (progress.timesCompleted == 1) "time" else "times"
                        } else {
                            ""
                        } + ".",
                )
            }

            when {
                progress.completed -> {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${progress.checkinsDone} of ${progress.totalDays} " +
                                "days checked in — that clears the " +
                                "${progress.requiredCheckins}-check-in bar. " +
                                "Showing up is the whole challenge.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Aurora.TextPrimary,
                        )
                    }
                    PrimaryCta(
                        text = "Join again",
                        onClick = onJoin,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MutedText(
                        "Doing it again archives this run to your history " +
                            "and starts a fresh ${progress.totalDays} days today.",
                    )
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
                        MutedText(unlock.reason)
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
                        "Starts today. Check in once a day — " +
                            "${progress.requiredCheckins} of ${progress.totalDays} " +
                            "check-ins completes it, so a missed day costs " +
                            "nothing and there is no catching up.",
                    )
                }
                progress.checkedInToday -> {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = Aurora.Mint,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = if (progress.completionThresholdMet) {
                                    "Checked in today — completion already secured " +
                                        "(${progress.checkinsDone} of " +
                                        "${progress.requiredCheckins} needed)."
                                } else {
                                    "Checked in today. See you tomorrow."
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
                            "This challenge window has ended with " +
                                "${progress.checkinsDone} of ${progress.totalDays} " +
                                "check-ins (${progress.requiredCheckins} completes it). " +
                                "No penalty — the run stays in your history.",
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
                    MutedText("Not today? No penalty. Tomorrow still counts.")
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
                    "Your ${progress.checkinsDone} check-ins so far are kept " +
                        "in your history — leaving deletes nothing, and you " +
                        "can join again whenever it fits.",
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
            containerColor = Aurora.Deep,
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
                .background(Aurora.Teal),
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
                    (best?.let { "Best so far: ${it.score}/${it.total}" }
                        ?: "Pass mark ${ProgressLogic.knowledgePassMark(questions.size)}" +
                        " of ${questions.size}"),
                onBack = onBack,
            )
            when {
                questions.isEmpty() -> GlassCard(modifier = Modifier.fillMaxWidth()) {
                    MutedText("No questions available right now.")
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
                            color = if (result.passed) Aurora.Mint else Aurora.TextPrimary,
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
                            Text(text = "Done for now", color = Aurora.TextMuted)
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
                                        tint = Aurora.Mint,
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
                                    "Not quite — and now you know."
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected == question.correctIndex) {
                                    Aurora.Mint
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
                            MutedText("Pick an answer to continue.")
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
                            "${review.minutes} minutes · ${review.sessionsDone} sessions" +
                                if (review.plannedRestDays > 0) {
                                    " · ${review.plannedRestDays} planned rest"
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
                        text = "Longest hold this week: ${review.bestHoldSec}s",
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
                SectionTitle("One insight")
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
                MutedText(
                    "You train \"${profile.anchor.label.lowercase()}\". " +
                        "An anchor that fits your day beats willpower every time.",
                )
                Spacer(modifier = Modifier.height(16.dp))
                if (anchorKept) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = Aurora.Mint,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Anchor kept. See you next week.",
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
                subtitle = "$daysAway days away — and back today is what counts",
            )
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle("Your history is intact")
                Spacer(modifier = Modifier.height(12.dp))
                ComebackCheckRow(
                    "Level ${profile.level} progress kept — nothing reset",
                )
                ComebackCheckRow(
                    "Longest streak ${streak.longestStreak} days, still on record",
                )
                ComebackCheckRow(
                    "${streak.freezesAvailable} " +
                        "${if (streak.freezesAvailable == 1) "freeze" else "freezes"} " +
                        "available" +
                        if (streak.weeklyFreezeAvailable) {
                            " — including this week's free freeze"
                        } else {
                            " — a new free freeze arrives Monday"
                        },
                )
                ComebackCheckRow("No catching up, no penalty sessions")
            }
            MutedText(
                "Today's session is lighter on purpose — a gentle re-entry " +
                    "counts in full and restarts the rhythm.",
            )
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
                        MutedText("Planned rest keeps your streak safe.")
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
            tint = Aurora.Mint,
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
                subtitle = "Every two weeks · private, on this device",
                onBack = onBack,
            )
            if (saved) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = Aurora.Mint,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Saved. This becomes your own evidence over time.",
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
                MutedText(
                    "Rate the last two weeks, 1 to 5. There is no right answer — " +
                        "this is your trend, nobody else's.",
                )
                ScaleCard(
                    title = "Control",
                    hint = "How in control things feel",
                    value = control,
                    previous = last?.control,
                    onChange = { control = it },
                )
                ScaleCard(
                    title = "Confidence",
                    hint = "Confidence in your pelvic floor day to day",
                    value = confidence,
                    previous = last?.confidence,
                    onChange = { confidence = it },
                )
                ScaleCard(
                    title = "Urinary health",
                    hint = "Leaks, urgency, getting through the day",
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
                    SectionTitle("Your trend")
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
                        .background(if (selected) Aurora.Teal else Aurora.GlassFill)
                        .border(
                            1.dp,
                            if (selected) Aurora.Mint else Aurora.GlassBorder,
                            RoundedCornerShape(12.dp),
                        )
                        .clickable { onChange(n) }
                        .semantics {
                            contentDescription = "$title $n of 5" +
                                if (selected) ", selected" else ""
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "$n",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) Aurora.Ink else Aurora.TextPrimary,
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
