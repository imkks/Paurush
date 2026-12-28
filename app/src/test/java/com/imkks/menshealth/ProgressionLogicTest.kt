package com.imkks.menshealth

import com.imkks.menshealth.content.ArticleItem
import com.imkks.menshealth.content.PodcastItem
import com.imkks.menshealth.content.TipItem
import com.imkks.menshealth.domain.Goal
import com.imkks.menshealth.domain.LibraryLogic
import com.imkks.menshealth.domain.PelvicTestRecord
import com.imkks.menshealth.domain.PlanEngine
import com.imkks.menshealth.domain.Profile
import com.imkks.menshealth.domain.SessionRecord
import com.imkks.menshealth.domain.SessionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Level-up gate, preview-vs-set, onboarding tuning, daily load cap and
 * goal ordering (feature-gap audit: progression, onboarding honesty,
 * overtraining cap). All pure domain logic.
 */
class ProgressionLogicTest {

    private val today: Long = LocalDate.of(2026, 12, 23).toEpochDay()
    private var nextId = 1L

    private fun session(
        epochDay: Long = today - 1,
        level: Int = 1,
        type: SessionType = SessionType.KEGEL,
        completed: Boolean = true,
        durationSec: Int = 96,
        endReason: String? = null,
    ) = SessionRecord(
        id = nextId++,
        epochDay = epochDay,
        type = type,
        level = level,
        squeezes = 12,
        longestHoldSec = 4,
        durationSec = durationSec,
        completed = completed,
        endReason = endReason,
    )

    private fun sessionsAtLevel(count: Int, level: Int = 1): List<SessionRecord> =
        (1..count).map { session(epochDay = today - it, level = level) }

    private fun test(epochDay: Long, holdSec: Int) =
        PelvicTestRecord(id = nextId++, epochDay = epochDay, longestHoldSec = holdSec, reps = 1)

    // ---- Level-up gate ---------------------------------------------------

    @Test
    fun `gate table publishes sessions and next-level hold thresholds`() {
        val table = PlanEngine.levelUpRequirements()
        assertEquals(listOf(1, 2, 3, 4, 5), table.map { it.fromLevel })
        assertEquals(listOf(2, 3, 4, 5, null), table.map { it.toLevel })
        assertEquals(listOf(5, 6, 8, 10, null), table.map { it.testHoldThresholdSec })
        assertTrue(table.all { it.sessionsRequired == 10 })
        assertTrue(table.all { it.distinctDaysRequired == 5 })
    }

    @Test
    fun `eight of ten sessions and no test is not eligible but override stays open`() {
        val result = PlanEngine.levelUpEligibility(
            Profile(level = 1), sessionsAtLevel(8), emptyList(), today,
        )
        assertFalse(result.eligible)
        assertEquals(2, result.nextLevel)
        assertEquals(8, result.sessionsAtLevel)
        assertEquals(2, result.sessionsRemaining)
        assertFalse(result.sessionsMet)
        assertFalse(result.testMet)
        assertNull(result.latestTestHoldSec)
        assertEquals(5, result.testHoldThresholdSec)
        assertTrue(result.overrideAllowed)
        assertEquals(PlanEngine.LevelUpNextAction.TRAIN_MORE, result.nextAction)
        assertTrue(result.reasons.any { it.contains("8/10 sessions") })
        assertTrue(result.summary.contains("8/10 sessions"))
    }

    @Test
    fun `ten sessions plus test at threshold is eligible`() {
        val result = PlanEngine.levelUpEligibility(
            Profile(level = 1), sessionsAtLevel(10),
            listOf(test(today - 2, 5)), today,
        )
        assertTrue(result.eligible)
        assertTrue(result.sessionsMet)
        assertTrue(result.testMetByThreshold)
        assertEquals(PlanEngine.LevelUpNextAction.LEVEL_UP, result.nextAction)
        assertEquals(1f, result.overallFraction, 0.001f)
        assertTrue(result.summary.contains("Level 2"))
    }

    @Test
    fun `test improvement opens the gate below the threshold`() {
        val result = PlanEngine.levelUpEligibility(
            Profile(level = 1), sessionsAtLevel(10),
            listOf(test(today - 14, 2), test(today - 1, 4)), today,
        )
        assertTrue(result.eligible)
        assertFalse(result.testMetByThreshold)
        assertTrue(result.testMetByImprovement)
        assertEquals(2, result.baselineTestHoldSec)
        assertEquals(4, result.latestTestHoldSec)
    }

