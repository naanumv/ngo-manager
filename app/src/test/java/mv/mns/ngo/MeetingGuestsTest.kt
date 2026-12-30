package mv.mns.ngo

import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.MeetingGuests
import mv.mns.ngo.data.MeetingsSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A meeting's guests are people (owner, 2026-12-30): linked to who they are, or made people in Guests. */
class MeetingGuestsTest {
    private var n = 0
    private val newId = { "new${++n}" }

    @Test
    fun aGuestKeptElsewhereIsLinked_aNewOneBecomesAPerson_andNamesOfTwoPeopleAreNeverGuessed() {
        // Two members called Ali: never linked by name; one Aisha in Volunteers is.
        val known = MeetingGuests.known(listOf("m1" to "Ali", "m2" to "Ali", "v1" to "Aisha Ibrahim", "m3" to "Hassan"))
        assertEquals(mapOf("aisha ibrahim" to "v1", "hassan" to "m3"), known)
        val (links, made) = MeetingGuests.link(listOf("Mr Hassan", "aisha  ibrahim", "Ali", "Zara", " ", "Zara"), emptyMap(), known, newId)
        assertEquals(mapOf("m3" to "Mr Hassan", "v1" to "aisha  ibrahim", "new1" to "Ali", "new2" to "Zara"), links)
        assertEquals(mapOf("new1" to "Ali", "new2" to "Zara"), made)
        // Saved again, each keeps their person; one taken off is no longer linked.
        val (again, none) = MeetingGuests.link(listOf("Zara", "Mr Hassan"), links, known, newId)
        assertEquals(mapOf("new2" to "Zara", "m3" to "Mr Hassan"), again)
        assertTrue(none.isEmpty())
    }

    @Test
    fun atMostTenNewPeopleAreWrittenWithOneSave_theRestOnTheNext() {
        val m = Meeting("m", "2026-12-30", held = true, guests = (1..12).map { "Guest $it" })
        val (first, made) = MeetingGuests.linked(m, emptyMap(), emptyMap(), newId)
        assertEquals(MeetingGuests.AT_ONCE, made.size)
        assertEquals(made, first.guestIds)
        assertEquals(listOf("Guest 11", "Guest 12"), MeetingGuests.unlinked(first))
        val (second, more) = MeetingGuests.linked(first, first.guestIds, emptyMap(), newId)
        assertEquals(2, more.size)
        assertTrue(MeetingGuests.unlinked(second).isEmpty())
        // Kept with the meeting, and never part of what approving covers (linking changes no minutes).
        assertEquals(second, MeetingsSource.read("m", MeetingsSource.write(second)))
        assertEquals(m.approvedContent, second.approvedContent)
        assertFalse("guestIds" in MeetingsSource.write(m))
    }
}
