package com.imkks.menshealth.domain

import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Transparent, deterministic plan engine (Redesign Plan §5.2, Habit doc).
 *
 * Every function here is pure: same inputs, same output, no clock, no I/O.
 * "Today" is always passed in as an epoch day ([LocalDate.toEpochDay]).
 * Adaptation rules are published in-app via [DailyPlan.note] — no black box.
 */
object PlanEngine {

    /**
     * The 5-level prescription table, Foundation → Mastery.
     * Week 1 is deliberately easy: Level 1 is 12 × (4s hold + 4s relax) ≈ 96s.
     * Hold time, sets and quick flicks ramp progressively; relax stays generous
     * because full relaxation between squeezes is part of the training.
     */
    val prescriptions: List<Prescription> = listOf(
        Prescription(level = 1, name = "Foundation", holdSec = 4, relaxSec = 4, reps = 12, sets = 1, quickFlicks = 0),
        Prescription(level = 2, name = "Building", holdSec = 5, relaxSec = 5, reps = 12, sets = 1, quickFlicks = 5),
        Prescription(level = 3, name = "Strength", holdSec = 6, relaxSec = 4, reps = 10, sets = 2, quickFlicks = 8),
        Prescription(level = 4, name = "Endurance", holdSec = 8, relaxSec = 4, reps = 10, sets = 2, quickFlicks = 10),
        Prescription(level = 5, name = "Mastery", holdSec = 10, relaxSec = 5, reps = 8, sets = 3, quickFlicks = 12),
    )

    private const val MIN_HOLD_SEC = 2

    /**
     * Hold bonus cap for easy step-ups. Reachable, not decorative:
     * 3 consecutive easy completed sessions earn +1s, 6 earn the full
     * +2s (see [easyHoldBonusSec]). Previously the +2 cap could never
     * be hit because the step-up was a flat +1.
     */
    private const val MAX_HOLD_BONUS_SEC = 2
    private const val EASY_SESSIONS_PER_BONUS_SEC = 3
    private const val RE_ENTRY_GAP_DAYS = 3L
    private const val RE_ENTRY_REP_FACTOR = 0.6
    private const val RE_ENTRY_MIN_REPS = 6

    /** Completed training sessions the gentled onboarding dose covers. */
    const val GENTLED_ONBOARDING_SESSIONS = 3
    private const val GENTLED_REP_FACTOR = 0.75

    private const val FREEZE_EARN_DAYS = 7
    private const val FREEZE_MAX_HELD = 2

    private enum class Adaptation {
        NONE, EASY_STEP_UP, HARD_STEP_DOWN, RE_ENTRY, ONBOARDING_GENTLE,
    }

    /** Sessions that count toward kegel adaptation (breathing/body/test don't). */
    private fun trainingSessions(recent: List<SessionRecord>): List<SessionRecord> =
        recent.filter { it.type == SessionType.KEGEL || it.type == SessionType.QUICK_60 }
            .sortedWith(compareBy<SessionRecord> { it.epochDay }.thenBy { it.id })

    /**
     * Adaptation basis is PRIOR days only (epochDay < today). Today's
     * own sessions never re-dose today: a hard first session must not
     * shrink the second, and a third easy session today steps up
     * tomorrow, not mid-day. The prescription is stable all day.
     * Re-entry is the exception in effect, not in basis: the gap is
     * measured from the last prior training day, so the whole return
     * day stays gentle even after the first session back.
     */
    private fun priorTraining(
        recent: List<SessionRecord>,
        todayEpochDay: Long,
    ): List<SessionRecord> =
        trainingSessions(recent).filter { it.epochDay < todayEpochDay }

    /** Trailing run of consecutive completed EASY sessions (prior days). */
    private fun trailingEasyCount(prior: List<SessionRecord>): Int {
        var count = 0
        for (session in prior.asReversed()) {
            if (session.completed && session.difficulty == Difficulty.EASY) count++
            else break
        }
        return count
    }

    /** +1s per [EASY_SESSIONS_PER_BONUS_SEC] trailing easy sessions, capped. */
    private fun easyHoldBonusSec(prior: List<SessionRecord>): Int =
        min(
            MAX_HOLD_BONUS_SEC,
            trailingEasyCount(prior) / EASY_SESSIONS_PER_BONUS_SEC,
        )

    /**
     * Whether [profile] gets the gentled onboarding dose (hold −1s,
     * reps × 0.75) for its first [GENTLED_ONBOARDING_SESSIONS]
     * completed training sessions: beginners who rated themselves 1,
     * anyone who cannot isolate yet, and the 60+ age band (a gentler
     * start, published in the onboarding reasons — not a norm claim).
     * This is the dose [onboardingPlan] always computed; it is now
     * actually applied by [prescriptionFor] instead of only described.
     */
    fun isGentledOnboarding(profile: Profile): Boolean =
        profile.canIsolate != true || profile.selfRating <= 1 ||
            profile.ageBand.trim() == "60+"

    private fun adaptationFor(
        recent: List<SessionRecord>,
        todayEpochDay: Long,
        profile: Profile? = null,
    ): Adaptation {
        val prior = priorTraining(recent, todayEpochDay)

        // Re-entry wins over everything: after a gap, go gentler, never punish.
        if (prior.isNotEmpty() &&
            todayEpochDay - prior.maxOf { it.epochDay } >= RE_ENTRY_GAP_DAYS
        ) {
            return Adaptation.RE_ENTRY
        }

        // Gentled onboarding dose: still inside the first sessions.
        // Counts today's completed sessions too, so the window ends
        // after the 3rd completed session, whenever it happens.
        if (profile != null && isGentledOnboarding(profile)) {
            val completedTraining = trainingSessions(recent).count {
                it.completed && it.epochDay <= todayEpochDay
            }
            if (completedTraining < GENTLED_ONBOARDING_SESSIONS) {
                return Adaptation.ONBOARDING_GENTLE
            }
        }

        if (prior.isEmpty()) return Adaptation.NONE
        val last = prior.last()
        if (!last.completed || last.difficulty == Difficulty.HARD) {
            return Adaptation.HARD_STEP_DOWN
        }
        if (easyHoldBonusSec(prior) > 0) return Adaptation.EASY_STEP_UP
        return Adaptation.NONE
    }

