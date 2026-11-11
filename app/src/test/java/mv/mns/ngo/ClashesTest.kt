package mv.mns.ngo

import mv.mns.ngo.data.Clashes
import mv.mns.ngo.data.Clashes.Busy
import mv.mns.ngo.data.Meeting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Who has something else when a meeting is planned (owner, 2026-11-10). */
class ClashesTest {
    private val planned = Busy("exec", "new", "2026-12-01", "20:00", "21:00", listOf("m:ali", "m:aminath", "m:hussain"))

    @Test
    fun onlyMeetingsThatOverlapAndShareSomeone() {
        val others = listOf(
            Busy("edu", "e1", "2026-12-01", "20:30", "21:30", listOf("m:ali", "m:zaid")),
            // Ends as this one begins: no clash.
            Busy("edu", "e2", "2026-12-01", "19:00", "20:00", listOf("m:aminath")),
            // Another day.
            Busy("edu", "e3", "2026-12-02", "20:00", "21:00", listOf("m:ali")),
            // Same time, nobody in common.
            Busy("camp", "c1", "2026-12-01", "20:00", "21:00", listOf("m:zaid")),
            // The meeting being changed never clashes with itself.
            Busy("exec", "new", "2026-12-01", "20:00", "21:00", listOf("m:ali")))
        val clashes = Clashes.find(planned, others)
        assertEquals(listOf("e1"), clashes.map { it.other.meetingId })
        assertEquals(listOf("m:ali"), clashes.single().people)
    }

    @Test
    fun aMeetingOfAllMembersTakesEveryonesTime() {
        val assembly = Busy("ga", "agm", "2026-12-01", "19:30", "22:00", everyone = true)
        val c = Clashes.find(planned, listOf(assembly)).single()
        assertTrue(c.all)
        assertEquals(planned.people, c.people)
        // Planning the General Assembly itself: those of the committee meeting then are the ones busy.
        val committee = Busy("edu", "e1", "2026-12-01", "20:00", "21:00", listOf("m:ali", "m:zaid"))
        val forAssembly = Clashes.find(assembly.copy(meetingId = "agm2"), listOf(committee)).single()
        assertEquals(listOf("m:ali", "m:zaid"), forAssembly.people)
    }

    @Test
    fun aMeetingWithNoEndTimeLastsTheGroupsUsualLength() {
        val past = listOf(Meeting("a", "2026-01-01", "20:00", endTime = "21:30"), Meeting("b", "2026-02-01", "20:00", endTime = "21:00"),
            Meeting("c", "2026-03-01", "20:00", endTime = "21:30"), Meeting("d", "2026-04-01", "20:00"))
        assertEquals(90, Clashes.usualLength(past))
        assertEquals(Clashes.DEFAULT_MINUTES, Clashes.usualLength(emptyList()))
        val b = Clashes.of("exec", Meeting("n", "2026-12-01", "20:00", held = false), listOf("m:ali"), false, 90)!!
        assertEquals("21:30", b.until)
        // Held, or no time yet: it takes no one's time.
        assertNull(Clashes.of("exec", Meeting("n", "2026-12-01", "20:00", held = true), listOf("m:ali"), false, 90))
        assertNull(Clashes.of("exec", Meeting("n", "2026-12-01", "", held = false), listOf("m:ali"), false, 90))
    }

    @Test
    fun freeTimesAreTheNearestThatSuitEveryone() {
        val others = listOf(Busy("edu", "e1", "2026-12-01", "19:00", "21:30", listOf("m:ali")))
        assertEquals(listOf("17:00", "17:30", "18:00"), Clashes.freeTimes(planned, others))
        val allDay = listOf(Busy("ga", "x", "2026-12-01", "08:00", "22:00", everyone = true))
        assertEquals(emptyList<String>(), Clashes.freeTimes(planned, allDay))
    }
}
