package mv.mns.ngo

import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivityFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The activities list's filter (owner, 2026-11-16): each condition narrows the list, "" means any. */
class ActivityFilterTest {
    private val camp = Activity("a1", "2026-07-31", "@awareness", Activity.HELD, series = "Awareness camps 2026")
    private val napdi = Activity("a2", "2026-02-04", "@event", Activity.ATTENDED, partners = listOf("Ministry of Social and Family Development"), series = "NAPDI")
    private val undp = Activity("a3", "2025-07-13", "@meeting", Activity.ATTENDED, partners = listOf("UNDP", "Information Commissioner's Office"))
    private val all = listOf(camp, napdi, undp)

    @Test
    fun noConditionShowsEverything() {
        assertTrue(ActivityFilter().isEmpty)
        assertEquals(all, ActivityFilter().apply(all))
    }

    @Test
    fun eachConditionNarrowsTheList() {
        assertEquals(listOf(camp, napdi), ActivityFilter(year = "2026").apply(all))
        // A month without a year: that month in every year.
        assertEquals(listOf(camp, undp), ActivityFilter(month = "07").apply(all))
        assertEquals(listOf(camp), ActivityFilter(year = "2026", month = "07").apply(all))
        assertEquals(listOf(undp), ActivityFilter(kind = "@meeting").apply(all))
        assertEquals(listOf(napdi, undp), ActivityFilter(involvement = Activity.ATTENDED).apply(all))
        // Partners and series by name, whatever the capitals.
        assertEquals(listOf(undp), ActivityFilter(partner = "undp").apply(all))
        assertEquals(listOf(napdi), ActivityFilter(series = "napdi").apply(all))
        assertEquals(emptyList<Activity>(), ActivityFilter(year = "2025", series = "NAPDI").apply(all))
    }

    @Test
    fun partnersAndSeriesAreOfferedOnceEach_inOrder() {
        val again = undp.copy(id = "a4", partners = listOf("undp"))
        assertEquals(listOf("Information Commissioner's Office", "Ministry of Social and Family Development", "UNDP"),
            ActivityFilter.partnersIn(all + again))
        assertEquals(listOf("Awareness camps 2026", "NAPDI"), ActivityFilter.seriesIn(all))
    }
}
