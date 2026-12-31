package com.imkks.menshealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.imkks.menshealth.content.ArticleBodiesLoader
import com.imkks.menshealth.content.ContentSeed
import com.imkks.menshealth.content.ManifestSeed
import com.imkks.menshealth.content.ManifestUpdateLogic
import com.imkks.menshealth.data.AppRepository
import com.imkks.menshealth.data.BackupCodec
import com.imkks.menshealth.data.BackupData
import com.imkks.menshealth.domain.CalculatorResultRecord
import com.imkks.menshealth.domain.CalculatorSeed
import com.imkks.menshealth.domain.DownloadState
import com.imkks.menshealth.domain.GoalCheckin
import com.imkks.menshealth.domain.KnowledgeAttempt
import com.imkks.menshealth.domain.LibraryLogic
import com.imkks.menshealth.domain.LibraryItemState
import com.imkks.menshealth.domain.ProgressLogic
import com.imkks.menshealth.downloads.ContentDownloader
import com.imkks.menshealth.downloads.ManifestStore
import com.imkks.menshealth.media.PodcastPlayerScreen
import com.imkks.menshealth.widget.WidgetSnapshot
import com.imkks.menshealth.domain.PelvicTestRecord
import com.imkks.menshealth.domain.PlanEngine
import com.imkks.menshealth.domain.Profile
import com.imkks.menshealth.domain.SessionRecord
import com.imkks.menshealth.domain.SessionType
import com.imkks.menshealth.reminders.ReminderScheduler
import com.imkks.menshealth.reminders.TipReadStore
import com.imkks.menshealth.ui.screens.BodyProgramDetailScreen
import com.imkks.menshealth.ui.screens.BreathingSessionScreen
import com.imkks.menshealth.ui.screens.CalculatorDetailScreen
import com.imkks.menshealth.ui.screens.CalculatorListScreen
import com.imkks.menshealth.ui.screens.CompleteScreen
import com.imkks.menshealth.ui.screens.ArticleReaderScreen
import com.imkks.menshealth.ui.screens.BackupScreen
import com.imkks.menshealth.ui.screens.BadgesScreen
import com.imkks.menshealth.ui.screens.ChallengeDetailScreen
import com.imkks.menshealth.ui.screens.ChallengeListScreen
import com.imkks.menshealth.ui.screens.ComebackScreen
import com.imkks.menshealth.ui.screens.DownloadsStorageScreen
import com.imkks.menshealth.ui.screens.GoalCheckinScreen
import com.imkks.menshealth.ui.screens.GuideReaderScreen
import com.imkks.menshealth.ui.screens.KnowledgeCheckScreen
import com.imkks.menshealth.ui.screens.LibraryHomeScreen
import com.imkks.menshealth.ui.screens.PodcastDetailScreen
import com.imkks.menshealth.ui.screens.ProgressHomeScreen
import com.imkks.menshealth.ui.screens.ReminderSetupScreen
import com.imkks.menshealth.ui.screens.SettingsHomeScreen
import com.imkks.menshealth.ui.screens.StreakCalendarScreen
import com.imkks.menshealth.ui.screens.WeeklyReviewScreen
import com.imkks.menshealth.ui.screens.FindMuscleScreen
import com.imkks.menshealth.ui.screens.FitnessProgramPlayerScreen
import com.imkks.menshealth.ui.screens.LevelPathScreen
import com.imkks.menshealth.ui.screens.LevelUpCelebrationDialog
import com.imkks.menshealth.ui.screens.TodayChallengeUi
import com.imkks.menshealth.ui.screens.TodayResumeUi
import com.imkks.menshealth.ui.screens.TodaySuggestionKind
import com.imkks.menshealth.ui.screens.OnboardingScreen
import com.imkks.menshealth.ui.screens.PelvicTestScreen
import com.imkks.menshealth.ui.screens.PlayerScreen
import com.imkks.menshealth.ui.screens.QuickPickerScreen
import com.imkks.menshealth.ui.screens.TodayScreen
import com.imkks.menshealth.ui.screens.TrainScreen
import com.imkks.menshealth.ui.theme.Aurora
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private data class Tab(val route: String, val label: String, val icon: ImageVector)

// One meaning per icon, matching the label: home, training, reading, trend.
private val tabs = listOf(
    Tab("today", "Today", Icons.Outlined.CalendarMonth),
    Tab("train", "Train", Icons.Outlined.FitnessCenter),
    Tab("library", "Library", Icons.Outlined.MenuBook),
    Tab("progress", "Progress", Icons.Outlined.TrendingUp),
)

