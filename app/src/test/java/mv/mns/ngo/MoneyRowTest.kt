package mv.mns.ngo

import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.ui.ClassicList
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** A money entry in a list (reviewer, 2026-12-21): one item, the sentence said; amount beside, or under at large text. */
@RunWith(RobolectricTestRunner::class)
class MoneyRowTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val waiting = ClassicRow.Money("e1", "Addu Taxi", "600.00 MVR", ClassicRow.OUT, "Waiting for approval", "Dec 20, 2026 · Travel · Cash box",
        "Waiting for approval. Dec 20, 2026. Paid Addu Taxi 600.00 MVR from Cash box. Travel and transport", "Open") {}

    private fun row(): LinearLayout {
        compose.setContent { NgoTheme { ClassicList(listOf(waiting)) } }
        val list = compose.classicList()
        return list.adapter.getView(0, null, list) as LinearLayout
    }

    @Test
    fun oneItem_saidAsItsSentence_withItsAmountAndState() {
        val box = row()
        assertEquals(waiting.spoken, box.contentDescription)
        assertTrue(box.isFocusable)
        // Its parts are pictures and words for the eye only: not items of their own.
        (0 until box.childCount).forEach { assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, box.getChildAt(it).importantForAccessibility) }
        val words = (box.getChildAt(0) as TextView).text.toString()
        assertTrue(words, words.startsWith("Addu Taxi\nWaiting for approval\nDec 20, 2026"))
        val amount = box.getChildAt(1) as TextView
        assertEquals(View.VISIBLE, amount.visibility)
        assertEquals("\u2212600.00 MVR", amount.text.toString())
    }

    @Test
    fun atLargeText_theAmountGoesUnderTheWords() {
        RuntimeEnvironment.setFontScale(2f)
        val box = row()
        assertEquals(View.GONE, box.getChildAt(1).visibility)
        assertTrue((box.getChildAt(0) as TextView).text.endsWith("\u2212600.00 MVR"))
        assertFalse(box.getChildAt(1).isShown)
    }
}
