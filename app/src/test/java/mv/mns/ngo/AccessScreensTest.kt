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
import mv.mns.ngo.ui.access.PositionsScreen
import mv.mns.ngo.data.Position
import mv.mns.ngo.ui.access.AccessList
import mv.mns.ngo.ui.access.AccessListScreen
import mv.mns.ngo.ui.home.HomeTool
import mv.mns.ngo.ui.home.MenuScreen
import mv.mns.ngo.ui.home.OrganisationHomeScreen
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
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

    private fun showList() {
        compose.setContent {
            NgoTheme {
                AccessListScreen("BVISM", me.email, AccessList.Loaded(listOf(me, treasurer, former)), null, null,
                    onAdd = { opened += "add" }, onOpen = { opened += it.email }, onReload = {}, onBack = {})
            }
        }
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
        compose.onNodeWithText("Can: See member details").assertExists()
        compose.onNodeWithText("Access turned off").assertExists()
        tap("treasurer@bvism.mv")
        assertEquals(listOf("treasurer@bvism.mv"), opened)
        compose.onNode(hasText("owner@bvism.mv") and hasClickAction()).assertDoesNotExist()
        // Read as one item, with no separate parts that Jieshuo would read again.
        compose.onNode(hasContentDescription("owner@bvism.mv. Owner. This is you; someone else must change your access")).assertExists()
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
        assertEquals(listOf(AccessEntry("new@bvism.mv", true, false, listOf("people.view", "audit.view"))), saved)
    }

    @Test
    fun permissionsAreRealCheckboxes() {
        showEdit(treasurer)
        compose.onNodeWithText("1 of 5 chosen").assertExists()
        open("Members")
        open("People with access")
        check("See member details").assertIsOn()
        check("Manage who has access to the app").assertIsOff()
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
        compose.setContent { NgoTheme { OrganisationHomeScreen(person, member, null, {}, tools = emptyList()) } }
        compose.onAllNodesWithText("People with access").assertCountEquals(0)
    }

    @Test
    fun theAdminEntryOpensPeopleWithAccess() {
        val person = SignedInPerson("x@bvism.mv", null, emailConfirmed = true)
        val owner = Membership("org", "BVISM", owner = true, status = Membership.Status.Open)
        compose.setContent { NgoTheme { OrganisationHomeScreen(person, owner, null, {},
            tools = listOf(HomeTool("access", R.string.access_heading, R.string.access_entry_detail) { opened += "access" })) } }
        compose.onNode(hasText("Manage") and isHeading).assertExists()
        tap("People with access")
        assertEquals(listOf("access"), opened)
    }

    @Test
    fun theMenuHoldsTheLanguageAndSigningOut() {
        val person = SignedInPerson("x@bvism.mv", null, emailConfirmed = true)
        var out = 0
        compose.setContent { NgoTheme { MenuScreen(person, onSignOut = { out++ }, onBack = {}) } }
        compose.onNode(hasText("Menu") and isHeading).assertExists()
        compose.onNode(hasText("Language") and isHeading).assertExists()
        compose.onNode(hasText("English") and hasClickAction()).assertExists()
        tap("Sign out")
        assertEquals(1, out)
    }

    private val treasurerPosition = Position("pos_t", "Treasurer", listOf("people.view", "audit.view"))

    @Test
    fun choosingAPositionTicksItsPermissions_whichCanStillBeChanged() {
        compose.setContent {
            NgoTheme {
                AccessEditScreen(null, listOf(me), iAmOwner = true, busy = false, notice = null,
                    onSave = { saved += it }, onCancel = {}, positions = listOf(treasurerPosition))
            }
        }
        compose.type("Their email", "new@bvism.mv")
        assertEquals(listOf("No position", "Treasurer"), compose.chooseFromDropDown("Position", "Treasurer"))
        compose.onNodeWithText("The permissions for Treasurer are ticked below. You can still change them.").assertExists()
        open("Organisation")
        check("See the activity history").performScrollTo().performClick()
        tap("Add")
        assertEquals(listOf(AccessEntry("new@bvism.mv", true, false, listOf("people.view"), position = "pos_t")), saved)
    }

    @Test
    fun aPositionSaysWhoHoldsIt_andCanBeGivenToThemAgain() {
        var result: Pair<Position, Boolean>? = null
        compose.setContent {
            NgoTheme {
                PositionEditScreen(treasurerPosition, others = emptyList(), peopleInIt = 2, busy = false, notice = null,
                    onSave = { p, apply -> result = p to apply }, onRemove = {}, onCancel = {})
            }
        }
        open("People with access")
        check("Manage who has access to the app").performScrollTo().performClick()
        check("Also give these permissions to the 2 people in this position").performScrollTo().performClick()
        tap("Save")
        assertEquals(listOf("people.view", "audit.view", "access.manage"), result?.first?.permissions)
        assertEquals(true, result?.second)
    }

    @Test
    fun positionsListTheirPermissionsAndPeople() {
        compose.setContent {
            NgoTheme { PositionsScreen(listOf(treasurerPosition), { 3 }, busy = false, notice = null, returnTo = null, onAdd = {}, onOpen = {}, onBack = {}) }
        }
        compose.onNode(hasText("Positions") and isHeading).assertExists()
        compose.onNodeWithText("Can: See member details, See the activity history. People in it: 3").assertExists()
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
        compose.onNode(hasText("treasurer@bvism.mv") and hasClickAction()).assertDoesNotExist()
        tap("Who can do what")
        assertEquals(listOf("who"), opened)
    }

    @Test
    fun whoCanDoWhatNamesThePeopleForEachPermission() {
        compose.setContent { NgoTheme { WhoCanScreen(listOf(me, treasurer, former), onBack = {}) } }
        compose.onNodeWithText("Owners can do everything: owner@bvism.mv.").assertExists()
        compose.onNode(hasContentDescription("See member details. treasurer@bvism.mv")).assertExists()
        compose.onNode(hasContentDescription("Delete member records added by mistake. Only owners")).assertExists()
    }
}
