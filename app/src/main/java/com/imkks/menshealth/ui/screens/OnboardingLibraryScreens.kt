package com.imkks.menshealth.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.imkks.menshealth.content.ContentData
import com.imkks.menshealth.domain.Anchor
import com.imkks.menshealth.domain.CueMode
import com.imkks.menshealth.domain.Goal
import com.imkks.menshealth.domain.PelvicTestRecord
import com.imkks.menshealth.domain.PlanEngine
import com.imkks.menshealth.domain.Profile
import com.imkks.menshealth.domain.SessionRecord
import com.imkks.menshealth.domain.StreakState
import com.imkks.menshealth.domain.StrengthScore
import com.imkks.menshealth.reminders.ReminderPermissions
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.imkks.menshealth.ui.components.AuroraCanvas
import com.imkks.menshealth.ui.components.GlassCard
import com.imkks.menshealth.ui.components.GlassChip
import com.imkks.menshealth.ui.components.LivingOrb
import com.imkks.menshealth.ui.components.PrimaryCta
import com.imkks.menshealth.ui.components.ScreenHeader
import com.imkks.menshealth.ui.components.SectionTitle
import com.imkks.menshealth.ui.components.StreakPill
import com.imkks.menshealth.ui.components.WeekRing
import com.imkks.menshealth.ui.theme.Aurora
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// Shared bits
// ---------------------------------------------------------------------------

@Composable
private fun ScrollScreen(
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    AuroraCanvas {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { content() }
    }
}

@Composable
private fun Body(text: String, muted: Boolean = true) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = if (muted) Aurora.TextMuted else Aurora.TextPrimary,
    )
}

@Composable
private fun ChipRows(labels: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        labels.chunked(2).forEachIndexed { row, chunk ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                chunk.forEachIndexed { col, label ->
                    val index = row * 2 + col
                    GlassChip(text = label, selected = index == selectedIndex) { onSelect(index) }
                }
            }
        }
    }
}

private fun formatClock(minuteOfDay: Int): String =
    String.format(Locale.US, "%d:%02d", minuteOfDay / 60, minuteOfDay % 60)

private fun formatDuration(sec: Int): String =
    if (sec >= 3600) "${sec / 3600}h ${(sec % 3600) / 60}m" else "${sec / 60}:${String.format(Locale.US, "%02d", sec % 60)}"

// ---------------------------------------------------------------------------
// Onboarding — 6 honest steps, every question changes the plan, skippable.
// ---------------------------------------------------------------------------

