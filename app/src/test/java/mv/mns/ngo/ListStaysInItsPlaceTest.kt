package mv.mns.ngo

import android.view.ViewGroup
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
 * A page's list is drawn only inside its own place (reviewer, 2026-12-21, on a phone: rows covered the heading, search
 * box and buttons above them). Compose's holder of the list must clip it, so a stretch at its ends cannot spill out.
 */
@RunWith(RobolectricTestRunner::class)
class ListStaysInItsPlaceTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theListsHolderClipsIt() {
        compose.setContent { NgoTheme { ClassicPage(top = { Text("Heading") }, rows = (1..40).map { ClassicRow.Line("l$it", "Row $it") }) } }
        compose.waitForIdle()
        val holder = compose.classicList().parent as ViewGroup
        assertTrue(holder.clipChildren)
    }
}
