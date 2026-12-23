package com.imkks.menshealth.domain

import com.imkks.menshealth.content.KnowledgeItem
import java.time.LocalDate

/**
 * Pure progress aggregation for the Progress tab (Habit doc: proof, not
 * vanity; shame-free consistency). No clock, no I/O — "today" is always an
 * epoch day passed in. Only completed, logged sessions move any number here.
 */
object ProgressLogic {

    // -- Minutes -------------------------------------------------------------

    data class DayMinutes(val epochDay: Long, val seconds: Int) {
        val minutes: Float get() = seconds / 60f
    }

    data class WeekMinutes(val startEpochDay: Long, val seconds: Int) {
        val minutes: Float get() = seconds / 60f
    }

    private fun completedSecondsByDay(sessions: List<SessionRecord>): Map<Long, Int> =
        sessions.filter { it.completed && it.durationSec > 0 }
            .groupBy { it.epochDay }
            .mapValues { (_, day) -> day.sumOf { it.durationSec } }

    /** Trained minutes for each of the last 7 days, oldest first, today last. */
    fun lastSevenDays(sessions: List<SessionRecord>, todayEpochDay: Long): List<DayMinutes> {
        val byDay = completedSecondsByDay(sessions)
        return (6 downTo 0).map { back ->
            val day = todayEpochDay - back
            DayMinutes(epochDay = day, seconds = byDay[day] ?: 0)
        }
    }

    /**
     * Trained minutes for the last 4 Monday-start weeks, oldest first.
     * The current (partial) week is last and only counts up to today.
     */
    fun lastFourWeeks(sessions: List<SessionRecord>, todayEpochDay: Long): List<WeekMinutes> {
        val byDay = completedSecondsByDay(sessions)
        val monday = mondayOf(todayEpochDay)
        return (3 downTo 0).map { back ->
            val start = monday - back * 7L
            val end = minOf(start + 6, todayEpochDay)
            WeekMinutes(
                startEpochDay = start,
                seconds = (start..end).sumOf { byDay[it] ?: 0 },
            )
        }
    }

    fun mondayOf(epochDay: Long): Long {
        val date = LocalDate.ofEpochDay(epochDay)
        return epochDay - (date.dayOfWeek.value - 1)
    }

    fun totalCompletedSessions(sessions: List<SessionRecord>): Int =
        sessions.count { it.completed }

    fun totalTrainedMinutes(sessions: List<SessionRecord>): Int =
        sessions.filter { it.completed }.sumOf { it.durationSec } / 60

    fun trainedDays(sessions: List<SessionRecord>): Set<Long> =
        sessions.filter { it.completed }.map { it.epochDay }.toSet()

    // -- Calendar ------------------------------------------------------------

    enum class DayState { TRAINED, REST, FREEZE, MISSED, FUTURE, TODAY }

    /**
     * State of one calendar day. Precedence: future > trained > planned
     * rest > freeze > today-pending > missed. A trained today reads
     * TRAINED (the UI rings today separately); an untrained today reads
     * TODAY, never MISSED — the day is not over. Missed is neutral data,
     * rendered without red or an X (Habit doc).
     */
    fun dayState(
        epochDay: Long,
        todayEpochDay: Long,
        sessions: List<SessionRecord>,
        restDays: Set<Long>,
        freezeDays: Set<Long>,
    ): DayState = dayState(epochDay, todayEpochDay, trainedDays(sessions), restDays, freezeDays)

    fun dayState(
        epochDay: Long,
        todayEpochDay: Long,
        trained: Set<Long>,
        restDays: Set<Long>,
        freezeDays: Set<Long>,
    ): DayState = when {
        epochDay > todayEpochDay -> DayState.FUTURE
        epochDay in trained -> DayState.TRAINED
        epochDay in restDays -> DayState.REST
        epochDay in freezeDays -> DayState.FREEZE
        epochDay == todayEpochDay -> DayState.TODAY
        else -> DayState.MISSED
    }

