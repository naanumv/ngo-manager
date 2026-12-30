package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import mv.mns.ngo.ui.reports.SectionReadPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Owner, 2026-12-30: a section read as a notice, with Previous and Next kept below the words. */
@RunWith(RobolectricTestRunner::class)
class ReportReadingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun previousAndNextGoThroughTheReport_noneBeforeTheFirst() {
        var went = ""
        compose.setContent { NgoTheme { SectionReadPage("1. About the society", "Awareness trips:\nThree trips this year.",
            onPrevious = null, onNext = { went = "next" }, onBack = { went = "back" }) } }
        compose.onNodeWithText("Previous section").assertIsNotEnabled()
        compose.onNodeWithText("Next section").assertIsEnabled().performClick()
        assertEquals("next", went)
        compose.onNodeWithText("Back to the report").performClick()
        assertEquals("back", went)
    }
}
