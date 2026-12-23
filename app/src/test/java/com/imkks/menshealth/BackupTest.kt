package com.imkks.menshealth

import com.imkks.menshealth.data.BackupCodec
import com.imkks.menshealth.data.BackupData
import com.imkks.menshealth.domain.Anchor
import com.imkks.menshealth.domain.CalculatorResultRecord
import com.imkks.menshealth.domain.CalculatorTone
import com.imkks.menshealth.domain.ChallengeRun
import com.imkks.menshealth.domain.ChallengeState
import com.imkks.menshealth.domain.CueMode
import com.imkks.menshealth.domain.Difficulty
import com.imkks.menshealth.domain.Goal
import com.imkks.menshealth.domain.GoalCheckin
import com.imkks.menshealth.domain.KnowledgeAttempt
import com.imkks.menshealth.domain.LibraryItemState
import com.imkks.menshealth.domain.PelvicTestRecord
import com.imkks.menshealth.domain.Profile
import com.imkks.menshealth.domain.SessionRecord
import com.imkks.menshealth.domain.SessionType
import com.imkks.menshealth.domain.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BackupTest {

    private val monday: Long = LocalDate.of(2026, 12, 21).toEpochDay()

    private fun sample(): BackupData = BackupData(
        profile = Profile(
            goal = Goal.STAMINA,
            anchor = Anchor.TEETH,
            anchorMinuteOfDay = 450,
            sessionsPerDay = 3,
            ageBand = "46–60",
            selfRating = 4,
            canIsolate = true,
            onboardingDone = true,
            level = 3,
            cueMode = CueMode.TONES,
            discreetNotifications = false,
            remindersEnabled = true,
            themeMode = ThemeMode.SYSTEM,
            wifiOnlyDownloads = false,
            quietStartMinute = 23 * 60,
            quietEndMinute = 6 * 60 + 30,
            reminderDaysMask = 0b0111110,
            secondNudgeEnabled = false,
            comebackDismissedForEpochDay = monday - 3,
        ),
        sessions = listOf(
            SessionRecord(
                id = 1, epochDay = monday, type = SessionType.KEGEL, level = 3,
                squeezes = 20, longestHoldSec = 6, durationSec = 240,
                completed = true, difficulty = Difficulty.EASY, endReason = null,
            ),
            SessionRecord(
                id = 2, epochDay = monday + 1, type = SessionType.QUICK_60, level = 3,
                squeezes = 9, longestHoldSec = 3, durationSec = 45,
                completed = false, difficulty = null,
                endReason = "stopped \"early\" \\ test\nline",
            ),
        ),
        tests = listOf(
            PelvicTestRecord(id = 1, epochDay = monday, longestHoldSec = 6, reps = 5),
        ),
        restDays = setOf(monday + 2, monday + 5),
        libraryState = listOf(
            LibraryItemState(
                itemId = "podcast-1", itemType = "podcast", saved = true,
                progress = 0.5f, positionSec = 300, completed = false,
                updatedEpochDay = monday,
            ),
        ),
        challenges = listOf(
            ChallengeState(
                challengeId = "sleep", joinedEpochDay = monday,
                checkinDays = setOf(monday, monday + 1),
                archivedRuns = listOf(
                    ChallengeRun(
                        joinedEpochDay = monday - 14,
                        checkinDays = setOf(monday - 14, monday - 13),
                        archivedEpochDay = monday - 7,
                    ),
                ),
            ),
            ChallengeState(challengeId = "steps", joinedEpochDay = null),
        ),
        knowledge = listOf(
            KnowledgeAttempt(id = 1, epochDay = monday, score = 6, total = 8, groupId = "F1", level = 1),
        ),
        goalCheckins = listOf(
            GoalCheckin(
                id = 1, epochDay = monday, control = 3, confidence = 4, urinary = 2,
            ),
        ),
        calculatorResults = listOf(
            CalculatorResultRecord(
                slug = "kegel-hold-time", epochDay = monday, score = 12,
                maxScore = 20, bracketLabel = null, tierKey = null,
                tierName = "Building", tone = CalculatorTone.NEUTRAL,
                answers = mapOf("hold_seconds" to 12.0, "quick_flicks" to 8.0),
            ),
            CalculatorResultRecord(
                slug = "matrix-one", epochDay = monday + 1, score = null,
                maxScore = null, bracketLabel = "30 – 44", tierKey = "over_active",
                tierName = "Over-active", tone = CalculatorTone.WARN,
                answers = mapOf("age" to 35.0),
            ),
        ),
    )

    @Test
    fun roundTrip_preservesEverything() {
        val original = sample()
        val decoded = BackupCodec.decode(BackupCodec.encode(original)).getOrThrow()
        assertEquals(original, decoded)
    }

    @Test
    fun roundTrip_emptyData() {
        val original = BackupData(
            profile = Profile(),
            sessions = emptyList(),
            tests = emptyList(),
            restDays = emptySet(),
            libraryState = emptyList(),
            challenges = emptyList(),
            knowledge = emptyList(),
            goalCheckins = emptyList(),
        )
        assertEquals(original, BackupCodec.decode(BackupCodec.encode(original)).getOrThrow())
    }

    @Test
    fun decode_rejectsGarbage() {
        for (garbage in listOf(
            "",
            "not json at all",
            "{",
            "{\"version\":1,\"profile\":{}} trailing",
            "[1,2,3]",
            "{\"version\":\"one\",\"profile\":{}}",
            "{\"profile\":{}}", // no version
        )) {
            assertTrue(
                "should reject: $garbage",
                BackupCodec.decode(garbage).isFailure,
            )
        }
    }

    @Test
    fun decode_rejectsUnknownVersionAndWrongApp() {
        assertTrue(
            BackupCodec.decode("{\"app\":\"menshealth\",\"version\":99,\"profile\":{}}")
                .isFailure,
        )
        assertTrue(
            BackupCodec.decode("{\"app\":\"other\",\"version\":1,\"profile\":{}}")
                .isFailure,
        )
    }

    @Test
    fun decode_rejectsMalformedEntries() {
        // Unknown enum value.
        assertTrue(
            BackupCodec.decode(
                "{\"version\":1,\"profile\":{\"goal\":\"NOPE\"}}",
            ).isFailure,
        )
        // Session without epochDay.
        assertTrue(
            BackupCodec.decode(
                "{\"version\":1,\"profile\":{},\"sessions\":[{\"type\":\"KEGEL\"}]}",
            ).isFailure,
        )
        // Wrong type for a collection.
        assertTrue(
            BackupCodec.decode(
                "{\"version\":1,\"profile\":{},\"sessions\":42}",
            ).isFailure,
        )
        // Unterminated string.
        assertTrue(
            BackupCodec.decode("{\"version\":1,\"profile\":{\"ageBand\":\"31}")
                .isFailure,
        )
    }

    @Test
    fun decode_clampsOutOfRangeValues() {
        val json = """
            {"app":"menshealth","version":1,
             "profile":{"level":99,"sessionsPerDay":0,"anchorMinuteOfDay":5000,
                        "reminderDaysMask":999,"selfRating":-3},
             "sessions":[{"epochDay":$monday,"type":"KEGEL","level":0,
                          "squeezes":-5,"durationSec":-10,"completed":true}],
             "libraryState":[{"itemId":"a","progress":7.5}],
             "knowledge":[{"epochDay":$monday,"score":50,"total":8}],
             "goalCheckins":[{"epochDay":$monday,"control":0,"confidence":9,"urinary":3}]}
        """.trimIndent()
        val data = BackupCodec.decode(json).getOrThrow()
        assertEquals(5, data.profile.level)
        assertEquals(1, data.profile.sessionsPerDay)
        assertEquals(1439, data.profile.anchorMinuteOfDay)
        assertEquals(0b1111111, data.profile.reminderDaysMask)
        assertEquals(0, data.profile.selfRating)
        assertEquals(1, data.sessions.single().level)
        assertEquals(0, data.sessions.single().squeezes)
        assertEquals(0, data.sessions.single().durationSec)
        assertEquals(1f, data.libraryState.single().progress, 0.001f)
        assertEquals(8, data.knowledge.single().score)
        assertEquals(1, data.goalCheckins.single().control)
        assertEquals(5, data.goalCheckins.single().confidence)
    }

    @Test
    fun decode_missingCollectionsDefaultEmpty_unknownFieldsIgnored() {
        val data = BackupCodec.decode(
            "{\"version\":1,\"futureField\":[1,2],\"profile\":{\"level\":2,\"new\":true}}",
        ).getOrThrow()
        assertEquals(2, data.profile.level)
        assertTrue(data.sessions.isEmpty())
        assertTrue(data.restDays.isEmpty())
        assertTrue(data.challenges.isEmpty())
    }

    @Test
    fun decode_oldBackupWithoutNewFields_stillWorks() {
        val data = BackupCodec.decode(
            "{\"version\":1,\"profile\":{\"level\":2}," +
                "\"challenges\":[{\"challengeId\":\"sleep\",\"joinedEpochDay\":$monday," +
                "\"checkinDays\":[$monday]}]," +
                "\"knowledge\":[{\"epochDay\":$monday,\"score\":6,\"total\":8}]}",
        ).getOrThrow()
        assertTrue(data.calculatorResults.isEmpty())
        assertTrue(data.challenges.single().archivedRuns.isEmpty())
        assertEquals("F1", data.knowledge.single().groupId)
        assertEquals(1, data.knowledge.single().level)
        assertEquals(null, data.profile.comebackDismissedForEpochDay)
    }

    @Test
    fun decode_rejectsMalformedCalculatorResult() {
        assertTrue(
            BackupCodec.decode(
                "{\"version\":1,\"profile\":{},\"calculatorResults\":" +
                    "[{\"epochDay\":$monday,\"tone\":\"NOPE\"}]}",
            ).isFailure,
        )
        assertTrue(
            BackupCodec.decode(
                "{\"version\":1,\"profile\":{},\"calculatorResults\":" +
                    "[{\"slug\":\"x\",\"epochDay\":$monday," +
                    "\"answers\":{\"age\":\"old\"}}]}",
            ).isFailure,
        )
    }
}