    /**
     * Today's prescription for [level] (clamped to 1..5), adapted from
     * prior-day history (see [priorTraining]):
     * - 3+ day gap since last training → re-entry: one fewer set
     *   (min 1), reps × 0.6 (min 6), flicks halved, hold −1s.
     * - Last prior session hard or incomplete → hold −1s (min 2s).
     * - Trailing easy sessions → hold +1s per 3, capped at +2s.
     * The reason is surfaced to the user through [dailyPlan]'s note.
     *
     * Prefer the [Profile] overload: it also applies the gentled
     * onboarding dose. This level-only overload exists for previews.
     */
    fun prescriptionFor(level: Int, recent: List<SessionRecord>, todayEpochDay: Long): Prescription =
        prescriptionFor(level, recent, todayEpochDay, profile = null)

    /**
     * Profile-aware prescription: same adaptation, plus the gentled
     * onboarding dose for the first [GENTLED_ONBOARDING_SESSIONS]
     * completed sessions when [isGentledOnboarding] holds.
     * AppNav's main player calls this overload, so the gentled dose
     * is what actually runs.
     */
    fun prescriptionFor(
        profile: Profile,
        recent: List<SessionRecord>,
        todayEpochDay: Long,
    ): Prescription = prescriptionFor(profile.level, recent, todayEpochDay, profile)

    private fun prescriptionFor(
        level: Int,
        recent: List<SessionRecord>,
        todayEpochDay: Long,
        profile: Profile?,
    ): Prescription {
        val base = prescriptions[level.coerceIn(1, prescriptions.size) - 1]
        return when (adaptationFor(recent, todayEpochDay, profile)) {
            Adaptation.NONE -> base
            Adaptation.EASY_STEP_UP -> base.copy(
                holdSec = base.holdSec + easyHoldBonusSec(priorTraining(recent, todayEpochDay)),
            )
            Adaptation.HARD_STEP_DOWN -> base.copy(
                holdSec = max(MIN_HOLD_SEC, base.holdSec - 1),
            )
            Adaptation.ONBOARDING_GENTLE -> gentled(base)
            Adaptation.RE_ENTRY -> base.copy(
                holdSec = max(MIN_HOLD_SEC, base.holdSec - 1),
                reps = max(RE_ENTRY_MIN_REPS, (base.reps * RE_ENTRY_REP_FACTOR).roundToInt()),
                // Sets actually drop on re-entry (was: reps only, so an
                // L5 return was still 3 sets). Flicks halve too.
                sets = max(1, base.sets - 1),
                quickFlicks = base.quickFlicks / 2,
            )
        }
    }

    /** The gentled onboarding dose for a base prescription. */
    private fun gentled(base: Prescription): Prescription = base.copy(
        holdSec = max(MIN_HOLD_SEC, base.holdSec - 1),
        reps = max(RE_ENTRY_MIN_REPS, (base.reps * GENTLED_REP_FACTOR).roundToInt()),
    )

    /**
     * The plan for one day: pure function of (profile, history, rest days, date).
     * On a planned rest day, [DailyPlan.sessionsPlanned] is 0 — rest is the plan.
     */
    fun dailyPlan(
        profile: Profile,
        sessions: List<SessionRecord>,
        restDays: Set<Long>,
        todayEpochDay: Long,
    ): DailyPlan {
        val prescription = prescriptionFor(profile, sessions, todayEpochDay)
        val adaptation = adaptationFor(sessions, todayEpochDay, profile)
        val isRestDay = todayEpochDay in restDays
        val sessionsDone = sessions.count {
            it.epochDay == todayEpochDay && it.completed &&
                (it.type == SessionType.KEGEL || it.type == SessionType.QUICK_60)
        }
        val duration = sessionDurationLabel(prescription)
        val note = when {
            isRestDay ->
                "Planned rest day — recovery is part of the plan. Your streak is safe."
            adaptation == Adaptation.RE_ENTRY ->
                "Welcome back. Today's session is gentler (${prescription.sets} × " +
                    "${prescription.reps} reps, ${prescription.holdSec}s holds, $duration) " +
                    "while you rebuild the rhythm."
            adaptation == Adaptation.ONBOARDING_GENTLE ->
                "Gentle start while the habit forms (${prescription.sets} × " +
                    "${prescription.reps} reps, ${prescription.holdSec}s holds, $duration). " +
                    "Level ${prescription.level} · ${prescription.name}."
            adaptation == Adaptation.EASY_STEP_UP -> {
                val bonus = prescription.holdSec -
                    prescriptions[prescription.level - 1].holdSec
                "Your recent sessions felt easy, so holds are ${bonus}s longer today " +
                    "(${prescription.holdSec}s, $duration). " +
                    "Level ${prescription.level} · ${prescription.name}."
            }
            adaptation == Adaptation.HARD_STEP_DOWN ->
                "Stepping back 1s today (${prescription.holdSec}s holds, $duration) — " +
                    "form first, then load. Level ${prescription.level} · ${prescription.name}."
            else ->
                "Level ${prescription.level} · ${prescription.name} — " +
                    "${prescription.sets} × ${prescription.reps} reps, " +
                    "${prescription.holdSec}s holds, $duration."
        }
        return DailyPlan(
            epochDay = todayEpochDay,
            prescription = prescription,
            sessionsPlanned = if (isRestDay) 0 else profile.sessionsPerDay.coerceIn(1, 4),
            sessionsDone = sessionsDone,
            isRestDay = isRestDay,
            isReEntry = adaptation == Adaptation.RE_ENTRY,
            note = note,
        )
    }

    /**
     * Honest session-length copy from the actual prescription, rounded
     * to the nearest half minute: L1 96s → "about 1½ min", L2 130s →
     * "about 2 min", L3 226s → "about 4 min", L4 270s → "about 4½ min",
     * L5 404s → "about 6½ min". Replaces the flat "~2 min" promise,
     * which was wrong from Level 3 up. UI lanes should use this (or
     * [sessionDurationLabel] by level) wherever session length is shown.
     */
    fun sessionDurationLabel(prescription: Prescription): String {
        // Include the player's 10s rests between sets: L3 is 216s of
        // work but 226s on the clock, and the label promises clock time.
        val clockSec = prescription.durationSec + max(0, prescription.sets - 1) * 10
        val halfMinutes = max(1, (clockSec / 30.0).roundToInt())
        val whole = halfMinutes / 2
        val label = when {
            halfMinutes % 2 == 0 -> "$whole"
            whole == 0 -> "½"
            else -> "$whole½"
        }
        return "about $label min"
    }

