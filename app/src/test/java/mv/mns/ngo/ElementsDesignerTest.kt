package mv.mns.ngo


import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.foundation.verticalScroll
import mv.mns.ngo.data.DesignElement
import mv.mns.ngo.data.DocDesign
import mv.mns.ngo.data.Looks
import mv.mns.ngo.data.OrgLook
import mv.mns.ngo.ui.documents.DocumentFonts
import mv.mns.ngo.ui.documents.DocumentPdf
import mv.mns.ngo.ui.documents.ElementsEditor
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Designing on the page (owner, 2026-12-20): words in any font, lines, shapes, pictures, moved and sized by drag or buttons. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ElementsDesignerTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun fonts() = DocumentFonts.init(RuntimeEnvironment.getApplication())

    private fun tap(words: String) = compose.onNode(hasText(words) and hasClickAction()).also { runCatching { it.performScrollTo() } }.performClick()

    private val words = DesignElement("e1", DesignElement.TEXT, 120f, 300f, 360f, 60f, text = "Certificate of Merit", font = Looks.SCRIPT, size = 40f,
        colour = 0xFF8A6A12.toInt(), align = DesignElement.CENTRE)

    @Test
    fun partsAreKeptAndReadBack_andStayOnThePage() {
        val all = listOf(words, DesignElement("e2", DesignElement.BOX, 40f, 40f, 515f, 762f, thickness = 3f, colour = Looks.NAVY, fill = null),
            DesignElement("e3", DesignElement.CIRCLE, 250f, 600f, 90f, 90f, fill = 0xFFF2F2F2.toInt()), DesignElement("e4", DesignElement.LINE, 150f, 420f, 300f, 0f, italic = true))
        assertEquals(all, DesignElement.readAll(DesignElement.storedAll(all)))
        assertEquals(DocDesign(elements = all), DocDesign.read(DocDesign(elements = all).stored()))
        // Dragged off the page, it is kept on it.
        val off = words.copy(x = 560f, y = -40f).placed()
        assertEquals(595f - 360f, off.x)
        assertEquals(0f, off.y)
    }

    @Test
    fun aDesignedCertificate_drawsEveryPart_aSampleToLookAt() {
        val design = DocDesign(Looks.SIMPLE, elements = listOf(words,
            DesignElement("h", DesignElement.TEXT, 120f, 380f, 360f, 30f, text = "Aishath Ali", font = Looks.HANDWRITING, size = 28f, bold = true, align = DesignElement.CENTRE),
            DesignElement("c", DesignElement.TEXT, 120f, 430f, 360f, 30f, text = "with gratitude", font = Looks.CASUAL, size = 22f, italic = true, align = DesignElement.CENTRE),
            DesignElement("b", DesignElement.BOX, 30f, 30f, 535f, 782f, thickness = 4f, colour = 0xFF8A6A12.toInt()),
            DesignElement("o", DesignElement.CIRCLE, 262f, 560f, 70f, 70f, colour = 0xFF8A6A12.toInt(), fill = 0xFFFFF4D6.toInt())))
        val pdf = DocumentPdf.make(OrgLook(), design, "BVISM", rtl = false) { text("") }
        File("build/test-documents").apply { mkdirs() }.resolve("designed-page.pdf").writeBytes(pdf)
        assertTrue(String(pdf, Charsets.ISO_8859_1).startsWith("%PDF"))
    }

    @Test
    fun withTheButtons_aPartIsAdded_movedAndTakenOff_withoutThePagePicture() {
        val saved = mutableListOf<List<DesignElement>>()
        compose.setContent { NgoTheme { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            ElementsEditor(DocDesign(), OrgLook(), "BVISM", enabled = true, body = {}) { saved += it }
        } } }
        tap("Add a line")
        assertEquals(DesignElement.LINE, saved.last().single().kind)
        tap("From the left, 5 more")
        assertEquals(155f, saved.last().single().x)
        tap("Done")
        tap("Take it off")
        assertEquals(emptyList<DesignElement>(), saved.last())
    }

    @Test
    fun undoRedo_layers_andAnExactPositionTyped() {
        val saved = mutableListOf<List<DesignElement>>()
        compose.setContent { NgoTheme { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            ElementsEditor(DocDesign(), OrgLook(), "BVISM", enabled = true, body = {}) { saved += it }
        } } }
        tap("Add a line")
        // An exact place typed: applied once typing pauses.
        compose.type("From the left", "72")
        compose.mainClock.advanceTimeBy(1000); compose.waitForIdle()
        assertEquals(72f, saved.last().single().x)
        tap("Done")
        tap("Add a box")
        val box = saved.last().last().id
        // The box is on top (layer 2 of 2): sent backward, it is drawn under the line.
        tap("Send backward")
        assertEquals(box, saved.last().first().id)
        tap("Done")
        tap("Undo")
        assertEquals(box, saved.last().last().id)
        tap("Redo")
        assertEquals(box, saved.last().first().id)
    }

    @Test
    fun aDrawing_isKeptInItsBox_movesAndSizesWithIt_andIsDrawn() {
        // Drawn on a page picture 297.5 wide (half the page): a stroke from (50, 100) to (150, 50) in picture points.
        val d = mv.mns.ngo.ui.documents.drawingOf(listOf(listOf(androidx.compose.ui.geometry.Offset(50f, 100f), androidx.compose.ui.geometry.Offset(150f, 50f))),
            androidx.compose.ui.unit.IntSize(297, 420))!!
        assertEquals(DesignElement.DRAWING, d.kind)
        assertEquals(100f, d.x, 1f); assertEquals(100f, d.y, 1f); assertEquals(200f, d.w, 2f); assertEquals(100f, d.h, 2f)
        assertEquals(listOf(listOf(0f to 1f, 1f to 0f)), d.strokes.map { st -> st.map { (a, b) -> Math.round(a).toFloat() to Math.round(b).toFloat() } })
        val back = DesignElement.readAll(DesignElement.storedAll(listOf(d))).single()
        assertEquals(d.strokes.flatten().size, back.strokes.flatten().size)
        val pdf = DocumentPdf.make(OrgLook(), DocDesign(elements = listOf(d.copy(thickness = 3f))), "BVISM", rtl = false) { text("") }
        File("build/test-documents").apply { mkdirs() }.resolve("designed-drawing.pdf").writeBytes(pdf)
        assertTrue(String(pdf, Charsets.ISO_8859_1).startsWith("%PDF"))
    }
}
