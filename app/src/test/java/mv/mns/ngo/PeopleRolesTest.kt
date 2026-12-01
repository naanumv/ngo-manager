package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertCountEquals
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.PeopleRole
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.RolePeople
import mv.mns.ngo.data.RolePerson
import mv.mns.ngo.data.RolesSource
import mv.mns.ngo.ui.access.LocalPeopleRoles
import mv.mns.ngo.ui.access.PermissionChecks
import mv.mns.ngo.ui.people.RoleListScreen
import mv.mns.ngo.ui.people.RolePersonEditScreen
import mv.mns.ngo.ui.people.RolePersonScreen
import mv.mns.ngo.ui.people.RolesSetupScreen
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** People in the organisation's own roles (volunteers, people it serves...), apart from the members register. */
@RunWith(RobolectricTestRunner::class)
class PeopleRolesTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val volunteers = PeopleRole("rvol", "Volunteers")
    private val phone = FormField("fphone", "Phone", FieldType.Phone)
    private val form = MemberForm(listOf(phone))

    /** The names of the text fields on screen (a member's name is not one: it is changed in Members). */
    private fun fieldNames(): List<String> {
        compose.waitForIdle()
        fun find(v: android.view.View): List<android.widget.EditText> = when (v) {
            is android.widget.EditText -> listOf(v)
            is android.view.ViewGroup -> (0 until v.childCount).flatMap { find(v.getChildAt(it)) }
            else -> emptyList()
        }
        return find(compose.activity.window.decorView).map { it.hint.toString() }
    }

    /** Presses a button; one in a page's fixed top part is not inside the scrolling part. */
    private fun tap(text: String) {
        val node = compose.onNode(hasText(text) and hasClickAction())
        runCatching { node.performScrollTo() }
        node.performClick()
    }

    @Test
    fun aRolesPermissionsAreNamedByItsPermanentId_soRenamingKeepsWhoMaySeeIt() {
        assertEquals("people.role.rvol.view", volunteers.viewPermission)
        assertEquals("people.role.rvol.edit", volunteers.copy(name = "Helpers").editPermission)
        assertEquals("rvol" to true, PeopleRole.ofPermission("people.role.rvol.edit"))
        assertEquals("rvol" to false, PeopleRole.ofPermission("people.role.rvol.view"))
        assertNull(PeopleRole.ofPermission("people.view"))
        // A new id is letters and digits only, as permission names and paths need.
        assert(Regex("r[a-z0-9]{10}").matches(PeopleRole.newId()))
    }

    @Test
    fun aRoleNeedsAName_thatNoOtherRoleHas() {
        val roles = listOf(volunteers, PeopleRole("rdon", "Donors"))
        assertEquals(R.string.roles_name_missing, PeopleRole.nameProblem("  ", roles, null))
        assertEquals(R.string.roles_name_taken, PeopleRole.nameProblem(" volunteers ", roles, null))
        // Keeping its own name while renaming is fine.
        assertNull(PeopleRole.nameProblem("Volunteers", roles, "rvol"))
        assertNull(PeopleRole.nameProblem("People we help", roles, null))
    }

    @Test
    fun theHistorySaysWhichRolesWereAddedRenamedOrTurnedOff() {
        val before = listOf(volunteers, PeopleRole("rdon", "Donors"))
        val after = listOf(volunteers.copy(name = "Helpers"), PeopleRole("rdon", "Donors", on = false), PeopleRole("rnew", "People we help"))
        assertEquals(listOf("@role_renamed:Volunteers>Helpers", "@role_off:Donors", "@role_added:People we help"), RolesSource.roleChanges(before, after))
    }

    @Test
    fun rolesAreReadAsSaved_andARoleIsInUseUnlessTurnedOff() {
        val stored = listOf(mapOf("id" to "rvol", "name" to "Volunteers"), mapOf("id" to "rdon", "name" to "Donors", "on" to false), mapOf("name" to "no id"))
        assertEquals(listOf(volunteers, PeopleRole("rdon", "Donors", on = false)), RolesSource.rolesOf(stored))
    }

    @Test
    fun aRolesListShowsCurrentPeopleFirst_eachPartByName() {
        val list = listOf(RolePerson("1", "zahir"), RolePerson("2", "Ali", current = false), RolePerson("3", "Aisha"))
        assertEquals(listOf("Aisha", "zahir", "Ali"), RolePeople.sorted(list).map { it.name })
        assertEquals(listOf("Ali"), RolePeople.matching(list, " al ").map { it.name })
    }

    @Test
    fun eachRoleHasItsOwnPermissionsWithTheMembers_andChangingIncludesSeeing() {
        val chosen = mutableStateOf(emptyList<String>())
        compose.setContent {
            CompositionLocalProvider(LocalPeopleRoles provides listOf(volunteers, PeopleRole("rold", "Old role", on = false))) {
                NgoTheme { mv.mns.ngo.ui.Page { PermissionChecks(chosen.value, enabled = true) { chosen.value = it } } }
            }
        }
        tap("Members")
        compose.onNode(hasText("Add and change Volunteers") and isToggleable()).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(listOf("people.role.rvol.edit"), chosen.value)
        compose.onNode(hasText("See Volunteers") and isToggleable()).assertIsOn().assertIsNotEnabled()
        compose.onAllNodesWithText("Included in: Add and change Volunteers").assertCountEquals(1)
        // A role turned off is not offered (unless someone still has its permission).
        compose.onAllNodesWithText("See Old role").assertCountEquals(0)
    }

    @Test
    fun addingSomeone_asksTheirNameAndTheRolesQuestions_andStartsToday() {
        var saved: List<Any?>? = null
        compose.setContent {
            NgoTheme {
                RolePersonEditScreen(volunteers, form, existing = null, member = null, busy = false, notice = null, otherNames = listOf("Mariyam"),
                    onSave = { name, current, since, until, answers -> saved = listOf(name, current, since, until, answers) }, onCancel = {})
            }
        }
        compose.onNodeWithText("Add a person to Volunteers").assertExists()
        tap("Add")
        compose.onNodeWithText("Please enter their full name.").assertExists()
        assertNull(saved)
        compose.type("Full name", "Hassan")
        compose.type("Phone", "7771234")
        tap("Add")
        compose.waitForIdle()
        assertEquals(listOf("Hassan", true, Conditions.today(), "", mapOf("fphone" to "7771234")), saved)
    }

    @Test
    fun aMemberAddedToARole_keepsTheirNameFromMembers() {
        var savedName: String? = null
        val member = Person("p1", "Aminath Ali")
        compose.setContent {
            NgoTheme {
                RolePersonEditScreen(volunteers, MemberForm(emptyList()), existing = null, member = member, busy = false, notice = null, otherNames = emptyList(),
                    onSave = { name, _, _, _, _ -> savedName = name }, onCancel = {})
            }
        }
        compose.onNodeWithText("Name: Aminath Ali. A member's name is changed in Members.").assertExists()
        assertEquals(emptyList<String>(), fieldNames())
        tap("Add")
        compose.waitForIdle()
        assertEquals("Aminath Ali", savedName)
    }

    @Test
    fun someoneWhoStops_isKeptWithTheDateTheyStopped() {
        var saved: List<Any?>? = null
        val existing = RolePerson("v1", "Hassan", since = "2026-01-05")
        compose.setContent {
            NgoTheme {
                RolePersonEditScreen(volunteers, form, existing = existing, member = null, busy = false, notice = null, otherNames = emptyList(),
                    onSave = { name, current, since, until, _ -> saved = listOf(name, current, since, until) }, onCancel = {})
            }
        }
        compose.onNode(hasText("Now in Volunteers") and isToggleable()).performScrollTo().performClick()
        tap("Save")
        compose.waitForIdle()
        assertEquals(listOf("Hassan", false, "2026-01-05", Conditions.today()), saved)
    }

    @Test
    fun aRolesList_saysWhoIsInItNowAndWhoStopped_andOffersAddingAMember() {
        val list = listOf(RolePerson("v1", "Hassan"), RolePerson("p1", "Aminath", member = true), RolePerson("v2", "Ali", current = false, until = "2026-06-30"))
        compose.setContent {
            NgoTheme {
                RoleListScreen(volunteers, list, problem = null, canEdit = true, canListMembers = true, notice = null, returnTo = null,
                    onAdd = {}, onAddMember = {}, onOpen = {}, onReload = {}, onBack = {})
            }
        }
        val rows = compose.classicRows()
        assert(compose.classicHeading("Now, 2")) { rows }
        assert(compose.classicHeading("No longer, 1")) { rows }
        assert(rows.any { it.startsWith("Aminath") && it.contains("Also a member") }) { rows }
        assert("Add a member to Volunteers" in rows) { rows }
        compose.onNodeWithText("Add a person").assertExists()
    }

    @Test
    fun seeingARoleWithoutChangingIt_offersNoAdding() {
        compose.setContent {
            NgoTheme {
                RoleListScreen(volunteers, emptyList(), problem = null, canEdit = false, canListMembers = true, notice = null, returnTo = null,
                    onAdd = {}, onAddMember = {}, onOpen = {}, onReload = {}, onBack = {})
            }
        }
        // Said as the page's status, at the top.
        compose.onNodeWithText("Nobody in Volunteers yet.").assertExists()
        val rows = compose.classicRows()
        assert("Add a member to Volunteers" !in rows) { rows }
        compose.onAllNodesWithText("Add a person").assertCountEquals(0)
    }

    @Test
    fun removingSomeoneAddedByMistake_isAskedFirst() {
        var deleted = false
        compose.setContent {
            NgoTheme {
                RolePersonScreen(volunteers, form, RolePerson("v1", "Hassan", since = "2026-01-05", values = mapOf("fphone" to "7771234")),
                    canEdit = true, busy = false, notice = null, onEdit = {}, onDelete = { deleted = true }, onBack = {})
            }
        }
        assert("Phone: 7771234" in compose.classicRows()) { compose.classicRows() }
        compose.tapRow("Remove, added by mistake")
        compose.waitForIdle()
        val dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog() as android.app.AlertDialog
        assertEquals("Remove Hassan from Volunteers?", org.robolectric.Shadows.shadowOf(dialog).title.toString())
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        compose.waitForIdle()
        assertEquals(true, deleted)
    }

    @Test
    fun aNewRoleNeedsANameNoOtherRoleHas() {
        val added = mutableListOf<String>()
        compose.setContent {
            NgoTheme { RolesSetupScreen(listOf(volunteers), busy = false, notice = null, returnTo = null, onAdd = { added += it }, onOpen = {}, onBack = {}) }
        }
        compose.type("New role", "volunteers")
        tap("Add role")
        compose.onNodeWithText("There is already a role with this name.").assertExists()
        assertEquals(emptyList<String>(), added)
    }
}
