package com.imkks.menshealth.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.imkks.menshealth.domain.CalculatorResultRecord
import com.imkks.menshealth.domain.CalculatorTone
import com.imkks.menshealth.domain.ChallengeRun
import com.imkks.menshealth.domain.ChallengeState
import com.imkks.menshealth.domain.Difficulty
import com.imkks.menshealth.domain.DownloadRecord
import com.imkks.menshealth.domain.DownloadState
import com.imkks.menshealth.domain.GoalCheckin
import com.imkks.menshealth.domain.KnowledgeAttempt
import com.imkks.menshealth.domain.LibraryItemState
import com.imkks.menshealth.domain.ProgressLogic
import com.imkks.menshealth.domain.ThemeMode
import com.imkks.menshealth.domain.PelvicTestRecord
import com.imkks.menshealth.domain.Profile
import com.imkks.menshealth.domain.SessionRecord
import com.imkks.menshealth.domain.SessionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// ---------------------------------------------------------------------------
// Room entities. Enums are stored by name; unknown names fall back safely so
// a future/renamed value can never crash reading old data.
// ---------------------------------------------------------------------------

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val type: String,
    val level: Int,
    val squeezes: Int,
    val longestHoldSec: Int,
    val durationSec: Int,
    val completed: Boolean,
    val difficulty: String?,
    val endReason: String?,
)

@Entity(tableName = "tests")
data class PelvicTestEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val longestHoldSec: Int,
    val reps: Int,
)

@Entity(tableName = "rest_days")
data class RestDayEntity(
    @PrimaryKey val epochDay: Long,
)

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions ORDER BY epochDay ASC, id ASC")
    fun observeAll(): Flow<List<SessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SessionEntity): Long

    @Query("UPDATE sessions SET difficulty = :difficulty WHERE id = :id")
    suspend fun setDifficulty(id: Long, difficulty: String)

    @Query("DELETE FROM sessions")
    suspend fun deleteAll()
}

@Dao
interface PelvicTestDao {
    @Query("SELECT * FROM tests ORDER BY epochDay ASC, id ASC")
    fun observeAll(): Flow<List<PelvicTestEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PelvicTestEntity): Long

    @Query("DELETE FROM tests")
    suspend fun deleteAll()
}

@Dao
interface RestDayDao {
    @Query("SELECT * FROM rest_days ORDER BY epochDay ASC")
    fun observeAll(): Flow<List<RestDayEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: RestDayEntity)

    @Query("DELETE FROM rest_days")
    suspend fun deleteAll()
}

@Entity(tableName = "library_state")
data class LibraryStateEntity(
    @PrimaryKey val itemId: String,
    val itemType: String,
    val saved: Boolean,
    val progress: Float,
    val positionSec: Int,
    val completed: Boolean,
    val updatedEpochDay: Long,
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val itemId: String,
    val packId: String,
    val relativePath: String,
    val state: String,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val localPath: String,
    val sha256: String,
    val updatedAtMillis: Long,
)

@Entity(tableName = "challenge_state")
data class ChallengeStateEntity(
    @PrimaryKey val challengeId: String,
    val joinedEpochDay: Long?,
)

@Entity(tableName = "challenge_checkins", primaryKeys = ["challengeId", "epochDay"])
data class ChallengeCheckinEntity(val challengeId: String, val epochDay: Long)

@Entity(tableName = "knowledge_attempts")
data class KnowledgeAttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val score: Int,
    val total: Int,
    val groupId: String = "F1",
    val level: Int = 1,
)

/** One archived (finished/left) challenge run; history is never deleted. */
@Entity(tableName = "challenge_runs")
data class ChallengeRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val challengeId: String,
    val joinedEpochDay: Long,
    /** Sorted comma-separated epoch days (same encoding as tip read days). */
    val checkinDaysCsv: String,
    val endedEpochDay: Long?,
)

/** One completed calculator run; answers kept for audit/re-scoring. */
@Entity(tableName = "calculator_results")
data class CalculatorResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val slug: String,
    val epochDay: Long,
    val score: Int?,
    val maxScore: Int?,
    val bracketLabel: String?,
    val tierKey: String?,
    val tierName: String,
    val tone: String,
    val answersJson: String,
)

