package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.TestCounts
import mv.mns.ngo.data.TestPiece
import mv.mns.ngo.ui.home.ClearTestsPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Clearing test entries part by part: a module ticks all its parts, and any part can be kept (owner, 2026-11-08). */
@RunWith(RobolectricTestRunner::class)
class ClearTestsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun tickingFinanceTicksItsPartsAndOneCanBeKept() {
        val counts = TestCounts(mapOf(TestPiece.FINANCE_ENTRIES to 140, TestPiece.FINANCE_BUDGETS to 4, TestPiece.FINANCE_STARTS to 2,
            TestPiece.ACTIVITIES to 30))
        var cleared: Set<TestPiece>? = null
        compose.setContent { NgoTheme { ClearTestsPage(Result.success(counts), busy = false, result = null, onClear = { p, _ -> cleared = p }, onBack = {}) } }
        val app = compose.activity
        compose.onNodeWithText(app.getString(R.string.tests_finance)).performScrollTo().performClick()
        // Its parts appear under it, each ticked; parts holding nothing are not offered.
        compose.onNodeWithText(app.getString(R.string.tests_piece_entries)).performScrollTo().assertIsOn()
        compose.onNodeWithText(app.getString(R.string.tests_piece_budgets)).performScrollTo().assertIsOn()
        compose.onNodeWithText(app.getString(R.string.tests_piece_starts)).performScrollTo().assertIsOn()
        // Keep the budgets.
        compose.onNodeWithText(app.getString(R.string.tests_piece_budgets)).performClick().assertIsOff()
        compose.onNodeWithText(app.getString(R.string.tests_clear)).performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.tests_clear_yes)).performScrollTo().performClick()
        assertEquals(setOf(TestPiece.FINANCE_ENTRIES, TestPiece.FINANCE_STARTS), cleared)
    }

    @Test
    fun classesAreClearedTooAndClearingPeopleGivesActivitiesTheirGuestsByName() {
        val counts = TestCounts(mapOf(TestPiece.CLASSES to 3))
        var cleared: Set<TestPiece>? = null
        compose.setContent { NgoTheme { ClearTestsPage(Result.success(counts), busy = false, result = null, onClear = { p, _ -> cleared = p }, onBack = {}) } }
        val app = compose.activity
        compose.onNodeWithText(app.getString(R.string.tests_classes)).performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.tests_clear)).performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.tests_clear_yes)).performScrollTo().performClick()
        assertEquals(setOf(TestPiece.CLASSES), cleared)
        // People cleared, activities kept: the people an activity had chosen are its typed guests again, each once.
        assertEquals(listOf("Ali", "Aminath Sofaa"), mv.mns.ngo.data.TestLinks.guestsAgain(listOf("Ali", " "), listOf("Aminath Sofaa", "ali")))
    }
}
