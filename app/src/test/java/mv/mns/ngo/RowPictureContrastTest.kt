package mv.mns.ngo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.graphics.ColorUtils
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import mv.mns.ngo.ui.ClassicList
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * A row's picture and its "opens" arrow stand out from what is behind them in both themes (reviewer, 2026-12-21: they
 * were drawn black, nearly invisible in the dark theme). At least 3 to 1, the WCAG contrast for pictures that matter.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RowPictureContrastTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var shown by androidx.compose.runtime.mutableStateOf<Pair<Boolean, Int>?>(null)

    /** One screen per test, shown again for each theme and colour (a new key: the row is made afresh). */
    private fun check(dark: Boolean, accent: Int = 0) {
        if (shown == null) compose.setContent { shown?.let { (d, a) -> androidx.compose.runtime.key(d, a) { NgoTheme(dark = d) {
            ClassicList(listOf(ClassicRow.Item("a", "Payments", "2 waiting", "Open", R.drawable.ic_nav_inbox, a) {})) } } } }
        shown = dark to accent
        compose.waitForIdle()
        fun walk(v: android.view.View): List<android.view.View> =
            listOf(v) + ((v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).flatMap { walk(g.getChildAt(it)) } } ?: emptyList())
        val row = walk(compose.activity.window.decorView).filterIsInstance<android.widget.TextView>().first { it.text.startsWith("Payments") }
        val bmp = Bitmap.createBitmap(row.width, row.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { row.draw(Canvas(bmp)) }
        val (badge, _, arrow, _) = row.compoundDrawablesRelative
        // The badge sits at the start, the arrow at the end, both centred on the row's height.
        assertTrue("picture, dark=$dark", strongest(bmp, row.paddingStart, badge.bounds.width()) >= 3.0)
        assertTrue("arrow, dark=$dark", strongest(bmp, row.width - row.paddingEnd - arrow.bounds.width(), arrow.bounds.width()) >= 3.0)
    }

    /** The highest contrast between the most common colour of a square (what is behind) and any colour in it. */
    private fun strongest(bmp: Bitmap, left: Int, size: Int): Double {
        val top = (bmp.height - size) / 2
        val colours = (left until left + size).flatMap { x -> (top until top + size).map { y -> bmp.getPixel(x, y) } }
            .filter { Color.alpha(it) == 255 }
        val back = colours.groupingBy { it }.eachCount().maxBy { it.value }.key
        return colours.maxOf { ColorUtils.calculateContrast(it, back) }
    }

    @Test
    fun light() = check(dark = false)

    @Test
    fun dark() = check(dark = true)

    /** Every colour a tool or a setting has, in both themes. */
    @Test
    fun everyColourGiven() {
        val colours = listOf("notices", "notes", "groups", "activities", "members", "finance", "tasks", "reports", "access", "history", "other")
            .map { mv.mns.ngo.ui.home.toolAccent(it) } + mv.mns.ngo.ui.home.SettingColour.let { listOf(it.PERSON, it.CERTIFICATES,
            it.APPEARANCE, it.ACCESSIBILITY, it.NOTIFICATIONS, it.HOME, it.LANGUAGE, it.ORGANISATION, it.UPDATES, it.SIGNATURES) }
        colours.forEach { c -> check(dark = false, accent = c); check(dark = true, accent = c) }
    }
}