@Composable
fun OnboardingScreen(onDone: (Profile) -> Unit, onSkip: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    var goal by remember { mutableStateOf(Goal.CONTROL) }
    var ageBand by remember { mutableStateOf("31–45") }
    var selfRating by remember { mutableIntStateOf(2) }
    var canIsolate by remember { mutableStateOf<Boolean?>(null) }
    var anchor by remember { mutableStateOf(Anchor.COFFEE) }
    var sessionsPerDay by remember { mutableIntStateOf(2) }
    val totalSteps = 6

    // -- Notification permission (must-have #3), asked at the anchor step --
    // Rationale first, system dialog only on an explicit tap, decline is a
    // first-class outcome: onboarding continues with reminders off and the
    // settings re-enable path is named. No surprise prompt on Continue.
    val context = LocalContext.current
    // null = not chosen yet, true = reminders wanted, false = not now/declined.
    var remindersChoice by remember { mutableStateOf<Boolean?>(null) }
    var permissionDenied by remember { mutableStateOf(false) }
    // Re-check grant state when returning from system Settings.
    var resumeTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationsGranted = remember(resumeTick) {
        ReminderPermissions.notificationsGranted(context)
    }
    val exactAlarmsOk = remember(resumeTick, remindersChoice) {
        ReminderPermissions.canScheduleExactAlarms(context)
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            remindersChoice = true
            permissionDenied = false
        } else {
            remindersChoice = false
            permissionDenied = true
        }
    }
    // Granted in system Settings after an earlier decline -> honour it.
    LaunchedEffect(resumeTick) {
        if (permissionDenied && ReminderPermissions.notificationsGranted(context)) {
            remindersChoice = true
            permissionDenied = false
        }
    }
    // Effective state saved into the profile: on only when actually granted
    // (pre-Android-13 / already-granted defaults on, as before; Android 13+
    // without a grant defaults off rather than silently never firing).
    val remindersOn = notificationsGranted && remindersChoice != false

    ScrollScreen {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (step > 0) {
                TextButton(onClick = { step-- }) {
                    Text("Back", color = Aurora.Mint)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription = "Step ${step + 1} of $totalSteps"
                },
            ) {
                repeat(totalSteps) { i ->
                    Box(
                        Modifier
                            .size(if (i == step) 10.dp else 7.dp)
                            .clip(CircleShape)
                            .background(if (i <= step) Aurora.Mint else Aurora.GlassBorder),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onSkip) {
                Text("Skip — just explore", color = Aurora.TextMuted)
            }
        }

        when (step) {
            0 -> {
                Entrance(index = 0) {
                    Column {
                        RitualEyebrow("A private strength ritual")
                        Spacer(Modifier.height(14.dp))
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            LivingOrb(
                                phaseProgress = 0f,
                                intensity = 0.35f,
                                label = PlanEngine.sessionDurationLabel(1)
                                    .removePrefix("about "),
                                sublabel = "a day, to start",
                                contentDescription = "Short sessions a day, to start",
                            )
                        }
                    }
                }
                Entrance(index = 1) {
                    Column {
                        Text(
                            "Train the muscle\nnobody talks about.",
                            style = MaterialTheme.typography.displaySmall,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(Modifier.height(12.dp))
                        Body(
                            "Short guided pelvic-floor sessions, a plan that adapts " +
                                "to you, and proof it is working.",
                            muted = false,
                        )
                    }
                }
                // The privacy promise is the hero, not fine print.
                Entrance(index = 2) {
                    GlassCard(Modifier.fillMaxWidth(), strong = true) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(Aurora.Teal.copy(alpha = 0.22f))
                                    .border(1.dp, Aurora.Teal.copy(alpha = 0.6f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = Aurora.Mint,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text(
                                    "Private by design",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Aurora.TextPrimary,
                                )
                                Text(
                                    "No account. Nothing leaves your phone.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Aurora.TextMuted,
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        ProofLine("No login, no analytics, no paywall")
                        Spacer(Modifier.height(8.dp))
                        ProofLine("Your answers only shape your plan, on this device")
                        Spacer(Modifier.height(8.dp))
                        ProofLine("Discreet reminders — no health words on your lock screen")
                    }
                }
                PrimaryCta("Continue", onClick = { step++ }, modifier = Modifier.fillMaxWidth())
                Text(
                    "Training and education, not medical treatment. If you have pain " +
                        "or a medical condition, talk to a clinician first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Aurora.TextMuted,
                )
            }
            1 -> {
                RitualEyebrow("Your goal")
                Text(
                    "What matters most?",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Aurora.TextPrimary,
                )
                Body("One goal is enough — it tunes your plan, tips and reading path. You can change it later.")
                ChipRows(Goal.entries.map { it.label }, Goal.entries.indexOf(goal)) {
                    goal = Goal.entries[it]
                }
                PrimaryCta("Continue", onClick = { step++ }, modifier = Modifier.fillMaxWidth())
            }
            2 -> {
                RitualEyebrow("Your baseline")
                Text(
                    "A little about you",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Aurora.TextPrimary,
                )
                Body("Age band")
                val bands = listOf("18–30", "31–45", "46–60", "60+")
                ChipRows(bands, bands.indexOf(ageBand)) { ageBand = bands[it] }
                Body("How would you rate your pelvic-floor control today?")
                ChipRows(listOf("1 · Just starting", "2", "3", "4", "5 · Strong"), selfRating - 1) {
                    selfRating = it + 1
                }
                Body("Honest is useful — this only sets your starting level. The pelvic test will measure the real thing.")
                PrimaryCta("Continue", onClick = { step++ }, modifier = Modifier.fillMaxWidth())
            }
            3 -> {
                RitualEyebrow("Your baseline")
                Text(
                    "Can you isolate the muscle?",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Aurora.TextPrimary,
                )
                Body("The squeeze you would use to stop urine flow mid-stream — without clenching glutes, thighs or abs, and without holding your breath.")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassChip("Yes, I can feel it", selected = canIsolate == true) { canIsolate = true }
                    GlassChip("Not sure", selected = canIsolate == false) { canIsolate = false }
                }
                if (canIsolate == false) {
                    GlassCard(Modifier.fillMaxWidth(), strong = true) {
                        Text("No problem — most men start here.", color = Aurora.TextPrimary,
                            style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Body("Before your first session, you'll do the 1-minute " +
                            "find-the-muscle guide — then Day 1 starts. That way you " +
                            "train the right muscle from the start.")
                    }
                }
                PrimaryCta(
                    "Continue",
                    onClick = { if (canIsolate == null) canIsolate = false; step++ },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            4 -> {
                RitualEyebrow("Your anchor")
                Text(
                    "After what will you train?",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Aurora.TextPrimary,
                )
                Body("Attaching training to something you already do beats willpower. " +
                    "Your reminder will reference this moment, not just a clock time.")
                ChipRows(Anchor.entries.map { it.label }, Anchor.entries.indexOf(anchor)) {
                    anchor = Anchor.entries[it]
                }
                Body("Sessions per day")
                val startLevel = PlanEngine.onboardingPlan(
                    selfRating, canIsolate, ageBand = ageBand,
                ).recommendedLevel
                val startDuration = PlanEngine.sessionDurationLabel(startLevel)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassChip(
                        "2 × ${startDuration.removePrefix("about ")}",
                        selected = sessionsPerDay == 2,
                    ) { sessionsPerDay = 2 }
                    GlassChip(
                        "3 × ${startDuration.removePrefix("about ")}",
                        selected = sessionsPerDay == 3,
                    ) { sessionsPerDay = 3 }
                }
                GlassCard(Modifier.fillMaxWidth(), strong = true) {
                    Text(
                        "A discreet nudge at your anchor",
                        style = MaterialTheme.typography.titleMedium,
                        color = Aurora.TextPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Body(
                        "One reminder ${anchor.label.lowercase()} " +
                            "(~${formatClock(anchor.defaultMinuteOfDay)}): " +
                            "“${anchor.label}: your session, $startDuration.” " +
                            "One gentle " +
                            "follow-up at most, then silence. Lock-screen text stays " +
                            "neutral — no health words — and nothing leaves your phone.",
                    )
                    Spacer(Modifier.height(12.dp))
                    when {
                        remindersOn -> {
                            Body(
                                "Reminders on. Change the time, days or turn them " +
                                    "off anytime in Settings > Reminders.",
                                muted = false,
                            )
                            if (!exactAlarmsOk) {
                                Spacer(Modifier.height(8.dp))
                                Body(
                                    "Exact-alarm access is off, so reminders may " +
                                        "land a little after your anchor instead of " +
                                        "right on it. That's fine — or allow exact " +
                                        "alarms for on-time nudges.",
                                )
                                Spacer(Modifier.height(8.dp))
                                GlassChip("Open exact-alarm settings") {
                                    runCatching {
                                        context.startActivity(
                                            ReminderPermissions
                                                .exactAlarmSettingsIntent(context),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = { remindersChoice = false }) {
                                Text("Not now — keep reminders off", color = Aurora.TextMuted)
                            }
                        }
                        permissionDenied -> {
                            Body(
                                "No reminders — that's fine. Training works " +
                                    "exactly the same, and you can turn reminders " +
                                    "on anytime in Settings > Reminders.",
                                muted = false,
                            )
                            Spacer(Modifier.height(8.dp))
                            GlassChip("Open notification settings") {
                                runCatching {
                                    context.startActivity(
                                        ReminderPermissions
                                            .appNotificationSettingsIntent(context),
                                    )
                                }
                            }
                        }
                        remindersChoice == false -> {
                            Body(
                                "Reminders off. You can turn them on anytime " +
                                    "in Settings > Reminders.",
                                muted = false,
                            )
                            Spacer(Modifier.height(8.dp))
                            GlassChip("Turn on reminders") {
                                if (ReminderPermissions.needsNotificationPermission(context)) {
                                    notificationLauncher.launch(
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    )
                                } else {
                                    remindersChoice = true
                                }
                            }
                        }
                        else -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                GlassChip("Turn on reminders", selected = true) {
                                    if (ReminderPermissions
                                            .needsNotificationPermission(context)
                                    ) {
                                        notificationLauncher.launch(
                                            Manifest.permission.POST_NOTIFICATIONS,
                                        )
                                    } else {
                                        remindersChoice = true
                                    }
                                }
                                GlassChip("Not now") { remindersChoice = false }
                            }
                            Spacer(Modifier.height(8.dp))
                            Body("Either way you can continue — this never blocks your plan.")
                        }
                    }
                }
                PrimaryCta("See my plan", onClick = { step++ }, modifier = Modifier.fillMaxWidth())
            }
            else -> {
                val onboardingPlan = PlanEngine
                    .onboardingPlan(selfRating, canIsolate, ageBand = ageBand)
                // The prescription moment: your starting level, in the open,
                // with every reason shown — a commitment, not a form result.
                Entrance(index = 0) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        RitualEyebrow("Your prescription")
                        Spacer(Modifier.height(14.dp))
                        LivingOrb(
                            phaseProgress = onboardingPlan.recommendedLevel / 5f,
                            intensity = 0.55f,
                            label = "L${onboardingPlan.recommendedLevel}",
                            sublabel = "$sessionsPerDay × " +
                                PlanEngine.sessionDurationLabel(
                                    onboardingPlan.recommendedLevel,
                                ).removePrefix("about ") + " a day",
                            modifier = Modifier.size(200.dp),
                            contentDescription = "Starting at level " +
                                "${onboardingPlan.recommendedLevel}, $sessionsPerDay " +
                                "sessions a day",
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "Your plan, in the open",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Aurora.TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                Entrance(index = 1) {
                GlassCard(Modifier.fillMaxWidth(), strong = true) {
                    ProofLine("Goal: ${goal.label} — tips and library paths are ordered for it.")
                    Spacer(Modifier.height(10.dp))
                    Body(onboardingPlan.summary, muted = false)
                    onboardingPlan.reasons.forEach { reason -> Body(reason) }
                    Spacer(Modifier.height(6.dp))
                    ProofLine("Anchor: ${anchor.label.lowercase()} (~${formatClock(anchor.defaultMinuteOfDay)})")
                    if (canIsolate == false) {
                        Body(
                            "First: the 1-minute find-the-muscle guide, then " +
                                "your first session.",
                            muted = false,
                        )
                    }
                    Body(
                        if (remindersOn) {
                            "Reminders: on, ${anchor.label.lowercase()} " +
                                "(~${formatClock(anchor.defaultMinuteOfDay)}), discreet."
                        } else {
                            "Reminders: off — turn them on anytime in " +
                                "Settings > Reminders."
                        },
                        muted = false,
                    )
                    Spacer(Modifier.height(8.dp))
                    ProofLine("First pelvic test within 7 days — that is your baseline proof.")
                    Spacer(Modifier.height(12.dp))
                    Body("Bad day? A 60-second session always counts. Miss a day? " +
                        "You pick up where you left off — no streak threats, no guilt.")
                }
                }
                Text(
                    "This is the commitment: ${anchor.label.lowercase()}, " +
                        "$sessionsPerDay short sessions. Everything else adapts.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Aurora.TextPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                PrimaryCta(
                    "Start Day 1",
                    onClick = {
                        onDone(
                            Profile(
                                goal = goal,
                                anchor = anchor,
                                anchorMinuteOfDay = anchor.defaultMinuteOfDay,
                                sessionsPerDay = sessionsPerDay,
                                ageBand = ageBand,
                                selfRating = selfRating,
                                canIsolate = canIsolate,
                                onboardingDone = true,
                                level = onboardingPlan.recommendedLevel,
                                remindersEnabled = remindersOn,
                            ),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Library — real catalogue metadata; player/reader land in Batch 3.
// ---------------------------------------------------------------------------

@Composable
fun LibraryScreen(content: ContentData, onOpenDownloads: () -> Unit, onAvatar: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    val tabs = listOf(
        "Listen · ${content.podcasts.size}",
        "Read · ${content.articles.size}",
        "Guides · ${content.guides.size}",
        "Saved",
    )
    val q = query.trim().lowercase()

    AuroraCanvas {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ScreenHeader(
                    title = "Library",
                    subtitle = "Learn on your walk, read after training",
                    onAvatar = onAvatar,
                )
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search titles", color = Aurora.TextMuted) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = Aurora.TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Aurora.TextPrimary,
                        unfocusedTextColor = Aurora.TextPrimary,
                        focusedBorderColor = Aurora.Teal,
                        unfocusedBorderColor = Aurora.GlassBorder,
                        focusedContainerColor = Aurora.GlassFill,
                        unfocusedContainerColor = Aurora.GlassFill,
                        cursorColor = Aurora.Mint,
                    ),
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    tabs.forEachIndexed { i, label ->
                        GlassChip(label, selected = tab == i) { tab = i }
                    }
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth(), strong = true) {
                    Text("Your curriculum path", style = MaterialTheme.typography.titleMedium,
                        color = Aurora.TextPrimary)
                    Spacer(Modifier.height(6.dp))
                    Body("${content.podcasts.size} episodes (${formatDuration(content.podcasts.sumOf { it.durationSec })}), " +
                        "${content.articles.size} articles and ${content.guides.size} guides. " +
                        "The player and reader arrive in the next batch — the catalogue below is already real.")
                    Spacer(Modifier.height(10.dp))
                    GlassChip("Downloads & storage") { onOpenDownloads() }
                }
            }
            when (tab) {
                0 -> {
                    val items = content.podcasts.filter { q.isEmpty() || it.title.lowercase().contains(q) }
                    if (items.isEmpty()) item { Body("No episodes match “$query”.") }
                    items(items, key = { it.id }) { p ->
                        GlassCard(Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(44.dp).clip(CircleShape)
                                        .background(Aurora.GlassStrongFill)
                                        .border(1.dp, Aurora.GlassBorder, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Aurora.Mint)
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(p.title, style = MaterialTheme.typography.titleSmall,
                                        color = Aurora.TextPrimary)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "${p.category} · ${formatDuration(p.durationSec)} · " +
                                            "not downloaded · ${String.format(Locale.US, "%.1f", p.sizeMb)} MB",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Aurora.TextMuted,
                                    )
                                }
                            }
                        }
                    }
                }
                1, 2 -> {
                    val source = if (tab == 1) content.articles else content.guides
                    val items = source.filter { q.isEmpty() || it.title.lowercase().contains(q) }
                    if (items.isEmpty()) item { Body("Nothing matches “$query”.") }
                    items(items, key = { it.id }) { a ->
                        GlassCard(Modifier.fillMaxWidth()) {
                            Text(a.title, style = MaterialTheme.typography.titleSmall,
                                color = Aurora.TextPrimary)
                            Spacer(Modifier.height(4.dp))
                            Text("${a.category} · ${a.readMinutes} min read",
                                style = MaterialTheme.typography.bodySmall, color = Aurora.TextMuted)
                        }
                    }
                }
                else -> item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Text("Nothing saved yet", style = MaterialTheme.typography.titleMedium,
                            color = Aurora.TextPrimary)
                        Spacer(Modifier.height(6.dp))
                        Body("When the reader and player land, anything you save will live here — on this phone only.")
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Progress — real data only; empty states say so.
// ---------------------------------------------------------------------------

@Composable
fun ProgressScreen(
    streak: StreakState,
    sessions: List<SessionRecord>,
    tests: List<PelvicTestRecord>,
    strength: StrengthScore,
    onAvatar: () -> Unit,
) {
    val today = remember { LocalDate.now().toEpochDay() }
    val completed = sessions.filter { it.completed }
    val totalMinutes = (completed.sumOf { it.durationSec } / 60.0).roundToInt()
    val weekDone = (0..6).count { (today - it) in streak.trainedDays }

    ScrollScreen {
        ScreenHeader(title = "Progress", subtitle = "Proof, not vanity stats", onAvatar = onAvatar)

        if (completed.isEmpty()) {
            GlassCard(Modifier.fillMaxWidth(), strong = true) {
                Text("No sessions yet", style = MaterialTheme.typography.titleLarge,
                    color = Aurora.TextPrimary)
                Spacer(Modifier.height(6.dp))
                Body("Your first short session starts the streak, the heatmap and " +
                    "your strength score. Nothing here is pre-filled or estimated.")
            }
        }

        GlassCard(Modifier.fillMaxWidth(), strong = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WeekRing(done = weekDone, total = 7)
                Spacer(Modifier.width(18.dp))
                Column {
                    StreakPill(streak = streak.currentStreak, freezes = streak.freezesAvailable)
                    Spacer(Modifier.height(10.dp))
                    Body("Longest streak: ${streak.longestStreak} days", muted = false)
                    Body("${completed.size} sessions · $totalMinutes minutes trained", muted = false)
                }
            }
        }

        SectionTitle("Last 35 days")
        GlassCard(Modifier.fillMaxWidth()) {
            val days = (34 downTo 0).map { today - it }
            days.chunked(7).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    week.forEach { day ->
                        val color = when {
                            day in streak.trainedDays -> Aurora.Mint
                            day in streak.freezesUsedDays -> Aurora.Teal
                            day in streak.restDays -> Aurora.GlassStrongFill
                            else -> Aurora.GlassFill
                        }
                        Box(
                            Modifier.size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(color)
                                .border(
                                    1.dp,
                                    if (day == today) Aurora.Mint else Aurora.GlassBorder,
                                    RoundedCornerShape(10.dp),
                                ),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Body("Mint = trained · teal = freeze used · pale = planned rest. Rest is part of the plan, not a failure.")
        }

        SectionTitle("Strength score")
        GlassCard(Modifier.fillMaxWidth()) {
            Text("${strength.score}", style = MaterialTheme.typography.displaySmall,
                color = Aurora.Mint)
            Spacer(Modifier.height(6.dp))
            Body(strength.explanation)
        }

        SectionTitle("Pelvic test trend")
        GlassCard(Modifier.fillMaxWidth()) {
            if (tests.isEmpty()) {
                Body("No pelvic test yet. Your first test sets the baseline — " +
                    "longest hold and reps, charted here week to week.")
            } else {
                val sorted = tests.sortedBy { it.epochDay }
                val maxHold = sorted.maxOf { it.longestHoldSec }.coerceAtLeast(1)
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    sorted.takeLast(10).forEach { t ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${t.longestHoldSec}s", style = MaterialTheme.typography.labelMedium,
                                color = Aurora.TextPrimary)
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier.width(26.dp)
                                    .height((24 + 72 * t.longestHoldSec / maxHold).dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Aurora.Teal),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                val latest = sorted.last()
                Body("Latest: ${latest.longestHoldSec}s longest hold · ${latest.reps} reps · " +
                    "${sorted.size} test${if (sorted.size == 1) "" else "s"} total")
            }
        }

        SectionTitle("Badges")
        val badges = listOf(
            Triple("First session", "Show up once", completed.isNotEmpty()),
            Triple("One week consistent", "7-day streak", streak.longestStreak >= 7),
            Triple("It's a habit now", "30-day streak", streak.longestStreak >= 30),
            Triple("Ten sessions", "10 completed sessions", completed.size >= 10),
            Triple("Fifty sessions", "50 completed sessions", completed.size >= 50),
            Triple("Baseline set", "First pelvic test", tests.isNotEmpty()),
            Triple("10-second hold", "Pelvic test hold of 10s+", tests.any { it.longestHoldSec >= 10 }),
        )
        badges.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (name, how, earned) ->
                    GlassCard(Modifier.weight(1f)) {
                        Icon(
                            if (earned) Icons.Filled.Check else Icons.Filled.Star,
                            contentDescription = null,
                            tint = if (earned) Aurora.Mint else Aurora.TextMuted,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(name, style = MaterialTheme.typography.titleSmall,
                            color = if (earned) Aurora.TextPrimary else Aurora.TextMuted)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (earned) "Earned · $how" else "Not yet · $how",
                            style = MaterialTheme.typography.bodySmall,
                            color = Aurora.TextMuted,
                        )
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Settings
// ---------------------------------------------------------------------------

@Composable
fun SettingsScreen(
    profile: Profile,
    onProfileChange: (Profile) -> Unit,
    onBack: () -> Unit,
    onReset: () -> Unit,
) {
    var confirmReset by remember { mutableStateOf(false) }

    ScrollScreen {
        ScreenHeader(title = "Settings", subtitle = "Autonomy everywhere", onBack = onBack)

        GlassCard(Modifier.fillMaxWidth()) {
            SettingSwitch(
                title = "Reminders",
                subtitle = "At your anchor, plus one gentle follow-up. Never more than two a day.",
                checked = profile.remindersEnabled,
            ) { onProfileChange(profile.copy(remindersEnabled = it)) }
            Spacer(Modifier.height(14.dp))
            SettingSwitch(
                title = "Discreet notifications",
                subtitle = "Neutral lock-screen text — no health words.",
                checked = profile.discreetNotifications,
            ) { onProfileChange(profile.copy(discreetNotifications = it)) }
        }

        SectionTitle("Your anchor")
        Body("Currently: ${profile.anchor.label} (~${formatClock(profile.anchorMinuteOfDay)}). " +
            "If sessions keep slipping past it, move the anchor — that is cue repair, not failure.")
        ChipRows(Anchor.entries.map { it.label }, Anchor.entries.indexOf(profile.anchor)) {
            val a = Anchor.entries[it]
            onProfileChange(profile.copy(anchor = a, anchorMinuteOfDay = a.defaultMinuteOfDay))
        }

        SectionTitle("Sessions per day")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val duration = PlanEngine.sessionDurationLabel(profile.level)
                .removePrefix("about ")
            GlassChip("2 × $duration", selected = profile.sessionsPerDay == 2) {
                onProfileChange(profile.copy(sessionsPerDay = 2))
            }
            GlassChip("3 × $duration", selected = profile.sessionsPerDay == 3) {
                onProfileChange(profile.copy(sessionsPerDay = 3))
            }
        }

        SectionTitle("Session cues")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CueMode.entries.forEach { mode ->
                GlassChip(
                    mode.name.lowercase().replaceFirstChar { it.uppercase() },
                    selected = profile.cueMode == mode,
                ) { onProfileChange(profile.copy(cueMode = mode)) }
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Text("Your data", style = MaterialTheme.typography.titleMedium, color = Aurora.TextPrimary)
            Spacer(Modifier.height(6.dp))
            Body("Everything lives on this phone. Export/backup (a JSON file you keep) " +
                "arrives with the downloads batch — until then, uninstalling deletes your history.")
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Text("About & disclaimer", style = MaterialTheme.typography.titleMedium,
                color = Aurora.TextPrimary)
            Spacer(Modifier.height(6.dp))
            Body("Men's Health is training and education, not medical treatment, and does " +
                "not diagnose or treat any condition. Stop if you feel pain, and talk to a " +
                "clinician about symptoms, medication, or post-surgery recovery.")
        }

        Box(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .border(1.dp, Aurora.GlassBorder, RoundedCornerShape(50))
                .clickable { confirmReset = true }
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Reset all progress", color = Aurora.TextPrimary,
                style = MaterialTheme.typography.titleMedium)
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset everything?") },
            text = {
                Text("Sessions, streaks, tests and settings on this phone will be deleted. " +
                    "There is no account and no cloud copy, so this cannot be undone.")
            },
            confirmButton = {
                TextButton(onClick = { confirmReset = false; onReset() }) {
                    Text("Reset", color = Aurora.Mint)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text("Keep my progress", color = Aurora.TextMuted)
                }
            },
            containerColor = Aurora.Deep,
            titleContentColor = Aurora.TextPrimary,
            textContentColor = Aurora.TextMuted,
        )
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Aurora.TextPrimary)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Aurora.TextMuted)
        }
        Spacer(Modifier.width(14.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Aurora.Ink,
                checkedTrackColor = Aurora.Teal,
                uncheckedThumbColor = Aurora.TextMuted,
                uncheckedTrackColor = Aurora.GlassFill,
                uncheckedBorderColor = Aurora.GlassBorder,
            ),
        )
    }
}

// ---------------------------------------------------------------------------
// Downloads — honest placeholder until the Cloudflare library is connected.
// ---------------------------------------------------------------------------

@Composable
fun DownloadsScreen(content: ContentData, onBack: () -> Unit) {
    var wifiOnly by remember { mutableStateOf(true) }
    val podcastMb = content.podcasts.sumOf { it.sizeMb }

    ScrollScreen {
        ScreenHeader(title = "Downloads", subtitle = "Offline library storage", onBack = onBack)

        Row {
            GlassChip("Catalogue up to date", selected = true) {}
        }
        Body("Training works fully offline today. The media library (podcast audio, " +
            "fitness videos, covers) downloads once from Cloudflare and then also works " +
            "offline — that connection is not live yet, so download buttons below are " +
            "honestly disabled rather than pretending.")

        GlassCard(Modifier.fillMaxWidth(), strong = true) {
            Text("Podcasts", style = MaterialTheme.typography.titleLarge, color = Aurora.TextPrimary)
            Spacer(Modifier.height(6.dp))
            Body("${content.podcasts.size} episodes · ${String.format(Locale.US, "%.0f", podcastMb)} MB total · " +
                "${formatDuration(content.podcasts.sumOf { it.durationSec })} of audio")
            Spacer(Modifier.height(12.dp))
            Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                Text("Download all podcasts")
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Text("Fitness videos", style = MaterialTheme.typography.titleLarge,
                color = Aurora.TextPrimary)
            Spacer(Modifier.height(6.dp))
            Body("${content.programs.size} programs · " +
                "${content.programs.sumOf { it.exercises.size }} exercise slots. " +
                "Exact pack size is confirmed when the library is connected.")
            Spacer(Modifier.height(12.dp))
            Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                Text("Download fitness videos")
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Text("Covers", style = MaterialTheme.typography.titleLarge, color = Aurora.TextPrimary)
            Spacer(Modifier.height(6.dp))
            Body("${content.podcasts.size + content.articles.size} podcast and article covers. " +
                "Placeholder tiles are shown until real covers download.")
            Spacer(Modifier.height(12.dp))
            Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                Text("Download covers")
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            SettingSwitch(
                title = "Wi-Fi only",
                subtitle = "Never download media on mobile data.",
                checked = wifiOnly,
            ) { wifiOnly = it }
        }

        Text(
            "Available when the Cloudflare library is connected. Nothing is downloaded " +
                "silently, and you will see exact sizes before anything starts.",
            style = MaterialTheme.typography.bodyMedium,
            color = Aurora.TextMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