    /** [sessionDurationLabel] for a level's base prescription. */
    fun sessionDurationLabel(level: Int): String =
        sessionDurationLabel(prescriptions[level.coerceIn(1, prescriptions.size) - 1])

    // ------------------------------------------------------------------
    // Level-up gate, preview vs set, onboarding tuning, daily load cap
    //
    // Points decision (feature-gap audit §3): deliberately NO vanity
    // points currency. A points balance would double-count the same
    // sessions already reflected in the level gate, badges and the
    // transparent strength score below, and paying points per session
    // would reward volume — the opposite of the daily load cap. The
    // strength score remains the single summary number, with its
    // components published; progression is the level gate itself.
    // ------------------------------------------------------------------

    /** Completed sessions at the current level required to level up. */
    const val SESSIONS_REQUIRED_TO_LEVEL_UP = 10

    /**
     * Minimum distinct trained days at the current level. Without this
     * the gate was bingeable: 10 sessions over 2–3 days plus a test
     * opened the next level. Five distinct days forces the level to be
     * lived in, roughly matching the original's week-per-level pacing
     * at the low end while keeping our evidence gate.
     */
    const val MIN_DISTINCT_DAYS_TO_LEVEL_UP = 5

    /** Pelvic-test improvement (latest vs first test) that also opens the gate. */
    const val TEST_IMPROVEMENT_SEC = 2

    /** Nobody starts above this level on self-report/test alone. */
    const val MAX_STARTING_LEVEL = 3

    enum class LevelUpNextAction {
        TRAIN_MORE, TAKE_PELVIC_TEST, RETEST_PELVIC_TEST, LEVEL_UP, MAX_LEVEL,
    }

    /** The published gate for one level (why-this-plan / level-path copy). */
    data class LevelUpRequirement(
        val fromLevel: Int,
        /** Null at the top level. */
        val toLevel: Int?,
        val sessionsRequired: Int,
        /** Test hold that opens the gate: the next level's prescribed hold. */
        val testHoldThresholdSec: Int?,
        /** Distinct trained days at this level required (anti-binge). */
        val distinctDaysRequired: Int = MIN_DISTINCT_DAYS_TO_LEVEL_UP,
    )

    /**
     * Transparent level-up eligibility: ALL criteria must hold —
     * [SESSIONS_REQUIRED_TO_LEVEL_UP] completed sessions at the current
     * level spread over at least [MIN_DISTINCT_DAYS_TO_LEVEL_UP]
     * distinct trained days, AND a pelvic test that either reaches the
     * next level's hold or improves on the first test by
     * [TEST_IMPROVEMENT_SEC]s (so a hard threshold can never trap the
     * user). [overrideAllowed] is true
     * whenever a next level exists: the gate guides, it never locks —
     * but overriding always needs an explicit user confirmation (see
     * [levelChangeDecision]); previewing a level never sets it.
     */
    data class LevelUpEligibility(
        val currentLevel: Int,
        val nextLevel: Int?,
        val eligible: Boolean,
        val sessionsAtLevel: Int,
        val sessionsRequired: Int,
        val sessionsMet: Boolean,
        /** Distinct days with a completed session at the current level. */
        val distinctDaysAtLevel: Int = 0,
        val distinctDaysRequired: Int = MIN_DISTINCT_DAYS_TO_LEVEL_UP,
        val distinctDaysMet: Boolean = false,
        val latestTestHoldSec: Int?,
        val baselineTestHoldSec: Int?,
        val testHoldThresholdSec: Int?,
        val testMetByThreshold: Boolean,
        val testMetByImprovement: Boolean,
        val testMet: Boolean,
        val overrideAllowed: Boolean,
        val nextAction: LevelUpNextAction,
        /** One human-readable line per criterion, met or not. */
        val reasons: List<String>,
        val summary: String,
    ) {
        val sessionsRemaining: Int get() = max(0, sessionsRequired - sessionsAtLevel)
        val distinctDaysRemaining: Int
            get() = max(0, distinctDaysRequired - distinctDaysAtLevel)
        val sessionFraction: Float
            get() = if (sessionsRequired <= 0) 1f
            else (sessionsAtLevel.toFloat() / sessionsRequired).coerceIn(0f, 1f)
        val distinctDaysFraction: Float
            get() = if (distinctDaysRequired <= 0) 1f
            else (distinctDaysAtLevel.toFloat() / distinctDaysRequired).coerceIn(0f, 1f)

        /** 0..1 across all three criteria (sessions, days, test). */
        val overallFraction: Float
            get() = when {
                nextLevel == null || eligible -> 1f
                else -> (sessionFraction + distinctDaysFraction +
                    if (testMet) 1f else 0f) / 3f
            }
    }

    fun levelUpRequirement(level: Int): LevelUpRequirement {
        val current = level.coerceIn(1, prescriptions.size)
        val next = if (current < prescriptions.size) current + 1 else null
        return LevelUpRequirement(
            fromLevel = current,
            toLevel = next,
            sessionsRequired = SESSIONS_REQUIRED_TO_LEVEL_UP,
            testHoldThresholdSec = next?.let { prescriptions[it - 1].holdSec },
        )
    }

    /** The whole published gate table, Level 1 → 5. */
    fun levelUpRequirements(): List<LevelUpRequirement> =
        prescriptions.map { levelUpRequirement(it.level) }

