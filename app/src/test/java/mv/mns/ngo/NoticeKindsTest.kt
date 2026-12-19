package mv.mns.ngo

import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.BoardNotice
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.NoticeKinds
import mv.mns.ngo.data.NoticeRights
import mv.mns.ngo.data.Responding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The kinds of notice each committee posts, and notices sent from the board to chosen groups (owner, 2026-12-18). */
class NoticeKindsTest {
    @Test
    fun aNoticesKindIsWhatItAsks() {
        assertEquals(NoticeKinds.ANNOUNCEMENT, NoticeKinds.of(null))
        assertEquals(NoticeKinds.FORM, NoticeKinds.of(Responding()))
        assertEquals(NoticeKinds.CLASSES, NoticeKinds.of(Responding(joinsClasses = listOf("c1" to "Arabic"))))
    }

    @Test
    fun aCommitteePostsEveryKindUntilItChooses() {
        assertEquals(NoticeKinds.ALL, NoticeKinds.allowed(Group("g", "Education")))
        assertEquals(listOf(NoticeKinds.CLASSES), NoticeKinds.allowed(Group("g", "Education", noticeKinds = listOf(NoticeKinds.CLASSES))))
        assertEquals(NoticeKinds.ALL, NoticeKinds.allowed(null))
    }

    @Test
    fun whoSentANoticeToChosenGroupsFromTheBoardManagesIt() {
        val me = AccessEntry("treasurer@x.mv", true, false, listOf("notices.post"))
        val edu = Group("edu", "Education")
        val sent = BoardNotice("n1", "Class opening", "Apply", postedBy = "treasurer@x.mv", group = "edu", targets = listOf("edu"))
        assertTrue(NoticeRights(me, canPostEveryone = true, all = listOf(edu)).manages(sent))
        assertFalse(NoticeRights(me.copy(permissions = emptyList()), canPostEveryone = false, all = listOf(edu)).manages(sent))
    }

    @Test
    fun oneGivenAKindPostsOnTheBoard_andManagesOnlyTheirOwnOfIt() {
        val me = AccessEntry("teacher@x.mv", true, false, listOf("notices.classes"))
        val rights = NoticeRights(me, canPostEveryone = false, boardKinds = listOf(NoticeKinds.CLASSES))
        assertTrue(rights.canPostHere)
        val opening = Responding(joinsClasses = listOf("c1" to "Arabic"))
        assertTrue(rights.manages(BoardNotice("n1", "Opening", "Apply", postedBy = "teacher@x.mv", responding = opening)))
        assertFalse(rights.manages(BoardNotice("n2", "Opening", "Apply", postedBy = "other@x.mv", responding = opening)))
        assertFalse(rights.manages(BoardNotice("n3", "News", "Hello", postedBy = "teacher@x.mv")))
        assertFalse(NoticeRights(me, canPostEveryone = false).canPostHere)
    }
}
