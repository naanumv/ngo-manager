package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The part of a page kept at the top never fills the screen (owner, 2026-12-12: a notice with a long Dhivehi title
 * left no room for its text and its buttons, which could not be reached).
 */
@RunWith(RobolectricTestRunner::class)
class PageFrameTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aVeryLongTitleLeavesMostOfTheScreenToTheList() {
        val title = "ބޮޑު ސުރުޚީއެއް. ".repeat(300)
        compose.setContent {
            NgoTheme {
                ClassicPage(top = { Text(title) }, rows = listOf(
                    ClassicRow.Line("text", "The notice's words."),
                    ClassicRow.Action("change", "Change the notice") {}))
            }
        }
        val list = compose.classicList()
        val screen = compose.activity.window.decorView.height
        assertTrue("list ${list.height} of $screen", list.height >= screen / 2)
        // Its rows are drawn, so they can be reached.
        assertTrue(list.childCount == 2)
    }
}