@Entity(tableName = "goal_checkins")
data class GoalCheckinEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val control: Int,
    val confidence: Int,
    val urinary: Int,
)

@Dao
interface LibraryStateDao {
    @Query("SELECT * FROM library_state") fun observeAll(): Flow<List<LibraryStateEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(e: LibraryStateEntity)
    @Query("DELETE FROM library_state") suspend fun deleteAll()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads") fun observeAll(): Flow<List<DownloadEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(e: DownloadEntity)
    @Query("DELETE FROM downloads WHERE itemId = :itemId") suspend fun delete(itemId: String)
    @Query("DELETE FROM downloads") suspend fun deleteAll()
}

@Dao
interface ChallengeDao {
    @Query("SELECT * FROM challenge_state") fun observeStates(): Flow<List<ChallengeStateEntity>>
    @Query("SELECT * FROM challenge_checkins") fun observeCheckins(): Flow<List<ChallengeCheckinEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertState(e: ChallengeStateEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertCheckin(e: ChallengeCheckinEntity)
    @Query("DELETE FROM challenge_state WHERE challengeId = :id") suspend fun deleteState(id: String)
    @Query("DELETE FROM challenge_checkins WHERE challengeId = :id") suspend fun deleteCheckins(id: String)
    @Query("DELETE FROM challenge_state") suspend fun deleteAllStates()
    @Query("DELETE FROM challenge_checkins") suspend fun deleteAllCheckins()
    @Query("SELECT * FROM challenge_state WHERE challengeId = :id")
    suspend fun state(id: String): ChallengeStateEntity?
    @Query("SELECT * FROM challenge_checkins WHERE challengeId = :id")
    suspend fun checkins(id: String): List<ChallengeCheckinEntity>
    @Query("DELETE FROM challenge_checkins WHERE challengeId = :id AND epochDay = :day")
    suspend fun deleteCheckin(id: String, day: Long)
    @Query("SELECT * FROM challenge_runs ORDER BY joinedEpochDay ASC, id ASC")
    fun observeRuns(): Flow<List<ChallengeRunEntity>>
    @Query("SELECT * FROM challenge_runs WHERE challengeId = :id ORDER BY joinedEpochDay ASC, id ASC")
    suspend fun runs(id: String): List<ChallengeRunEntity>
    @Insert suspend fun insertRun(e: ChallengeRunEntity): Long
    @Query("DELETE FROM challenge_runs") suspend fun deleteAllRuns()
}

@Dao
interface CalculatorDao {
    @Query("SELECT * FROM calculator_results ORDER BY epochDay ASC, id ASC")
    fun observeAll(): Flow<List<CalculatorResultEntity>>
    @Insert suspend fun insert(e: CalculatorResultEntity): Long
    @Query("DELETE FROM calculator_results") suspend fun deleteAll()
}

@Dao
interface KnowledgeDao {
    @Query("SELECT * FROM knowledge_attempts ORDER BY epochDay ASC, id ASC")
    fun observeAll(): Flow<List<KnowledgeAttemptEntity>>
    @Insert suspend fun insert(e: KnowledgeAttemptEntity): Long
    @Query("DELETE FROM knowledge_attempts") suspend fun deleteAll()
}

@Dao
interface GoalCheckinDao {
    @Query("SELECT * FROM goal_checkins ORDER BY epochDay ASC, id ASC")
    fun observeAll(): Flow<List<GoalCheckinEntity>>
    @Insert suspend fun insert(e: GoalCheckinEntity): Long
    @Query("DELETE FROM goal_checkins") suspend fun deleteAll()
}

@Database(
    entities = [
        SessionEntity::class, PelvicTestEntity::class, RestDayEntity::class,
        LibraryStateEntity::class, DownloadEntity::class,
        ChallengeStateEntity::class, ChallengeCheckinEntity::class,
        KnowledgeAttemptEntity::class, GoalCheckinEntity::class,
        ChallengeRunEntity::class, CalculatorResultEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun pelvicTestDao(): PelvicTestDao
    abstract fun restDayDao(): RestDayDao
    abstract fun libraryStateDao(): LibraryStateDao
    abstract fun downloadDao(): DownloadDao
    abstract fun challengeDao(): ChallengeDao
    abstract fun knowledgeDao(): KnowledgeDao
    abstract fun goalCheckinDao(): GoalCheckinDao
    abstract fun calculatorDao(): CalculatorDao
}

// Profile + settings live in DataStore Preferences (single small record).
private val Context.profileDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "profile",
)

private object ProfileKeys {
    val GOAL = stringPreferencesKey("goal")
    val ANCHOR = stringPreferencesKey("anchor")
    val ANCHOR_MINUTE_OF_DAY = intPreferencesKey("anchor_minute_of_day")
    val SESSIONS_PER_DAY = intPreferencesKey("sessions_per_day")
    val AGE_BAND = stringPreferencesKey("age_band")
    val SELF_RATING = intPreferencesKey("self_rating")
    val CAN_ISOLATE = booleanPreferencesKey("can_isolate")
    val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    val LEVEL = intPreferencesKey("level")
    val CUE_MODE = stringPreferencesKey("cue_mode")
    val DISCREET_NOTIFICATIONS = booleanPreferencesKey("discreet_notifications")
    val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val WIFI_ONLY = booleanPreferencesKey("wifi_only_downloads")
    val QUIET_START = intPreferencesKey("quiet_start_minute")
    val QUIET_END = intPreferencesKey("quiet_end_minute")
    val REMINDER_DAYS_MASK = intPreferencesKey("reminder_days_mask")
    val SECOND_NUDGE = booleanPreferencesKey("second_nudge_enabled")
    val COMEBACK_DISMISSED_FOR = longPreferencesKey("comeback_dismissed_for_epoch_day")
}

private inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? =
    name?.let { runCatching { enumValueOf<T>(it) }.getOrNull() }

private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
    enumOrNull<T>(name) ?: default

/**
 * Single local data layer: Room for history (sessions, pelvic tests, rest
 * days), DataStore Preferences for profile/settings. Nothing leaves the phone.
 */
class AppRepository(context: Context) {

