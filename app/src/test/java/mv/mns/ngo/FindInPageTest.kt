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
    fun aSearchBoxThatIsAButton_opensTheBoxToTypeIn() {
        compose.setContent { NgoTheme { ClassicPage(top = {}, rows = listOf(ClassicRow.Line("a", "Appearance")), findable = true) } }
        compose.onNode(hasText("Find in this page") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).assertExists().performClick()
        compose.onNodeWithText("Type a word, then Next.").assertExists()
    }
}
