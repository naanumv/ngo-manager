package mv.mns.ngo

import mv.mns.ngo.data.ClassPerson
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.MeetingInvite
import mv.mns.ngo.data.MeetingInvites
import mv.mns.ngo.data.MeetingInvites.Invitee
import mv.mns.ngo.data.MeetingsSource
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.RolePerson
import mv.mns.ngo.ui.meetings.InviteChoices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Inviting from outside the committee (owner, 2026-12-30): People's groups, the students, a quiz's participants. */
class MeetingInvitesTest {
    private fun member(vararg permissions: String) = Membership("org", "BVISM", owner = false, status = Membership.Status.Open,
        permissions = permissions.toList(), features = mv.mns.ngo.data.Feature.entries.map { it.id })

    @Test
    fun whoMayInviteWhat_asTheDatabaseRulesSay() {
        val none = member()
        // A committee at the top invites any group in People and the students; never a quiz without running quizzes.
        assertTrue(MeetingInvites.mayInvite(none, MeetingInvites.roleSource("volunteers"), atTop = true))
        assertTrue(MeetingInvites.mayInvite(none, MeetingInvites.STUDENTS, atTop = true))
        assertFalse(MeetingInvites.mayInvite(none, MeetingInvites.quizSource("q1"), atTop = true))
        // A committee under another: only what this person may see or run.
        assertFalse(MeetingInvites.mayInvite(none, MeetingInvites.roleSource("volunteers"), atTop = false))
        assertTrue(MeetingInvites.mayInvite(member("people.role.volunteers.view"), MeetingInvites.roleSource("volunteers"), atTop = false))
        assertFalse(MeetingInvites.mayInvite(member("people.role.volunteers.view"), MeetingInvites.roleSource("donors"), atTop = false))
        assertTrue(MeetingInvites.mayInvite(member("classes.manage"), MeetingInvites.STUDENTS, atTop = false))
        assertTrue(MeetingInvites.mayInvite(member("quizzes.manage"), MeetingInvites.quizSource("q1"), atTop = false))
        // Only ids the database accepts.
        assertTrue(MeetingInvites.usable("role:role_ab-1"))
        assertFalse(MeetingInvites.usable("role:a b"))
        assertFalse(MeetingInvites.usable("everyone"))
    }

    @Test
    fun eachPersonIsInvitedOnce_andNobodyAlreadyInTheCommittee() {
        val volunteers = listOf(Invitee("m:1", "Ali", "ali@x.mv"), Invitee("p:2", "Aisha"), Invitee("m:3", "Moosa", "moosa@x.mv"))
        val students = listOf(Invitee("m:1", "Ali", "ali@x.mv"), Invitee("e:zara@x.mv", "Zara", "zara@x.mv"), Invitee("p:2", "Aisha"))
        val quiz = listOf(Invitee("e:ali@x.mv", "Ali A.", "ali@x.mv"))
        // Moosa is in the committee (by member key), so is marked with it, not invited.
        val invited = MeetingInvites.people(listOf(volunteers, students, quiz), inCommittee = setOf("m:3"))
        assertEquals(listOf("m:1", "p:2", "e:zara@x.mv"), invited.map { it.key })
        // The same person by email (a quiz answer) is the member already invited.
        assertEquals(listOf("ali@x.mv", "zara@x.mv"), invited.mapNotNull { it.email })
        // Someone in the committee by email only is left out too.
        assertEquals(listOf("m:1", "p:2"), MeetingInvites.people(listOf(students), inCommittee = setOf("zara@x.mv")).map { it.key })
        assertEquals(MeetingInvites.MOST_PEOPLE, MeetingInvites.people(listOf((1..800).map { Invitee("p:$it", "P$it") }), emptySet()).size)
    }

