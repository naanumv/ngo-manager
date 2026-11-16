package mv.mns.ngo

import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivityImport
import mv.mns.ngo.data.ActivityRules
import mv.mns.ngo.data.ImportProblem
import mv.mns.ngo.data.ReachInput
import mv.mns.ngo.data.Reached
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** People reached by an activity, as a number (owner, 2026-11-16): easy to type, never adding up wrong. */
class PeopleReachedTest {

    @Test
    fun nothingTypedIsNoCount_andATotalAlone_orGroupsAlone() {
        assertEquals(ReachInput.Read.Fine(null), ReachInput.read("", false, emptyList()))
        assertEquals(ReachInput.Read.Fine(Reached(200, estimate = true)), ReachInput.read("200", true, emptyList()))
        // Groups without a total: the total is them added up.
        val groups = ReachInput.read("", false, listOf("Women" to "30", "Men" to "", "Children" to "20")) as ReachInput.Read.Fine
        assertEquals(listOf("Women" to 30, "Children" to 20), groups.reached!!.parts)
        assertEquals(50, groups.reached!!.people)
    }

    @Test
    fun groupsMoreThanTheTotal_orNotANumber_areRefused() {
        assertEquals(R.string.activity_reach_error_more,
            (ReachInput.read("40", false, listOf("Women" to "30", "Men" to "20")) as ReachInput.Read.Problem).message)
        val wrong = ReachInput.read("40", false, listOf("Women" to "3o")) as ReachInput.Read.Problem
        assertEquals(R.string.activity_reach_error_number to "Women", wrong.message to wrong.group)
        // Groups less than the total are fine: not everyone is in a group.
        assertTrue(ReachInput.read("40", false, listOf("Women" to "10")) is ReachInput.Read.Fine)
    }

    @Test
    fun storedAndReadBack_andOldActivitiesHaveNone() {
        val r = Reached(220, true, listOf("Women" to 120, "Men" to 90))
        assertEquals(r, Reached.read(Reached.write(r)))
        assertNull(Reached.read(null))
        assertNull(Reached.read(Reached.write(Reached(0))))
    }

    @Test
    fun aFileSaysItPlainly_andReadsTheWaysPeopleWriteIt() {
        assertEquals(Reached(200, true), ActivityImport.reachedOf("200+", ""))
        assertEquals(Reached(1200, false), ActivityImport.reachedOf("1,200", ""))
        assertEquals(Reached(0, false, listOf("Women" to 12, "Persons with visual impairment" to 5)),
            ActivityImport.reachedOf("", "Women 12; Persons with visual impairment 5"))
        assertNull(ActivityImport.reachedOf("", ""))
        assertTrue(ActivityImport.reachedOf("many", "") is ImportProblem)
        assertTrue(ActivityImport.reachedOf("", "Women") is ImportProblem)
    }

    @Test
    fun theYearsTotalCountsEachActivityOnce() {
        val a = Activity("a", "2026-07-31", "@awareness", Activity.HELD, reached = Reached(200, true))
        val b = Activity("b", "2026-10-10", "@awareness", Activity.HELD, reached = Reached(0, parts = listOf("Women" to 20)))
        assertEquals(220 to true, ReachInput.total(listOf(a, b, Activity("c", "2026-01-01", "@meeting", Activity.HELD))))
    }

    @Test
    fun theNextOfASeriesStartsFromTheLastOne() {
        val first = Activity("1", "2026-05-31", "@meeting", Activity.ATTENDED, series = "Awareness camps 2026")
        val second = Activity("2", "2026-06-25", "@meeting", Activity.HELD, series = "awareness camps 2026")
        assertEquals("2", ActivityRules.lastInSeries(listOf(second, first), "Awareness Camps 2026")?.id)
        assertNull(ActivityRules.lastInSeries(listOf(first), "NAPDI"))
    }
}