    /**
     * Eligibility for [profile]'s next level from real logged data only.
     * Sessions count when completed, Kegel/quick type, and recorded at
     * the current level (preview sessions at another level do not count
     * toward this gate). Pass [todayEpochDay] so future-dated records
     * (clock changes, restored backups) never count early.
     *
     * Note: there is no stored "level started on" date, so sessions at
     * the current level are counted all-time. Stepping down and back up
     * therefore re-opens the gate on already-proven work — intended.
     */
    fun levelUpEligibility(
        profile: Profile,
        sessions: List<SessionRecord>,
        tests: List<PelvicTestRecord>,
        todayEpochDay: Long? = null,
    ): LevelUpEligibility {
        val requirement = levelUpRequirement(profile.level)
        val current = requirement.fromLevel
        val next = requirement.toLevel
        val threshold = requirement.testHoldThresholdSec

        val countedSessions = sessions.filter { s ->
            s.completed && s.level == current &&
                (s.type == SessionType.KEGEL || s.type == SessionType.QUICK_60) &&
                (todayEpochDay == null || s.epochDay <= todayEpochDay)
        }
        val sessionsAtLevel = countedSessions.size
        val sessionsMet = sessionsAtLevel >= requirement.sessionsRequired
        val distinctDaysAtLevel = countedSessions.map { it.epochDay }.toSet().size
        val distinctDaysMet = distinctDaysAtLevel >= requirement.distinctDaysRequired

        val orderedTests = tests
            .filter { todayEpochDay == null || it.epochDay <= todayEpochDay }
            .sortedWith(compareBy<PelvicTestRecord> { it.epochDay }.thenBy { it.id })
        val baseline = orderedTests.firstOrNull()
        val latest = orderedTests.lastOrNull()
        val testByThreshold = threshold != null && latest != null &&
            latest.longestHoldSec >= threshold
        val testByImprovement = baseline != null && latest != null &&
            orderedTests.size >= 2 && latest.epochDay > baseline.epochDay &&
            latest.longestHoldSec >= baseline.longestHoldSec + TEST_IMPROVEMENT_SEC
        val testMet = testByThreshold || testByImprovement
        val eligible = next != null && sessionsMet && distinctDaysMet && testMet

        val nextAction = when {
            next == null -> LevelUpNextAction.MAX_LEVEL
            eligible -> LevelUpNextAction.LEVEL_UP
            !sessionsMet || !distinctDaysMet -> LevelUpNextAction.TRAIN_MORE
            latest == null -> LevelUpNextAction.TAKE_PELVIC_TEST
            else -> LevelUpNextAction.RETEST_PELVIC_TEST
        }

        val reasons = mutableListOf<String>()
        if (next == null) {
            reasons += "Level $current · ${prescriptions[current - 1].name} is the top " +
                "level — the work now is maintaining it."
        } else {
            reasons += "$sessionsAtLevel of ${requirement.sessionsRequired} completed " +
                "sessions at Level $current."
            reasons += "$distinctDaysAtLevel of ${requirement.distinctDaysRequired} " +
                "distinct trained days at Level $current" +
                if (distinctDaysMet) "."
                else " — spread across days, so the level is lived in, not binged."
            reasons += when {
                latest == null ->
                    "No pelvic test yet — a test hold of ${threshold}s (the Level $next " +
                        "hold), or a ${TEST_IMPROVEMENT_SEC}s improvement over your first " +
                        "test, completes the gate."
                testByThreshold ->
                    "Latest pelvic test hold ${latest.longestHoldSec}s meets the " +
                        "${threshold}s Level $next threshold."
                testByImprovement ->
                    "Latest pelvic test hold ${latest.longestHoldSec}s is up " +
                        "${latest.longestHoldSec - (baseline?.longestHoldSec ?: 0)}s from " +
                        "your first test (${baseline?.longestHoldSec}s) — improvement " +
                        "opens the gate too."
                else ->
                    "Latest pelvic test hold ${latest.longestHoldSec}s — aim for " +
                        "${threshold}s, or ${TEST_IMPROVEMENT_SEC}s above your first " +
                        "test (${baseline?.longestHoldSec}s)."
            }
        }

        val summary = when {
            next == null -> "Top level reached — Level $current · " +
                "${prescriptions[current - 1].name}."
            eligible -> "Ready for Level $next · ${prescriptions[next - 1].name}."
            else -> "Level $next unlocks at ${requirement.sessionsRequired} sessions " +
                "at Level $current ($sessionsAtLevel so far) over at least " +
                "${requirement.distinctDaysRequired} distinct days " +
                "($distinctDaysAtLevel so far), plus a pelvic test hold " +
                "of ${threshold}s or a ${TEST_IMPROVEMENT_SEC}s improvement."
        }

        return LevelUpEligibility(
            currentLevel = current,
            nextLevel = next,
            eligible = eligible,
            sessionsAtLevel = sessionsAtLevel,
            sessionsRequired = requirement.sessionsRequired,
            sessionsMet = sessionsMet,
            distinctDaysAtLevel = distinctDaysAtLevel,
            distinctDaysRequired = requirement.distinctDaysRequired,
            distinctDaysMet = distinctDaysMet,
            latestTestHoldSec = latest?.longestHoldSec,
            baselineTestHoldSec = baseline?.longestHoldSec,
            testHoldThresholdSec = threshold,
            testMetByThreshold = testByThreshold,
            testMetByImprovement = testByImprovement,
            testMet = testMet,
            overrideAllowed = next != null,
            nextAction = nextAction,
            reasons = reasons,
            summary = summary,
        )
    }

    // -- Preview vs set ---------------------------------------------------
    // Previewing is a pure look at a prescription and must NEVER persist
    // a level change (the audit found preview silently setting the
    // level). The level only changes through applyLevelChange, and only
    // when the gate is met, the user explicitly confirms an override, or
    // the user steps down (always their call).

    data class LevelChangeDecision(
        val requestedLevel: Int,
        /** Level after the decision; equals current level when not allowed. */
        val resultingLevel: Int,
        val changed: Boolean,
        val allowed: Boolean,
        val viaOverride: Boolean,
        val reason: String,
    )

    /** Pure look at a level's base prescription. Never mutates anything. */
    fun previewPrescription(level: Int): Prescription =
        prescriptions[level.coerceIn(1, prescriptions.size) - 1]

