package mv.mns.ngo

import mv.mns.ngo.data.AnnualReportSource
import mv.mns.ngo.data.ReportFormat
import mv.mns.ngo.data.ReportKind
import mv.mns.ngo.data.ReportSection
import mv.mns.ngo.data.Budget
import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.FinanceAccount
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.Money
import mv.mns.ngo.data.YearStatements
import mv.mns.ngo.ui.reports.reportDocument
import mv.mns.ngo.ui.reports.spokenLine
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

    @Test
    fun aSectionKeepsItsCommitteeAndRegistrationDetails() {
        val s = ReportSection("s1", "Executive committee meetings", ReportKind.MEETINGS, group = "exec", registration = "T/2010/12/08", registeredOn = "26 January 2010")
        assertEquals(s, AnnualReportSource.sectionsOf(listOf(AnnualReportSource.writeSection(s))).single())
        // Saved before these were asked: empty.
        assertEquals("", AnnualReportSource.sectionsOf(listOf(mapOf("id" to "a", "title" to "A"))).single().group)
    }

    @Test
    fun theWordFileHasListsTablesAndSmallHeadings() {
        val html = reportDocument("Report", listOf("1. Meetings" to "Meeting 1:\nDate: 27 Jan 2025\nDecisions:\n• Hold the AGM\n• Budget 40,000\n\nMoney received | Amount\n1. Sponsorship | \nDhiraagu | 30,000.00 MVR\nTotal | 30,000.00 MVR"))
        assertTrue(html.contains("<h3>Meeting 1:</h3><p>Date: 27 Jan 2025</p><h3>Decisions:</h3><ul><li>Hold the AGM</li><li>Budget 40,000</li></ul>"))
        assertTrue(html.contains("<tr><th>Money received</th><th>Amount</th></tr>"))
        // A row with only its first part is a group title across the table.
        assertTrue(html.contains("<tr><td colspan=\"2\"><b>1. Sponsorship</b></td></tr>"))
        assertTrue(html.contains("<tr><td>Dhiraagu</td><td>30,000.00 MVR</td></tr>"))
        assertTrue(!html.contains("dir=\"rtl\""))
        // On the screen a row is read as a sentence.
        assertEquals("Dhiraagu, 30,000.00 MVR", spokenLine("Dhiraagu | 30,000.00 MVR"))
        assertEquals("1. Sponsorship", spokenLine("1. Sponsorship | "))
    }

    @Test
    fun aDhivehiReportReadsRightToLeft() {
        val html = reportDocument("ބީވީއައިއެސްއެމް 2025", listOf("1. ޖަމްޢިއްޔާ" to "ރިޕޯޓް"))
        assertTrue(html.contains("<body dir=\"rtl\">"))
        assertTrue(html.contains("Faruma"))
    }

    @Test
    fun theYearStatementAddsUpByKindAndByBudget() {
        val main = FinanceAccount("main", "Main", opening = Money.parse("854705.66")!!, openingDate = "2025-01-01")
        fun e(id: String, type: String, amount: String, kind: String, who: String = "", budget: String = "", purpose: String = "", date: String = "2025-03-01") =
            FinanceEntry(id, type, date, "main", listOf(EntryLine(Money.parse(amount)!!, kind, purpose = purpose, budget = budget)), contactName = who)
        val camp = Budget("b1", "Awareness camp", from = "2025-01-01")
        val entries = listOf(
            e("1", FinanceEntry.IN, "80137.39", "@sponsorship", "Bank of Maldives"),
            e("2", FinanceEntry.IN, "30000", "@sponsorship", "Dhiraagu"),
            e("3", FinanceEntry.IN, "6831", "@sponsorship", "dhiraagu"),
            e("4", FinanceEntry.IN, "100", "@donation"),
            e("5", FinanceEntry.OUT, "12974", "@travel", budget = "b1"),
            e("6", FinanceEntry.OUT, "1721.15", "@meals", budget = "b1"),
            e("7", FinanceEntry.REFUND, "221.15", "@meals", budget = "b1"),
            e("8", FinanceEntry.OUT, "12000", "@supplies", purpose = "T-shirts 2025"),
            e("9", FinanceEntry.OUT, "500", "@admin"),
            e("10", FinanceEntry.OUT, "999", "@admin", date = "2026-01-02"),
            FinanceEntry("11", FinanceEntry.OUT, "2025-05-01", "main", listOf(EntryLine(Money.parse("50")!!, "@admin")), status = FinanceEntry.WAITING))
        val st = YearStatements.of("2025", listOf(main), entries, listOf(camp)).single()
        assertEquals(Money.parse("854705.66"), st.opening)
        assertEquals(listOf("@sponsorship", "@donation"), st.income.map { it.title })
        // The same giver typed two ways is one row.
        assertEquals(listOf("Bank of Maldives" to Money.parse("80137.39")!!, "Dhiraagu" to Money.parse("36831")!!), st.income[0].rows)
        assertEquals(listOf("Awareness camp", "T-shirts 2025", ""), st.spending.map { it.title })
        // A refund lowers what was spent on that line.
        assertEquals(Money.parse("14474"), st.spending[0].total)
        assertEquals(Money.parse("117068.39"), st.received)
        assertEquals(Money.parse("26974"), st.spent)
        assertEquals(st.opening + st.received - st.spent, st.closing)
    }
}