    @Test
    fun aGroupsPeopleAndTheClassesStudentsAreKeyedAsAttendanceKeepsThem() {
        val role = InviteChoices.ofRole(listOf(RolePerson("mem1", "Ali", member = true), RolePerson("per2", "Aisha"),
            RolePerson("per3", "Left", current = false)), emailOfMember = mapOf("mem1" to "Ali@X.mv"))
        assertEquals(listOf(Invitee("m:mem1", "Ali", "ali@x.mv"), Invitee("p:per2", "Aisha")), role)
        val classes = InviteChoices.ofClasses(listOf(ClassPerson("k1", "Ali", memberId = "mem1"), ClassPerson("k2", "Zara", email = "zara@x.mv"),
            ClassPerson("k3", "Aisha", personId = "per2"), ClassPerson("k4", "Hawwa"), ClassPerson("k5", "Ali again", memberId = "mem1")),
            emailOfMember = mapOf("mem1" to "ali@x.mv", "mem9" to "zara@x.mv"), memberOfEmail = mapOf("ali@x.mv" to "mem1", "zara@x.mv" to "mem9"))
        // A member student under their member key (Zara found as a member by her email), others by person or class key.
        assertEquals(listOf("m:mem1", "m:mem9", "p:per2", "k4"), classes.map { it.key })
        assertEquals(listOf("ali@x.mv", "zara@x.mv", null, null), classes.map { it.email })
    }

    @Test
    fun theInvitedAreKeptWithTheMeeting_apartFromItsAttendance_andInItsMinutesAsGuests() {
        val m = Meeting("m1", "2026-12-31", time = "10:00", held = true, present = listOf("m:1"), guests = listOf("Mr Hassan"),
            invited = listOf("role:volunteers", "students"), invitedPeople = mapOf("p:2" to "Aisha", "p:3" to "Zara"),
            invitedEmails = listOf("zara@x.mv"), invitedPresent = listOf("p:3"))
        assertEquals(m, MeetingsSource.read("m1", MeetingsSource.write(m)))
        // A meeting that invites nobody is written exactly as before.
        assertFalse("invited" in MeetingsSource.write(m.copy(invited = emptyList(), invitedPeople = emptyMap(), invitedEmails = emptyList(), invitedPresent = emptyList())))
        // Who was invited and who came is what approving covers.
        assertTrue(m.approvedContent != m.copy(invitedPresent = emptyList()).approvedContent)
        // The invitation says the meeting's day, place and agenda, never its record.
        val inv = MeetingInvites.write(Group("board", "Board"), m.copy(place = "Hall", agenda = listOf("Prizes"), minutes = "Secret"))
        assertEquals("board", inv["group"]); assertEquals(listOf("zara@x.mv"), inv["emails"]); assertEquals(listOf("role:volunteers", "students"), inv["sources"])
        assertFalse(inv.values.any { it == "Secret" })
        val read = MeetingInvites.read(inv)
        assertEquals(MeetingInvite("board", "Board", "m1", "2026-12-31", "10:00", "", "", "Hall", "", listOf("Prizes"), held = true, notHeld = false), read)
        assertFalse(read.comingUp("2026-12-30"))
        assertTrue(read.copy(held = false).comingUp("2026-12-30"))
    }

    @Test
    fun whatWaitsForAChair_aPlanner_andAnApprover() {
        val g = Group("board", "Executive committee")
        val notices = listOf(mv.mns.ngo.data.MeetingNotice("n1", mv.mns.ngo.data.MeetingNotice.WAITING, Meeting("n1", "2027-01-03")),
            mv.mns.ngo.data.MeetingNotice("n2", mv.mns.ngo.data.MeetingNotice.ASKED, Meeting("n2", "")))
        // A chair approves notices prepared for them; a planner plans what a chair asked for.
        assertEquals(listOf("notice:n1"), mv.mns.ngo.data.MeetingWaiting.ofNotices(g, notices, chairs = true).map { it.kind + ":" + it.id })
        assertEquals(listOf("asked:n2"), mv.mns.ngo.data.MeetingWaiting.ofNotices(g, notices, chairs = false).map { it.kind + ":" + it.id })
        // Minutes sent for approval, for those asked who have not approved yet.
        val sent = mv.mns.ngo.data.GroupMeeting("board", "Executive committee", Meeting("m1", "2026-12-20", held = true,
            status = Meeting.FOR_APPROVAL, approvers = listOf("Pres@x.mv", "vp@x.mv"), approvals = listOf("vp@x.mv")))
        assertEquals(listOf("m1"), mv.mns.ngo.data.MeetingWaiting.ofMinutes(listOf(sent), "pres@x.mv").map { it.id })
        assertTrue(mv.mns.ngo.data.MeetingWaiting.ofMinutes(listOf(sent), "vp@x.mv").isEmpty())
        assertTrue(mv.mns.ngo.data.MeetingWaiting.ofMinutes(listOf(sent), "member@x.mv").isEmpty())
    }
}
