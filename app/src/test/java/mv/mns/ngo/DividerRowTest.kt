package mv.mns.ngo

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A separator line in a text is a thin line: seen, never a stop for screen readers, never opened. */
@RunWith(RobolectricTestRunner::class)
class DividerRowTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aDividerIsSeenButNotAStop() {
        compose.setContent { NgoTheme { ClassicPage(top = {}, rows = listOf(ClassicRow.Line("a", "First part."), ClassicRow.Divider("d"),
            ClassicRow.Line("b", "Second part."))) } }
        compose.waitForIdle()
        val list = compose.classicList()
        val divider = list.adapter.getView(1, null, list)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, divider.importantForAccessibility)
        assertFalse(divider.isClickable)
        assertEquals(listOf("First part.", "", "Second part."), compose.classicRows())
    }
}