    private val appContext: Context = context.applicationContext
    private val database: AppDatabase = getDatabase(appContext)

    val profile: Flow<Profile> = appContext.profileDataStore.data.map { prefs ->
        val defaults = Profile()
        val anchor = enumOrDefault(prefs[ProfileKeys.ANCHOR], defaults.anchor)
        Profile(
            goal = enumOrDefault(prefs[ProfileKeys.GOAL], defaults.goal),
            anchor = anchor,
            anchorMinuteOfDay = prefs[ProfileKeys.ANCHOR_MINUTE_OF_DAY]
                ?: anchor.defaultMinuteOfDay,
            sessionsPerDay = prefs[ProfileKeys.SESSIONS_PER_DAY] ?: defaults.sessionsPerDay,
            ageBand = prefs[ProfileKeys.AGE_BAND] ?: defaults.ageBand,
            selfRating = prefs[ProfileKeys.SELF_RATING] ?: defaults.selfRating,
            // Absent key means "not answered yet" (null), distinct from false.
            canIsolate = prefs[ProfileKeys.CAN_ISOLATE],
            onboardingDone = prefs[ProfileKeys.ONBOARDING_DONE] ?: defaults.onboardingDone,
            level = prefs[ProfileKeys.LEVEL] ?: defaults.level,
            cueMode = enumOrDefault(prefs[ProfileKeys.CUE_MODE], defaults.cueMode),
            discreetNotifications = prefs[ProfileKeys.DISCREET_NOTIFICATIONS]
                ?: defaults.discreetNotifications,
            remindersEnabled = prefs[ProfileKeys.REMINDERS_ENABLED]
                ?: defaults.remindersEnabled,
            themeMode = enumOrDefault(prefs[ProfileKeys.THEME_MODE], defaults.themeMode),
            wifiOnlyDownloads = prefs[ProfileKeys.WIFI_ONLY] ?: defaults.wifiOnlyDownloads,
            quietStartMinute = prefs[ProfileKeys.QUIET_START] ?: defaults.quietStartMinute,
            quietEndMinute = prefs[ProfileKeys.QUIET_END] ?: defaults.quietEndMinute,
            reminderDaysMask = prefs[ProfileKeys.REMINDER_DAYS_MASK]
                ?: defaults.reminderDaysMask,
            secondNudgeEnabled = prefs[ProfileKeys.SECOND_NUDGE]
                ?: defaults.secondNudgeEnabled,
            comebackDismissedForEpochDay = prefs[ProfileKeys.COMEBACK_DISMISSED_FOR],
        )
    }

