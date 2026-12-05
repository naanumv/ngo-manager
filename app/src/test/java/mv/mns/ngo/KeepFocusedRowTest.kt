package mv.mns.ngo

import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import android.widget.ListView
import androidx.test.core.app.ApplicationProvider
import mv.mns.ngo.ui.KeepFocusedRow
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The row a screen reader is on is kept for that row while the list scrolls, so it is not reused to show another
 * row's words (owner, 2026-12-05: scrolling back with TalkBack landed on or read a button instead of moving on).
 */
@RunWith(RobolectricTestRunner::class)
class KeepFocusedRowTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val list = ListView(context)
    private val keep = KeepFocusedRow()

    private fun event(type: Int) = AccessibilityEvent.obtain(type)
    private fun focus(row: View) = keep.onRequestSendAccessibilityEvent(list, row, event(AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED))
    private fun clear(row: View) = keep.onRequestSendAccessibilityEvent(list, row, event(AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED))

    @Test
    fun onlyTheFocusedRowIsKept_andLetGoWhenTheFocusMoves() {
        val first = FrameLayout(context)
        val second = FrameLayout(context)
        focus(first)
        assertEquals(true, first.hasTransientState())
        // Focus moved on: the row left is let go even when its "cleared" never came (it was out of the list).
        focus(second)
        assertEquals(false, first.hasTransientState())
        assertEquals(true, second.hasTransientState())
        // Said twice on the same row, it is still let go by one "cleared".
        focus(second)
        clear(second)
        assertEquals(false, second.hasTransientState())
        // A "cleared" from a row not kept changes nothing.
        clear(first)
        assertEquals(false, first.hasTransientState())
    }
}
