package mv.mns.ngo

import android.graphics.Bitmap
import mv.mns.ngo.data.DocDesign
import mv.mns.ngo.data.LookSource
import mv.mns.ngo.data.Looks
import mv.mns.ngo.data.OrgLook
import mv.mns.ngo.ui.classes.ReportCardPdf
import mv.mns.ngo.ui.documents.DocumentPdf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream

/** Documents in the organisation's look and each document's design: readable colours, kept versions, every layout. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class DesignsTest {

    @Test
    fun wordsOnAColourAreAlwaysReadable_andLightColoursAreNotUsedForWordsOnPaper() {
        assertEquals(0xFFFFFFFF.toInt(), Looks.textOn(Looks.NAVY))
        assertEquals(0xFF000000.toInt(), Looks.textOn(0xFFFFE08A.toInt()))
        assertTrue(Looks.readableOnPaper(Looks.NAVY))
        assertFalse(Looks.readableOnPaper(0xFFFFE08A.toInt()))
        assertEquals(21.0, Looks.contrast(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
        // Every colour offered by name reads well on white paper.
        assertTrue(Looks.COLOURS.all { Looks.readableOnPaper(it.second) })
    }

    @Test
    fun aColourCodeIsReadBack_andNonsenseIsNot() {
        assertEquals(Looks.TEAL, Looks.parse("#087f80"))
        assertEquals("#087F80", Looks.code(Looks.TEAL))
        assertEquals(null, Looks.parse("#08G"))
        assertEquals(null, Looks.parse("teal"))
    }

    @Test
    fun theSameLookIsKeptOnce_andAnyChangeIsANewVersion() {
        val look = OrgLook(letterhead = "Hithadhoo", footer = "bvism2010@gmail.com", logo = byteArrayOf(1, 2, 3))
        assertEquals(LookSource.idOf(look), LookSource.idOf(look.copy(logo = byteArrayOf(1, 2, 3))))
        assertNotEquals(LookSource.idOf(look), LookSource.idOf(look.copy(main = Looks.TEAL)))
        assertNotEquals(LookSource.idOf(look), LookSource.idOf(look.copy(logo = byteArrayOf(1, 2, 4))))
    }

    @Test
    fun aDesignShowsEveryPartUntilOneIsTurnedOff_andIsReadBackAsSaved() {
        val d = DocDesign(Looks.MODERN).showing(Looks.PART_LOGO, false)
        assertFalse(d.shows(Looks.PART_LOGO))
        assertTrue(d.shows(Looks.PART_FOOTER))
        assertEquals(d, DocDesign.read(d.stored()))
        assertEquals(DocDesign(), DocDesign.read(mapOf("layout" to "nonsense")))
    }

    @Test
    fun everyLayoutMakesAPdf_withTheLogo_andALongDocumentRunsOnToMorePages() {
        val logo = ByteArrayOutputStream().also { Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val look = OrgLook(logo = logo, letterhead = "Hithadhoo\nAddu City", footer = "bvism2010@gmail.com")
        Looks.LAYOUTS.forEach { layout ->
            val body: DocumentPdf.Writer.() -> Unit = {
                title("Reference letter")
                repeat(80) { text("A paragraph of the letter, long enough to fill the page in time.") }
                signatures(listOf("Ahmed Hassan" to "President"))
            }
            assertTrue(layout, DocumentPdf.pageCount(look, DocDesign(layout), "BVISM", rtl = false, body) >= 2)
            val first = DocumentPdf.firstPage(look, DocDesign(layout), "BVISM", rtl = false, scale = 1f, body = body)
            assertEquals(DocumentPdf.WIDTH, first.width)
            // The Modern layout's band is the main colour at the top; the others start on white paper.
            assertEquals(layout, if (layout == Looks.MODERN) Looks.NAVY else 0xFFFFFFFF.toInt(), first.getPixel(4, 4))
        }
    }

    @Test
    fun aReportCardIsDrawnByTheSamePainter() {
        val card = ReportCardPdf.Card("BVISM", "Report card", listOf("Student: Ali"), ReportCardPdf.Row("Part", "Weight", "Points"),
            listOf(ReportCardPdf.Row("Exam", "60", "54")), ReportCardPdf.Row("Total", "100", "90"), listOf("Grade: A"), "Issued", rtl = false)
        assertEquals(Looks.TEAL, ReportCardPdf.firstPage(card, OrgLook(main = Looks.TEAL), DocDesign(Looks.MODERN), scale = 1f).getPixel(4, 4))
    }
}