    val sessions: Flow<List<SessionRecord>> =
        database.sessionDao().observeAll().map { entities ->
            entities.map { entity ->
                SessionRecord(
                    id = entity.id,
                    epochDay = entity.epochDay,
                    type = enumOrDefault(entity.type, SessionType.KEGEL),
                    level = entity.level,
                    squeezes = entity.squeezes,
                    longestHoldSec = entity.longestHoldSec,
                    durationSec = entity.durationSec,
                    completed = entity.completed,
                    difficulty = enumOrNull<Difficulty>(entity.difficulty),
                    endReason = entity.endReason,
                )
            }
        }

    val tests: Flow<List<PelvicTestRecord>> =
        database.pelvicTestDao().observeAll().map { entities ->
            entities.map { entity ->
                PelvicTestRecord(
                    id = entity.id,
                    epochDay = entity.epochDay,
                    longestHoldSec = entity.longestHoldSec,
                    reps = entity.reps,
                )
            }
        }

    val restDays: Flow<Set<Long>> =
        database.restDayDao().observeAll().map { entities ->
            entities.map { it.epochDay }.toSet()
        }

    suspend fun saveProfile(p: Profile) {
        appContext.profileDataStore.edit { prefs ->
            prefs[ProfileKeys.GOAL] = p.goal.name
            prefs[ProfileKeys.ANCHOR] = p.anchor.name
            prefs[ProfileKeys.ANCHOR_MINUTE_OF_DAY] = p.anchorMinuteOfDay
            prefs[ProfileKeys.SESSIONS_PER_DAY] = p.sessionsPerDay
            prefs[ProfileKeys.AGE_BAND] = p.ageBand
            prefs[ProfileKeys.SELF_RATING] = p.selfRating
            if (p.canIsolate == null) {
                prefs.remove(ProfileKeys.CAN_ISOLATE)
            } else {
                prefs[ProfileKeys.CAN_ISOLATE] = p.canIsolate
            }
            prefs[ProfileKeys.ONBOARDING_DONE] = p.onboardingDone
            prefs[ProfileKeys.LEVEL] = p.level
            prefs[ProfileKeys.CUE_MODE] = p.cueMode.name
            prefs[ProfileKeys.DISCREET_NOTIFICATIONS] = p.discreetNotifications
            prefs[ProfileKeys.REMINDERS_ENABLED] = p.remindersEnabled
            prefs[ProfileKeys.THEME_MODE] = p.themeMode.name
            prefs[ProfileKeys.WIFI_ONLY] = p.wifiOnlyDownloads
            prefs[ProfileKeys.QUIET_START] = p.quietStartMinute
            prefs[ProfileKeys.QUIET_END] = p.quietEndMinute
            prefs[ProfileKeys.REMINDER_DAYS_MASK] = p.reminderDaysMask
            prefs[ProfileKeys.SECOND_NUDGE] = p.secondNudgeEnabled
            if (p.comebackDismissedForEpochDay == null) {
                prefs.remove(ProfileKeys.COMEBACK_DISMISSED_FOR)
            } else {
                prefs[ProfileKeys.COMEBACK_DISMISSED_FOR] =
                    p.comebackDismissedForEpochDay
            }
        }
    }

    /** Inserts (or replaces, if [SessionRecord.id] is set) and returns the row id. */
    suspend fun addSession(r: SessionRecord): Long =
        database.sessionDao().insert(
            SessionEntity(
                id = r.id,
                epochDay = r.epochDay,
                type = r.type.name,
                level = r.level,
                squeezes = r.squeezes,
                longestHoldSec = r.longestHoldSec,
                durationSec = r.durationSec,
                completed = r.completed,
                difficulty = r.difficulty?.name,
                endReason = r.endReason,
            ),
        )

    suspend fun setDifficulty(id: Long, d: Difficulty) {
        database.sessionDao().setDifficulty(id, d.name)
    }

    suspend fun addTest(t: PelvicTestRecord) {
        database.pelvicTestDao().insert(
            PelvicTestEntity(
                id = t.id,
                epochDay = t.epochDay,
                longestHoldSec = t.longestHoldSec,
                reps = t.reps,
            ),
        )
    }

