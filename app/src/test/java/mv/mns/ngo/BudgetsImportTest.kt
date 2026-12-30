package mv.mns.ngo

import mv.mns.ngo.data.Budget
import mv.mns.ngo.data.BudgetLine
import mv.mns.ngo.data.BudgetsImport
import org.junit.Assert.assertEquals
import org.junit.Test

/** Many budgets from one file (owner, 2026-11-10), lines on their own rows; nothing guessed. */
class BudgetsImportTest {

    private val header = BudgetsImport.COLUMN_NAMES

    private fun row(vararg pairs: Pair<String, String>): List<String> = header.map { c -> pairs.firstOrNull { it.first == c }?.second.orEmpty() }

    @Test
    fun budgetsWithLinesQuartersAndWorkedOutLinesAreMade() {
        val table = listOf(header,
            row("Budget" to "Online Hifz and Arabic classes 2024", "For" to "Event", "From" to "09/03/2024", "Amount passed" to "12000",
                "Passed by" to "Annual general meeting, 9 Mar 2024", "Oct-Dec" to "12000"),
            row("Line" to "Hifz class", "Kind" to "Prizes and awards", "Line amount" to "3000"),
            row("Budget" to "Online Hifz and Arabic classes 2024", "Line" to "Arabic class", "Kind" to "Prizes", "Line amount" to "9,000"),
            row("Budget" to "BVISM Annual Camp", "From" to "01/01/2026", "Amount passed" to "220000"),
            row("Line" to "Accommodation", "Kind" to "Accommodation", "How many" to "15", "Of what" to "rooms", "Each" to "500",
                "How many times" to "10", "Times of what" to "days"),
            row("Budget" to "Administrative work 2025", "For" to "Year", "From" to "13/02/2025", "Amount passed" to "10000"))
        val c = BudgetsImport.check(table, emptyList(), mapOf("prizes and awards" to "@prizes", "accommodation" to "@accommodation"))
        assertEquals(emptyList<Any>(), c.problems)
        val (classes, camp, admin) = c.ready
        assertEquals("2024-03-09", classes.from)
        assertEquals(1_200_000L, classes.amount)
        assertEquals(listOf(0L, 0L, 0L, 1_200_000L), classes.quarters)
        assertEquals(listOf("Hifz class" to 300_000L, "Arabic class" to 900_000L), classes.lines.map { it.name to it.planned })
        assertEquals(listOf("@prizes", "@prizes"), classes.lines.map { it.kind })
        val rooms = camp.lines.single()
        assertEquals(7_500_000L, rooms.planned)
        assertEquals(BudgetLine.ROOMS, rooms.unit)
        assertEquals(BudgetLine.DAYS, rooms.timesUnit)
        // 220,000 passed, 75,000 in a line: the rest stays without a line.
        assertEquals(22_000_000L, camp.total)
        assertEquals(Budget.ANNUAL, admin.kind)
        assertEquals(Budget.EVENT, camp.kind)
    }

    @Test
    fun whatCannotBeReadIsListed_andBudgetsAlreadyMadeAreLeftAsTheyAre() {
        val made = Budget("b1", "Road race 2025", from = "2025-09-29", amount = 1_800_000)
        val table = listOf(header,
            row("Budget" to "Road race 2025", "From" to "29/09/2025", "Amount passed" to "18000"),
            row("Budget" to "Quiz", "From" to "someday"),
            row("Budget" to "Camp", "Amount passed" to "lots"),
            row("Budget" to "Trip", "Amount passed" to "85000"),
            row("Line" to "Meals", "Kind" to "Snacks of some sort", "Line amount" to "100"),
            row("Line" to "Rooms", "Kind" to "Accommodation"),
            row("Budget" to "Nowhere", "Line" to "Bus", "Line amount" to "50"),
            row("Budget" to "Trip", "Amount passed" to "1"))
        val c = BudgetsImport.check(table, listOf(made), mapOf("accommodation" to "@accommodation"))
        assertEquals(listOf("Road race 2025"), c.alreadyMade)
        assertEquals(listOf("Trip"), c.ready.map { it.name })
        assertEquals(listOf(3, 4, 6, 7, 8, 9), c.problems.map { it.line })
        assertEquals(listOf("Budget"), BudgetsImport.check(listOf(listOf("Name")), emptyList(), emptyMap()).missing)
    }

    @Test
    fun budgetsExportedComeBackTheSame() {
        val budgets = listOf(
            Budget("b1", "Camp 2026", Budget.EVENT, "2026-06-16", "2026-06-18", amount = 22_000_000, decision = "Board, 2 Jan 2026",
                note = "For members", programme = "Awareness", names = mapOf("dv" to "ކޭމްޕް 2026", "ar" to "مخيم"), quarters = listOf(0, 22_000_000, 0, 0), lines = listOf(
                    BudgetLine("l1", "Rooms", "@accommodation", count = 15, times = 10, each = 50_000, unit = BudgetLine.ROOMS, timesUnit = BudgetLine.DAYS),
                    BudgetLine("l2", "Prizes", "@prizes", amount = 300_000),
                    BudgetLine("l3", "Hall", "", amount = 120_050))),
            Budget("b2", "Office 2026", Budget.ANNUAL, "2026-01-01", "2026-12-31", amount = 1_000_000))
        val names = mapOf("@accommodation" to "Accommodation", "@prizes" to "Prizes and awards")
        val file = BudgetsImport.asFile(budgets, { names.getValue(it) })
        val back = BudgetsImport.check(file, emptyList(), names.entries.associate { it.value.lowercase() to it.key }).let {
            assertEquals(emptyList<Any>(), it.problems)
            it.ready
        }
        // The same budgets, apart from the ids made on import.
        fun same(b: Budget) = b.copy(id = "", lines = b.lines.map { it.copy(id = "") })
        // The file lists them oldest first.
        assertEquals(budgets.sortedBy { it.from }.map(::same), back.map(::same))
        // Already there: left as it is, never made twice.
        assertEquals(listOf("Office 2026", "Camp 2026"), BudgetsImport.check(file, budgets, emptyMap()).alreadyMade)
        assertEquals("dv: ކޭމްޕް 2026; ar: مخيم", file.first { it[0] == "Camp 2026" }.last())
    }
}