    @Test
    fun `ten sessions but weak single test asks for a retest`() {
        val result = PlanEngine.levelUpEligibility(
            Profile(level = 1), sessionsAtLevel(10),
            listOf(test(today - 1, 4)), today,
        )
        assertFalse(result.eligible)
        assertEquals(PlanEngine.LevelUpNextAction.RETEST_PELVIC_TEST, result.nextAction)
        assertTrue(result.overrideAllowed)
    }

    @Test
    fun `ten sessions and no test asks for a pelvic test`() {
        val result = PlanEngine.levelUpEligibility(
            Profile(level = 1), sessionsAtLevel(10), emptyList(), today,
        )
        assertFalse(result.eligible)
        assertEquals(PlanEngine.LevelUpNextAction.TAKE_PELVIC_TEST, result.nextAction)
    }

    @Test
    fun `only completed kegel and quick sessions at the current level count`() {
        val sessions = sessionsAtLevel(7) + listOf(
            session(level = 2),                                    // preview level
            session(completed = false),                            // incomplete
            session(type = SessionType.BREATHING),                 // not pelvic load
            session(type = SessionType.QUICK_60),                  // counts
            session(epochDay = today + 3),                         // future-dated
        )
        val result = PlanEngine.levelUpEligibility(
            Profile(level = 1), sessions, listOf(test(today - 1, 9)), today,
        )
        assertEquals(8, result.sessionsAtLevel)
        assertFalse(result.eligible)
    }

    @Test
    fun `top level has no next level and no override`() {
        val result = PlanEngine.levelUpEligibility(
            Profile(level = 5), sessionsAtLevel(20, level = 5),
            listOf(test(today - 1, 12)), today,
        )
        assertNull(result.nextLevel)
        assertFalse(result.eligible)
        assertFalse(result.overrideAllowed)
        assertEquals(PlanEngine.LevelUpNextAction.MAX_LEVEL, result.nextAction)
    }

    // ---- Preview vs set ----------------------------------------------------

    @Test
    fun `previewing a level never changes the profile`() {
        val profile = Profile(level = 1)
        assertEquals(3, PlanEngine.previewPrescription(3).level)
        val eligibility = PlanEngine.levelUpEligibility(
            profile, sessionsAtLevel(3), emptyList(), today,
        )
        // No override confirmation: applying a previewed level is refused.
        assertEquals(profile, PlanEngine.applyLevelChange(profile, 2, eligibility))
        val decision = PlanEngine.levelChangeDecision(profile, 2, eligibility)
        assertFalse(decision.allowed)
        assertEquals(1, decision.resultingLevel)
    }

    @Test
    fun `explicit override moves up ahead of the gate and says so`() {
        val profile = Profile(level = 1)
        val eligibility = PlanEngine.levelUpEligibility(
            profile, sessionsAtLevel(3), emptyList(), today,
        )
        val decision = PlanEngine.levelChangeDecision(
            profile, 2, eligibility, overrideConfirmed = true,
        )
        assertTrue(decision.allowed)
        assertTrue(decision.viaOverride)
        assertEquals(
            2,
            PlanEngine.applyLevelChange(profile, 2, eligibility, overrideConfirmed = true).level,
        )
    }

    @Test
    fun `eligible user levels up without override`() {
        val profile = Profile(level = 1)
        val eligibility = PlanEngine.levelUpEligibility(
            profile, sessionsAtLevel(10), listOf(test(today - 1, 6)), today,
        )
        val decision = PlanEngine.levelChangeDecision(profile, 2, eligibility)
        assertTrue(decision.allowed)
        assertFalse(decision.viaOverride)
        assertEquals(2, PlanEngine.applyLevelChange(profile, 2, eligibility).level)
    }

    @Test
    fun `stepping down is always allowed and jumps need override`() {
        val profile = Profile(level = 3)
        val eligibility = PlanEngine.levelUpEligibility(
            profile, emptyList(), emptyList(), today,
        )
        assertTrue(PlanEngine.levelChangeDecision(profile, 1, eligibility).allowed)
        assertEquals(1, PlanEngine.applyLevelChange(profile, 1, eligibility).level)
        assertFalse(PlanEngine.levelChangeDecision(profile, 5, eligibility).allowed)
        assertTrue(
            PlanEngine.levelChangeDecision(profile, 5, eligibility, overrideConfirmed = true)
                .allowed,
        )
        // Stale eligibility from another level never opens the gate.
        val stale = PlanEngine.levelUpEligibility(
            Profile(level = 2), sessionsAtLevel(10, level = 2),
            listOf(test(today - 1, 9)), today,
        )
        assertFalse(PlanEngine.levelChangeDecision(profile, 4, stale).allowed)
    }

