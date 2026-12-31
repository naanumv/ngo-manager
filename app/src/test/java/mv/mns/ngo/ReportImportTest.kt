package mv.mns.ngo

import mv.mns.ngo.data.ReportImport
import mv.mns.ngo.data.ReportSection
import mv.mns.ngo.ui.home.SharedContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
            "Our thanks" to true,                     // names no section: kept, with its words, in the section it is in
            "To every volunteer." to false,
            "3- ޖަމުޢިއްޔާގެ ޢާންމު ޖަލްސާތައް" to false, // not styled as a heading, but names a section
            "13 ފެބްރުއަރީ 2025" to false), sections)
        assertEquals(mapOf("a" to "Founded in 2006.\n\nBased in Addu City.\n\nOur thanks\n\nTo every volunteer.", "c" to "13 ފެބްރުއަރީ 2025"), read.texts)
        assertEquals(listOf("Annual report 2025"), read.notMatched)
        assertEquals(listOf("Our thanks" to "a"), read.keptInside)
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

    /** The 2026 report started with 9 sections, brought to the ministry's 12 without losing a word (owner, 2026-12-29). */
    @Test
    fun aReportTakesTheFormatAndKeepsEveryWord() {
        val old = listOf(ReportSection("o1", "About the organisation", mv.mns.ngo.data.ReportKind.ORGANISATION),
            ReportSection("o3", "Our work this year", mv.mns.ngo.data.ReportKind.ACTIVITIES),
            ReportSection("o7", "Finance", mv.mns.ngo.data.ReportKind.FINANCE),
            ReportSection("o2", "A message from the president"), ReportSection("ox", "Thanks"))
        val format = listOf(ReportSection("f1", "About the association", mv.mns.ngo.data.ReportKind.ORGANISATION),
            ReportSection("f3", "Statement by a leader"), ReportSection("f7", "What was done", mv.mns.ngo.data.ReportKind.ACTIVITIES),
            ReportSection("f10", "Finance details", mv.mns.ngo.data.ReportKind.FINANCE))
        val texts = mapOf("o3" to "Camps", "o7" to "Money", "ox" to "To our volunteers")
        val now = mv.mns.ngo.data.ReportFormat.adopted(old, format, texts)
        // The format's names and order; the old ids kept where the kind matches, so words, choices and "done" stay.
        assertEquals(listOf("About the association", "Statement by a leader", "What was done", "Finance details", "Thanks"), now.map { it.title })
        assertEquals(listOf("o1", "o3", "o7"), listOf(now[0].id, now[2].id, now[3].id))
        // An empty old section that fits nothing goes; one with words stays at the end.
        assertTrue(now.none { it.id == "o2" })
    }

    /** Main committees leave out the general assembly, whose meetings are the general meetings. */
    @Test
    fun generalMeetingsAreTheAssemblysAndMainCommitteesLeaveItOut() {
        val groups = listOf(mv.mns.ngo.data.Group("ex", "Executive committee"), mv.mns.ngo.data.Group("ga", "General Assembly", allMembers = true))
        assertEquals(setOf("ex"), ReportSection("s", "Meetings", mv.mns.ngo.data.ReportKind.MEETINGS, scope = ReportSection.MAIN).meetingGroups(groups))
        assertEquals(setOf("ga"), ReportSection("s", "General meetings", mv.mns.ngo.data.ReportKind.MEETINGS, scope = ReportSection.ASSEMBLY).meetingGroups(groups))
    }

    /** A format saved from the starting one before: its general meetings section counts the general assembly by itself. */
    @Test
    fun anOlderSavedGeneralMeetingsSectionCountsTheAssembly() {
        val groups = listOf(mv.mns.ngo.data.Group("ex", "Executive committee"), mv.mns.ngo.data.Group("ga", "General Assembly", allMembers = true))
        val saved = ReportSection(ReportSection.STARTER_GENERAL_MEETINGS, "General meetings held", mv.mns.ngo.data.ReportKind.MEETINGS)
        assertEquals(setOf("ga"), saved.meetingGroups(groups))
        // Taking the format into a report, the meaning goes with it under its new id.
        val taken = mv.mns.ngo.data.ReportFormat.adopted(emptyList(), listOf(saved), emptyMap()).single()
        assertEquals(setOf("ga"), taken.meetingGroups(groups))
        // Chosen by hand, a choice stays.
        assertEquals(null, saved.copy(scope = ReportSection.ALL).meetingGroups(groups))
    }

    /** Owner, 2026-12-30: a section with nothing in it, saved as Word and brought back, stays empty. */
    @Test
    fun notWrittenYetIsNeverTakenAsASectionsWords() {
        val sections = listOf(ReportSection("a", "The president's statement", mv.mns.ngo.data.ReportKind.ORGANISATION),
            ReportSection("b", "Changes to the rules", mv.mns.ngo.data.ReportKind.ORGANISATION))
        val read = mv.mns.ngo.data.ReportImport.read(listOf("1. The president's statement (not finished)" to true, "އަދި ނުލިޔޭ" to false,
            "2. Changes to the rules" to true, "No changes." to false), sections, setOf("Not written yet", "އަދި ނުލިޔޭ"))
        assertEquals(mapOf("b" to "No changes."), read.texts)
        assertEquals(listOf("a"), read.notFound)
    }

    /** Owner, 2026-12-30: a long sentence ending in ":" straight under a small heading stays a sentence on the way back. */
    @Test
    fun wordsUnderASmallHeadingStayWithIt() {
        val sections = listOf(ReportSection("w", "Our work", mv.mns.ngo.data.ReportKind.ORGANISATION))
        val paragraphs = listOf("7. Our work" to true, "1. Community awareness" to false, "Awareness trips (2026):" to false,
            "This year three large awareness trips went to different parts of the country, all of them successfully:" to false, "The first trip." to false)
        val read = mv.mns.ngo.data.ReportImport.read(paragraphs, sections, smallHeadings = setOf(1, 2))
        assertEquals("1. Community awareness\n\nAwareness trips (2026):\nThis year three large awareness trips went to different parts of the " +
            "country, all of them successfully:\n\nThe first trip.", read.texts["w"])
    }
}
