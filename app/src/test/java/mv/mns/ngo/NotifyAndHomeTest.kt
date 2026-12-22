package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.data.NotifyRules
import mv.mns.ngo.data.NotifyRules.Choices
import mv.mns.ngo.data.NotifyRules.How
import mv.mns.ngo.data.NotifyRules.Part
import mv.mns.ngo.ui.home.HomeArrangePage
import mv.mns.ngo.ui.home.HomeLayout
import mv.mns.ngo.ui.home.HomeTool
import mv.mns.ngo.ui.home.NotificationChoicesPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Each person's own notification choices and Home arrangement (owner, 2026-11-11). */
@RunWith(RobolectricTestRunner::class)
class NotifyAndHomeTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun clean() {
        val context = compose.activity
        HomeLayout.setOrder(context, emptyList())
        listOf("members", "finance", "groups").forEach { HomeLayout.setShown(context, it, true) }
        NotifyChoices.save(context, Choices())
    }

    private val today = "2026-11-11"

    @Test
    fun importantAlertsCannotBeTurnedOff() {
        val allOff = Choices(off = Part.entries.toSet())
        assertEquals(How.LOUD, NotifyRules.how("meeting_announced", "2026-11-20", loud = true, allOff, "12:00", today))
        assertEquals(How.LOUD, NotifyRules.how("meeting_live", "", loud = true, allOff, "12:00", today))
        assertEquals(How.NOT_SHOWN, NotifyRules.how("entry_waiting", "", loud = true, allOff, "12:00", today))
        assertEquals(How.NOT_SHOWN, NotifyRules.how("change_answered", "", loud = false, allOff, "12:00", today))
        // A kind this version does not know is shown as before.
        assertEquals(How.LOUD, NotifyRules.how("something_new", "", loud = true, allOff, "12:00", today))
    }

    @Test
    fun quietHoursHushAllButUrgent_evenPastMidnight() {
        val quiet = Choices(quietOn = true, quietFrom = "22:00", quietTo = "07:00")
        assertEquals(How.QUIET, NotifyRules.how("entry_waiting", "", loud = true, quiet, "23:30", today))
        assertEquals(How.QUIET, NotifyRules.how("meeting_announced", "2026-11-20", loud = true, quiet, "06:59", today))
        assertEquals(How.LOUD, NotifyRules.how("meeting_announced", today, loud = true, quiet, "23:30", today))
        assertEquals(How.LOUD, NotifyRules.how("meeting_live", "", loud = true, quiet, "02:00", today))
        assertEquals(How.LOUD, NotifyRules.how("entry_waiting", "", loud = true, quiet, "07:00", today))
        assertEquals(How.LOUD, NotifyRules.how("entry_waiting", "", loud = true, quiet.copy(quietOn = false), "23:30", today))
        assertTrue(NotifyRules.inQuietHours("13:00", "12:30", "14:00"))
        assertFalse(NotifyRules.inQuietHours("13:00", "13:00", "13:00"))
    }

    @Test
    fun choosingNotificationsIsKeptOnThePhone() {
        compose.setContent { NgoTheme { NotificationChoicesPage(onBack = {}) } }
        assertTrue(compose.classicRows().first().startsWith("These always come"))
        compose.tapRow("Money waiting for your approval")
        assertEquals(setOf(Part.MONEY_WAITING), NotifyChoices.load(compose.activity).off)
        assertFalse(compose.classicRows().any { it.startsWith("From") })
        compose.tapRow("Use quiet hours")
        assertTrue(NotifyChoices.load(compose.activity).quietOn)
        assertTrue(compose.classicRows().any { it.startsWith("From") })
    }

    private val tools = listOf(HomeTool("members", R.string.members_heading, R.string.people_entry_detail) {},
        HomeTool("finance", R.string.finance_heading, R.string.finance_entry_detail) {},
        HomeTool("groups", R.string.groups_heading, R.string.groups_entry_detail) {})

    @Test
    fun homeToolsCanBeHiddenAndMovedUp() {
        compose.setContent { NgoTheme { HomeArrangePage(tools, onBack = {}) } }
        compose.tapRow("Move Committees and teams up")
        compose.tapRow("Move Committees and teams up")
        assertEquals(listOf("groups", "members", "finance"), HomeLayout.apply(tools).map { it.id })
        compose.tapRow("Show Finance on Home")
        assertEquals(listOf("groups", "members"), HomeLayout.apply(tools).map { it.id })
        // At the top, a tool has no "Move up".
        assertFalse(compose.classicRows().contains("Move Committees and teams up"))
    }

    @Test
    fun aToolNotArrangedYetKeepsTheAppsOrder_afterTheArrangedOnes() {
        assertEquals(listOf("c", "a", "b", "d"), HomeLayout.arranged(listOf("a", "b", "c", "d"), order = listOf("c", "a", "gone")))
        assertEquals(listOf("b", "a", "c"), HomeLayout.movedUp(listOf("a", "b", "c"), "b"))
        assertEquals(listOf("a", "b"), HomeLayout.movedUp(listOf("a", "b"), "a"))
    }

    /** Owner, 2026-12-22: Home's arrangement is each person's own, in each organisation. */
    @Test
    fun eachOrganisationKeepsItsOwnHome() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        HomeLayout.useFor(context, "owner", "org_a")
        HomeLayout.setShown(context, "activities", false)
        HomeLayout.useFor(context, "owner", "org_b")
        assertEquals(false, "activities" in HomeLayout.hidden)
        // Another account on the same phone, in the same organisation, has its own (owner, 2026-12-22).
        HomeLayout.useFor(context, "personal", "org_a")
        assertEquals(false, "activities" in HomeLayout.hidden)
        HomeLayout.useFor(context, "owner", "org_a")
        assertEquals(true, "activities" in HomeLayout.hidden)
        HomeLayout.setShown(context, "activities", true)
    }
}
