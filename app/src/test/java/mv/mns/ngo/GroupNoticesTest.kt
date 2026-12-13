package mv.mns.ngo

import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.BoardNotice
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupPerson
import mv.mns.ngo.data.GroupPosition
import mv.mns.ngo.data.GroupsSource
import mv.mns.ngo.data.NoticeAudience
import mv.mns.ngo.data.NoticeRights
import mv.mns.ngo.data.NoticesSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A group's own notices (owner, 2026-11-17): who posts them, who they reach, and through which group each reads them. */
class GroupNoticesTest {
    private val chairPos = GroupPosition("gp_chair", "Chair")
    private val exec = Group("exec", "Executive committee", people = listOf(GroupPerson("e:o", "Owner", email = "owner@x.mv")))
    private val edu = Group("edu", "Education committee", parent = "exec", ancestors = listOf("exec"), positions = listOf(chairPos),
        chairs = listOf("gp_chair"), people = listOf(
            GroupPerson("e:t", "Teacher lead", email = "lead@x.mv", position = "gp_chair"),
            GroupPerson("e:m", "Member", email = "member@x.mv")))
    private val physics = Group("phy", "Physics team", parent = "edu", ancestors = listOf("edu", "exec"))
    private val oldTeam = Group("old", "Old team", parent = "edu", closed = true)
    private val all = listOf(exec, edu, physics, oldTeam)
    private fun me(email: String) = AccessEntry(email, true, false, emptyList())

    @Test
    fun aNoticeReachesItsGroupAndTheChosenOnes_neverAClosedGroup() {
        assertEquals(listOf("edu"), NoticeAudience.targets(NoticeAudience.GROUP, edu, all))
        assertEquals(listOf("edu", "exec"), NoticeAudience.targets(NoticeAudience.UP, edu, all))
        assertEquals(listOf("edu", "phy"), NoticeAudience.targets(NoticeAudience.DOWN, edu, all))
        assertEquals(listOf("edu", "exec"), NoticeAudience.targets(NoticeAudience.CHOSEN, edu, all, listOf("exec", "old", "edu")))
    }

    @Test
    fun theChairsPostUnlessTheGroupSaysOtherwise() {
        assertTrue(edu.postsNotices(me("lead@x.mv")))
        assertFalse(edu.postsNotices(me("member@x.mv")))
        assertTrue(edu.copy(noticePosters = NoticeAudience.EVERYONE_IN).postsNotices(me("member@x.mv")))
        // Someone outside the group posts nothing for it, whatever it allows.
        assertFalse(edu.copy(noticePosters = NoticeAudience.EVERYONE_IN).postsNotices(me("owner@x.mv")))
        assertFalse(edu.copy(closed = true).postsNotices(me("lead@x.mv")))
    }

    @Test
    fun whenTheGroupSaysSo_everyoneInItChangesItsNotices_butOnlyThePosterAndChairsTakeOneDown() {
        val n = BoardNotice("n1", "Proposal", "Draft", postedBy = "lead@x.mv", group = "edu", targets = listOf("edu"))
        val member = me("member@x.mv")
        assertFalse(NoticeRights(member, false, listOf(edu), all).changes(n))
        val together = edu.copy(noticesChangedByAll = true)
        assertTrue(NoticeRights(member, false, listOf(together), listOf(exec, together)).changes(n))
        assertFalse(NoticeRights(member, false, listOf(together), listOf(exec, together)).manages(n))
        // Not someone outside the group.
        assertFalse(NoticeRights(me("owner@x.mv"), true, listOf(exec), listOf(exec, together)).changes(n))
        assertTrue(mv.mns.ngo.data.GroupsSource.read("edu", mv.mns.ngo.data.GroupsSource.write(together, emptyList())).noticesChangedByAll)
    }

    @Test
    fun itsPosterOrAChairChangesIt_andEachReadsThroughAGroupOfTheirs() {
        val open = edu.copy(noticePosters = NoticeAudience.EVERYONE_IN)
        val n = BoardNotice("n1", "Rules", "Tests 30%", postedBy = "member@x.mv", group = "edu", audience = NoticeAudience.UP,
            targets = listOf("edu", "exec"))
        assertTrue(NoticeRights(me("member@x.mv"), false, listOf(open), listOf(exec, open)).manages(n))
        assertTrue(NoticeRights(me("lead@x.mv"), false, listOf(open), listOf(exec, open)).manages(n))
        assertFalse(NoticeRights(me("owner@x.mv"), true, listOf(exec), listOf(exec, open)).manages(n))
        assertEquals("exec", NoticeRights(me("owner@x.mv"), true, listOf(exec), all).via(n))
        assertEquals("edu", NoticeRights(me("member@x.mv"), false, listOf(edu), all).via(n))
        assertNull(NoticeRights(me("someone@x.mv"), false, emptyList(), all).via(n))
        // The board's own notices: those with "Post notices" post and change them.
        val board = BoardNotice("b1", "AGM", "On 20 Dec")
        assertTrue(NoticeRights(me("owner@x.mv"), true).manages(board))
        assertFalse(NoticeRights(me("member@x.mv"), false).manages(board))
        assertNull(NoticeRights(me("member@x.mv"), false).via(board))
    }

    @Test
    fun keptAndReadBack() {
        val n = BoardNotice("n1", "Rules", "Tests 30%", postedBy = "lead@x.mv", group = "edu", audience = NoticeAudience.DOWN,
            targets = listOf("edu", "phy"), groupName = "Education committee")
        assertEquals(n, NoticesSource.read("n1", NoticesSource.write(n)))
        val g = edu.copy(noticePosters = NoticeAudience.PLACES, noticePosterPlaces = listOf("gp_chair"), noticesSeenBy = NoticeAudience.UP)
        val written = GroupsSource.write(g, emptyList())
        assertEquals(listOf("lead@x.mv"), written["posterEmails"])
        assertEquals(false, written["postersAll"])
        val back = GroupsSource.read("edu", written)
        assertEquals(Triple(NoticeAudience.PLACES, listOf("gp_chair"), NoticeAudience.UP), Triple(back.noticePosters, back.noticePosterPlaces, back.noticesSeenBy))
    }
}
