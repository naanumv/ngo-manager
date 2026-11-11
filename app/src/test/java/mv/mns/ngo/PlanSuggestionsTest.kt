package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.data.Budget
import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.Money
import mv.mns.ngo.data.PlanSuggestions
import mv.mns.ngo.ui.finance.PlanSuggestionsPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Next year's plan from what is held every year (owner, 2026-11-10). */
@RunWith(RobolectricTestRunner::class)
class PlanSuggestionsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun budget(id: String, name: String, from: String, amount: String, programme: String = "") =
        Budget(id, name, from = from, to = from, amount = Money.parse(amount)!!, programme = programme)
    private fun paid(id: String, budget: String, amount: String, status: String = FinanceEntry.APPROVED, type: String = FinanceEntry.OUT) =
        FinanceEntry(id, type, "2025-04-05", "main", listOf(EntryLine(Money.parse(amount)!!, "@prizes", budget = budget)), status = status)

    private val budgets = listOf(
        budget("q24", "Roadha quiz 1445", "2024-03-30", "4000", programme = "Quran"),
        budget("q25", "Roadha quiz 1446", "2025-04-05", "4500", programme = "Quran"),
        budget("h24", "Hifz class 2024", "2024-06-01", "6000"),
        budget("h25", "Hifz class 2025", "2025-06-01", "6000"),
        // Held once: not offered.
        budget("doc", "Documentary filming", "2025-09-01", "3000"),
        // The camp is already planned for 2027.
        budget("c24", "Camp 2024", "2024-12-01", "9000"), budget("c25", "Camp 2025", "2025-12-01", "9000"), budget("c27", "Camp 2027", "2027-12-01", "9500"))
    private val entries = listOf(paid("e1", "q25", "4100"), paid("e2", "q25", "200", type = FinanceEntry.REFUND),
        // Waiting: not spent yet.
        paid("e3", "q25", "999", status = FinanceEntry.WAITING))

    @Test
    fun activitiesHeldEveryYearAndNotPlannedAreOffered_withWhatTheyCostLastTime() {
        assertEquals("roadha quiz", PlanSuggestions.keyOf("Roadha quiz 1446"))
        assertEquals("agm and election", PlanSuggestions.keyOf("AGM and election, 2025"))
        val s = PlanSuggestions.of(budgets, entries, "2027")
        assertEquals(listOf("Hifz class 2025", "Roadha quiz 1446"), s.map { it.last.name })
        with(s.last()) { assertEquals(listOf("2024", "2025"), years); assertEquals(Money.parse("3900"), spent) }
    }

    @Test
    fun aSuggestionStartsAsNextYearsBudget_movedOnByTheYears() {
        val quiz = PlanSuggestions.of(budgets, entries, "2027").last()
        val b = PlanSuggestions.budgetFor(quiz, "2027", "new")
        assertEquals("Roadha quiz 1448", b.name)
        assertEquals("2027-04-05", b.from)
        assertEquals("Quran", b.programme)
        assertEquals(Money.parse("3900"), b.amount)
        // Held in April: the second quarter.
        assertEquals(listOf(0L, Money.parse("3900")!!, 0L, 0L), b.quarters)
        // Nothing spent last time: what was planned.
        val hifz = PlanSuggestions.of(budgets, entries, "2026").first { it.key == "hifz class" }
        assertEquals("Hifz class 2026", PlanSuggestions.budgetFor(hifz, "2026", "n").name)
        assertEquals(Money.parse("6000"), PlanSuggestions.budgetFor(hifz, "2026", "n").amount)
    }

    @Test
    fun thePageSaysWhereEachComesFrom() {
        val s = PlanSuggestions.of(budgets, entries, "2027")
        compose.setContent { NgoTheme { PlanSuggestionsPage("2027", s, "MVR", null, onPick = {}, onBack = {}) } }
        assertTrue(compose.classicRows().any { it.startsWith("Roadha quiz 1446. Held in 2024, 2025. Last time, 2025: spent 3,900.00 MVR (planned 4,500.00 MVR).") })
    }
}
