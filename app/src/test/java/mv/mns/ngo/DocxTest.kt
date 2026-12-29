package mv.mns.ngo

import mv.mns.ngo.data.Docx
import mv.mns.ngo.data.ReportImport
import mv.mns.ngo.data.ReportSection
import mv.mns.ngo.ui.home.SharedContent
import mv.mns.ngo.ui.reports.reportDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipInputStream

/** Word files are real .docx files (owner, 2026-12-29: the old ".doc" web pages were refused as "not a Word file"). */
class DocxTest {
    private fun parts(docx: ByteArray): Map<String, String> = ZipInputStream(docx.inputStream()).use { z ->
        generateSequence { z.nextEntry }.associate { it.name to z.readBytes().toString(Charsets.UTF_8) }
    }

    @Test
    fun aReportBecomesARealWordFileWithHeadingsTablesAndRightToLeft() {
        val html = reportDocument("ބީވީއައިއެސްއެމް 2026", listOf("1. ޖަމްޢިއްޔާ" to "ފުރަތަމަ ބައި\nދެވަނަ ބައި",
            "7. Finance" to "Money received | Amount\n1. Sponsorship | \nBank of Maldives | 100,000.00 MVR\n• One & two"), "Draft, not yet approved")
        val docx = Docx.fromHtml(html)
        File("build/shots").mkdirs(); File("build/shots/report.docx").writeBytes(docx)
        val files = parts(docx)
        assertTrue(files.keys.containsAll(listOf("[Content_Types].xml", "word/document.xml", "word/styles.xml", "_rels/.rels")))
        val doc = files.getValue("word/document.xml")
        assertTrue(doc.contains("<w:pStyle w:val=\"Title\"/>") && doc.contains("<w:pStyle w:val=\"Heading1\"/>"))
        assertTrue("right to left", doc.contains("<w:bidi/>") && doc.contains("<w:rtl/>"))
        assertTrue("a table, its spanning row", doc.contains("<w:tbl>") && doc.contains("<w:gridSpan w:val=\"2\"/>"))
        assertTrue("the draft marker in red", doc.contains("<w:color w:val=\"B00020\"/>"))
        assertTrue(doc.contains("One &amp; two"))
        // Brought back in, the sections are found by their headings.
        val read = ReportImport.read(SharedContent.docxParagraphs(docx)!!, listOf(ReportSection("a", "ޖަމްޢިއްޔާ"), ReportSection("f", "Finance")))
        assertEquals("ފުރަތަމަ ބައި\nދެވަނަ ބައި", read.texts["a"])
        assertTrue(read.texts.getValue("f").contains("Bank of Maldives"))
    }

    /** The owner's own draft of 2026, as the app saved it, made into a Word file (checked again outside the app). */
    @Test
    fun theOwnersDraftBecomesAWordFile() {
        val draft = File("/home/claude/draft2026.html").takeIf { it.exists() } ?: return
        val docx = Docx.fromHtml(draft.readText())
        File("build/shots/draft2026.docx").writeBytes(docx)
        assertTrue(parts(docx).getValue("word/document.xml").contains("Bank of Maldives"))
    }

    /** Every file shared goes out with the ending of its kind, and a spreadsheet is a real Excel file (checked outside). */
    @Test
    fun sharedFilesCarryTheirEndingAndSpreadsheetsAreReal() {
        assertEquals("BVISM report 2026.pdf", mv.mns.ngo.ui.ShareFile.withExtension("BVISM report 2026", "application/pdf"))
        assertEquals("Letter.docx", mv.mns.ngo.ui.ShareFile.withExtension("Letter.docx", SharedContent.DOCX))
        assertEquals("Responses.xlsx", mv.mns.ngo.ui.ShareFile.withExtension("Responses", mv.mns.ngo.ui.ShareFile.XLSX))
        File("build/shots").mkdirs()
        File("build/shots/table.xlsx").writeBytes(mv.mns.ngo.data.Xlsx.write(listOf(listOf("Name", "Amount"), listOf("ޢަލީ", "100")), "Responses"))
        File("build/shots/activities.docx").writeBytes(Docx.fromHtml(mv.mns.ngo.ui.activities.wordDocument("R & D", listOf("A <b>"))))
    }

    /** A numbered group's name standing alone is a heading over the activities under it (owner's 2026 report). */
    @Test
    fun groupNamesStandingAloneAreHeadingsOverTheirActivities() {
        val html = reportDocument("Report", listOf("3. Our work" to "Seven groups follow.\n\n1. Laws and national plans\n\nThe NAPDI launch:\nWe took part.\n\n2. Awareness\n\nCamps:\nThree trips."))
        assertTrue(html, html.contains("<h3>1. Laws and national plans</h3><h4>The NAPDI launch:</h4><p>We took part.</p><h3>2. Awareness</h3>"))
        assertTrue(Docx.fromHtml(html).let { parts(it).getValue("word/document.xml") }.contains("<w:pStyle w:val=\"Heading3\"/>"))
    }

    /** Finished in Word and brought back, a section keeps its tables and lists as the app writes them. */
    @Test
    fun aReportBroughtBackKeepsItsTablesAndLists() {
        val words = "Money received | Amount\nBalance at the start | 982,453.63 MVR\n1. Sponsorship | \nBank of Maldives | 100,000.00 MVR\n\n• Water\n• Chairs"
        val docx = Docx.fromHtml(reportDocument("Report", listOf("10. Finance" to words)))
        val read = ReportImport.read(SharedContent.docxParagraphs(docx)!!, listOf(ReportSection("f", "Finance")))
        assertEquals("Money received | Amount\nBalance at the start | 982,453.63 MVR\n1. Sponsorship | \nBank of Maldives | 100,000.00 MVR\n\n• Water\n\n• Chairs",
            read.texts["f"])
        // Made into Word again, it is the same table.
        val again = parts(Docx.fromHtml(reportDocument("Report", listOf("10. Finance" to read.texts.getValue("f"))))).getValue("word/document.xml")
        assertTrue(again.contains("<w:gridSpan w:val=\"2\"/>") && again.contains("Bank of Maldives"))
    }

