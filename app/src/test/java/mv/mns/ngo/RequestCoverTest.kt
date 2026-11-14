package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.data.Budget
import mv.mns.ngo.data.BudgetLine
import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.MoneyRequest
import mv.mns.ngo.ui.finance.RequestPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A request asking more of a budget line than it has left (owner, 2026-11-14): whoever gives the last approval may
 * cover it from the budget's other lines; nobody else is offered that.
 */
@RunWith(RobolectricTestRunner::class)
class RequestCoverTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val trip = Budget("b1", "Awareness Trip", amount = 2_000_000, lines = listOf(
        BudgetLine("meals", "Meals", amount = 100_000), BudgetLine("rooms", "Rooms", amount = 1_900_000)))
    private val asking = MoneyRequest("r1", MoneyRequest.ADVANCE, "2026-11-14", "Team meals", listOf(EntryLine(150_000, budget = "b1", budgetLine = "meals")),
        "ali@bvism.mv", "Ali")

    private fun show(completes: Boolean) = compose.setContent {
        NgoTheme {
            RequestPage(asking, FinanceSettings(), emptyList(), "MVR", busy = false, notice = null, canApprove = true, whyNotMe = null,
                mine = false, canRecord = false, onApprove = {}, onNotApprove = {}, onChange = {}, onRemove = {}, onPay = {}, onGiveAdvance = {},
                onSpendAdvance = {}, onReturnAdvance = {}, onClose = {}, onEntry = {}, onBack = {}, budgets = listOf(trip),
                approvalCompletes = completes)
        }
    }

    @Test
    fun theLastApprovalMayCoverItFromOtherLines() {
        show(completes = true)
        assertTrue(compose.classicRows().toString(), compose.classicRows().any { it.contains("Cover Meals from other lines") })
    }

    @Test
    fun anApprovalThatDoesNotCompleteItIsNotOfferedTheMoves() {
        show(completes = false)
        assertFalse(compose.classicRows().toString(), compose.classicRows().any { it.contains("Cover Meals from other lines") })
    }
}
