package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Display
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.theme.NgoTheme
import mv.mns.ngo.ui.theme.Palettes
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The app's look (2026-12-12 design pass): every text readable on what it sits on, in the four looks; and pictures of
 * the shared parts of every screen, in light and dark, at the usual and the largest text size, kept by the check on
 * GitHub to be looked at (app/build/screens).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// A tall phone, so a whole list of the shared parts is in one picture.
@org.robolectric.annotation.Config(qualifiers = "w400dp-h1500dp")
class DesignTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun backToTheUsualLook() {
        Display.setTheme(compose.activity, Display.AS_PHONE)
        Display.setTextScale(compose.activity, 1f)
    }

    /** WCAG's contrast ratio of two colours. */
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun assertReadable(what: String, text: Color, on: Color, least: Double = 4.5) =
        assertTrue("$what: ${"%.2f".format(contrast(text, on))}", contrast(text, on) >= least)

    @Test
    fun everyTextIsReadableOnWhatItSitsOn() {
        Palettes.schemes.forEachIndexed { i, c ->
            assertReadable("$i words on the page", c.onBackground, c.background)
            assertReadable("$i main button", c.onPrimary, c.primary)
            assertReadable("$i quiet button", c.onSecondaryContainer, c.secondaryContainer)
            assertReadable("$i a problem", c.onErrorContainer, c.errorContainer)
            assertReadable("$i headings", c.primary, c.background)
            // Red words on the page: error lines and the red-edged actions that remove or end something.
            assertReadable("$i red words", c.error, c.background)
            assertReadable("$i an edge", c.outline, c.background, least = 3.0)
        }
        listOf(Palettes.light, Palettes.dark, Palettes.lightHigh, Palettes.darkHigh).forEachIndexed { i, t ->
            assertReadable("$i good", t.good, t.goodBack)
            assertReadable("$i to look at", t.warn, t.warnBack)
        }
    }

    private val rows = listOf(
        ClassicRow.Line("about", "Teachers: Ali Amjad. Saturdays and Mondays, 8 pm. Started 3 Dec 2026."),
        ClassicRow.Line("good", "Present at 20 of 25 sessions (80%). May sit the final exam.", tone = ClassicRow.GOOD),
        ClassicRow.Line("warn", "2 days on the timetable not marked: 5 Dec; 7 Dec.", tone = ClassicRow.WARN),
        ClassicRow.Line("error", "Could not save. Check the connection and try again.", error = true),
        ClassicRow.Heading("h", "Your class"),
        ClassicRow.Item("days", "Your attendance", "Attendance 80% (20 of 25 sessions).", "Open", R.drawable.ic_tool_activities) {},
        ClassicRow.Item("tests", "Class tests", "2 marked, the latest 85 out of 100.", "Open", R.drawable.ic_tool_reports) {},
        ClassicRow.Toggle("t", "Show attendance to students", "They see their own days.", checked = true) {},
        ClassicRow.Choice("term", "Term shown", listOf("1" to "2026, now"), "1") {},
        ClassicRow.Action("add", "Add a member", ClassicRow.FILLED) {},
        ClassicRow.Action("change", "Change the note") {},
        ClassicRow.Action("remove", "Remove the note", ClassicRow.DANGER) {},
        ClassicRow.Action("back", "Back to the classes") {})

    private fun picture(name: String) {
        compose.waitForIdle()
        val folder = File("build/screens").apply { mkdirs() }
        // Drawn as Android draws the window (Compose and the lists alike), into a picture.
        val window = compose.activity.window.decorView
        val bitmap = android.graphics.Bitmap.createBitmap(window.width, window.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { window.draw(android.graphics.Canvas(bitmap)) }
        File(folder, "$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun picturesOfTheSharedParts() {
        val look = androidx.compose.runtime.mutableStateOf(0)
        compose.setContent {
            androidx.compose.runtime.key(look.value) {
                NgoTheme {
                    if (look.value % 2 == 0) ClassicPage(top = { mv.mns.ngo.ui.home.PageHeading("Arabic class batch 1") }, rows = rows)
                    else Page(top = { mv.mns.ngo.ui.home.PageHeading("Settings") }) {
                        SectionTitle("Accessibility")
                        StatusText("Could not save. Check the connection and try again.", isError = true)
                        StatusText("Saved.", isError = false)
                    }
                }
            }
        }
        var n = 0
        for (theme in listOf(Display.LIGHT, Display.DARK)) for (scale in listOf(1f, 1.5f)) for (kind in listOf("list", "page")) {
            Display.setTheme(compose.activity, theme)
            Display.setTextScale(compose.activity, scale)
            look.value = n++ * 2 + if (kind == "list") 0 else 1
            picture("$kind-$theme-$scale")
        }
    }

    @org.junit.Test
    fun aPartIsPlacedByAnEdgeOrTheMiddleOfThePage() {
        val e = mv.mns.ngo.data.DesignElement("e", mv.mns.ngo.data.DesignElement.TEXT, 10f, 10f, 195f, 42f)
        org.junit.Assert.assertEquals(200f, e.aligned(mv.mns.ngo.data.DesignElement.ALIGN_CENTRE).x, 0.01f)
        org.junit.Assert.assertEquals(360f, e.aligned(mv.mns.ngo.data.DesignElement.ALIGN_RIGHT).x, 0.01f)
        org.junit.Assert.assertEquals(400f, e.aligned(mv.mns.ngo.data.DesignElement.ALIGN_MIDDLE).y, 0.01f)
        org.junit.Assert.assertEquals(760f, e.aligned(mv.mns.ngo.data.DesignElement.ALIGN_BOTTOM).y, 0.01f)
        // Always kept on the paper, however wide.
        val wide = e.copy(w = 595f).aligned(mv.mns.ngo.data.DesignElement.ALIGN_RIGHT)
        org.junit.Assert.assertEquals(0f, wide.x, 0.01f)
    }
}