@Composable
fun AppNav(repository: AppRepository, initialAction: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val nav = rememberNavController()
    val profileState by repository.profile.collectAsState(initial = null)
    val profile = profileState ?: Profile()
    val sessions by repository.sessions.collectAsState(initial = emptyList())
    val tests by repository.tests.collectAsState(initial = emptyList())
    val restDays by repository.restDays.collectAsState(initial = emptySet())
    val libraryState by repository.libraryState.collectAsState(initial = emptyMap())
    val downloads by repository.downloads.collectAsState(initial = emptyMap())
    val challengeStates by repository.challengeStates.collectAsState(initial = emptyMap())
    val knowledgeAttempts by repository.knowledgeAttempts.collectAsState(initial = emptyList())
    val goalCheckins by repository.goalCheckins.collectAsState(initial = emptyList())
    val calculatorResults by repository.calculatorResults
        .collectAsState(initial = emptyList())
    val content = remember { runCatching { ContentSeed.load(context) }.getOrNull() }
    val bodies = remember { runCatching { ArticleBodiesLoader.load(context) }.getOrNull() }
    // Manifest: bundled R2 manifest, upgraded in place by the cached /
    // freshly fetched remote manifest.json (ManifestStore). First paint
    // uses cache-or-bundled synchronously; the launch refresh below only
    // swaps state when a newer validated manifest actually arrived, so
    // streaming/downloads keep working offline throughout.
    val bundledManifest = remember {
        runCatching { ManifestSeed.load(context) }.getOrNull()
    }
    var manifest by remember {
        mutableStateOf(
            bundledManifest?.let { ManifestStore.loadBest(context, it) },
        )
    }
    LaunchedEffect(bundledManifest) {
        val bundled = bundledManifest ?: return@LaunchedEffect
        val current = manifest ?: bundled
        val result = ManifestStore.refreshIfStale(context, current, bundled)
        if (result.changed) manifest = result.manifest
    }
    val calculatorBundle = remember {
        runCatching {
            CalculatorSeed.parse(
                context.assets.open(CalculatorSeed.ASSET_NAME)
                    .bufferedReader().use { it.readText() },
            )
        }.getOrNull()
    }
    // History snapshot taken when a calculator is opened, so the result
    // trend never compares the just-saved run against itself.
    var calculatorHistorySnapshot by remember {
        mutableStateOf<List<CalculatorResultRecord>?>(null)
    }
    var tipReadTick by remember { mutableIntStateOf(0) }
    val wifiOnlyNow = androidx.compose.runtime.rememberUpdatedState(profile.wifiOnlyDownloads)
    // One downloader for the composition's life; it reads the current
    // manifest through the provider, so a remote-manifest refresh does
    // not orphan in-flight download jobs.
    val manifestNow = androidx.compose.runtime.rememberUpdatedState(manifest)
    val downloader = remember(bundledManifest) {
        bundledManifest?.let { bundled ->
            ContentDownloader(
                context,
                repository,
                manifestProvider = { manifestNow.value ?: bundled },
            ) { wifiOnlyNow.value }
        }
    }
    // Level-up celebration (must-have #1-UI): (level, earned). Earned comes
    // from the domain gate via levelChangeDecision; an explicit override
    // switch shows the neutral variant. COORDINATOR: also trigger
    // earned=true when Worker A's progression detects a level-up outside
    // the level path (e.g. after a session/test).
    var celebration by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }
    var lastRecord by remember { mutableStateOf<SessionRecord?>(null) }
    var lastRecordId by remember { mutableStateOf<Long?>(null) }
    var started by remember { mutableStateOf(false) }

    val today = LocalDate.now().toEpochDay()
    val plan = PlanEngine.dailyPlan(profile, sessions, restDays, today)
    val streak = PlanEngine.streakState(sessions, restDays, today)
    val tip = content?.tips?.let { LibraryLogic.tipForDay(profile.goal, it, today) }
    val loadAssessment = PlanEngine.dailyLoadAssessment(profile, sessions, today)
    val levelEligibility = PlanEngine.levelUpEligibility(profile, sessions, tests, today)
    val tipRead = remember(tip?.day, tipReadTick) {
        tip?.let { TipReadStore.isRead(context, it.day) } ?: false
    }
    val challengeUnlock = ProgressLogic.challengeUnlock(
        sessions, today, challengeStates.values,
    )

    // -- Today composition (must-have #7): real data only, hidden when none --
    val activeChallengeUi = content?.challenges?.firstNotNullOfOrNull { challenge ->
        val progress = ProgressLogic.challengeProgress(
            challenge.days, challengeStates[challenge.id], today,
        )
        if (progress.joined && !progress.ended && !progress.completed) {
            TodayChallengeUi(
                id = challenge.id,
                title = challenge.title,
                dayNumber = progress.dayNumber,
                totalDays = progress.totalDays,
                checkinsDone = progress.checkinsDone,
                checkedInToday = progress.checkedInToday,
            )
        } else {
            null
        }
    }
    val continueListeningUi = content?.let {
        LibraryLogic.resumePodcast(it.podcasts, libraryState)
    }?.let { podcast ->
        val state = libraryState[podcast.id]
        val remainingSec = (podcast.durationSec - (state?.positionSec ?: 0))
            .coerceAtLeast(0)
        TodayResumeUi(
            id = podcast.id,
            title = podcast.title,
            subtitle = "${(remainingSec + 59) / 60} min left · " +
                "${((state?.progress ?: 0f) * 100).roundToInt()}% listened",
            progress = state?.progress ?: 0f,
            coverPath = podcast.coverPath,
        )
    }
    // Continue reading: most recent unfinished article or guide.
    val resumeArticle = content?.let { LibraryLogic.resumeArticle(it.articles, libraryState) }
    val resumeGuide = content?.let { LibraryLogic.resumeArticle(it.guides, libraryState) }
    val readingIsGuide = resumeGuide != null && (resumeArticle == null ||
        (libraryState[resumeGuide.id]?.updatedEpochDay ?: 0L) >
        (libraryState[resumeArticle.id]?.updatedEpochDay ?: 0L))
    val resumeReadingItem = if (readingIsGuide) resumeGuide else resumeArticle
    val continueReadingUi = resumeReadingItem?.let { item ->
        val state = libraryState[item.id]
        TodayResumeUi(
            id = item.id,
            title = item.title,
            subtitle = "${((state?.progress ?: 0f) * 100).roundToInt()}% read · " +
                "${item.readMinutes} min read",
            progress = state?.progress ?: 0f,
            coverPath = item.coverPath,
        )
    }

    LaunchedEffect(profileState) {
        val loaded = profileState ?: return@LaunchedEffect
        if (!started) {
            started = true
            when {
                !loaded.onboardingDone ->
                    nav.navigate("onboarding") { popUpTo("today") { inclusive = true } }
                initialAction == "start" -> nav.navigate("player/0")
                initialAction == "quick60" -> nav.navigate("player/60")
                initialAction == "rest" -> scope.launch { repository.addRestDay(today) }
                initialAction == "tip" -> nav.navigate("library")
                initialAction == "test" -> nav.navigate("test")
            }
        }
    }

    val weekDone = PlanEngine.weekDone(sessions, today)
    LaunchedEffect(weekDone, profile.discreetNotifications, plan.prescription.name) {
        WidgetSnapshot.write(
            context, weekDone, 7,
            if (profile.discreetNotifications) {
                PlanEngine.sessionDurationLabel(plan.prescription)
            } else {
                "${plan.prescription.name} · " +
                    PlanEngine.sessionDurationLabel(plan.prescription)
            },
            profile.discreetNotifications,
        )
        runCatching { WidgetSnapshot.refresh(context) }
    }
    val comeback = remember(
        sessions, restDays, today, profile.comebackDismissedForEpochDay,
    ) {
        ProgressLogic.comeback(
            sessions, restDays, today, profile.comebackDismissedForEpochDay,
        )
    }
    LaunchedEffect(comeback, profileState) {
        val loaded = profileState ?: return@LaunchedEffect
        if (loaded.onboardingDone && comeback != null && initialAction == null) {
            nav.navigate("comeback") { launchSingleTop = true }
        }
    }
    fun dismissComeback() {
        val key = comeback?.breakKeyEpochDay ?: return
        scope.launch {
            repository.saveProfile(
                profile.copy(comebackDismissedForEpochDay = key),
            )
        }
    }

    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: "today"
    val showTabs = tabs.any { it.route == route }

    fun goTab(r: String) {
        nav.navigate(r) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun finishSession(record: SessionRecord) {
        scope.launch {
            val id = repository.addSession(record)
            lastRecord = record.copy(id = id)
            lastRecordId = id
            nav.navigate("complete") { popUpTo("today") }
        }
    }

    Scaffold(
        containerColor = Aurora.Obsidian,
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .background(Aurora.Obsidian)
                .padding(padding),
        ) {
            NavHost(navController = nav, startDestination = "today") {
                composable("onboarding") {
                    OnboardingScreen(
                        onDone = { p ->
                            scope.launch {
                                repository.saveProfile(p)
                                if (p.remindersEnabled) {
                                    ReminderScheduler.schedule(context, p)
                                } else {
                                    ReminderScheduler.cancel(context)
                                }
                            }
                            // Must-have #2-UI: can-isolate=no (domain:
                            // guideFirst) routes to the find-muscle guide
                            // BEFORE the first session, matching the copy.
                            val guideFirst = PlanEngine.onboardingPlan(p).guideFirst
                            nav.navigate(
                                if (guideFirst) "findmusclefirst" else "player/0",
                            ) { popUpTo("onboarding") { inclusive = true } }
                        },
                        onSkip = {
                            scope.launch { repository.saveProfile(profile.copy(onboardingDone = true, remindersEnabled = com.imkks.menshealth.reminders.ReminderPermissions.notificationsGranted(context))) }
                            nav.navigate("today") { popUpTo("onboarding") { inclusive = true } }
                        },
                    )
                }
                composable("today") {
                    TodayScreen(
                        profile = profile,
                        plan = plan,
                        streak = streak,
                        weekDone = weekDone,
                        tipTitle = tip?.title ?: "What actually changes first",
                        tipBody = tip?.body ?: "Before you notice strength gains, your nervous system learns to release.",
                        onStart = { nav.navigate("player/0") },
                        onQuick60 = { nav.navigate("player/60") },
                        onOpenTip = {
                            tip?.let {
                                TipReadStore.markRead(context, it.day, today)
                                tipReadTick++
                            }
                            goTab("library")
                        },
                        onAvatar = { nav.navigate("settings") },
                        activeChallenge = activeChallengeUi,
                        onChallengeCheckin = {
                            activeChallengeUi?.let { ui ->
                                val days = content?.challenges
                                    ?.firstOrNull { it.id == ui.id }?.days ?: 7
                                scope.launch {
                                    repository.toggleChallengeCheckin(
                                        ui.id, days, today,
                                    )
                                }
                            }
                        },
                        onOpenChallenge = { id -> nav.navigate("challenge/$id") },
                        continueListening = continueListeningUi,
                        onContinueListening = { id ->
                            nav.navigate("podcastplayer/$id")
                        },
                        continueReading = continueReadingUi,
                        onContinueReading = { id ->
                            nav.navigate(
                                if (readingIsGuide) "guide/$id" else "article/$id",
                            )
                        },
                        onSuggestion = { kind ->
                            when (kind) {
                                TodaySuggestionKind.BREATHING ->
                                    nav.navigate("breathing")
                                TodaySuggestionKind.FITNESS -> goTab("train")
                                TodaySuggestionKind.TEST -> nav.navigate("test")
                                TodaySuggestionKind.KNOWLEDGE ->
                                    nav.navigate("knowledge")
                            }
                        },
                        onRestToday = {
                            scope.launch { repository.addRestDay(today) }
                        },
                        loadRestSuggested = loadAssessment.restSuggested,
                        lastTestEpochDay = tests.maxOfOrNull { it.epochDay },
                        levelGateNeedsTest = levelEligibility.nextAction ==
                            PlanEngine.LevelUpNextAction.TAKE_PELVIC_TEST ||
                            levelEligibility.nextAction ==
                            PlanEngine.LevelUpNextAction.RETEST_PELVIC_TEST,
                        breathingDoneToday = sessions.any {
                            it.epochDay == today && it.completed &&
                                it.type == SessionType.BREATHING
                        },
                        fitnessDoneToday = sessions.any {
                            it.epochDay == today && it.completed &&
                                it.type == SessionType.BODY
                        },
                        knowledgeDoneToday = knowledgeAttempts.any {
                            it.epochDay == today
                        },
                        tipRead = tipRead,
                        strengthScore = PlanEngine
                            .strengthScore(profile, sessions, tests).score,
                        journeyDay = ProgressLogic.journeyDay(sessions, today)
                            .coerceAtLeast(1),
                        totalMinutes = ProgressLogic.totalTrainedMinutes(sessions),
                        onOpenReminder = { nav.navigate("reminders") },
                    )
                }
                composable("train") {
                    TrainScreen(
                        profile = profile,
                        plan = plan,
                        streak = streak,
                        lastTestHold = tests.maxByOrNull { it.epochDay }?.longestHoldSec,
                        onContinue = { nav.navigate("player/0") },
                        onQuick = { secs -> nav.navigate("player/$secs") },
                        onBreathing = { nav.navigate("breathing") },
                        onBreathingPattern = { pattern ->
                            nav.navigate("breathing/$pattern")
                        },
                        onProgram = { name -> nav.navigate("program/$name") },
                        onTest = { nav.navigate("test") },
                        onFindMuscle = { nav.navigate("findmuscle") },
                        onLevelPath = { nav.navigate("levelpath") },
                        onRestToday = {
                            scope.launch { repository.addRestDay(today) }
                        },
                        loadRestSuggested = loadAssessment.restSuggested,
                        onAvatar = { nav.navigate("settings") },
                    )
                }
                composable("library") {
                    if (content != null) {
                        LibraryHomeScreen(
                            goal = profile.goal,
                            content = content,
                            libraryState = libraryState,
                            downloads = downloads,
                            onPodcast = { id -> nav.navigate("podcast/$id") },
                            onArticle = { id -> nav.navigate("article/$id") },
                            onGuide = { id -> nav.navigate("guide/$id") },
                            onOpenDownloads = { nav.navigate("downloads") },
                            onAvatar = { nav.navigate("settings") },
                            onToggleSaved = { state ->
                                scope.launch { repository.saveLibraryState(state) }
                            },
                            onOpenCalculators = if (calculatorBundle != null) {
                                { nav.navigate("calculators") }
                            } else {
                                null
                            },
                        )
                    } else {
                        Text("Library content unavailable", color = Aurora.TextPrimary)
                    }
                }
                composable("progress") {
                    ProgressHomeScreen(
                        profile = profile,
                        sessions = sessions,
                        tests = tests,
                        streak = streak,
                        restDays = restDays,
                        strength = PlanEngine.strengthScore(profile, sessions, tests),
                        onAvatar = { nav.navigate("settings") },
                        onOpenCalendar = { nav.navigate("calendar") },
                        onOpenBadges = { nav.navigate("badges") },
                        onOpenChallenges = { nav.navigate("challenges") },
                        onOpenKnowledge = { nav.navigate("knowledge") },
                        onOpenWeeklyReview = { nav.navigate("weekly") },
                        onOpenGoalCheckin = { nav.navigate("goalcheckin") },
                        challengeStates = challengeStates,
                        onOpenCalculators = if (calculatorBundle != null) {
                            { nav.navigate("calculators") }
                        } else {
                            null
                        },
                        calculatorResults = calculatorResults,
                        calculatorTitles = calculatorBundle?.calculators
                            ?.associate { it.slug to it.name } ?: emptyMap(),
                    )
                }
                composable("player/{quick}") { entry ->
                    val quick = entry.arguments?.getString("quick")?.toIntOrNull() ?: 0
                    PlayerScreen(
                        // Profile overload: gentled onboarding dose applies.
                        prescription = PlanEngine.prescriptionFor(
                            profile, sessions, today,
                        ),
                        quickSeconds = if (quick > 0) quick else null,
                        cueMode = profile.cueMode,
                        discreetNotifications = profile.discreetNotifications,
                        onFinish = { finishSession(it) },
                        onExit = { nav.popBackStack() },
                        onFindMuscle = { nav.navigate("findmuscle") },
                    )
                }
                composable("breathing") {
                    BreathingSessionScreen(
                        level = profile.level,
                        cueMode = profile.cueMode,
                        onFinish = { finishSession(it) },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable("breathing/{pattern}") { entry ->
                    BreathingSessionScreen(
                        initialPatternId = entry.arguments?.getString("pattern"),
                        level = profile.level,
                        cueMode = profile.cueMode,
                        onFinish = { finishSession(it) },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable("complete") {
                    val record = lastRecord
                    if (record != null) {
                        CompleteScreen(
                            record = record,
                            sessions = sessions,
                            streak = streak,
                            anchorLabel = profile.anchor.label,
                            tomorrowNote = "Tomorrow: ${plan.prescription.name}, " +
                                PlanEngine.sessionDurationLabel(plan.prescription) +
                                ".",
                            onDifficulty = { d ->
                                lastRecordId?.let { id -> scope.launch { repository.setDifficulty(id, d) } }
                            },
                            onDone = { goTab("today") },
                            profile = profile,
                            tests = tests,
                        )
                    } else {
                        LaunchedEffect(Unit) { goTab("today") }
                    }
                }
                composable("levelpath") {
                    LevelPathScreen(
                        currentLevel = profile.level,
                        eligibility = levelEligibility,
                        onLevelUp = {
                            val next = levelEligibility.nextLevel
                            if (next != null && levelEligibility.eligible) {
                                val applied = PlanEngine.applyLevelChange(profile, next, levelEligibility)
                                if (applied.level != profile.level) {
                                    scope.launch { repository.saveProfile(applied) }
                                    celebration = next to true
                                }
                            }
                        },
                        // Must-have #1-UI: preview never sets the level.
                        // Switching goes through the domain decision with
                        // an explicit override confirmation; celebration
                        // copy distinguishes earned from override.
                        onSwitchLevel = { level ->
                            val decision = PlanEngine.levelChangeDecision(
                                profile, level, sessions, tests, today,
                                overrideConfirmed = true,
                            )
                            if (decision.allowed && decision.changed) {
                                scope.launch {
                                    repository.saveProfile(
                                        profile.copy(
                                            level = decision.resultingLevel,
                                        ),
                                    )
                                }
                                celebration = decision.resultingLevel to
                                    (!decision.viaOverride &&
                                        level > profile.level)
                            }
                        },
                        onPreviewSession = { level ->
                            nav.navigate("playerpreview/$level")
                        },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable("playerpreview/{level}") { entry ->
                    val level = entry.arguments?.getString("level")
                        ?.toIntOrNull() ?: profile.level
                    // One-off session at the previewed level; profile.level
                    // is untouched. The record is stored at the user's
                    // current level so previewing a higher level cannot
                    // inflate that level's gate count.
                    PlayerScreen(
                        prescription = PlanEngine.prescriptionFor(
                            level, sessions, today,
                        ),
                        quickSeconds = null,
                        cueMode = profile.cueMode,
                        discreetNotifications = profile.discreetNotifications,
                        onFinish = { finishSession(it.copy(level = profile.level)) },
                        onExit = { nav.popBackStack() },
                        onFindMuscle = { nav.navigate("findmuscle") },
                    )
                }
                composable("quickpicker") {
                    QuickPickerScreen(
                        anchorLabel = profile.anchor.label,
                        onPick = { secs -> nav.navigate("player/$secs") },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable("test") {
                    PelvicTestScreen(
                        lastHoldSec = tests.maxByOrNull { it.epochDay }?.longestHoldSec,
                        trend = tests.sortedBy { it.epochDay }.takeLast(6).map { it.longestHoldSec },
                        onRecord = { hold ->
                            scope.launch {
                                repository.addTest(
                                    PelvicTestRecord(
                                        epochDay = today,
                                        longestHoldSec = hold,
                                        reps = 1,
                                    ),
                                )
                                // Test day earns streak credit like any
                                // other plan task (TEST type is excluded
                                // from gate/load/adaptation by filters).
                                repository.addSession(
                                    PlanEngine.pelvicTestSessionRecord(
                                        today, profile.level, hold,
                                    ),
                                )
                            }
                            ReminderScheduler.setLastRetestEpochDay(context, today)
                            nav.popBackStack()
                        },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable("findmuscle") {
                    FindMuscleScreen(onDone = { nav.popBackStack() }, onBack = { nav.popBackStack() })
                }
                composable("findmusclefirst") {
                    // Onboarding guide-first route: finishing the guide goes
                    // straight into the first session; backing out lands on
                    // Today (onboarding is already popped).
                    FindMuscleScreen(
                        onDone = {
                            nav.navigate("player/0") {
                                popUpTo("findmusclefirst") { inclusive = true }
                            }
                        },
                        onBack = {
                            nav.navigate("today") {
                                popUpTo("findmusclefirst") { inclusive = true }
                            }
                        },
                    )
                }
                composable("program/{name}") { entry ->
                    val rawName = entry.arguments?.getString("name") ?: "full_body"
                    val program = programForRoute(content?.programs, rawName)
                    if (program != null) {
                        BodyProgramDetailScreen(
                            program = program,
                            onStart = { nav.navigate("fitness/$rawName") },
                            onBack = { nav.popBackStack() },
                        )
                    } else {
                        Text(
                            "Program unavailable",
                            color = Aurora.TextPrimary,
                        )
                    }
                }
                composable("fitness/{program}") { entry ->
                    val rawName = entry.arguments?.getString("program")
                        ?: "full_body"
                    val program = programForRoute(content?.programs, rawName)
                    if (program != null) {
                        FitnessProgramPlayerScreen(
                            programName = program.name,
                            doses = program.doses,
                            level = profile.level,
                            onFinish = { finishSession(it) },
                            onBack = { nav.popBackStack() },
                        )
                    } else {
                        Text(
                            "Program unavailable",
                            color = Aurora.TextPrimary,
                        )
                    }
                }
                composable("calculators") {
                    val bundle = calculatorBundle
                    if (bundle != null) {
                        CalculatorListScreen(
                            bundle = bundle,
                            history = calculatorResults,
                            onOpen = { calculator ->
                                calculatorHistorySnapshot = calculatorResults
                                nav.navigate("calculator/${calculator.slug}")
                            },
                            onBack = { nav.popBackStack() },
                        )
                    } else {
                        Text(
                            "Calculators unavailable",
                            color = Aurora.TextPrimary,
                        )
                    }
                }
                composable("calculator/{slug}") { entry ->
                    val slug = entry.arguments?.getString("slug") ?: ""
                    val calculator = calculatorBundle?.bySlug(slug)
                    if (calculator != null && calculatorBundle != null) {
                        CalculatorDetailScreen(
                            calculator = calculator,
                            disclaimer = calculatorBundle.disclaimer,
                            history = calculatorHistorySnapshot
                                ?: calculatorResults,
                            todayEpochDay = today,
                            onSave = { record ->
                                scope.launch {
                                    repository.saveCalculatorResult(record)
                                }
                            },
                            onBack = { nav.popBackStack() },
                        )
                    } else {
                        Text(
                            "Calculator unavailable",
                            color = Aurora.TextPrimary,
                        )
                    }
                }
                composable("settings") {
                    SettingsHomeScreen(
                        profile = profile,
                        onProfileChange = { p ->
                            scope.launch {
                                repository.saveProfile(p)
                                if (p.remindersEnabled) ReminderScheduler.schedule(context, p)
                                else ReminderScheduler.cancel(context)
                            }
                        },
                        onOpenReminders = { nav.navigate("reminders") },
                        onOpenDownloads = { nav.navigate("downloads") },
                        onOpenBackup = { nav.navigate("backup") },
                        onReset = {
                            scope.launch {
                                repository.resetAll()
                                ReminderScheduler.cancel(context)
                            }
                            nav.navigate("onboarding") { popUpTo("today") { inclusive = true } }
                        },
                        onBack = { nav.popBackStack() },
                        todayPlanNote = plan.note,
                        onBeforeReset = { downloader?.shutdown() },
                    )
                }
                composable("downloads") {
                    val currentManifest = manifest
                    if (content != null && currentManifest != null) {
                        DownloadsStorageScreen(
                            content = content,
                            manifest = currentManifest,
                            downloads = downloads,
                            wifiOnly = profile.wifiOnlyDownloads,
                            onWifiOnlyChange = { wifi ->
                                scope.launch {
                                    repository.saveProfile(
                                        profile.copy(wifiOnlyDownloads = wifi),
                                    )
                                }
                            },
                            onDownloadPack = { packId ->
                                currentManifest.packs.firstOrNull { it.id == packId }
                                    ?.let { downloader?.downloadPack(it) }
                            },
                            onPauseItem = { item, packId -> downloader?.pause(item, packId) },
                            onResumeItem = { item, packId -> downloader?.resume(item, packId) },
                            onCancelItem = { itemId ->
                                val found = currentManifest.packs.firstNotNullOfOrNull { pack ->
                                    pack.items.firstOrNull { it.id == itemId }
                                        ?.let { it to pack.id }
                                }
                                if (found != null) downloader?.cancel(found.first, found.second)
                            },
                            onDeleteItem = { itemId ->
                                downloads[itemId]?.let { downloader?.delete(it) }
                            },
                            onBack = { nav.popBackStack() },
                        )
                    }
                }
                composable("podcast/{id}") { entry ->
                    val id = entry.arguments?.getString("id") ?: ""
                    val podcast = content?.podcasts?.firstOrNull { it.id == id }
                    if (podcast != null && content != null) {
                        val nextId = LibraryLogic.nextInPath(
                            LibraryLogic.listenPathForGoal(profile.goal, content.visiblePodcasts), id, libraryState,
                        )
                        val next = content.visiblePodcasts.firstOrNull { it.id == nextId }
                        PodcastDetailScreen(
                            podcast = podcast,
                            state = libraryState[id],
                            download = downloads[id],
                            manifestPlaceholder = manifest?.isPlaceholder ?: true,
                            nextPodcast = next,
                            onPlay = { nav.navigate("podcastplayer/$id") },
                            onDownload = {
                                val found = manifest?.packs?.firstNotNullOfOrNull { pack ->
                                    pack.items.firstOrNull { it.id == id }
                                        ?.let { it to pack.id }
                                }
                                if (found != null) downloader?.enqueue(found.first, found.second)
                            },
                            onToggleSaved = {
                                scope.launch {
                                    repository.saveLibraryState(
                                        LibraryLogic.toggledSaved(
                                            libraryState[id], id, "podcast", today,
                                        ),
                                    )
                                }
                            },
                            onBack = { nav.popBackStack() },
                            onNext = { next?.let { nav.navigate("podcast/${it.id}") } },
                        )
                    }
                }
                composable("podcastplayer/{id}") { entry ->
                    val id = entry.arguments?.getString("id") ?: ""
                    val podcast = content?.podcasts?.firstOrNull { it.id == id }
                    if (podcast != null && content != null) {
                        val record = downloads[id]
                        val nextId = LibraryLogic.nextInPath(
                            LibraryLogic.listenPathForGoal(profile.goal, content.visiblePodcasts), id, libraryState,
                        )
                        val next = content.visiblePodcasts.firstOrNull { it.id == nextId }
                        PodcastPlayerScreen(
                            podcast = podcast,
                            localFilePath = record
                                ?.takeIf { it.state == DownloadState.DONE }
                                ?.localPath?.takeIf { it.isNotBlank() },
                            // Stream the exact file the manifest lists for
                            // this episode (same path downloads verify),
                            // falling back to the seed path only if the
                            // manifest has no such item.
                            streamUrl = manifest
                                ?.takeIf { !it.isPlaceholder }
                                ?.let { m ->
                                    ManifestUpdateLogic.itemUrl(m, id)
                                        ?: ManifestUpdateLogic.resolveUrl(
                                            m.baseUrl,
                                            podcast.audioPath,
                                        )
                                },
                            manifestPlaceholder = manifest?.isPlaceholder ?: true,
                            startPositionSec = libraryState[id]?.positionSec ?: 0,
                            nextPodcast = next,
                            onPosition = { sec, fraction ->
                                scope.launch {
                                    val existing = libraryState[id]
                                    repository.saveLibraryState(
                                        LibraryItemState(
                                            itemId = id, itemType = "podcast",
                                            saved = existing?.saved ?: false,
                                            progress = LibraryLogic.mergedProgress(
                                                existing?.progress ?: 0f, fraction,
                                            ),
                                            positionSec = sec,
                                            completed = fraction >= 0.95f,
                                            updatedEpochDay = today,
                                        ),
                                    )
                                }
                            },
                            onCompleted = {
                                scope.launch {
                                    val existing = libraryState[id]
                                    repository.saveLibraryState(
                                        LibraryItemState(
                                            id, "podcast", existing?.saved ?: false,
                                            1f, podcast.durationSec, true, today,
                                        ),
                                    )
                                }
                            },
                            onBack = { nav.popBackStack() },
                            onNext = {
                                next?.let {
                                    nav.navigate("podcastplayer/${it.id}") {
                                        popUpTo("podcastplayer/$id") { inclusive = true }
                                    }
                                }
                            },
                        )
                    }
                }
                composable("article/{id}") { entry ->
                    val id = entry.arguments?.getString("id") ?: ""
                    val article = content?.articles?.firstOrNull { it.id == id }
                    if (article != null && content != null) {
                        val nextId = LibraryLogic.nextInPath(
                            LibraryLogic.readPathForGoal(profile.goal, content.visibleArticles), id, libraryState,
                        )
                        val next = content.visibleArticles.firstOrNull { it.id == nextId }
                        ArticleReaderScreen(
                            article = article,
                            body = bodies?.article(id),
                            state = libraryState[id],
                            nextArticle = next,
                            onProgress = { fraction ->
                                scope.launch {
                                    val existing = libraryState[id]
                                    repository.saveLibraryState(
                                        LibraryItemState(
                                            id, "article", existing?.saved ?: false,
                                            LibraryLogic.mergedProgress(
                                                existing?.progress ?: 0f, fraction,
                                            ),
                                            existing?.positionSec ?: 0,
                                            fraction >= 0.95f, today,
                                        ),
                                    )
                                }
                            },
                            onToggleSaved = {
                                scope.launch {
                                    repository.saveLibraryState(
                                        LibraryLogic.toggledSaved(
                                            libraryState[id], id, "article", today,
                                        ),
                                    )
                                }
                            },
                            onBack = { nav.popBackStack() },
                            onNext = { next?.let { nav.navigate("article/${it.id}") } },
                        )
                    }
                }
                composable("guide/{id}") { entry ->
                    val id = entry.arguments?.getString("id") ?: ""
                    val guide = content?.guides?.firstOrNull { it.id == id }
                    if (guide != null) {
                        GuideReaderScreen(
                            guide = guide,
                            body = bodies?.guide(id),
                            state = libraryState[id],
                            onProgress = { fraction ->
                                scope.launch {
                                    val existing = libraryState[id]
                                    repository.saveLibraryState(
                                        LibraryItemState(
                                            id, "guide", existing?.saved ?: false,
                                            LibraryLogic.mergedProgress(
                                                existing?.progress ?: 0f, fraction,
                                            ),
                                            existing?.positionSec ?: 0,
                                            fraction >= 0.95f, today,
                                        ),
                                    )
                                }
                            },
                            onToggleSaved = {
                                scope.launch {
                                    repository.saveLibraryState(
                                        LibraryLogic.toggledSaved(
                                            libraryState[id], id, "guide", today,
                                        ),
                                    )
                                }
                            },
                            onBack = { nav.popBackStack() },
                        )
                    }
                }
                composable("calendar") {
                    StreakCalendarScreen(sessions, restDays, streak, today) {
                        nav.popBackStack()
                    }
                }
                composable("badges") {
                    BadgesScreen(profile, sessions, tests, streak) { nav.popBackStack() }
                }
                composable("challenges") {
                    ChallengeListScreen(
                        challenges = content?.visibleChallenges ?: emptyList(),
                        states = challengeStates,
                        todayEpochDay = today,
                        onOpen = { id -> nav.navigate("challenge/$id") },
                        onBack = { nav.popBackStack() },
                        unlock = challengeUnlock,
                    )
                }
                composable("challenge/{id}") { entry ->
                    val id = entry.arguments?.getString("id") ?: ""
                    val challenge = content?.challenges?.firstOrNull { it.id == id }
                    if (challenge != null) {
                        ChallengeDetailScreen(
                            challenge = challenge,
                            state = challengeStates[id],
                            todayEpochDay = today,
                            onJoin = {
                                scope.launch {
                                    repository.joinChallenge(
                                        id, today, challenge.days,
                                    )
                                }
                            },
                            onCheckin = {
                                scope.launch {
                                    repository.toggleChallengeCheckin(
                                        id, challenge.days, today,
                                    )
                                }
                            },
                            onLeave = {
                                scope.launch {
                                    repository.leaveChallenge(id, today)
                                }
                            },
                            onBack = { nav.popBackStack() },
                            unlock = challengeUnlock,
                            advice = ProgressLogic.ChallengeAdvice(
                                advice = challenge.advice,
                                benefits = challenge.benefits,
                            ).takeIf { !it.isEmpty },
                        )
                    }
                }
                composable("knowledge") {
                    KnowledgeCheckScreen(
                        questions = content?.knowledge ?: emptyList(),
                        attempts = knowledgeAttempts,
                        onFinish = { score, total ->
                            val first = content?.knowledge?.firstOrNull()
                            scope.launch {
                                repository.addKnowledgeAttempt(
                                    KnowledgeAttempt(
                                        id = 0,
                                        epochDay = today,
                                        score = score,
                                        total = total,
                                        groupId = first?.groupId
                                            ?: ProgressLogic
                                                .currentKnowledgeGroup.groupId,
                                        level = first?.level
                                            ?: ProgressLogic
                                                .currentKnowledgeGroup.level,
                                    ),
                                )
                            }
                        },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable("weekly") {
                    WeeklyReviewScreen(
                        profile = profile,
                        sessions = sessions,
                        tests = tests,
                        streak = streak,
                        todayEpochDay = today,
                        onKeepAnchor = { nav.popBackStack() },
                        onChangeAnchor = { nav.navigate("reminders") },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable("comeback") {
                    BackHandler {
                        dismissComeback()
                        nav.popBackStack()
                    }
                    ComebackScreen(
                        daysAway = comeback?.daysAway ?: 3,
                        streak = streak,
                        profile = profile,
                        onLightSession = {
                            dismissComeback()
                            nav.navigate("player/60") {
                                popUpTo("comeback") { inclusive = true }
                            }
                        },
                        onRestToday = {
                            dismissComeback()
                            scope.launch { repository.addRestDay(today) }
                            nav.popBackStack()
                        },
                        onDismiss = {
                            dismissComeback()
                            nav.popBackStack()
                        },
                    )
                }
                composable("goalcheckin") {
                    GoalCheckinScreen(
                        checkins = goalCheckins,
                        onSave = { control, confidence, urinary ->
                            scope.launch {
                                repository.addGoalCheckin(
                                    GoalCheckin(0, today, control, confidence, urinary),
                                )
                            }
                            nav.popBackStack()
                        },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable("reminders") {
                    ReminderSetupScreen(
                        profile = profile,
                        onProfileChange = { p ->
                            scope.launch {
                                repository.saveProfile(p)
                                if (p.remindersEnabled) ReminderScheduler.schedule(context, p)
                                else ReminderScheduler.cancel(context)
                            }
                        },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable("backup") {
                    BackupScreen(
                        onExport = {
                            BackupCodec.encode(
                                BackupData(
                                    profile = profile,
                                    sessions = sessions,
                                    tests = tests,
                                    restDays = restDays,
                                    libraryState = libraryState.values.toList(),
                                    challenges = challengeStates.values.toList(),
                                    knowledge = knowledgeAttempts,
                                    goalCheckins = goalCheckins,
                                    calculatorResults = calculatorResults,
                                ),
                            )
                        },
                        onImport = { json ->
                            BackupCodec.decode(json).map { data ->
                                scope.launch {
                                    repository.replaceAll(data)
                                    if (data.profile.remindersEnabled) {
                                        ReminderScheduler.schedule(context, data.profile)
                                    } else {
                                        ReminderScheduler.cancel(context)
                                    }
                                }
                            }
                        },
                        onBack = { nav.popBackStack() },
                    )
                }
            }

            if (showTabs) {
                // Floating pill nav (Stitch): margin 20, bottom 16,
                // #201F21 at 80%, selected = solid crimson pill.
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, bottom = 16.dp)
                        .fillMaxWidth()
                        .shadow(
                            elevation = 16.dp,
                            shape = RoundedCornerShape(999.dp),
                            clip = false,
                        )
                        .clip(RoundedCornerShape(999.dp))
                        .background(Aurora.NavSurface.copy(alpha = 0.80f))
                        .border(1.dp, Aurora.HairlineStrong, RoundedCornerShape(999.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    tabs.forEach { tab ->
                        val isSelected = route == tab.route
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (isSelected) Aurora.Crimson
                                    else androidx.compose.ui.graphics.Color.Transparent,
                                )
                                .semantics {
                                    role = Role.Tab
                                    selected = isSelected
                                    contentDescription = tab.label
                                }
                                .clickable { goTab(tab.route) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                tab.icon,
                                contentDescription = null,
                                tint = if (isSelected) Aurora.OnAccent else Aurora.TextMuted,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                tab.label,
                                style = androidx.compose.material3.MaterialTheme
                                    .typography.labelMedium,
                                color = if (isSelected) Aurora.OnAccent else Aurora.TextMuted,
                            )
                        }
                    }
                }
            }

            celebration?.let { (level, earned) ->
                LevelUpCelebrationDialog(
                    level = level,
                    levelName = PlanEngine.prescriptions
                        .getOrNull(level - 1)?.name ?: "",
                    earned = earned,
                    onDismiss = { celebration = null },
                )
            }
        }
    }
}

/** Train passes program ids (pelvic_release, pelvic_core); seed carries id & name. */
private fun programForRoute(
    programs: List<com.imkks.menshealth.content.ProgramItem>?,
    rawName: String,
): com.imkks.menshealth.content.ProgramItem? {
    val byId = programs?.firstOrNull { it.id == rawName }
    if (byId != null) return byId
    val name = mapOf(
        "pelvic_release" to "Pelvic Release & Mobility",
        "pelvic_core" to "Pelvic Core & Glute Foundation",
        // Legacy route aliases kept safe for saved back-stacks
        "stretching" to "Pelvic Release & Mobility",
        "full_abdomen" to "Pelvic Core & Glute Foundation",
        "full_body" to "Pelvic Core & Glute Foundation",
        "full_leg" to "Pelvic Core & Glute Foundation",
    )[rawName] ?: rawName
    return programs?.firstOrNull { it.name == name } ?: programs?.firstOrNull()
}
