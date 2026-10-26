package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Position
import mv.mns.ngo.data.Roles
import mv.mns.ngo.ui.access.GroupEditScreen
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Groups (committees, teams): what they give reaches their people, and nobody loses access by surprise. */
@RunWith(RobolectricTestRunner::class)
class GroupsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val report = Group("grp_report", "Report committee", "Writes the annual report", listOf("activities.view", "activities.report"))
    private val treasurer = Position("pos_t", "Treasurer", listOf("people.view"))
    private val ali = AccessEntry("ali@bvism.mv", true, false, listOf("people.list", "people.view"), position = "pos_t", extras = emptyList())
    private val sara = AccessEntry("sara@bvism.mv", true, false, listOf("audit.view"), extras = listOf("audit.view"))
    private val me = AccessEntry("me@bvism.mv", true, false, listOf("access.view", "access.manage"), extras = listOf("access.view", "access.manage"))
    private val boss = AccessEntry("boss@bvism.mv", true, true, emptyList())
    private val everyone = listOf(ali, sara, me, boss)

    private fun putIn(group: Group, vararg emails: String) = everyone.map { if (it.email in emails) it.copy(groups = it.groups + group.id) else it }

    @Test
    fun aGroupGivesItsPeopleItsPermissions_andKeepsTheirOwn() {
        val updates = Roles.updates(everyone, putIn(report, "ali@bvism.mv", "sara@bvism.mv", "me@bvism.mv", "boss@bvism.mv"),
            listOf(treasurer), listOf(treasurer), emptyList(), listOf(report), actorEmail = "me@bvism.mv")
        val byEmail = updates.associateBy { it.email }
        // The position's, the group's and their own, each with what it includes.
        assertEquals(listOf("people.list", "people.view", "activities.view", "activities.report"), byEmail.getValue("ali@bvism.mv").permissions)
        assertEquals(listOf("activities.view", "activities.report", "audit.view"), byEmail.getValue("sara@bvism.mv").permissions)
        assertEquals(listOf("audit.view"), byEmail.getValue("sara@bvism.mv").extras)
        // Nobody changes their own access; an owner keeps everything and is only put in the group.
        assertTrue("me@bvism.mv" !in byEmail)
        assertEquals(listOf("grp_report"), byEmail.getValue("boss@bvism.mv").groups)
        assertEquals(emptyList<String>(), byEmail.getValue("boss@bvism.mv").permissions)
    }

    @Test
    fun removingAGroupKeepsWhatItsPeopleCouldDo_asTheirOwn() {
        val before = putIn(report, "sara@bvism.mv").map { it.withRoles(listOf(treasurer), listOf(report)) }
        val updates = Roles.updates(before, before, listOf(treasurer), listOf(treasurer), listOf(report), emptyList(), actorEmail = "me@bvism.mv")
        val now = updates.single { it.email == "sara@bvism.mv" }
        assertEquals(emptyList<String>(), now.groups)
        assertEquals(setOf("activities.view", "activities.report", "audit.view"), now.permissions.toSet())
        assertEquals(setOf("activities.view", "activities.report", "audit.view"), now.extras.orEmpty().toSet())
    }

    @Test
    fun takingSomeoneOutOfAGroupTakesAwayOnlyWhatTheGroupGave() {
        val before = putIn(report, "sara@bvism.mv").map { it.withRoles(listOf(treasurer), listOf(report)) }
        val after = before.map { if (it.email == "sara@bvism.mv") it.copy(groups = emptyList()) else it }
        val now = Roles.updates(before, after, listOf(treasurer), listOf(treasurer), listOf(report), listOf(report), "me@bvism.mv")
            .single { it.email == "sara@bvism.mv" }
        assertEquals(listOf("audit.view"), now.permissions)
    }

    @Test
    fun aGroupIsMadeWithItsPeopleAndWhatItCanDo() {
        var saved: Pair<Group, Set<String>>? = null
        compose.setContent {
            NgoTheme {
                GroupEditScreen(existing = null, others = listOf(report), members = emptySet(),
                    people = listOf("ali@bvism.mv" to "Ali Hassan, ali@bvism.mv", "sara@bvism.mv" to "sara@bvism.mv"),
                    canChange = true, busy = false, notice = null, onSave = { g, p -> saved = g to p }, onRemove = {}, onCancel = {})
            }
        }
        fun add() = compose.onNode(hasText("Add") and hasClickAction()).performScrollTo().performClick()
        // A name already used is said where it is typed.
        compose.type("Group name", "report committee")
        add()
        assertEquals("There is already a group with this name.", compose.field("Group name").forScreenReaders().error)
        compose.type("Group name", "Volunteers")
        compose.tickInDropDown("People in this group", "Ali Hassan, ali@bvism.mv")
        add()
        assertEquals("Volunteers", saved?.first?.name)
        assertEquals(setOf("ali@bvism.mv"), saved?.second)
    }
}
