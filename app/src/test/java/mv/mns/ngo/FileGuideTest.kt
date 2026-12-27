package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import mv.mns.ngo.data.ImportSamples
import mv.mns.ngo.ui.FileGuide
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The guide on every import page reads the example row column by column and offers the sample (owner, 2026-12-27). */
@RunWith(RobolectricTestRunner::class)
class FileGuideTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theExampleRowIsReadOneColumnAtATime_emptyCellsLeftOut() {
        compose.setContent { NgoTheme { androidx.compose.foundation.layout.Column {
            FileGuide(ImportSamples.meetings(listOf("Hussain Shareef", "Ali Sameem")), "Meetings", "Committee") } } }
        compose.onNodeWithText("An example row").assertExists()
        compose.onNodeWithText("Date: 13/02/2025").assertExists()
        compose.onNodeWithText("Present: Hussain Shareef, Ali Sameem").assertExists()
        compose.onNodeWithText("Agenda: 1: Plans for the awareness walk 2: Next year's budget").assertExists()
        compose.onNodeWithText("Share a sample file").assertExists()
    }
}