    // ---- Onboarding tuning -------------------------------------------------

    @Test
    fun `self rating suggests starting level capped at three`() {
        assertEquals(1, PlanEngine.startingLevel(1, canIsolate = true))
        assertEquals(1, PlanEngine.startingLevel(2, canIsolate = true))
        assertEquals(2, PlanEngine.startingLevel(3, canIsolate = true))
        assertEquals(2, PlanEngine.startingLevel(4, canIsolate = true))
        assertEquals(3, PlanEngine.startingLevel(5, canIsolate = true))
        assertEquals(3, PlanEngine.startingLevel(9, canIsolate = true))
    }

    @Test
    fun `cannot isolate routes guide first at level one whatever the rating`() {
        val plan = PlanEngine.onboardingPlan(selfRating = 5, canIsolate = false)
        assertEquals(1, plan.recommendedLevel)
        assertTrue(plan.guideFirst)
        assertEquals(PlanEngine.OnboardingRoute.GUIDE_FIRST, plan.route)
        assertTrue(plan.summary.contains("guide"))
        // Unknown isolation is treated the same: guide first.
        assertTrue(PlanEngine.onboardingPlan(4, canIsolate = null).guideFirst)
        assertEquals(
            PlanEngine.OnboardingRoute.FIRST_SESSION,
            PlanEngine.onboardingPlan(4, canIsolate = true).route,
        )
    }

    @Test
    fun `measured test caps but never raises the suggested level`() {
        // Confident rating, weak measured hold: evidence wins.
        assertEquals(
            1,
            PlanEngine.startingLevel(5, canIsolate = true, latestTestHoldSec = 4),
        )
        assertEquals(
            2,
            PlanEngine.startingLevel(4, canIsolate = true, latestTestHoldSec = 6),
        )
        // Strong hold, low confidence: start where confidence is.
        assertEquals(
            1,
            PlanEngine.startingLevel(2, canIsolate = true, latestTestHoldSec = 10),
        )
    }

    @Test
    fun `beginner prescription is gentled and profile overload agrees`() {
        val plan = PlanEngine.onboardingPlan(1, canIsolate = true)
        assertEquals(1, plan.prescription.level)
        assertEquals(3, plan.prescription.holdSec)
        assertEquals(9, plan.prescription.reps)
        val fromProfile = PlanEngine.onboardingPlan(
            Profile(selfRating = 5, canIsolate = false),
        )
        assertEquals(1, fromProfile.recommendedLevel)
        assertTrue(fromProfile.reasons.isNotEmpty())
    }

@Test
    fun `ten sessions binged over two days does not open the gate`() {
        // 10 completed sessions but only 2 distinct trained days, test
        // already at threshold: sessions + test met, days not met.
        val binged = (1..5).map { session(epochDay = today - 1) } +
            (1..5).map { session(epochDay = today) }
        val result = PlanEngine.levelUpEligibility(
            Profile(level = 1), binged, listOf(test(today - 1, 9)), today,
        )
        assertTrue(result.sessionsMet)
        assertTrue(result.testMet)
        assertEquals(2, result.distinctDaysAtLevel)
        assertFalse(result.distinctDaysMet)
        assertEquals(3, result.distinctDaysRemaining)
        assertFalse(result.eligible)
        assertEquals(PlanEngine.LevelUpNextAction.TRAIN_MORE, result.nextAction)
        assertTrue(result.reasons.any { it.contains("2/5 days") })
        // Spreading the same work over 5 distinct days opens it.
        val spread = (0 until 10).map { session(epochDay = today - (it % 5)) }
        val spreadResult = PlanEngine.levelUpEligibility(
            Profile(level = 1), spread, listOf(test(today - 1, 9)), today,
        )
        assertTrue(spreadResult.distinctDaysMet)
        assertTrue(spreadResult.eligible)
    }

    @Test
    fun `age band sixty plus gentles onboarding dose and says so`() {
        val plan = PlanEngine.onboardingPlan(
            selfRating = 4, canIsolate = true, ageBand = "60+",
        )
        assertEquals(2, plan.recommendedLevel) // level unchanged
        assertEquals(4, plan.prescription.holdSec) // L2 hold 5 gentled to 4
        assertTrue(plan.reasons.any { it.contains("60+") })
        val younger = PlanEngine.onboardingPlan(
            selfRating = 4, canIsolate = true, ageBand = "46–60",
        )
        assertEquals(5, younger.prescription.holdSec)
        // Profile overload carries the age band through.
        val fromProfile = PlanEngine.onboardingPlan(
            Profile(selfRating = 4, canIsolate = true, ageBand = "60+"),
        )
        assertEquals(4, fromProfile.prescription.holdSec)
    }

