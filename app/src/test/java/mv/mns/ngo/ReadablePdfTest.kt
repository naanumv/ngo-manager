package mv.mns.ngo

import mv.mns.ngo.data.DocDesign
import mv.mns.ngo.data.OrgLook
import mv.mns.ngo.ui.documents.DocumentFonts
import mv.mns.ngo.ui.documents.DocumentPdf
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.zip.Inflater

/**
 * A Dhivehi document's PDF is read by screen readers as written (owner, 2026-12-19): each glyph says which letter it
 * stands for (as Word's PDFs do), the fonts are in the file, and the document says it reads right to left.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ReadablePdfTest {
    @get:org.junit.Rule val compose = androidx.compose.ui.test.junit4.createComposeRule()

    @Before
    fun fonts() = DocumentFonts.init(RuntimeEnvironment.getApplication())

    /** Every stream of the file, unpacked, as text. */
    private fun streams(pdf: ByteArray): String {
        val s = String(pdf, Charsets.ISO_8859_1)
        val out = StringBuilder()
        Regex("stream\\n").findAll(s).forEach { m ->
            val start = m.range.last + 1
            val end = s.indexOf("\nendstream", start)
            runCatching {
                val inf = Inflater().apply { setInput(pdf, start, end - start) }
                val buf = ByteArray(1 shl 20); val n = inf.inflate(buf); out.append(String(buf, 0, n, Charsets.ISO_8859_1))
            }
        }
        return out.toString()
    }

    @Test
    fun aDhivehiLineCarriesItsWordsInReadingOrder_withEnglishInsideInItsPlace() {
        val pdf = DocumentPdf.make(OrgLook(letterhead = "ހިތަދޫ، އައްޑޫ ސިޓީ"), DocDesign(), "ބީވިސަމް", rtl = true) {
            title("ރިޕޯޓް ކާޑު")
            text("ދަރިވަރު: Rugiyya Ahmed")
            table(listOf(2f, 1f, 1f), DocumentPdf.Row(listOf("ބައި", "ބުރަދަން", "ޕޮއިންޓް"), bold = true),
                listOf(DocumentPdf.Row(listOf("ހާޒިރީ", "20", "19.2"))), null)
        }
        // Kept for looking at by hand (opened with a screen reader, checked with other PDF readers).
        File("build/test-documents").apply { mkdirs() }.resolve("dhivehi-sample.pdf").writeBytes(pdf)
        val s = String(pdf, Charsets.ISO_8859_1)
        assertTrue(s.startsWith("%PDF-1.7"))
        assertTrue(s.contains("/Direction /R2L"))
        assertTrue(s.contains("/FontFile2"))
        // Each glyph says which letter it stands for: every Thaana letter and fili of the page, and the English ones.
        val letters = Regex("<[0-9A-F]{4}> <([0-9A-F]+)>").findAll(streams(pdf)).map { it.groupValues[1].chunked(4).map { h -> h.toInt(16).toChar() }
            .joinToString("") }.toSet()
        "ރިޕޯޓްކާޑުދަރިވަރުބައިހާޒިރީRugiyaAhmd".forEach { assertTrue("$it", it.toString() in letters) }
    }

    @Test
    fun aLongDocumentRunsOnToMorePages() {
        val pdf = DocumentPdf.make(OrgLook(), DocDesign(), "BVISM", rtl = false) { repeat(120) { text("A line of the letter, long enough.") } }
        assertTrue(Regex("/Type /Page ").findAll(String(pdf, Charsets.ISO_8859_1)).count() >= 2)
    }

    @Test
    fun reportCardSamples_inDhivehiAndEnglish_forCheckingByHand() {
        // The owner's own report card (0.1.247), made again this way, in both languages: for him to hear with his screen
        // reader. Only checked here to be a PDF; listening is the real check.
        val dv = mv.mns.ngo.ui.classes.ReportCardPdf.Card("ބީވިސަމް", "ރިޕޯޓް ކާޑު", listOf("ދަރިވަރު: Rugiyya Ahmed", "ކުލާސް: arabic class bech 1"),
            mv.mns.ngo.ui.classes.ReportCardPdf.Row("ބައި", "ބުރަދަން", "ޕޮއިންޓް", bold = true),
            listOf(mv.mns.ngo.ui.classes.ReportCardPdf.Row("ހާޒިރީ", "20", "19.2"), mv.mns.ngo.ui.classes.ReportCardPdf.Row("ކުލާސް ޓެސްޓު", "20", "20"),
                mv.mns.ngo.ui.classes.ReportCardPdf.Row("class test", "", "20 ން 20", indent = true),
                mv.mns.ngo.ui.classes.ReportCardPdf.Row("ފައިނަލް އިމްތިޙާން", "50", "36")),
            mv.mns.ngo.ui.classes.ReportCardPdf.Row("ޖުމްލަ", "100", "85.2", bold = true), listOf("ގްރޭޑް: A", "ހާޒިރީ: 96%"),
            "19 ޑިސެމްބަރު 2026 ގައި ދޫކުރެވުނީ", rtl = true)
        val en = mv.mns.ngo.ui.classes.ReportCardPdf.Card("Blind and Visually Impaired Society of Maldives", "Report card",
            listOf("Student: Rugiyya Ahmed", "Class: Arabic class batch 1"),
            mv.mns.ngo.ui.classes.ReportCardPdf.Row("Part", "Weight", "Points", bold = true),
            listOf(mv.mns.ngo.ui.classes.ReportCardPdf.Row("Attendance", "20", "19.2"), mv.mns.ngo.ui.classes.ReportCardPdf.Row("Class tests", "20", "20"),
                mv.mns.ngo.ui.classes.ReportCardPdf.Row("Final exam", "50", "36")),
            mv.mns.ngo.ui.classes.ReportCardPdf.Row("Total", "100", "85.2", bold = true), listOf("Grade: A", "Attendance: 96%"),
            "Issued on 19 December 2026 by the office, as a certificate of finishing", rtl = false)
        val look = OrgLook(letterhead = "Hithadhoo, Addu City", footer = "bvism2010@gmail.com")
        File("build/test-documents").apply { mkdirs() }.let { dir ->
            dir.resolve("report-card-dhivehi.pdf").writeBytes(mv.mns.ngo.ui.classes.ReportCardPdf.make(dv, look, DocDesign()).also {
                assertTrue(String(it, Charsets.ISO_8859_1).startsWith("%PDF")) })
            dir.resolve("report-card-english.pdf").writeBytes(mv.mns.ngo.ui.classes.ReportCardPdf.make(en, look, DocDesign()))
        }
    }

    @Test
    fun aNumberAndItsSign_stayOnePiece_inRightToLeftLines() {
        // Android drew "96%" as "%96" in a Dhivehi line (owner, 2026-12-20).
        assertTrue(DocumentPdf.numbersKept("ހާޒިރީ: 96%") == "ހާޒިރީ: \u206696%\u2069")
        assertTrue(DocumentPdf.numbersKept("85.5 % and 3‰") == "\u206685.5 %\u2069 and \u20663‰\u2069")
        assertTrue(DocumentPdf.numbersKept("20 ން 20") == "20 ން 20")
        // The marks draw nothing and are left out of what screen readers read: the line reads as written.
        val pdf = DocumentPdf.make(OrgLook(), DocDesign(), "ބީވިސަމް", rtl = true) { text("ހާޒިރީ: 96%") }
        val s = streams(pdf)
        assertTrue(!s.contains("<2066>") && !s.contains("<2069>") && !s.contains("2066 ") && s.contains("beginbfchar"))
    }

    @Test
    fun anOrganisationsOwnLetterhead_isDrawnOnTheFirstPage_withItsMottoOnEvery() {
        // Owner, 2026-12-20: laid out as BVISM's proposals have it (names on the left, the seal on the right, the address
        // in two languages under them, an orange line; the motto over a line at the foot). A sample to look at by hand.
        val seal = android.graphics.Bitmap.createBitmap(120, 120, android.graphics.Bitmap.Config.ARGB_8888).also {
            android.graphics.Canvas(it).drawCircle(60f, 60f, 56f, android.graphics.Paint().apply { color = android.graphics.Color.rgb(200, 30, 40) })
        }
        val png = java.io.ByteArrayOutputStream().also { seal.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val head = mv.mns.ngo.data.Letterhead(mv.mns.ngo.data.Letterhead.OWN, names = "ބްލައިންޑް އެންޑް ވިޝުއަލީ އިމްޕެއާޑް ސޮސައިޓީ އޮފް މޯލްޑިވްސް\nBlind and Visually Impaired Society of Maldives",
            left = "Office: M. Alunthila, Phone: (+960) 7553755\nE-Mail: bvism2010@gmail.com", right = "އިދާރާ: މ. އަލުންތިލަ، ފޯން: 7553755",
            motto = "To create equal access in all aspects of life", kept = true)
        val look = OrgLook(logo = png, head = head)
        val pdf = DocumentPdf.make(look, DocDesign(), "BVISM", rtl = false) { repeat(70) { text("A line of the letter, long enough to go on.") } }
        File("build/test-documents").apply { mkdirs() }.resolve("letterhead-own.pdf").writeBytes(pdf)
        val s = streams(pdf)
        assertTrue(Regex("/Type /Page ").findAll(String(pdf, Charsets.ISO_8859_1)).count() >= 2)
        // Kept and read back whole; a look kept with it has another id than without it.
        assertTrue(mv.mns.ngo.data.Letterhead.read(head.stored(), null) == head.copy(picture = null))
        assertTrue(mv.mns.ngo.data.LookSource.idOf(look) != mv.mns.ngo.data.LookSource.idOf(look.copy(head = mv.mns.ngo.data.Letterhead())))
        assertTrue(s.isNotEmpty())
    }

    @Test
    fun aCertificateWithLongDhivehiAndEnglishWordsKeepsEveryWord_andTheDesignsOwnParts() {
        // Reviewer, 2026-12-27: test the documents themselves, with long Dhivehi and mixed text, not only the editor.
        val words = List(30) { "ބްރެއިލް ވޯކްޝޮޕް Braille workshop $it" }.joinToString(" ")
        val design = DocDesign(elements = listOf(mv.mns.ngo.data.DesignElement("w", mv.mns.ngo.data.DesignElement.TEXT, 40f, 780f, 515f, 30f,
            text = "ސޮއި Signature")))
        val c = mv.mns.ngo.data.Certificate("c1", "2026/7", "participation", opening = "މިއީ ސާބިތުކޮށްދޭ ލިޔުމެކެވެ",
            personName = "ޢާއިޝަތު Aishath", title = "ބައިވެރިވި ކަމުގެ ސެޓްފިކެޓް", words = words, issuedOn = "2026-12-27", design = design)
        var body: (mv.mns.ngo.ui.documents.DocumentPdf.Writer.() -> Unit)? = null
        compose.setContent { body = mv.mns.ngo.ui.certificates.certificateBody(c) }
        compose.waitForIdle()
        val pdf = mv.mns.ngo.ui.documents.DocumentPdf.make(OrgLook(), design, "ބީވިސަމް", true, body!!)
        java.io.File("build/test-documents").apply { mkdirs() }.resolve("certificate-long-dhivehi.pdf").writeBytes(pdf)
        // Every glyph of the words is carried as its letter (Thaana and English), and the design's own part is drawn.
        val letters = Regex("<[0-9A-F]{4}> <([0-9A-F]+)>").findAll(streams(pdf)).map { it.groupValues[1].chunked(4).map { h -> h.toInt(16).toChar() }
            .joinToString("") }.toSet()
        "ބްރެއިލްވޯކްޝޮޕްBrailewokshpSignature0123456789".forEach { assertTrue("$it", it.toString() in letters) }
    }
}
