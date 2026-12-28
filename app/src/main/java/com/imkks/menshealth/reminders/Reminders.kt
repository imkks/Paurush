package com.imkks.menshealth.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.imkks.menshealth.MainActivity
import com.imkks.menshealth.R
import com.imkks.menshealth.domain.PlanEngine
import com.imkks.menshealth.domain.Profile
import java.time.LocalDate
import java.util.Calendar

/**
 * Local reminders only — no push server. At most two session nudges per
 * day: the anchor reminder ("After coffee: your session, about X min") and
 * one gentle follow-up two hours later, then silence (habit doc §7).
 * Two optional extras (daily tip, weekly retest — audit §9/§10, both
 * off by default) share a single extra slot: at most one extra per day,
 * so the hard cap is three notifications a day, and on retest day the
 * retest replaces the tip instead of stacking.
 *
 * The schedule is mirrored into SharedPreferences ("reminders") so
 * [BootReceiver] and [ReminderReceiver] can reschedule without touching
 * DataStore from a broadcast context.
 *
 * Discretion: in discreet mode the title, body and action labels are all
 * neutral, and the notification channel name/description are neutral in
 * every mode (they are visible in system Settings regardless). The channel
 * id is internal-only and kept stable so users' channel settings survive.
 */
object ReminderScheduler {
    private const val PREFS = "reminders"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_ANCHOR_MINUTE = "anchorMinuteOfDay"
    private const val KEY_ANCHOR_LABEL = "anchorLabel"
    private const val KEY_DISCREET = "discreet"
    private const val KEY_QUIET_START = "quietStartMinute"
    private const val KEY_QUIET_END = "quietEndMinute"
    private const val KEY_DAYS_MASK = "reminderDaysMask"
    private const val KEY_SECOND_NUDGE = "secondNudgeEnabled"
    private const val KEY_LEVEL = "level"
    private const val KEY_TIP_ENABLED = "tipReminderEnabled"
    private const val KEY_RETEST_ENABLED = "retestReminderEnabled"
    private const val KEY_LAST_RETEST_DAY = "lastRetestEpochDay"
    private const val REQUEST_ANCHOR = 1001
    private const val REQUEST_FOLLOW_UP = 1002
    private const val REQUEST_EXTRA = 1003
    private const val FOLLOW_UP_DELAY_MINUTES = 120

