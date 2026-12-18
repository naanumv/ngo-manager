package mv.mns.ngo

import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivityMember
import mv.mns.ngo.data.FlexDate
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupPerson
import mv.mns.ngo.data.Letter
import mv.mns.ngo.data.LetterSettings
import mv.mns.ngo.data.OfficeHolder
import mv.mns.ngo.data.OfficeHolders
import mv.mns.ngo.data.PastHolder
import mv.mns.ngo.data.PastPerson
import mv.mns.ngo.data.ServiceEntry
import mv.mns.ngo.data.ServiceLine
import mv.mns.ngo.data.ServiceRecord
import mv.mns.ngo.ui.members.letterDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A member's service record, put together from what the app keeps and what was entered by hand. */
class ServiceTest {

    @Test
    fun datesAreKeptAsFarAsTheyAreKnown() {
        assertEquals(FlexDate.YEAR, FlexDate.precision("2019"))
        assertEquals(FlexDate.MONTH, FlexDate.precision("2019-03"))
        assertEquals(FlexDate.DAY, FlexDate.precision("2019-03-01"))
        assertEquals("2019", FlexDate.cut("2019-03-01", FlexDate.YEAR))
        // A year sorts before any day in it.
        assertTrue(FlexDate.sortKey("2019") < FlexDate.sortKey("2019-03-01"))
    }

    @Test
    fun theRecordGathersEverythingInDateOrder() {
        val holders = OfficeHolders(
            now = listOf(OfficeHolder("a@bvism.mv", "pos_t", "Treasurer", "Aminath", "m1", "2026-01-10")),
            past = listOf(PastHolder("a@bvism.mv", "pos_s", "Secretary", "Aminath", "m1", "2024-01-01", "2025-12-31"))
        )
        val events = Group("g", "Event committee", people = listOf(GroupPerson("m:m1", "Aminath", "m1", since = "2026-03-01")),
            past = listOf(PastPerson("Aminath", "m1", null, "Chair", "2023-01-01", "2023-12-31")))
        val camp = Activity("a1", "2026-06-10", "@event", Activity.HELD, title = "Annual camp", members = listOf(ActivityMember("m1", "Aminath")))
        val record = ServiceRecord("2018", listOf(ServiceEntry("s1", "Volunteer coordinator", "", "2019", "2021", "Annual report 2019")))
        val lines = ServiceLine.recordOf("m1", record, "2026-10-01", holders, listOf(events), listOf(camp), "BVISM")
        assertEquals(listOf("2018", "2019", "2023-01-01", "2024-01-01", "2026-01-10", "2026-03-01", "2026-06-10"), lines.map { it.from })
        assertEquals(listOf(ServiceLine.JOINED, ServiceLine.OTHER, ServiceLine.GROUP, ServiceLine.POSITION, ServiceLine.POSITION,
            ServiceLine.GROUP, ServiceLine.ACTIVITY), lines.map { it.kind })
        // Entered by hand: the joining date and the earlier service.
        assertEquals(listOf(true, true, false, false, false, false, false), lines.map { it.byHand })
        // Without an entered date, joining is when the register first had them.
        assertEquals("2026-10-01", ServiceLine.recordOf("m1", ServiceRecord(), "2026-10-01", OfficeHolders(), emptyList(), emptyList(), "BVISM").single().from)
    }

    @Test
    fun aLetterHasItsHeadingNumberParagraphsAndSignatures() {
        val look = LetterSettings("BVISM\nAddu City", "We wish her every success.", listOf("pos_p"))
        val letter = Letter("l1", "2026/7", "m1", "Aminath", "", "First <paragraph>.\n\nSecond.", "2026-10-26")
        val html = letterDocument(look.heading, look.closing, letter, listOf("President" to "Ali Hassan"), "No. 2026/7", "Date: 26 Oct 2026")
        assertTrue(html.contains("<b>BVISM<br>Addu City</b>"))
        assertTrue(html.contains("No. 2026/7"))
        assertTrue(html.contains("<p>First &lt;paragraph&gt;.</p><p>Second.</p>"))
        assertTrue(html.contains("Ali Hassan<br>President"))
    }
}
