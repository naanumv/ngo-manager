package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.data.Attendance.Stint
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.ui.meetings.GroupAttendancePage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A group's attendance page as its leaders and its members meet it (owner, 2026-11-11). */
@RunWith(RobolectricTestRunner::class)
class AttendanceScreensTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val year = mv.mns.ngo.data.Conditions.today().take(4)
    private val stints = listOf(Stint("m:ali", "Ali"), Stint("m:aminath", "Aminath"))
    private val meetings = (1..4).map { i ->
        Meeting("$i", "$year-0$i-10", held = true, present = if (i == 1) listOf("m:ali", "m:aminath") else listOf("m:aminath"),
            apologies = if (i == 2) listOf("m:ali") else emptyList())
    }

    private fun show(seesAll: Boolean) = compose.setContent {
        NgoTheme { GroupAttendancePage("Executive committee", meetings, stints, setOf("m:ali"), "Ali", seesAll, onBack = {}) }
    }

    @Test
    fun leadersSeeWhatStandsOutFirst_thenEachPerson() {
        show(seesAll = true)
        val rows = compose.classicRows()
        assertTrue(rows.contains("Present most: Aminath, at 4 of 4."))
        assertTrue(rows.contains("Ali has not been at the last 3 meetings."))
        assertTrue(rows.contains("Each person (2)"))
        // Each meeting's turnout only when opened.
        assertFalse(rows.any { it.endsWith("2 of 2 present (100%)") })
        compose.tapRow("Show each meeting")
        assertTrue(compose.classicRows().any { it.endsWith("2 of 2 present (100%)") })
        // The entry reads as one: the name, then its line.
        compose.tapRow("Ali. Present at")
        val person = compose.classicRows()
        assertTrue(person.toString(), person.contains("Present at 1 of 4 meetings (25%). Apologies for 1, absent without notice from 2."))
        compose.tapRow("Back to attendance")
        assertTrue(compose.classicRows().contains("Each person (2)"))
    }

    @Test
    fun aMemberSeesOnlyTheirOwn() {
        show(seesAll = false)
        val rows = compose.classicRows()
        assertTrue(rows.contains("Your attendance"))
        assertTrue(rows.contains("Present at 1 of 4 meetings (25%). Apologies for 1, absent without notice from 2."))
        assertFalse(rows.any { it.startsWith("Present most") || it.startsWith("Aminath") })
    }
}