    /** States for an inclusive day range, keyed by epoch day. */
    fun dayStates(
        fromEpochDay: Long,
        toEpochDay: Long,
        todayEpochDay: Long,
        sessions: List<SessionRecord>,
        restDays: Set<Long>,
        freezeDays: Set<Long>,
    ): Map<Long, DayState> {
        if (toEpochDay < fromEpochDay) return emptyMap()
        val trained = trainedDays(sessions)
        return (fromEpochDay..toEpochDay).associateWith {
            dayState(it, todayEpochDay, trained, restDays, freezeDays)
        }
    }

    // -- Badges --------------------------------------------------------------

    data class BadgeProgress(
        val id: String,
        val title: String,
        val description: String,
        val earned: Boolean,
        val progress: Int,
        val target: Int,
    ) {
        val fraction: Float
            get() = if (target <= 0) 1f else (progress.toFloat() / target).coerceIn(0f, 1f)
    }

    /**
     * Identity badges from real data only (Habit doc: earned by training,
     * never bought; ahead-of-you badges show honest progress, no hostage
     * copy). Order: roughly the order they are earned. The ladder runs
     * ~3 months (100 sessions / 90 trained days / Level 5 / 60-day
     * streak), matching the original's long points ladder without a
     * points currency — previously badges exhausted around day 30.
     */
    fun badges(
        profile: Profile,
        sessions: List<SessionRecord>,
        tests: List<PelvicTestRecord>,
        streak: StreakState,
    ): List<BadgeProgress> {
        val completed = totalCompletedSessions(sessions)
        val trainedDayCount = trainedDays(sessions).size
        val bestStreak = maxOf(streak.currentStreak, streak.longestStreak)
        fun badge(
            id: String, title: String, description: String, progress: Int, target: Int,
        ) = BadgeProgress(
            id = id, title = title, description = description,
            earned = progress >= target,
            progress = progress.coerceIn(0, target), target = target,
        )
        return listOf(
            badge(
                "first_session", "First session",
                "You showed up. That is the hardest rep.", completed, 1,
            ),
            badge(
                "week_consistent", "One week consistent",
                "Seven days of showing up, rest days included.", bestStreak, 7,
            ),
            badge(
                "level_2", "Building strength",
                "Reach Level 2 — Building.", profile.level, 2,
            ),
            badge(
                "consistent_14", "Two weeks in",
                "A 14-day streak — the rhythm is forming.", bestStreak, 14,
            ),
            badge(
                "pelvic_tester", "Pelvic tester",
                "Pelvic tests in four different weeks — proof over time.",
                pelvicTestWeeks(tests), 4,
            ),
            badge(
                "habit_30", "It's a habit now",
                "Thirty completed sessions.", completed, 30,
            ),
            badge(
                "comeback", "Comeback",
                "Came back after a break. Back is what counts.",
                if (hasComeback(sessions)) 1 else 0, 1,
            ),
            badge(
                "streak_30", "Thirty-day streak",
                "A month of showing up, freezes and rest included.", bestStreak, 30,
            ),
            badge(
                "sessions_60", "Sixty sessions",
                "Sixty completed sessions of real work.", completed, 60,
            ),
            badge(
                "level_4", "Endurance",
                "Reach Level 4 — Endurance.", profile.level, 4,
            ),
            badge(
                "sessions_100", "One hundred sessions",
                "A hundred completed sessions. This is who you are now.",
                completed, 100,
            ),
            badge(
                "trained_days_90", "Ninety days trained",
                "Ninety distinct days of training — a season of proof.",
                trainedDayCount, 90,
            ),
            badge(
                "level_5", "Mastery",
                "Reach Level 5 — Mastery.", profile.level, 5,
            ),
            badge(
                "streak_60", "Sixty-day streak",
                "Two months unbroken. Rest and freezes count — life included.",
                bestStreak, 60,
            ),
        )
    }

