package mv.mns.ngo

import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivitySort
import mv.mns.ngo.data.SectionChoices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Activities joined into one point of the report, offered joins, and the report's new choices kept (owner, 2026-11-16). */
class ReportPointsTest {
    private fun a(id: String, date: String, title: String, series: String = "") =
        Activity(id, date, "@meeting", Activity.ATTENDED, title = title, series = series)

    private val items = ActivitySort.items(listOf(
        a("1", "2026-02-04", "Launch of NAPDI"),
        a("2", "2026-05-21", "NAPDI orientation"),
        a("3", "2026-06-14", "NAPDI technical committee"),
        a("4", "2026-03-02", "Concern raising"),
        a("5", "2026-04-07", "UNSDCF workshop"),
        a("6", "2026-07-13", "Eye health")))

    @Test
    fun joining_andTakingApart_onlyTheReportChanges() {
        val c = SectionChoices().joinedAsPoint(" NAPDI ", listOf("a:1", "a:2"))
        assertEquals("NAPDI", c.pointOf("a:1"))
        // Joining again under the same name replaces what it holds.
        val again = c.joinedAsPoint("napdi", listOf("a:2", "a:3"))
        assertNull(again.pointOf("a:1"))
        assertEquals(setOf("a:2", "a:3"), again.points.keys)
        assertEquals(emptyMap<String, String>(), again.pointApart("NAPDI").points)
    }

    @Test
    fun aShortNameInCapitalsSharedByTwoOrMore_isOffered_notOneUsedByMost() {
        val offered = ActivitySort.pointSuggestions(items, SectionChoices())
        assertEquals(listOf("NAPDI" to listOf("a:1", "a:2", "a:3")), offered)
        // Already joined: not offered again.
        assertEquals(emptyList<Pair<String, List<String>>>(),
            ActivitySort.pointSuggestions(items, SectionChoices().joinedAsPoint("NAPDI", listOf("a:1", "a:2", "a:3"))))
    }

    @Test
    fun points_fullList_andCounts_areKept_andJoinedWhenTwoSortAtOnce() {
        val c = SectionChoices(fullList = SectionChoices.LIST_BY_MONTH, counts = true).joinedAsPoint("NAPDI", listOf("a:1", "a:2"))
        assertEquals(c, SectionChoices.read(SectionChoices.write(c)))
        val base = SectionChoices()
        val ali = base.joinedAsPoint("NAPDI", listOf("a:1", "a:2"))
        val mariyam = base.copy(fullList = SectionChoices.LIST_BY_CATEGORY)
        val saved = SectionChoices.merge(base, mariyam, theirs = ali)
        assertEquals("NAPDI", saved.pointOf("a:2"))
        assertEquals(SectionChoices.LIST_BY_CATEGORY, saved.fullList)
    }
}
