package mv.mns.ngo

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.activity.ComponentActivity
import mv.mns.ngo.data.RegisterInput
import mv.mns.ngo.data.RegisteredOrganisation
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.platform.PlatformList
import mv.mns.ngo.ui.platform.PlatformScreen
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The platform admin's area: clear checks before registering, and pausing only after confirming. */
@RunWith(RobolectricTestRunner::class)
class PlatformScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
    private val calls = mutableListOf<String>()
    private val bvism = RegisteredOrganisation("org_bvism", "BVISM", active = true, firstOwner = "head@bvism.mv")
    private val paused = RegisteredOrganisation("org_old", "Old Group", active = false, firstOwner = null)

    private fun show(list: PlatformList = PlatformList.Loaded(listOf(bvism, paused)), listNotice: Notice? = null) {
        compose.setContent {
            NgoTheme {
                PlatformScreen(
                    organisations = list,
                    busy = false,
                    registerNotice = null,
                    listNotice = listNotice,
                    onRegister = { name, owner, _ -> calls += "register:$name:$owner" },
                    onSetPaused = { org, pause -> calls += "${if (pause) "pause" else "resume"}:${org.id}" },
                    onReload = { calls += "reload" },
                    onBack = { calls += "back" }
                )
            }
        }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
    // The problem is shown under the field and read out when it appears.
    private fun error(text: String) = compose.onNodeWithText(text)

    @Test
    fun headingsLetTalkBackJumpBetweenParts() {
        show()
        compose.onNode(hasText("Platform") and isHeading).assertExists()
        compose.onNode(hasText("Register an organisation") and isHeading).assertExists()
        compose.onNode(hasText("Registered organisations") and isHeading).assertExists()
    }

    @Test
    fun emptyFormExplainsAndSendsNothing() {
        show()
        tap("Register")
        error("Please enter the organisation's name.").assertExists()
        assertEquals("Please enter the organisation's name.", compose.field("Organisation name").forScreenReaders().error)
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun aNameAlreadyRegisteredIsRefused() {
        show()
        compose.type("Organisation name", " bvism ")
        compose.type("First owner's email", "someone@bvism.mv")
        tap("Register")
        error("An organisation with this name is already registered.").assertExists()
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun aBadOwnerEmailIsExplained() {
        show()
        compose.type("Organisation name", "Reading Club")
        compose.type("First owner's email", "not an email")
        tap("Register")
        error("This email doesn't look right. Please check it.").assertExists()
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun aValidFormRegisters() {
        show()
        compose.type("Organisation name", "Reading Club")
        compose.type("First owner's email", "Head@Club.mv")
        tap("Register")
        assertEquals(listOf("register:Reading Club:Head@Club.mv"), calls)
    }

    @Test
    fun fieldsAreNamedForScreenReaders_andTheHelpIsReadOnce() {
        show()
        assertEquals("Organisation name", compose.field("Organisation name").forScreenReaders().hintText.toString())
        // The help is part of the field's name, so every screen reader hears it once, with the field.
        assertEquals("First owner's email. This person becomes the owner and can give others access.",
            compose.field("First owner's email").forScreenReaders().hintText.toString())
        compose.onAllNodesWithText("This person becomes the owner and can give others access.").assertCountEquals(0)
    }

    @Test
    fun ownerEmailsAreStoredInLowerCase() {
        assertEquals("head@club.mv", RegisterInput.cleanOwner("  Head@Club.MV "))
    }

    @Test
    fun pausingAsksFirst_resumingDoesNot() {
        show()
        compose.onNodeWithContentDescription("Pause BVISM").performScrollTo().performClick()
        assertEquals(emptyList<String>(), calls)
        compose.onNodeWithText("Pause BVISM?").assertExists()
        // The dialog's own button (the row's button is also labelled "Pause").
        compose.onAllNodesWithText("Pause").filterToOne(hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithContentDescription("Resume Old Group").performScrollTo().performClick()
        assertEquals(listOf("pause:org_bvism", "resume:org_old"), calls)
    }

    @Test
    fun eachOrganisationShowsItsStatusAndOwner() {
        show()
        compose.onNode(hasContentDescription("BVISM. Active. First owner: head@bvism.mv")).assertExists()
        compose.onNode(hasContentDescription("Old Group. Paused")).assertExists()
    }

    @Test
    fun loadingProblemOffersToTryAgain() {
        show(list = PlatformList.Problem(R.string.error_no_internet))
        tap("Check again")
        assertEquals(listOf("reload"), calls)
    }

    @Test
    fun backReturnsToYourOrganisations() {
        show()
        tap("Back to your organisations")
        assertEquals(listOf("back"), calls)
    }
}
