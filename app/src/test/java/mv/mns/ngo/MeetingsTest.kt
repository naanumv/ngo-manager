package mv.mns.ngo

import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.FollowUp
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupMeeting
import mv.mns.ngo.data.GroupsSource
import mv.mns.ngo.data.HomeMeetings
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.MeetingsSource
import mv.mns.ngo.data.Quorum
import mv.mns.ngo.data.SharedMeeting
import org.junit.Assert.assertNull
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

    @Test
    fun onlyAHeldOfficialMeetingSharedWithEveryoneIsShared_andNeverItsMinutes() {
        val m = Meeting("m1", "2026-10-26", minutes = "Long minutes", decisions = listOf("Hold a camp"), present = listOf("m:1"),
            audience = Meeting.EVERYONE, total = 9, followUps = listOf(FollowUp("f1", "Book the hall")))
        assertTrue(m.sharedWithEveryone)
        assertFalse(m.copy(official = false).sharedWithEveryone)
        assertFalse(m.copy(held = false).sharedWithEveryone)
        assertFalse(m.copy(audience = Meeting.ONLY_GROUP).sharedWithEveryone)
        val written = MeetingsSource.writeShared(MeetingsSource.sharedOf(m, Group("g", "Hingaa committee"), listOf("Aminath")))
        assertFalse("minutes" in written)
        assertFalse("followUps" in written)
        assertEquals(SharedMeeting("m1", "g", "Hingaa committee", "2026-10-26", present = listOf("Aminath"), total = 9,
            decisions = listOf("Hold a camp")), MeetingsSource.readShared("m1", written))
    }

    @Test
    fun aMeetingKeepsWhetherItIsOfficial_itsLinkAndWhoReadsIt_andOlderOnesAreOfficial() {
        val m = Meeting("m1", "2026-10-26", official = false, link = "https://meet.example.org/abc", audience = Meeting.EVERYONE, total = 7)
        assertEquals(m, MeetingsSource.read("m1", MeetingsSource.write(m)))
        val older = MeetingsSource.read("m0", mapOf("date" to "2026-01-10"))
        assertTrue(older.official)
        assertEquals(Meeting.ONLY_GROUP, older.audience)
    }

    @Test
    fun onlyAWebLinkGetsAJoinButton() {
        assertEquals("https://zoom.us/j/1", Meeting("m", "2026-10-26", link = " https://zoom.us/j/1 ").joinLink)
        assertNull(Meeting("m", "2026-10-26", link = "zoom 123").joinLink)
        assertNull(Meeting("m", "2026-10-26").joinLink)
    }

    @Test
    fun aGroupKeepsWhoItsMeetingsAreUsuallySharedWith() {
        val g = Group("g", "Hingaa committee", meetingsAudience = Meeting.EVERYONE)
        assertEquals(Meeting.EVERYONE, GroupsSource.read("g", GroupsSource.write(g, emptyList())).meetingsAudience)
        assertEquals(Meeting.ONLY_GROUP, GroupsSource.read("g", mapOf("name" to "Old")).meetingsAudience)
    }

    @Test
    fun homeShowsComingMeetingsSoonestFirst_andTheLatestHeldOnceEach() {
        fun gm(id: String, date: String, held: Boolean) = GroupMeeting("g", "Hingaa committee", Meeting(id, date, held = held, present = listOf("a", "b")))
        val mine = listOf(gm("past", "2026-10-01", true), gm("soon", "2026-11-02", false), gm("later", "2026-12-01", false),
            gm("missed", "2026-10-20", false), gm("new", "2026-10-25", true))
        assertEquals(listOf("soon", "later"), HomeMeetings.coming(mine, "2026-10-26", 5).map { it.meeting.id })
        assertEquals(listOf("soon"), HomeMeetings.coming(mine, "2026-10-26", 1).map { it.meeting.id })
        // A shared meeting of one's own group is said once; others' come in by date.
        val shared = listOf(SharedMeeting("new", "g", "Hingaa committee", "2026-10-25"), SharedMeeting("x", "h", "Media team", "2026-10-10"))
        val latest = HomeMeetings.latest(mine, shared, 5)
        assertEquals(listOf("new", "x", "past"), latest.map { it.meetingId })
        assertEquals(2, latest.first().present)
        assertEquals(2, HomeMeetings.latest(mine, shared, 2).size)
    }
}
