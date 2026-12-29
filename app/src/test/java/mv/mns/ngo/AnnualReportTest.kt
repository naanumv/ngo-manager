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
        assertTrue(html.contains("<h4>Meeting 1:</h4><p>Date: 27 Jan 2025</p><h4>Decisions:</h4><ul><li>Hold the AGM</li><li>Budget 40,000</li></ul>"))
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

    @Test
    fun sponsorsAreNamedUnderEachEvent_asInBvismsReport_andTheTotalsAreTheSame() {
        // BVISM's 2025 report: "Sh. awareness camp": Dhiraagu, STO, MHR; "Road Race 2025": Dhiraagu; then the total.
        val main = FinanceAccount("main", "Main", opening = 0, openingDate = "2025-01-01")
        fun sponsor(id: String, amount: String, who: String, purpose: String) = FinanceEntry(id, FinanceEntry.IN, "2025-03-01", "main",
            listOf(EntryLine(Money.parse(amount)!!, "@sponsorship", purpose = purpose)), contactName = who)
        val entries = listOf(sponsor("1", "30000", "Dhiraagu", "Sh. awareness camp"), sponsor("2", "30000", "STO", "Sh. awareness camp"),
            sponsor("3", "10000", "MHR", "Sh. awareness camp"), sponsor("4", "36831", "Dhiraagu", "Road Race 2025"))
        val g = YearStatements.of("2025", listOf(main), entries, emptyList()).single().income.single()
        assertEquals(listOf("Sh. awareness camp", "Road Race 2025"), g.events.map { it.name })
        assertEquals(listOf("Dhiraagu", "STO", "MHR"), g.events[0].rows.map { it.first })
        assertEquals(listOf("Dhiraagu" to Money.parse("36831")!!), g.events[1].rows)
        assertEquals(g.total, g.events.sumOf { e -> e.rows.sumOf { it.second } })
    }

    private fun act(id: String, date: String, kind: String = "@workshop", involvement: String = "held", partner: String? = null, series: String = "") =
        mv.mns.ngo.data.Activity(id, date, kind, involvement, partners = listOfNotNull(partner), series = series)

    @Test
    fun aSeriesIsOneItemAndItemsGoByDate() {
        val items = mv.mns.ngo.data.ActivitySort.items(listOf(act("b", "2026-03-01"), act("s1", "2026-02-01", series = "Braille class"),
            act("s2", "2026-04-01", series = "braille class "), act("a", "2026-01-05")))
        assertEquals(listOf("a:a", "s:braille class", "a:b"), items.map { it.key })
        assertEquals(2, items[1].activities.size)
    }

    @Test
    fun sortingSuggestsMovesSimilarOnesAndKeepsTheChoices() {
        val items = mv.mns.ngo.data.ActivitySort.items(listOf(act("1", "2026-01-01", "@meeting", "attended", "Ministry"),
            act("2", "2026-02-01", "@meeting", "attended", "Ministry"), act("3", "2026-03-01", "@meeting", "attended", "Council"),
            act("4", "2026-04-01")))
        val rights = mv.mns.ngo.data.ReportCategory("c1", "Rights")
        var c = mv.mns.ngo.data.SectionChoices(categories = listOf(rights)).place(listOf("a:1"), "c1")
        // Similar: same kind, involvement and partner, not sorted yet.
        assertEquals(listOf("a:2"), mv.mns.ngo.data.ActivitySort.similar(items[0], items, c).map { it.key })
        assertEquals(rights, mv.mns.ngo.data.ActivitySort.suggestion(items[1], items, c))
        // Same kind and involvement with another partner: suggested from the kind.
        assertEquals(rights, mv.mns.ngo.data.ActivitySort.suggestion(items[2], items, c))
        assertEquals(null, mv.mns.ngo.data.ActivitySort.suggestion(items[3], items, c))
        assertEquals("a:2", mv.mns.ngo.data.ActivitySort.next(items, c, "a:1")?.key)
        assertEquals("a:3", mv.mns.ngo.data.ActivitySort.next(items, c, "a:1", skipped = setOf("a:2"))?.key)
        c = c.place(listOf("a:4"), mv.mns.ngo.data.SectionChoices.LEFT_OUT)
        assertTrue(c.isLeftOut("a:4") && c.isSorted("a:4") && !c.isSorted("a:2"))
        assertEquals(c, mv.mns.ngo.data.SectionChoices.read(mv.mns.ngo.data.SectionChoices.write(c)))
        // Removing a category: what was under it is to sort again, never silently left out.
        val removed = c.withoutCategory("c1")
        assertTrue(!removed.isSorted("a:1") && removed.isLeftOut("a:4"))
        // Choices saved with the year's report are read back.
        val r = AnnualReportSource.readReport("2026", mapOf("sections" to emptyList<Any>(), "choices" to mapOf("s1" to mv.mns.ngo.data.SectionChoices.write(c))))
        assertEquals(c, r.choices("s1"))
        assertEquals(mv.mns.ngo.data.SectionChoices(), r.choices("other"))
    }

    @Test
    fun categoriesMergeEditedSentencesAreKeptAndAreasSortAtOnce() {
        val a = mv.mns.ngo.data.ReportCategory("c1", "Awareness")
        val b = mv.mns.ngo.data.ReportCategory("c2", "Awareness programmes")
        var c = mv.mns.ngo.data.SectionChoices(categories = listOf(a, b), categoryTogether = mapOf("c2" to false))
            .place(listOf("a:1"), "c1").place(listOf("a:2"), "c2")
        // An edited sentence: kept, and said changed once the app would write it differently.
        c = c.edited("c2|k:x", "We held two sessions with parents.", "Held 2 workshops (1 Jan, 2 Feb).")
        assertEquals("We held two sessions with parents.", c.words("c2|k:x", "Held 2 workshops (1 Jan, 2 Feb)."))
        assertTrue(!c.changedSince("c2|k:x", "Held 2 workshops (1 Jan, 2 Feb)."))
        assertTrue(c.changedSince("c2|k:x", "Held 3 workshops (1 Jan, 2 Feb, 3 Mar)."))
        assertTrue(!c.keptAgainst("c2|k:x", "Held 3 workshops (1 Jan, 2 Feb, 3 Mar).").changedSince("c2|k:x", "Held 3 workshops (1 Jan, 2 Feb, 3 Mar)."))
        // Taking the app's words again forgets the edit.
        assertEquals("Draft", c.edited("c2|k:x", "Draft", "Draft").words("c2|k:x", "Draft"))
        c = c.copy(filled = "Awareness:\n• Held 2 workshops")
        assertEquals(c, mv.mns.ngo.data.SectionChoices.read(mv.mns.ngo.data.SectionChoices.write(c)))
        // Two names for one area: everything goes under the one kept, and the other's sentences and choice go with it.
        val merged = c.merged("c2", "c1")
        assertEquals(listOf(a), merged.categories)
        assertEquals("c1", merged.placed["a:2"])
        assertTrue(merged.sentences.isEmpty() && merged.categoryTogether.isEmpty())
        // Report areas said while recording: put under their categories in one step (a new one made when needed).
        val items = mv.mns.ngo.data.ActivitySort.items(listOf(act("3", "2026-03-01").copy(area = "awareness"), act("4", "2026-04-01").copy(area = "Advocacy"),
            act("5", "2026-05-01")))
        val byArea = mv.mns.ngo.data.ActivitySort.placedByArea(items, merged)
        assertEquals("c1", byArea.placed["a:3"])
        assertEquals("Advocacy", byArea.categoryOf("a:4")?.name)
        assertTrue(!byArea.isSorted("a:5"))
        assertTrue(mv.mns.ngo.data.ActivitySort.withArea(items, byArea).isEmpty())
    }

    @Test
    fun joiningAndLeavingComeFromTheBuiltInDates() {
        fun at(y: Int) = java.util.GregorianCalendar(y, 5, 1).time
        fun ev(change: String, y: Int) = mv.mns.ngo.data.MembershipEvent(change, at(y), "a@b.mv")
        val number = mv.mns.ngo.data.FormField("n", "Member number", mv.mns.ngo.data.FieldType.Number, inList = true)
        val people = listOf(
            // Imported in 2026 but joined in 2019: not new.
            mv.mns.ngo.data.Person("p1", "Mariyam Ibrahim", listValues = mapOf("n" to 12.0), joinedOn = "2019-03-01") to
                mv.mns.ngo.data.PersonDetails(emptyMap(), listOf(ev("imported", 2026))),
            mv.mns.ngo.data.Person("p2", "Mariyam Ibrahim", listValues = mapOf("n" to 147.0), joinedOn = "2026-02-10") to
                mv.mns.ngo.data.PersonDetails(emptyMap(), listOf(ev("entered", 2026))),
            // Left in 2025, recorded in 2026: left in 2025.
            mv.mns.ngo.data.Person("p3", "Ali", current = false, leftOn = "2025-12-20") to mv.mns.ngo.data.PersonDetails(emptyMap(), listOf(ev("left", 2026))),
            mv.mns.ngo.data.Person("p5", "Moosa", current = false) to mv.mns.ngo.data.PersonDetails(emptyMap(), listOf(ev("left", 2026))),
            // Added in the app with no date given: the app's own record counts.
            mv.mns.ngo.data.Person("p4", "Hawwa", listValues = mapOf("n" to 9.0)) to mv.mns.ngo.data.PersonDetails(emptyMap(), listOf(ev("joined", 2026))),
            mv.mns.ngo.data.Person("p6", "Imported, no date") to mv.mns.ngo.data.PersonDetails(emptyMap(), listOf(ev("imported", 2026))))
        val form = MemberFormOf(listOf(number)).copy(numberField = "n")
        val c = mv.mns.ngo.data.MemberYear.changes("2026", form, people)
        assertEquals(listOf("9" to "Hawwa", "147" to "Mariyam Ibrahim"), c.joined.map { it.number to it.name })
        assertEquals(listOf("p5"), c.left.map { it.id })
        assertEquals(4, c.now)
        assertEquals(listOf("p3"), mv.mns.ngo.data.MemberYear.changes("2025", form, people).left.map { it.id })
    }

    @Test
    fun pastMeetingsAreNumberedByDate() {
        fun m(id: String, date: String, number: String = "", official: Boolean = true) =
            mv.mns.ngo.data.Meeting(id, date, held = true, official = official, number = number)
        val all = listOf(m("a", "2026-01-10", "2026/01"), m("c", "2026-06-23", "2026/02"), m("x", "2026-03-01", official = false), m("old", "2025-12-01", "2025/09"))
        // Recorded later, dated between them: takes 02, and June's moves to 03.
        val (own, others) = mv.mns.ngo.data.Meeting.numbering(all, m("b", "2026-05-05"))
        assertEquals("2026/02", own)
        assertEquals(mapOf("c" to "2026/03"), others)
        assertEquals("" to emptyMap<String, String>(), mv.mns.ngo.data.Meeting.numbering(all, m("n", "2026-02-02", official = false)))
    }

    private fun MemberFormOf(fields: List<mv.mns.ngo.data.FormField>) = mv.mns.ngo.data.MemberForm(fields)

    @Test
    fun spendingCanBeGroupedByKindOrProgramme() {
        val main = FinanceAccount("main", "Main", opening = 0, openingDate = "2025-01-01")
        val camp = Budget("b1", "Awareness camp", from = "2025-01-01", programme = "Awareness")
        fun out(id: String, amount: String, kind: String, budget: String = "", purpose: String = "") =
            FinanceEntry(id, FinanceEntry.OUT, "2025-03-01", "main", listOf(EntryLine(Money.parse(amount)!!, kind, purpose = purpose, budget = budget)))
        val entries = listOf(out("1", "100", "@travel", budget = "b1"), out("2", "50", "@travel", purpose = "T-shirts"), out("3", "30", "@meals", budget = "b1"))
        val byKind = YearStatements.of("2025", listOf(main), entries, listOf(camp), mv.mns.ngo.data.SectionChoices.BY_KIND).single()
        assertEquals(listOf("@travel", "@meals"), byKind.spending.map { it.title })
        assertEquals(listOf("Awareness camp" to Money.parse("100")!!, "T-shirts" to Money.parse("50")!!), byKind.spending[0].rows)
        val byProgramme = YearStatements.of("2025", listOf(main), entries, listOf(camp), mv.mns.ngo.data.SectionChoices.BY_PROGRAMME).single()
        assertEquals(listOf("Awareness", "T-shirts"), byProgramme.spending.map { it.title })
        assertEquals(byKind.spent, byProgramme.spent)
    }

    @Test
    fun aCommitteeOfPositionsListsItsHoldersInOrderWithChanges() {
        val raees = mv.mns.ngo.data.Position("raees", "Raees", emptyList(), chairsMeetings = true)
        val naibu = mv.mns.ngo.data.Position("naibu", "Naibu raees", emptyList())
        val member = mv.mns.ngo.data.Position("ithuru", "Ithuru membaru", emptyList())
        val positions = listOf(raees, naibu, member)
        val board = mv.mns.ngo.data.Group("g1", "Hingaa committee", orgPositions = listOf("raees", "naibu", "ithuru"))
        val holders = mv.mns.ngo.data.OfficeHolders(
            now = listOf(mv.mns.ngo.data.OfficeHolder("m@x", "ithuru", "Ithuru membaru", "Moosa Dawood"),
                mv.mns.ngo.data.OfficeHolder("a@x", "naibu", "Naibu raees", "Ali Sameem", since = "2026-11-02"),
                mv.mns.ngo.data.OfficeHolder("h@x", "raees", "Raees", "Hussain Shareef"),
                mv.mns.ngo.data.OfficeHolder("ium@x.mv", "raees", "Raees", "ium@x.mv")),
            past = listOf(mv.mns.ngo.data.PastHolder("n@x", "naibu", "Naibu raees", "Mohamed Ali Saeed", null, "2026-01-01", "2026-11-01")))
        val cy = mv.mns.ngo.data.CommitteeYears.of("2026", listOf(board), holders, positions, "g1")
        val b = cy.blocks.single()
        assertEquals(listOf("Raees" to "Hussain Shareef", "Naibu raees" to "Ali Sameem", "Ithuru membaru" to "Moosa Dawood"), b.seats.map { it.position to it.name })
        assertEquals(listOf(mv.mns.ngo.data.CommitteeChange("Naibu raees", "Mohamed Ali Saeed", "2026-11-01", "Ali Sameem", "2026-11-02")), b.changes)
        // Never an email in the words; said before filling instead, with a chair position held twice.
        assertEquals(listOf("Raees"), cy.notLinked)
        assertEquals(listOf("Raees"), cy.shared)
        assertTrue(cy.others.isEmpty())
        // Another year: no changes.
        assertTrue(mv.mns.ngo.data.CommitteeYears.of("2025", listOf(board), holders, positions, "g1").blocks.single().changes.isEmpty())
    }

    @Test
    fun aMeetingsSectionCountsMainCommitteesAllOrChosenGroupsAndOldSectionsKeepTheirMeaning() {
        // Reviewer, 2026-12-21: three clear choices; a section saved before says what it said.
        val groups = listOf(mv.mns.ngo.data.Group("ga", "General Assembly", allMembers = true), mv.mns.ngo.data.Group("ex", "Executive"),
            mv.mns.ngo.data.Group("w", "Working group", parent = "ex"))
        fun section(scope: String = "", group: String = "", chosen: List<String> = emptyList()) =
            ReportSection("s", "Meetings", ReportKind.MEETINGS, group = group, scope = scope, groups = chosen)
        // Main committees leave out the general assembly (2026-12-29: the ministry asks for its meetings apart, as general meetings).
        assertEquals(setOf("ex"), section(ReportSection.MAIN).meetingGroups(groups))
        assertEquals(setOf("ga"), section(ReportSection.ASSEMBLY).meetingGroups(groups))
        assertEquals(null, section(ReportSection.ALL).meetingGroups(groups))
        assertEquals(setOf("w"), section(ReportSection.CHOSEN, chosen = listOf("w")).meetingGroups(groups))
        assertEquals(null, section().meetingGroups(groups))
        assertEquals(setOf("ex"), section(group = "ex").meetingGroups(groups))
        val chosen = section(ReportSection.CHOSEN, chosen = listOf("ex", "w"))
        assertEquals(listOf(chosen), AnnualReportSource.sectionsOf(listOf(AnnualReportSource.writeSection(chosen))))
    }

    @org.junit.Test
    fun theClassesSectionCountsEachClassesStudentsDaysAndAttendance() {
        val people = listOf(mv.mns.ngo.data.ClassPerson("a", "Aisha"), mv.mns.ngo.data.ClassPerson("b", "Ali"))
        val arabic = mv.mns.ngo.data.SchoolClass("c1", "Arabic class", students = people)
        val old = mv.mns.ngo.data.SchoolClass("c2", "Old class", endsOn = "2024-06-30", students = people)
        val days = listOf(mv.mns.ngo.data.ClassSession("d1", "2025-02-01", present = setOf("a", "b")),
            mv.mns.ngo.data.ClassSession("d2", "2025-02-08", present = setOf("a")),
            // Ali not in the class yet that day: not counted.
            mv.mns.ngo.data.ClassSession("d3", "2025-02-15", present = setOf("a"), away = setOf("b")),
            mv.mns.ngo.data.ClassSession("d0", "2024-12-20", present = emptySet()))
        val found = mv.mns.ngo.data.ClassesInYear.of("2025", listOf(arabic, old), mapOf("c1" to days, "c2" to emptyList()))
        // 4 present of 5 counted: 80%.
        org.junit.Assert.assertEquals(listOf(mv.mns.ngo.data.ClassYear("Arabic class", 2, 3, 80)), found)
        // Days that could not be read: the class is still named, without days or attendance.
        org.junit.Assert.assertEquals(mv.mns.ngo.data.ClassYear("Arabic class", 2, null, null),
            mv.mns.ngo.data.ClassesInYear.of("2025", listOf(arabic.copy(startsOn = "2025-01-01")), mapOf("c1" to null)).single())
    }

    @org.junit.Test
    fun entriesAreFilteredByLabel_inAnySpelling() {
        val e1 = mv.mns.ngo.data.FinanceEntry("e1", mv.mns.ngo.data.FinanceEntry.OUT, "2026-03-01", "main", listOf(mv.mns.ngo.data.EntryLine(100, label = "T-shirt fundraising")))
        val e2 = mv.mns.ngo.data.FinanceEntry("e2", mv.mns.ngo.data.FinanceEntry.OUT, "2026-03-02", "main", listOf(mv.mns.ngo.data.EntryLine(50)))
        val f = mv.mns.ngo.ui.finance.EntryFilter(period = mv.mns.ngo.ui.finance.EntryFilter.PERIOD_ALL, label = "t-shirt Fundraising")
        org.junit.Assert.assertEquals(listOf("e1"), f.apply(listOf(e1, e2), "2026-12-27").map { it.id })
        org.junit.Assert.assertEquals(listOf("T-shirt fundraising"), f.labelsOf(listOf(e1, e2)))
    }

    /** Owner, 2026-12-28: a section read and changed one paragraph at a time; the others stay exactly as they were. */
    @Test
    fun aParagraphIsChangedAlone() {
        val text = "First part.\n\nSecond part,\nwith two lines.\n\nThird part."
        assertEquals(listOf("First part.", "Second part,\nwith two lines.", "Third part."), mv.mns.ngo.ui.reports.Paragraphs.of(text).first)
        assertEquals("First part.\n\nNew second.\n\nThird part.", mv.mns.ngo.ui.reports.Paragraphs.changed(text, 1, "New second."))
        assertEquals("First part.\n\nThird part.", mv.mns.ngo.ui.reports.Paragraphs.changed(text, 1, " "))
        // Words with no blank lines: each line is one.
        assertEquals("• One\n• Two changed", mv.mns.ngo.ui.reports.Paragraphs.changed("• One\n• Two", 1, "• Two changed"))
    }

    @Test
    fun aLongTitleStartingAParagraphIsAHeading() {
        // Owner's 2026 report: long activity titles with their words straight under them came out as plain paragraphs.
        val title = "Disability law amendment: meetings with the parliament committee and the ministry on the changes we asked for:"
        val html = reportDocument("Report", listOf("7. Activities" to "$title\nWe met three times.\n\nA middle line\n$title"))
        assertTrue(html.contains("<h4>$title</h4><p>We met three times.</p>"))
        // Inside a paragraph a long line stays words.
        assertTrue(html.contains("A middle line"))
        assertEquals(1, Regex("<h4>").findAll(html).count())
    }

    @Test
    fun theReportIsSignedByOneHolderOfEachPositionInOrder() {
        fun h(pos: String, name: String) = mv.mns.ngo.data.OfficeHolder("$name@x", pos, pos.uppercase(), name)
        val holders = mv.mns.ngo.data.OfficeHolders(listOf(h("member", "A"), h("treasurer", "B"), h("member", "C"), h("president", "D"),
            h("secretary", "E"), h("vice", "F"), mv.mns.ngo.data.OfficeHolder("g@x", "auditor", "AUDITOR", "g@x")))
        val signing = mv.mns.ngo.data.ReportSigners.of(holders, listOf("president", "vice", "secretary", "treasurer", "member"))
        // Additional members (a shared position) and holders known only by email are left out.
        assertEquals(listOf("D", "F", "E", "B"), signing.map { it.name })
        assertTrue(mv.mns.ngo.data.ReportSigners.of(null, emptyList()).isEmpty())
        // Untick positions that do not sign (the ministry's form has four rows).
        assertEquals(listOf("D", "B"), mv.mns.ngo.data.ReportSigners.of(holders, listOf("president", "vice", "secretary", "treasurer"),
            setOf(mv.mns.ngo.data.ReportSigners.key("vice"), mv.mns.ngo.data.ReportSigners.key("secretary"))).map { it.name })
    }
}