    /**
     * Distinct Mon–Sun weeks containing at least one pelvic test.
     * The tester badge counts weeks, not tests, so it cannot be farmed
     * with four tests in one afternoon.
     */
    fun pelvicTestWeeks(tests: List<PelvicTestRecord>): Int =
        tests.map { mondayOf(it.epochDay) }.toSet().size

    /**
     * True once the user trained again after a streak break (2+ missed
     * days between trained days) — aligned with the comeback trigger.
     */
    fun hasComeback(sessions: List<SessionRecord>): Boolean {
        val days = trainedDays(sessions).sorted()
        return days.zipWithNext().any { (a, b) -> b - a >= 3 }
    }

    // -- Challenges ----------------------------------------------------------

    /**
     * Check-ins needed to complete a challenge: at least 80% of its
     * days (7-day → 6, 10-day → 8). One missed day never voids a
     * challenge; ending below the bar is neutral, no penalty.
     */
    fun challengeRequiredCheckins(totalDays: Int): Int {
        val total = totalDays.coerceAtLeast(1)
        return (total * 4 + 4) / 5 // ceil(0.8 * total)
    }

    data class ChallengeProgress(
        val joined: Boolean,
        /** 1-based day within the challenge window; 0 when not joined. */
        val dayNumber: Int,
        val totalDays: Int,
        val checkinsDone: Int,
        val checkedInToday: Boolean,
        /** ≥80% bar met and window over (or every day checked in). */
        val completed: Boolean,
        /** Window ended below the 80% bar. No penalty, rejoin anytime. */
        val ended: Boolean,
        /** Check-ins needed to complete (80% bar). */
        val requiredCheckins: Int = 0,
        /** 80% bar already met, even if the window is still running. */
        val completionThresholdMet: Boolean = false,
        /** Today is inside the window and not yet checked in. */
        val canCheckInToday: Boolean = false,
        /** Today's check-in can be undone (checked in, inside window). */
        val canUncheckToday: Boolean = false,
        /** Finished/left past runs kept as history. */
        val archivedRuns: Int = 0,
        /** Runs (archived + current) that met the 80% bar. */
        val timesCompleted: Int = 0,
        /** Current run is completed or ended: joining again archives it. */
        val canRejoin: Boolean = false,
    ) {
        val fraction: Float
            get() = if (totalDays <= 0) 0f
            else (checkinsDone.toFloat() / totalDays).coerceIn(0f, 1f)
    }

    /**
     * Challenge progress. Check-ins only count inside the joined window
     * [joined, joined + days); there is no back-filling and no
     * future-dating. Completing means checking in on at least 80% of
     * days ([challengeRequiredCheckins]); it is only *declared* once
     * the window ends or every day is checked, so the last days still
     * invite a check-in after the bar is met. Ending short is neutral.
     */
    fun challengeProgress(
        challengeDays: Int,
        state: ChallengeState?,
        todayEpochDay: Long,
    ): ChallengeProgress {
        val total = challengeDays.coerceAtLeast(1)
        val required = challengeRequiredCheckins(total)
        val archived = state?.archivedRuns ?: emptyList()
        val archivedCompleted = archived.count { run ->
            run.checkinDays.count { it in run.joinedEpochDay until run.joinedEpochDay + total } >= required
        }
        val joinedDay = state?.joinedEpochDay
            ?: return ChallengeProgress(
                joined = false, dayNumber = 0, totalDays = total,
                checkinsDone = 0, checkedInToday = false,
                completed = false, ended = false,
                requiredCheckins = required,
                archivedRuns = archived.size,
                timesCompleted = archivedCompleted,
            )
        val windowEnd = joinedDay + total - 1
        val inWindow = state.checkinDays.filter { it in joinedDay..windowEnd }.toSet()
        val thresholdMet = inWindow.size >= required
        val windowOver = todayEpochDay > windowEnd
        val completed = thresholdMet && (windowOver || inWindow.size >= total)
        val ended = windowOver && !completed
        val todayInWindow = todayEpochDay in joinedDay..windowEnd
        val checkedToday = todayEpochDay in inWindow
        return ChallengeProgress(
            joined = true,
            dayNumber = (todayEpochDay - joinedDay + 1).toInt().coerceIn(1, total),
            totalDays = total,
            checkinsDone = inWindow.size,
            checkedInToday = checkedToday,
            completed = completed,
            ended = ended,
            requiredCheckins = required,
            completionThresholdMet = thresholdMet,
            canCheckInToday = todayInWindow && !checkedToday,
            canUncheckToday = todayInWindow && checkedToday,
            archivedRuns = archived.size,
            timesCompleted = archivedCompleted + if (completed) 1 else 0,
            canRejoin = completed || ended,
        )
    }