    fun schedule(context: Context, profile: Profile) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_ENABLED, profile.remindersEnabled)
            .putInt(KEY_ANCHOR_MINUTE, profile.anchorMinuteOfDay)
            .putString(KEY_ANCHOR_LABEL, profile.anchor.label)
            .putBoolean(KEY_DISCREET, profile.discreetNotifications)
            .putInt(KEY_QUIET_START, profile.quietStartMinute)
            .putInt(KEY_QUIET_END, profile.quietEndMinute)
            .putInt(KEY_DAYS_MASK, profile.reminderDaysMask)
            .putBoolean(KEY_SECOND_NUDGE, profile.secondNudgeEnabled)
            .putInt(KEY_LEVEL, profile.level)
            .apply()
        if (!profile.remindersEnabled) {
            cancelAlarms(context)
            cancelExtra(context)
            return
        }
        scheduleKind(context, followUp = false)
        if (profile.secondNudgeEnabled) {
            scheduleKind(context, followUp = true)
        } else {
            cancelKind(context, followUp = true)
        }
        // Extra slot (tip/retest) follows the same anchor/quiet/days.
        scheduleExtra(context)
    }

    fun cancel(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, false).apply()
        cancelAlarms(context)
        cancelExtra(context)
    }

    /**
     * Reset-all cleanup: cancel every alarm and wipe the schedule mirror
     * (and tip read state), so a reset leaves no reminder pointing at a
     * profile that no longer exists (audit §12).
     */
    fun clearAll(context: Context) {
        cancelAlarms(context)
        cancelExtra(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().clear().apply()
        TipReadStore.clear(context)
    }

    // -- Optional extras: daily tip / weekly retest ------------------------
    //
    // Profile has no fields for these yet (repository-owned), so the
    // toggles live in the same SharedPreferences mirror the scheduler
    // already owns; ReminderSetupScreen reads/writes them through here.
    // Coordinator wiring: add tipReminderEnabled / retestReminderEnabled
    // to Profile + DataStore and pass them through schedule() when
    // convenient — behaviour here does not depend on it.

    /** Current extra toggles: (daily tip, weekly retest). Default off. */
    fun extraReminders(context: Context): Pair<Boolean, Boolean> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_TIP_ENABLED, false) to
            prefs.getBoolean(KEY_RETEST_ENABLED, false)
    }

    fun setExtraReminders(context: Context, tipEnabled: Boolean, retestEnabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_TIP_ENABLED, tipEnabled)
            .putBoolean(KEY_RETEST_ENABLED, retestEnabled)
            .apply()
        scheduleExtra(context)
    }

    /**
     * Record that a pelvic test happened, so the weekly retest reminder
     * only fires when a retest is actually due (>= 7 days). Called from
     * AppNav's test onRecord alongside addTest.
     */
    fun setLastRetestEpochDay(context: Context, epochDay: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_RETEST_DAY, epochDay)
            .apply()
        scheduleExtra(context)
    }

    /** (Re)arm the single extra slot from the prefs mirror. */
    internal fun scheduleExtra(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val tipEnabled = prefs.getBoolean(KEY_TIP_ENABLED, false)
        val retestEnabled = prefs.getBoolean(KEY_RETEST_ENABLED, false)
        if (!prefs.getBoolean(KEY_ENABLED, false) || (!tipEnabled && !retestEnabled)) {
            cancelExtra(context)
            return
        }
        val plan = ExtraReminderTiming.nextExtraPlan(
            nowMillis = System.currentTimeMillis(),
            anchorMinuteOfDay = prefs.getInt(KEY_ANCHOR_MINUTE, 8 * 60 + 30),
            daysMask = prefs.getInt(KEY_DAYS_MASK, 0b1111111),
            quietStartMinute = prefs.getInt(KEY_QUIET_START, 22 * 60),
            quietEndMinute = prefs.getInt(KEY_QUIET_END, 7 * 60),
            tipEnabled = tipEnabled,
            retestEnabled = retestEnabled,
            lastRetestEpochDay = prefs.getLong(KEY_LAST_RETEST_DAY, -1L)
                .takeIf { it >= 0L },
        )
        if (plan == null) {
            cancelExtra(context)
            return
        }
        val pendingIntent = extraPendingIntent(
            context = context,
            kind = plan.kind,
            discreet = prefs.getBoolean(KEY_DISCREET, true),
        )
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager.canScheduleExactAlarms()
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, plan.triggerMillis, pendingIntent,
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, plan.triggerMillis, pendingIntent,
            )
        }
    }

    private fun cancelExtra(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(
            extraPendingIntent(context, ExtraReminderKind.TIP, discreet = true),
        )
    }

    /** Fire-time guard for a possibly stale extra alarm. */
    internal fun shouldFireExtraNow(context: Context, kind: ExtraReminderKind): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ENABLED, false)) return false
        val tipEnabled = prefs.getBoolean(KEY_TIP_ENABLED, false)
        val retestEnabled = prefs.getBoolean(KEY_RETEST_ENABLED, false)
        val now = Calendar.getInstance()
        val dayMon1 = ((now.get(Calendar.DAY_OF_WEEK) + 5) % 7) + 1
        // The slot holds one extra a day: if today's slot belongs to the
        // other kind (e.g. retest Sunday), this alarm must not also fire.
        val todaysKind = ExtraReminderTiming.kindForDay(
            dayOfWeekMon1 = dayMon1,
            tipEnabled = tipEnabled,
            retestEnabled = retestEnabled,
            retestDue = ExtraReminderTiming.retestDue(
                todayEpochDay = LocalDate.now().toEpochDay(),
                lastRetestEpochDay = prefs.getLong(KEY_LAST_RETEST_DAY, -1L)
                    .takeIf { it >= 0L },
            ),
        )
        if (todaysKind != kind) return false
        if (!ReminderTiming.isDaySelected(prefs.getInt(KEY_DAYS_MASK, 0b1111111), dayMon1)) {
            return false
        }
        val minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        return !ReminderTiming.isInQuiet(
            minute,
            prefs.getInt(KEY_QUIET_START, 22 * 60),
            prefs.getInt(KEY_QUIET_END, 7 * 60),
        )
    }

    private fun extraPendingIntent(
        context: Context,
        kind: ExtraReminderKind,
        discreet: Boolean,
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_KIND, kind.name)
            putExtra(EXTRA_DISCREET, discreet)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_EXTRA,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Re-arm from the SharedPreferences mirror (boot / after a firing). */
    internal fun rescheduleFromPrefs(context: Context, followUp: Boolean? = null) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ENABLED, false)) return
        if (followUp == null) scheduleExtra(context)
        if (followUp == null || !followUp) scheduleKind(context, followUp = false)
        if (followUp == null || followUp) {
            if (prefs.getBoolean(KEY_SECOND_NUDGE, true)) {
                scheduleKind(context, followUp = true)
            } else {
                cancelKind(context, followUp = true)
            }
        }
    }

    private fun scheduleKind(context: Context, followUp: Boolean) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val anchorMinute = prefs.getInt(KEY_ANCHOR_MINUTE, 8 * 60 + 30)
        val minuteOfDay = anchorMinute + if (followUp) FOLLOW_UP_DELAY_MINUTES else 0
        val triggerAt = ReminderTiming.nextTriggerMillis(
            nowMillis = System.currentTimeMillis(),
            minuteOfDay = minuteOfDay,
            daysMask = prefs.getInt(KEY_DAYS_MASK, 0b1111111),
            quietStartMinute = prefs.getInt(KEY_QUIET_START, 22 * 60),
            quietEndMinute = prefs.getInt(KEY_QUIET_END, 7 * 60),
        )
        if (triggerAt == null) {
            // No selected day in the look-ahead window (e.g. mask = 0).
            cancelKind(context, followUp)
            return
        }
        val pendingIntent = reminderPendingIntent(
            context = context,
            followUp = followUp,
            anchorLabel = prefs.getString(KEY_ANCHOR_LABEL, "After coffee") ?: "After coffee",
            discreet = prefs.getBoolean(KEY_DISCREET, true),
        )
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager.canScheduleExactAlarms()
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent,
            )
        } else {
            // Exact-alarm permission not granted: inexact is fine for a
            // habit cue — it still lands near the anchor, never nags.
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent,
            )
        }
    }

    private fun cancelAlarms(context: Context) {
        cancelKind(context, followUp = false)
        cancelKind(context, followUp = true)
    }

    private fun cancelKind(context: Context, followUp: Boolean) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(
            reminderPendingIntent(context, followUp, anchorLabel = "", discreet = true),
        )
    }

    /** Fire-time guards for a possibly stale alarm (settings changed since). */
    internal fun shouldFireNow(context: Context, followUp: Boolean): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ENABLED, false)) return false
        if (followUp && !prefs.getBoolean(KEY_SECOND_NUDGE, true)) return false
        val now = Calendar.getInstance()
        // Calendar DAY_OF_WEEK: Sun=1..Sat=7 -> Mon=1..Sun=7.
        val dayMon1 = ((now.get(Calendar.DAY_OF_WEEK) + 5) % 7) + 1
        if (!ReminderTiming.isDaySelected(prefs.getInt(KEY_DAYS_MASK, 0b1111111), dayMon1)) {
            return false
        }
        val minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        return !ReminderTiming.isInQuiet(
            minute,
            prefs.getInt(KEY_QUIET_START, 22 * 60),
            prefs.getInt(KEY_QUIET_END, 7 * 60),
        )
    }

    private fun reminderPendingIntent(
        context: Context,
        followUp: Boolean,
        anchorLabel: String,
        discreet: Boolean,
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_FOLLOW_UP, followUp)
            putExtra(EXTRA_ANCHOR_LABEL, anchorLabel)
            putExtra(EXTRA_DISCREET, discreet)
        }
        return PendingIntent.getBroadcast(
            context,
            if (followUp) REQUEST_FOLLOW_UP else REQUEST_ANCHOR,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    internal const val PREFS_NAME = PREFS
    internal const val KEY_LEVEL_NAME = KEY_LEVEL
    internal const val EXTRA_FOLLOW_UP = "followUp"
    internal const val EXTRA_ANCHOR_LABEL = "anchorLabel"
    internal const val EXTRA_DISCREET = "discreet"
    internal const val EXTRA_KIND = "extraKind"
}

