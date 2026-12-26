package com.imkks.menshealth.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.imkks.menshealth.domain.Anchor
import com.imkks.menshealth.domain.Goal
import com.imkks.menshealth.domain.PlanEngine
import com.imkks.menshealth.domain.Profile
import com.imkks.menshealth.reminders.ReminderPermissions
import com.imkks.menshealth.ui.components.AuroraCanvas
import com.imkks.menshealth.ui.components.GlassCard
import com.imkks.menshealth.ui.components.GlassChip
import com.imkks.menshealth.ui.components.LivingOrb
import com.imkks.menshealth.ui.components.PrimaryCta
import com.imkks.menshealth.ui.theme.Aurora
import java.util.Locale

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

/** Sentence-case quiet label (shared eyebrow replacement for this lane). */
@Composable
private fun QuietLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = Aurora.TextMuted,
    )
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.chunked(2).forEachIndexed { row, chunk ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                chunk.forEachIndexed { col, label ->
                    val index = row * 2 + col
                    GlassChip(
                        text = label,
                        selected = index == selectedIndex,
                        modifier = if (chunk.size == 2) Modifier.weight(1f) else Modifier,
                    ) { onSelect(index) }
                }
            }
        }
    }
}

private fun formatClock(minuteOfDay: Int): String =
    String.format(Locale.US, "%d:%02d", minuteOfDay / 60, minuteOfDay % 60)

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
                    Text("Back", color = Aurora.TextPrimary)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription = "Step ${step + 1} of $totalSteps"
                },
            ) {
                repeat(totalSteps) { i ->
                    Box(
                        Modifier
                            .size(if (i == step) 12.dp else 8.dp)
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
                            "Train the muscle\nnobody talks about",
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
                // The orb is the moment; privacy is quiet proof under it.
                Entrance(index = 2) {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Aurora.Teal.copy(alpha = 0.22f))
                                    .border(1.dp, Aurora.Teal.copy(alpha = 0.6f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = Aurora.Mint,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    "Private by design",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Aurora.TextPrimary,
                                )
                                Text(
                                    "No account. Nothing leaves your phone.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Aurora.TextMuted,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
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
                QuietLabel("Your goal")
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
                QuietLabel("Your baseline")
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
                QuietLabel("Your baseline")
                Text(
                    "Can you isolate the muscle?",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Aurora.TextPrimary,
                )
                Body("The squeeze you would use to stop urine flow mid-stream — without clenching glutes, thighs or abs, and without holding your breath.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassChip("Yes, I can feel it", selected = canIsolate == true) { canIsolate = true }
                    GlassChip("Not sure", selected = canIsolate == false) { canIsolate = false }
                }
                if (canIsolate == false) {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Text("No problem — most men start here", color = Aurora.TextPrimary,
                            style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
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
                QuietLabel("Your anchor")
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassChip(
                        "2 × ${startDuration.removePrefix("about ")}",
                        selected = sessionsPerDay == 2,
                    ) { sessionsPerDay = 2 }
                    GlassChip(
                        "3 × ${startDuration.removePrefix("about ")}",
                        selected = sessionsPerDay == 3,
                    ) { sessionsPerDay = 3 }
                }
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(
                        "A discreet nudge at your anchor",
                        style = MaterialTheme.typography.titleMedium,
                        color = Aurora.TextPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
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
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlassChip("Turn on reminders") {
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
                // The plan moment: your starting level, in the open,
                // with every reason shown.
                Entrance(index = 0) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        QuietLabel("Your starting plan")
                        Spacer(Modifier.height(12.dp))
                        LivingOrb(
                            phaseProgress = onboardingPlan.recommendedLevel / 5f,
                            intensity = 0.55f,
                            label = "L${onboardingPlan.recommendedLevel}",
                            sublabel = "$sessionsPerDay × " +
                                PlanEngine.sessionDurationLabel(
                                    onboardingPlan.recommendedLevel,
                                ).removePrefix("about ") + " a day",
                            modifier = Modifier.size(176.dp),
                            contentDescription = "Starting at level " +
                                "${onboardingPlan.recommendedLevel}, $sessionsPerDay " +
                                "sessions a day",
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Your plan, in the open",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Aurora.TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                Entrance(index = 1) {
                GlassCard(Modifier.fillMaxWidth()) {
                    ProofLine("Goal: ${goal.label} — tips and library paths are ordered for it")
                    Spacer(Modifier.height(12.dp))
                    Body(onboardingPlan.summary, muted = false)
                    onboardingPlan.reasons.forEach { reason -> Body(reason) }
                    Spacer(Modifier.height(8.dp))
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
                    "${anchor.label}, $sessionsPerDay short sessions — " +
                        "everything else adapts.",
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