    fun levelChangeDecision(
        profile: Profile,
        requestedLevel: Int,
        eligibility: LevelUpEligibility,
        overrideConfirmed: Boolean = false,
    ): LevelChangeDecision {
        val current = profile.level.coerceIn(1, prescriptions.size)
        val requested = requestedLevel.coerceIn(1, prescriptions.size)
        val gateMet = eligibility.currentLevel == current && eligibility.eligible
        return when {
            requested == current -> LevelChangeDecision(
                requested, current, changed = false, allowed = true,
                viaOverride = false,
                reason = "Already on Level $current · ${prescriptions[current - 1].name}.",
            )
            requested < current -> LevelChangeDecision(
                requested, requested, changed = true, allowed = true,
                viaOverride = false,
                reason = "Stepping down to Level $requested is always your call — " +
                    "your history and progress are kept.",
            )
            requested == current + 1 && gateMet -> LevelChangeDecision(
                requested, requested, changed = true, allowed = true,
                viaOverride = false,
                reason = "Gate met — welcome to Level $requested · " +
                    "${prescriptions[requested - 1].name}.",
            )
            overrideConfirmed -> LevelChangeDecision(
                requested, requested, changed = true, allowed = true,
                viaOverride = true,
                reason = "You chose Level $requested ahead of the gate. " +
                    "Step back down any time — nothing is lost.",
            )
            requested > current + 1 -> LevelChangeDecision(
                requested, current, changed = false, allowed = false,
                viaOverride = false,
                reason = "Levels unlock one at a time. Preview Level $requested " +
                    "freely, or explicitly override to move there now.",
            )
            else -> LevelChangeDecision(
                requested, current, changed = false, allowed = false,
                viaOverride = false,
                reason = "Level $requested unlocks when the gate is met " +
                    "(${eligibility.summary}) Preview it freely, or explicitly " +
                    "override to move there now.",
            )
        }
    }

    fun levelChangeDecision(
        profile: Profile,
        requestedLevel: Int,
        sessions: List<SessionRecord>,
        tests: List<PelvicTestRecord>,
        todayEpochDay: Long? = null,
        overrideConfirmed: Boolean = false,
    ): LevelChangeDecision = levelChangeDecision(
        profile, requestedLevel,
        levelUpEligibility(profile, sessions, tests, todayEpochDay),
        overrideConfirmed,
    )

    /**
     * The ONLY domain path that changes [Profile.level]. Returns the
     * profile unchanged when the decision is not allowed — callers
     * persist the returned profile, so a preview can never leak into
     * storage through here.
     */
    fun applyLevelChange(
        profile: Profile,
        requestedLevel: Int,
        eligibility: LevelUpEligibility,
        overrideConfirmed: Boolean = false,
    ): Profile {
        val decision = levelChangeDecision(profile, requestedLevel, eligibility, overrideConfirmed)
        return if (decision.allowed && decision.changed) {
            profile.copy(level = decision.resultingLevel)
        } else {
            profile
        }
    }

    fun applyLevelChange(
        profile: Profile,
        requestedLevel: Int,
        sessions: List<SessionRecord>,
        tests: List<PelvicTestRecord>,
        todayEpochDay: Long? = null,
        overrideConfirmed: Boolean = false,
    ): Profile = applyLevelChange(
        profile, requestedLevel,
        levelUpEligibility(profile, sessions, tests, todayEpochDay),
        overrideConfirmed,
    )

    // -- Onboarding tuning ------------------------------------------------
    // Self-rating suggests, evidence caps, isolation routes. A high
    // self-rating can suggest up to Level 3; a measured test hold below
    // that caps it (never raises it above the self-rating — confidence
    // matters for week 1); not being able to isolate the muscle always
    // starts at Level 1 with the find-the-muscle guide first.

    enum class OnboardingRoute { GUIDE_FIRST, FIRST_SESSION }

    data class OnboardingPlan(
        val recommendedLevel: Int,
        /** Starting prescription, gentled for beginners (see reasons). */
        val prescription: Prescription,
        val guideFirst: Boolean,
        val route: OnboardingRoute,
        val reasons: List<String>,
        val summary: String,
    )

    fun onboardingPlan(
        selfRating: Int,
        canIsolate: Boolean?,
        latestTestHoldSec: Int? = null,
        ageBand: String? = null,
    ): OnboardingPlan {
        val rating = selfRating.coerceIn(1, 5)
        val ratingLevel = when (rating) {
            1, 2 -> 1
            3, 4 -> 2
            else -> MAX_STARTING_LEVEL
        }
        val testLevel = latestTestHoldSec?.let { hold ->
            (prescriptions.lastOrNull { it.holdSec <= hold }?.level ?: 1)
                .coerceAtMost(MAX_STARTING_LEVEL)
        }
        val guideFirst = canIsolate != true
        val level = when {
            guideFirst -> 1
            testLevel != null -> min(ratingLevel, testLevel)
            else -> ratingLevel
        }

        val base = prescriptions[level - 1]
        // Age band is used, not just collected: 60+ starts gentled.
        // (No invented age norms — just a conservative first dose,
        // published here and applied for the first sessions.)
        val ageGentled = ageBand?.trim() == "60+"
        val gentled = guideFirst || rating == 1 || ageGentled
        val prescription = if (gentled) gentled(base) else base

        val reasons = mutableListOf<String>()
        reasons += "Self-rating $rating of 5 suggests starting at Level $ratingLevel."
        if (testLevel != null) {
            reasons += "Pelvic test hold ${latestTestHoldSec}s supports up to " +
                "Level $testLevel; the lower of the two wins."
        }
        if (guideFirst) {
            reasons += if (canIsolate == false) {
                "Not sure you can isolate the muscle yet — find-the-muscle guide " +
                    "first, then Level 1, so you train the right muscle from day one."
            } else {
                "Isolation not confirmed — find-the-muscle guide first, then Level 1."
            }
        }
        if (ageGentled) {
            reasons += "Age band 60+ — first sessions start gentler; " +
                "the level itself is unchanged."
        }
        if (gentled) {
            reasons += "First $GENTLED_ONBOARDING_SESSIONS sessions are gentled " +
                "(${prescription.reps} reps, ${prescription.holdSec}s holds) " +
                "while the habit forms — this dose is what the player runs."
        }

        val summary = "Start at Level $level · ${base.name}" +
            if (guideFirst) ", after the find-the-muscle guide." else "."
        return OnboardingPlan(
            recommendedLevel = level,
            prescription = prescription,
            guideFirst = guideFirst,
            route = if (guideFirst) OnboardingRoute.GUIDE_FIRST
            else OnboardingRoute.FIRST_SESSION,
            reasons = reasons,
            summary = summary,
        )
    }

