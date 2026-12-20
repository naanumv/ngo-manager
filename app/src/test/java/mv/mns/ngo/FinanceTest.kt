package mv.mns.ngo

import mv.mns.ngo.data.ApprovalRule
import mv.mns.ngo.data.Budget
import mv.mns.ngo.data.BudgetLine
import mv.mns.ngo.data.BudgetMove
import mv.mns.ngo.data.Contact
import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.FinanceAccount
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceMath
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.FinanceSource
import mv.mns.ngo.data.Money
import mv.mns.ngo.data.MoneyRequest
import mv.mns.ngo.data.Permission
import mv.mns.ngo.ui.finance.EntryFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Finance, step 1: amounts, balances as the bank shows them, approval, and the entries filter. */
class FinanceTest {

    private val main = FinanceAccount("main", "Main account", bank = "BML", number = "7730000", opening = Money.parse("854705.66")!!, openingDate = "2025-01-01")
    private val second = FinanceAccount("second", "Donations", openingDate = "2025-10-20", held = 200000)
    private fun entry(id: String, type: String, amount: String, date: String = "2025-06-01", account: String = "main", kind: String = "@travel",
                      status: String = FinanceEntry.APPROVED, to: String = "") =
        FinanceEntry(id, type, date, account, listOf(EntryLine(Money.parse(amount)!!, kind)), toAccount = to, status = status)

    @Test
    fun aPersonsTotalsCountOnlyApprovedEntries_eachCurrencyApart() {
        val usd = FinanceAccount("usd", "Dollar account", currency = "USD")
        val currency = mapOf("main" to "MVR", "usd" to "USD")
        val theirs = listOf(entry("a", FinanceEntry.OUT, "1000"), entry("b", FinanceEntry.OUT, "500"),
            entry("c", FinanceEntry.IN, "200"), entry("d", FinanceEntry.REFUND, "50"),
            entry("e", FinanceEntry.OUT, "10", account = usd.id),
            // Waiting for approval: may still change, so not counted.
            entry("f", FinanceEntry.OUT, "999", status = FinanceEntry.WAITING))
        val (paid, received) = FinanceMath.personTotals(theirs) { currency.getValue(it) }
        assertEquals(mapOf("MVR" to 150000L, "USD" to 1000L), paid)
        assertEquals(mapOf("MVR" to 25000L), received)
        assertEquals(emptyMap<String, Long>() to emptyMap<String, Long>(), FinanceMath.personTotals(emptyList()) { "MVR" })
    }

    @Test
    fun amountsAreKeptExactly_andReadAsTyped() {
        assertEquals(123450L, Money.parse("1,234.5"))
        assertEquals(15050L, Money.parse("150.50"))
        assertEquals(15000L, Money.parse(" 150 "))
        assertNull(Money.parse("150.555"))
        assertNull(Money.parse("abc"))
        assertNull(Money.parse("-5"))
        assertEquals("1,234.50", Money.shown(123450))
        assertEquals("-0.05", Money.shown(-5))
        assertEquals("1234.50", Money.typed(123450))
        assertEquals("", Money.typed(0))
        // A hundred entries of 0.10 add up to exactly 10.00.
        assertEquals("10.00", Money.shown((1..100).sumOf { Money.parse("0.10")!! }))
    }

    @Test
    fun aBalanceStartsFromTheOpening_andCountsOnlyWhatIsApproved() {
        val entries = listOf(
            entry("1", FinanceEntry.OUT, "5042"),
            entry("2", FinanceEntry.IN, "30000", kind = "@sponsorship"),
            entry("3", FinanceEntry.OUT, "100", status = FinanceEntry.WAITING),
            entry("4", FinanceEntry.OUT, "999", status = FinanceEntry.NOT_APPROVED),
            // Before the account's start: already in its opening balance.
            entry("5", FinanceEntry.OUT, "50", date = "2024-12-31"),
            // Money back for a payment: it comes in and reduces the spending.
            entry("6", FinanceEntry.REFUND, "432"))
        assertEquals("880,095.66", Money.shown(FinanceMath.balance(main, entries)))
        assertEquals("879,995.66", Money.shown(FinanceMath.balance(main, entries, withWaiting = true)))
        val accounts = listOf(main)
        assertEquals(mapOf("MVR" to 3_000_000L), FinanceMath.income(entries, accounts, "2025-01-01", "2025-12-31"))
        assertEquals(mapOf("MVR" to 504_200L - 43_200L), FinanceMath.spending(entries, accounts, "2025-01-01", "2025-12-31"))
    }

