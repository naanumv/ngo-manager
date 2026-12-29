package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.data.NotifyRules
import mv.mns.ngo.data.NotifyRules.Choices
import mv.mns.ngo.data.NotifyRules.How
import mv.mns.ngo.data.NotifyRules.Part
import mv.mns.ngo.ui.home.HomeArrangePage
import mv.mns.ngo.data.OrgHome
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
        compose.setContent { NgoTheme { NotificationChoicesPage(NotifyRules.Roles(approvesMoney = true), onBack = {}) } }
        assertTrue(compose.classicRows().first().startsWith("These always come"))
        // Only what can reach them: no class or task choices for someone in no class and without tasks.
        assertFalse(compose.classicRows().any { it.startsWith("Requests to be excused") || it.startsWith("Classes") })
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
        assertEquals(listOf("groups", "members", "finance"), HomeLayout.view(tools, OrgHome()).shown.map { it.id })
        compose.tapRow("Show Finance on Home")
        assertEquals(listOf("groups", "members"), HomeLayout.view(tools, OrgHome()).shown.map { it.id })
        // At the top, a tool has no "Move up".
        assertFalse(compose.classicRows().contains("Move Committees and teams up"))
    }

    /** Owner, 2026-12-28: until a person arranges Home, it is the organisation's order, the first few of their tools. */
    @Test
    fun homeFollowsTheOrganisationsOrder_onlyTheToolsOneMayUse_theFirstFew() {
        val org = OrgHome(order = listOf("finance", "people", "groups"), shown = 2)
        val v = HomeLayout.view(tools, org, order = emptyList(), hidden = emptySet(), seen = emptySet())
        // "people" is not one of this person's tools: left out, not a gap.
        assertEquals(listOf("finance", "groups"), v.shown.map { it.id })
        assertEquals(1, v.more)
        assertEquals(listOf("finance", "groups", "members"), HomeLayout.view(tools, org.copy(shown = OrgHome.ALL), emptyList(), emptySet(), emptySet()).shown.map { it.id })
    }

    /** Owner, 2026-12-28: a tool given after arranging Home is offered, not put there. */
    @Test
    fun aNewToolIsOfferedNotPushedOntoAnArrangedHome() {
        val v = HomeLayout.view(tools, OrgHome(), order = listOf("groups", "members"), hidden = emptySet(), seen = setOf("groups", "members"))
        assertEquals(listOf("groups", "members"), v.shown.map { it.id })
        assertEquals(listOf("finance"), v.fresh.map { it.id })
        // An arrangement from before anything was noted as seen: every tool there is counts as known.
        assertEquals(emptyList<String>(), HomeLayout.view(tools, OrgHome(), order = listOf("groups"), hidden = emptySet(), seen = emptySet()).fresh.map { it.id })
        // Left off Home: no longer offered.
        assertEquals(emptyList<String>(), HomeLayout.view(tools, OrgHome(), listOf("groups", "members"), setOf("finance"), setOf("groups", "members", "finance")).fresh)
    }

    @Test
    fun aToolNotArrangedYetKeepsTheAppsOrder_afterTheArrangedOnes() {
        assertEquals(listOf("c", "a", "b", "d"), HomeLayout.arranged(listOf("a", "b", "c", "d"), order = listOf("c", "a", "gone")))
        assertEquals(listOf("b", "a", "c"), HomeLayout.movedUp(listOf("a", "b", "c"), "b"))
        assertEquals(listOf("a", "b"), HomeLayout.movedUp(listOf("a", "b"), "a"))
    }

    /** Owner, 2026-12-30: once the organisation saves Home for everyone, an arrangement made before gives way to it, once. */
    @Test
    fun homeForEveryoneIsFollowedOnceAfterItIsSaved() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        HomeLayout.useFor(context, "member", "org_follow")
        HomeLayout.setShown(context, "finance", false)
        assertTrue(HomeLayout.arrangedByPerson)
        HomeLayout.follow(context, OrgHome(listOf("groups"), shown = 4, savedAt = 1000))
        assertFalse(HomeLayout.arrangedByPerson)
        // Their own arrangement afterwards stays theirs until the organisation saves again.
        HomeLayout.setShown(context, "groups", false)
        HomeLayout.follow(context, OrgHome(listOf("groups"), shown = 4, savedAt = 1000))
        assertTrue(HomeLayout.arrangedByPerson)
        HomeLayout.follow(context, OrgHome(listOf("groups"), shown = 4, savedAt = 2000))
        assertFalse(HomeLayout.arrangedByPerson)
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

    @Test
    fun theChoicesOfferOnlyWhatCanReachThisPerson() {
        // Owner, 2026-12-26: an organisation's own account, in no group or class and recording nothing, has nothing to turn off.
        assertEquals(emptySet<NotifyRules.Part>(), NotifyRules.receivable(NotifyRules.Roles()))
        // A student: their own work and marks only.
        assertEquals(setOf(NotifyRules.Part.CLASS_MINE), NotifyRules.receivable(NotifyRules.Roles(studies = true)))
        // A class manager hears requests to be excused, and may turn them off apart from attendance reminders.
        assertEquals(setOf(NotifyRules.Part.CLASS_EXCUSES, NotifyRules.Part.CLASS_ATTENDANCE),
            NotifyRules.receivable(NotifyRules.Roles(teachesOrKeeps = true, marksOrKeeps = true)))
        assertEquals(setOf(NotifyRules.Part.MONEY_WAITING, NotifyRules.Part.MONEY_ANSWERS),
            NotifyRules.receivable(NotifyRules.Roles(approvesMoney = true, recordsOrAsksMoney = true)))
        // Each kind of class notification belongs to exactly one part, as the helper server sends them.
        listOf("class_work", "class_marks", "class_due", "class_excuse_answered").forEach { assertEquals(NotifyRules.Part.CLASS_MINE, NotifyRules.partOf(it)) }
        assertEquals(NotifyRules.Part.CLASS_EXCUSES, NotifyRules.partOf("class_excuse_asked"))
        listOf("class_unmarked", "teachers_unmarked", "class_behind", "class_approval").forEach { assertEquals(NotifyRules.Part.CLASS_ATTENDANCE, NotifyRules.partOf(it)) }
        // Turned off: requests to be excused stop; a class cancelled still comes.
        val off = NotifyRules.Choices(off = setOf(NotifyRules.Part.CLASS_EXCUSES))
        assertEquals(NotifyRules.How.NOT_SHOWN, NotifyRules.how("class_excuse_asked", "", true, off, "10:00", "2026-12-26"))
        assertEquals(NotifyRules.How.LOUD, NotifyRules.how("class_changed", "", true, off, "10:00", "2026-12-26"))
    }

    @Test
    fun classesTurnedOffBeforeStayOffInEachOfTheirParts() {
        val context = compose.activity
        context.getSharedPreferences("notify", android.content.Context.MODE_PRIVATE).edit().putStringSet("off", setOf("CLASSES", "TASKS")).commit()
        assertEquals(setOf(NotifyRules.Part.CLASS_MINE, NotifyRules.Part.CLASS_EXCUSES, NotifyRules.Part.CLASS_ATTENDANCE, NotifyRules.Part.TASKS),
            mv.mns.ngo.NotifyChoices.load(context).off)
    }
}