    fun onboardingPlan(profile: Profile, latestTestHoldSec: Int? = null): OnboardingPlan =
        onboardingPlan(
            profile.selfRating, profile.canIsolate, latestTestHoldSec, profile.ageBand,
        )

    fun startingLevel(
        selfRating: Int,
        canIsolate: Boolean?,
        latestTestHoldSec: Int? = null,
    ): Int = onboardingPlan(selfRating, canIsolate, latestTestHoldSec).recommendedLevel

    // -- Daily load cap ---------------------------------------------------
    // A suggested ceiling, not a medical limit: copy says "suggested"
    // and "consider resting", never diagnoses overtraining. Discomfort
    // always escalates straight to rest-suggested, whatever the counts.

    enum class DailyLoadStatus { OK, NEAR_CAP, OVER_CAP, REST_SUGGESTED }

    data class DailyLoadCap(val level: Int, val maxSessions: Int, val maxMinutes: Int)

    data class DailyLoadAssessment(
        val status: DailyLoadStatus,
        val level: Int,
        val sessionsToday: Int,
        /** Today's counted training minutes, rounded up. */
        val minutesToday: Int,
        val cap: DailyLoadCap,
        val discomfortReported: Boolean,
        val restSuggested: Boolean,
        /** False at/over cap or after discomfort: advise against another. */
        val anotherSessionAdvised: Boolean,
        val reasons: List<String>,
        val suggestion: String,
    ) {
        val sessionsRemaining: Int get() = max(0, cap.maxSessions - sessionsToday)
        val minutesRemaining: Int get() = max(0, cap.maxMinutes - minutesToday)
        val overCap: Boolean
            get() = sessionsToday > cap.maxSessions || minutesToday > cap.maxMinutes
    }

    /**
     * Suggested daily ceiling by level. Session cap is always at least
     * the planned sessions + 1, so following the plan never warns.
     */
    fun suggestedDailyCap(level: Int, sessionsPerDay: Int = 2): DailyLoadCap {
        val clamped = level.coerceIn(1, prescriptions.size)
        val baseSessions = listOf(4, 4, 5, 5, 6)[clamped - 1]
        val baseMinutes = listOf(12, 15, 20, 25, 30)[clamped - 1]
        return DailyLoadCap(
            level = clamped,
            maxSessions = max(baseSessions, sessionsPerDay.coerceIn(1, 4) + 1),
            maxMinutes = baseMinutes,
        )
    }

    fun dailyLoadAssessment(
        profile: Profile,
        sessions: List<SessionRecord>,
        todayEpochDay: Long,
        discomfortToday: Boolean = false,
    ): DailyLoadAssessment = dailyLoadAssessment(
        profile.level, profile.sessionsPerDay, sessions, todayEpochDay, discomfortToday,
    )

    /**
     * Today's pelvic-training load vs the suggested cap. Counts Kegel
     * and quick sessions only (breathing/body/test are not pelvic load);
     * an ended-early session counts once it ran 30s+, because load is
     * load. Discomfort is taken from [discomfortToday] or derived from
     * today's end reasons ("Discomfort" / "pain"), and escalates the
     * result to [DailyLoadStatus.REST_SUGGESTED] regardless of counts.
     * Call before starting a session to warn, and after finishing one
     * to suggest rest.
     */
    fun dailyLoadAssessment(
        level: Int,
        sessionsPerDay: Int,
        sessions: List<SessionRecord>,
        todayEpochDay: Long,
        discomfortToday: Boolean = false,
    ): DailyLoadAssessment {
        val cap = suggestedDailyCap(level, sessionsPerDay)
        val todaysTraining = sessions.filter {
            it.epochDay == todayEpochDay &&
                (it.type == SessionType.KEGEL || it.type == SessionType.QUICK_60)
        }
        val counted = todaysTraining.filter { it.completed || it.durationSec >= 30 }
        val sessionsToday = counted.size
        val secondsToday = counted.sumOf { max(0, it.durationSec) }
        val minutesToday = (secondsToday + 59) / 60
        val discomfort = discomfortToday || todaysTraining.any { s ->
            val reason = s.endReason?.lowercase() ?: ""
            "discomfort" in reason || "pain" in reason
        }

        val over = sessionsToday > cap.maxSessions || minutesToday > cap.maxMinutes
        val atCap = sessionsToday >= cap.maxSessions || minutesToday >= cap.maxMinutes
        val near = sessionsToday >= cap.maxSessions - 1 ||
            minutesToday >= (cap.maxMinutes * 0.8).roundToInt()
        val status = when {
            discomfort -> DailyLoadStatus.REST_SUGGESTED
            over -> DailyLoadStatus.OVER_CAP
            near -> DailyLoadStatus.NEAR_CAP
            else -> DailyLoadStatus.OK
        }
        val restSuggested = discomfort || over || atCap
        val anotherAdvised = !discomfort && !atCap

        val reasons = mutableListOf(
            "$sessionsToday of up to ${cap.maxSessions} suggested sessions today " +
                "at Level ${cap.level}.",
            "$minutesToday of up to ${cap.maxMinutes} suggested minutes today.",
        )
        if (discomfort) {
            reasons += "Discomfort was reported today — that overrides the counts."
        }

        val suggestion = when (status) {
            DailyLoadStatus.OK ->
                "Within today's suggested load. Train as planned."
            DailyLoadStatus.NEAR_CAP ->
                if (atCap) {
                    "You've reached today's suggested load for Level ${cap.level}. " +
                        "Consider resting until tomorrow — recovery is part of training."
                } else {
                    "Close to today's suggested load for Level ${cap.level}. " +
                        "One more short session at most, then rest."
                }
            DailyLoadStatus.OVER_CAP ->
                "Above today's suggested load for Level ${cap.level} " +
                    "(${cap.maxSessions} sessions / ${cap.maxMinutes} minutes). " +
                    "Consider resting until tomorrow — more is not always better here."
            DailyLoadStatus.REST_SUGGESTED ->
                "Rest for today. If discomfort keeps happening, consider talking " +
                    "to a clinician before training again."
        }

        return DailyLoadAssessment(
            status = status,
            level = cap.level,
            sessionsToday = sessionsToday,
            minutesToday = minutesToday,
            cap = cap,
            discomfortReported = discomfort,
            restSuggested = restSuggested,
            anotherSessionAdvised = anotherAdvised,
            reasons = reasons,
            suggestion = suggestion,
        )
    }