    suspend fun addRestDay(epochDay: Long) {
        database.restDayDao().insert(RestDayEntity(epochDay))
    }

    val libraryState: Flow<Map<String, LibraryItemState>> =
        database.libraryStateDao().observeAll().map { rows ->
            rows.associate { e ->
                e.itemId to LibraryItemState(
                    e.itemId, e.itemType, e.saved, e.progress,
                    e.positionSec, e.completed, e.updatedEpochDay,
                )
            }
        }

    suspend fun saveLibraryState(state: LibraryItemState) {
        database.libraryStateDao().upsert(
            LibraryStateEntity(
                state.itemId, state.itemType, state.saved, state.progress,
                state.positionSec, state.completed, state.updatedEpochDay,
            ),
        )
    }

    val downloads: Flow<Map<String, DownloadRecord>> =
        database.downloadDao().observeAll().map { rows ->
            rows.associate { e ->
                e.itemId to DownloadRecord(
                    e.itemId, e.packId, e.relativePath,
                    enumOrDefault(e.state, DownloadState.FAILED),
                    e.bytesDownloaded, e.totalBytes, e.localPath, e.sha256,
                    e.updatedAtMillis,
                )
            }
        }

    suspend fun saveDownload(record: DownloadRecord) {
        database.downloadDao().upsert(
            DownloadEntity(
                record.itemId, record.packId, record.relativePath,
                record.state.name, record.bytesDownloaded, record.totalBytes,
                record.localPath, record.sha256, record.updatedAtMillis,
            ),
        )
    }

    suspend fun deleteDownload(itemId: String) = database.downloadDao().delete(itemId)

    val challengeStates: Flow<Map<String, ChallengeState>> =
        kotlinx.coroutines.flow.combine(
            database.challengeDao().observeStates(),
            database.challengeDao().observeCheckins(),
            database.challengeDao().observeRuns(),
        ) { states, checkins, runs ->
            val checkinsBy = checkins.groupBy({ it.challengeId }, { it.epochDay })
            val runsBy = runs.groupBy { it.challengeId }
            // Union: a challenge left with only archived runs still has a
            // state (history), even though no active row exists.
            val ids = states.map { it.challengeId }.toSet() + runsBy.keys
            ids.associateWith { id ->
                ChallengeState(
                    challengeId = id,
                    joinedEpochDay = states.firstOrNull { it.challengeId == id }
                        ?.joinedEpochDay,
                    checkinDays = checkinsBy[id]?.toSet() ?: emptySet(),
                    archivedRuns = runsBy[id]?.map { it.toRun() } ?: emptyList(),
                )
            }
        }

    private suspend fun loadChallengeState(challengeId: String): ChallengeState? {
        val dao = database.challengeDao()
        val state = dao.state(challengeId)
        val runs = dao.runs(challengeId)
        if (state == null && runs.isEmpty()) return null
        return ChallengeState(
            challengeId = challengeId,
            joinedEpochDay = state?.joinedEpochDay,
            checkinDays = dao.checkins(challengeId).map { it.epochDay }.toSet(),
            archivedRuns = runs.map { it.toRun() },
        )
    }

    /**
     * Persist a domain-computed challenge state: active row + check-ins are
     * replaced, archived runs are appended (only runs beyond those already
     * stored, so re-saving the same state never duplicates history).
     */
    private suspend fun persistChallengeState(state: ChallengeState) {
        val dao = database.challengeDao()
        val storedRuns = dao.runs(state.challengeId).size
        state.archivedRuns.drop(storedRuns).forEach { run ->
            dao.insertRun(
                ChallengeRunEntity(
                    challengeId = state.challengeId,
                    joinedEpochDay = run.joinedEpochDay,
                    checkinDaysCsv = run.checkinDays.sorted().joinToString(","),
                    endedEpochDay = run.archivedEpochDay,
                ),
            )
        }
        dao.upsertState(ChallengeStateEntity(state.challengeId, state.joinedEpochDay))
        dao.deleteCheckins(state.challengeId)
        state.checkinDays.forEach { day ->
            dao.insertCheckin(ChallengeCheckinEntity(state.challengeId, day))
        }
    }

