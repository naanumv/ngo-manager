package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.auth.SignedInPerson
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Membership
import mv.mns.ngo.ui.access.AccessEditScreen
import mv.mns.ngo.ui.access.PositionEditScreen
import mv.mns.ngo.ui.access.WhoCanScreen
import mv.mns.ngo.ui.access.PermissionPeopleScreen
import mv.mns.ngo.data.Permission
import androidx.compose.ui.test.assertIsNotEnabled
import mv.mns.ngo.ui.access.PositionsScreen
import mv.mns.ngo.data.Position
import mv.mns.ngo.ui.access.AccessList
import mv.mns.ngo.ui.access.AccessListScreen
import mv.mns.ngo.ui.home.HomeTool
import mv.mns.ngo.ui.home.HomeWaiting
import mv.mns.ngo.ui.home.MenuScreen
import mv.mns.ngo.ui.home.OrganisationHomeScreen
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** "People with access": clear rows, no changing one's own access, and careful checks before saving. */
@RunWith(RobolectricTestRunner::class)
class AccessScreensTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
    private val saved = mutableListOf<AccessEntry>()
    private val opened = mutableListOf<String>()

    private val me = AccessEntry("owner@bvism.mv", active = true, owner = true, permissions = emptyList())
    private val treasurer = AccessEntry("treasurer@bvism.mv", active = true, owner = false, permissions = listOf("people.view"))
    private val former = AccessEntry("former@bvism.mv", active = false, owner = false, permissions = emptyList())

    private fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction()).performScrollTo().performClick()
    private fun check(text: String) = compose.onNode(hasText(text) and isToggleable())
    /** Opens a group of permissions ("Members", "People with access", "Organisation"). */
    private fun open(group: String) = compose.onNode(hasText(group) and hasClickAction()).performScrollTo().performClick()

    private fun showList(presence: Map<String, mv.mns.ngo.data.Presence> = emptyMap(), now: Long = System.currentTimeMillis()) {
        compose.setContent {
            NgoTheme {
                AccessListScreen("BVISM", me.email, AccessList.Loaded(listOf(me, treasurer, former)), null, null,
                    onAdd = { opened += "add" }, onOpen = { opened += it.email }, onReload = {}, onBack = {}, presence = presence, now = now)
            }
        }
    }

    /** Those who only see the list cannot open a person, so each row says their app version (owner, 2026-12-31). */
    @org.junit.Test
    fun eachRowSaysTheVersionForThoseWhoOnlySeeTheList() {
        compose.setContent {
            NgoTheme {
                AccessListScreen("BVISM", me.email, AccessList.Loaded(listOf(me, treasurer)), null, null,
                    onAdd = null, onOpen = {}, onReload = {}, onBack = {},
                    versionOf = { if (it == treasurer.email) mv.mns.ngo.data.InstalledVersion("0.1.304", 304, "2026-12-31") else null }, newestBuild = 305)
            }
        }
        val rows = compose.classicRows()
        org.junit.Assert.assertTrue(rows.toString(), rows.any { it.contains("App version 0.1.304, not the newest") })
    }

    private fun showEdit(existing: AccessEntry?, iAmOwner: Boolean = true) {
        compose.setContent {
            NgoTheme {
                AccessEditScreen(existing, listOf(me, treasurer, former), iAmOwner, busy = false, notice = null,
                    onSave = { saved += it }, onCancel = {})
            }
        }
    }

    @Test
    fun eachPersonSaysWhatTheyCanDo_andYourOwnRowCannotBeChanged() {
        showList()
        compose.onNode(hasText("People with access") and isHeading).assertExists()
        val rows = compose.classicRows()
        // Short rows (reviewer, 2026-12-21): how many permissions; each one is on their page.
        assertEquals(true, rows.contains("treasurer@bvism.mv. 1 permission in all"))
        assertEquals(true, compose.classicHeading("Access turned off (1)"))
        compose.tapRow("treasurer@bvism.mv")
        assertEquals(listOf("treasurer@bvism.mv"), opened)
        // Read as one item, with no separate parts that Jieshuo would read again; one's own row does not open.
        val mine = compose.classicItem("owner@bvism.mv")
        assertEquals("owner@bvism.mv. This is you; someone else must change your access. Owner", mine.contentDescription.toString())
        assertEquals(false, mine.isClickable)
    }

    @Test
    fun onlineOrLastSeenIsSaidRightAfterTheName() {
        // Owner, 2026-12-06: it was said only after the whole list of what they can do.
        val now = 1_800_000_000_000L
        showList(mapOf(treasurer.email to mv.mns.ngo.data.Presence(true, now - 60_000)), now)
        assertEquals("treasurer@bvism.mv. Online now. 1 permission in all",
            compose.classicItem("treasurer@bvism.mv").contentDescription.toString())
    }

    @Test
    fun addingNeedsAValidNewEmail() {
        showEdit(null)
        tap("Add")
        compose.onNodeWithText("Please enter your email.").assertExists()
        compose.type("Their email", "Treasurer@BVISM.mv")
        tap("Add")
        compose.onNodeWithText("This email already has access. Choose it in the list to change it.").assertExists()
        assertEquals(emptyList<AccessEntry>(), saved)
    }

    @Test
    fun addingSavesTheLowerCaseEmailAndTheChosenPermissions() {
        showEdit(null)
        compose.type("Their email", "  New@BVISM.mv ")
        open("Members")
        open("Organisation")
        check("See member details").performScrollTo().performClick()
        check("See the activity history").performScrollTo().performClick()
        tap("Add")
        // Seeing member details includes the members list, which is saved too (the database checks it).
        assertEquals(listOf(AccessEntry("new@bvism.mv", true, false, listOf("people.list", "people.view", "audit.view"),
            extras = listOf("people.view", "audit.view"))), saved)
    }

    @Test
    fun permissionsAreRealCheckboxes() {
        showEdit(treasurer)
        compose.onNodeWithText("2 of 8 chosen").assertExists()
        open("Members")
        open("People with access")
        check("See member details").assertIsOn()
        check("Manage who has access").assertIsOff()
        check("Can use the app").assertIsOn()
    }

    @Test
    fun onlyOwnersCanMakeOwners() {
        showEdit(treasurer, iAmOwner = false)
        compose.onAllNodesWithText("Make them an owner").assertCountEquals(0)
    }

    @Test
    fun anOwnerHasEverything_soThePermissionListIsHidden() {
        showEdit(null)
        check("Make them an owner").performScrollTo().performClick()
        compose.onAllNodesWithText("See member details").assertCountEquals(0)
    }

    @Test
    fun aNonOwnerCannotChangeAnOwner() {
        showEdit(me.copy(email = "boss@bvism.mv"), iAmOwner = false)
        compose.onNodeWithText("This person is an owner. Only an owner can change an owner's access.").assertExists()
        compose.onAllNodesWithText("Save").assertCountEquals(0)
    }

    @Test
    fun homeShowsAdminOnlyToThoseWhoManageAccess() {
        val person = SignedInPerson("x@bvism.mv", null, emailConfirmed = true)
        val member = Membership("org", "BVISM", owner = false, status = Membership.Status.Open)
        compose.setContent { NgoTheme { OrganisationHomeScreen(person, member, tools = emptyList()) } }
        assertEquals(false, compose.classicRows().any { it.startsWith("People with access") })
    }

    @Test
    fun theToolOnHomeOpensPeopleWithAccess() {
        val person = SignedInPerson("x@bvism.mv", null, emailConfirmed = true)
        val owner = Membership("org", "BVISM", owner = true, status = Membership.Status.Open)
        compose.setContent { NgoTheme { OrganisationHomeScreen(person, owner,
            tools = listOf(HomeTool("access", R.string.access_heading, R.string.access_entry_detail) { opened += "access" })) } }
        // Home's tools are tiles under "Your tools" (redesign, 2026-12-20), each a button said by its name.
        assertEquals(true, compose.classicHeading("Your tools"))
        compose.tapRow("People with access")
        assertEquals(listOf("access"), opened)
    }

    @Test
    fun yourAccountHoldsSettingsAndSigningOut() {
        val person = SignedInPerson("x@bvism.mv", null, emailConfirmed = true)
        var out = 0
        compose.setContent { NgoTheme { MenuScreen(person, onSignOut = { out++ }, onBack = {}, onSettings = { opened += "settings" }) } }
        compose.onNode(hasText("Your account") and isHeading).assertExists()
        tap("Settings")
        tap("Sign out")
        assertEquals(listOf("settings"), opened)
        assertEquals(1, out)
    }

    @Test
    fun aToolTakenOffHome_staysInTools() {
        // Taken off Home (Me, Home and navigation), a tool is still in Tools, as a phone's apps stay in its app list.
        val policies = HomeTool("policies", R.string.policies_heading, R.string.policies_entry_detail) { opened += "policies" }
        compose.setContent { NgoTheme { mv.mns.ngo.ui.home.ToolsPage(listOf(policies), "BVISM", onOrgProfile = null) } }
        compose.tapRow(compose.activity.getString(R.string.policies_heading))
        assertEquals(listOf("policies"), opened)
    }

    @Test
    fun theMenuSaysHowYouSignIn_andGoogleOnlyCanSetAPassword() {
        var asked = 0
        val google = SignedInPerson("x@bvism.mv", null, emailConfirmed = true, withGoogle = true)
        compose.setContent { NgoTheme { MenuScreen(google, onSignOut = {}, onBack = {}, onPasswordLink = { asked++; mv.mns.ngo.auth.AuthResult.Done }) } }
        compose.onNodeWithText("You sign in with Google.").assertExists()
        tap("Set a password")
        compose.waitForIdle()
        assertEquals(1, asked)
        compose.onNodeWithText("We have sent a link to x@bvism.mv", substring = true).assertExists()
    }

    @Test
    fun withAPasswordTheMenuOffersToChangeIt() {
        val both = SignedInPerson("x@bvism.mv", null, emailConfirmed = true, withGoogle = true, withPassword = true)
        compose.setContent { NgoTheme { MenuScreen(both, onSignOut = {}, onBack = {}, onPasswordLink = { mv.mns.ngo.auth.AuthResult.Done }) } }
        compose.onNodeWithText("You sign in with Google, or with your email and password.").assertExists()
        compose.onNode(hasText("Change your password") and hasClickAction()).assertExists()
    }

    private val treasurerPosition = Position("pos_t", "Treasurer", listOf("people.view", "audit.view"))

    @Test
    fun aPositionBringsItsPermissions_andPersonalOnesAreAddedOnTop() {
        compose.setContent {
            NgoTheme {
                AccessEditScreen(null, listOf(me), iAmOwner = true, busy = false, notice = null,
                    onSave = { saved += it }, onCancel = {}, positions = listOf(treasurerPosition))
            }
        }
        compose.type("Their email", "new@bvism.mv")
        assertEquals(listOf("No position", "Treasurer"), compose.chooseFromDropDown("Position", "Treasurer"))
        compose.onNodeWithText("The permissions of Treasurer are ticked below. Tick any extra ones for this person.").assertExists()
        open("Organisation")
        // The position's permission is ticked and said to come from it; it is changed in Positions.
        check("See the activity history").assertIsOn().assertIsNotEnabled()
        open("Members")
        check("Add and change members").performScrollTo().performClick()
        tap("Add")
        assertEquals(listOf(AccessEntry("new@bvism.mv", true, false, listOf("people.list", "people.view", "people.edit", "audit.view"),
            position = "pos_t", extras = listOf("people.edit"))), saved)
    }

    @Test
    fun aChangedPositionReachesItsPeople_butKeepsTheirOwnExtras() {
        val ali = AccessEntry("ali@bvism.mv", true, false, listOf("people.view", "audit.view", "people.delete"),
            position = "pos_t", extras = listOf("people.delete"))
        val after = treasurerPosition.copy(permissions = listOf("people.view", "access.manage"))
        val now = ali.withRoles(listOf(after), extras = ali.personal(listOf(treasurerPosition)))
        assertEquals(listOf("people.list", "people.view", "people.edit", "people.delete", "access.view", "access.manage"), now.permissions)
        // An entry saved before extras were kept: whatever the position does not give is personal.
        val older = ali.copy(extras = null)
        assertEquals(listOf("people.delete"), older.personal(listOf(treasurerPosition)))
    }

    @Test
    fun savingAPositionSaysWhoItReaches() {
        var result: Position? = null
        compose.setContent {
            NgoTheme {
                PositionEditScreen(treasurerPosition, others = emptyList(), peopleInIt = 1, busy = false, notice = null,
                    onSave = { result = it }, onRemove = {}, onCancel = {})
            }
        }
        compose.onNodeWithText("Saving changes what the 1 person in this position can do.").assertExists()
        open("People with access")
        check("Manage who has access").performScrollTo().performClick()
        tap("Save")
        assertEquals(listOf("people.list", "people.view", "access.view", "access.manage", "audit.view"), result?.permissions)
    }

    @Test
    fun aPositionsUsualMeetingRolesAreInTheMeetingsGroup() {
        var result: Position? = null
        compose.setContent {
            NgoTheme {
                PositionEditScreen(treasurerPosition.copy(chairsMeetings = true), others = emptyList(), peopleInIt = 0, busy = false,
                    notice = null, onSave = { result = it }, onRemove = {}, onCancel = {})
            }
        }
        // Closed, the group already says the role is chosen; the role itself shows only inside it.
        compose.onNodeWithText("chosen, usually chairs meetings", substring = true).assertExists()
        compose.onAllNodes(hasText("Usually plans meetings") and isToggleable()).assertCountEquals(0)
        open("Meetings")
        check("Usually plans meetings").performScrollTo().performClick()
        tap("Save")
        assertEquals(true, result?.chairsMeetings)
        assertEquals(true, result?.plansMeetings)
    }

    @Test
    fun positionsListTheirPermissionsAndPeople() {
        compose.setContent {
            NgoTheme { PositionsScreen(listOf(treasurerPosition), { 3 }, busy = false, notice = null, returnTo = null, onAdd = {}, onOpen = {}, onBack = {}) }
        }
        compose.onNode(hasText("Positions") and isHeading).assertExists()
        compose.onNodeWithText("Can: See member details, See the activity history. 3 people in it").assertExists()
    }

    @Test
    fun seeingWhoHasAccessDoesNotAllowChanging() {
        compose.setContent {
            NgoTheme {
                AccessListScreen("BVISM", "viewer@bvism.mv", AccessList.Loaded(listOf(me, treasurer)), null, null,
                    onAdd = null, onOpen = { opened += it.email }, onReload = {}, onBack = {}, onWhoCan = { opened += "who" })
            }
        }
        compose.onAllNodesWithText("Add a person").assertCountEquals(0)
        assertEquals(false, compose.classicItem("treasurer@bvism.mv").isClickable)
        compose.tapRow("Who can do what")
        assertEquals(listOf("who"), opened)
    }

    @Test
    fun whoCanDoWhatCountsPeople_andEachPermissionOpensThem() {
        compose.setContent { NgoTheme { WhoCanScreen(listOf(me, treasurer, former), null, onOpen = { opened += it.id }, onBack = {}) } }
        assertEquals(true, compose.classicRows().contains("Owners can do everything: owner@bvism.mv."))
        assertEquals(true, compose.classicRows().contains("See member details. 1 person"))
        compose.tapRow("See member details. 1 person")
        assertEquals(listOf("people.view"), opened)
    }

    @Test
    fun aPermissionCanBeGivenOrTakenFromItsPage() {
        val changes = mutableListOf<AccessEntry>()
        val ali = AccessEntry("ali@bvism.mv", true, false, listOf("people.view", "audit.view"), position = "pos_t", extras = emptyList())
        compose.setContent {
            NgoTheme {
                PermissionPeopleScreen(Permission.ViewHistory, listOf(me, treasurer, ali), listOf(treasurerPosition), me.email,
                    canChange = true, busy = false, notice = null, onChange = { changes += it }, onBack = {})
            }
        }
        // Ali has it from his position: said, not changeable here.
        val ali2 = compose.classicCheckBox("ali@bvism.mv")
        assertEquals(true, ali2.isChecked)
        assertEquals(false, ali2.isEnabled)
        val treasurerBox = compose.classicCheckBox("treasurer@bvism.mv")
        assertEquals(false, treasurerBox.isChecked)
        compose.runOnUiThread { treasurerBox.performClick() }
        assertEquals(listOf("people.list", "people.view", "audit.view"), changes.single().permissions)
        // Treasurer has no position, so all of their permissions are personal.
        assertEquals(listOf("people.view", "audit.view"), changes.single().extras)
    }

    @Test
    fun aHigherPermissionTicksAndFixesTheOnesItIncludes() {
        val chosen = androidx.compose.runtime.mutableStateOf(emptyList<String>())
        compose.setContent {
            NgoTheme { mv.mns.ngo.ui.Page { mv.mns.ngo.ui.access.PermissionChecks(chosen.value, enabled = true) { chosen.value = it } } }
        }
        open("Members")
        check("Delete member records added by mistake").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(listOf("people.list", "people.view", "people.edit", "people.delete"), Permission.withIncluded(chosen.value))
        check("Add and change members").assertIsOn().assertIsNotEnabled()
        // The list, details, and adding and changing all say why they are fixed.
        compose.onAllNodesWithText("Included in: Delete member records added by mistake", substring = true).assertCountEquals(3)
        check("Set up the members register").assertIsOff()
    }

    @Test
    fun homeShowsOnlyTheToolsAPersonMayUse_withNoEmptyHeading() {
        val person = SignedInPerson("x@bvism.mv", null, emailConfirmed = true)
        val member = Membership("org", "BVISM", owner = false, status = Membership.Status.Open)
        compose.setContent { NgoTheme { OrganisationHomeScreen(person, member, tools = emptyList()) } }
        assertEquals(false, "Your tools" in compose.classicRows())
    }

    @Test
    fun waitingForYou_showsWhatNeedsThePerson_andOpensIt() {
        val person = SignedInPerson("x@bvism.mv", null, emailConfirmed = true)
        val member = Membership("org", "BVISM", owner = false, status = Membership.Status.Open)
        compose.setContent { NgoTheme { OrganisationHomeScreen(person, member,
            waiting = listOf(HomeWaiting("waiting_requests", "2 changes waiting for approval", "Open to approve or reject them.") { opened += "requests" })) } }
        // Said once, under "Needs you today" (redesign, 2026-12-20: not twice), and it opens what waits.
        assertEquals(true, compose.classicHeading("Needs you today"))
        assertEquals(1, compose.classicRows().count { it.startsWith("2 changes waiting for approval") })
        compose.tapRow("2 changes waiting for approval. Open to approve or reject them.")
        assertEquals(listOf("requests"), opened)
    }

    @Test
    fun waitingForYou_isLeftOutWhenNothingWaits() {
        val person = SignedInPerson("x@bvism.mv", null, emailConfirmed = true)
        val member = Membership("org", "BVISM", owner = false, status = Membership.Status.Open)
        compose.setContent { NgoTheme { OrganisationHomeScreen(person, member, waiting = emptyList()) } }
        // Left out when nothing needs this person (owner, 2026-12-20).
        assertEquals(false, compose.classicHeading("Needs you today"))
    }

    @Test
    fun backFromAWaitingItemThatIsDone_focusGoesToTheMenu() {
        val item = HomeWaiting("waiting_requests", "1 change", "Open") {}
        assertEquals(true, HomeWaiting.wasDone("waiting_requests", emptyList()))
        // Still there: focus returns to the item itself; still loading: wait; from a tool: not this.
        assertEquals(false, HomeWaiting.wasDone("waiting_requests", listOf(item)))
        assertEquals(false, HomeWaiting.wasDone("waiting_requests", null))
        assertEquals(false, HomeWaiting.wasDone("members", emptyList()))
    }

    @Test
    fun peopleWithAccessSaysWhoIsAMember_andTheirRecordOpensFromTheirEntry() {
        compose.setContent {
            NgoTheme {
                AccessListScreen("BVISM", me.email, AccessList.Loaded(listOf(me, treasurer)), null, null,
                    onAdd = {}, onOpen = {}, onReload = {}, onBack = {}, members = mapOf(treasurer.email to "Aminath Ali"))
            }
        }
        // Said by the member's name, with their email after it.
        assertEquals(true, compose.classicRows().any { it.startsWith("Aminath Ali. treasurer@bvism.mv") })
    }

    @Test
    fun givingAccessFromAMembersPage_fillsInTheirEmail() {
        compose.setContent {
            NgoTheme {
                AccessEditScreen(null, listOf(me), iAmOwner = true, busy = false, notice = null,
                    onSave = { saved += it }, onCancel = { opened += "back" }, startEmail = "aminath@bvism.mv", backText = "Back to Aminath Ali")
            }
        }
        assertEquals("aminath@bvism.mv", compose.field("Their email").text.toString())
        tap("Back to Aminath Ali")
        assertEquals(listOf("back"), opened)
    }

    @Test
    fun aCommitteesPageOpensWithItsDashboard() {
        // Owner and reviewer, 2026-12-27: people, this year's meetings and decisions, the next meeting, follow-ups not done.
        val g = mv.mns.ngo.data.Group("ex", "Executive committee")
        fun m(id: String, date: String, held: Boolean, time: String = "", decisions: List<mv.mns.ngo.data.Decision> = emptyList(),
              followUps: List<mv.mns.ngo.data.FollowUp> = emptyList()) =
            mv.mns.ngo.data.Meeting(id, date, held = held, time = time, decisions = decisions, followUps = followUps)
        val meetings = listOf(
            m("a", "2026-03-01", held = true, decisions = listOf(mv.mns.ngo.data.Decision("d1", "Camp"), mv.mns.ngo.data.Decision("d2", "Budget")),
                followUps = listOf(mv.mns.ngo.data.FollowUp("f1", "Book the boat"), mv.mns.ngo.data.FollowUp("f2", "Call", done = true))),
            m("b", "2025-11-01", held = true, decisions = listOf(mv.mns.ngo.data.Decision("d3", "Old"))),
            m("c", "2026-12-30", held = false, time = "20:30"))
        compose.setContent { mv.mns.ngo.ui.theme.NgoTheme { mv.mns.ngo.ui.access.GroupView(g, listOf(g), 7, mine = true, notice = null, meetingsOn = true,
            focusId = null, onMeetings = {}, onPeople = {}, onChange = null, onBack = {}, meetings = meetings, today = "2026-12-27") } }
        val rows = compose.classicRows()
        assertTrue(rows.toString(), rows.any { "People" in it && "7" in it })
        assertTrue(rows.toString(), rows.any { "Meetings held in 2026\n1" in it })
        assertTrue(rows.toString(), rows.any { "Decisions in 2026\n2" in it })
        assertTrue(rows.toString(), "1 follow-up action not done yet" in rows)
        assertTrue(rows.toString(), rows.any { it.startsWith("Next meeting: ") && "20:30" in it })
    }
}
