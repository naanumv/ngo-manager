package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Reviewer, 2026-12-21: "Group saved" stayed above the page; a success leaves after a few seconds, a problem stays. */
@RunWith(RobolectricTestRunner::class)
class PassingNoticeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aSuccessLeaves_aProblemStays() {
        compose.mainClock.autoAdvance = false
        compose.setContent { NgoTheme { ClassicPage(top = {}, rows = listOf(ClassicRow.Line("notice", "Group saved.", live = true),
            ClassicRow.Line("a", "Executive committee"))) } }
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Group saved.").assertExists()
        compose.mainClock.advanceTimeBy(9000)
        compose.onNodeWithText("Group saved.").assertDoesNotExist()
    }

    @Test
    fun aProblemStays() {
        compose.mainClock.autoAdvance = false
        compose.setContent { NgoTheme { ClassicPage(top = {}, rows = listOf(ClassicRow.Line("notice", "Not saved: no connection.", error = true, live = true))) } }
        compose.mainClock.advanceTimeBy(20000)
        compose.onNodeWithText("Not saved: no connection.").assertExists()
    }
}