    // ---- Daily load cap ------------------------------------------------------

    @Test
    fun `cap table by level and planned sessions never warns`() {
        assertEquals(
            PlanEngine.DailyLoadCap(1, 4, 12),
            PlanEngine.suggestedDailyCap(1, sessionsPerDay = 2),
        )
        assertEquals(
            PlanEngine.DailyLoadCap(5, 6, 30),
            PlanEngine.suggestedDailyCap(5, sessionsPerDay = 3),
        )
        // Planning 4/day raises the session cap above the plan.
        assertEquals(5, PlanEngine.suggestedDailyCap(1, sessionsPerDay = 4).maxSessions)
    }

    @Test
    fun `ok near at and over cap by session count`() {
        fun assess(count: Int) = PlanEngine.dailyLoadAssessment(
            Profile(level = 1, sessionsPerDay = 2),
            (1..count).map { session(epochDay = today) },
            today,
        )
        assertEquals(PlanEngine.DailyLoadStatus.OK, assess(1).status)
        assertTrue(assess(1).anotherSessionAdvised)
        assertEquals(PlanEngine.DailyLoadStatus.NEAR_CAP, assess(3).status)
        val atCap = assess(4)
        assertEquals(PlanEngine.DailyLoadStatus.NEAR_CAP, atCap.status)
        assertTrue(atCap.restSuggested)
        assertFalse(atCap.anotherSessionAdvised)
        assertEquals(0, atCap.sessionsRemaining)
        val over = assess(5)
        assertEquals(PlanEngine.DailyLoadStatus.OVER_CAP, over.status)
        assertTrue(over.overCap)
        assertTrue(over.restSuggested)
        assertFalse(over.anotherSessionAdvised)
    }

    @Test
    fun `over cap by minutes even with few sessions`() {
        val result = PlanEngine.dailyLoadAssessment(
            Profile(level = 1, sessionsPerDay = 2),
            listOf(
                session(epochDay = today, durationSec = 400),
                session(epochDay = today, durationSec = 400),
            ),
            today,
        )
        assertEquals(2, result.sessionsToday)
        assertEquals(14, result.minutesToday)
        assertEquals(PlanEngine.DailyLoadStatus.OVER_CAP, result.status)
    }

    @Test
    fun `discomfort escalates straight to rest suggested`() {
        val fromReason = PlanEngine.dailyLoadAssessment(
            Profile(level = 2, sessionsPerDay = 2),
            listOf(session(epochDay = today, level = 2, completed = false, endReason = "Discomfort")),
            today,
        )
        assertEquals(PlanEngine.DailyLoadStatus.REST_SUGGESTED, fromReason.status)
        assertTrue(fromReason.discomfortReported)
        assertTrue(fromReason.restSuggested)
        assertFalse(fromReason.anotherSessionAdvised)
        assertTrue(fromReason.suggestion.contains("clinician"))

        val fromFlag = PlanEngine.dailyLoadAssessment(
            Profile(level = 2, sessionsPerDay = 2), emptyList(), today,
            discomfortToday = true,
        )
        assertEquals(PlanEngine.DailyLoadStatus.REST_SUGGESTED, fromFlag.status)
    }

    @Test
    fun `breathing and trivial ended sessions do not count as load`() {
        val result = PlanEngine.dailyLoadAssessment(
            Profile(level = 1, sessionsPerDay = 2),
            listOf(
                session(epochDay = today, type = SessionType.BREATHING, durationSec = 600),
                session(epochDay = today, completed = false, durationSec = 10),
                session(epochDay = today, completed = false, durationSec = 60),
                session(epochDay = today - 1),
            ),
            today,
        )
        assertEquals(1, result.sessionsToday)
        assertEquals(PlanEngine.DailyLoadStatus.OK, result.status)
    }

    // ---- Goal ordering: tips -------------------------------------------------

    private val tips = listOf(
        TipItem(1, "Does this app really help?", "Consistency and awareness first."),
        TipItem(2, "Boost Testosterone Naturally", "Hormones and energy."),
        TipItem(3, "Understanding Prostate Health", "Bladder and urinary basics."),
        TipItem(4, "Effective Communication for Premature Ejaculation", "Control and delay."),
    )