    /** Join/rejoin via domain rules: a finished run archives, never wipes. */
    suspend fun joinChallenge(challengeId: String, epochDay: Long, challengeDays: Int) {
        database.withTransaction {
            val next = ProgressLogic.joinChallenge(
                loadChallengeState(challengeId), challengeId, challengeDays, epochDay,
            )
            persistChallengeState(next)
        }
    }

    /** Leave via domain rules: the run archives to history, not deleted. */
    suspend fun leaveChallenge(challengeId: String, epochDay: Long) {
        database.withTransaction {
            val next = ProgressLogic.leaveChallenge(
                loadChallengeState(challengeId), epochDay,
            ) ?: return@withTransaction
            persistChallengeState(next)
        }
    }

    /** Toggle today's check-in (check in / undo), domain-window guarded. */
    suspend fun toggleChallengeCheckin(
        challengeId: String,
        challengeDays: Int,
        epochDay: Long,
    ) {
        database.withTransaction {
            val current = loadChallengeState(challengeId) ?: return@withTransaction
            val next = ProgressLogic.toggleChallengeCheckin(
                current, challengeDays, epochDay,
            ) ?: return@withTransaction
            if (next.checkinDays == current.checkinDays) return@withTransaction
            if (epochDay in next.checkinDays) {
                database.challengeDao().insertCheckin(
                    ChallengeCheckinEntity(challengeId, epochDay),
                )
            } else {
                database.challengeDao().deleteCheckin(challengeId, epochDay)
            }
        }
    }

    val knowledgeAttempts: Flow<List<KnowledgeAttempt>> =
        database.knowledgeDao().observeAll().map { rows ->
            rows.map {
                KnowledgeAttempt(it.id, it.epochDay, it.score, it.total, it.groupId, it.level)
            }
        }

    suspend fun addKnowledgeAttempt(a: KnowledgeAttempt) {
        database.knowledgeDao().insert(
            KnowledgeAttemptEntity(a.id, a.epochDay, a.score, a.total, a.groupId, a.level),
        )
    }

    val goalCheckins: Flow<List<GoalCheckin>> =
        database.goalCheckinDao().observeAll().map { rows ->
            rows.map { GoalCheckin(it.id, it.epochDay, it.control, it.confidence, it.urinary) }
        }

    suspend fun addGoalCheckin(c: GoalCheckin) {
        database.goalCheckinDao().insert(
            GoalCheckinEntity(c.id, c.epochDay, c.control, c.confidence, c.urinary),
        )
    }

    val calculatorResults: Flow<List<CalculatorResultRecord>> =
        database.calculatorDao().observeAll().map { rows ->
            rows.map { e ->
                CalculatorResultRecord(
                    slug = e.slug,
                    epochDay = e.epochDay,
                    score = e.score,
                    maxScore = e.maxScore,
                    bracketLabel = e.bracketLabel,
                    tierKey = e.tierKey,
                    tierName = e.tierName,
                    tone = enumOrDefault(e.tone, CalculatorTone.NEUTRAL),
                    answers = decodeAnswersJson(e.answersJson),
                )
            }
        }

    suspend fun saveCalculatorResult(record: CalculatorResultRecord) {
        database.calculatorDao().insert(record.toEntity())
    }