    /**
     * Toggle today's check-in: checking in is reversible the same day
     * (fat-finger safe, original behaviour). Only today, only inside
     * the joined window — past days can neither be back-filled nor
     * unchecked. Returns the state unchanged when not applicable.
     * AppRepository.toggleChallengeCheckin routes through this with a
     * delete-checkin path, so undo really unchecks.
     */
    fun toggleChallengeCheckin(
        state: ChallengeState?,
        challengeDays: Int,
        todayEpochDay: Long,
    ): ChallengeState? {
        val joinedDay = state?.joinedEpochDay ?: return state
        val windowEnd = joinedDay + challengeDays.coerceAtLeast(1) - 1
        if (todayEpochDay !in joinedDay..windowEnd) return state
        return if (todayEpochDay in state.checkinDays) {
            state.copy(checkinDays = state.checkinDays - todayEpochDay)
        } else {
            state.copy(checkinDays = state.checkinDays + todayEpochDay)
        }
    }

    /**
     * Join (or rejoin) a challenge. An active run in progress is left
     * untouched (joining again never wipes it). A completed, ended or
     * left run is archived to history and a fresh run starts today —
     * completed challenges can always be done again.
     * AppRepository.joinChallenge persists archivedRuns in the
     * challenge_runs table.
     */
    fun joinChallenge(
        state: ChallengeState?,
        challengeId: String,
        challengeDays: Int,
        todayEpochDay: Long,
    ): ChallengeState {
        val current = state ?: ChallengeState(challengeId = challengeId)
        val progress = challengeProgress(challengeDays, current, todayEpochDay)
        if (progress.joined && !progress.canRejoin) return current
        val archived = if (progress.joined) {
            current.archivedRuns + ChallengeRun(
                joinedEpochDay = current.joinedEpochDay!!,
                checkinDays = current.checkinDays,
                archivedEpochDay = todayEpochDay,
            )
        } else {
            current.archivedRuns
        }
        return current.copy(
            joinedEpochDay = todayEpochDay,
            checkinDays = emptySet(),
            archivedRuns = archived,
        )
    }

    /**
     * Leave a challenge: the current run is archived to history, not
     * deleted. No penalty; rejoining later starts fresh and the old
     * run stays on record. UI confirms before calling this.
     * AppRepository.leaveChallenge archives via this, never deletes.
     */
    fun leaveChallenge(state: ChallengeState?, todayEpochDay: Long): ChallengeState? {
        val joinedDay = state?.joinedEpochDay ?: return state
        return state.copy(
            joinedEpochDay = null,
            checkinDays = emptySet(),
            archivedRuns = state.archivedRuns + ChallengeRun(
                joinedEpochDay = joinedDay,
                checkinDays = state.checkinDays,
                archivedEpochDay = todayEpochDay,
            ),
        )
    }

    /** All runs of a challenge, oldest first, current run last. */
    fun challengeHistory(state: ChallengeState?): List<ChallengeRun> {
        if (state == null) return emptyList()
        val current = state.joinedEpochDay?.let {
            ChallengeRun(joinedEpochDay = it, checkinDays = state.checkinDays)
        }
        return state.archivedRuns + listOfNotNull(current)
    }

