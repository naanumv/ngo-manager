package mv.mns.ngo

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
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
import org.junit.Assert.assertTrue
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

    private fun show(list: PlatformList = PlatformList.Loaded(listOf(bvism, paused)), listNotice: Notice? = null,
                     form: mv.mns.ngo.data.MemberForm = mv.mns.ngo.data.MemberForm(emptyList())) {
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
                    onBack = { calls += "back" },
                    onFeature = { org, f, on -> calls += "feature:${org.id}:$f:$on" },
                    requestForm = form,
                    onQuestion = { calls += "question:${it?.id}" }
                )
            }
        }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
    // The problem is shown under the field and read out when it appears.
    private fun error(text: String) = compose.onNodeWithText(text)
    // The platform's home and lists are classic lists: their rows are tapped by what they say.
    private fun openRegister() { show(); compose.tapRow("Register an organisation") }

    @Test
    fun homeHasOneLinePerTool_eachOpeningItsOwnPage() {
        show()
        compose.onNode(hasText("Platform") and isHeading).assertExists()
        val rows = compose.classicRows()
        assertTrue(rows.toString(), rows.any { it.startsWith("Registered organisations") && it.contains("2 organisations, 1 active") })
        assertTrue(rows.toString(), rows.any { it.startsWith("Register an organisation") })
        assertTrue(rows.toString(), rows.any { it.startsWith("Platform admins") })
        assertTrue(rows.toString(), rows.any { it.startsWith("Platform history") })
        compose.tapRow("Register an organisation")
        compose.onNode(hasText("Register an organisation") and isHeading).assertExists()
    }

    @Test
    fun emptyFormExplainsAndSendsNothing() {
        openRegister()
        tap("Register")
        error("Please enter the organisation's name.").assertExists()
        assertEquals("Please enter the organisation's name.", compose.field("Organisation name").forScreenReaders().error)
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun aNameAlreadyRegisteredIsRefused() {
        openRegister()
        compose.type("Organisation name", " bvism ")
        compose.type("First owner's email", "someone@bvism.mv")
        tap("Register")
        error("An organisation with this name is already registered.").assertExists()
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun aBadOwnerEmailIsExplained() {
        openRegister()
        compose.type("Organisation name", "Reading Club")
        compose.type("First owner's email", "not an email")
        tap("Register")
        error("This email doesn't look right. Please check it.").assertExists()
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun aValidFormRegisters() {
        openRegister()
        compose.type("Organisation name", "Reading Club")
        compose.type("First owner's email", "Head@Club.mv")
        tap("Register")
        assertEquals(listOf("register:Reading Club:Head@Club.mv"), calls)
    }

    @Test
    fun fieldsAreNamedForScreenReaders_andTheHelpIsReadOnce() {
        openRegister()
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
    fun eachOrganisationHasItsPage_pausingAsksFirst_resumingDoesNot() {
        show()
        compose.tapRow("Registered organisations")
        val rows = compose.classicRows()
        // Active ones first, each with whether it is open and who owns it.
        assertTrue(rows.toString(), rows.indexOfFirst { it.startsWith("BVISM") } < rows.indexOfFirst { it.startsWith("Old Group") })
        assertTrue(rows.toString(), rows.any { it.startsWith("BVISM") && it.contains("Active") && it.contains("head@bvism.mv") })
        compose.tapRow("BVISM")
        compose.tapRow("Pause BVISM")
        assertEquals(emptyList<String>(), calls)
        // Asked in Android's own dialog first.
        compose.waitForIdle()
        val dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog() as android.app.AlertDialog
        assertEquals("Pause BVISM?", org.robolectric.Shadows.shadowOf(dialog).title.toString())
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        compose.waitForIdle()
        compose.tapRow("Back to the organisations")
        compose.tapRow("Old Group")
        compose.tapRow("Resume Old Group")
        assertEquals(listOf("pause:org_bvism", "resume:org_old"), calls)
    }

    @Test
    fun loadingProblemOffersToTryAgain() {
        show(list = PlatformList.Problem(R.string.error_no_internet))
        compose.tapRow("Registered organisations")
        compose.tapRow("Check again")
        assertEquals(listOf("reload"), calls)
    }

    @Test
    fun backReturnsToYourOrganisations() {
        show()
        compose.tapRow("Back to your organisations")
        assertEquals(listOf("back"), calls)
    }

    @Test
    fun homeIsInSections_andAnOrganisationsFeaturesAreTickedLive() {
        // Owner, 2026-12-18: modern, sectioned and live platform screens.
        show()
        listOf("Organisations", "Joining the platform", "Keeping the platform safe").forEach { assertTrue(it, compose.classicHeading(it)) }
        compose.tapRow("Registered organisations")
        assertTrue(compose.classicHeading("Open (1)"))
        assertTrue(compose.classicHeading("Paused (1)"))
        compose.tapRow("BVISM")
        val box = compose.classicCheckBox("Tasks")
        compose.runOnUiThread { box.performClick() }
        compose.waitForIdle()
        assertEquals("feature:org_bvism:tasks:true", calls.last())
        compose.onNodeWithText("Save").assertDoesNotExist()
    }

    @Test
    fun theRequestFormsQuestionsAreListed_andOpenedToChange() {
        val q = mv.mns.ngo.data.FormField("q1", "How many members do you have?", mv.mns.ngo.data.FieldType.Number)
        show(form = mv.mns.ngo.data.MemberForm(listOf(q)))
        compose.tapRow("Questions on the request form")
        compose.tapRow("How many members do you have?")
        assertEquals("question:q1", calls.last())
        compose.tapRow("Add a question")
        assertEquals("question:null", calls.last())
    }
}
