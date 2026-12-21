package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.FinanceAccount
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.ui.finance.FinanceHome
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Finance's first page (redesign stage 3): approved money apart from what waits, and its parts under headings. */
@RunWith(RobolectricTestRunner::class)
class FinanceHomeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val bank = FinanceAccount("bml", "BML current", opening = 100_000, openingDate = "2026-01-01")
    private val approved = FinanceEntry("e1", FinanceEntry.IN, "2026-02-01", "bml", listOf(EntryLine(50_000)))
    private val waiting = FinanceEntry("e2", FinanceEntry.OUT, "2026-02-02", "bml", listOf(EntryLine(20_000)), status = FinanceEntry.WAITING)

    private fun show(entries: List<FinanceEntry>, canRecord: Boolean = true, canSetUp: Boolean = true) = compose.setContent { NgoTheme {
        FinanceHome(FinanceSettings(listOf(bank)), entries, canRecord, canSetUp, busy = false, notice = null, returnTo = null,
            onAccount = {}, onRecord = {}, onEntries = {}, onSetup = {}, onBack = {})
    } }

    @Test
    fun theBalanceCountsApprovedMoney_andSaysWhatWaitsApart() {
        show(listOf(approved, waiting))
        val rows = compose.classicRows()
        // The balance card: its label, the amount, and what waits said apart (one item, read in that order).
        assertTrue(rows.toString(), rows.any { it.startsWith("Approved balance\n1,500.00 MVR\nAfter what is waiting is approved: 1,300.00 MVR") })
        assertTrue(compose.classicHeading("Needs attention"))
    }

    @Test
    fun nothingWaiting_noSecondBalance_noAttention() {
        show(listOf(approved))
        val rows = compose.classicRows()
        assertTrue(rows.toString(), rows.any { it == "Approved balance\n1,500.00 MVR" })
        assertFalse(compose.classicHeading("Needs attention"))
    }

    @Test
    fun partsUnderHeadings_inOrder() {
        show(listOf(approved))
        val headings = listOf("Record money", "Accounts: 1", "Newest entries", "Entries and reports", "Contacts, importing and setting up")
        headings.forEach { assertTrue(it, compose.classicHeading(it)) }
        val rows = compose.classicRows()
        assertEquals(headings, rows.filter { it in headings })
    }

    @Test
    fun theNewestEntriesOpen() {
        var opened = ""
        compose.setContent { NgoTheme { FinanceHome(FinanceSettings(listOf(bank)), listOf(approved, waiting), true, true, busy = false, notice = null,
            returnTo = null, onAccount = {}, onRecord = {}, onEntries = {}, onSetup = {}, onBack = {}, onEntry = { opened = it }) } }
        // Newest first: the waiting payment of 2 February, said as waiting.
        assertTrue(compose.classicRows().toString(), compose.classicRows().any { it.startsWith("Waiting for approval. ") })
        compose.tapRow("Waiting for approval. ")
        assertEquals("e2", opened)
    }

    @Test
    fun recordingIsTiles() {
        var recorded = ""
        compose.setContent { NgoTheme { FinanceHome(FinanceSettings(listOf(bank)), listOf(approved), true, true, busy = false, notice = null,
            returnTo = null, onAccount = {}, onRecord = { recorded = it }, onEntries = {}, onSetup = {}, onBack = {}) } }
        compose.tapRow("Record money out")
        assertEquals(FinanceEntry.OUT, recorded)
    }

    @Test
    fun withoutRecordingOrSettingUp_thoseHeadingsAreNotThere() {
        show(listOf(approved), canRecord = false, canSetUp = false)
        assertFalse(compose.classicHeading("Record money"))
        assertFalse(compose.classicHeading("Contacts, importing and setting up"))
    }
}
