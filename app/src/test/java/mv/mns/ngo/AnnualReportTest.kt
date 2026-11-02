package mv.mns.ngo

import mv.mns.ngo.data.AnnualReportSource
import mv.mns.ngo.data.ReportFormat
import mv.mns.ngo.data.ReportKind
import mv.mns.ngo.data.ReportSection
import mv.mns.ngo.ui.reports.reportDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The annual report's format and its Word file. */
class AnnualReportTest {

    @Test
    fun pastedHeadingsBecomeSectionsWithoutTheirNumbers() {
        val f = ReportFormat.fromHeadings("1. About the association\n\n2) Changes to the name\n- Statement by a leader\n  Members who joined and left  ")
        assertEquals(listOf("About the association", "Changes to the name", "Statement by a leader", "Members who joined and left"), f.sections.map { it.title })
        assertTrue(f.sections.all { it.kind == ReportKind.WRITTEN })
        assertEquals(4, f.sections.map { it.id }.distinct().size)
    }

    @Test
    fun sectionsMoveChangeAndGo() {
        val a = ReportSection("a", "A"); val b = ReportSection("b", "B"); val c = ReportSection("c", "C")
        val f = ReportFormat(listOf(a, b, c))
        assertEquals(listOf("b", "a", "c"), f.move("b", -1).sections.map { it.id })
        assertEquals(f, f.move("a", -1))
        assertEquals(ReportKind.FINANCE, f.with(b.copy(kind = ReportKind.FINANCE)).sections[1].kind)
        assertEquals(listOf("a", "c"), f.without("b").sections.map { it.id })
    }

    @Test
    fun aStoredReportIsReadBackAndUnknownKindsAreWritten() {
        val stored = mapOf("year" to "2026",
            "sections" to listOf(mapOf("id" to "s1", "title" to "Finance", "kind" to "finance", "help" to "Money in and out"),
                mapOf("id" to "s2", "title" to "Old", "kind" to "something-new")),
            "texts" to mapOf("s1" to "We raised 12,684."), "done" to listOf("s1"))
        val r = AnnualReportSource.readReport("2026", stored)
        assertEquals(ReportKind.FINANCE, r.sections[0].kind)
        assertEquals(ReportKind.WRITTEN, r.sections[1].kind)
        assertEquals("We raised 12,684.", r.text("s1"))
        assertEquals(1, r.doneCount)
    }

    @Test
    fun theWordFileHasRealHeadingsAndParagraphs() {
        val html = reportDocument("BVISM annual report 2026", listOf("1. About" to "First <b>para</b>.\n\nSecond line\nsame paragraph"))
        assertTrue(html.contains("<h1>BVISM annual report 2026</h1>"))
        assertTrue(html.contains("<h2>1. About</h2>"))
        assertTrue(html.contains("<p>First &lt;b&gt;para&lt;/b&gt;.</p><p>Second line<br>same paragraph</p>"))
    }
}
