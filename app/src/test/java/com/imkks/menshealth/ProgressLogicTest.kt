package com.imkks.menshealth

import com.imkks.menshealth.content.KnowledgeItem
import com.imkks.menshealth.domain.ChallengeState
import com.imkks.menshealth.domain.GoalCheckin
import com.imkks.menshealth.domain.KnowledgeAttempt
import com.imkks.menshealth.domain.PelvicTestRecord
import com.imkks.menshealth.domain.Profile
import com.imkks.menshealth.domain.ProgressLogic
import com.imkks.menshealth.domain.SessionRecord
import com.imkks.menshealth.domain.SessionType
import com.imkks.menshealth.domain.StreakState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProgressLogicTest {

    // 2026-12-21 is a Monday.
    private val monday: Long = LocalDate.of(2026, 12, 21).toEpochDay()

    private var nextId = 1L

    private fun session(
        epochDay: Long,
        durationSec: Int = 120,
        completed: Boolean = true,
        longestHoldSec: Int = 4,
    ) = SessionRecord(
        id = nextId++,
        epochDay = epochDay,
        type = SessionType.KEGEL,
        level = 1,
        squeezes = 12,
        longestHoldSec = longestHoldSec,
        durationSec = durationSec,
        completed = completed,
    )

    // ---- Minutes -----------------------------------------------------------

    @Test
    fun lastSevenDays_oldestFirst_todayLast_incompleteIgnored() {
        val today = monday + 6 // Sunday
        val sessions = listOf(
            session(monday, durationSec = 120),
            session(monday, durationSec = 60),
            session(monday + 2, durationSec = 300, completed = false),
            session(today, durationSec = 180),
            session(monday - 1, durationSec = 600), // outside window
        )
        val week = ProgressLogic.lastSevenDays(sessions, today)
        assertEquals(7, week.size)
        assertEquals(monday, week.first().epochDay)
        assertEquals(today, week.last().epochDay)
        assertEquals(180, week[0].seconds)
        assertEquals(0, week[2].seconds)
        assertEquals(180, week[6].seconds)
        assertEquals(3f, week[0].minutes, 0.001f)
    }

    @Test
    fun lastFourWeeks_mondayStart_currentWeekPartial() {
        val today = monday + 2 // Wednesday of current week
        val sessions = listOf(
            session(monday - 21, durationSec = 60),  // 3 weeks ago, Monday
            session(monday - 7, durationSec = 120),  // last week, Monday
            session(monday - 1, durationSec = 999),  // last week, Sunday
            session(monday, durationSec = 180),      // this week
            session(monday + 5, durationSec = 999),  // future: not counted
        )
        val weeks = ProgressLogic.lastFourWeeks(sessions, today)
        assertEquals(4, weeks.size)
        assertEquals(monday - 21, weeks[0].startEpochDay)
        assertEquals(monday, weeks[3].startEpochDay)
        assertEquals(60, weeks[0].seconds)
        assertEquals(0, weeks[1].seconds)
        assertEquals(120 + 999, weeks[2].seconds)
        assertEquals(180, weeks[3].seconds)
    }

    // ---- Calendar ----------------------------------------------------------

    @Test
    fun dayStates_precedenceAndTodayPending() {
        val today = monday + 6
        val sessions = listOf(session(monday), session(today))
        val states = ProgressLogic.dayStates(
            fromEpochDay = monday,
            toEpochDay = today + 1,
            todayEpochDay = today,
            sessions = sessions,
            restDays = setOf(monday + 1),
            freezeDays = setOf(monday + 2),
        )
        assertEquals(ProgressLogic.DayState.TRAINED, states[monday])
        assertEquals(ProgressLogic.DayState.REST, states[monday + 1])
        assertEquals(ProgressLogic.DayState.FREEZE, states[monday + 2])
        assertEquals(ProgressLogic.DayState.MISSED, states[monday + 3])
        // Trained today reads TRAINED, not TODAY.
        assertEquals(ProgressLogic.DayState.TRAINED, states[today])
        assertEquals(ProgressLogic.DayState.FUTURE, states[today + 1])
    }

    @Test
    fun dayState_untrainedToday_isTodayNotMissed() {
        val today = monday + 3
        assertEquals(
            ProgressLogic.DayState.TODAY,
            ProgressLogic.dayState(today, today, emptyList(), emptySet(), emptySet()),
        )
    }

    // ---- Badges ------------------------------------------------------------

    @Test
    fun badges_fromRealData_earnedAndProgress() {
        val sessions = (0 until 12).map { session(monday + it) }
        val tests = listOf(PelvicTestRecord(epochDay = monday, longestHoldSec = 6, reps = 5))
        val badges = ProgressLogic.badges(
            profile = Profile(level = 1),
            sessions = sessions,
            tests = tests,
            streak = StreakState(currentStreak = 4, longestStreak = 7),
        ).associateBy { it.id }

        assertTrue(badges.getValue("first_session").earned)
        // Longest streak counts even if current is shorter.
        assertTrue(badges.getValue("week_consistent").earned)
        assertFalse(badges.getValue("level_2").earned)
        assertEquals(1, badges.getValue("level_2").progress)
        assertEquals(2, badges.getValue("level_2").target)
        assertEquals(1, badges.getValue("pelvic_tester").progress)
        assertEquals(12, badges.getValue("habit_30").progress)
        assertFalse(badges.getValue("comeback").earned)
    }

    @Test
    fun badges_comebackEarnedAfterGapAndReturn() {
        val sessions = listOf(session(monday), session(monday + 5))
        val badges = ProgressLogic.badges(
            Profile(), sessions, emptyList(), StreakState(),
        ).associateBy { it.id }
        assertTrue(badges.getValue("comeback").earned)
        // Two missed days (trained Mon, back Thu) is a comeback,
        // aligned with the comeback-screen trigger; one miss is not.
        assertTrue(
            ProgressLogic.hasComeback(listOf(session(monday), session(monday + 3))),
        )
        assertFalse(
            ProgressLogic.hasComeback(listOf(session(monday), session(monday + 2))),
        )
    }

    // ---- Challenges --------------------------------------------------------

    @Test
    fun challengeProgress_notJoined() {
        val progress = ProgressLogic.challengeProgress(10, null, monday)
        assertFalse(progress.joined)
        assertEquals(0, progress.dayNumber)
        assertFalse(progress.completed)
    }

    @Test
    fun challengeProgress_dayNumberCheckinsAndToday() {
        val state = ChallengeState(
            challengeId = "sleep",
            joinedEpochDay = monday,
            checkinDays = setOf(monday, monday + 1, monday + 3, monday - 5),
        )
        val progress = ProgressLogic.challengeProgress(10, state, monday + 3)
        assertTrue(progress.joined)
        assertEquals(4, progress.dayNumber)
        // Check-in before joining does not count (no back-filling).
        assertEquals(3, progress.checkinsDone)
        assertTrue(progress.checkedInToday)
        assertFalse(progress.completed)
        assertFalse(progress.ended)
    }

    @Test
    fun challengeProgress_completedAndEnded() {
        val done = ChallengeState(
            challengeId = "x",
            joinedEpochDay = monday,
            checkinDays = (0 until 3).map { monday + it }.toSet(),
        )
        assertTrue(ProgressLogic.challengeProgress(3, done, monday + 2).completed)

        val short = ChallengeState(
            challengeId = "x",
            joinedEpochDay = monday,
            checkinDays = setOf(monday),
        )
        val ended = ProgressLogic.challengeProgress(3, short, monday + 5)
        assertTrue(ended.ended)
        assertFalse(ended.completed)
        assertEquals(3, ended.dayNumber) // clamped to window
    }

    // ---- Knowledge ---------------------------------------------------------

    @Test
    fun knowledgeScore_countsCorrectOnly() {
        val questions = listOf(
            KnowledgeItem("q1", listOf("a", "b"), correctIndex = 0, feedback = "f"),
            KnowledgeItem("q2", listOf("a", "b"), correctIndex = 1, feedback = "f"),
            KnowledgeItem("q3", listOf("a", "b"), correctIndex = 1, feedback = "f"),
        )
        assertEquals(2, ProgressLogic.knowledgeScore(questions, listOf(0, 1, null)))
        assertEquals(0, ProgressLogic.knowledgeScore(questions, emptyList()))
    }

    @Test
    fun bestKnowledgeAttempt_highestScore() {
        val attempts = listOf(
            KnowledgeAttempt(epochDay = monday, score = 5, total = 8),
            KnowledgeAttempt(epochDay = monday + 7, score = 6, total = 8),
            KnowledgeAttempt(epochDay = monday + 14, score = 4, total = 8),
        )
        assertEquals(6, ProgressLogic.bestKnowledgeAttempt(attempts)?.score)
        assertNull(ProgressLogic.bestKnowledgeAttempt(emptyList()))
    }

    // ---- Comeback & goal check-in ------------------------------------------

    @Test
    fun comeback_triggersAtStreakBreakNotThreeDays() {
        assertNull(ProgressLogic.comeback(emptyList(), monday))
        // A single session then away: no real streak broke (longest 1).
        assertNull(ProgressLogic.comeback(listOf(session(monday)), monday + 4))
        // Incomplete sessions do not count as training.
        assertNull(
            ProgressLogic.comeback(
                listOf(session(monday, completed = false)), monday + 10,
            ),
        )
        val history = listOf(session(monday), session(monday + 1), session(monday + 2))
        // One miss, today pending: weekly freeze still covers it.
        assertNull(ProgressLogic.comeback(history, emptySet(), monday + 4))
        // Two misses: streak broken, comeback shows.
        val info = ProgressLogic.comeback(history, emptySet(), monday + 5)
        assertEquals(3, info?.daysAway)
        assertEquals(2, info?.missedDays)
        assertEquals(monday + 2, info?.lastTrainedEpochDay)
        assertEquals(3, info?.longestStreak)
        // Dismissal for this break suppresses it (persisted via Profile).
        assertNull(
            ProgressLogic.comeback(
                history, emptySet(), monday + 6,
                dismissedForEpochDay = monday + 2,
            ),
        )
        // Planned rest never triggers a comeback.
        assertNull(
            ProgressLogic.comeback(
                history, setOf(monday + 3, monday + 4), monday + 5,
            ),
        )
    }

    @Test
    fun goalCheckinDue_neverDoneOrFourteenDays() {
        assertTrue(ProgressLogic.goalCheckinDue(emptyList(), monday))
        val checkin = GoalCheckin(epochDay = monday, control = 3, confidence = 3, urinary = 3)
        assertFalse(ProgressLogic.goalCheckinDue(listOf(checkin), monday + 13))
        assertTrue(ProgressLogic.goalCheckinDue(listOf(checkin), monday + 14))
    }

    // ---- Weekly review -----------------------------------------------------

    @Test
    fun weeklyReview_aggregatesWeekAndPrevious() {
        val today = monday + 4 // Friday
        val sessions = listOf(
            session(monday - 7, durationSec = 600, longestHoldSec = 5),
            session(monday, durationSec = 180, longestHoldSec = 6),
            session(monday + 1, durationSec = 180),
            session(monday + 1, durationSec = 60),
            session(monday + 3, durationSec = 999, completed = false),
        )
        val tests = listOf(
            PelvicTestRecord(epochDay = monday + 2, longestHoldSec = 8, reps = 4),
        )
        val review = ProgressLogic.weeklyReview(
            sessions = sessions,
            tests = tests,
            streak = StreakState(currentStreak = 3),
            restDays = setOf(monday + 2, monday - 3),
            todayEpochDay = today,
        )
        assertEquals(monday, review.weekStartEpochDay)
        assertEquals(2, review.trainedDays)
        assertEquals(3, review.sessionsDone)
        assertEquals(7, review.minutes) // (180+180+60)/60
        assertEquals(10, review.previousWeekMinutes)
        assertEquals(8, review.bestHoldSec)
        assertEquals(5, review.previousBestHoldSec)
        assertEquals(1, review.plannedRestDays)
        assertEquals(3, review.currentStreak)
        assertTrue(review.insight.isNotBlank())
    }

    @Test
    fun weeklyReview_emptyHistory_honestInsight() {
        val review = ProgressLogic.weeklyReview(
            emptyList(), emptyList(), StreakState(), emptySet(), monday,
        )
        assertEquals(0, review.trainedDays)
        assertTrue(review.insight.contains("first"))
    }

    // ---- Badges: long horizon & pelvic weeks --------------------------------

    @Test
    fun badges_longHorizonLadder() {
        val sessions = (0 until 100).map { session(monday + it) }
        val badges = ProgressLogic.badges(
            profile = Profile(level = 5),
            sessions = sessions,
            tests = emptyList(),
            streak = StreakState(currentStreak = 60, longestStreak = 60),
        ).associateBy { it.id }
        assertTrue(badges.getValue("sessions_60").earned)
        assertTrue(badges.getValue("sessions_100").earned)
        assertTrue(badges.getValue("level_4").earned)
        assertTrue(badges.getValue("level_5").earned)
        assertTrue(badges.getValue("streak_30").earned)
        assertTrue(badges.getValue("streak_60").earned)
        assertTrue(badges.getValue("consistent_14").earned)
        // 100 sessions on 100 distinct days also clears 90 trained days.
        assertTrue(badges.getValue("trained_days_90").earned)
        assertEquals(14, badges.size)
    }

    @Test
    fun badges_pelvicTesterCountsDistinctWeeksNotTests() {
        val sameWeek = (0 until 4).map {
            PelvicTestRecord(epochDay = monday + it, longestHoldSec = 6, reps = 5)
        }
        assertEquals(1, ProgressLogic.pelvicTestWeeks(sameWeek))
        val fourWeeks = (0 until 4).map {
            PelvicTestRecord(epochDay = monday + it * 7L, longestHoldSec = 6, reps = 5)
        }
        assertEquals(4, ProgressLogic.pelvicTestWeeks(fourWeeks))
        val farmed = ProgressLogic.badges(
            Profile(), emptyList(), sameWeek, StreakState(),
        ).associateBy { it.id }
        assertFalse(farmed.getValue("pelvic_tester").earned)
        assertEquals(1, farmed.getValue("pelvic_tester").progress)
    }

    // ---- Challenges: 80% bar, uncheck, rejoin/archive, D8 --------------------

    @Test
    fun challengeProgress_eightyPercentCompletes() {
        assertEquals(6, ProgressLogic.challengeRequiredCheckins(7))
        assertEquals(8, ProgressLogic.challengeRequiredCheckins(10))
        assertEquals(3, ProgressLogic.challengeRequiredCheckins(3))
        // 6 of 7 check-ins, window over: complete.
        val sixOfSeven = ChallengeState(
            challengeId = "x",
            joinedEpochDay = monday,
            checkinDays = (0 until 6).map { monday + it }.toSet(),
        )
        val done = ProgressLogic.challengeProgress(7, sixOfSeven, monday + 7)
        assertTrue(done.completed)
        assertFalse(done.ended)
        assertTrue(done.canRejoin)
        // 5 of 7: ended short, neutral.
        val fiveOfSeven = sixOfSeven.copy(
            checkinDays = (0 until 5).map { monday + it }.toSet(),
        )
        val short = ProgressLogic.challengeProgress(7, fiveOfSeven, monday + 7)
        assertFalse(short.completed)
        assertTrue(short.ended)
        // Bar met mid-window: secured, but not declared complete yet.
        val midWindow = ProgressLogic.challengeProgress(7, sixOfSeven, monday + 5)
        assertTrue(midWindow.completionThresholdMet)
        assertFalse(midWindow.completed)
    }

    @Test
    fun challengeCheckin_uncheckTodayOnly() {
        val state = ChallengeState(
            challengeId = "x",
            joinedEpochDay = monday,
            checkinDays = setOf(monday, monday + 1),
        )
        // Undo today's check-in.
        val undone = ProgressLogic.toggleChallengeCheckin(state, 7, monday + 1)
        assertEquals(setOf(monday), undone?.checkinDays)
        // Toggle back on.
        val redone = ProgressLogic.toggleChallengeCheckin(undone, 7, monday + 1)
        assertEquals(setOf(monday, monday + 1), redone?.checkinDays)
        // Past days cannot be unchecked or back-filled; future neither.
        assertEquals(
            state,
            ProgressLogic.toggleChallengeCheckin(state, 7, monday + 9),
        )
        val progress = ProgressLogic.challengeProgress(7, state, monday + 1)
        assertTrue(progress.canUncheckToday)
        assertFalse(progress.canCheckInToday)
    }

    @Test
    fun challenge_leaveArchivesAndRejoinStartsFresh() {
        val active = ChallengeState(
            challengeId = "x",
            joinedEpochDay = monday,
            checkinDays = setOf(monday, monday + 1),
        )
        val left = ProgressLogic.leaveChallenge(active, monday + 2)!!
        assertNull(left.joinedEpochDay)
        assertTrue(left.checkinDays.isEmpty())
        assertEquals(1, left.archivedRuns.size)
        assertEquals(setOf(monday, monday + 1), left.archivedRuns[0].checkinDays)

        val rejoined = ProgressLogic.joinChallenge(left, "x", 7, monday + 10)
        assertEquals(monday + 10, rejoined.joinedEpochDay)
        assertTrue(rejoined.checkinDays.isEmpty())
        assertEquals(1, rejoined.archivedRuns.size)
        assertEquals(2, ProgressLogic.challengeHistory(rejoined).size)
    }

    @Test
    fun challenge_rejoinAfterCompleteArchivesRun() {
        val completed = ChallengeState(
            challengeId = "x",
            joinedEpochDay = monday,
            checkinDays = (0 until 7).map { monday + it }.toSet(),
        )
        val rejoined = ProgressLogic.joinChallenge(completed, "x", 7, monday + 20)
        assertEquals(monday + 20, rejoined.joinedEpochDay)
        assertEquals(1, rejoined.archivedRuns.size)
        val progress = ProgressLogic.challengeProgress(7, rejoined, monday + 20)
        assertEquals(1, progress.timesCompleted)
        // Joining while a run is active never wipes it.
        val active = ChallengeState(
            challengeId = "x",
            joinedEpochDay = monday,
            checkinDays = setOf(monday),
        )
        assertEquals(
            active,
            ProgressLogic.joinChallenge(active, "x", 7, monday + 1),
        )
    }

    @Test
    fun challengeUnlock_day8Gate() {
        // No training yet: locked, journey day 0.
        val fresh = ProgressLogic.challengeUnlock(emptyList(), monday)
        assertFalse(fresh.unlocked)
        assertEquals(0, fresh.journeyDay)
        // Day 7 still locked, day 8 unlocked.
        val history = listOf(session(monday))
        assertFalse(ProgressLogic.challengeUnlock(history, monday + 6).unlocked)
        val day8 = ProgressLogic.challengeUnlock(history, monday + 7)
        assertTrue(day8.unlocked)
        assertEquals(8, day8.journeyDay)
        // Already joined before the gate: never locked out.
        val joined = ChallengeState(challengeId = "x", joinedEpochDay = monday)
        assertTrue(
            ProgressLogic.challengeUnlock(history, monday + 1, listOf(joined)).unlocked,
        )
    }

    // ---- Knowledge: pass bar & group model ------------------------------------

    @Test
    fun knowledge_passMarkSevenOfEight_shameFreeRetry() {
        assertEquals(7, ProgressLogic.knowledgePassMark(8))
        assertTrue(ProgressLogic.knowledgeResult(7, 8).passed)
        assertTrue(ProgressLogic.knowledgeResult(8, 8).passed)
        val nearMiss = ProgressLogic.knowledgeResult(6, 8)
        assertFalse(nearMiss.passed)
        assertTrue(nearMiss.nextStep.contains("no penalty"))
        assertTrue(nearMiss.headline.contains("not quite"))
        assertFalse(ProgressLogic.knowledgeResult(4, 8).passed)
    }

    @Test
    fun knowledgeGroupRef_labelAndParse() {
        assertEquals("F1-L1", ProgressLogic.currentKnowledgeGroup.label)
        assertEquals(
            ProgressLogic.KnowledgeGroupRef("F1", 1),
            ProgressLogic.parseKnowledgeGroup("F1-L1"),
        )
        assertEquals(
            ProgressLogic.KnowledgeGroupRef("F2", 3),
            ProgressLogic.parseKnowledgeGroup("f2-L3"),
        )
        assertNull(ProgressLogic.parseKnowledgeGroup("nonsense"))
    }
}
