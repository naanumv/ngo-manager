package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.GroupBy
import mv.mns.ngo.data.ReportBuilder
import mv.mns.ngo.ui.activities.ReportScreen
import mv.mns.ngo.ui.activities.draftFor
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The activities report: choosing activities, grouping them several ways, and leaving some out. */
@RunWith(RobolectricTestRunner::class)
class ReportTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val year = "2026"
    private val talk = Activity("t1", "$year-01-04", "@other", Activity.HELD, title = "Accessibility")
    private val ec1 = Activity("e1", "$year-01-14", "@meeting", Activity.ATTENDED, title = "Discussion", partners = listOf("Election Commission"))
    private val undp1 = Activity("u1", "$year-01-26", "@meeting", Activity.ATTENDED, title = "Consultation", partners = listOf("UNDP"))
    private val undp2 = Activity("u2", "$year-04-15", "@other", Activity.TOOK_PART, title = "Accessibility audit", partners = listOf("undp"))
    private val ours = Activity("m1", "$year-02-12", "@meeting", Activity.HELD, title = "Committee")
    private val all = listOf(talk, ec1, undp1, undp2, ours)

    private fun ids(by: GroupBy) = ReportBuilder.groups(all, by).map { g -> g.activities.map { it.id } }

    @Test
    fun eachActivityIsInExactlyOnePart_howeverTheyAreGrouped() {
        assertEquals(listOf(listOf("t1"), listOf("e1", "u1"), listOf("m1"), listOf("u2")), ids(GroupBy.KindAndInvolvement))
        assertEquals(listOf(listOf("t1", "u2"), listOf("e1", "u1", "m1")), ids(GroupBy.Kind))
        assertEquals(listOf(listOf("t1", "m1"), listOf("e1", "u1"), listOf("u2")), ids(GroupBy.Involvement))
        // "UNDP" and "undp" are one partner, named as first written; no partner is a part of its own.
        val byPartner = ReportBuilder.groups(all, GroupBy.Partner)
        assertEquals(listOf(listOf("t1", "m1"), listOf("e1"), listOf("u1", "u2")), byPartner.map { g -> g.activities.map { it.id } })
        assertEquals(listOf("", "Election Commission", "UNDP"), byPartner.map { it.label })
        assertEquals(listOf(listOf("t1", "e1", "u1"), listOf("m1"), listOf("u2")), ids(GroupBy.Month))
        assertEquals(5, ids(GroupBy.None).size)
        for (by in GroupBy.entries) assertEquals(all.map { it.id }.sorted(), ids(by).flatten().sorted())
    }

    @Test
    fun activitiesCanBeChosenByPartner_includingThoseWithNone() {
        val kinds = all.map { it.kind }.toSet()
        fun chosen(vararg partners: String) =
            ReportBuilder.select(all, "$year-01-01", "$year-12-31", kinds, Activity.INVOLVEMENTS.toSet(), partners.toSet()).map { it.id }
        assertEquals(listOf("u1", "u2"), chosen("undp"))
        assertEquals(listOf("t1", "m1"), chosen(ReportBuilder.NO_PARTNER))
        assertEquals(5, chosen().size)
        assertEquals(listOf("Election Commission", "UNDP", ReportBuilder.NO_PARTNER), ReportBuilder.partnerChoices(all))
    }

    @Test
    fun partsThatMixKindsAreWordedByWhatTheyHold() {
        var held = ""
        var undp = ""
        compose.setContent {
            NgoTheme {
                held = draftFor(ReportBuilder.groups(all, GroupBy.Involvement).first())
                undp = draftFor(ReportBuilder.groups(all, GroupBy.Partner).last())
            }
        }
        compose.waitForIdle()
        assertEquals("Held 1 other activity and 1 meeting.", held)
        assertEquals("With UNDP: attended 1 meeting and took part in 1 other activity.", undp)
    }

    @Test
    fun leavingAnActivityOutStays_whenTheGroupingChanges() {
        compose.setContent { NgoTheme { ReportScreen(all, emptyList(), "BVISM", onBack = {}) } }
        assertTrue(compose.classicRows().toString(), "The report has 4 parts" in compose.classicRows())
        compose.tapRow("We attended: 2 meetings")
        compose.tickInDropDown("Activities in the report", "Consultation, " + mv.mns.ngo.ui.Dates.shown(undp1.date))
        compose.onNode(hasText("Back to the report") and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(compose.classicRows().toString(), compose.classicRows().any { it.startsWith("We attended: 2 meetings. 1 of 2 activities in the report.") })
        compose.chooseFromRow("Group by", "Partner (the first one named)")
        assertTrue(compose.classicRows().toString(), compose.classicRows().any { it.startsWith("UNDP: 2 activities. 1 of 2 activities in the report.") })
    }
}