/**
 * Pure reminder timing (unit-testable, no Android dependencies).
 *
 * Days mask: bit 0 = Monday .. bit 6 = Sunday (matches Profile).
 * Quiet window: [quietStartMinute, quietEndMinute), may wrap midnight;
 * start == end disables quiet hours. A reminder that would land inside the
 * quiet window is pushed to the quiet end (next morning when wrapping),
 * and the pushed-to day must also be a selected day.
 */
object ReminderTiming {

    fun isDaySelected(daysMask: Int, dayOfWeekMon1: Int): Boolean {
        if (dayOfWeekMon1 !in 1..7) return false
        return daysMask and (1 shl (dayOfWeekMon1 - 1)) != 0
    }

    fun isInQuiet(minuteOfDay: Int, quietStartMinute: Int, quietEndMinute: Int): Boolean {
        val minute = ((minuteOfDay % 1440) + 1440) % 1440
        val start = ((quietStartMinute % 1440) + 1440) % 1440
        val end = ((quietEndMinute % 1440) + 1440) % 1440
        if (start == end) return false
        return if (start < end) minute in start until end
        else minute >= start || minute < end
    }

    /**
     * Next trigger for [minuteOfDay] (may exceed 1440 for the follow-up,
     * rolling into the next day), strictly more than a minute after
     * [nowMillis], on a selected day, outside quiet hours. Null when no
     * selected day exists in the next 10 days (e.g. mask = 0).
     */
    fun nextTriggerMillis(
        nowMillis: Long,
        minuteOfDay: Int,
        daysMask: Int,
        quietStartMinute: Int,
        quietEndMinute: Int,
    ): Long? {
        if (daysMask and 0b1111111 == 0) return null
        val dayStart = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        for (offset in 0..10) {
            val candidate = (dayStart.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
                add(Calendar.MINUTE, minuteOfDay)
            }
            // The session day itself must be selected, and so must the day
            // a quiet-hours push lands on (no Sunday session surfacing as a
            // Monday-morning reminder when Sunday is not a reminder day).
            val rawDayMon1 = ((candidate.get(Calendar.DAY_OF_WEEK) + 5) % 7) + 1
            if (!isDaySelected(daysMask, rawDayMon1)) continue
            val pushed = pushOutOfQuiet(candidate, quietStartMinute, quietEndMinute)
            if (pushed.timeInMillis <= nowMillis + 60_000) continue
            val dayMon1 = ((pushed.get(Calendar.DAY_OF_WEEK) + 5) % 7) + 1
            if (!isDaySelected(daysMask, dayMon1)) continue
            return pushed.timeInMillis
        }
        return null
    }

