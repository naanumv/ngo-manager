package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.ui.Display
import mv.mns.ngo.ui.home.SettingsScreen
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.test.onNodeWithText
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Settings -> Accessibility: text size and high contrast apply at once and are kept on the phone. */
@RunWith(RobolectricTestRunner::class)
class SettingsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun backToNormal() {
        Display.setTextScale(compose.activity, 1f)
        Display.setHighContrast(compose.activity, false)
    }

    @Test
    fun textSizeAndHighContrastAreChosenAndRemembered() {
        compose.setContent { NgoTheme { SettingsScreen(onBack = {}) } }
        assertEquals(listOf("Normal", "Large", "Larger", "Largest"), compose.chooseFromDropDown("Text size", "Larger"))
        assertEquals(1.3f, Display.textScale)
        compose.onNode(hasText("High contrast") and isToggleable()).performScrollTo().performClick()
        assertEquals(true, Display.highContrast)
        // Opening the app again reads the same choices back.
        Display.load(compose.activity)
        assertEquals(1.3f, Display.textScale)
        assertEquals(true, Display.highContrast)
        compose.onNode(hasText("Close the settings") and hasClickAction()).assertExists()
    }

    @Test
    fun theScrollingTestOffersFourListsAndCounts() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.ScrollTestScreen(onBack = {}) } }
        assertEquals(listOf("1. As our screens are now", "2. Plain lines, nothing extra", "3. Only rows near the screen (History)",
            "4. Android's classic list"), compose.chooseFromDropDown("How the list is built", "4. Android's classic list"))
        compose.onNodeWithText("Finger swipes: 0", substring = true).assertExists()
        compose.chooseFromDropDown("How the list is built", "1. As our screens are now")
        compose.onNodeWithText("Finger swipes: 0", substring = true).assertExists()
    }
}