    // -- Challenge unlock (habit doc: challenges from day 8) ----------------

    /** Journey day challenges unlock on (day 1 = first trained day). */
    const val CHALLENGE_UNLOCK_DAY = 8

    data class ChallengeUnlock(
        val unlocked: Boolean,
        /** 1-based journey day; 0 before the first trained day. */
        val journeyDay: Int,
        val unlockDay: Int = CHALLENGE_UNLOCK_DAY,
        val reason: String,
    ) {
        val daysRemaining: Int get() = (unlockDay - journeyDay).coerceAtLeast(0)
    }

    /**
     * D8 gate: challenges are offered from journey day 8, not day 0
     * when everything is new (habit doc). Journey day counts from the
     * first trained day. Anyone who already joined a challenge (e.g.
     * before this gate existed) is never locked out.
     */
    fun challengeUnlock(
        sessions: List<SessionRecord>,
        todayEpochDay: Long,
        states: Collection<ChallengeState> = emptyList(),
    ): ChallengeUnlock {
        if (states.any { it.joinedEpochDay != null || it.archivedRuns.isNotEmpty() }) {
            return ChallengeUnlock(
                unlocked = true,
                journeyDay = journeyDay(sessions, todayEpochDay),
                reason = "Challenges unlocked.",
            )
        }
        val day = journeyDay(sessions, todayEpochDay)
        return if (day >= CHALLENGE_UNLOCK_DAY) {
            ChallengeUnlock(true, day, reason = "Challenges unlocked.")
        } else {
            ChallengeUnlock(
                unlocked = false,
                journeyDay = day,
                reason = "Challenges unlock on day $CHALLENGE_UNLOCK_DAY, once " +
                    "the rhythm is set" +
                    if (day > 0) " — you're on day $day." else ". Your first session starts day 1.",
            )
        }
    }

    /** 1-based day since first training; 0 when never trained. */
    fun journeyDay(sessions: List<SessionRecord>, todayEpochDay: Long): Int {
        val first = trainedDays(sessions).filter { it <= todayEpochDay }.minOrNull()
            ?: return 0
        return (todayEpochDay - first + 1).toInt().coerceAtLeast(1)
    }

    /**
     * Advice/benefits content for a challenge, from the original payload
 * via the seed (ChallengeItem.advice/benefits); AppNav passes it to
 * ChallengeDetailScreen's advice parameter.
     */
    data class ChallengeAdvice(
        val advice: List<String> = emptyList(),
        val benefits: List<String> = emptyList(),
    ) {
        val isEmpty: Boolean get() = advice.isEmpty() && benefits.isEmpty()
    }

    // -- Knowledge check -----------------------------------------------------

    /** Score for [answers] (chosen option index per question, null = skipped). */
    fun knowledgeScore(questions: List<KnowledgeItem>, answers: List<Int?>): Int =
        questions.indices.count { i -> answers.getOrNull(i) == questions[i].correctIndex }

    fun bestKnowledgeAttempt(attempts: List<KnowledgeAttempt>): KnowledgeAttempt? =
        attempts.maxWithOrNull(compareBy<KnowledgeAttempt> { it.score }.thenBy { it.epochDay })

    /**
     * Pass mark: at least 7 of 8 (generalised: all but one in eight).
     * The original required a perfect 8/8; one slip should not void
     * real knowledge, but "half right" is not mastery either.
     */
    fun knowledgePassMark(total: Int): Int = when {
        total <= 1 -> total.coerceAtLeast(0)
        else -> total - maxOf(1, total / 8)
    }

    data class KnowledgeResult(
        val score: Int,
        val total: Int,
        val passMark: Int,
        val passed: Boolean,
        val headline: String,
        /** Shame-free next step; retry is framed as how it sticks. */
        val nextStep: String,
    )

