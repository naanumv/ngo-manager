package mv.mns.ngo

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.ui.ClassicList
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.tapRows
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A line's phone numbers, emails and links as small buttons side by side under it (reviewer, 2026-12-21), each its own
 * button with the same words as before, at least 48 dp tall.
 */
@RunWith(RobolectricTestRunner::class)
class ContactButtonsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun oneRowOfButtons_eachItsOwnButton() {
        val line = "Ask Aminath at 7553755 or aminath@example.mv."
        compose.setContent { NgoTheme { ClassicList(listOf(ClassicRow.Line("l", line)) + tapRows("t", line) {}) } }
        compose.waitForIdle()
        val list = compose.classicList()
        assertEquals(2, list.adapter.count)
        val row = list.adapter.getView(1, null, list) as ViewGroup
        row.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val buttons = (0 until row.childCount).map { row.getChildAt(it) as TextView }
        assertEquals(listOf("Call 7553755", "Write to aminath@example.mv"), buttons.map { it.contentDescription.toString() })
        assertEquals(listOf("Call 7553755", "Write to aminath@example.mv"), buttons.map { it.text.toString().replace("\u200B", "") })
        val density = compose.activity.resources.displayMetrics.density
        buttons.forEach {
            assertTrue(it.isFocusable && it.isClickable)
            assertTrue(it.measuredHeight >= (48 * density).toInt())
            val info = android.view.accessibility.AccessibilityNodeInfo.obtain()
            it.onInitializeAccessibilityNodeInfo(info)
            assertEquals(android.widget.Button::class.java.name, info.className)
        }
        // The row itself is not an item for screen readers: only its buttons are.
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, row.importantForAccessibility)
    }

    /** A long email wraps after "@" and "." rather than anywhere; screen readers hear it unchanged (reviewer, 2026-12-21). */
    @Test
    fun aLongEmailBreaksAtItsParts() {
        assertEquals("Write to aminath.\u200Bibrahim.\u200Bhithadhoo@\u200Bexample.\u200Bmv",
            mv.mns.ngo.ui.breakable("Write to aminath.ibrahim.hithadhoo@example.mv"))
        assertEquals("End.", mv.mns.ngo.ui.breakable("End."))
    }
}