    @Test
    fun `tips rank by goal relevance and nothing is hidden`() {
        assertEquals(4, LibraryLogic.tipsForGoal(Goal.URINARY, tips).size)
        assertEquals(3, LibraryLogic.tipsForGoal(Goal.URINARY, tips).first().day)
        assertEquals(4, LibraryLogic.tipsForGoal(Goal.CONTROL, tips).first().day)
        assertEquals(2, LibraryLogic.tipsForGoal(Goal.FIRMNESS, tips).first().day)
        // General goal keeps the foundational day order.
        assertEquals(
            listOf(1, 2, 3, 4),
            LibraryLogic.tipsForGoal(Goal.GENERAL, tips).map { it.day },
        )
        val ranked = LibraryLogic.rankedTips(Goal.URINARY, tips).first()
        assertTrue(ranked.score > 0)
        assertTrue(ranked.matchedKeywords.contains("prostate"))
    }

    @Test
    fun `tip for day cycles the goal ranked list`() {
        val first = LibraryLogic.tipForDay(Goal.URINARY, tips, epochDay = 0)
        assertEquals(3, first?.day)
        assertEquals(first, LibraryLogic.tipForDay(Goal.URINARY, tips, epochDay = 4))
        assertNull(LibraryLogic.tipForDay(Goal.URINARY, emptyList(), epochDay = 0))
    }

    // ---- Goal ordering: curriculum paths --------------------------------------

    private fun podcast(id: String, title: String, category: String) =
        PodcastItem(id, title, category, durationSec = 600, sizeMb = 10.0, audioPath = "", coverPath = "")

    private fun article(id: String, title: String, category: String, minutes: Int) =
        ArticleItem(id, title, category, readMinutes = minutes, coverPath = "")

    private val podcasts = listOf(
        podcast("podcast-01", "Welcome", "Pelvic Health"),
        podcast("podcast-02", "Testosterone Basics", "Performance and Sex"),
        podcast("podcast-03", "Blood Flow", "Pelvic Health"),
        podcast("podcast-04", "Sleep and Sex", "Performance and Sex"),
    )

    private val articles = listOf(
        article("article-1", "Short Sexual Health Piece", "Sexual Health & Performance", 5),
        article("article-2", "Testosterone and Erection Quality", "Sexual Health & Performance", 13),
        article("article-3", "Pelvic Floor at 40", "Pelvic Floor Health", 6),
        article("article-4", "Prostate Basics", "Prostate & Recovery", 14),
        article("article-5", "Bladder Habits", "Prostate & Recovery", 4),
    )

    @Test
    fun `read path category order follows the goal`() {
        val urinary = LibraryLogic.readPathForGoal(Goal.URINARY, articles)
        assertEquals("read-urinary", urinary.id)
        // Prostate & Recovery first for urinary, keyword title first within it.
        assertEquals(listOf("article-5", "article-4"), urinary.itemIds.take(2))

        val firmness = LibraryLogic.readPathForGoal(Goal.FIRMNESS, articles)
        // Sexual health first; keyword-relevant title beats the shorter generic one.
        assertEquals(listOf("article-2", "article-1"), firmness.itemIds.take(2))
    }

    @Test
    fun `general goal paths keep the original ordering`() {
        assertEquals(
            LibraryLogic.readPath(articles).itemIds,
            LibraryLogic.readPathForGoal(Goal.GENERAL, articles).itemIds,
        )
        assertEquals(
            LibraryLogic.listenPath(podcasts).itemIds,
            LibraryLogic.listenPathForGoal(Goal.GENERAL, podcasts).itemIds,
        )
    }

    @Test
    fun `listen path and recommended path order follow the goal`() {
        // Performance goals hear Performance and Sex first.
        assertEquals(
            "podcast-02",
            LibraryLogic.listenPathForGoal(Goal.FIRMNESS, podcasts).itemIds.first(),
        )
        // Urinary/control build the pelvic foundation first.
        assertEquals(
            "podcast-01",
            LibraryLogic.listenPathForGoal(Goal.URINARY, podcasts).itemIds.first(),
        )
        assertEquals(
            listOf("read-urinary", "listen-urinary"),
            LibraryLogic.recommendedPaths(Goal.URINARY, podcasts, articles).map { it.id },
        )
        assertEquals(
            listOf("listen-stamina", "read-stamina"),
            LibraryLogic.recommendedPaths(Goal.STAMINA, podcasts, articles).map { it.id },
        )
    }
}