    fun knowledgeResult(score: Int, total: Int): KnowledgeResult {
        val passMark = knowledgePassMark(total)
        val passed = total > 0 && score >= passMark
        return KnowledgeResult(
            score = score,
            total = total,
            passMark = passMark,
            passed = passed,
            headline = when {
                total > 0 && score == total -> "All correct. You know this muscle well."
                passed -> "Passed — solid knowledge of your pelvic floor."
                score >= (total + 1) / 2 -> "Good grounding, not quite there yet."
                else -> "A starting point — now you know what to read."
            },
            nextStep = when {
                passed -> "The library guides go deeper whenever you want them."
                else -> "Pass mark is $passMark of $total. Retaking is how it " +
                    "sticks — the feedback on each question is the lesson, " +
                    "and there is no penalty for another run."
            },
        )
    }

    /**
     * Knowledge group/level reference (original F1-L1 structure:
     * foundation group 1, level 1). Seed questions carry groupId/level
     * and attempts persist them.
     */
    data class KnowledgeGroupRef(val groupId: String = "F1", val level: Int = 1) {
        val label: String get() = "$groupId-L$level"
    }

    /** Group of the current bundled question set. */
    val currentKnowledgeGroup = KnowledgeGroupRef()

    /** Parse an "F1-L1" style label; null when malformed. */
    fun parseKnowledgeGroup(label: String): KnowledgeGroupRef? {
        val match = Regex("""^([A-Za-z]+\d+)-L(\d+)$""").matchEntire(label.trim())
            ?: return null
        return KnowledgeGroupRef(
            groupId = match.groupValues[1].uppercase(),
            level = match.groupValues[2].toInt(),
        )
    }

    // -- Comeback ------------------------------------------------------------

    data class ComebackInfo(
        /** Days since the last trained day (today counts as pending). */
        val daysAway: Int,
        val lastTrainedEpochDay: Long,
        /** Full missed days before today. */
        val missedDays: Int = 0,
        /** Longest streak on record — proof the history is intact. */
        val longestStreak: Int = 0,
    ) {
        /**
         * Dismissal key for this break: dismissing stores this in
         * Profile.comebackDismissedForEpochDay, so the screen shows
         * once per break, never daily. A later break keys differently.
         */
        val breakKeyEpochDay: Long get() = lastTrainedEpochDay
    }

    /**
     * Non-null when the comeback screen should show: the streak has
     * actually broken (freeze/rest no longer cover the misses — about
     * 2 missed days, or 1 miss with no freeze left), the user had a
     * real streak to break (longest > 1, as in the original), and this
     * break has not been dismissed. Previously this waited for 3+
     * days away regardless of streak state and dismissal was
     * in-memory, re-nagging every relaunch.
     *
     * AppNav calls this overload with restDays and the persisted
     * dismissal, and saves the dismissal on every comeback exit.
     */
    fun comeback(
        sessions: List<SessionRecord>,
        restDays: Set<Long>,
        todayEpochDay: Long,
        dismissedForEpochDay: Long? = null,
    ): ComebackInfo? {
        val last = trainedDays(sessions).filter { it <= todayEpochDay }.maxOrNull()
            ?: return null
        val daysAway = (todayEpochDay - last).toInt()
        if (daysAway < 2) return null // trained today or yesterday
        if (dismissedForEpochDay == last) return null
        val streak = PlanEngine.streakState(sessions, restDays, todayEpochDay)
        if (streak.currentStreak > 0) return null // freeze/rest still cover it
        if (streak.longestStreak <= 1) return null // no real streak broke
        return ComebackInfo(
            daysAway = daysAway,
            lastTrainedEpochDay = last,
            missedDays = daysAway - 1,
            longestStreak = streak.longestStreak,
        )
    }

    /**
     * Legacy signature kept for existing callers: no rest-day or
     * dismissal knowledge, so it can only approximate the break from
     * sessions alone (freezes still simulated). Prefer the overload.
     */
    fun comeback(sessions: List<SessionRecord>, todayEpochDay: Long): ComebackInfo? =
        comeback(sessions, emptySet(), todayEpochDay, dismissedForEpochDay = null)

