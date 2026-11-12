package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import mv.mns.ngo.data.Budget
import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.ui.finance.LinkEntriesPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Linking payments to a budget never moves one already linked elsewhere unless asked (owner, 2026-11-12). */
@RunWith(RobolectricTestRunner::class)
class LinkPaymentsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aPaymentLinkedToAnotherBudgetStaysUnlessMoved() {
        val camp = Budget("camp", "Annual camp")
        val race = Budget("race", "Road race")
        val free = FinanceEntry("e1", FinanceEntry.OUT, "2026-06-01", "main", listOf(EntryLine(10_000, "@travel")))
        val elsewhere = FinanceEntry("e2", FinanceEntry.OUT, "2026-06-02", "main", listOf(EntryLine(20_000, "@travel", budget = "race")))
        var linked: List<FinanceEntry>? = null
        compose.setContent { NgoTheme { LinkEntriesPage(listOf(free, elsewhere), listOf(camp, race), false, null, onLink = { _, l -> linked = l }, onCancel = {}) } }
        compose.onNodeWithText("Link 1 payment").performClick()
        assertEquals(listOf("e1"), linked?.map { it.id })
        compose.onNodeWithText("Also move the 1 payment already linked to another budget", substring = true).performClick()
        compose.onNodeWithText("Link 2 payments").performClick()
        assertEquals(listOf("e1", "e2"), linked?.map { it.id })
    }
}
