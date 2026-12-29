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
}
