package mv.mns.ngo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import mv.mns.ngo.data.DocDesign
import mv.mns.ngo.data.OrgLook
import mv.mns.ngo.data.SignaturesSource
import mv.mns.ngo.ui.classes.ReportCardPdf
import mv.mns.ngo.ui.members.signatureFromStrokes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/** Signatures (owner, 2026-12-20): drawn or photographed, approved, and carried by the documents one signs. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SignaturesTest {
    @Test
    fun aDrawnSignature_becomesASmallPicture_cutToItsStrokes() {
        val png = signatureFromStrokes(listOf(listOf(Offset(20f, 50f), Offset(80f, 20f), Offset(140f, 60f)), listOf(Offset(150f, 30f), Offset(200f, 40f))),
            IntSize(400, 200))!!
        assertTrue(png.size <= mv.mns.ngo.data.PersonSignature.LIMIT)
        val bitmap = android.graphics.BitmapFactory.decodeByteArray(png, 0, png.size)
        assertTrue(bitmap.width < 400 && bitmap.height < 200)
        assertEquals(null, signatureFromStrokes(emptyList(), IntSize(400, 200)))
    }

    @Test
    fun aKeptVersion_isTheSameForTheSameSignature_andAnotherForAnother() {
        val a = byteArrayOf(1, 2, 3)
        assertEquals(SignaturesSource.idOf("a@x.mv", a), SignaturesSource.idOf("a@x.mv", a))
        assertNotEquals(SignaturesSource.idOf("a@x.mv", a), SignaturesSource.idOf("b@x.mv", a))
        assertNotEquals(SignaturesSource.idOf("a@x.mv", a), SignaturesSource.idOf("a@x.mv", byteArrayOf(1, 2, 4)))
    }

    @Test
    fun aReportCard_carriesWhoReleasedIt_theirPositionAndCommittee_andTheirSignature() {
        val sig = Bitmap.createBitmap(300, 80, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawLine(10f, 60f, 290f, 20f, Paint().apply { color = Color.BLACK; strokeWidth = 6f })
        }
        val png = ByteArrayOutputStream().also { sig.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val card = ReportCardPdf.Card("BVISM", "Report card", listOf("Student: Rugiyya Ahmed"), ReportCardPdf.Row("Part", "Weight", "Points", bold = true),
            listOf(ReportCardPdf.Row("Final exam", "50", "36")), ReportCardPdf.Row("Total", "100", "85.2", bold = true), listOf("Grade: A"),
            "Issued on 20 December 2026", rtl = false, signer = "Mohamed Nahil" to "Class manager, Education committee", signature = png)
        val pdf = ReportCardPdf.make(card, OrgLook(), DocDesign())
        File("build/test-documents").apply { mkdirs() }.resolve("report-card-signed.pdf").writeBytes(pdf)
        assertTrue(String(pdf, Charsets.ISO_8859_1).contains("/Subtype /Image") || String(pdf, Charsets.ISO_8859_1).contains("/Image"))
    }

    @Test
    fun aReportCard_asText_isReadable_eachPartWithItsPointsAndWeight() {
        // Owner, 2026-12-20: a teacher copies each student's card into a message.
        val card = ReportCardPdf.Card("BVISM", "Report card", listOf("Student: Rugiyya Ahmed", "Class: Arabic class"),
            ReportCardPdf.Row("Part", "Weight", "Points", bold = true),
            listOf(ReportCardPdf.Row("Final exam", "50", "36"), ReportCardPdf.Row("Test 1", "", "18 out of 20", indent = true)),
            ReportCardPdf.Row("Total", "100", "85.2", bold = true), listOf("Grade: A", "Classes attended: 96%"), "Issued on 20 December 2026.",
            rtl = false, signer = "Mohamed Nahil" to "Class manager, Education committee", outOf = "%1\$s out of %2\$s")
        // Each line a sentence with a full stop, so a voice pauses after each (owner, 2026-12-20); no list signs.
        assertEquals("""Report card, BVISM.

Student: Rugiyya Ahmed.
Class: Arabic class.

Final exam: 36 out of 50.
    Test 1: 18 out of 20.

Total: 85.2 out of 100.
Grade: A.
Classes attended: 96%.

Issued on 20 December 2026.
Mohamed Nahil, Class manager, Education committee.""", ReportCardPdf.text(card))
    }
}