    /** The owner's report saved by build 293, read back: every section found, finance as a table. */
    @Test
    fun theOwnersSavedReportComesBackSectionBySection() {
        val file = File("/home/claude/report293.docx").takeIf { it.exists() } ?: return
        val paragraphs = SharedContent.docxParagraphs(file.readBytes())!!
        val headings = paragraphs.filter { it.second }.map { it.first }
        assertEquals(13, headings.size) // the title and the 12 sections
        // Brought into a report with those 12 sections, all are found, though the file marks some "not finished".
        val sections = headings.drop(1).mapIndexed { i, h -> ReportSection("s$i", h.substringAfter(". ").substringBefore(" (").trim()) }
        val read = ReportImport.read(paragraphs, sections)
        assertTrue(read.notMatched.toString(), read.notMatched.size == 1) // the title only
        assertTrue(read.texts.containsKey("s9")) // finance
        val finance = paragraphs.first { it.first.contains("982,453.63") }.first
        assertTrue(finance, finance.lines().size > 10 && finance.lines().all { " | " in it || it.endsWith("|") })
    }

    @Test
    fun dhivehiWordsAreInFarumaAndEnglishIsNot() {
        // Owner, 2026-12-29: the Word file in Faruma, Dhivehi's official font.
        val doc = parts(Docx.fromHtml(reportDocument("ބީވީއައިއެސްއެމް 2026", listOf("1. ޖަމްޢިއްޔާ" to "ރިޕޯޓް\n\nIn English"))))["word/document.xml"]!!
        fun runOf(text: String) = doc.substring(0, doc.indexOf(">$text</w:t>")).substringAfterLast("<w:r>")
        assertTrue(runOf("ރިޕޯޓް"), runOf("ރިޕޯޓް").startsWith("<w:rPr><w:rFonts w:ascii=\"Faruma\" w:hAnsi=\"Faruma\" w:cs=\"Faruma\"/>"))
        assertTrue(runOf("ރިޕޯޓް").contains("<w:rtl/><w:cs/></w:rPr>"))
        assertTrue(runOf("In English"), "Faruma" !in runOf("In English"))
    }

    @Test
    fun namesInOtherLanguagesAreKeptAndShown() {
        val names = mv.mns.ngo.data.OtherNames.write(mapOf("dv" to " ރައީސް ", "en" to "", "hi" to "अध्यक्ष"))
        assertEquals(mapOf("dv" to "ރައީސް", "hi" to "अध्यक्ष"), names)
        val p = mv.mns.ngo.data.Position("pres", "President", emptyList(), names = names)
        assertEquals("ރައީސް", p.nameIn("dv"))
        assertEquals("President", p.nameIn("en"))
        assertEquals(names, mv.mns.ngo.data.OtherNames.read(names + ("x" to 3)))
        val g = mv.mns.ngo.data.Group("exec", "Executive committee", names = mapOf("dv" to "ހިންގާ ކޮމިޓީ"))
        assertEquals("ހިންގާ ކޮމިޓީ", mv.mns.ngo.data.GroupsSource.read("exec", mv.mns.ngo.data.GroupsSource.write(g, emptyList())).nameIn("dv"))
        val b = mv.mns.ngo.data.Budget("b", "Awareness trip", names = mapOf("dv" to "ހޭލުންތެރިކުރުމުގެ ދަތުރު"))
        assertEquals("ހޭލުންތެރިކުރުމުގެ ދަތުރު", mv.mns.ngo.data.FinanceSource.readBudget("b", mv.mns.ngo.data.FinanceSource.writeBudget(b)).nameIn("dv"))
    }

    @Test
    fun aPublishedReportIsKeptAsPublished() {
        val r = mv.mns.ngo.data.PublishedReport("2026", mv.mns.ngo.data.PublishedReport.APPROVED, "BVISM 2026", "", listOf("1. About" to "Words"), "2027-02-14", "Naanu")
        assertEquals(r, mv.mns.ngo.data.PublishedReportsSource.read("2026", mv.mns.ngo.data.PublishedReportsSource.write(r)))
        // Anything but approved reads as the draft.
        assertEquals(mv.mns.ngo.data.PublishedReport.DRAFT, mv.mns.ngo.data.PublishedReportsSource.read("2026", mapOf("stage" to "x")).stage)
    }

    @Test
    fun figureCardsWrapEvenlyInsteadOfBreakingWords() {
        // Screenshot, 2026-12-29: four inventory figures across at 400 dp broke "keeping" in the middle.
        val inventory = listOf("Kinds of things", "Pieces in all", "People keeping them", "Places and teams")
        assertEquals(2, mv.mns.ngo.ui.figuresPerLine(inventory, 400, 1f))
        assertEquals(1, mv.mns.ngo.ui.figuresPerLine(inventory, 400, 2f))
        assertEquals(4, mv.mns.ngo.ui.figuresPerLine(inventory, 840, 1f))
        assertEquals(3, mv.mns.ngo.ui.figuresPerLine(listOf("Present", "Discussed", "Decisions"), 400, 1f))
    }
}