    @Test
    fun rowsOfOnePayment_sameDayPersonAndReference_areOneEntryInParts() {
        // Owner, 2026-11-10: one transfer paid a Hifz class prize and an Arabic class prize; one bill paid a hall and a dinner.
        val table = listOf(
            listOf("Date", "Remark", "Contact", "Category", "Cash out", "Reference"),
            listOf("02/02/2026", "Arabic class batch one, 1st place", "Hassan Ali", "Prizes and awards", "1500", "FT26033"),
            listOf("02/02/2026", "Hifz class, 2nd place", "Hassan Ali", "Prizes and awards", "1000", "FT26033"),
            listOf("02/02/2026", "Arabic class batch two, 1st place", "Ameeliya Zakariyyaa", "Prizes and awards", "1500", "FT26034"),
            // Same reference, another person: not the same payment.
            listOf("02/02/2026", "Hifz class, 1st place", "Saalima Ali", "Prizes and awards", "1500", "FT26033"),
            // No reference: never joined.
            listOf("02/02/2026", "Taxi", "Hassan Ali", "Travel", "100", ""),
            listOf("02/02/2026", "Taxi back", "Hassan Ali", "Travel", "100", ""))
        fun check(existing: List<FinanceEntry> = emptyList()) = mv.mns.ngo.data.FinanceImport.check(table, "main",
            mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu", existing = existing)
        val c = check()
        assertEquals(listOf(listOf(2, 3)), c.joined)
        assertEquals(5, c.ready.size)
        val prize = c.ready.first().entry
        assertEquals(listOf(150_000L, 100_000L), prize.lines.map { it.amount })
        assertEquals(250_000L, prize.amount)
        assertEquals("Arabic class batch one, 1st place; Hifz class, 2nd place", prize.note)
        // Each part can still be named in a question about it (its own date, amount and remark).
        // "Which line?" is about each part; "Who is it?" about the whole payment.
        assertEquals(150_000L, c.part(2)?.amount)
        assertEquals(100_000L, c.part(3)?.amount)
        assertEquals("Hifz class, 2nd place", c.part(3)?.note)
        assertEquals(250_000L, c.payment(2)?.amount)
        // Imported again: the joined payment is already in the books, left out like any other.
        val again = check(existing = listOf(prize.copy(id = "e1")))
        assertEquals(listOf(2, 3), again.duplicates)
        assertEquals(emptyList<List<Int>>(), again.joined)
        // A single entry whose remark was corrected in the app since: maybe already in the books, asked, never imported
        // twice by itself (owner, 2026-12-06: the same care as the activities import).
        val other = c.ready.first { it.entry.note == "Taxi" }
        val corrected = check(existing = listOf(other.entry.copy(id = "e2", note = "Corrected in the app")))
        // "Taxi back" (also 100 that day) is another entry: the one in the books is offered for one row only.
        assertEquals(mapOf(other.line to "Corrected in the app"), corrected.maybe)
        assertEquals(4, corrected.ready.size)
        val ticked = mv.mns.ngo.data.FinanceImport.check(table, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu",
            existing = listOf(other.entry.copy(id = "e2", note = "Corrected in the app")), includeMaybe = setOf(other.line))
        assertEquals(5, ticked.ready.size)
    }

    @Test
    fun aPartOfAPaymentWaitsWhileItsOtherPartNeedsFixing() {
        val table = listOf(
            listOf("Date", "Remark", "Contact", "Category", "Cash out", "Reference"),
            listOf("02/02/2026", "Arabic class, 1st place", "Hassan Ali", "Prizes and awards", "1500", "FT26033"),
            listOf("02/02/2026", "Hifz class, 2nd place", "Hassan Ali", "Prizes and awards", "", "FT26033"))
        val c = mv.mns.ngo.data.FinanceImport.check(table, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu")
        assertEquals(emptyList<Any>(), c.ready)
        assertEquals(listOf(2, 3), c.problems.map { it.line }.sorted())
        assertEquals(listOf("3"), c.problems.first { it.line == 2 }.args)
    }

    @Test
    fun anImportByOneWhoDoesNotSetUpFinance_waitsForApproval() {
        // Security review 2026-12-06, item 2: a file never puts money in the books unchecked.
        val table = listOf(listOf("Date", "Remark", "Contact", "Category", "Cash out", "Reference"),
            listOf("02/02/2026", "Taxi", "Hassan Ali", "Travel", "150", ""))
        fun statuses(atOnce: Boolean) = mv.mns.ngo.data.FinanceImport.check(table, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu",
            approvedAtOnce = atOnce).ready.map { it.entry.status }
        assertEquals(listOf(mv.mns.ngo.data.FinanceEntry.APPROVED), statuses(true))
        assertEquals(listOf(mv.mns.ngo.data.FinanceEntry.WAITING), statuses(false))
    }

    @Test
    fun importTotals_countATransferByItsDirection() {
        // Owner, 2026-11-10: the main account's 2,000 and 360 moved to the donation account were read as money in.
        fun row(e: FinanceEntry) = mv.mns.ngo.data.FinanceImport.Row(2, e)
        val rows = listOf(
            row(entry("i", FinanceEntry.IN, "1800", kind = "@refund")),
            row(entry("o", FinanceEntry.OUT, "700")),
            row(entry("t1", FinanceEntry.TRANSFER, "2000", kind = "", to = "second")),
            row(entry("t2", FinanceEntry.TRANSFER, "360", kind = "", to = "second")),
            row(entry("t3", FinanceEntry.TRANSFER, "50", account = "second", kind = "", to = "main")))
        assertEquals(185_000L to 306_000L, mv.mns.ngo.data.FinanceImport.totals(rows, "main"))
    }

    @Test
    fun aTransferMovesMoney_andWhatTheBankHoldsIsLeftOutOfTheBalanceButNeverSpent() {
        // BVISM's second account (owner, 2026-10-27): 2,000 moved in and held by the bank, then T-shirt sales.
        val entries = listOf(
            entry("t", FinanceEntry.TRANSFER, "2000", date = "2025-10-20", kind = "", to = "second"),
            entry("s", FinanceEntry.IN, "3240", date = "2025-10-24", account = "second", kind = "@sales"))
        assertEquals(524_000L, FinanceMath.balance(second, entries))
        assertEquals(324_000L, FinanceMath.shown(second, entries))
        assertEquals(main.opening - 200_000L, FinanceMath.balance(main, entries))
        // A transfer is neither income nor spending.
        val accounts = listOf(main, second)
        assertEquals(mapOf("MVR" to 324_000L), FinanceMath.income(entries, accounts, "2025-01-01", "2025-12-31"))
        assertTrue(FinanceMath.spending(entries, accounts, "2025-01-01", "2025-12-31").isEmpty())
        // Between currencies, what arrived counts on the other side.
        val usd = FinanceAccount("usd", "Dollars", currency = "USD")
        val exchange = entry("x", FinanceEntry.TRANSFER, "1542", account = "main", kind = "", to = "usd").copy(toAmount = 10000)
        assertEquals(10000L, FinanceMath.balance(usd, listOf(exchange)))
    }

    @Test
    fun approvalFollowsTheOrganisationsRule() {
        val s = FinanceSettings(approveOut = ApprovalRule(on = true, from = Money.parse("500")!!, needed = 2))
        assertEquals(FinanceEntry.APPROVED, FinanceMath.statusFor(s, entry("a", FinanceEntry.OUT, "499.99")))
        assertEquals(FinanceEntry.WAITING, FinanceMath.statusFor(s, entry("b", FinanceEntry.OUT, "500")))
        // Money in needs no approval unless the organisation turns it on.
        assertEquals(FinanceEntry.APPROVED, FinanceMath.statusFor(s, entry("c", FinanceEntry.IN, "80137.39")))
        val waiting = entry("d", FinanceEntry.OUT, "1000", status = FinanceEntry.WAITING).copy(recordedBy = "naanu@x.mv")
        // The one who recorded it may not approve it.
        assertFalse(FinanceMath.mayApprove(s, waiting, "naanu@x.mv"))
        assertTrue(FinanceMath.mayApprove(s.copy(notOwn = false), waiting, "naanu@x.mv"))
        val once = FinanceMath.approvedBy(s, waiting, "president@x.mv", "President")
        assertEquals(FinanceEntry.WAITING, once.status)
        assertFalse(FinanceMath.mayApprove(s, once, "president@x.mv"))
        val twice = FinanceMath.approvedBy(s, once, "vp@x.mv", "Vice president")
        assertEquals(FinanceEntry.APPROVED, twice.status)
        assertEquals(listOf("President", "Vice president"), twice.approvedBy)
    }

    @Test
    fun entriesAndTheSetUpAreKept() {
        val e = FinanceEntry("e1", FinanceEntry.OUT, "2025-12-12", "main",
            listOf(EntryLine(15000, "@supplies", "B Atoll Awareness"), EntryLine(30000, "@travel", "B Atoll Awareness")),
            contact = "c1", contactName = "Ever Fresh", reference = "BLAZ123", note = "Certificates", status = FinanceEntry.WAITING,
            approvals = listOf("p@x.mv"), approvedBy = listOf("President"), recordedBy = "naanu@x.mv", recordedByName = "Naanu",
            request = "r1", receipt = true, values = mapOf("project" to "Camp 1", "cheque" to true))
        assertEquals(e, FinanceSource.read("e1", FinanceSource.write(e)))
        assertEquals(45000L, FinanceSource.write(e)["amount"])
        val s = FinanceSettings(accounts = listOf(main, second.copy(currency = "USD", closed = true)), incomeKinds = listOf("Zakat"),
            spendingKinds = listOf("Ramadan iftar"), hiddenKinds = listOf("@grant"), approveOut = ApprovalRule(true, 50000, 2),
            approveIn = ApprovalRule(true), notOwn = false, importOn = true,
            questions = mv.mns.ngo.data.MemberForm(listOf(mv.mns.ngo.data.FormField("project", "Project code", mv.mns.ngo.data.FieldType.Text))))
        assertEquals(s, FinanceSource.readSettings(FinanceSource.writeSettings(s)))
        assertTrue("@grant" !in s.offeredIncomeKinds && "Zakat" in s.offeredIncomeKinds)
        assertEquals(listOf(main), s.openAccounts)
        // Never set up: nothing needs approval, and nobody approves what they recorded.
        val empty = FinanceSource.readSettings(emptyMap<String, Any?>())
        assertFalse(empty.approveOut.on)
        assertTrue(empty.notOwn)
    }

    @Test
    fun theFilterKeepsWhatMeetsEveryCondition() {
        val entries = listOf(
            entry("1", FinanceEntry.OUT, "10", date = "2026-10-05"),
            entry("2", FinanceEntry.IN, "20", date = "2026-09-30", kind = "@donation"),
            entry("3", FinanceEntry.OUT, "30", date = "2025-12-31", status = FinanceEntry.WAITING),
            entry("4", FinanceEntry.OUT, "40", date = "2026-10-20", account = "second", kind = "@meals"))
        val today = "2026-10-27"
        assertEquals(listOf("4", "1", "2"), EntryFilter().apply(entries, today).map { it.id })
        assertEquals(listOf("4", "1"), EntryFilter(period = EntryFilter.PERIOD_MONTH).apply(entries, today).map { it.id })
        assertEquals(listOf("2"), EntryFilter(period = EntryFilter.PERIOD_LAST_MONTH).apply(entries, today).map { it.id })
        assertEquals(listOf("3"), EntryFilter(period = EntryFilter.PERIOD_LAST_YEAR).apply(entries, today).map { it.id })
        assertEquals(listOf("3"), EntryFilter(period = EntryFilter.PERIOD_ALL, status = FinanceEntry.WAITING).apply(entries, today).map { it.id })
        assertEquals(listOf("4"), EntryFilter(kind = "@meals").apply(entries, today).map { it.id })
        assertEquals(listOf("1"), EntryFilter(account = "main", type = FinanceEntry.OUT).apply(entries, today).map { it.id })
        // January looks back to December of the year before.
        assertEquals("2025-12-01" to "2025-12-31", EntryFilter(period = EntryFilter.PERIOD_LAST_MONTH).range("2026-01-15"))
    }

    @Test
    fun recordingOrApprovingMoneyIncludesSeeingIt() {
        listOf(Permission.RecordFinance, Permission.ApproveFinance, Permission.SetUpFinance).forEach {
            assertTrue(Permission.ViewFinance.id in Permission.withIncluded(listOf(it.id)))
        }
    }

    @Test
    fun aBudgetLineShowsWhatIsLeft_afterMovesAndRefunds() {
        // Food 250 per person per day for 20 people over 4 days; travel 1,000 a sponsor covered.
        val food = BudgetLine("food", "Food", "@meals", count = 20, times = 4, each = 25000)
        val travel = BudgetLine("travel", "Travel", "@travel", amount = 100000)
        val camp = Budget("b1", "Awareness Camp 1", lines = listOf(food, travel),
            moves = listOf(BudgetMove("travel", "food", 100000, "Sponsor paid the travel", "Naanu", "2026-10-27")))
        assertEquals(2_000_000L, food.planned)
        assertEquals(2_100_000L, camp.planned("food"))
        assertEquals(0L, camp.planned("travel"))
        val entries = listOf(
            FinanceEntry("1", FinanceEntry.OUT, "2026-10-27", "main", listOf(EntryLine(50000, "@meals", "Awareness Camp 1", "b1", "food"),
                EntryLine(3000, "@supplies", "Awareness Camp 1", "b1", ""))),
            FinanceEntry("2", FinanceEntry.REFUND, "2026-10-28", "main", listOf(EntryLine(5000, "@meals", "Awareness Camp 1", "b1", "food"))),
            FinanceEntry("3", FinanceEntry.OUT, "2026-10-28", "main", listOf(EntryLine(9999, "@meals", "", "b1", "food")), status = FinanceEntry.WAITING))
        assertEquals(45000L, FinanceMath.spent(camp, "food", entries))
        assertEquals(48000L, FinanceMath.spent(camp, entries))
        val back = FinanceSource.readBudget("b1", FinanceSource.writeBudget(camp))
        assertEquals(camp, back)
    }

    @Test
    fun aBudgetLineIsWorkedOutAsAProposalWritesIt_andThePassedAmountStaysApart() {
        // Annual Camp 2026: 15 rooms x 10 days x 500; 30 people x 10 days x 300; passed 220,000, these lines plan 198,400.
        val rooms = BudgetLine("acc", "Accommodation", "@accommodation", count = 15, times = 10, each = 50000, unit = BudgetLine.ROOMS, timesUnit = BudgetLine.DAYS)
        val meals = BudgetLine("food", "Meals", "@meals", count = 30, times = 10, each = 30000, unit = BudgetLine.PEOPLE, timesUnit = BudgetLine.DAYS)
        val travel = BudgetLine("travel", "Travel", "@travel", amount = 1_340_000)
        val closing = BudgetLine("close", "Closing ceremony", amount = 2_000_000)
        // Bought once: how many times left empty counts once ("8 tickets x 3,380").
        val tickets = BudgetLine("t", "Tickets", "@travel", count = 8, each = 338000, unit = "tickets")
        assertEquals(7_500_000L, rooms.planned)
        assertEquals(2_704_000L, tickets.planned)
        val camp = Budget("b1", "Annual Camp", amount = 22_000_000, lines = listOf(travel, rooms, meals, closing))
        assertEquals(19_840_000L, camp.allocated)
        assertEquals(22_000_000L, camp.total)
        assertEquals(2_160_000L, camp.unallocated)
        // Without an amount passed, the lines are the plan.
        assertEquals(19_840_000L, camp.copy(amount = 0).total)
        assertEquals(0L, camp.copy(amount = 0).unallocated)
        assertEquals(camp, FinanceSource.readBudget("b1", FinanceSource.writeBudget(camp)))
        // Lines saved before (people x days x each) read the same.
        val old = FinanceSource.readBudget("b2", mapOf("name" to "Old", "lines" to listOf(mapOf("id" to "f", "name" to "Food", "people" to 20L, "days" to 4L, "each" to 25000L))))
        assertEquals(2_000_000L, old.lines.single().planned)
        assertEquals(BudgetLine.PEOPLE, old.lines.single().unit)
    }

    @Test
    fun aLabelGoesWithTheBudget_andItsReportCoversEveryBudgetAndYear() {
        // Road race 2025 (18,000): the race, and the t-shirts bought for fundraising, sold in 2025 and 2026.
        val race = Budget("b1", "Road race 2025", from = "2025-09-29", amount = 1_800_000)
        val table = listOf(
            listOf("Date", "Contact", "Category", "Cash in", "Cash out", "Budget", "Label"),
            listOf("01/10/2025", "Printer", "Fundraising", "", "12000", "Road race 2025", "T-shirt fundraising"),
            listOf("05/10/2025", "Cafe", "Food", "", "530.78", "Road race 2025", ""),
            listOf("24/10/2025", "Hamid Mohamed", "Sales", "360", "", "", "T-shirt fundraising"),
            listOf("03/08/2026", "Ali Sameem", "Sales", "180", "", "", "T-shirt fundraising"))
        val c = mv.mns.ngo.data.FinanceImport.check(table, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu", budgets = listOf(race))
        val e = c.ready.map { it.entry }
        assertEquals("b1", e[0].lines[0].budget)
        assertEquals("T-shirt fundraising", e[0].lines[0].label)
        assertEquals("", e[2].lines[0].budget)
        assertEquals("T-shirt fundraising", e[2].lines[0].label)
        // The label's report: the printing (inside the budget) and every sale, whatever the year.
        val r = FinanceMath.eventReport(e, null, "T-shirt fundraising")
        assertEquals(1_200_000L, r.spent)
        assertEquals(54000L, r.raised)
        assertEquals(-1_146_000L, r.surplus)
        // The budget's page: spent by kind and by label.
        assertEquals(listOf("T-shirt fundraising" to 1_200_000L, "" to 53078L), FinanceMath.spentBy(race, e) { it.label })
        assertEquals(listOf("T-shirt fundraising"), FinanceMath.labels(e))
        // Kept when saved and read back.
        assertEquals(e[0], FinanceSource.read("x", FinanceSource.write(e[0])).copy(id = e[0].id))
        // A year's statement says the sale is for the label (no budget of its own).
        val st = mv.mns.ngo.data.YearStatements.of("2026", listOf(main), e, listOf(race)).single()
        assertEquals("T-shirt fundraising", st.income.single().events.single().name)
    }

    @Test
    fun anExcelDayIsShownAsItsDateWhenFixingARow() {
        // Excel keeps 16 Feb 2025 as 45704; the fix form shows the date, and it reads back as the same day.
        assertEquals("16/02/2025", mv.mns.ngo.ui.members.readableDate("45704"))
        assertEquals("2025-02-16", mv.mns.ngo.data.FinanceImport.date(mv.mns.ngo.ui.members.readableDate("45704")))
        assertEquals("13 Feb 2025", mv.mns.ngo.ui.members.readableDate("13 Feb 2025"))
    }

    @Test
    fun aMistypedBudgetNameIsSaidToBeTheBudgetItMeans() {
        val quran = Budget("q1", "Quran recording project", from = "2020-07-11", amount = 32_000_000)
        val table = listOf(
            listOf("Date", "Contact", "Category", "Cash in", "Cash out", "Budget"),
            listOf("17/11/2025", "Sobah Studio", "Projects", "", "9000", "Quran recording"))
        fun check(budgetIs: Map<String, String>) = mv.mns.ngo.data.FinanceImport.check(table, "main",
            mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu", budgets = listOf(quran), budgetIs = budgetIs)
        // Not the budget's name: listed as not a budget yet, never guessed.
        assertEquals(listOf("Quran recording"), check(emptyMap()).notBudgets.keys.toList())
        assertEquals("", check(emptyMap()).ready.single().entry.lines.single().budget)
        // Said on the page to be that budget: linked, and no longer listed.
        val c = check(mapOf("quran recording" to "q1"))
        assertEquals("q1", c.ready.single().entry.lines.single().budget)
        assertTrue(c.notBudgets.isEmpty())
    }

    @Test
    fun whoActedInTheBankIsReadWhenTheFileSaysIt() {
        val table = listOf(
            listOf("Date", "Contact", "Category", "Cash out", "Made by", "Approved by", "Signed by"),
            listOf("05/01/2026", "Taxi", "Travel", "150", "Mohamed Ali Saeed", "Hussain Shareef, Abdulla Ziyau", ""),
            listOf("06/01/2026", "Cafe", "Food", "300", "", "", "Hussain Shareef; Mariyam Shiuna"),
            listOf("07/01/2026", "Shop", "Food", "90", "", "", ""))
        val e = mv.mns.ngo.data.FinanceImport.check(table, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu").ready.map { it.entry }
        assertEquals(FinanceEntry.BANK_ONLINE, e[0].bankPaid)
        assertEquals("Mohamed Ali Saeed", e[0].bankMadeBy)
        assertEquals(listOf("Hussain Shareef", "Abdulla Ziyau"), e[0].bankApprovedBy)
        assertEquals(FinanceEntry.BANK_CHEQUE, e[1].bankPaid)
        assertEquals(listOf("Hussain Shareef", "Mariyam Shiuna"), e[1].bankSignedBy)
        // Not given: nothing is guessed.
        assertEquals("", e[2].bankPaid)
    }

    @Test
    fun aPaymentGoesToItsLineOnlyWhenThatIsClear() {
        val camp = Budget("b1", "Camp", lines = listOf(BudgetLine("food", "Meals", "@meals"), BudgetLine("dinner", "Closing dinner", "@meals"),
            BudgetLine("travel", "Travel", "@travel")))
        assertEquals("travel", FinanceMath.lineOf(camp, "@travel"))
        // Two lines of the kind, or none: asked, never guessed.
        assertEquals("", FinanceMath.lineOf(camp, "@meals"))
        assertEquals("", FinanceMath.lineOf(camp, "@venue"))
        // Money in is raised for the budget, not spent on a line; a budget of one line takes everything there.
        assertEquals("", FinanceMath.lineOf(camp, "@travel", FinanceEntry.IN))
        assertEquals("only", FinanceMath.lineOf(Budget("b2", "One", lines = listOf(BudgetLine("only", "All"))), "@venue"))
    }

    @Test
    fun anImportPutsPaymentsOnTheirLines_asksWhichLine_andSaysWhatGoesOver() {
        val camp = Budget("b1", "Camp", lines = listOf(BudgetLine("food", "Meals", "@meals", amount = 100000), BudgetLine("dinner", "Closing dinner", "@meals", amount = 50000),
            BudgetLine("travel", "Travel", "@travel", amount = 10000)))
        val table = listOf(
            listOf("Date", "Contact", "Category", "Cash out", "Budget"),
            listOf("05/01/2026", "Taxi", "Travel", "150", "Camp"),
            listOf("06/01/2026", "Cafe", "Food", "300", "Camp"))
        fun check(lineIs: Map<Int, String> = emptyMap()) = mv.mns.ngo.data.FinanceImport.check(table, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu",
            budgets = listOf(camp), lineIs = lineIs)
        val first = check()
        assertEquals("travel", first.ready[0].entry.lines[0].budgetLine)
        assertEquals("", first.ready[1].entry.lines[0].budgetLine)
        assertEquals(mapOf(3 to "b1"), first.whichLine)
        // Answered on the page: on that line, and still asked so the answer can be changed.
        val answered = check(mapOf(3 to "dinner"))
        assertEquals("dinner", answered.ready[1].entry.lines[0].budgetLine)
        assertEquals(mapOf(3 to "b1"), answered.whichLine)
        // Travel planned 100.00, the taxi 150.00: over by 50.00 with this import.
        val over = FinanceMath.overLines(listOf(camp), emptyList(), answered.ready.map { it.entry })
        assertEquals(listOf("travel" to 5000L), over.map { it.line.id to it.over })
    }

    @Test
    fun anExportToImportAgainComesBackTheSame_andIsLeftOutWhenAlreadyInTheBooks() {
        val main = FinanceAccount("main", "Main account", opening = 85_470_566, openingDate = "2025-01-01")
        val gifts = FinanceAccount("gifts", "Donation account")
        val accounts = listOf(main, gifts)
        val classes = Budget("b1", "Hifz and Arabic classes", lines = listOf(BudgetLine("hifz", "Hifz class", "@prizes"), BudgetLine("arabic", "Arabic class", "@prizes")))
        val shop = mv.mns.ngo.data.FormField("q1", "Shop", mv.mns.ngo.data.FieldType.Text)
        fun out(id: String, date: String, lines: List<EntryLine>, who: String = "Ali", ref: String = "", status: String = FinanceEntry.APPROVED) =
            FinanceEntry(id, FinanceEntry.OUT, date, "main", lines, contactName = who, reference = ref, note = "Prizes $id", status = status)
        val books = listOf(
            out("e1", "2025-04-05", listOf(EntryLine(150_000, "@prizes", budget = "b1", budgetLine = "arabic", label = "Classes"))),
            // One payment in two parts, with no reference: the Entry column keeps it one.
            out("e2", "2025-04-05", listOf(EntryLine(150_000, "@prizes", budget = "b1", budgetLine = "hifz"),
                EntryLine(100_000, "@prizes", budget = "b1", budgetLine = "arabic")), who = "Firasha Ali"),
            FinanceEntry("e3", FinanceEntry.IN, "2025-05-01", "main", listOf(EntryLine(3_000_000, "@sponsorship", purpose = "Road race")),
                contactName = "Dhiraagu", note = "Sponsor", values = mapOf("q1" to "Male")),
            FinanceEntry("e4", FinanceEntry.TRANSFER, "2025-10-20", "main", listOf(EntryLine(200_000)), toAccount = "gifts", note = "Moved"),
            // Not approved yet: left out, as an import saves entries approved.
            out("e5", "2025-06-01", listOf(EntryLine(5_000, "@travel")), status = FinanceEntry.WAITING))
        val names = mapOf("@prizes" to "Prizes and awards", "@sponsorship" to "Sponsorship", "@travel" to "Travel and transport")
        val file = mv.mns.ngo.data.FinanceImport.asFile(main, accounts, books, listOf(classes), listOf(shop), { names.getValue(it) }, opening = true)
        assertEquals(listOf("2025-01-01", "Opening balance", "", "", "854705.66"), file[1].take(5))
        fun import(existing: List<FinanceEntry>) = mv.mns.ngo.data.FinanceImport.check(file, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu",
            existing = existing, budgets = listOf(classes), questions = mv.mns.ngo.data.MemberForm(listOf(shop)),
            kindNames = names.entries.associate { (k, v) -> v.lowercase() to k }, accounts = accounts)
        val c = import(emptyList())
        assertEquals(85_470_566L to "2025-01-01", c.opening)
        assertEquals(emptyList<Any>(), c.problems)
        assertEquals(emptyMap<Int, String>(), c.whichLine)
        fun essence(e: FinanceEntry) = listOf(e.type, e.date, e.account, e.toAccount, e.contactName, e.reference, e.note, e.values,
            e.lines.map { listOf(it.amount, it.kind, it.budget, it.budgetLine, it.label, it.purpose) })
        assertEquals(books.filter { it.status == FinanceEntry.APPROVED }.map(::essence), c.ready.map { essence(it.entry) })
        // Imported again into the same books: every entry is already there.
        assertEquals(emptyList<Any>(), import(books).ready)
    }

    @Test
    fun aBudgetLineWrittenInTheFileIsTaken_andANameTheBudgetHasNotIsShown() {
        // Two lines of one kind: without the column, both rows would be asked "Which line?".
        val classes = Budget("b1", "Hifz and Arabic classes", lines = listOf(BudgetLine("hifz", "Hifz class", "@prizes"), BudgetLine("arabic", "Arabic class", "@prizes")))
        val table = listOf(
            listOf("Date", "Contact", "Category", "Cash out", "Budget", "Budget line"),
            listOf("05/04/2025", "Ali", "Prizes", "1500", "Hifz and Arabic classes", "arabic class"),
            listOf("05/04/2025", "Aminath", "Prizes", "1000", "Hifz and Arabic classes", ""),
            listOf("05/04/2025", "Hawwa", "Prizes", "500", "Hifz and Arabic classes", "Quran class"))
        val withMoneyIn = table.map { it.toMutableList() }.also { it[0].add(4, "Cash in"); it.drop(1).forEach { r -> r.add(4, "") } } +
            listOf(listOf("06/04/2025", "Bank", "Sponsorship", "", "2000", "Hifz and Arabic classes", "Arabic class"))
        val c = mv.mns.ngo.data.FinanceImport.check(table, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu", budgets = listOf(classes))
        assertEquals(listOf("arabic", ""), c.ready.map { it.entry.lines[0].budgetLine })
        // Left empty: asked on the page, as before.
        assertEquals(mapOf(3 to "b1"), c.whichLine)
        // A line the budget does not have: shown to be put right, with the lines it has.
        val p = c.problems.single()
        assertEquals(4, p.line)
        assertEquals(listOf("Budget line", "Quran class", "Hifz and Arabic classes", "Hifz class, Arabic class"), p.args)
        // Money in is raised for the budget, not a line: a line written for it is not read.
        val sponsor = mv.mns.ngo.data.FinanceImport.check(withMoneyIn, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu", budgets = listOf(classes))
            .ready.single { it.entry.type == FinanceEntry.IN }
        assertEquals("", sponsor.entry.lines[0].budgetLine)
    }

    @Test
    fun paymentsOnNoLineArePutOnTheirLinesInOneStep() {
        val camp = Budget("b1", "Camp", lines = listOf(BudgetLine("food", "Meals", "@meals"), BudgetLine("travel", "Travel", "@travel")))
        val taxi = FinanceEntry("1", FinanceEntry.OUT, "2026-06-01", "main", listOf(EntryLine(15000, "@travel", "Camp", "b1", "")))
        val hall = FinanceEntry("2", FinanceEntry.OUT, "2026-06-02", "main", listOf(EntryLine(50000, "@venue", "Camp", "b1", "")))
        val placed = FinanceEntry("3", FinanceEntry.OUT, "2026-06-03", "main", listOf(EntryLine(9000, "@meals", "Camp", "b1", "food")))
        val waiting = FinanceMath.withoutLine(camp, listOf(taxi, hall, placed))
        assertEquals(listOf("1" to "travel", "2" to ""), waiting.map { it.first.id to it.second })
        val moved = FinanceMath.onLine(hall, camp, "food")
        assertEquals("food", moved.lines.single().budgetLine)
        assertEquals(hall.lines.single().amount, moved.lines.single().amount)
    }

    @Test
    fun aBudgetCanBeOneTotal_withQuartersAndTheMeetingThatApprovedIt() {
        // Running costs: one amount set aside, no lines (owner, 2026-11-01).
        val running = Budget("b2", "Running costs 2026", Budget.ANNUAL, from = "2026-01-01", amount = 6_000_000,
            decision = "Executive committee 2026/01, 9 Jan 2026: Budget passed", decisionMeeting = "m1",
            quarters = listOf(1_500_000, 1_500_000, 1_500_000, 1_500_000),
            changes = listOf(mv.mns.ngo.data.BudgetChange("2026-06-01", "Naanu", 5_000_000, 6_000_000, "Board meeting 2026/04: extra camp", "m4")))
        assertEquals(6_000_000L, running.total)
        assertEquals("2026", running.year)
        assertEquals(running, FinanceSource.readBudget("b2", FinanceSource.writeBudget(running)))
        // With lines and no amount passed, the lines are the plan; moves between them leave the whole unchanged.
        val camp = Budget("b1", "Camp", lines = listOf(BudgetLine("food", "Food", amount = 100000), BudgetLine("travel", "Travel", amount = 50000)),
            moves = listOf(BudgetMove("travel", "food", 20000, "", "", "")))
        assertEquals(150000L, camp.total)
        // Payments for it, without the one being changed, so the form never counts it twice.
        val pay = FinanceEntry("p1", FinanceEntry.OUT, "2026-02-01", "main", listOf(EntryLine(400000, "@admin", "Running costs 2026", "b2", "")))
        assertEquals(400000L, FinanceMath.spentExcept(running, null, listOf(pay), ""))
        assertEquals(0L, FinanceMath.spentExcept(running, null, listOf(pay), "p1"))
        // A payment waiting for approval is not spent yet; it is counted apart, as a commitment (reviewer, 2026-12-21).
        val asked = pay.copy(id = "p3", status = FinanceEntry.WAITING)
        assertEquals(400000L, FinanceMath.spentExcept(running, null, listOf(pay, asked), ""))
        assertEquals(400000L, FinanceMath.waitingExcept(running, null, listOf(pay, asked), ""))
        assertEquals(0L, FinanceMath.waitingExcept(running, null, listOf(pay, asked), "p3"))
        // A payment taking the budget past its whole plan is over by the difference; within it, by nothing.
        val big = FinanceEntry("p2", FinanceEntry.OUT, "2026-03-01", "main", listOf(EntryLine(5_700_000, "@admin", "", "b2", "")))
        assertEquals(100_000L, FinanceMath.overBudget(big, listOf(running), listOf(pay, big)))
        assertEquals(0L, FinanceMath.overBudget(big.copy(lines = listOf(EntryLine(5_600_000, "@admin", "", "b2", ""))), listOf(running), listOf(pay)))
        assertEquals(0L, FinanceMath.overBudget(big.copy(type = FinanceEntry.IN), listOf(running), listOf(pay)))
        assertEquals(big.copy(overBudget = 100_000), FinanceSource.read("p2", FinanceSource.write(big.copy(overBudget = 100_000))))
        // A payment can ask to cover its line from another line: counted on the form, kept with the payment until approved.
        val lined = Budget("b3", "Camp", lines = listOf(BudgetLine("food", "Food", amount = 30000), BudgetLine("travel", "Travel", amount = 50000)))
        val cover = listOf(mv.mns.ngo.data.LineMove("b3", "travel", "food", 15000))
        assertEquals(45000L, FinanceMath.plannedWith(lined, "food", cover))
        assertEquals(35000L, FinanceMath.plannedWith(lined, "travel", cover))
        val asks = big.copy(lineMoves = cover)
        assertEquals(asks, FinanceSource.read("p2", FinanceSource.write(asks)))
        // Payments belong to a budget unless the organisation turns it off.
        assertTrue(FinanceSource.readSettings(emptyMap<String, Any?>()).budgetRequired)
        assertFalse(FinanceSource.readSettings(FinanceSource.writeSettings(FinanceSettings(budgetRequired = false))).budgetRequired)
    }

    @Test
    fun pastPaymentsAreLinkedToABudget_toTheLineOfTheirKind_changingNothingElse() {
        val camp = Budget("b1", "Camp", lines = listOf(BudgetLine("food", "Food", "@meals", amount = 100000), BudgetLine("travel", "Travel", "@travel")))
        val old = FinanceEntry("o1", FinanceEntry.OUT, "2025-03-01", "main", listOf(EntryLine(5000, "@meals"), EntryLine(3000, "@supplies")),
            approvals = listOf("p@x.mv"), approvedBy = listOf("President"), imported = true)
        val linked = FinanceMath.linked(old, camp, null)!!
        assertEquals(listOf("food", ""), linked.lines.map { it.budgetLine })
        assertEquals(listOf("b1", "b1"), linked.lines.map { it.budget })
        assertEquals(old.lines.map { it.amount to it.kind }, linked.lines.map { it.amount to it.kind })
        assertEquals(old.approvals, linked.approvals)
        // One line chosen for all; money in is never linked; too many parts are linked one by one.
        assertEquals(listOf("travel", "travel"), FinanceMath.linked(old, camp, "travel")!!.lines.map { it.budgetLine })
        assertNull(FinanceMath.linked(old.copy(type = FinanceEntry.IN), camp, null))
        assertNull(FinanceMath.linked(old.copy(lines = List(7) { EntryLine(100, "@meals") }), camp, null))
        // The filter finds payments not linked to any budget yet.
        val filter = EntryFilter(period = EntryFilter.PERIOD_ALL, budget = EntryFilter.NO_BUDGET)
        assertEquals(listOf("o1"), filter.apply(listOf(old, linked.copy(id = "o2")), "2026-11-01").map { it.id })
        assertEquals(listOf("o2"), filter.copy(budget = "b1").apply(listOf(old, linked.copy(id = "o2")), "2026-11-01").map { it.id })
    }

    @Test
    fun anEventReportAddsUpItsMoneyInAndOut() {
        val entries = listOf(
            FinanceEntry("1", FinanceEntry.IN, "2025-06-12", "main", listOf(EntryLine(3_000_000, "@sponsorship", "Sh Atoll Awareness Camp")), contactName = "STO"),
            FinanceEntry("2", FinanceEntry.IN, "2025-11-06", "main", listOf(EntryLine(3_000_000, "@sponsorship", "sh atoll awareness camp")), contactName = "Dhiraagu"),
            FinanceEntry("3", FinanceEntry.OUT, "2025-06-28", "main", listOf(EntryLine(101000, "@travel", "Sh Atoll Awareness Camp"))),
            FinanceEntry("4", FinanceEntry.OUT, "2025-07-04", "main", listOf(EntryLine(68364, "@meals", "Sh Atoll Awareness Camp"))),
            FinanceEntry("5", FinanceEntry.OUT, "2025-07-05", "main", listOf(EntryLine(500, "@meals", "Road Race"))))
        val r = FinanceMath.eventReport(entries, null, "Sh Atoll Awareness Camp")
        assertEquals(6_000_000L, r.raised)
        assertEquals(169364L, r.spent)
        assertEquals(6_000_000L - 169364L, r.surplus)
        assertEquals(listOf("@travel" to 101000L, "@meals" to 68364L), r.spentOn)
        assertEquals("2025-06-12", r.first)
        assertEquals("2025-11-06", r.last)
    }

    @Test
    fun anEventReportsPaymentsAreListedLineByLine_andThoseWithoutALineApart() {
        val camp = Budget("b1", "Camp", lines = listOf(BudgetLine("food", "Food", amount = 100000)), amount = 150000)
        val entries = listOf(
            FinanceEntry("1", FinanceEntry.OUT, "2026-03-02", "main", listOf(EntryLine(40000, "@meals", budget = "b1", budgetLine = "food")), contactName = "Ever Fresh"),
            FinanceEntry("2", FinanceEntry.OUT, "2026-03-01", "main", listOf(EntryLine(20000, "@meals", budget = "b1", budgetLine = "food"),
                EntryLine(5000, "@supplies", budget = "b1"))),
            FinanceEntry("3", FinanceEntry.REFUND, "2026-03-05", "main", listOf(EntryLine(2000, "@meals", budget = "b1", budgetLine = "food"))),
            FinanceEntry("4", FinanceEntry.OUT, "2026-03-06", "main", listOf(EntryLine(9000, "@meals", budget = "b1", budgetLine = "food")), status = FinanceEntry.WAITING))
        // Approved only, oldest first, money given back below zero; each payment's own part on that line.
        assertEquals(listOf("2" to 20000L, "1" to 40000L, "3" to -2000L), FinanceMath.paymentsOn(camp, "food", entries).map { it.first.id to it.second })
        assertEquals(listOf("2" to 5000L), FinanceMath.paymentsOn(camp, "", entries).map { it.first.id to it.second })
        // The lines and "Not on a line" add up to what the budget spent.
        assertEquals(FinanceMath.spent(camp, entries), FinanceMath.spent(camp, "food", entries) + FinanceMath.spent(camp, "", entries))
    }

    @Test
    fun anAdvanceIsGivenSpentAndGivenBack_throughItsOwnPlaceInTheBooks() {
        val r = MoneyRequest("r1", MoneyRequest.ADVANCE, "2026-10-27", "Sweets and banners", listOf(EntryLine(50000, "@supplies")),
            "ali@x.mv", "Ali", status = FinanceEntry.APPROVED)
        val given = FinanceEntry("g", FinanceEntry.TRANSFER, "2026-10-27", "main", listOf(EntryLine(50000)), toAccount = r.advanceAccount, request = "r1")
        val spent = FinanceEntry("s", FinanceEntry.OUT, "2026-10-28", r.advanceAccount, listOf(EntryLine(2000, "@supplies"), EntryLine(8500, "@meals")), request = "r1")
        val back = FinanceEntry("b", FinanceEntry.TRANSFER, "2026-10-29", r.advanceAccount, listOf(EntryLine(39500)), toAccount = "main", request = "r1")
        assertEquals(50000L, FinanceMath.paid(r, listOf(given, spent, back)))
        assertEquals(39500L, FinanceMath.held(r, listOf(given, spent)))
        assertEquals(0L, FinanceMath.held(r, listOf(given, spent, back)))
        // Only what was spent is spending; giving and giving back are moves.
        val adv = FinanceAccount(r.advanceAccount, "Advance with Ali", cash = true)
        assertEquals(mapOf("MVR" to 10500L), FinanceMath.spending(listOf(given, spent, back), listOf(main, adv), "2026-01-01", "2026-12-31"))
        assertEquals(main.opening - 10500L, FinanceMath.balance(main, listOf(given, spent, back)))
    }

    @Test
    fun aPaymentForAnApprovedRequestCountsAtOnce_withinWhatWasApproved() {
        val s = FinanceSettings(approveOut = ApprovalRule(on = true), approveRequest = ApprovalRule(on = true, needed = 1))
        val asked = MoneyRequest("r1", MoneyRequest.REQUEST, "2026-10-27", "Banner", listOf(EntryLine(50000, "@supplies")), "ali@x.mv", "Ali")
        assertEquals(FinanceEntry.WAITING, FinanceMath.statusFor(s, asked))
        assertFalse(FinanceMath.mayApprove(s, asked, "ali@x.mv"))
        val approved = FinanceMath.approvedBy(s, asked, "president@x.mv", "President")
        assertEquals(FinanceEntry.APPROVED, approved.status)
        // A new payment (no id yet).
        val pay = FinanceEntry("", FinanceEntry.OUT, "2026-10-27", "main", listOf(EntryLine(56700, "@supplies")), request = "r1")
        // More than approved: waits like any payment.
        assertEquals(FinanceEntry.WAITING, FinanceMath.statusFor(s, pay, approved))
        assertEquals(FinanceEntry.APPROVED, FinanceMath.statusFor(s, pay.copy(lines = listOf(EntryLine(13200, "@supplies"))), approved))
        assertEquals(FinanceEntry.WAITING, FinanceMath.statusFor(s, pay.copy(lines = listOf(EntryLine(13200, "@supplies"))), asked))
        // Never paid twice (owner, 2026-12-06): what payments already counted is taken off what is left.
        val small = pay.copy(lines = listOf(EntryLine(13200, "@supplies")), status = FinanceEntry.APPROVED)
        assertEquals(13200L, FinanceMath.addsToRequest(s, small))
        assertEquals(FinanceEntry.WAITING, FinanceMath.statusFor(s, small, approved.copy(covered = 40000)))
        // A change to a payment never counts again (security review 2026-12-17): it waits for approval, and adds nothing.
        val changed = small.copy(id = "p", lines = listOf(EntryLine(20000, "@supplies")))
        assertEquals(FinanceEntry.WAITING, FinanceMath.statusFor(s, changed, approved))
        assertEquals(0L, FinanceMath.addsToRequest(s, changed.copy(status = FinanceEntry.APPROVED)))
        assertEquals(asked.copy(status = FinanceEntry.APPROVED, approvals = listOf("p"), approvedBy = listOf("P")),
            FinanceSource.readRequest("r1", FinanceSource.writeRequest(asked.copy(status = FinanceEntry.APPROVED, approvals = listOf("p"), approvedBy = listOf("P")))))
    }

    @Test
    fun approvedRequestsSetAsideTheirBudgetLine_untilPaid() {
        val camp = Budget("b1", "Camp", lines = listOf(BudgetLine("sup", "Supplies", "@supplies", amount = 100000)))
        val r = MoneyRequest("r1", MoneyRequest.REQUEST, "2026-10-27", "Banner", listOf(EntryLine(50000, "@supplies", "Camp", "b1", "sup")),
            "ali@x.mv", "Ali", status = FinanceEntry.APPROVED)
        val pay = FinanceEntry("p", FinanceEntry.OUT, "2026-10-27", "main", listOf(EntryLine(20000, "@supplies", "Camp", "b1", "sup")), request = "r1")
        assertEquals(50000L, FinanceMath.setAside(camp, "sup", listOf(r), emptyList()))
        assertEquals(30000L, FinanceMath.setAside(camp, "sup", listOf(r), listOf(pay)))
        assertEquals(0L, FinanceMath.setAside(camp, "sup", listOf(r.copy(status = MoneyRequest.CLOSED)), listOf(pay)))
    }

    @Test
    fun theYearsReportAddsUp_fromTheOpeningToTheClosing() {
        val entries = listOf(
            entry("old", FinanceEntry.OUT, "1000", date = "2024-06-01"),
            entry("in", FinanceEntry.IN, "80137.39", date = "2025-12-17", kind = "@sponsorship").copy(contactName = "BML",
                lines = listOf(EntryLine(Money.parse("80137.39")!!, "@sponsorship", "B Atoll Awareness"))),
            entry("out", FinanceEntry.OUT, "5000", date = "2025-12-23", kind = "@fees").copy(lines = listOf(EntryLine(500000, "@fees", "B Atoll Awareness"))),
            entry("ref", FinanceEntry.REFUND, "432", date = "2025-12-12", kind = "@supplies"),
            entry("move", FinanceEntry.TRANSFER, "2000", date = "2025-10-20", kind = "", to = "second"),
            entry("next", FinanceEntry.IN, "100", date = "2026-01-02", kind = "@donation"))
        val r = FinanceMath.yearReport("2025", listOf(main, second), entries)
        // Main started on 1 January 2025, the second in October: both openings belong to 2025.
        assertEquals(main.opening, r.opening)
        assertEquals(Money.parse("80137.39")!!, r.income)
        assertEquals(500000L - 43200L, r.spending)
        assertEquals(r.opening + r.income - r.spending, r.closing)
        assertEquals(listOf("BML" to Money.parse("80137.39")!!), r.incomeBy)
        assertEquals(listOf("@fees" to 500000L, "@supplies" to -43200L), r.spendingByKind)
        assertEquals("B Atoll Awareness", r.events.single().first)
        assertEquals(4, r.entries)
        // The next year starts where this one ended.
        assertEquals(r.closing, FinanceMath.yearReport("2026", listOf(main, second), entries).opening)
    }

    @Test
    fun anOldCashBookIsReadIntoEntries_withItsOpeningBalanceOfferedAsTheStart() {
        val table = listOf(
            listOf("Date", "Remark", "Entry by", "Contact", "Category", "Mode", "Cash in", "Cash out", "Balance"),
            listOf("01 Jan 25", "Opening balance", "mohamed ali saeed", "", "", "", "854,705.66", "", "854,705.66"),
            listOf("13 Feb 25", "AGM refreshment", "mohamed ali saeed", "Buruzu catering", "Food", "Online", "", "5,042", "848,305.66"),
            listOf("12 Jun 25", "Sponser for camp", "mohamed ali saeed", "State trade", "Donation", "Online", "30,000", "", "878,305.66"),
            listOf("11 Dec 25", "Refanded", "Blind Association", "Ismail vadheef", "Refund", "Online", "1,800", "", "880,105.66"),
            listOf("29 Sep 25", "T shirts", "x", "Hussain auzar", "Fundrise", "Online", "", "12,000", "868,105.66"),
            listOf("", "no date", "x", "", "Food", "", "", "10", ""),
            listOf("14 May 25", "Lunch", "x", "CHINA GARDEN", "Lunch out", "", "", "522.49", ""))
        val c = mv.mns.ngo.data.FinanceImport.check(table, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu")
        assertEquals(85470566L to "2025-01-01", c.opening)
        assertEquals(listOf(7), c.problems.map { it.line })
        assertEquals(5, c.ready.size)
        val (food, sponsor, refund, shirts, lunch) = c.ready.map { it.entry }
        assertEquals(FinanceEntry.OUT, food.type); assertEquals("@meals", food.lines.single().kind); assertEquals("2025-02-13", food.date)
        assertEquals(504200L, food.amount); assertEquals("Buruzu catering", food.contactName)
        assertEquals(FinanceEntry.IN, sponsor.type); assertEquals("@donation", sponsor.lines.single().kind)
        // A refund is money back, never income.
        assertEquals(FinanceEntry.REFUND, refund.type)
        assertEquals("@fundraising", shirts.lines.single().kind)
        // A category the app does not know stays the organisation's own.
        assertEquals("Lunch out", lunch.lines.single().kind)
        assertTrue(c.ready.all { it.entry.imported && it.entry.status == FinanceEntry.APPROVED })
        // Without the needed columns, nothing is read.
        assertEquals(listOf("Date"), mv.mns.ngo.data.FinanceImport.check(listOf(listOf("Cash in")), "main", mv.mns.ngo.data.Actor("u", "x"), "").missing)
    }

    @Test
    fun theOneUsedLastForAKindIsOfferedFirst() {
        fun paid(id: String, date: String, kind: String, to: String) =
            FinanceEntry(id, FinanceEntry.OUT, date, "main", listOf(EntryLine(100, kind)), contact = to)
        val all = listOf(
            paid("1", "2026-01-05", "@travel", "boat"), paid("2", "2026-03-01", "@meals", "cafe"),
            paid("3", "2026-02-10", "@travel", "taxi"), paid("4", "2026-04-01", "@travel", "boat"),
            FinanceEntry("5", FinanceEntry.IN, "2026-05-01", "main", listOf(EntryLine(100, "@travel")), contact = "giver")
        )
        assertEquals(listOf("boat", "taxi"), FinanceMath.recentContacts(all, FinanceEntry.OUT, "@travel"))
        assertEquals(listOf("boat", "cafe", "taxi"), FinanceMath.recentContacts(all, FinanceEntry.OUT, ""))
    }

    @Test
    fun importFindsTheHeaderSkipsTotalsAndNeverGuessesNames() {
        val table = listOf(
            listOf("BVISM cash book 2025"), listOf(""),
            listOf("Date", "Remark", "Contact", "Category", "Cash in", "Cash out", "Mode", "Budget"),
            listOf("05/01/2025", "Taxi to the session", "Ali", "Travel", "", "150", "Cash", "Camp"),
            listOf("06/01/2025", "Food", "Mohamed", "Food", "", "300", "", "Unknown event"),
            listOf("07/01/2025", "Donation", "Fathimath", "Donation", "1000", "", "", ""),
            listOf("Date", "Remark", "Contact", "Category", "Cash in", "Cash out", "Mode", "Budget"),
            listOf("", "Total", "", "", "1000", "450", "", "")
        )
        val contacts = listOf(Contact("c1", "Ali"), Contact("c2", "Mohamed", place = "Gan"), Contact("c3", "Mohamed", place = "Hithadhoo"))
        val budgets = listOf(Budget("b1", "Camp"))
        val already = FinanceEntry("old", FinanceEntry.IN, "2025-01-07", "main", listOf(EntryLine(100000, "@donation")), note = "Donation")
        val c = mv.mns.ngo.data.FinanceImport.check(table, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu",
            cashAccount = "cash", existing = listOf(already), budgets = budgets, contacts = contacts)
        assertEquals(listOf(4, 5), c.ready.map { it.line })
        assertEquals(listOf(6), c.duplicates)
        assertEquals(4, c.skipped) // two title lines, the repeated column names and the total
        val taxi = c.ready[0].entry
        assertEquals("cash", taxi.account)
        assertEquals("c1", taxi.contact)
        assertEquals("b1", taxi.lines[0].budget)
        val food = c.ready[1].entry
        assertEquals("", food.contact)
        assertEquals("Unknown event", food.lines[0].purpose)
        assertEquals(listOf("Mohamed"), c.unclearNames)
    }

    @Test
    fun importMatchesOldCategoriesAndReadsOwnQuestions() {
        val shop = mv.mns.ngo.data.FormField("q1", "Shop", mv.mns.ngo.data.FieldType.Text)
        val table = listOf(
            listOf("Date", "Category", "Cash out", "Shop", "Contact"),
            listOf("05/01/2025", "Program", "150", "Ever Fresh", "Ever Fresh"),
            listOf("06/01/2025", "Office rent", "300", "", "Landlord"),
            listOf("07/01/2025", "Taxi", "50", "", "Taxi")
        )
        val c = mv.mns.ngo.data.FinanceImport.check(table, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu",
            questions = mv.mns.ngo.data.MemberForm(listOf(shop)), kindNames = mapOf("taxi" to "Taxi"), matched = mapOf("program" to "@supplies"))
        assertEquals(listOf("@supplies", "Office rent", "Taxi"), c.ready.map { it.entry.lines[0].kind })
        assertEquals(listOf("Office rent"), c.newCategories)
        assertEquals("Ever Fresh", c.ready[0].entry.values["q1"])
    }

    @Test
    fun importLinksMembersAsksUnknownColumnsAndKeepsOutRowsBeforeTheStart() {
        val table = listOf(
            listOf("Txn date", "Remark", "Contact", "Cash out", "Branch"),
            listOf("05/01/2025", "Taxi", "Aminath Ali", "150", "Male"),
            listOf("06/01/2025", "Food", "Mohamed", "300", ""),
            listOf("01/12/2024", "Old", "Shop", "10", "")
        )
        val members = listOf(Contact("p1", "Aminath Ali", member = "p1"), Contact("p2", "Mohamed", member = "p2"))
        val contacts = listOf(Contact("c1", "Mohamed", place = "Gan"))
        val account = FinanceAccount("main", "Main", openingDate = "2025-01-01")
        fun check(cols: Map<String, String>) = mv.mns.ngo.data.FinanceImport.check(table, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu",
            contacts = contacts, members = members, accounts = listOf(account), columns = cols)
        // "Txn date" is not known: the date is missing until the person says what it holds.
        val first = check(emptyMap())
        assertEquals(listOf("Txn date", "Branch"), first.unknownColumns)
        assertTrue(first.missing.isNotEmpty())
        val c = check(mapOf("txn date" to "Date", "branch" to ""))
        assertTrue(c.unknownColumns.isEmpty())
        assertEquals(listOf(2, 3), c.ready.map { it.line })
        assertEquals("p1", c.ready[0].member)
        // A member and a contact share "Mohamed": never guessed.
        assertEquals("", c.ready[1].member)
        assertEquals("", c.ready[1].entry.contact)
        assertEquals(listOf("Mohamed"), c.unclearNames)
        assertEquals(listOf(4), c.beforeStart)
    }

    @Test
    fun yourMoneyEntriesSayWhatToCorrectWhatWasDecidedAndWhatWaits() {
        fun e(id: String, status: String, by: String = "me@x.mv", at: Long = 100, approvedBy: List<String> = emptyList()) =
            FinanceEntry(id, FinanceEntry.OUT, "2026-11-02", "main", listOf(EntryLine(100)), status = status, recordedBy = by,
                changedAt = at, approvedBy = approvedBy)
        val back = listOf(e("b1", FinanceEntry.NOT_APPROVED, by = "other@x.mv"))
        val mine = listOf(
            e("a1", FinanceEntry.APPROVED, at = 200, approvedBy = listOf("President")),
            e("a2", FinanceEntry.APPROVED, at = 200),                 // counted at once, nobody decided it
            e("a3", FinanceEntry.APPROVED, at = 50, approvedBy = listOf("President")), // decided before they last looked
            e("r1", FinanceEntry.REJECTED, at = 300),
            e("w1", FinanceEntry.WAITING))
        val m = mv.mns.ngo.data.MyMoney.of(back, mine, seen = 100)
        assertEquals(listOf("b1"), m.toCorrect.map { it.id })
        assertEquals(setOf("a1", "r1"), m.decided.map { it.id }.toSet())
        assertEquals(listOf("w1"), m.waiting.map { it.id })
        assertTrue(mv.mns.ngo.data.MyMoney.of(emptyList(), emptyList(), 0).isEmpty)
    }

    @Test
    fun aJoinedPaymentAsksWhoOnce_onItsFirstRow() {
        // Owner, 2026-11-11: the second part's "Who is it?" showed no name, date or amount.
        val table = listOf(listOf("Date", "Contact", "Cash out", "Reference", "Remark"),
            listOf("05/04/2025", "Aminath Ali", "500", "One transfer", "Hifz 3rd"), listOf("05/04/2025", "Aminath Ali", "500", "One transfer", "Arabic 3rd"))
        val members = listOf(Contact("p1", "Aminath Ali", "Hithadhoo", member = "p1"), Contact("p2", "Aminath Ali", "Gan", member = "p2"))
        val c = mv.mns.ngo.data.FinanceImport.check(table, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu", members = members)
        assertEquals(listOf(listOf(2, 3)), c.joined)
        assertEquals(setOf(2), c.namesakes.keys)
        // Answered on the first row: the whole payment is hers, and nothing is left "not answered".
        val answered = mv.mns.ngo.data.FinanceImport.check(table, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu",
            members = members, whoIs = mapOf(2 to mv.mns.ngo.data.FinanceImport.AS_MEMBER + "p2"))
        assertEquals(emptyList<String>(), answered.unclearNames)
        assertEquals("p2", answered.ready.single().member)
    }

    @Test
    fun aSharedNameIsAnsweredOnThePageBeforeImporting() {
        val table = listOf(listOf("Date", "Contact", "Cash in"), listOf("05/01/2025", "Aminath Ali", "100"), listOf("06/01/2025", "Aminath Ali", "50"))
        val members = listOf(Contact("p1", "Aminath Ali", "Hithadhoo", member = "p1"), Contact("p2", "Aminath Ali", "Gan", member = "p2"))
        fun check(who: Map<Int, String>) = mv.mns.ngo.data.FinanceImport.check(table, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu",
            members = members, whoIs = who)
        val before = check(emptyMap())
        assertEquals(listOf("Aminath Ali"), before.unclearNames)
        assertEquals(setOf(2, 3), before.namesakes.keys)
        assertEquals(2, before.namesakes.getValue(2).size)
        // Each row answered on its own: two rows may be two different people.
        val after = check(mapOf(2 to mv.mns.ngo.data.FinanceImport.AS_MEMBER + "p2", 3 to mv.mns.ngo.data.FinanceImport.AS_MEMBER + "p1"))
        assertTrue(after.unclearNames.isEmpty())
        assertEquals(listOf("p2", "p1"), after.ready.map { it.member })
        val newOne = check(mapOf(2 to mv.mns.ngo.data.FinanceImport.NEW_PERSON))
        assertTrue(newOne.ready[0].newContact && newOne.ready[0].member.isEmpty())
        assertEquals(listOf("Aminath Ali"), newOne.unclearNames)
    }

    @Test
    fun transfersBetweenOwnAccountsAreImportedAsTransfers() {
        val main = FinanceAccount("main", "Main account")
        val donations = FinanceAccount("don", "Donation account", number = "7730000000017")
        val cash = FinanceAccount("cash", "Cash", cash = true)
        val table = listOf(
            listOf("Date", "Remark", "Category", "Cash in", "Cash out", "Other account"),
            listOf("05/01/2025", "To donations", "Transfer", "", "1000", "Donation account"),
            listOf("06/01/2025", "From donations", "Transfer", "500", "", "7730000000017"),
            listOf("07/01/2025", "ATM", "ATM", "", "200", ""),
            listOf("08/01/2025", "Unknown", "Transfer", "", "50", "Another bank"))
        val c = mv.mns.ngo.data.FinanceImport.check(table, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu",
            accounts = listOf(main, donations, cash))
        assertEquals(listOf(2, 3, 4), c.ready.map { it.line })
        assertTrue(c.ready.all { it.entry.type == FinanceEntry.TRANSFER })
        assertEquals("main" to "don", c.ready[0].entry.account to c.ready[0].entry.toAccount)
        assertEquals("don" to "main", c.ready[1].entry.account to c.ready[1].entry.toAccount)
        assertEquals("main" to "cash", c.ready[2].entry.account to c.ready[2].entry.toAccount)
        assertEquals(listOf(5), c.problems.map { it.line })
        // The same transfer from the other account's statement is already in the books.
        val again = mv.mns.ngo.data.FinanceImport.check(listOf(table[0], listOf("05/01/2025", "From main", "Transfer", "1000", "", "Main account")),
            "don", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu", accounts = listOf(main, donations, cash), existing = c.ready.map { it.entry })
        assertEquals(listOf(2), again.duplicates)
    }

    @Test
    fun anImportIsUndoneAsAWholeAndNothingRecordedByHand() {
        fun imp(id: String, type: String, amount: String, importId: String = "", at: Long = 1_000_000L, account: String = "main") =
            entry(id, type, amount, account = account).copy(imported = true, importId = importId, recordedBy = "a@x", changedAt = at)
        val all = listOf(
            imp("1", FinanceEntry.IN, "100", "i1"), imp("2", FinanceEntry.OUT, "40", "i1"),
            // Imported before the number was kept: the same minute and account are one import.
            imp("3", FinanceEntry.OUT, "10", at = 60_000_000L), imp("4", FinanceEntry.IN, "5", at = 60_030_000L),
            imp("5", FinanceEntry.IN, "7", at = 60_030_000L, account = "second"),
            entry("6", FinanceEntry.OUT, "999"))
        val b = mv.mns.ngo.data.FinanceImports.batches(all)
        assertEquals(3, b.size)
        val first = b.single { it.key == "i1" }
        assertEquals(listOf("1", "2"), first.ids)
        assertEquals(Money.parse("100"), first.moneyIn)
        assertEquals(Money.parse("40"), first.moneyOut)
        assertEquals(setOf("3", "4"), b.single { it.account == "main" && it.key != "i1" }.ids.toSet())
        assertTrue(b.none { "6" in it.ids })
    }

    @Test
    fun importAsksForTheBudgetAndTheContact_andARefundTakesThePaymentsKind() {
        val camp = Budget("b1", "Camp", from = "2026-01-01")
        val table = listOf(
            listOf("Date", "Contact", "Category", "Cash in", "Cash out", "Budget"),
            listOf("05/01/2026", "Ali", "Prizes", "", "150", "Camp"),
            listOf("06/01/2026", "Shop", "Food", "", "300", ""),
            listOf("07/01/2026", "", "Donation", "1000", "", ""),
            listOf("08/01/2026", "ali", "Refund", "150", "", ""),
            listOf("09/01/2025", "Shop", "Food", "", "80", "T-shirts 2025"))
        val c = mv.mns.ngo.data.FinanceImport.check(table, "main", mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu",
            budgets = listOf(camp), budgetRequired = true)
        assertEquals(listOf(3, 4), c.problems.map { it.line })
        assertEquals(R.string.finance_import_problem_budget, c.problems[0].message)
        assertEquals(listOf("Budget", "2026", "-"), c.problems[0].args)
        assertEquals(R.string.finance_import_problem_contact, c.problems[1].message)
        val (prize, refund, old) = c.ready.map { it.entry }
        assertEquals("@prizes", prize.lines[0].kind)
        assertEquals(FinanceEntry.REFUND, refund.type)
        assertEquals("@prizes" to "b1", refund.lines[0].kind to refund.lines[0].budget)
        // A year without budgets keeps its label.
        assertEquals("T-shirts 2025", old.lines[0].purpose)
    }

    @Test
    fun aPaymentNamingABudgetNotMadeYetWaitsForIt_insteadOfAskingToBeFixed() {
        // The owner made the AGM budget from the import page; the quiz is not a budget yet (owner, 2026-11-10).
        val agm = Budget("b1", "AGM and election 2025", from = "2025-01-27", amount = 4_000_000)
        val table = listOf(
            listOf("Date", "Contact", "Category", "Cash in", "Cash out", "Budget"),
            listOf("13/02/2025", "Maldivian", "Travel", "", "1358", "AGM and election 2025"),
            listOf("05/04/2025", "Ali", "Prizes", "", "500", "Roadha quiz 1446"),
            listOf("05/04/2025", "Ali", "Prizes", "", "600", ""))
        fun check(kept: Set<String> = emptySet(), budgets: List<Budget> = listOf(agm)) = mv.mns.ngo.data.FinanceImport.check(table, "main",
            mv.mns.ngo.data.Actor("u", "naanu@x.mv"), "Naanu", budgets = budgets, budgetRequired = true, keptAsNames = kept)
        val c = check()
        // Waiting, listed to be made a budget, and not a row to fix; a payment with no budget at all is still asked.
        assertEquals(listOf(3), c.waitingForBudget)
        assertEquals(listOf("Roadha quiz 1446"), c.notBudgets.keys.toList())
        assertEquals(listOf(4), c.problems.map { it.line })
        assertEquals(listOf(2), c.ready.map { it.line })
        // Kept as an event name while every payment needs a budget: then asked which budget.
        assertEquals(listOf(3, 4), check(kept = setOf("roadha quiz 1446")).problems.map { it.line })
        // Once made, it comes in.
        val quiz = Budget("b2", "Roadha quiz 1446", from = "2025-02-13", amount = 500_000)
        assertEquals(listOf(2, 3), check(budgets = listOf(agm, quiz)).ready.map { it.line })
    }

    @Test
    fun onlyRecentImportsCanBeUndone_andAnImportKeepsItsTime() {
        val day = 24L * 60 * 60 * 1000
        val id = mv.mns.ngo.data.FinanceImports.newId(now = 10 * day)
        assertEquals(10 * day, mv.mns.ngo.data.FinanceImports.timeOf(id))
        fun imp(n: String, key: String, at: Long) = FinanceEntry(n, FinanceEntry.IN, "2026-01-01", "main", listOf(EntryLine(100, "@donation")),
            imported = true, importId = key, recordedBy = "a@x", changedAt = at)
        // Approved later (changed on day 14): still the import of day 10.
        val all = listOf(imp("1", id, 14 * day), imp("2", "old1", 2 * day))
        assertEquals(listOf(id), mv.mns.ngo.data.FinanceImports.undoable(all, now = 13 * day).map { it.key })
        assertEquals(emptyList<String>(), mv.mns.ngo.data.FinanceImports.undoable(all, now = 14 * day).map { it.key })
        // As the set-up chooses: a week; not allowed; and any import, however old, while the organisation is still trying the app.
        assertEquals(listOf(id), mv.mns.ngo.data.FinanceImports.undoable(all, days = 7, now = 14 * day).map { it.key })
        assertEquals(emptyList<String>(), mv.mns.ngo.data.FinanceImports.undoable(all, days = 0, now = 11 * day).map { it.key })
        assertEquals(2, mv.mns.ngo.data.FinanceImports.undoable(all, days = 0, testing = true, now = 400 * day).size)
    }

    @Test
    fun bankRolesFollowTheirDatesAndAccount_andAreKept() {
        val ali = mv.mns.ngo.data.BankHolder("h1", mv.mns.ngo.data.BankHolder.APPROVER, "Ali", from = "2025-04-11", until = "2026-03-31", decision = "Meeting 4")
        val only = mv.mns.ngo.data.BankHolder("h2", mv.mns.ngo.data.BankHolder.SIGNATORY, "Aminath", account = "main")
        assertTrue(ali.holds("2025-04-11", "main") && ali.holds("2026-03-31", "second"))
        assertTrue(!ali.holds("2025-04-10", "main") && !ali.holds("2026-04-01", "main"))
        assertTrue(only.holds("2030-01-01", "main") && !only.holds("2030-01-01", "second"))
        val s = mv.mns.ngo.data.FinanceSettings(bankRolesOn = true, bankHolders = listOf(ali, only), bankRule = "2 of 3 signatures")
        val back = mv.mns.ngo.data.FinanceSource.readSettings(mv.mns.ngo.data.FinanceSource.writeSettings(s))
        assertEquals(s.bankHolders, back.bankHolders)
        assertEquals("2 of 3 signatures", back.bankRule)
        assertTrue(back.bankRolesOn)
        // Off by default, and for organisations set up before.
        assertTrue(!mv.mns.ngo.data.FinanceSource.readSettings(emptyMap()).bankRolesOn)
        val paid = entry("p", FinanceEntry.OUT, "100").copy(bankPaid = FinanceEntry.BANK_ONLINE, bankMadeBy = "Ali", bankApprovedBy = listOf("Aminath", "Hassan"))
        val read = mv.mns.ngo.data.FinanceSource.read("p", mv.mns.ngo.data.FinanceSource.write(paid))
        assertEquals(listOf("Aminath", "Hassan"), read.bankApprovedBy)
        assertEquals("Ali", read.bankMadeBy)
    }

    @Test
    fun securityReview_approvedEntriesAreCorrectedNotChanged_andNobodyApprovesTheirOwnChange() {
        // Security review 2026-12-17 (findings 1 and 2), the same as the database rules.
        val strict = FinanceSettings(approveOut = ApprovalRule(on = true, needed = 1), notOwn = true)
        val open = FinanceSettings(notOwn = true)
        val waiting = FinanceEntry("e1", FinanceEntry.OUT, "2026-12-17", "main", listOf(EntryLine(15000, "@travel")),
            status = FinanceEntry.WAITING, recordedBy = "ali@x.mv")
        // Whoever recorded it, or changed it last, does not approve it.
        assertFalse(FinanceMath.mayApprove(strict, waiting, "ali@x.mv"))
        assertTrue(FinanceMath.mayApprove(strict, waiting, "sara@x.mv"))
        // Everyone who changed it, not only the last (round 2).
        val changed = waiting.copy(editors = listOf("sara@x.mv", "hassan@x.mv"))
        assertFalse(FinanceMath.mayApprove(strict, changed, "sara@x.mv"))
        assertTrue(FinanceMath.ownWork(strict, changed, "sara@x.mv"))
        assertFalse(FinanceMath.mayApprove(strict, changed, "hassan@x.mv"))
        assertTrue(FinanceMath.mayApprove(strict, changed, "maryam@x.mv"))
        // Cancelling (to correct) an approved entry: approvers; those who record only where it needed no approval.
        val approved = waiting.copy(status = FinanceEntry.APPROVED)
        assertTrue(FinanceMath.mayCancel(strict, approved, approves = true, records = false))
        assertFalse(FinanceMath.mayCancel(strict, approved, approves = false, records = true))
        assertTrue(FinanceMath.mayCancel(open, approved, approves = false, records = true))
        assertFalse(FinanceMath.mayCancel(open, waiting, approves = true, records = true))
        // A correction and its links are kept.
        val correction = approved.copy(id = "e2", replaces = "e1", replaceReason = "Typed 15,000 for 1,500", editors = listOf("sara@x.mv"))
        assertEquals(correction, FinanceSource.read("e2", FinanceSource.write(correction)))
        assertEquals("e2", FinanceSource.read("e1", FinanceSource.write(approved) + ("replacedBy" to "e2")).replacedBy)
    }
}
