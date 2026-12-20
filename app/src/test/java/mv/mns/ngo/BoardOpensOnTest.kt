package mv.mns.ngo

import mv.mns.ngo.data.BoardNotice
import mv.mns.ngo.ui.notices.ORGANISATION
import mv.mns.ngo.ui.notices.boardOpensOn
import mv.mns.ngo.ui.notices.noticesFrom
import org.junit.Assert.assertEquals
import org.junit.Test

/** The organisation's notice board opens on its own notices (owner, 2026-12-20); a group's board on all of its own. */
class BoardOpensOnTest {
    private val own = BoardNotice("n1", "Eid holidays", "x")
    private val committee = BoardNotice("n2", "Committee meeting", "x", group = "g1")

    @Test
    fun theOrganisationsBoard_opensOnItsOwnNotices_everythingAChoiceAway() {
        assertEquals(ORGANISATION, boardOpensOn(null))
        assertEquals(listOf(own), noticesFrom(listOf(own, committee), boardOpensOn(null)))
        assertEquals(listOf(own, committee), noticesFrom(listOf(own, committee), ""))
        assertEquals(listOf(committee), noticesFrom(listOf(own, committee), "g1"))
    }

    @Test
    fun aGroupsBoard_opensOnAllOfItsNotices() {
        assertEquals("", boardOpensOn("g1"))
        assertEquals(listOf(committee), noticesFrom(listOf(committee), boardOpensOn("g1")))
    }
}

/** A report card is shared only once the class's cards are released (owner, 2026-12-20). */
class CardSharedAfterReleaseTest {
    @Test
    fun onlyOnceReleased() {
        val c = mv.mns.ngo.data.SchoolClass("c1", "Arabic class")
        assertEquals(false, mv.mns.ngo.ui.classes.mayShareCard(c))
        assertEquals(true, mv.mns.ngo.ui.classes.mayShareCard(c.copy(reportsReleased = true, reportsReleasedOn = "2026-12-20")))
    }
}
