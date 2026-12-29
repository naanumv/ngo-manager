package mv.mns.ngo

import mv.mns.ngo.data.ReportImport
import mv.mns.ngo.data.ReportSection
import mv.mns.ngo.ui.home.SharedContent
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A report written in Word brought in section by section (owner, 2026-12-29). */
class ReportImportTest {
    private val sections = listOf(ReportSection("a", "About the association"), ReportSection("b", "Activities of the year"),
        ReportSection("c", "ޖަމުޢިއްޔާގެ ޢާންމު ޖަލްސާތައް"))

    @Test
    fun eachHeadingNamingASectionStartsIt() {
        val read = ReportImport.read(listOf(
            "Annual report 2025" to true,            // the cover: before any section, left out
            "1. About the association" to true,
            "Founded in 2006." to false, "Based in Addu City." to false,
            "Our thanks" to true,                     // names no section: listed, its words left out
            "To every volunteer." to false,
            "3- ޖަމުޢިއްޔާގެ ޢާންމު ޖަލްސާތައް" to false, // not styled as a heading, but names a section
            "13 ފެބްރުއަރީ 2025" to false), sections)
        assertEquals(mapOf("a" to "Founded in 2006.\n\nBased in Addu City.", "c" to "13 ފެބްރުއަރީ 2025"), read.texts)
        assertEquals(listOf("Annual report 2025", "Our thanks"), read.notMatched)
        assertEquals(listOf("b"), read.notFound)
    }

    @Test
    fun aWordFileIsReadAsParagraphsWithItsHeadings() {
        val xml = """<w:document><w:body><w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Activities of the year</w:t></w:r></w:p>""" +
            """<w:p><w:r><w:t>Camps &amp; walks.</w:t></w:r></w:p><w:p/></w:body></w:document>"""
        val bytes = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z -> z.putNextEntry(ZipEntry("word/document.xml")); z.write(xml.toByteArray()); z.closeEntry() }
        }.toByteArray()
        assertEquals(listOf("Activities of the year" to true, "Camps & walks." to false), SharedContent.docxParagraphs(bytes))
    }
}
