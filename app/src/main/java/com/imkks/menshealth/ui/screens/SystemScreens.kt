package com.imkks.menshealth.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.imkks.menshealth.domain.Anchor
import com.imkks.menshealth.domain.CueMode
import com.imkks.menshealth.domain.Goal
import com.imkks.menshealth.domain.PlanEngine
import com.imkks.menshealth.domain.Profile
import com.imkks.menshealth.reminders.ReminderPermissions
import com.imkks.menshealth.reminders.ReminderScheduler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.imkks.menshealth.ui.components.AuroraCanvas
import com.imkks.menshealth.ui.components.IconBadge
import com.imkks.menshealth.ui.components.GlassCard
import com.imkks.menshealth.ui.components.GlassChip
import com.imkks.menshealth.ui.components.PrimaryCta
import com.imkks.menshealth.ui.components.ScreenHeader
import com.imkks.menshealth.ui.components.SectionTitle
import com.imkks.menshealth.ui.theme.Aurora
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------
// System screens (Stitch batch 4: settings, reminder setup, backup).
// Discreet by default: notification previews honour the discreet toggle,
// including the lock-screen title (batch-4 correction).
// ---------------------------------------------------------------------------

@Composable
private fun SystemScaffold(content: @Composable () -> Unit) {
    AuroraCanvas(intensity = 0.55f) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp, top = 24.dp, bottom = 110.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { content() }
            }
        }
    }
}

@Composable
private fun SystemMuted(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = Aurora.TextMuted,
    )
}

private fun systemRowIcon(title: String) = when {
    title.contains("Reminder") || title.contains("nudge") ||
        title.contains("tip") || title.contains("retest") ->
        Icons.Outlined.NotificationsNone
    title.contains("Wi-Fi") -> Icons.Outlined.Wifi
    title.contains("Download") -> Icons.Outlined.DownloadDone
    title.contains("Backup") -> Icons.Outlined.Backup
    title.contains("Privacy") || title.contains("Discreet") -> Icons.Outlined.Lock
    title.contains("Restart") -> Icons.Outlined.RestartAlt
    title.contains("Why") -> Icons.Outlined.Info
    else -> Icons.Outlined.Settings
}

@Composable
private fun SystemSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    // Whole row is the switch: one TalkBack node, title included,
    // 48dp+ target instead of the bare Switch thumb area.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 8.dp),
    ) {
        IconBadge(icon = systemRowIcon(title), size = 44.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Aurora.TextPrimary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            SystemMuted(subtitle)
        }
        Spacer(modifier = Modifier.width(16.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Aurora.OnAccent,
                checkedTrackColor = Aurora.Crimson,
                uncheckedThumbColor = Aurora.TextMuted,
                uncheckedTrackColor = Aurora.GlassFill,
                uncheckedBorderColor = Aurora.GlassBorder,
            ),
        )
    }
}

@Composable
private fun SystemNavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        IconBadge(icon = systemRowIcon(title), size = 44.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Aurora.TextPrimary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            SystemMuted(subtitle)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Aurora.TextMuted,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SystemDivider() {
    // Divider-free: spacing carries the grouping (Stitch lists).
    Spacer(modifier = Modifier.height(8.dp))
}

/**
 * Level ring: arc is exactly level / total levels, labelled as such in
 * the column beside it — no sweep pretending to measure progress
 * within the level (that gate lives in Why this plan).
 */
@Composable
private fun LevelRing(level: Int, totalLevels: Int) {
    Box(
        modifier = Modifier
            .size(88.dp)
            .semantics {
                contentDescription = "Level $level of $totalLevels"
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(88.dp)) {
            val stroke = 6.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = Aurora.Hairline,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke),
            )
            drawArc(
                color = Aurora.Signal,
                startAngle = -90f,
                sweepAngle = 360f * level.coerceIn(0, totalLevels) / totalLevels,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke),
            )
        }
        Text(
            text = "L$level",
            style = MaterialTheme.typography.headlineSmall,
            color = Aurora.TextPrimary,
        )
    }
}