    // -- Goal check-in -------------------------------------------------------

    const val GOAL_CHECKIN_INTERVAL_DAYS = 14L

    /** Due when never done, or the last check-in was 14+ days ago. */
    fun goalCheckinDue(checkins: List<GoalCheckin>, todayEpochDay: Long): Boolean {
        val last = checkins.maxOfOrNull { it.epochDay } ?: return true
        return todayEpochDay - last >= GOAL_CHECKIN_INTERVAL_DAYS
    }

    // -- Weekly review -------------------------------------------------------

    data class WeeklyReview(
        val weekStartEpochDay: Long,
        val trainedDays: Int,
        val plannedRestDays: Int,
        val sessionsDone: Int,
        val minutes: Int,
        val previousWeekMinutes: Int,
        val bestHoldSec: Int,
        val previousBestHoldSec: Int,
        val currentStreak: Int,
        val insight: String,
    )

    /**
     * Monday-start week-to-date aggregation with one deterministic,
     * evidence-based insight. Compares against the previous full week;
     * never invents a trend from empty data.
     */
    fun weeklyReview(
        sessions: List<SessionRecord>,
        tests: List<PelvicTestRecord>,
        streak: StreakState,
        restDays: Set<Long>,
        todayEpochDay: Long,
    ): WeeklyReview {
        val start = mondayOf(todayEpochDay)
        val prevStart = start - 7
        val completed = sessions.filter { it.completed }
        fun inRange(day: Long, from: Long, to: Long) = day in from..to

        val thisWeek = completed.filter { inRange(it.epochDay, start, todayEpochDay) }
        val prevWeek = completed.filter { inRange(it.epochDay, prevStart, start - 1) }
        val minutes = thisWeek.sumOf { it.durationSec } / 60
        val prevMinutes = prevWeek.sumOf { it.durationSec } / 60
        val trained = thisWeek.map { it.epochDay }.toSet().size
        val rest = restDays.count { inRange(it, start, todayEpochDay) }
        val bestHold = maxOf(
            tests.filter { inRange(it.epochDay, start, todayEpochDay) }
                .maxOfOrNull { it.longestHoldSec } ?: 0,
            thisWeek.maxOfOrNull { it.longestHoldSec } ?: 0,
        )
        val prevBestHold = maxOf(
            tests.filter { inRange(it.epochDay, prevStart, start - 1) }
                .maxOfOrNull { it.longestHoldSec } ?: 0,
            prevWeek.maxOfOrNull { it.longestHoldSec } ?: 0,
        )
        val insight = when {
            completed.isEmpty() ->
                "No sessions logged yet — your first one starts the proof."
            trained >= 5 ->
                "You trained $trained days this week. Consistency is doing the work."
            bestHold > prevBestHold && prevBestHold > 0 ->
                "Your longest hold moved from ${prevBestHold}s to ${bestHold}s this week."
            minutes > prevMinutes && prevMinutes > 0 ->
                "More minutes than last week ($minutes vs $prevMinutes). Steady build."
            trained == 0 ->
                "A quiet week so far. One short session restarts the rhythm — " +
                    "no catching up needed."
            rest > 0 ->
                "Training plus planned rest ($rest ${if (rest == 1) "day" else "days"}) — " +
                    "that is the plan working, not a gap."
            else ->
                "$trained ${if (trained == 1) "day" else "days"} trained this week. " +
                    "Back today is what counts."
        }
        return WeeklyReview(
            weekStartEpochDay = start,
            trainedDays = trained,
            plannedRestDays = rest,
            sessionsDone = thisWeek.size,
            minutes = minutes,
            previousWeekMinutes = prevMinutes,
            bestHoldSec = bestHold,
            previousBestHoldSec = prevBestHold,
            currentStreak = streak.currentStreak,
            insight = insight,
        )
    }
}