    /** Monday (epoch day) of the Mon–Sun week containing [epochDay]. */
    fun mondayOf(epochDay: Long): Long {
        val date = LocalDate.ofEpochDay(epochDay)
        return epochDay - (date.dayOfWeek.value - 1)
    }

    /**
     * Whether a session record credits the streak day. Any completed
     * session type counts — including a pelvic TEST logged via
     * [pelvicTestSessionRecord] and BODY once the fitness player logs
     * it. (Breathing completion integrity is the player lane's job;
     * this only defines the credit rule.)
     */
    fun isStreakCrediting(record: SessionRecord): Boolean = record.completed

    /**
     * Session record for a completed pelvic test, so the test day
     * earns streak credit like any other plan task. TEST records are
     * excluded from adaptation, the level gate, daily load and the
     * daily plan count by their existing type filters.
     * AppNav's pelvic-test save stores this alongside addTest.
     */
    fun pelvicTestSessionRecord(
        epochDay: Long,
        level: Int,
        longestHoldSec: Int,
    ): SessionRecord = SessionRecord(
        epochDay = epochDay,
        type = SessionType.TEST,
        level = level.coerceIn(1, prescriptions.size),
        squeezes = 1,
        longestHoldSec = longestHoldSec.coerceAtLeast(0),
        durationSec = longestHoldSec.coerceAtLeast(0),
        completed = true,
    )

    /**
     * Streaks with freezes (Habit doc: never miss twice, planned rest
     * is safe; freeze mechanic from the original app).
     *
     * Two freeze sources, simulated day-by-day from the first trained
     * day to today:
     * - **Weekly free freeze**: 1 per Mon–Sun week, granted from day
     *   one (week 1 included — the highest-churn week is protected),
     *   use-it-or-lose-it. It belongs to the week of the *missed* day,
     *   so a Sunday miss spends that week's freeze and a Monday miss
     *   spends the new week's; it never banks across weeks.
     * - **Banked freezes**: earn 1 per 7 consecutive trained/rest
     *   days, hold at most 2. A bonus on top of the weekly freeze.
     *
     * Rules:
     * - A day is "trained" if any session type was completed that day
     *   ([isStreakCrediting]); planned rest counts after training starts.
     * - A freeze auto-applies only to a *single* missed day (the next
     *   day is trained/rest, or is today and still pending) and only
     *   while a streak is active. The weekly freeze is spent before a
     *   banked one (it expires first). A longer break ends the streak
     *   and wastes no freeze — and because this is a pure simulation,
     *   a provisional freeze for yesterday is simply not spent if
     *   today is missed too. No double-spend is possible.
     * - Today, if not yet trained, neither breaks the streak nor
     *   spends a freeze on itself.
     * - Freeze days count in streak length but not toward earning the
     *   next banked freeze; crucially the earn counter is *preserved*
     *   across a freeze day (6 adherent days + freeze + 1 adherent day
     *   still earns), it is only reset by a real break.
     */
    fun streakState(
        sessions: List<SessionRecord>,
        restDays: Set<Long>,
        todayEpochDay: Long,
    ): StreakState {
        val trainedDays = sessions
            .filter { isStreakCrediting(it) && it.epochDay <= todayEpochDay }
            .map { it.epochDay }
            .toSet()
        if (trainedDays.isEmpty()) {
            // Day one protection exists before the first session: this
            // week's free freeze is already granted.
            return StreakState(
                freezesAvailable = 1,
                restDays = restDays,
                trainedDays = emptySet(),
                weeklyFreezeAvailable = true,
            )
        }
        val rest = restDays.filter { it <= todayEpochDay }.toSet()

        var bankedFreezes = 0
        val weeklyUsedDays = mutableSetOf<Long>()
        val bankedUsedDays = mutableSetOf<Long>()
        val weeklyUsedWeeks = mutableSetOf<Long>()
        var streakLength = 0
        var longest = 0
        var earnCounter = 0
        var started = false

        var day = trainedDays.min()
        while (day <= todayEpochDay) {
            val isTrained = day in trainedDays
            val isRest = day in rest
            when {
                isTrained || (isRest && started) -> {
                    started = true
                    streakLength++
                    earnCounter++
                    if (earnCounter >= FREEZE_EARN_DAYS) {
                        if (bankedFreezes < FREEZE_MAX_HELD) bankedFreezes++
                        earnCounter = 0
                    }
                }
                day == todayEpochDay -> {
                    // Today is still pending: streak stands as of yesterday.
                }
                else -> {
                    // A missed day in the past.
                    val nextDay = day + 1
                    val isSingleMiss = nextDay in trainedDays || nextDay in rest ||
                        nextDay == todayEpochDay
                    val missedWeek = mondayOf(day)
                    when {
                        started && streakLength > 0 && isSingleMiss &&
                            missedWeek !in weeklyUsedWeeks -> {
                            // Weekly free freeze first: it expires Sunday.
                            weeklyUsedWeeks += missedWeek
                            weeklyUsedDays += day
                            streakLength++
                            // Earn counter preserved across the freeze day.
                        }
                        started && streakLength > 0 && isSingleMiss &&
                            bankedFreezes > 0 -> {
                            bankedFreezes--
                            bankedUsedDays += day
                            streakLength++
                            // Earn counter preserved across the freeze day.
                        }
                        else -> {
                            streakLength = 0
                            earnCounter = 0
                        }
                    }
                }
            }
            if (streakLength > longest) longest = streakLength
            day++
        }

        val weeklyAvailable = mondayOf(todayEpochDay) !in weeklyUsedWeeks
        return StreakState(
            currentStreak = streakLength,
            longestStreak = longest,
            freezesAvailable = bankedFreezes + if (weeklyAvailable) 1 else 0,
            freezesUsedDays = weeklyUsedDays + bankedUsedDays,
            restDays = restDays,
            trainedDays = trainedDays,
            bankedFreezes = bankedFreezes,
            weeklyFreezeAvailable = weeklyAvailable,
            weeklyFreezeUsedDays = weeklyUsedDays,
            bankedFreezeUsedDays = bankedUsedDays,
        )
    }