    /**
     * Validate-first backup restore: [BackupCodec.decode] has already
     * validated [data]; this replaces history tables in one transaction,
     * then the profile. Downloads are not restored (files are re-fetched
     * from the manifest), so download records are cleared.
     */
    suspend fun replaceAll(data: BackupData) {
        database.withTransaction {
            database.sessionDao().deleteAll()
            database.pelvicTestDao().deleteAll()
            database.restDayDao().deleteAll()
            database.libraryStateDao().deleteAll()
            database.downloadDao().deleteAll()
            database.challengeDao().deleteAllCheckins()
            database.challengeDao().deleteAllStates()
            database.challengeDao().deleteAllRuns()
            database.knowledgeDao().deleteAll()
            database.goalCheckinDao().deleteAll()
            database.calculatorDao().deleteAll()
            data.sessions.forEach { r ->
                database.sessionDao().insert(
                    SessionEntity(0, r.epochDay, r.type.name, r.level, r.squeezes,
                        r.longestHoldSec, r.durationSec, r.completed,
                        r.difficulty?.name, r.endReason),
                )
            }
            data.tests.forEach { t ->
                database.pelvicTestDao().insert(
                    PelvicTestEntity(0, t.epochDay, t.longestHoldSec, t.reps),
                )
            }
            data.restDays.forEach { database.restDayDao().insert(RestDayEntity(it)) }
            data.libraryState.forEach { st ->
                database.libraryStateDao().upsert(
                    LibraryStateEntity(st.itemId, st.itemType, st.saved, st.progress,
                        st.positionSec, st.completed, st.updatedEpochDay),
                )
            }
            data.challenges.forEach { c ->
                database.challengeDao().upsertState(
                    ChallengeStateEntity(c.challengeId, c.joinedEpochDay),
                )
                c.checkinDays.forEach { day ->
                    database.challengeDao().insertCheckin(
                        ChallengeCheckinEntity(c.challengeId, day),
                    )
                }
                c.archivedRuns.forEach { run ->
                    database.challengeDao().insertRun(
                        ChallengeRunEntity(
                            challengeId = c.challengeId,
                            joinedEpochDay = run.joinedEpochDay,
                            checkinDaysCsv = run.checkinDays.sorted()
                                .joinToString(","),
                            endedEpochDay = run.archivedEpochDay,
                        ),
                    )
                }
            }
            data.knowledge.forEach { a ->
                database.knowledgeDao().insert(
                    KnowledgeAttemptEntity(0, a.epochDay, a.score, a.total, a.groupId, a.level),
                )
            }
            data.goalCheckins.forEach { c ->
                database.goalCheckinDao().insert(
                    GoalCheckinEntity(0, c.epochDay, c.control, c.confidence, c.urinary),
                )
            }
            data.calculatorResults.forEach { record ->
                database.calculatorDao().insert(record.toEntity())
            }
        }
        saveProfile(data.profile)
    }

    /** Wipes all local data: history tables and the stored profile/settings. */
    suspend fun resetAll() {
        database.withTransaction {
            database.sessionDao().deleteAll()
            database.pelvicTestDao().deleteAll()
            database.restDayDao().deleteAll()
            database.libraryStateDao().deleteAll()
            database.downloadDao().deleteAll()
            database.challengeDao().deleteAllCheckins()
            database.challengeDao().deleteAllStates()
            database.challengeDao().deleteAllRuns()
            database.knowledgeDao().deleteAll()
            database.goalCheckinDao().deleteAll()
            database.calculatorDao().deleteAll()
        }
        appContext.profileDataStore.edit { prefs -> prefs.clear() }
    }

    private fun ChallengeRunEntity.toRun(): ChallengeRun = ChallengeRun(
        joinedEpochDay = joinedEpochDay,
        checkinDays = checkinDaysCsv.split(",")
            .mapNotNull { it.trim().toLongOrNull() }.toSet(),
        archivedEpochDay = endedEpochDay,
    )

    private fun CalculatorResultRecord.toEntity(): CalculatorResultEntity =
        CalculatorResultEntity(
            slug = slug,
            epochDay = epochDay,
            score = score,
            maxScore = maxScore,
            bracketLabel = bracketLabel,
            tierKey = tierKey,
            tierName = tierName,
            tone = tone.name,
            answersJson = encodeAnswersJson(answers),
        )

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        private fun getDatabase(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "menshealth.db",
                )
                    // Pre-release: destructive fallback until first public build.
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}

/** Answers map as a flat JSON object (input ids are simple slugs). */
private fun encodeAnswersJson(answers: Map<String, Double>): String =
    answers.entries.sortedBy { it.key }.joinToString(",", "{", "}") { (k, v) ->
        "\"${k.replace("\\", "\\\\").replace("\"", "\\\"")}\":" +
            if (v.isFinite()) v.toString() else "0.0"
    }

private fun decodeAnswersJson(json: String): Map<String, Double> {
    val body = json.trim().removePrefix("{").removeSuffix("}").trim()
    if (body.isEmpty()) return emptyMap()
    return body.split(",").mapNotNull { part ->
        val idx = part.lastIndexOf(':')
        if (idx < 0) return@mapNotNull null
        val key = part.substring(0, idx).trim().trim('"')
            .replace("\\\"", "\"").replace("\\\\", "\\")
        val value = part.substring(idx + 1).trim().toDoubleOrNull()
            ?: return@mapNotNull null
        if (key.isBlank() || !value.isFinite()) null else key to value
    }.toMap()
}
