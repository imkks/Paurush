package com.imkks.menshealth.domain

enum class Goal(val label: String) {
    CONTROL("Control"), FIRMNESS("Firmness"), STAMINA("Stamina"),
    URINARY("Urinary health"), GENERAL("General health")
}

enum class Anchor(val label: String, val defaultMinuteOfDay: Int) {
    WAKE("After I wake up", 7 * 60),
    COFFEE("After coffee", 8 * 60 + 30),
    TEETH("After brushing teeth", 7 * 60 + 30),
    LUNCH("After lunch", 13 * 60),
    WORKOUT("After my workout", 18 * 60),
    SLEEP("Before sleep", 22 * 60)
}

enum class Difficulty { EASY, RIGHT, HARD }
enum class SessionType { KEGEL, QUICK_60, BREATHING, BODY, TEST }
enum class CueMode { TONES, VIBRATION, SILENT }
enum class ThemeMode { DARK, LIGHT, SYSTEM }

data class Profile(
    val goal: Goal = Goal.CONTROL,
    val anchor: Anchor = Anchor.COFFEE,
    val anchorMinuteOfDay: Int = Anchor.COFFEE.defaultMinuteOfDay,
    val sessionsPerDay: Int = 2,
    val ageBand: String = "31–45",
    val selfRating: Int = 2,
    val canIsolate: Boolean? = null,
    val onboardingDone: Boolean = false,
    val level: Int = 1,
    val cueMode: CueMode = CueMode.VIBRATION,
    val discreetNotifications: Boolean = true,
    val remindersEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val wifiOnlyDownloads: Boolean = true,
    val quietStartMinute: Int = 22 * 60,
    val quietEndMinute: Int = 7 * 60,
    /** Bit 0 = Monday .. bit 6 = Sunday. Default: every day. */
    val reminderDaysMask: Int = 0b1111111,
    val secondNudgeEnabled: Boolean = true,
    /**
     * Last-trained epoch day of the streak break whose comeback screen was
     * dismissed (see ProgressLogic.comeback). One dismissal covers that
     * whole break; a later break has a different key and may show again.
     * Persisted by AppRepository (DataStore long key); AppNav passes it
     * to ProgressLogic.comeback and saves it on every comeback exit.
     */
    val comebackDismissedForEpochDay: Long? = null,
)

data class Prescription(
    val level: Int,
    val name: String,
    val holdSec: Int,
    val relaxSec: Int,
    val reps: Int,
    val sets: Int,
    val quickFlicks: Int,
) {
    val durationSec: Int get() = sets * reps * (holdSec + relaxSec) + quickFlicks * 2
    val totalSqueezes: Int get() = sets * reps + quickFlicks
}

data class SessionRecord(
    val id: Long = 0,
    val epochDay: Long,
    val type: SessionType,
    val level: Int,
    val squeezes: Int,
    val longestHoldSec: Int,
    val durationSec: Int,
    val completed: Boolean,
    val difficulty: Difficulty? = null,
    val endReason: String? = null,
)

data class PelvicTestRecord(
    val id: Long = 0,
    val epochDay: Long,
    val longestHoldSec: Int,
    val reps: Int,
)

data class StreakState(
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    /**
     * Total freezes that would cover a single miss right now:
     * [bankedFreezes] + (1 if this week's free freeze is unused).
     * Kept as the single number existing UI (streak pill) reads.
     */
    val freezesAvailable: Int = 0,
    /** All days a freeze (weekly or banked) kept the streak. */
    val freezesUsedDays: Set<Long> = emptySet(),
    val restDays: Set<Long> = emptySet(),
    val trainedDays: Set<Long> = emptySet(),
    /** Earned freezes held in the bank (1 per 7 adherent days, max 2). */
    val bankedFreezes: Int = 0,
    /**
     * True when this Mon–Sun week's free freeze is still unused. Granted
     * every week from day one (original mechanic), use-it-or-lose-it:
     * it never banks into next week.
     */
    val weeklyFreezeAvailable: Boolean = false,
    /** Days covered by a weekly free freeze (subset of [freezesUsedDays]). */
    val weeklyFreezeUsedDays: Set<Long> = emptySet(),
    /** Days covered by a banked freeze (subset of [freezesUsedDays]). */
    val bankedFreezeUsedDays: Set<Long> = emptySet(),
)

data class DailyPlan(
    val epochDay: Long,
    val prescription: Prescription,
    val sessionsPlanned: Int,
    val sessionsDone: Int,
    val isRestDay: Boolean,
    val isReEntry: Boolean,
    val note: String,
)

data class StrengthScore(val score: Int, val explanation: String)

/** Per-item library state (saved / progress / resume), keyed by seed item id. */
data class LibraryItemState(
    val itemId: String,
    val itemType: String, // podcast | article | guide
    val saved: Boolean = false,
    /** 0f..1f read/listen progress. */
    val progress: Float = 0f,
    val positionSec: Int = 0,
    val completed: Boolean = false,
    val updatedEpochDay: Long = 0,
)

enum class DownloadState { QUEUED, DOWNLOADING, PAUSED, DONE, FAILED, CANCELLED }

data class DownloadRecord(
    val itemId: String,
    val packId: String,
    val relativePath: String,
    val state: DownloadState = DownloadState.QUEUED,
    val bytesDownloaded: Long = 0,
    val totalBytes: Long = 0,
    val localPath: String = "",
    val sha256: String = "",
    val updatedAtMillis: Long = 0,
)

/** One finished/left challenge run, kept as history — never deleted. */
data class ChallengeRun(
    val joinedEpochDay: Long,
    val checkinDays: Set<Long> = emptySet(),
    /** Day the run was left/archived, if it ended by leaving. */
    val archivedEpochDay: Long? = null,
)

data class ChallengeState(
    val challengeId: String,
    val joinedEpochDay: Long? = null,
    val checkinDays: Set<Long> = emptySet(),
    /**
     * Past runs of this challenge (completed, ended short, or left),
     * oldest first. Leaving/rejoining archives the current run here
     * instead of deleting it (ProgressLogic.leaveChallenge /
     * joinChallenge). Persisted in the challenge_runs table and in
     * backups (archivedRuns).
     */
    val archivedRuns: List<ChallengeRun> = emptyList(),
)

data class KnowledgeAttempt(
    val id: Long = 0,
    val epochDay: Long,
    val score: Int,
    val total: Int,
    /**
     * Knowledge group/level this attempt belongs to (original F1-L1
     * structure; see ProgressLogic.KnowledgeGroupRef). Defaults match
     * the current single flat set. Seed + Content parser supply
     * per-question group/level; AppRepository persists them on attempts.
     */
    val groupId: String = "F1",
    val level: Int = 1,
)

data class GoalCheckin(
    val id: Long = 0,
    val epochDay: Long,
    val control: Int,
    val confidence: Int,
    val urinary: Int,
)
