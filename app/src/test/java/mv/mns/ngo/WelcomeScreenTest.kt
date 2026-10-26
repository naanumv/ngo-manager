package mv.mns.ngo

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.ui.theme.NgoTheme
import mv.mns.ngo.ui.welcome.WelcomeScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Checks the TalkBack behaviour of the welcome screen: headings, one focus per row, radio buttons. */
@RunWith(RobolectricTestRunner::class)
class WelcomeScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
    private val isRadioButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

    private fun show(selected: String = "en", onSelect: (String) -> Unit = {}) {
        compose.setContent { NgoTheme { WelcomeScreen("0.1.1", selected, onSelect) } }
    }

    @Test
    fun titleAndSectionsAreHeadings() {
        show()
        compose.onNode(hasText("NGO Manager") and isHeading).assertExists()
        compose.onNode(hasText("What you can do") and isHeading).assertExists()
    }

    @Test
    fun eachHighlightIsReadAsOneItem() {
        show()
        // Merged tree: the row's icon is decorative, so the whole row is just its text.
        compose.onNodeWithText("Finance, budgets and reports").assertExists()
        compose.onNodeWithText("Made for TalkBack, large text and magnification").assertExists()
    }

    @Test
    fun theLanguageIsADropDownAndChoosingOneSelectsIt() {
        val picked = mutableListOf<String>()
        show(onSelect = { picked += it })
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Language: English")).assertExists()
        assertEquals(listOf("English", "ދިވެހި"), compose.chooseFromDropDown("Language", "ދިވެހި"))
        assertEquals(listOf("dv"), picked)
    }

    @Test
    fun choosingTheCurrentLanguageDoesNothing() {
        val picked = mutableListOf<String>()
        show(onSelect = { picked += it })
        compose.chooseFromDropDown("Language", "English")
        assertEquals(emptyList<String>(), picked)
    }

    @Test
    fun opensWithVeryLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        show()
        // The language is one drop-down button ("Language, English"), not a heading with a list.
        compose.onNode(dropDownNamed("Language")).assertExists()
        compose.onNodeWithText("Version 0.1.1").assertExists()
    }
}
