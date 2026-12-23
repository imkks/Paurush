package com.imkks.menshealth

import com.imkks.menshealth.reminders.ExtraReminderKind
import com.imkks.menshealth.reminders.ExtraReminderTiming
import com.imkks.menshealth.reminders.ReminderTiming
import com.imkks.menshealth.reminders.TipReadLogic
import java.time.LocalDate
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderTimingTest {

    private fun millis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            set(year, month - 1, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun dayMaskMondayIsBitZero() {
        assertTrue(ReminderTiming.isDaySelected(0b0000001, 1))
        assertFalse(ReminderTiming.isDaySelected(0b0000001, 2))
        assertTrue(ReminderTiming.isDaySelected(0b1000000, 7))
        assertFalse(ReminderTiming.isDaySelected(0b1111111, 8))
    }

    @Test
    fun quietWindowWrapsMidnightAndCanBeDisabled() {
        assertTrue(ReminderTiming.isInQuiet(23 * 60, 22 * 60, 7 * 60))
        assertTrue(ReminderTiming.isInQuiet(6 * 60, 22 * 60, 7 * 60))
        assertFalse(ReminderTiming.isInQuiet(12 * 60, 22 * 60, 7 * 60))
        assertFalse(ReminderTiming.isInQuiet(23 * 60, 22 * 60, 22 * 60))
    }

    @Test
    fun maskZeroNeverFires() {
        assertNull(
            ReminderTiming.nextTriggerMillis(
                millis(2026, 12, 23, 6, 0), 8 * 60 + 30, 0, 22 * 60, 7 * 60,
            ),
        )
    }

    @Test
    fun weekdayOnlySkipsWeekend() {
        // 2026-12-26 is a Saturday; Mon-Fri mask, 08:30 anchor -> Mon 28th.
        val next = ReminderTiming.nextTriggerMillis(
            millis(2026, 12, 26, 9, 0), 8 * 60 + 30, 0b0011111, 22 * 60, 7 * 60,
        )
        assertEquals(millis(2026, 12, 28, 8, 30), next)
    }

    @Test
    fun quietLandingPushesToQuietEnd() {
        // 22:30 anchor inside 22:00-07:00 quiet -> next morning 07:00.
        val next = ReminderTiming.nextTriggerMillis(
            millis(2026, 12, 23, 12, 0), 22 * 60 + 30, 0b1111111, 22 * 60, 7 * 60,
        )
        assertEquals(millis(2026, 12, 24, 7, 0), next)
        // 06:00 anchor inside quiet -> same day 07:00.
        val sameDay = ReminderTiming.nextTriggerMillis(
            millis(2026, 12, 23, 5, 0), 6 * 60, 0b1111111, 22 * 60, 7 * 60,
        )
        assertEquals(millis(2026, 12, 23, 7, 0), sameDay)
    }

    // -- Optional extras: daily tip / weekly retest -------------------------

    private fun extraPlan(
        now: Long,
        tip: Boolean,
        retest: Boolean,
        lastRetest: LocalDate? = null,
        anchorMinute: Int = 8 * 60 + 30,
        daysMask: Int = 0b1111111,
        quietStart: Int = 22 * 60,
        quietEnd: Int = 7 * 60,
    ) = ExtraReminderTiming.nextExtraPlan(
        nowMillis = now,
        anchorMinuteOfDay = anchorMinute,
        daysMask = daysMask,
        quietStartMinute = quietStart,
        quietEndMinute = quietEnd,
        tipEnabled = tip,
        retestEnabled = retest,
        lastRetestEpochDay = lastRetest?.toEpochDay(),
    )

    @Test
    fun extras_bothOffNeverFires() {
        assertNull(extraPlan(millis(2026, 12, 23, 6, 0), tip = false, retest = false))
        assertNull(
            extraPlan(millis(2026, 12, 23, 6, 0), tip = true, retest = true, daysMask = 0),
        )
    }

    @Test
    fun extras_tipIsAnchorPlusThreeHoursDaily() {
        // Wed 2026-12-23 06:00, anchor 08:30 -> tip same day 11:30.
        val plan = extraPlan(millis(2026, 12, 23, 6, 0), tip = true, retest = false)!!
        assertEquals(ExtraReminderKind.TIP, plan.kind)
        assertEquals(millis(2026, 12, 23, 11, 30), plan.triggerMillis)
        // After today's tip time, it rolls to tomorrow.
        val tomorrow = extraPlan(millis(2026, 12, 23, 12, 0), tip = true, retest = false)!!
        assertEquals(millis(2026, 12, 24, 11, 30), tomorrow.triggerMillis)
    }

    @Test
    fun extras_retestSundayReplacesTip() {
        // Sat 2026-12-26 noon, both on, no test on record: Sunday's slot
        // is the retest at the anchor, not Saturday's (missed) tip.
        val plan = extraPlan(millis(2026, 12, 26, 12, 0), tip = true, retest = true)!!
        assertEquals(ExtraReminderKind.RETEST, plan.kind)
        assertEquals(millis(2026, 12, 27, 8, 30), plan.triggerMillis)
        // One extra per day: kindForDay never returns both.
        assertEquals(
            ExtraReminderKind.RETEST,
            ExtraReminderTiming.kindForDay(7, tipEnabled = true, retestEnabled = true, retestDue = true),
        )
        assertEquals(1, ExtraReminderTiming.MAX_EXTRA_PER_DAY)
        assertEquals(3, ExtraReminderTiming.MAX_NOTIFICATIONS_PER_DAY)
    }

    @Test
    fun extras_retestOnlyWhenDue() {
        // Tested Wed 23rd: Sunday 27th is only 4 days later, not due, so
        // the tip keeps Sunday's slot; retest waits for Sunday Jan 3.
        val last = LocalDate.of(2026, 12, 23)
        assertFalse(ExtraReminderTiming.retestDue(LocalDate.of(2026, 12, 27).toEpochDay(), last.toEpochDay()))
        assertTrue(ExtraReminderTiming.retestDue(LocalDate.of(2026, 12, 30).toEpochDay(), last.toEpochDay()))
        val plan = extraPlan(
            millis(2026, 12, 27, 6, 0), tip = true, retest = true, lastRetest = last,
        )!!
        assertEquals(ExtraReminderKind.TIP, plan.kind)
        assertEquals(millis(2026, 12, 27, 11, 30), plan.triggerMillis)
        // Retest-only with a recent test: next due Sunday.
        val retestOnly = extraPlan(
            millis(2026, 12, 27, 6, 0), tip = false, retest = true, lastRetest = last,
        )!!
        assertEquals(ExtraReminderKind.RETEST, retestOnly.kind)
        assertEquals(millis(2027, 1, 3, 8, 30), retestOnly.triggerMillis)
    }

    @Test
    fun extras_respectDaysMaskAndQuietHours() {
        // Weekdays only: Saturday -> Monday tip.
        val plan = extraPlan(
            millis(2026, 12, 26, 6, 0), tip = true, retest = false,
            daysMask = 0b0011111,
        )!!
        assertEquals(millis(2026, 12, 28, 11, 30), plan.triggerMillis)
        // Anchor 20:00 + 3h = 23:00 inside quiet 22:00-07:00 -> 07:00 next day.
        val quiet = extraPlan(
            millis(2026, 12, 23, 12, 0), tip = true, retest = false,
            anchorMinute = 20 * 60,
        )!!
        assertEquals(millis(2026, 12, 24, 7, 0), quiet.triggerMillis)
    }

    @Test
    fun extras_discreetTextNamesNothing() {
        for (kind in ExtraReminderKind.entries) {
            val (title, body) = ExtraReminderTiming.textFor(kind, discreet = true)
            val text = "$title $body".lowercase()
            assertFalse(text.contains("pelvic"))
            assertFalse(text.contains("kegel"))
            assertFalse(text.contains("tip"))
            assertFalse(text.contains("test"))
        }
        val (title, _) = ExtraReminderTiming.textFor(ExtraReminderKind.RETEST, discreet = false)
        assertTrue(title.contains("pelvic"))
    }

    // -- Tip read state -------------------------------------------------------

    @Test
    fun tipRead_encodeDecodeRoundTrip() {
        assertEquals("", TipReadLogic.encode(emptySet()))
        assertEquals("1,3,15", TipReadLogic.encode(setOf(15, 1, 3)))
        assertEquals(setOf(1, 3, 15), TipReadLogic.decode("1,3,15"))
        assertEquals(emptySet<Int>(), TipReadLogic.decode(null))
        assertEquals(emptySet<Int>(), TipReadLogic.decode(""))
        // Garbage is dropped, never crashes a restore.
        assertEquals(setOf(2), TipReadLogic.decode("x,2,-4,0,"))
    }

    @Test
    fun tipRead_markAndCheck() {
        var read = emptySet<Int>()
        assertFalse(TipReadLogic.isRead(read, 1))
        read = TipReadLogic.withRead(read, 1)
        read = TipReadLogic.withRead(read, 1) // idempotent
        assertTrue(TipReadLogic.isRead(read, 1))
        assertFalse(TipReadLogic.isRead(read, 2))
        assertEquals(setOf(1), TipReadLogic.withRead(read, 0)) // invalid day ignored
    }
}
