package mv.mns.ngo

import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.FollowUp
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.MeetingsSource
import mv.mns.ngo.data.Quorum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Meetings: notices, quorum, follow-ups, and groups of all members. */
class MeetingsTest {

    @Test
    fun theQuorumIsAShareOrANumber() {
        assertEquals(0, Quorum().needed(300))
        assertEquals(150, Quorum(50).needed(300))
        // A share is rounded up: half of 7 is 4 people.
        assertEquals(4, Quorum(50).needed(7))
        assertEquals(5, Quorum(5, percent = false).needed(300))
    }

    @Test
    fun everyoneIsInAGroupOfAllMembers_untilItIsClosed() {
        val assembly = Group("a", "General Assembly", allMembers = true)
        val anyone = AccessEntry("x@bvism.mv", true, false, emptyList())
        assertTrue(assembly.includes(anyone))
        assertFalse(assembly.copy(closed = true).includes(anyone))
    }

    @Test
    fun aMeetingKeepsItsNoticeAndFollowUps_andOlderRecordsCountAsHeld() {
        val notice = Meeting("m1", "2026-12-01", time = "20:30", kind = Meeting.ANNUAL, held = false,
            followUps = listOf(FollowUp("f1", "Book the hall", "Ali", "2026-11-20")))
        assertEquals(notice, MeetingsSource.read("m1", MeetingsSource.write(notice)))
        val older = MeetingsSource.read("m0", mapOf("date" to "2026-01-10", "present" to listOf("m:1"), "decisions" to listOf("Hold a camp")))
        assertTrue(older.held)
        assertEquals(Meeting.ORDINARY, older.kind)
    }
}
