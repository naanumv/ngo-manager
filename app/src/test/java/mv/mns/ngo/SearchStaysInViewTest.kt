package mv.mns.ngo

import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The search box stays in view, above the list, when there is little room (reviewer, 2026-12-21: with the keyboard open
 * on Home, the list covered the box while typing). A short screen stands for the room left beside an open keyboard;
 * a long top part (a long organisation name, a logo) and large text make it harder. Checked while typing, as results
 * change, when cleared and after closing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h360dp")
class SearchStaysInViewTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun walk(v: android.view.View): List<android.view.View> =
        listOf(v) + ((v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).flatMap { walk(g.getChildAt(it)) } } ?: emptyList())

    private fun box() = walk(compose.activity.window.decorView).filterIsInstance<EditText>().single()

    /** The box wholly on screen and wholly above the list's top edge. */
    private fun assertBoxInView(step: String) {
        compose.waitForIdle()
        val box = box()
        val at = IntArray(2).also { box.getLocationInWindow(it) }
        val list = compose.classicList()
        val listAt = IntArray(2).also { list.getLocationInWindow(it) }
        val window = compose.activity.window.decorView.height
        assertTrue("$step: box at ${at[1]}..${at[1] + box.height}, list from ${listAt[1]}", at[1] >= 0 && at[1] + box.height <= listAt[1] && at[1] + box.height <= window)
    }

    @Test
    fun theSearchBoxIsNeverUnderTheList() {
        RuntimeEnvironment.setFontScale(1.5f)
        compose.setContent { NgoTheme { ClassicPage(top = {
            Text("Blind and Visually Impaired Society of Maldives, Addu City")
            Text("A second line of the top, as a logo and its words take room")
        }, rows = listOf(ClassicRow.Line("me", "Aminath Ali, Owner")) + (1..30).map { ClassicRow.Line("r$it", if (it == 7) "Classes" else "Tool $it") },
            findable = true, filter = true) } }
        compose.onNodeWithText("Find in this page").performClick()
        assertBoxInView("opened")
        compose.type("Word to find", "cl")
        assertBoxInView("typed, results changed")
        compose.type("Word to find", "")
        assertBoxInView("cleared")
        compose.onNodeWithText("Close the search").performClick()
        compose.waitForIdle()
        assertTrue(compose.classicRows().size == 31)
    }
}
