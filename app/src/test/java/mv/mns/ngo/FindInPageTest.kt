package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** "Find in this page" looks like a search box and is a button; pressed, the box to type in opens (reviewer, 2026-12-21). */
@RunWith(RobolectricTestRunner::class)
class FindInPageTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aTileIsFoundItself_andFilteringKeepsOnlyWhatHasTheWord() {
        // Owner, 2026-12-21: typing "cla" on Home should leave Classes, and focus should go to that tile.
        val tiles = mv.mns.ngo.ui.tileRows("tools", listOf("Classes", "Finance", "People").map { ClassicRow.Tile(it.lowercase(), it, R.drawable.ic_search, 0) {} }, 2)
        val rows = listOf(ClassicRow.Heading("h", "Your tools")) + tiles + ClassicRow.Line("x", "Clubs and classes")
        org.junit.Assert.assertEquals(listOf("classes", "x"), mv.mns.ngo.ui.findIn(rows, "cla"))
        val left = mv.mns.ngo.ui.filterRows(rows, "cla")
        org.junit.Assert.assertEquals(listOf("tools-0", "x"), left.map { it.id })
        org.junit.Assert.assertEquals(listOf("Classes"), (left[0] as ClassicRow.Tiles).tiles.map { it.name })
    }

    @Test
    fun filtering_theListShowsOnlyWhatIsFound() {
        compose.setContent { NgoTheme { ClassicPage(top = {}, rows = listOf(ClassicRow.Line("a", "Appearance"), ClassicRow.Line("b", "Language")),
            findable = true, filter = true) } }
        compose.onNodeWithText("Find in this page").performClick()
        compose.type("Word to find", "lang")
        compose.waitForIdle()
        org.junit.Assert.assertEquals(listOf("Language"), compose.classicRows())
        compose.onNodeWithText("Close the search").performClick()
        compose.waitForIdle()
        org.junit.Assert.assertEquals(listOf("Appearance", "Language"), compose.classicRows())
    }

    @Test
    fun whileSearching_thePagesTopStepsAside() {
        // Reviewer, 2026-12-21: with the keyboard open, a large heading left little room for the results.
        compose.setContent { NgoTheme { ClassicPage(top = { androidx.compose.material3.Text("Blind and Visually Impaired Society of Maldives") },
            rows = listOf(ClassicRow.Line("a", "Classes")), findable = true, filter = true) } }
        compose.onNodeWithText("Blind and Visually Impaired Society of Maldives").assertExists()
        compose.onNodeWithText("Find in this page").performClick()
        compose.onNodeWithText("Blind and Visually Impaired Society of Maldives").assertDoesNotExist()
        compose.onNodeWithText("Close the search").performClick()
        compose.onNodeWithText("Blind and Visually Impaired Society of Maldives").assertExists()
    }

    @Test
    fun aSearchBoxThatIsAButton_opensTheBoxToTypeIn() {
        compose.setContent { NgoTheme { ClassicPage(top = {}, rows = listOf(ClassicRow.Line("a", "Appearance")), findable = true) } }
        compose.onNode(hasText("Find in this page") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).assertExists().performClick()
        compose.onNodeWithText("Type a word, then Next.").assertExists()
    }
}
