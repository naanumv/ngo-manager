package mv.mns.ngo

import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.tileColumns
import mv.mns.ngo.ui.tileRows
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeTilesTest {
    @Test
    fun everyToolHasItsPlace_oneRowPerLine() {
        // Owner, 2026-12-20: in one tall row, a screen reader passed by the last tools (People with access, History).
        val tools = (1..13).map { ClassicRow.Tile("t$it", "Tool $it", 0, 0) {} }
        val rows = tileRows("tiles", tools, 3)
        assertEquals(5, rows.size)
        assertEquals(tools.map { it.id }, rows.flatMap { r -> r.tiles.map { it.id } })
        assertEquals(listOf("t13"), rows.last().tiles.map { it.id })
        assertEquals(3, rows.last().columns)
    }

    @get:org.junit.Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun tilesInALine_areEquallyTall() {
        // Reviewer, 2026-12-21: "Committees and teams" on two lines made its tile taller than the others in the line.
        val person = mv.mns.ngo.auth.SignedInPerson("x@bvism.mv", "Naanu", emailConfirmed = true)
        val m = mv.mns.ngo.data.Membership("org", "BVISM", owner = true, status = mv.mns.ngo.data.Membership.Status.Open)
        compose.setContent { mv.mns.ngo.ui.theme.NgoTheme { mv.mns.ngo.ui.home.OrganisationHomeScreen(person, m, tools = listOf(
            mv.mns.ngo.ui.home.HomeTool("members", R.string.members_heading, R.string.access_entry_detail) {},
            mv.mns.ngo.ui.home.HomeTool("groups", R.string.groups_heading, R.string.access_entry_detail) {},
            mv.mns.ngo.ui.home.HomeTool("classes", R.string.classes_heading, R.string.access_entry_detail) {})) } }
        val list = compose.classicList()
        val line = (0 until list.adapter.count).map { list.adapter.getView(it, null, list) }.first { tilesIn(it).isNotEmpty() }
        line.measure(android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED))
        val heights = tilesIn(line).map { it.measuredHeight }
        assertEquals(heights.toString(), 1, heights.distinct().size)
    }

    @Test
    fun toolDescriptions_saidOnlyWhenChosen() {
        // Reviewer, 2026-12-21: short announcements by default; each tool's description for those who choose it.
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val person = mv.mns.ngo.auth.SignedInPerson("x@bvism.mv", "Naanu", emailConfirmed = true)
        val m = mv.mns.ngo.data.Membership("org", "BVISM", owner = true, status = mv.mns.ngo.data.Membership.Status.Open)
        val tools = listOf(mv.mns.ngo.ui.home.HomeTool("classes", R.string.classes_heading, R.string.classes_entry_detail) {})
        compose.setContent { mv.mns.ngo.ui.theme.NgoTheme { mv.mns.ngo.ui.home.OrganisationHomeScreen(person, m, tools = tools) } }
        fun said(): String {
            compose.waitForIdle()
            val list = compose.classicList()
            val line = (0 until list.adapter.count).map { list.adapter.getView(it, null, list) }.first { tilesIn(it).isNotEmpty() }
            return tilesIn(line).single().contentDescription.toString()
        }
        assertEquals("Classes", said())
        try {
            compose.runOnUiThread { mv.mns.ngo.ui.Display.setToolDetails(context, true) }
            assertEquals("Classes, Teaching and learning: attendance, marks and results", said())
        } finally { compose.runOnUiThread { mv.mns.ngo.ui.Display.setToolDetails(context, false) } }
    }

    @Test
    fun aLineNotFull_isAsTallAsAFullOne() {
        // Owner, 2026-12-20: Home's last line of tools (People with access, Activity history) was not there at all.
        val person = mv.mns.ngo.auth.SignedInPerson("x@bvism.mv", "Naanu", emailConfirmed = true)
        val m = mv.mns.ngo.data.Membership("org", "BVISM", owner = true, status = mv.mns.ngo.data.Membership.Status.Open)
        val ids = listOf("notices", "notes", "groups", "activities", "people", "classes", "finance", "reports", "policies", "access", "history")
        compose.setContent { mv.mns.ngo.ui.theme.NgoTheme { mv.mns.ngo.ui.home.OrganisationHomeScreen(person, m,
            tools = ids.map { mv.mns.ngo.ui.home.HomeTool(it, R.string.access_heading, R.string.access_entry_detail) {} }) } }
        val list = compose.classicList()
        val tileRows = (0 until list.adapter.count).map { list.adapter.getView(it, null, list) }.filter { tilesIn(it).isNotEmpty() }
        assertEquals(ids.size, tileRows.sumOf { tilesIn(it).size })
        val heights = tileRows.map { v ->
            v.measure(android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED))
            v.measuredHeight
        }
        assertEquals(heights.toString(), heights.first(), heights.last())
    }

    @Test
    fun columnsFollowTheWidthAndTheTextSize() {
        assertEquals(3, tileColumns(390f, 1f))
        assertEquals(2, tileColumns(390f, 1.3f))
        // From 1.75 times the normal size, one tile a line.
        assertEquals(1, tileColumns(390f, 1.8f))
        assertEquals(4, tileColumns(1200f, 1f))
    }

    @org.junit.Test
    fun meetingsLiveAndClassesOnAreTogetherFirstEachWithItsJoinButton() {
        // Owner, 2026-12-28: several at once, professionally: one "On now" part right after one's name, saying how many,
        // each live meeting opening its page and joined online in one tap; what waits comes after.
        val person = mv.mns.ngo.auth.SignedInPerson("x@bvism.mv", "Naanu", emailConfirmed = true)
        val m = mv.mns.ngo.data.Membership("org", "BVISM", owner = true, status = mv.mns.ngo.data.Membership.Status.Open)
        var opened = ""
        compose.setContent { mv.mns.ngo.ui.theme.NgoTheme { mv.mns.ngo.ui.home.OrganisationHomeScreen(person, m, tools = emptyList(),
            liveNow = listOf(
                mv.mns.ngo.ui.home.HomeLink("live_1", "Executive committee", "Started at 20:30", join = "https://meet.google.com/abc-defg-hij") { opened = "live_1" },
                mv.mns.ngo.ui.home.HomeLink("live_2", "Education committee", "Started at 20:45") { opened = "live_2" }),
            classesNow = { listOf(ClassicRow.Item("on-c1", "Braille class", "Until 21:30", "Open")) },
            waiting = listOf(mv.mns.ngo.ui.home.HomeWaiting("waiting:x", "1 meeting to add to Activities", "Sent from committee meetings") {})) } }
        val rows = compose.classicRows()
        val now = rows.indexOf("On now: 3 at the same time")
        // Right after one's name and the notifications offer.
        org.junit.Assert.assertTrue(rows.toString(), now in 1..3)
        assertEquals(listOf("Executive committee", "Join on Google Meet", "Education committee", "Braille class"),
            rows.subList(now + 1, now + 5).map { it.substringBefore(".") })
        org.junit.Assert.assertTrue(rows.indexOf("Needs you today") > now + 4)
        compose.tapRow("Education committee")
        assertEquals("live_2", opened)
    }
}
