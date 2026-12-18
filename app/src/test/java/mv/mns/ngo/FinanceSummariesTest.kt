package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.data.Budget
import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.FinanceAccount
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceSummaries
import mv.mns.ngo.data.FinanceSummary
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.SummaryPart
import mv.mns.ngo.ui.finance.SummariesPage
import mv.mns.ngo.ui.finance.summaryLines
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Money levels: published summaries hold totals only, and See finance includes seeing them. */
@RunWith(RobolectricTestRunner::class)
class FinanceSummariesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val main = FinanceAccount("main", "Main account", openingDate = "2025-01-01", opening = 100_000)
    private val camp = Budget("b1", "Island camp", amount = 50_000)
    private val entries = listOf(
        FinanceEntry("a", FinanceEntry.IN, "2025-03-01", "main", listOf(EntryLine(80_000, "@donation", budget = "b1")), contactName = "Ahmed Ali"),
        FinanceEntry("b", FinanceEntry.OUT, "2025-03-05", "main", listOf(EntryLine(30_000, "@food", budget = "b1")), contactName = "Buruzu catering"),
        FinanceEntry("c", FinanceEntry.OUT, "2025-04-01", "main", listOf(EntryLine(5_000, "@travel")), contactName = "Taxi"),
        // Waiting: not counted until approved, as in the full reports.
        FinanceEntry("d", FinanceEntry.OUT, "2025-04-02", "main", listOf(EntryLine(9_999, "@food")), status = FinanceEntry.WAITING)
    )

    @Test
    fun seeFinanceIncludesSummaries_andSummariesAloneIncludeNothingElse() {
        assertTrue(Permission.ViewFinanceSummaries.id in Permission.withIncluded(listOf(Permission.ViewFinance.id)))
        assertEquals(listOf(Permission.ViewFinanceSummaries.id), Permission.withIncluded(listOf(Permission.ViewFinanceSummaries.id)))
    }

    @Test
    fun anEventsSummary_isItsTotalsAndWhatItsBudgetPassed_withoutNamesOrKinds() {
        val p = FinanceSummaries.ofEvent(entries, camp, "", "MVR")
        assertEquals(SummaryPart("MVR", raised = 80_000, spent = 30_000, passed = 50_000), p)
        assertNull(FinanceSummaries.ofEvent(entries, null, "Island camp", "MVR").passed)
    }

    @Test
    fun aYearsSummary_hasBalancesAndKinds_butNoGivers() {
        val p = FinanceSummaries.ofYear("2025", listOf(main), entries).single()
        assertEquals(80_000L, p.raised)
        assertEquals(35_000L, p.spent)
        assertEquals(100_000L, p.opening)
        assertEquals(145_000L, p.closing)
        assertEquals(listOf("@food" to 30_000L, "@travel" to 5_000L), p.spentByKind)
        // Every part holds numbers and kinds only: no giver or payee is kept anywhere in it.
        assertFalse(p.toString().contains("Ahmed") || p.toString().contains("Buruzu") || p.toString().contains("Taxi"))
    }

    @Test
    fun oneSummaryPerBudgetOrName_however_theNameIsWritten() {
        assertEquals("event-bb1", FinanceSummary.eventId(camp, "anything"))
        assertEquals(FinanceSummary.eventId(null, "Island Camp "), FinanceSummary.eventId(null, "island camp"))
        assertNotEquals(FinanceSummary.eventId(null, "Island camp"), FinanceSummary.eventId(null, "Beach camp"))
        assertFalse(FinanceSummary.eventId(null, "x-removed").contains("removed"))
    }

    @Test
    fun aSummaryIsReadInWords_andTheListOpensEachOne() {
        val year = FinanceSummary("year-2025", FinanceSummary.YEAR, "2025", "2025-01-01", "2025-12-31",
            FinanceSummaries.ofYear("2025", listOf(main), entries), "Aishath", null)
        val opened = mutableListOf<String>()
        var lines: List<String> = emptyList()
        compose.setContent { NgoTheme {
            lines = summaryLines(year)
            SummariesPage(listOf(year), null, onOpen = { opened += it }, onBack = {}, backLabel = R.string.back_to_home)
        } }
        assertEquals("Finance summary 2025", lines.first())
        assertTrue(lines.any { it.startsWith("Money in: 800.00 MVR") })
        assertTrue(lines.any { it.startsWith("Money out: 350.00 MVR") })
        assertTrue(lines.last() == "Published by Aishath.")
        assertTrue(compose.classicRows().any { it.startsWith("Totals published") })
        compose.tapRow("Finance summary 2025")
        assertEquals(listOf("year-2025"), opened)
    }
}