/** Chips in rows of [perRow] — avoids FlowRow API surface, wraps predictably. */
@Composable
private fun ChipRows(
    labels: List<String>,
    selectedIndex: Int,
    perRow: Int = 3,
    onSelect: (Int) -> Unit,
) {
    labels.chunked(perRow).forEach { rowLabels ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(vertical = 4.dp),
        ) {
            rowLabels.forEach { label ->
                val index = labels.indexOf(label)
                GlassChip(
                    text = label,
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                )
            }
        }
    }
}

private fun formatMinuteOfDay(minuteOfDay: Int): String {
    val m = ((minuteOfDay % 1440) + 1440) % 1440
    val hour24 = m / 60
    val minute = m % 60
    val amPm = if (hour24 < 12) "am" else "pm"
    val hour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    return String.format(Locale.getDefault(), "%d:%02d %s", hour12, minute, amPm)
}

/**
 * Reset-all file cleanup (audit §12: downloaded files were orphaned).
 * Downloads live under filesDir/downloads (ContentDownloader); reset
 * deletes that tree plus any partial ".part" files inside it.
 * AppNav cancels in-flight downloads (ContentDownloader.shutdown via
 * SettingsHomeScreen.onBeforeReset) before this runs.
 */
object ResetCleanup {

    fun downloadsDir(filesDir: File): File = File(filesDir, "downloads")

    /** True when nothing remains (already absent counts as success). */
    fun deleteDownloadedFiles(filesDir: File): Boolean {
        val dir = downloadsDir(filesDir)
        if (!dir.exists()) return true
        dir.deleteRecursively()
        return !dir.exists()
    }
}

/**
 * Why-this-plan sheet (audit §3: one note sentence → full transparency).
 * Shows the published prescription table, the user's own inputs, and the
 * adaptation/gate rules — real inputs only, no fabricated stats.
 * [todayNote] is DailyPlan.note when the caller has it (Today wiring);
 * Settings passes null and the sheet explains adaptation generically.
 */