    /**
     * Published freeze rules in one honest paragraph, with the user's
     * actual balance. Used by Progress/calendar copy so the mechanic
     * is never a mystery.
     */
    fun freezeSummary(streak: StreakState): String {
        val weekly = if (streak.weeklyFreezeAvailable) {
            "This week's free freeze is still available"
        } else {
            "This week's free freeze is used — a new one arrives Monday"
        }
        val banked = when (streak.bankedFreezes) {
            0 -> "no banked freezes yet (earn one per 7 adherent days, hold up to 2)"
            1 -> "1 banked freeze held"
            else -> "${streak.bankedFreezes} banked freezes held"
        }
        return "One free freeze every Mon–Sun week from day one, plus " +
            "banked freezes you earn. A freeze auto-covers a single " +
            "missed day so the streak survives; it never covers two in " +
            "a row. $weekly; $banked."
    }

    /**
     * Transparent 0–100 strength score. Only real, logged data moves it:
     * level (25) + trained days, capped at 28 (30) + best hold, capped at
     * 20s (25) + completed sessions, capped at 60 (20). The explanation
     * shows every component so the number is never a mystery. This is
     * the only summary number — no separate points currency (see the
     * level-up gate section for why).
     */
    fun strengthScore(
        profile: Profile,
        sessions: List<SessionRecord>,
        tests: List<PelvicTestRecord>,
    ): StrengthScore {
        val level = profile.level.coerceIn(1, prescriptions.size)
        val levelPoints = (level.toDouble() / prescriptions.size * 25).roundToInt()

        val completed = sessions.filter { it.completed }
        val trainedDays = completed.map { it.epochDay }.toSet().size
        val consistencyPoints = (min(trainedDays, 28).toDouble() / 28 * 30).roundToInt()

        val bestHoldSec = max(
            tests.maxOfOrNull { it.longestHoldSec } ?: 0,
            completed.maxOfOrNull { it.longestHoldSec } ?: 0,
        )
        val holdPoints = (min(bestHoldSec, 20).toDouble() / 20 * 25).roundToInt()

        val volumePoints = (min(completed.size, 60).toDouble() / 60 * 20).roundToInt()

        val score = min(100, levelPoints + consistencyPoints + holdPoints + volumePoints)
        val explanation =
            "Level $level of ${prescriptions.size} ($levelPoints pts) · " +
                "$trainedDays trained ${plural(trainedDays, "day")} ($consistencyPoints pts) · " +
                "best hold ${bestHoldSec}s ($holdPoints pts) · " +
                "${completed.size} completed ${plural(completed.size, "session")} ($volumePoints pts). " +
                "Based only on your logged training."
        return StrengthScore(score = score, explanation = explanation)
    }

    /**
     * Strength-score change caused by [record]: score with the record
     * minus score without it, from the same published components.
     * [sessions] may or may not already contain [record]. This is the
     * honest per-session reward signal (no points currency): often 0
     * or +1, and the complete screen should only celebrate a real
     * move. The complete screen shows [scoreDeltaSentence] when the
     * session is rated Easy.
     */
    fun strengthScoreDelta(
        profile: Profile,
        record: SessionRecord,
        sessions: List<SessionRecord>,
        tests: List<PelvicTestRecord>,
    ): Int {
        val without = sessions.filterNot {
            it.id == record.id && it.epochDay == record.epochDay && record.id != 0L
        }
        val before = strengthScore(profile, without, tests).score
        val after = strengthScore(profile, without + record, tests).score
        return after - before
    }

    /** "+1 strength score" copy, or null when the score did not move. */
    fun scoreDeltaSentence(delta: Int): String? = when {
        delta > 0 -> "+$delta strength score — earned by this session."
        delta < 0 -> "$delta strength score."
        else -> null
    }

    /**
     * One specific, honest sentence for the session-complete screen.
     * [sessions] may or may not already contain [record]; both are handled.
     */
    fun completionSentence(
        record: SessionRecord,
        sessions: List<SessionRecord>,
        streak: StreakState,
    ): String {
        val squeezePart = "${record.squeezes} ${plural(record.squeezes, "squeeze")}"
        val dayPart = if (streak.currentStreak > 0) "Day ${streak.currentStreak} — " else ""

        // Breathing/body/test records carry no squeezes; name the work
        // that actually happened instead of "0 squeezes".
        if (record.type != SessionType.KEGEL && record.type != SessionType.QUICK_60) {
            val what = when (record.type) {
                SessionType.BREATHING -> "Breathing session"
                SessionType.BODY -> "Body program"
                SessionType.TEST -> "Pelvic test"
                else -> "Session"
            }
            val minutes = max(1, (record.durationSec + 59) / 60)
            return if (record.completed) {
                "$dayPart$what done — $minutes ${plural(minutes, "minute")} " +
                    "that count toward today."
            } else {
                "${dayPart}$what ended early — the minutes you did still count."
            }
        }

        if (!record.completed) {
            return "${dayPart}Session ended early — $squeezePart still count."
        }

        val priorSessions = sessions.filter { it.id != record.id || it.epochDay != record.epochDay }
        val isLongestHoldYet = record.longestHoldSec > 0 &&
            priorSessions.isNotEmpty() &&
            priorSessions.all { it.longestHoldSec < record.longestHoldSec }

        return if (isLongestHoldYet) {
            "$dayPart$squeezePart, your longest hold yet at " +
                "${record.longestHoldSec} ${plural(record.longestHoldSec, "second")}."
        } else {
            val totalCompleted = sessions.count { it.completed } +
                if (sessions.any { it.id == record.id && it.epochDay == record.epochDay }) 0 else 1
            "$dayPart$squeezePart. That's $totalCompleted completed " +
                "${plural(totalCompleted, "session")}."
        }
    }

    /** Trained days (any completed session type) in the Mon–Sun week containing today. */
    fun weekDone(sessions: List<SessionRecord>, todayEpochDay: Long): Int {
        val today = LocalDate.ofEpochDay(todayEpochDay)
        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
        val mondayEpochDay = monday.toEpochDay()
        return sessions
            .filter { it.completed && it.epochDay in mondayEpochDay..todayEpochDay }
            .map { it.epochDay }
            .toSet()
            .size
    }

    private fun plural(count: Int, word: String): String =
        if (count == 1) word else word + "s"
}
