package mv.mns.ngo

import mv.mns.ngo.data.ClassSlot
import mv.mns.ngo.data.ReminderPlan
import mv.mns.ngo.data.SchoolClass
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.TimeZone

/** Class reminders worked out on the phone (owner, 2026-12-03: on time, even without internet). */
@RunWith(RobolectricTestRunner::class)
class ClassRemindersTest {
    private val zone = TimeZone.getTimeZone("Indian/Maldives")
    private val arabic = SchoolClass("ar", "Arabic", onlineLink = "https://meet.google.com/abc",
        slots = listOf(ClassSlot(2, "17:45", "18:45", online = true)))

    @Test
    fun theComingClassesAreKept_andRemindersComeAtTheStartAndBefore_asChosen() {
        // Monday 7 Dec 2026: the next fortnight holds Tuesdays 8 and 15.
        val meets = ReminderPlan.meets("org", "BVISM", "2026-12-07", 14, listOf(arabic), emptyList(), emptyMap())
        assertEquals(listOf("2026-12-08", "2026-12-15"), meets.map { it.date })
        assertEquals("https://meet.google.com/abc", meets.first().link)
        // Kept on the phone and read back the same.
        assertEquals(meets, ReminderPlan.read(ReminderPlan.write(meets)))
        val start = ReminderPlan.startOf("2026-12-08", "17:45", zone)!!
        val now = start - 3 * 60 * 60_000L
        val both = ReminderPlan.dues(meets, ReminderPlan.Choices(true, true, 10), now, zone)
        assertEquals(listOf(start - 10 * 60_000L, start), both.take(2).map { it.at })
        assertEquals(listOf(10, 0), both.take(2).map { it.before })
        // Only before; turned off: none; those past are never due.
        assertEquals(listOf(10, 10), ReminderPlan.dues(meets, ReminderPlan.Choices(true, false, 10), now, zone).map { it.before })
        assertEquals(emptyList<ReminderPlan.Due>(), ReminderPlan.dues(meets, ReminderPlan.Choices(on = false), now, zone))
        assertEquals(listOf("2026-12-15"), ReminderPlan.dues(meets, ReminderPlan.Choices(), start + 1, zone).map { it.meet.date }.distinct())
        // A broken time is never a reminder.
        assertEquals(null, ReminderPlan.startOf("2026-12-08", "25:00", zone))
    }
}