@Composable
fun WhyThisPlanDialog(
    profile: Profile,
    todayNote: String? = null,
    onDismiss: () -> Unit,
) {
    val current = PlanEngine.prescriptions
        .getOrNull(profile.level.coerceIn(1, PlanEngine.prescriptions.size) - 1)
    val requirement = PlanEngine.levelUpRequirement(profile.level)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Why this plan?") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp),
            ) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        SystemMuted("Built on-device from your sessions.")
                    }
                    if (todayNote != null) {
                        item {
                            Text(
                                text = "Today",
                                style = MaterialTheme.typography.titleMedium,
                                color = Aurora.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            SystemMuted(todayNote)
                        }
                    }
                    item {
                        Text(
                            text = "Your inputs",
                            style = MaterialTheme.typography.titleMedium,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        SystemMuted(
                            "Goal: ${profile.goal.label} · " +
                                "${profile.sessionsPerDay} " +
                                (if (profile.sessionsPerDay == 1) "session" else "sessions") + " a day · " +
                                "anchor: ${profile.anchor.label.lowercase()} " +
                                "(${formatMinuteOfDay(profile.anchorMinuteOfDay)})",
                        )
                        SystemMuted(
                            "Self-rating ${profile.selfRating}/5 · ${profile.ageBand} · isolate: " +
                                when (profile.canIsolate) {
                                    true -> "yes"
                                    false -> "not yet"
                                    null -> "—"
                                },
                        )
                        if (current != null) {
                            SystemMuted(
                                "Level ${current.level} · ${current.name} — " +
                                    "${current.sets} × ${current.reps} reps, " +
                                    "${current.holdSec}s hold / ${current.relaxSec}s relax" +
                                    if (current.quickFlicks > 0) {
                                        ", ${current.quickFlicks} quick flicks"
                                    } else {
                                        ""
                                    } + ".",
                            )
                        }
                    }
                    item {
                        Text(
                            text = "Levels",
                            style = MaterialTheme.typography.titleMedium,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        PlanEngine.prescriptions.forEach { p ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "L${p.level} ${p.name}" +
                                        if (p.level == profile.level) " · you" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Aurora.TextPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                SystemMuted(
                                    "${p.sets}×${p.reps} · ${p.holdSec}/${p.relaxSec}s" +
                                        if (p.quickFlicks > 0) {
                                            " · ${p.quickFlicks} flicks"
                                        } else {
                                            ""
                                        },
                                )
                            }
                        }
                        SystemMuted("Flicks after rest, never tired.")
                    }
                    item {
                        Text(
                            text = "How it adapts",
                            style = MaterialTheme.typography.titleMedium,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        listOf(
                            "Hard/unfinished → holds −1s.",
                            "3 easy in a row → holds +1s.",
                            "3+ days away → gentler re-entry.",
                            "Pain? Stop. See a clinician.",
                        ).forEach { rule ->
                            Row(modifier = Modifier.padding(vertical = 4.dp)) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 8.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Aurora.Crimson),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = rule,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Aurora.TextMuted,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    item {
                        Text(
                            text = "Levelling up",
                            style = MaterialTheme.typography.titleMedium,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        SystemMuted(
                            if (requirement.toLevel == null) {
                                "Top level. Holds still adapt."
                            } else {
                                "Level ${requirement.toLevel}: " +
                                    "${requirement.sessionsRequired} sessions · " +
                                    "${requirement.distinctDaysRequired} days · " +
                                    "test ${requirement.testHoldThresholdSec}s. " +
                                    "Preview never sets it. Step down anytime."
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Got it", color = Aurora.TextPrimary) }
        },
        containerColor = Aurora.EmberDeep,
        titleContentColor = Aurora.TextPrimary,
        textContentColor = Aurora.TextMuted,
    )
}

// -- Settings home -----------------------------------------------------------

@Composable
fun SettingsHomeScreen(
    profile: Profile,
    onProfileChange: (Profile) -> Unit,
    onOpenReminders: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenBackup: () -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
    /**
     * Restart-plan (keep history). Null (default) restarts through the
     * existing profile callback: level back to 1, everything else kept.
     * Coordinator/repository wiring for a fuller restart: persist a
     * plan-start epoch day so the level gate and adaptation count from
     * the restart (today the gate counts level-1 sessions all-time, so
     * a restarted user can re-level on proven work), then pass it here.
     */
    onRestartPlan: (() -> Unit)? = null,
    /** DailyPlan.note for the why-this-plan sheet, when available. */
    todayPlanNote: String? = null,
    /** Runs before any reset cleanup (cancel in-flight downloads). */
    onBeforeReset: () -> Unit = {},
) {
    var confirmReset by remember { mutableStateOf(false) }
    var confirmRestart by remember { mutableStateOf(false) }
    var showWhyPlan by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val levelName = PlanEngine.prescriptions
        .getOrNull(profile.level.coerceIn(1, PlanEngine.prescriptions.size) - 1)?.name ?: ""

    SystemScaffold {
        ScreenHeader(title = "Settings", onBack = onBack)

        Entrance(index = 0) {
        GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LevelRing(
                    level = profile.level,
                    totalLevels = PlanEngine.prescriptions.size,
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.goal.label,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Aurora.TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    SystemMuted(
                        "Anchor: ${profile.anchor.label} · " +
                            formatMinuteOfDay(profile.anchorMinuteOfDay),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SystemMuted(
                        "${profile.sessionsPerDay} " +
                            "${if (profile.sessionsPerDay == 1) "session" else "sessions"} " +
                            "a day · Level ${profile.level} of " +
                            "${PlanEngine.prescriptions.size} · $levelName",
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            SectionTitle("Your goal")
            Spacer(modifier = Modifier.height(8.dp))
            ChipRows(
                labels = Goal.entries.map { it.label },
                selectedIndex = Goal.entries.indexOf(profile.goal),
                onSelect = { onProfileChange(profile.copy(goal = Goal.entries[it])) },
            )
            Spacer(modifier = Modifier.height(12.dp))
            SystemNavRow(
                title = "Why this plan?",
                subtitle = "Table, inputs, rules",
                onClick = { showWhyPlan = true },
            )
        }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            SectionTitle("Player & reminders")
            Spacer(modifier = Modifier.height(8.dp))
            SystemNavRow(
                title = "Reminders",
                subtitle = "${profile.anchor.label} · " +
                    formatMinuteOfDay(profile.anchorMinuteOfDay) +
                    if (profile.remindersEnabled) "" else " · off",
                onClick = onOpenReminders,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Player cues",
                style = MaterialTheme.typography.titleMedium,
                color = Aurora.TextPrimary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            SystemMuted("Squeeze / relax signals")
            Spacer(modifier = Modifier.height(8.dp))
            ChipRows(
                labels = listOf("Tones", "Vibration", "Silent"),
                selectedIndex = CueMode.entries.indexOf(profile.cueMode),
                onSelect = { onProfileChange(profile.copy(cueMode = CueMode.entries[it])) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            SystemSwitchRow(
                title = "Discreet notifications",
                subtitle = "No health words on the lock screen",
                checked = profile.discreetNotifications,
                onCheckedChange = {
                    onProfileChange(profile.copy(discreetNotifications = it))
                },
            )
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            SectionTitle("Data")
            Spacer(modifier = Modifier.height(8.dp))
            SystemSwitchRow(
                title = "Wi-Fi only downloads",
                subtitle = "No mobile data for media",
                checked = profile.wifiOnlyDownloads,
                onCheckedChange = {
                    onProfileChange(profile.copy(wifiOnlyDownloads = it))
                },
            )
            Spacer(modifier = Modifier.height(8.dp))
            SystemDivider()
            SystemNavRow(
                title = "Downloads & storage",
                subtitle = "On this phone",
                onClick = onOpenDownloads,
            )
            SystemDivider()
            SystemNavRow(
                title = "Backup & export",
                subtitle = "A file you keep",
                onClick = onOpenBackup,
            )
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            SystemNavRow(
                title = "Restart plan",
                subtitle = "Back to Level 1. History kept.",
                onClick = { confirmRestart = true },
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, Aurora.GlassBorder, RoundedCornerShape(16.dp))
                .clickable(role = Role.Button) { confirmReset = true }
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Reset progress",
                style = MaterialTheme.typography.titleMedium,
                color = Aurora.Error,
            )
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            // TODO(hosting): placeholder URL — host docs/privacy.html here
            // before release and confirm the final address.
            SystemNavRow(
                title = "Privacy & health note",
                subtitle = "On-device. No account.",
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://evertraillabs.in/paurush/privacy.html"),
                            ),
                        )
                    }
                },
            )
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset everything?") },
            text = {
                Text(
                    "Deletes sessions, streaks, tests, settings, downloads. " +
                        "No cloud copy — cannot be undone. Export a backup first?",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmReset = false
                        // Cancel in-flight downloads first so a running
                        // writer cannot recreate files after deletion.
                        onBeforeReset()
                        // Delete downloaded files + reminder mirror here,
                        // where file access exists; repository reset then
                        // wipes tables/profile via onReset. Files first
                        // (IO), navigation after, so nothing is orphaned.
                        ReminderScheduler.clearAll(context)
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                ResetCleanup.deleteDownloadedFiles(context.filesDir)
                            }
                            onReset()
                        }
                    },
                ) { Text("Reset", color = Aurora.Error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text("Keep", color = Aurora.TextMuted)
                }
            },
            containerColor = Aurora.EmberDeep,
            titleContentColor = Aurora.TextPrimary,
            textContentColor = Aurora.TextMuted,
        )
    }

    if (confirmRestart) {
        AlertDialog(
            onDismissRequest = { confirmRestart = false },
            title = { Text("Restart your plan?") },
            text = {
                Text(
                    "Back to Level 1. History kept.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRestart = false
                        if (onRestartPlan != null) {
                            onRestartPlan()
                        } else {
                            onProfileChange(profile.copy(level = 1))
                        }
                    },
                ) { Text("Restart plan", color = Aurora.TextPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestart = false }) {
                    Text("Keep", color = Aurora.TextMuted)
                }
            },
            containerColor = Aurora.EmberDeep,
            titleContentColor = Aurora.TextPrimary,
            textContentColor = Aurora.TextMuted,
        )
    }

    if (showWhyPlan) {
        WhyThisPlanDialog(
            profile = profile,
            todayNote = todayPlanNote,
            onDismiss = { showWhyPlan = false },
        )
    }
}

// -- Reminder setup ----------------------------------------------------------

@Composable
fun ReminderSetupScreen(
    profile: Profile,
    onProfileChange: (Profile) -> Unit,
    onBack: () -> Unit,
) {
    // Settings re-enable hint (must-have #3): if notifications were declined
    // in onboarding (or revoked since), reminders can be on here yet never
    // arrive — say so plainly and link straight to the system setting.
    // Re-checked on resume so returning from Settings updates the hint.
    val context = LocalContext.current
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
    val exactAlarmsOk = remember(resumeTick) {
        ReminderPermissions.canScheduleExactAlarms(context)
    }

    // Optional extras (tip/retest) live in the scheduler's prefs mirror
    // until Profile gains fields; see ReminderScheduler.setExtraReminders.
    var extraTip by remember {
        mutableStateOf(ReminderScheduler.extraReminders(context).first)
    }
    var extraRetest by remember {
        mutableStateOf(ReminderScheduler.extraReminders(context).second)
    }

    SystemScaffold {
        ScreenHeader(
            title = "Reminders",
            subtitle = "Anchor + chosen extras",
            onBack = onBack,
        )

        if (!notificationsGranted) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Notifications blocked",
                    style = MaterialTheme.typography.titleMedium,
                    color = Aurora.TextPrimary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                SystemMuted("Allow in system Settings.")
                Spacer(modifier = Modifier.height(12.dp))
                GlassChip(text = "Notification settings") {
                    runCatching {
                        context.startActivity(
                            ReminderPermissions
                                .appNotificationSettingsIntent(context),
                        )
                    }
                }
            }
        } else if (profile.remindersEnabled && !exactAlarmsOk) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Reminders may run late",
                    style = MaterialTheme.typography.titleMedium,
                    color = Aurora.TextPrimary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                SystemMuted("Allow exact alarms?")
                Spacer(modifier = Modifier.height(12.dp))
                GlassChip(text = "Exact-alarm settings") {
                    runCatching {
                        context.startActivity(
                            ReminderPermissions.exactAlarmSettingsIntent(context),
                        )
                    }
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            SystemSwitchRow(
                title = "Reminders on",
                subtitle = "At your anchor",
                checked = profile.remindersEnabled,
                onCheckedChange = { onProfileChange(profile.copy(remindersEnabled = it)) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            SectionTitle("After what?")
            Spacer(modifier = Modifier.height(12.dp))
            ChipRows(
                labels = Anchor.entries.map { it.label },
                selectedIndex = Anchor.entries.indexOf(profile.anchor),
                perRow = 2,
                onSelect = { index ->
                    val anchor = Anchor.entries[index]
                    onProfileChange(
                        profile.copy(
                            anchor = anchor,
                            anchorMinuteOfDay = anchor.defaultMinuteOfDay,
                        ),
                    )
                },
            )
            Spacer(modifier = Modifier.height(16.dp))
            MinuteStepper(
                label = "Reminder time",
                minuteOfDay = profile.anchorMinuteOfDay,
                onChange = { onProfileChange(profile.copy(anchorMinuteOfDay = it)) },
            )
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            SectionTitle("Days")
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEachIndexed { bit, label ->
                    val selected = profile.reminderDaysMask and (1 shl bit) != 0
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(if (selected) Aurora.Crimson else Aurora.GlassFill)
                            .border(
                                1.dp,
                                if (selected) Aurora.Signal else Aurora.GlassBorder,
                                CircleShape,
                            )
                            .semantics {
                                role = Role.Checkbox
                                this.selected = selected
                                contentDescription = listOf(
                                    "Monday", "Tuesday", "Wednesday",
                                    "Thursday", "Friday", "Saturday", "Sunday",
                                )[bit]
                            }
                            .clickable {
                                onProfileChange(
                                    profile.copy(
                                        reminderDaysMask =
                                            profile.reminderDaysMask xor (1 shl bit),
                                    ),
                                )
                            }
                            .semantics {
                                contentDescription =
                                    "$label reminder ${if (selected) "on" else "off"}"
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) Aurora.OnAccent else Aurora.TextPrimary,
                        )
                    }
                }
            }
            if (profile.reminderDaysMask == 0) {
                Spacer(modifier = Modifier.height(8.dp))
                SystemMuted("No days — no reminders.")
            }
            Spacer(modifier = Modifier.height(16.dp))
            SystemSwitchRow(
                title = "Second nudge",
                subtitle = "+2h if not trained. Max 1.",
                checked = profile.secondNudgeEnabled,
                onCheckedChange = {
                    onProfileChange(profile.copy(secondNudgeEnabled = it))
                },
            )
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            SectionTitle("Extras")
            Spacer(modifier = Modifier.height(4.dp))
            SystemMuted("Max 1 extra/day. Never in quiet hours. Cap: 3/day.")
            Spacer(modifier = Modifier.height(16.dp))
            SystemSwitchRow(
                title = "Daily tip",
                subtitle = "~3h after anchor",
                checked = extraTip,
                onCheckedChange = {
                    extraTip = it
                    ReminderScheduler.setExtraReminders(context, it, extraRetest)
                },
            )
            Spacer(modifier = Modifier.height(16.dp))
            SystemSwitchRow(
                title = "Weekly retest",
                subtitle = "Sunday, at your anchor, when due",
                checked = extraRetest,
                onCheckedChange = {
                    extraRetest = it
                    ReminderScheduler.setExtraReminders(context, extraTip, it)
                },
            )
            if (!profile.remindersEnabled && (extraTip || extraRetest)) {
                Spacer(modifier = Modifier.height(12.dp))
                SystemMuted("Reminders off — extras won't arrive.")
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            SectionTitle("Quiet hours")
            Spacer(modifier = Modifier.height(4.dp))
            SystemMuted("No nudges here.")
            Spacer(modifier = Modifier.height(12.dp))
            MinuteStepper(
                label = "Quiet from",
                minuteOfDay = profile.quietStartMinute,
                onChange = { onProfileChange(profile.copy(quietStartMinute = it)) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            MinuteStepper(
                label = "Quiet until",
                minuteOfDay = profile.quietEndMinute,
                onChange = { onProfileChange(profile.copy(quietEndMinute = it)) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            SystemSwitchRow(
                title = "Discreet notifications",
                subtitle = "Neutral lock-screen text",
                checked = profile.discreetNotifications,
                onCheckedChange = {
                    onProfileChange(profile.copy(discreetNotifications = it))
                },
            )
        }

        // Notification preview mock — reflects the discreet toggle exactly,
        // title included (batch-4 correction).
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            SectionTitle("Preview")
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Aurora.EmberDeep)
                    .border(1.dp, Aurora.GlassBorder, RoundedCornerShape(12.dp))
                    .padding(16.dp),
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // App mark in the preview: the ring, not a
                        // letter avatar.
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .border(3.dp, Aurora.Crimson, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Aurora.Signal),
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (profile.discreetNotifications) {
                                    "Time for your routine"
                                } else {
                                    profile.anchor.label
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = Aurora.TextPrimary,
                            )
                            Text(
                                text = if (profile.discreetNotifications) {
                                    PlanEngine.sessionDurationLabel(profile.level)
                                        .replaceFirstChar { it.uppercase() } +
                                        ", when you're ready."
                                } else {
                                    "Your pelvic floor session is ready — " +
                                        PlanEngine.sessionDurationLabel(profile.level) +
                                        "."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Aurora.TextMuted,
                            )
                        }
                        Text(
                            text = formatMinuteOfDay(profile.anchorMinuteOfDay),
                            style = MaterialTheme.typography.labelMedium,
                            color = Aurora.TextMuted,
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    // Preview actions are a picture of buttons, not
                    // buttons: quiet outlined labels, nothing tappable.
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Start", "60s", "Rest").forEach { label ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        1.dp,
                                        Aurora.GlassBorder,
                                        RoundedCornerShape(12.dp),
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Aurora.TextMuted,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            SystemMuted(
                if (profile.discreetNotifications) {
                    "Discreet on: lock screen says nothing."
                } else {
                    "Discreet off: session named."
                },
            )
        }
    }
}

/** Time editor without TimePicker: ±15 min and ±1 h steppers, wraps at midnight. */
@Composable
private fun MinuteStepper(
    label: String,
    minuteOfDay: Int,
    onChange: (Int) -> Unit,
) {
    fun shifted(delta: Int): Int = ((minuteOfDay + delta) % 1440 + 1440) % 1440
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = Aurora.TextPrimary,
            )
            Text(
                text = formatMinuteOfDay(minuteOfDay),
                style = MaterialTheme.typography.headlineSmall,
                color = Aurora.TextPrimary,
            )
        }
        GlassChip(text = "−1h", onClick = { onChange(shifted(-60)) })
        Spacer(modifier = Modifier.width(8.dp))
        GlassChip(text = "−15m", onClick = { onChange(shifted(-15)) })
        Spacer(modifier = Modifier.width(8.dp))
        GlassChip(text = "+15m", onClick = { onChange(shifted(15)) })
        Spacer(modifier = Modifier.width(8.dp))
        GlassChip(text = "+1h", onClick = { onChange(shifted(60)) })
    }
}