    internal fun pushOutOfQuiet(
        candidate: Calendar,
        quietStartMinute: Int,
        quietEndMinute: Int,
    ): Calendar {
        val minute = candidate.get(Calendar.HOUR_OF_DAY) * 60 +
            candidate.get(Calendar.MINUTE)
        if (!isInQuiet(minute, quietStartMinute, quietEndMinute)) return candidate
        val end = ((quietEndMinute % 1440) + 1440) % 1440
        val start = ((quietStartMinute % 1440) + 1440) % 1440
        return (candidate.clone() as Calendar).apply {
            // Evening side of a wrapping window -> quiet ends next morning.
            if (start > end && minute >= start) add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, end / 60)
            set(Calendar.MINUTE, end % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
}

/** The two optional extra reminders sharing one daily slot. */
enum class ExtraReminderKind { TIP, RETEST }

data class ExtraReminderPlan(val kind: ExtraReminderKind, val triggerMillis: Long)

/**
 * Pure scheduling for the optional extras (audit §9 tip reminder, §7/§9
 * weekly retest reminder). Rules, all published in the settings UI:
 *  - Both off by default; the master reminders toggle governs them.
 *  - One extra per day maximum ([MAX_EXTRA_PER_DAY]); with the anchor +
 *    follow-up session nudges the hard cap is [MAX_NOTIFICATIONS_PER_DAY].
 *  - Retest is weekly on Sunday (the app's existing test framing) at the
 *    anchor time, and only when due: no test on record, or the last one
 *    was at least [RETEST_INTERVAL_DAYS] days ago. On a due Sunday the
 *    retest takes the slot and the tip is skipped that day.
 *  - Tip is daily at anchor + [TIP_DELAY_MINUTES] (never stacked on the
 *    session nudge), respecting the same days mask and quiet hours.
 *  - Discreet text names neither tips nor tests on the lock screen.
 */
object ExtraReminderTiming {

    const val RETEST_DAY_MON1 = 7 // Sunday
    const val RETEST_INTERVAL_DAYS = 7L
    const val TIP_DELAY_MINUTES = 180
    const val MAX_EXTRA_PER_DAY = 1
    const val MAX_NOTIFICATIONS_PER_DAY = 3 // anchor + follow-up + 1 extra

    fun retestDue(todayEpochDay: Long, lastRetestEpochDay: Long?): Boolean =
        lastRetestEpochDay == null ||
            todayEpochDay - lastRetestEpochDay >= RETEST_INTERVAL_DAYS

    /** Which extra owns [dayOfWeekMon1]'s slot, or null for none. */
    fun kindForDay(
        dayOfWeekMon1: Int,
        tipEnabled: Boolean,
        retestEnabled: Boolean,
        retestDue: Boolean,
    ): ExtraReminderKind? = when {
        retestEnabled && retestDue && dayOfWeekMon1 == RETEST_DAY_MON1 ->
            ExtraReminderKind.RETEST
        tipEnabled -> ExtraReminderKind.TIP
        else -> null
    }

    fun minuteOfDayFor(kind: ExtraReminderKind, anchorMinuteOfDay: Int): Int =
        when (kind) {
            ExtraReminderKind.RETEST -> anchorMinuteOfDay
            ExtraReminderKind.TIP -> anchorMinuteOfDay + TIP_DELAY_MINUTES
        }

    /** (title, body); discreet wording is fully neutral. */
    fun textFor(kind: ExtraReminderKind, discreet: Boolean): Pair<String, String> =
        when {
            discreet && kind == ExtraReminderKind.TIP ->
                "A short read for today" to "One small idea, when you have a minute."
            discreet ->
                "Your weekly check-in" to "One honest minute, when you're ready."
            kind == ExtraReminderKind.TIP ->
                "Today's tip" to "One small idea for your training, in under a minute."
            else ->
                "Weekly pelvic test" to
                    "One honest max hold sets this week's baseline."
        }

    /**
     * Next extra-slot trigger strictly more than a minute after
     * [nowMillis], on a selected day, outside quiet hours (pushed to
     * quiet end like session reminders). Null when both extras are off
     * or no selected day exists in the next two weeks.
     */
    fun nextExtraPlan(
        nowMillis: Long,
        anchorMinuteOfDay: Int,
        daysMask: Int,
        quietStartMinute: Int,
        quietEndMinute: Int,
        tipEnabled: Boolean,
        retestEnabled: Boolean,
        lastRetestEpochDay: Long?,
    ): ExtraReminderPlan? {
        if (!tipEnabled && !retestEnabled) return null
        if (daysMask and 0b1111111 == 0) return null
        val dayStart = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        for (offset in 0..14) {
            val day = (dayStart.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val dayMon1 = ((day.get(Calendar.DAY_OF_WEEK) + 5) % 7) + 1
            if (!ReminderTiming.isDaySelected(daysMask, dayMon1)) continue
            val epochDay = LocalDate.of(
                day.get(Calendar.YEAR),
                day.get(Calendar.MONTH) + 1,
                day.get(Calendar.DAY_OF_MONTH),
            ).toEpochDay()
            val kind = kindForDay(
                dayOfWeekMon1 = dayMon1,
                tipEnabled = tipEnabled,
                retestEnabled = retestEnabled,
                retestDue = retestDue(epochDay, lastRetestEpochDay),
            ) ?: continue
            val candidate = (day.clone() as Calendar).apply {
                add(Calendar.MINUTE, minuteOfDayFor(kind, anchorMinuteOfDay))
            }
            val pushed = ReminderTiming.pushOutOfQuiet(
                candidate, quietStartMinute, quietEndMinute,
            )
            if (pushed.timeInMillis <= nowMillis + 60_000) continue
            val pushedDayMon1 = ((pushed.get(Calendar.DAY_OF_WEEK) + 5) % 7) + 1
            if (!ReminderTiming.isDaySelected(daysMask, pushedDayMon1)) continue
            return ExtraReminderPlan(kind, pushed.timeInMillis)
        }
        return null
    }
}

/**
 * Pure tip read-state logic (audit §9: tips had no read state). Keyed by
 * the seed tip's day number. Encoding is a sorted comma list so it can
 * live in SharedPreferences today and migrate to the repository later
 * without a format change.
 */
object TipReadLogic {

    fun encode(readTipDays: Set<Int>): String =
        readTipDays.filter { it > 0 }.sorted().joinToString(",")

    fun decode(encoded: String?): Set<Int> =
        encoded.orEmpty().split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it > 0 }
            .toSet()

    fun withRead(readTipDays: Set<Int>, tipDay: Int): Set<Int> =
        if (tipDay > 0) readTipDays + tipDay else readTipDays

    fun isRead(readTipDays: Set<Int>, tipDay: Int): Boolean = tipDay in readTipDays
}

/**
 * Tip read-state persistence (SharedPreferences "tip_read").
 *
 * AppNav calls [markRead] when the Today tip card is opened and
 * renders a read check from [isRead]. Repository-owned storage can replace
 * this store later — [TipReadLogic] encoding is the migration format.
 * Cleared on reset-all via [ReminderScheduler.clearAll].
 */
object TipReadStore {
    private const val PREFS = "tip_read"
    private const val KEY_READ_DAYS = "readTipDays"
    private const val KEY_LAST_READ_EPOCH_DAY = "lastReadEpochDay"

    fun readDays(context: Context): Set<Int> = TipReadLogic.decode(
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_READ_DAYS, null),
    )

    fun isRead(context: Context, tipDay: Int): Boolean =
        TipReadLogic.isRead(readDays(context), tipDay)

    fun markRead(context: Context, tipDay: Int, epochDay: Long) {
        val updated = TipReadLogic.withRead(readDays(context), tipDay)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_READ_DAYS, TipReadLogic.encode(updated))
            .putLong(KEY_LAST_READ_EPOCH_DAY, epochDay)
            .apply()
    }

