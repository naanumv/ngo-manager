package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.data.Budget
import mv.mns.ngo.data.BudgetLine
import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.ui.finance.BudgetPage
import mv.mns.ngo.ui.finance.EntryPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * One payment split between two lines (owner, 2026-11-13: one transfer for the Hifz and Arabic prizes): the budget
 * says how much of it is on each line, and the payment says where each part went.
 */
@RunWith(RobolectricTestRunner::class)
class SplitPaymentTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val classes = Budget("b1", "Classes", amount = 900_000, lines = listOf(
        BudgetLine("hifz", "Hifz class", amount = 300_000), BudgetLine("arabic", "Arabic class", amount = 600_000)))
    private val prize = FinanceEntry("e1", FinanceEntry.OUT, "2025-04-05", "main", listOf(
        EntryLine(150_000, budget = "b1", budgetLine = "hifz"), EntryLine(100_000, budget = "b1", budgetLine = "arabic")))

    @Test
    fun theBudgetSaysEachLinesPart() {
        compose.setContent {
            NgoTheme {
                BudgetPage(classes, listOf(prize), FinanceSettings(), canManage = false, busy = false, notice = null, focusId = null,
                    onEntry = { _, _ -> }, onPlace = {}, onChange = {}, onMove = {}, onReport = {}, onMeeting = null, onBack = {})
            }
        }
        val rows = compose.classicRows()
        assertTrue(rows.toString(), rows.any { it.contains("Of it, 1,500.00 is on this line.") })
        assertTrue(rows.toString(), rows.any { it.contains("Of it, 1,000.00 is on this line.") })
    }

    @Test
    fun thePaymentSaysWhereEachPartWent() {
        compose.setContent {
            NgoTheme {
                EntryPage(prize, FinanceSettings(), listOf(prize), busy = false, notice = null, canApprove = false, whyNotMe = null,
                    canChange = false, canRemove = false, onApprove = {}, onNotApprove = {}, onReject = {}, onChange = {}, onRefund = null,
                    onRemove = {}, onBack = {}, budgets = listOf(classes))
            }
        }
        val rows = compose.classicRows()
        assertTrue(rows.toString(), rows.any { it.startsWith("1,500.00") && it.contains("Classes, line Hifz class") })
        assertTrue(rows.toString(), rows.any { it.startsWith("1,000.00") && it.contains("Classes, line Arabic class") })
    }
}
