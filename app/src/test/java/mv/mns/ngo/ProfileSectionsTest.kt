package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.Contact
import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.FinanceAccount
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Money
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.PersonDetails
import mv.mns.ngo.ui.finance.ContactEditPage
import mv.mns.ngo.ui.finance.entrySentence
import mv.mns.ngo.ui.finance.moneySummary
import mv.mns.ngo.ui.members.DetailsState
import mv.mns.ngo.ui.members.MemberDetailsScreen
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A member's and a contact's page in sections (owner, 2026-11-11): the summary first, each entry or activity only
 * when the section is opened, and closed again with the same button.
 */
@RunWith(RobolectricTestRunner::class)
class ProfileSectionsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val settings = FinanceSettings(listOf(FinanceAccount("main", "Main account")))
    private val ali = Contact("c1", "Ali Shop")
    private fun entry(id: String, type: String, amount: String, status: String = FinanceEntry.APPROVED) =
        FinanceEntry(id, type, "2026-10-0${id.last()}", "main", listOf(EntryLine(Money.parse(amount)!!, "@travel")),
            contact = ali.id, contactName = ali.name, status = status)
    private val theirs = listOf(entry("e1", FinanceEntry.OUT, "1000"), entry("e2", FinanceEntry.OUT, "500"),
        entry("e3", FinanceEntry.IN, "200"), entry("e4", FinanceEntry.OUT, "75", FinanceEntry.WAITING))

    @Test
    fun aMembersMoneyAndActivitiesStartClosedUnderTheirSummary() {
        val money = listOf("e1" to "Paid 1,000.00 MVR", "e3" to "Received 200.00 MVR")
        compose.setContent {
            NgoTheme {
                MemberDetailsScreen(MemberForm(emptyList()), Person("p1", "Aminath Ali"), DetailsState.Loaded(PersonDetails(emptyMap(), emptyList())),
                    canEdit = false, notice = null, {}, {}, {},
                    activities = listOf(Activity("a1", "2026-10-12", "@workshop", "held", title = "First aid")),
                    money = money, moneySummary = "Paid to them: 1,000.00 MVR. Received from them: 200.00 MVR.")
            }
        }
        var rows = compose.classicRows()
        assertTrue(rows.contains("Paid to them: 1,000.00 MVR. Received from them: 200.00 MVR."))
        assertFalse(rows.contains("Paid 1,000.00 MVR"))
        val closed = rows.size
        compose.tapRow("Show each entry")
        rows = compose.classicRows()
        assertTrue(rows.contains("Paid 1,000.00 MVR") && rows.contains("Received 200.00 MVR"))
        compose.tapRow("Hide the entries")
        assertEquals(closed, compose.classicRows().size)
        compose.tapRow("Show each activity")
        assertEquals(closed + 1, compose.classicRows().size)
        assertTrue(compose.classicRows().contains("Hide the activities"))
    }

    @Test
    fun aContactsPageSaysTheirTotalsFirst_andEachEntryWhenOpened() {
        compose.setContent {
            NgoTheme {
                ContactEditPage(ali, theirs.size, busy = false, notice = null, onSave = { _, _ -> }, onRemove = {}, onCancel = {},
                    money = theirs.filter { it.status == FinanceEntry.APPROVED }.map { it.id to entrySentence(it, settings) },
                    moneySummary = moneySummary(theirs, settings))
            }
        }
        // Finance gives the page approved entries only; the totals leave out a waiting one all the same.
        compose.onNodeWithText("Paid to them: 1,500.00 MVR. Received from them: 200.00 MVR.").assertExists()
        compose.onNodeWithText("Ali Shop 1,000.00 MVR", substring = true).assertDoesNotExist()
        compose.onNode(hasText("Show each entry") and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithText("Ali Shop 1,000.00 MVR", substring = true).assertExists()
        compose.onNodeWithText("Ali Shop 500.00 MVR", substring = true).assertExists()
        compose.onNode(hasText("Hide the entries") and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithText("Ali Shop 500.00 MVR", substring = true).assertDoesNotExist()
    }

    @Test
    fun onlyTheSideWithMoneyIsSaid() {
        val paidOnly = theirs.filter { it.type == FinanceEntry.OUT && it.status == FinanceEntry.APPROVED }
        compose.setContent {
            NgoTheme {
                ContactEditPage(ali, paidOnly.size, busy = false, notice = null, onSave = { _, _ -> }, onRemove = {}, onCancel = {},
                    money = paidOnly.map { it.id to entrySentence(it, settings) }, moneySummary = moneySummary(paidOnly, settings))
            }
        }
        compose.onNodeWithText("Paid to them: 1,500.00 MVR.").assertExists()
        compose.onNodeWithText("Received from them", substring = true).assertDoesNotExist()
    }
}
