package com.imkks.menshealth

import com.imkks.menshealth.domain.Difficulty
import com.imkks.menshealth.domain.PelvicTestRecord
import com.imkks.menshealth.domain.PlanEngine
import com.imkks.menshealth.domain.Profile
import com.imkks.menshealth.domain.SessionRecord
import com.imkks.menshealth.domain.SessionType
import com.imkks.menshealth.domain.StreakState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PlanEngineTest {

    // 2026-12-21 is a Monday.
    private val monday: Long = LocalDate.of(2026, 12, 21).toEpochDay()

    private var nextId = 1L

    private fun session(
        epochDay: Long,
        completed: Boolean = true,
        difficulty: Difficulty? = Difficulty.RIGHT,
        type: SessionType = SessionType.KEGEL,
        squeezes: Int = 12,
        longestHoldSec: Int = 4,
    ) = SessionRecord(
        id = nextId++,
        epochDay = epochDay,
        type = type,
        level = 1,
        squeezes = squeezes,
        longestHoldSec = longestHoldSec,
        durationSec = 96,
        completed = completed,
        difficulty = difficulty,
    )

    /** Completed sessions on each of [days] (offsets from [monday]). */
    private fun trainedOn(vararg dayOffsets: Long): List<SessionRecord> =
        dayOffsets.map { session(monday + it) }

    // ---- Prescription table -------------------------------------------------

    @Test
    fun prescriptions_fiveLevelsProgressive_week1Easy() {
        val all = PlanEngine.prescriptions
        assertEquals(5, all.size)
        assertEquals(listOf(1, 2, 3, 4, 5), all.map { it.level })
        assertEquals(
            listOf("Foundation", "Building", "Strength", "Endurance", "Mastery"),
            all.map { it.name },
        )
        val l1 = all[0]
        assertEquals(4, l1.holdSec)
        assertEquals(4, l1.relaxSec)
        assertEquals(12, l1.reps)
        assertEquals(1, l1.sets)
        assertEquals(0, l1.quickFlicks)
        assertEquals(96, l1.durationSec)
        // Hold time and total duration ramp monotonically.
        assertTrue(all.zipWithNext().all { (a, b) -> b.holdSec > a.holdSec })
        assertTrue(all.zipWithNext().all { (a, b) -> b.durationSec > a.durationSec })
    }

    @Test
    fun prescriptionFor_noHistory_returnsBase_andClampsLevel() {
        assertEquals(PlanEngine.prescriptions[0], PlanEngine.prescriptionFor(1, emptyList(), monday))
        assertEquals(PlanEngine.prescriptions[0], PlanEngine.prescriptionFor(0, emptyList(), monday))
        assertEquals(PlanEngine.prescriptions[4], PlanEngine.prescriptionFor(9, emptyList(), monday))
    }

    // ---- Adaptation ---------------------------------------------------------

    @Test
    fun prescriptionFor_threeEasy_stepsHoldUp() {
        val recent = listOf(
            session(monday, difficulty = Difficulty.EASY),
            session(monday + 1, difficulty = Difficulty.EASY),
            session(monday + 2, difficulty = Difficulty.EASY),
        )
        val p = PlanEngine.prescriptionFor(1, recent, monday + 3)
        assertEquals(5, p.holdSec) // base 4 + 1
        assertEquals(12, p.reps)
    }

    @Test
    fun prescriptionFor_twoEasy_noChange() {
        val recent = listOf(
            session(monday, difficulty = Difficulty.EASY),
            session(monday + 1, difficulty = Difficulty.EASY),
        )
        assertEquals(4, PlanEngine.prescriptionFor(1, recent, monday + 2).holdSec)
    }

    @Test
    fun prescriptionFor_lastHard_stepsHoldDown() {
        val recent = listOf(
            session(monday, difficulty = Difficulty.EASY),
            session(monday + 1, difficulty = Difficulty.HARD),
        )
        assertEquals(3, PlanEngine.prescriptionFor(1, recent, monday + 2).holdSec)
    }

    @Test
    fun prescriptionFor_lastIncomplete_stepsHoldDown() {
        val recent = listOf(session(monday, completed = false, difficulty = null))
        assertEquals(3, PlanEngine.prescriptionFor(1, recent, monday + 1).holdSec)
    }

    @Test
    fun prescriptionFor_reEntryAfterGap_gentlerRepsAndHold() {
        val recent = listOf(session(monday))
        // 3 days later: re-entry. reps 12 * 0.6 = 7.2 -> 7, hold 4 -> 3.
        val p = PlanEngine.prescriptionFor(1, recent, monday + 3)
        assertEquals(7, p.reps)
        assertEquals(3, p.holdSec)
        // 2 days later is not a re-entry.
        assertEquals(12, PlanEngine.prescriptionFor(1, recent, monday + 2).reps)
    }

    @Test
    fun prescriptionFor_reEntry_minRepsFloor() {
        // Level 5: reps 8 * 0.6 = 4.8 -> 5, floored to 6; hold 10 -> 9.
        // Sets drop 3 -> 2 and flicks halve 12 -> 6 (was: sets kept).
        val recent = listOf(session(monday))
        val p = PlanEngine.prescriptionFor(5, recent, monday + 5)
        assertEquals(6, p.reps)
        assertEquals(9, p.holdSec)
        assertEquals(2, p.sets)
        assertEquals(6, p.quickFlicks)
    }

    @Test
    fun prescriptionFor_reEntry_level3DropsToOneSet() {
        val p = PlanEngine.prescriptionFor(3, listOf(session(monday)), monday + 4)
        assertEquals(1, p.sets)
        assertEquals(6, p.reps)
        assertEquals(5, p.holdSec)
        assertEquals(4, p.quickFlicks)
    }

    @Test
    fun prescriptionFor_breathingDoesNotDriveAdaptation() {
        val recent = listOf(
            session(monday, type = SessionType.BREATHING, difficulty = Difficulty.HARD),
        )
        assertEquals(PlanEngine.prescriptions[0], PlanEngine.prescriptionFor(1, recent, monday + 1))
    }

    // ---- Daily plan ---------------------------------------------------------

    @Test
    fun dailyPlan_countsDoneAndPlanned() {
        val profile = Profile(level = 1, sessionsPerDay = 2)
        val sessions = listOf(
            session(monday), // kegel done today
            session(monday, type = SessionType.BREATHING), // not a planned kegel session
            session(monday - 1),
        )
        val plan = PlanEngine.dailyPlan(profile, sessions, emptySet(), monday)
        assertEquals(2, plan.sessionsPlanned)
        assertEquals(1, plan.sessionsDone)
        assertFalse(plan.isRestDay)
        assertFalse(plan.isReEntry)
    }

    @Test
    fun dailyPlan_restDay_plansZeroSessions() {
        val plan = PlanEngine.dailyPlan(Profile(), trainedOn(-1), setOf(monday), monday)
        assertTrue(plan.isRestDay)
        assertEquals(0, plan.sessionsPlanned)
        assertTrue(plan.note.contains("rest", ignoreCase = true))
    }

    @Test
    fun dailyPlan_reEntry_flagAndNote() {
        val plan = PlanEngine.dailyPlan(Profile(), trainedOn(-4), emptySet(), monday)
        assertTrue(plan.isReEntry)
        assertTrue(plan.note.contains("Welcome back"))
    }

    @Test
    fun dailyPlan_easyStepUp_noteExplains() {
        val recent = listOf(
            session(monday - 3, difficulty = Difficulty.EASY),
            session(monday - 2, difficulty = Difficulty.EASY),
            session(monday - 1, difficulty = Difficulty.EASY),
        )
        val plan = PlanEngine.dailyPlan(Profile(level = 1), recent, emptySet(), monday)
        assertEquals(5, plan.prescription.holdSec)
        assertTrue(plan.note.contains("easy", ignoreCase = true))
    }

    // ---- Streaks & freezes ----------------------------------------------------

    @Test
    fun streak_empty_isZero_butWeeklyFreezeGrantedFromDayOne() {
        val s = PlanEngine.streakState(emptyList(), emptySet(), monday)
        assertEquals(0, s.currentStreak)
        assertEquals(0, s.longestStreak)
        // Week-1 protection: this week's free freeze exists before the
        // first session (original mechanic), nothing banked yet.
        assertTrue(s.weeklyFreezeAvailable)
        assertEquals(0, s.bankedFreezes)
        assertEquals(1, s.freezesAvailable)
    }

    @Test
    fun streak_consecutiveDays_endingTodayAndYesterday() {
        val sessions = trainedOn(0, 1, 2)
        assertEquals(3, PlanEngine.streakState(sessions, emptySet(), monday + 2).currentStreak)
        // Today still pending: streak stands.
        assertEquals(3, PlanEngine.streakState(sessions, emptySet(), monday + 3).currentStreak)
    }

    @Test
    fun streak_singleMissInWeekOne_coveredByWeeklyFreeze() {
        val sessions = trainedOn(0, 1, 2)
        // Missed monday+3, today monday+4 pending: the week-1 free
        // freeze covers the single miss even though nothing is banked.
        val s = PlanEngine.streakState(sessions, emptySet(), monday + 4)
        assertEquals(4, s.currentStreak)
        assertEquals(setOf(monday + 3), s.weeklyFreezeUsedDays)
        assertFalse(s.weeklyFreezeAvailable)
        assertEquals(0, s.bankedFreezes)
    }

    @Test
    fun streak_twoMissedDays_breaksAndWastesNoFreeze() {
        val sessions = trainedOn(0, 1, 2)
        // Missed monday+3 and monday+4, today monday+5 pending.
        val s = PlanEngine.streakState(sessions, emptySet(), monday + 5)
        assertEquals(0, s.currentStreak)
        assertEquals(3, s.longestStreak)
        assertTrue(s.freezesUsedDays.isEmpty())
        assertTrue(s.weeklyFreezeAvailable)
    }

    @Test
    fun streak_freezeEarnedEvery7Days_cappedAt2() {
        val seven = PlanEngine.streakState(trainedOn(0, 1, 2, 3, 4, 5, 6), emptySet(), monday + 6)
        assertEquals(7, seven.currentStreak)
        assertEquals(1, seven.bankedFreezes) // earned
        assertTrue(seven.weeklyFreezeAvailable) // plus this week's free freeze
        assertEquals(2, seven.freezesAvailable)

        val twentyOne = PlanEngine.streakState(
            (0L..20L).map { session(monday + it) }, emptySet(), monday + 20,
        )
        assertEquals(21, twentyOne.currentStreak)
        assertEquals(2, twentyOne.bankedFreezes) // capped, third earn wasted
        assertEquals(3, twentyOne.freezesAvailable) // 2 banked + weekly
    }

    @Test
    fun streak_freezeAutoAppliesToSingleMissedDay_weeklySpentBeforeBanked() {
        // Train 7 days (earn a banked freeze), miss day 7 (Monday of
        // week 2), train day 8 = today. The new week's free freeze is
        // spent first; the banked freeze is kept.
        val sessions = trainedOn(0, 1, 2, 3, 4, 5, 6, 8)
        val s = PlanEngine.streakState(sessions, emptySet(), monday + 8)
        assertEquals(setOf(monday + 7), s.freezesUsedDays)
        assertEquals(setOf(monday + 7), s.weeklyFreezeUsedDays)
        assertTrue(s.bankedFreezeUsedDays.isEmpty())
        assertEquals(1, s.bankedFreezes)
        assertFalse(s.weeklyFreezeAvailable)
        assertEquals(1, s.freezesAvailable)
        assertEquals(9, s.currentStreak) // freeze day counts in streak length
        assertEquals(9, s.longestStreak)
    }

    @Test
    fun streak_freezeNotWastedOnLongerBreak() {
        // Train 7, miss 2 days, train again: streak restarts, freeze kept.
        val sessions = trainedOn(0, 1, 2, 3, 4, 5, 6, 9)
        val s = PlanEngine.streakState(sessions, emptySet(), monday + 9)
        assertTrue(s.freezesUsedDays.isEmpty())
        assertEquals(1, s.bankedFreezes)
        assertTrue(s.weeklyFreezeAvailable)
        assertEquals(2, s.freezesAvailable)
        assertEquals(1, s.currentStreak)
        assertEquals(7, s.longestStreak)
    }

    @Test
    fun streak_freezeCoversYesterdayWhileTodayPending() {
        val sessions = trainedOn(0, 1, 2, 3, 4, 5, 6)
        // Missed monday+7, today monday+8 pending: freeze holds the streak.
        val pending = PlanEngine.streakState(sessions, emptySet(), monday + 8)
        assertEquals(setOf(monday + 7), pending.weeklyFreezeUsedDays)
        assertEquals(8, pending.currentStreak)
        // If monday+8 is also missed, the break is real and no freeze
        // (never actually needed for a *single* miss) is consumed.
        val broken = PlanEngine.streakState(sessions, emptySet(), monday + 9)
        assertEquals(0, broken.currentStreak)
        assertTrue(broken.freezesUsedDays.isEmpty())
        assertEquals(1, broken.bankedFreezes)
        assertTrue(broken.weeklyFreezeAvailable)
        assertEquals(2, broken.freezesAvailable)
    }

    @Test
    fun streak_restDayIsStreakSafeAndEarnsFreeze() {
        val sessions = trainedOn(0, 1, 3)
        val s = PlanEngine.streakState(sessions, setOf(monday + 2), monday + 3)
        assertEquals(4, s.currentStreak)

        // 6 trained + 1 rest = 7 consecutive adherent days -> freeze earned.
        val earned = PlanEngine.streakState(
            trainedOn(0, 1, 2, 3, 4, 5), setOf(monday + 6), monday + 6,
        )
        assertEquals(7, earned.currentStreak)
        assertEquals(1, earned.bankedFreezes)
        assertEquals(2, earned.freezesAvailable) // banked + weekly
    }

    @Test
    fun streak_restBeforeFirstTrainingDoesNotStartStreak() {
        val s = PlanEngine.streakState(trainedOn(0), setOf(monday - 3, monday - 2), monday)
        assertEquals(1, s.currentStreak)
        assertEquals(1, s.longestStreak)
    }

    @Test
    fun streak_longestSurvivesBreak_anyTypeCounts_futureIgnored() {
        val sessions = trainedOn(0, 1, 2, 3, 4) +
            listOf(
                session(monday + 7, type = SessionType.BREATHING),
                session(monday + 8),
                session(monday + 30), // future: ignored
            )
        val s = PlanEngine.streakState(sessions, emptySet(), monday + 8)
        assertEquals(5, s.longestStreak)
        assertEquals(2, s.currentStreak)
        assertFalse((monday + 30) in s.trainedDays)
    }

    @Test
    fun streak_incompleteSessionDoesNotCountAsTrained() {
        val sessions = listOf(session(monday, completed = false, difficulty = null))
        assertEquals(0, PlanEngine.streakState(sessions, emptySet(), monday).currentStreak)
    }

    // ---- Strength score -------------------------------------------------------

    @Test
    fun strength_noData_onlyLevelBaseline() {
        val score = PlanEngine.strengthScore(Profile(level = 1), emptyList(), emptyList())
        assertEquals(5, score.score) // level 1 of 5 -> 5 of 25 level points
        assertTrue(score.explanation.contains("Level 1 of 5"))
        assertTrue(score.explanation.contains("0 trained days"))
    }

    @Test
    fun strength_maxedData_is100() {
        // 60 completed sessions across 28 trained days, best hold 20s, level 5.
        val sessions = (0 until 60).map { i ->
            session(monday + (i % 28), longestHoldSec = 20)
        }
        val tests = listOf(PelvicTestRecord(epochDay = monday, longestHoldSec = 20, reps = 10))
        val score = PlanEngine.strengthScore(Profile(level = 5), sessions, tests)
        assertEquals(100, score.score)
    }

    @Test
    fun strength_deterministicAndMovesOnlyWithRealData() {
        val profile = Profile(level = 2)
        val sessions = trainedOn(0, 1, 2)
        val a = PlanEngine.strengthScore(profile, sessions, emptyList())
        val b = PlanEngine.strengthScore(profile, sessions, emptyList())
        assertEquals(a, b)
        val more = PlanEngine.strengthScore(profile, sessions + trainedOn(3, 4, 5, 6), emptyList())
        assertTrue(more.score > a.score)
        assertTrue(a.explanation.contains("pts"))
    }

    // ---- Completion sentence --------------------------------------------------

    @Test
    fun completionSentence_longestHoldYet() {
        val prior = listOf(session(monday - 1, longestHoldSec = 5))
        val record = session(monday, squeezes = 17, longestHoldSec = 8)
        val sentence = PlanEngine.completionSentence(
            record, prior + record, StreakState(currentStreak = 7),
        )
        assertEquals("Day 7 — 17 squeezes, your longest hold yet at 8 seconds.", sentence)
    }

    @Test
    fun completionSentence_notBest_reportsTotalSessions() {
        val prior = listOf(
            session(monday - 2, longestHoldSec = 9),
            session(monday - 1, longestHoldSec = 6),
        )
        val record = session(monday, squeezes = 12, longestHoldSec = 6)
        // Record not yet in the list: still counted in the total.
        val sentence = PlanEngine.completionSentence(
            record, prior, StreakState(currentStreak = 3),
        )
        assertEquals("Day 3 — 12 squeezes. That's 3 completed sessions.", sentence)
    }

    @Test
    fun completionSentence_incomplete_isHonest() {
        val record = session(monday, completed = false, squeezes = 5, difficulty = null)
        val sentence = PlanEngine.completionSentence(
            record, emptyList(), StreakState(currentStreak = 2),
        )
        assertEquals("Day 2 — Session ended early — 5 squeezes still count.", sentence)
    }

    // ---- Week done --------------------------------------------------------------

    @Test
    fun weekDone_countsTrainedDaysMonToSun() {
        val wednesday = monday + 2
        val sessions = listOf(
            session(monday - 1), // previous Sunday: excluded
            session(monday),
            session(monday), // same day twice: counts once
            session(monday + 1, type = SessionType.BREATHING), // any type counts
            session(wednesday, completed = false, difficulty = null), // incomplete: no
        )
        assertEquals(2, PlanEngine.weekDone(sessions, wednesday))
        // On Sunday the whole week is visible.
        assertEquals(3, PlanEngine.weekDone(sessions + session(monday + 6), monday + 6))
        // Next Monday starts a fresh week.
        assertEquals(0, PlanEngine.weekDone(sessions, monday + 7))
    }

    // ---- Weekly freeze: boundaries, interaction, no double-spend ------------

    @Test
    fun streak_weeklyFreeze_crossWeekSundayMissSpendsOldWeek() {
        // Train Mon..Sat, miss Sunday, train Monday (today). Sunday's
        // miss spends week 1's freeze; week 2's freeze is still fresh.
        val sessions = trainedOn(0, 1, 2, 3, 4, 5, 7)
        val s = PlanEngine.streakState(sessions, emptySet(), monday + 7)
        assertEquals(setOf(monday + 6), s.weeklyFreezeUsedDays)
        assertEquals(8, s.currentStreak)
        assertTrue(s.weeklyFreezeAvailable)
    }

    @Test
    fun streak_weeklyFreeze_mondayMissSpendsNewWeek() {
        // Train Mon..Sun, miss Monday week 2, train Tuesday.
        val sessions = trainedOn(0, 1, 2, 3, 4, 5, 6, 8)
        val s = PlanEngine.streakState(sessions, emptySet(), monday + 8)
        assertEquals(setOf(monday + 7), s.weeklyFreezeUsedDays)
        assertFalse(s.weeklyFreezeAvailable)
        assertEquals(9, s.currentStreak)
    }

    @Test
    fun streak_weeklyFreeze_secondSingleMissSameWeek_breaksWithoutBanked() {
        // Week 1: train Mon, miss Tue (weekly freeze), train Wed,
        // miss Thu, train Fri. No banked freeze: second miss breaks.
        // The weekly freeze is spent exactly once — no double-spend.
        val sessions = trainedOn(0, 2, 4)
        val s = PlanEngine.streakState(sessions, emptySet(), monday + 4)
        assertEquals(setOf(monday + 1), s.weeklyFreezeUsedDays)
        assertTrue(s.bankedFreezeUsedDays.isEmpty())
        assertEquals(1, s.currentStreak)
        assertEquals(3, s.longestStreak)
    }

    @Test
    fun streak_bankedFreeze_coversSecondSingleMissSameWeek() {
        // Earn a banked freeze in week 1, then two single misses in
        // week 2: weekly covers the first, banked the second.
        val sessions = trainedOn(0, 1, 2, 3, 4, 5, 6, 8, 10)
        // miss day 7 (Mon wk2, weekly), train 8, miss 9 (banked), train 10
        val s = PlanEngine.streakState(sessions, emptySet(), monday + 10)
        assertEquals(setOf(monday + 7), s.weeklyFreezeUsedDays)
        assertEquals(setOf(monday + 9), s.bankedFreezeUsedDays)
        assertEquals(0, s.bankedFreezes)
        assertEquals(11, s.currentStreak)
    }

    @Test
    fun streak_freezeDay_preservesEarnCounter() {
        // 6 adherent days, freeze-covered miss, 1 more adherent day:
        // the earn counter survives the freeze, so a banked freeze is
        // earned on day 8. (Resetting it would need 7 fresh days.)
        val sessions = trainedOn(0, 1, 2, 3, 4, 5, 7)
        val s = PlanEngine.streakState(sessions, emptySet(), monday + 7)
        assertEquals(setOf(monday + 6), s.weeklyFreezeUsedDays)
        assertEquals(1, s.bankedFreezes)
        assertEquals(8, s.currentStreak)
    }

    @Test
    fun streak_weeklyFreeze_doesNotBankAcrossWeeks() {
        // Train one day in week 1, then daily in week 3 with two
        // single misses: only week 3's freeze exists, unused week-1/2
        // freezes do not accumulate.
        val sessions = trainedOn(0, 14, 16, 18)
        val s = PlanEngine.streakState(sessions, emptySet(), monday + 18)
        assertEquals(setOf(monday + 15), s.weeklyFreezeUsedDays)
        assertEquals(1, s.currentStreak) // second miss (day 17) broke it
        assertFalse(s.weeklyFreezeAvailable)
        assertEquals(0, s.bankedFreezes)
    }

    @Test
    fun freezeSummary_publishesRulesAndBalance() {
        val fresh = PlanEngine.freezeSummary(
            PlanEngine.streakState(emptyList(), emptySet(), monday),
        )
        assertTrue(fresh.contains("Mon–Sun"))
        assertTrue(fresh.contains("from day one"))
        assertTrue(fresh.contains("still available"))
    }

    // ---- Adaptation: prior-day basis, reachable +2, gentled onboarding -------

    @Test
    fun prescriptionFor_sameDaySessionsDoNotRedoseToday() {
        // A hard session today does not shrink today's prescription;
        // it steps down tomorrow.
        val hardToday = listOf(session(monday, difficulty = Difficulty.HARD))
        assertEquals(4, PlanEngine.prescriptionFor(1, hardToday, monday).holdSec)
        assertEquals(3, PlanEngine.prescriptionFor(1, hardToday, monday + 1).holdSec)
        // Third easy session today steps up tomorrow, not today.
        val easy = listOf(
            session(monday - 2, difficulty = Difficulty.EASY),
            session(monday - 1, difficulty = Difficulty.EASY),
            session(monday, difficulty = Difficulty.EASY),
        )
        assertEquals(4, PlanEngine.prescriptionFor(1, easy, monday).holdSec)
        assertEquals(5, PlanEngine.prescriptionFor(1, easy, monday + 1).holdSec)
    }

    @Test
    fun prescriptionFor_sixEasy_reachesPlusTwoCap() {
        val sixEasy = (0L..5L).map { session(monday + it, difficulty = Difficulty.EASY) }
        assertEquals(6, PlanEngine.prescriptionFor(1, sixEasy, monday + 6).holdSec)
        // More easy sessions stay capped at +2.
        val nineEasy = (0L..8L).map { session(monday + it, difficulty = Difficulty.EASY) }
        assertEquals(6, PlanEngine.prescriptionFor(1, nineEasy, monday + 9).holdSec)
        // A non-easy session breaks the trailing run.
        val brokenRun = sixEasy + session(monday + 6, difficulty = Difficulty.RIGHT)
        assertEquals(4, PlanEngine.prescriptionFor(1, brokenRun, monday + 7).holdSec)
    }

    @Test
    fun prescriptionFor_gentledOnboarding_actuallyAppliedThenEnds() {
        val beginner = Profile(level = 1, selfRating = 1, canIsolate = true)
        // First sessions: gentled dose (9 reps, 3s holds), not base.
        val first = PlanEngine.prescriptionFor(beginner, emptyList(), monday)
        assertEquals(9, first.reps)
        assertEquals(3, first.holdSec)
        // After 3 completed sessions the base dose returns.
        val done = trainedOn(-3, -2, -1)
        val after = PlanEngine.prescriptionFor(beginner, done, monday)
        assertEquals(12, after.reps)
        assertEquals(4, after.holdSec)
        // Daily plan note publishes the gentle start.
        val plan = PlanEngine.dailyPlan(beginner, emptyList(), emptySet(), monday)
        assertTrue(plan.note.contains("Gentle start"))
        assertEquals(9, plan.prescription.reps)
    }

    @Test
    fun prescriptionFor_ageBand60Plus_gentledStart() {
        val older = Profile(level = 2, selfRating = 4, canIsolate = true, ageBand = "60+")
        val p = PlanEngine.prescriptionFor(older, emptyList(), monday)
        assertEquals(4, p.holdSec) // L2 base 5 - 1
        assertEquals(9, p.reps)
        // Same profile at 31-45 is not gentled.
        val younger = older.copy(ageBand = "31–45")
        assertEquals(5, PlanEngine.prescriptionFor(younger, emptyList(), monday).holdSec)
        // Onboarding plan agrees and publishes the reason.
        val plan = PlanEngine.onboardingPlan(4, canIsolate = true, ageBand = "60+")
        assertEquals(4, plan.prescription.holdSec)
        assertTrue(plan.reasons.any { it.contains("60+") })
    }

    @Test
    fun sessionDurationLabel_honestMinutesPerLevel() {
        assertEquals("about 1½ min", PlanEngine.sessionDurationLabel(1))
        assertEquals("about 2 min", PlanEngine.sessionDurationLabel(2))
        assertEquals("about 4 min", PlanEngine.sessionDurationLabel(3))
        assertEquals("about 4½ min", PlanEngine.sessionDurationLabel(4))
        assertEquals("about 6½ min", PlanEngine.sessionDurationLabel(5))
        // Daily plan note carries the honest duration, not "~2 min".
        val plan = PlanEngine.dailyPlan(
            Profile(level = 4, selfRating = 4, canIsolate = true),
            emptyList(), emptySet(), monday,
        )
        assertTrue(plan.note.contains("about 4½ min"))
    }

    // ---- TEST streak credit & score delta -------------------------------------

    @Test
    fun pelvicTestSession_creditsStreakButNotAdaptationOrGate() {
        val testRecord = PlanEngine.pelvicTestSessionRecord(monday + 1, level = 1, longestHoldSec = 6)
        assertEquals(SessionType.TEST, testRecord.type)
        assertTrue(PlanEngine.isStreakCrediting(testRecord))
        val sessions = trainedOn(0) + testRecord + trainedOn(2)
        val streak = PlanEngine.streakState(sessions, emptySet(), monday + 2)
        assertEquals(3, streak.currentStreak)
        // TEST does not drive adaptation or count toward the level gate.
        assertEquals(
            PlanEngine.prescriptions[0],
            PlanEngine.prescriptionFor(1, listOf(testRecord), monday + 2),
        )
        val eligibility = PlanEngine.levelUpEligibility(
            Profile(level = 1), sessions, emptyList(), monday + 2,
        )
        assertEquals(2, eligibility.sessionsAtLevel)
    }

    @Test
    fun strengthScoreDelta_realMoveOnly() {
        val profile = Profile(level = 1)
        val record = session(monday, longestHoldSec = 8)
        val delta = PlanEngine.strengthScoreDelta(profile, record, emptyList(), emptyList())
        assertTrue(delta > 0)
        assertTrue(PlanEngine.scoreDeltaSentence(delta)!!.contains("+$delta"))
        assertEquals(null, PlanEngine.scoreDeltaSentence(0))
        // Record already in the list is not double-counted.
        assertEquals(
            delta,
            PlanEngine.strengthScoreDelta(profile, record, listOf(record), emptyList()),
        )
    }
}
