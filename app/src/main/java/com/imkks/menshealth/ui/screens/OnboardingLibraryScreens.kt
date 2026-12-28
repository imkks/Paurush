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
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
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
// Onboarding — 5 steps, every question changes the plan, skippable.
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
    val totalSteps = 5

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
                            .width(if (i == step) 24.dp else 8.dp)
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (i <= step) Aurora.Crimson else Aurora.HairlineStrong,
                            ),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onSkip) {
                Text("Skip", color = Aurora.TextMuted)
            }
        }

        when (step) {
            0 -> {
                Entrance(index = 0) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "PAURUSH",
                            style = MaterialTheme.typography.labelLarge,
                            color = Aurora.TextMuted,
                            letterSpacing = 3.sp,
                        )
                        Spacer(Modifier.height(24.dp))
                        LivingOrb(
                            phaseProgress = 0f,
                            intensity = 0.55f,
                            label = "",
                            sublabel = "",
                            modifier = Modifier.size(240.dp),
                            contentDescription = "Paurush orb",
                        )
                    }
                }
                Entrance(index = 1) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "Train what\nno one sees.",
                            style = MaterialTheme.typography.displayMedium,
                            color = Aurora.TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            PlanEngine.sessionDurationLabel(1)
                                .replaceFirstChar { it.uppercase() } +
                                " a day. Private. Works offline.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Aurora.TextMuted,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(20.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassChip(text = "Private", icon = Icons.Filled.Lock)
                            GlassChip(text = "Offline", icon = Icons.Outlined.DownloadDone)
                            GlassChip(
                                text = PlanEngine.sessionDurationLabel(1)
                                    .removePrefix("about ") + "/day",
                                icon = Icons.Outlined.Schedule,
                            )
                        }
                    }
                }
                PrimaryCta("Begin", onClick = { step++ }, modifier = Modifier.fillMaxWidth())
                Text(
                    "No account. Training, not treatment. " +
                        "Pain or a condition? See a clinician first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Aurora.TextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            1 -> {
                QuietLabel("Your goal")
                Text(
                    "What matters most?",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Aurora.TextPrimary,
                )
                Body("One goal. Change anytime.")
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
                Body("Control today, 1–5?")
                ChipRows(listOf("1 · Just starting", "2", "3", "4", "5 · Strong"), selfRating - 1) {
                    selfRating = it + 1
                }
                Body("Sets your start level only.")
                Body("Can you isolate the muscle?", muted = false)
                Body("Stop-the-flow squeeze. Glutes, thighs, abs: soft.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassChip("Yes", selected = canIsolate == true) { canIsolate = true }
                    GlassChip("Not sure", selected = canIsolate == false) { canIsolate = false }
                }
                if (canIsolate == false) {
                    Body("First: 1-min find-the-muscle. Then Day 1.", muted = false)
                }
                PrimaryCta(
                    "Continue",
                    onClick = { if (canIsolate == null) canIsolate = false; step++ },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            3 -> {
                QuietLabel("Your anchor")
                Text(
                    "After what will you train?",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Aurora.TextPrimary,
                )
                Body("Attach it to your day.")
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
                        "Discreet reminder",
                        style = MaterialTheme.typography.titleMedium,
                        color = Aurora.TextPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Body(
                        "${anchor.label} · ~${formatClock(anchor.defaultMinuteOfDay)}. " +
                            "1 reminder + 1 follow-up max. Neutral lock-screen text.",
                    )
                    Spacer(Modifier.height(12.dp))
                    when {
                        remindersOn -> {
                            Body("On. Change in Settings > Reminders.", muted = false)
                            if (!exactAlarmsOk) {
                                Spacer(Modifier.height(8.dp))
                                Body("Reminders may run late. Allow exact alarms?")
                                Spacer(Modifier.height(8.dp))
                                GlassChip("Exact-alarm settings") {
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
                                Text("Not now", color = Aurora.TextMuted)
                            }
                        }
                        permissionDenied -> {
                            Body("Off. Turn on in Settings.", muted = false)
                            Spacer(Modifier.height(8.dp))
                            GlassChip("Notification settings") {
                                runCatching {
                                    context.startActivity(
                                        ReminderPermissions
                                            .appNotificationSettingsIntent(context),
                                    )
                                }
                            }
                        }
                        remindersChoice == false -> {
                            Body("Off. Turn on in Settings.", muted = false)
                            Spacer(Modifier.height(8.dp))
                            GlassChip("Turn on") {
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
                                GlassChip("Turn on") {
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
                        QuietLabel("Your plan")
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
                    }
                }
                Entrance(index = 1) {
                    GlassCard(Modifier.fillMaxWidth()) {
                        ProofLine("Goal: ${goal.label}")
                        Spacer(Modifier.height(12.dp))
                        ProofLine(
                            "Anchor: ${anchor.label.lowercase()} " +
                                "(~${formatClock(anchor.defaultMinuteOfDay)})",
                        )
                        Spacer(Modifier.height(12.dp))
                        ProofLine(
                            when {
                                canIsolate == false ->
                                    "First: 1-min guide, then Day 1"
                                remindersOn -> "Reminders on, discreet"
                                else -> "Reminders off"
                            },
                        )
                        Spacer(Modifier.height(12.dp))
                        Body("Bad day? 60 seconds counts.")
                    }
                }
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