    fun lastReadEpochDay(context: Context): Long? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_READ_EPOCH_DAY, -1L).takeIf { it >= 0L }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().clear().apply()
    }
}

/**
 * Permission helpers for the reminder flow (Worker C, must-have #3).
 *
 * Pure checks + settings intents only — requesting POST_NOTIFICATIONS is a
 * UI concern (ActivityResult launcher in onboarding / settings), and
 * scheduling stays in [ReminderScheduler], which already degrades to
 * inexact alarms and silent no-op notifications when permission is absent.
 */
object ReminderPermissions {

    /** True when notifications can actually be posted right now. */
    fun notificationsGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    /** True on Android 13+ when the runtime permission is still missing. */
    fun needsNotificationPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !notificationsGranted(context)

    /**
     * True when exact alarms may be scheduled. When false,
     * [ReminderScheduler] falls back to inexact alarms, so reminders still
     * arrive near the anchor — exactness is a nicety, never a blocker.
     */
    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(AlarmManager::class.java)
            ?: return false
        return alarmManager.canScheduleExactAlarms()
    }

    /**
     * System settings screen where the user can allow exact alarms for this
     * app (Android 12+; call only when [canScheduleExactAlarms] is false).
     */
    fun exactAlarmSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
        }

    /**
     * System settings screen where the user can re-enable notifications for
     * this app after declining the runtime permission. Falls back to the
     * app-details screen on OEM builds without the notification screen.
     */
    fun appNotificationSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Optional extra slot (tip/retest): separate alarm, same receiver.
        val extraKind = intent.getStringExtra(ReminderScheduler.EXTRA_KIND)
            ?.let { name -> ExtraReminderKind.entries.firstOrNull { it.name == name } }
        if (extraKind != null) {
            onReceiveExtra(
                context,
                extraKind,
                discreet = intent.getBooleanExtra(
                    ReminderScheduler.EXTRA_DISCREET, true,
                ),
            )
            return
        }

        val followUp = intent.getBooleanExtra(ReminderScheduler.EXTRA_FOLLOW_UP, false)
        val discreet = intent.getBooleanExtra(ReminderScheduler.EXTRA_DISCREET, true)
        val anchorLabel = intent.getStringExtra(ReminderScheduler.EXTRA_ANCHOR_LABEL)
            ?.takeIf { it.isNotBlank() } ?: "After coffee"

        // Re-arm this same reminder for tomorrow before doing anything else,
        // so the daily cue survives even if the notification is dismissed.
        ReminderScheduler.rescheduleFromPrefs(context, followUp = followUp)

        // Stale-alarm guard: days mask / quiet hours / second-nudge may have
        // changed since this alarm was set. Reschedule above already re-arms
        // correctly; just don't show this one.
        if (!ReminderScheduler.shouldFireNow(context, followUp)) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return // permission not granted: stay silent, never crash
        }

        val channelId = "mens_health_reminders"
        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(
                channelId,
                // Neutral in every mode: channel name/description show in
                // system Settings even when discreet notifications are on.
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description =
                    context.getString(R.string.notification_channel_description)
            },
        )

        val durationLabel = PlanEngine.sessionDurationLabel(
            context.getSharedPreferences(
                ReminderScheduler.PREFS_NAME, Context.MODE_PRIVATE,
            ).getInt(ReminderScheduler.KEY_LEVEL_NAME, 1),
        )
        val title: String
        val body: String
        when {
            discreet -> {
                title = "Time for your session"
                body = if (followUp) "Still time today — 60 seconds counts too."
                else durationLabel.replaceFirstChar { it.uppercase() } +
                    ", whenever you're ready."
            }
            followUp -> {
                title = "Still time for today's session"
                body = "60 seconds counts too. No catch-up needed tomorrow."
            }
            else -> {
                title = "$anchorLabel: your session, $durationLabel"
                body = "Level up by showing up. A 60-second version is there if today is full."
            }
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setColor(0xFFE1062C.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            // Lock screen shows title/body only as written above; in discreet
            // mode both are already neutral.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(actionPendingIntent(context, "start", 2001))
            .addAction(0, "Start", actionPendingIntent(context, "start", 2001))
            .addAction(0, "60s", actionPendingIntent(context, "quick60", 2002))
            .addAction(
                0,
                if (discreet) "Not today" else "Rest today",
                actionPendingIntent(context, "rest", 2003),
            )
            .build()

        NotificationManagerCompat.from(context)
            .notify(if (followUp) 3002 else 3001, notification)
    }

    private fun onReceiveExtra(
        context: Context,
        kind: ExtraReminderKind,
        discreet: Boolean,
    ) {
        // Re-arm the slot first so tomorrow/next week survives dismissal.
        ReminderScheduler.scheduleExtra(context)
        if (!ReminderScheduler.shouldFireExtraNow(context, kind)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val channelId = "mens_health_reminders"
        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(
                channelId,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description =
                    context.getString(R.string.notification_channel_description)
            },
        )
        val (title, body) = ExtraReminderTiming.textFor(kind, discreet)
        // AppNav initialAction routes "tip" to Library and "test" to
        // the pelvic test.
        val action = if (kind == ExtraReminderKind.TIP) "tip" else "test"
        val requestCode = if (kind == ExtraReminderKind.TIP) 2004 else 2005
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setColor(0xFFE1062C.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(actionPendingIntent(context, action, requestCode))
            .addAction(
                0,
                when {
                    discreet -> "Open"
                    kind == ExtraReminderKind.TIP -> "Read tip"
                    else -> "Start test"
                },
                actionPendingIntent(context, action, requestCode),
            )
            .build()
        NotificationManagerCompat.from(context).notify(3003, notification)
    }

    private fun actionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("action", action)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            ReminderScheduler.rescheduleFromPrefs(context)
        }
    }
}
