package mv.mns.ngo

import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.SectionChoices
import mv.mns.ngo.data.SortingList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner, 2026-12-28: a year's activities sorted from a list written as a document, in one step. */
class SortingListTest {
    private val year = listOf(
        Activity("a1", "2026-04-16", "Awareness programme", Activity.HELD, title = "Dheenee heyluntherikan"),
        Activity("a2", "2026-07-31", "Awareness programme", Activity.HELD, title = "Awareness Camp 1 2026", series = "Awareness camps 2026"),
        Activity("a3", "2026-10-10", "Awareness programme", Activity.HELD, title = "Awareness Camp 2 2026", series = "Awareness camps 2026"),
        Activity("a4", "2026-10-07", "Meeting", Activity.ATTENDED, title = "ACC stakeholder session"),
        Activity("a5", "2026-10-07", "Meeting", Activity.HELD, title = "Awareness trip 3 2026 discussion meeting"),
        Activity("a6", "2026-01-04", "Other", Activity.HELD, title = "Accessibility"))

    @Test
    fun eachLineFindsItsActivity_byDateAndTitle() {
        val r = SortingList.read("""
            BVISM 2026 sorting
            Education
            2026-04-16, Religious awareness sessions in Ramadan
            Awareness:
            • 31/07/2026 Awareness camp 1
            2026-10-07 – Awareness trip 3 discussion meeting
            Advocacy
            2026-10-07, ACC strategic communications plan stakeholder session
            2026-05-05, Nothing that day
            Leave out
            2026-01-04, Accessibility
        """.trimIndent(), year)
        assertEquals(listOf("Education", "Awareness", "Advocacy", "Leave out"), r.groups.map { it.name })
        assertEquals(listOf("a:a1"), r.groups[0].items)
        // An activity of a series brings its series; two on one day are told apart by their titles.
        assertEquals(listOf("s:awareness camps 2026", "a:a5"), r.groups[1].items)
        assertEquals(listOf("a:a4"), r.groups[2].items)
        assertEquals(listOf("2026-05-05, Nothing that day"), r.notFound)
        // Five lines matched; with the whole series they are six activities; nothing is in two groups.
        assertEquals(5, r.lines)
        assertEquals(6, r.activities)
        assertEquals(emptyMap<String, String>(), r.twice)
        val c = SortingList.applied(r, SectionChoices())
        assertEquals(listOf("Education", "Awareness", "Advocacy"), c.categories.map { it.name })
        assertTrue(c.isLeftOut("a:a6"))
        assertEquals("Awareness", c.categoryOf("s:awareness camps 2026")?.name)
        // A group already there is that category, not a second one.
        assertEquals(3, SortingList.applied(r, c).categories.size)
    }

    /** A series written under two groups goes under the last, and the check says so (reviewer, 2026-12-28: 48 and 47). */
    @Test
    fun aSeriesUnderTwoGroupsIsSaid() {
        val r = SortingList.read("Rights\n2026-07-31, Awareness Camp 1\nAwareness\n2026-10-10, Awareness Camp 2", year)
        assertEquals(2, r.lines)
        assertEquals(mapOf("s:awareness camps 2026" to "Awareness"), r.twice)
        assertEquals("Awareness camps 2026", SortingList.nameOf("s:awareness camps 2026", year))
    }
}