// -- Backup ------------------------------------------------------------------

@Composable
fun BackupScreen(
    onExport: suspend () -> String,
    onImport: (String) -> Result<Unit>,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<String?>(null) }

    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val json = pendingExport
        pendingExport = null
        if (uri == null || json == null) {
            if (uri == null) status = "Export cancelled."
            busy = false
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open the chosen file")
                }
            }
            busy = false
            status = written.fold(
                onSuccess = {
                    "Saved (${json.toByteArray(Charsets.UTF_8).size / 1024} KB). " +
                        "Only copy — keep safe."
                },
                onFailure = { "Export failed: ${it.message ?: "could not write the file"}" },
            )
        }
    }

    val openDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) {
            status = "Import cancelled."
            return@rememberLauncherForActivityResult
        }
        busy = true
        scope.launch {
            val read = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.readBytes().toString(Charsets.UTF_8)
                    } ?: error("Could not open the chosen file")
                }
            }
            busy = false
            status = read.fold(
                onSuccess = { text ->
                    onImport(text).fold(
                        onSuccess = { "Backup restored." },
                        onFailure = {
                            "Not restored: " +
                                (it.message ?: "invalid backup") +
                                ". Data untouched."
                        },
                    )
                },
                onFailure = { "Import failed: ${it.message ?: "could not read the file"}" },
            )
        }
    }

    SystemScaffold {
        ScreenHeader(
            title = "Backup & export",
            subtitle = "A file you keep",
            onBack = onBack,
        )
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            SectionTitle("What's included")
            Spacer(modifier = Modifier.height(12.dp))
            listOf(
                "Profile & settings",
                "Sessions & streaks",
                "Tests, badges, challenges",
                "Checks & check-ins",
                "Library saves & progress",
            ).forEach { line ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = Aurora.Signal,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Aurora.TextPrimary,
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            SystemMuted("Media re-downloads. Bad file changes nothing.")
        }
        PrimaryCta(
            text = if (busy) "Working…" else "Export backup",
            onClick = {
                if (!busy) {
                    busy = true
                    status = null
                    scope.launch {
                        val exported = runCatching { onExport() }
                        exported.fold(
                            onSuccess = { json ->
                                pendingExport = json
                                createDocument.launch("menshealth-backup.json")
                            },
                            onFailure = {
                                busy = false
                                status = "Export failed: " +
                                    (it.message ?: "could not prepare the backup")
                            },
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (!busy) {
                    status = null
                    openDocument.launch(
                        arrayOf("application/json", "text/plain", "*/*"),
                    )
                }
            },
        ) {
            Text(
                text = "Import backup",
                style = MaterialTheme.typography.titleMedium,
                color = Aurora.TextPrimary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            SystemMuted("From your exported file")
        }
        if (status != null) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = status!!,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Aurora.TextPrimary,
                )
            }
        }
    }
}
