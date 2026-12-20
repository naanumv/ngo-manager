package mv.mns.ngo

import mv.mns.ngo.data.DocDesign
import mv.mns.ngo.data.OrgLook
import mv.mns.ngo.ui.documents.DocumentFonts
import mv.mns.ngo.ui.reports.AnnualReportPdf
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The annual report as an official PDF (owner, 2026-12-20): cover, contents with pages, sections on their own pages. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AnnualReportPdfTest {
    @Before
    fun fonts() = DocumentFonts.init(RuntimeEnvironment.getApplication())

    @Test
    fun anOfficialReport_withCoverContentsAndNumberedSections() {
        val parts = listOf(
            "1. About the organisation" to "Blind and Visually Impaired Society of Maldives works since 2010 for the rights of persons with visual impairments.",
            "2. Activities" to "Awareness camps:\n• Hithadhoo, 12 March\n• Feydhoo, 20 June\n\n" + List(30) { "The camp gave training in daily living skills and mobility." }.joinToString("\n"),
            "3. Finance" to "Money received:\nGiver | Amount (MVR)\nDhiraagu | 30,000\nOoredoo | 15,000\nTotal | 45,000",
            "4. Approval" to "Approved by the general meeting on 20 December 2026.")
        val pdf = AnnualReportPdf.make(OrgLook(), DocDesign(), "BVISM", "Annual report 2025", listOf("Registration number R-123"), parts,
            AnnualReportPdf.Words("Contents", "Section", "Page"), rtl = false)
        File("build/test-documents").apply { mkdirs() }.resolve("annual-report-official.pdf").writeBytes(pdf)
        // Cover, contents, then each section on its own page (the activities run to two).
        assertTrue(Regex("/Type /Page[^s]").findAll(String(pdf, Charsets.ISO_8859_1)).count() >= 7)
    }

    @Test
    fun designedParts_goOnTheirPages_aFrameOnEvery_aSealOnTheCover_aHeadingAfterIt() {
        val frame = mv.mns.ngo.data.DesignElement("f", mv.mns.ngo.data.DesignElement.BOX, 25f, 25f, 545f, 792f, thickness = 2f, pages = mv.mns.ngo.data.DesignElement.EVERY)
        val seal = mv.mns.ngo.data.DesignElement("s", mv.mns.ngo.data.DesignElement.CIRCLE, 247f, 520f, 100f, 100f, fill = 0xFFFFF4D6.toInt())
        val heading = mv.mns.ngo.data.DesignElement("h", mv.mns.ngo.data.DesignElement.TEXT, 300f, 40f, 250f, 20f, text = "Annual report 2025",
            size = 9f, align = mv.mns.ngo.data.DesignElement.END, pages = mv.mns.ngo.data.DesignElement.AFTER_FIRST)
        assertTrue(frame.on(1) && frame.on(5) && seal.on(1) && !seal.on(2) && !heading.on(1) && heading.on(3))
        val all = listOf(frame, seal, heading)
        org.junit.Assert.assertEquals(all, mv.mns.ngo.data.DesignElement.readAll(mv.mns.ngo.data.DesignElement.storedAll(all)))
        val pdf = AnnualReportPdf.make(OrgLook(), DocDesign(elements = all), "BVISM", "Annual report 2025", emptyList(),
            listOf("1. About" to "Words.", "2. Finance" to "Giver | Amount\nDhiraagu | 30,000"), AnnualReportPdf.Words("Contents", "Section", "Page"), rtl = false)
        File("build/test-documents").apply { mkdirs() }.resolve("annual-report-designed.pdf").writeBytes(pdf)
        assertTrue(Regex("/Type /Page[^s]").findAll(String(pdf, Charsets.ISO_8859_1)).count() == 4)
    }
}
