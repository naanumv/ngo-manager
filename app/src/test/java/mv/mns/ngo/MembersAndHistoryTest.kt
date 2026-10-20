package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.HistoryEntry
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.PersonInput
import mv.mns.ngo.ui.history.HistoryList
import mv.mns.ngo.ui.history.HistoryScreen
import mv.mns.ngo.ui.members.MemberScreen
import mv.mns.ngo.ui.members.MembersList
import mv.mns.ngo.ui.members.MembersListScreen
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The members register and the activity history, as people meet them. */
@RunWith(RobolectricTestRunner::class)
class MembersAndHistoryTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
    private val aminath = Person("p1", "Aminath Ali", phone = "7771234", email = "aminath@bvism.mv")
    private val hassan = Person("p2", "Hassan Moosa")
    private val former = Person("p3", "Ibrahim Former", current = false)
    private val saved = mutableListOf<Person>()
    private val opened = mutableListOf<String>()

    private fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction()).performScrollTo().performClick()

    private fun showList(canEdit: Boolean = true) {
        compose.setContent {
            NgoTheme {
                MembersListScreen(MembersList.Loaded(PersonInput.sorted(listOf(former, hassan, aminath))), canEdit, null, null,
                    onAdd = { opened += "add" }, onOpen = { opened += it.id }, onReload = {}, onBack = {})
            }
        }
    }

    @Test
    fun currentMembersComeFirst_formerMembersAreKeptApart() {
        showList()
        compose.onNode(hasText("Members") and isHeading).assertExists()
        compose.onNodeWithText("Current members: 2").assertExists()
        compose.onNode(hasText("Current members") and isHeading).assertExists()
        compose.onNode(hasText("Former members") and isHeading).assertExists()
        tap("Aminath Ali")
        assertEquals(listOf("p1"), opened)
    }

    @Test
    fun searchingByNameSaysHowManyWereFound() {
        showList()
        compose.type("Search by name", "hass")
        compose.onNodeWithText("Found: 1").assertExists()
        compose.onAllNodesWithText("Aminath Ali").assertCountEquals(0)
        compose.type("Search by name", "zzz")
        compose.onNodeWithText("No member matches your search.").assertExists()
    }

    @Test
    fun onlyEditorsCanAddMembers() {
        showList(canEdit = false)
        compose.onAllNodesWithText("Add a member").assertCountEquals(0)
    }

    @Test
    fun aNewMemberNeedsAName_andAnEmailOnlyIfGiven() {
        compose.setContent { NgoTheme { MemberScreen(null, canEdit = true, busy = false, notice = null, onSave = { saved += it }, onBack = {}) } }
        tap("Add")
        compose.onNodeWithText("Please enter their full name.").assertExists()
        compose.type("Full name", "Mariyam Saeed")
        compose.type("Email", "not an email")
        tap("Add")
        compose.onNodeWithText("This email doesn't look right. Please check it.").assertExists()
        compose.type("Email", "")
        compose.type("Phone", "7654321")
        tap("Add")
        assertEquals(listOf(Person("", "Mariyam Saeed", phone = "7654321")), saved)
    }

    @Test
    fun aMemberCanBeMarkedFormer_neverDeleted() {
        compose.setContent { NgoTheme { MemberScreen(aminath, canEdit = true, busy = false, notice = null, onSave = { saved += it }, onBack = {}) } }
        compose.onNode(hasText("Current member") and hasClickAction()).performScrollTo().performClick()
        tap("Save")
        assertEquals(listOf(aminath.copy(current = false)), saved)
    }

    @Test
    fun withoutEditPermissionTheDetailsAreReadOnly() {
        compose.setContent { NgoTheme { MemberScreen(aminath, canEdit = false, busy = false, notice = null, onSave = {}, onBack = {}) } }
        compose.onNode(hasContentDescription("Phone: 7771234")).assertExists()
        compose.onNode(hasContentDescription("Note: Not given")).assertExists()
        compose.onAllNodesWithText("Save").assertCountEquals(0)
    }

    @Test
    fun theHistoryReadsAsPlainSentences() {
        val entries = listOf(
            HistoryEntry(null, "bvism2010@gmail.com", "member", "access.added", "naanu@gmail.com"),
            HistoryEntry(null, "mns.dev.mv@gmail.com", "platform", "organisation.registered", "bvism2010@gmail.com")
        )
        compose.setContent { NgoTheme { HistoryScreen(HistoryList.Loaded(entries), onReload = {}, onBack = {}) } }
        compose.onNode(hasText("Activity history") and isHeading).assertExists()
        compose.onNode(hasContentDescription("bvism2010@gmail.com gave access to naanu@gmail.com.", substring = true)).assertExists()
        compose.onNode(hasContentDescription(
            "The platform (mns.dev.mv@gmail.com) registered the organisation, with bvism2010@gmail.com as its first owner.",
            substring = true
        )).assertExists()
    }
}
