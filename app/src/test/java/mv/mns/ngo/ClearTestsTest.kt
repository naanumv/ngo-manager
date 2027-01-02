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
        compose.setContent { NgoTheme { ClearTestsPage(Result.success(counts), busy = false, result = null, onClear = { p, _, _ -> cleared = p }, onBack = {}) } }
        val app = compose.activity
        open(app.getString(R.string.tests_finance))
        // Opening the module ticks nothing (reviewer, 2026-12-21); its parts appear under it, each unticked; parts
        // holding nothing are not offered. The budgets are kept by not ticking them.
        compose.onNodeWithText(app.getString(R.string.tests_piece_budgets)).performScrollTo().assertIsOff()
        compose.onNodeWithText(app.getString(R.string.tests_piece_entries)).performScrollTo().assertIsOff().performClick().assertIsOn()
        compose.onNodeWithText(app.getString(R.string.tests_piece_starts)).performScrollTo().assertIsOff().performClick().assertIsOn()
        compose.onNodeWithText(app.getString(R.string.tests_clear)).performScrollTo().performClick()
        // The review says what goes, and that everything else stays.
        compose.onNodeWithText(app.getString(R.string.tests_review_rest)).performScrollTo().assertExists()
        compose.onNodeWithText(app.getString(R.string.tests_remove_permanently)).performScrollTo().performClick()
        assertEquals(setOf(TestPiece.FINANCE_ENTRIES, TestPiece.FINANCE_STARTS), cleared)
    }

    @Test
    fun onlyTheTestPeopleWhoServedBefore_andRealUseWithoutClearing() {
        // Owner, 2026-12-06: keep the committee and its real former members; take off only the test people.
        val counts = TestCounts(mapOf(TestPiece.GROUP_PAST to 2), groups = listOf(
            mv.mns.ngo.data.TestGroup("edu", "Education committee", listOf("Real Person, Chair", "Test Person"), hasGroupsUnder = false)))
        var cleared: Set<TestPiece>? = null
        var choices: mv.mns.ngo.data.TestChoices? = null
        var live: Boolean? = null
        compose.setContent { NgoTheme { ClearTestsPage(Result.success(counts), busy = false, result = null,
            onClear = { p, l, c -> cleared = p; live = l; choices = c }, onBack = {}) } }
        val app = compose.activity
        open(app.getString(R.string.tests_groups))
        compose.onNodeWithText(app.getString(R.string.tests_piece_group_past)).performScrollTo().performClick()
        // Each person under the group, none ticked to begin with (owner, 2026-12-07); only the test person is chosen.
        compose.onNodeWithText("Real Person, Chair").performScrollTo().assertIsOff()
        compose.onNodeWithText("Test Person").performScrollTo().assertIsOff().performClick().assertIsOn()
        compose.onNodeWithText(app.getString(R.string.tests_clear)).performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.tests_remove_permanently)).performScrollTo().performClick()
        assertEquals(setOf(TestPiece.GROUP_PAST), cleared)
        assertEquals(mapOf("edu" to setOf(1)), choices?.pastOf)
        assertEquals(false, live)
        // Real use is its own step (reviewer, 2026-12-22): its own question and button, nothing cleared with it.
        compose.onNodeWithText(app.getString(R.string.tests_start_real_use)).performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.tests_real_use_now)).performScrollTo().performClick()
        assertEquals(emptySet<TestPiece>(), cleared)
        assertEquals(true, live)
    }

    @Test
    fun onlyTheYearsWhoseReportWasATestAreCleared() {
        // Owner, 2026-12-31: 2025's report was a test; 2024's is real and stays.
        val counts = TestCounts(mapOf(TestPiece.TEST_REPORTS to 2), reportYears = listOf("2025", "2024"))
        var cleared: Set<TestPiece>? = null
        var choices: mv.mns.ngo.data.TestChoices? = null
        compose.setContent { NgoTheme { ClearTestsPage(Result.success(counts), busy = false, result = null,
            onClear = { p, _, c -> cleared = p; choices = c }, onBack = {}) } }
        val app = compose.activity
        open(app.getString(R.string.tests_reports))
        compose.onNodeWithText(app.getString(R.string.tests_piece_test_reports)).performScrollTo().assertIsOff().performClick()
        // Each year under it, none ticked to begin with.
        compose.onNodeWithText("2024").performScrollTo().assertIsOff()
        compose.onNodeWithText("2025").performScrollTo().assertIsOff().performClick().assertIsOn()
        compose.onNodeWithText(app.getString(R.string.tests_clear)).performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.tests_remove_permanently)).performScrollTo().performClick()
        assertEquals(setOf(TestPiece.TEST_REPORTS), cleared)
        assertEquals(setOf("2025"), choices?.reportYears)
    }

    @Test
    fun classesAreClearedTooAndClearingPeopleGivesActivitiesTheirGuestsByName() {
        val counts = TestCounts(mapOf(TestPiece.CLASSES to 3))
        var cleared: Set<TestPiece>? = null
        compose.setContent { NgoTheme { ClearTestsPage(Result.success(counts), busy = false, result = null, onClear = { p, _, _ -> cleared = p }, onBack = {}) } }
        val app = compose.activity
        open(app.getString(R.string.tests_classes))
        compose.onNodeWithText(app.getString(R.string.tests_piece_classes)).performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.tests_clear)).performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.tests_remove_permanently)).performScrollTo().performClick()
        assertEquals(setOf(TestPiece.CLASSES), cleared)
        // People cleared, activities kept: the people an activity had chosen are its typed guests again, each once.
        assertEquals(listOf("Ali", "Aminath Sofaa"), mv.mns.ngo.data.TestLinks.guestsAgain(listOf("Ali", " "), listOf("Aminath Sofaa", "ali")))
    }

    /** Owner, 2026-12-21: a class made for testing goes on its own; the real classes stay. */
    @Test
    fun oneClassMadeForTesting_isClearedOnItsOwn() {
        val counts = TestCounts(mapOf(TestPiece.CLASSES to 2, TestPiece.TEST_CLASSES to 2),
            classes = listOf(mv.mns.ngo.data.TestClass("arabic", "Arabic level 1"), mv.mns.ngo.data.TestClass("try", "Trial class")))
        var cleared: Set<TestPiece>? = null
        var choices: mv.mns.ngo.data.TestChoices? = null
        compose.setContent { NgoTheme { ClearTestsPage(Result.success(counts), busy = false, result = null, onClear = { p, _, c -> cleared = p; choices = c }, onBack = {}) } }
        val app = compose.activity
        open(app.getString(R.string.tests_classes))
        // "Every class" stays unticked; the test classes are chosen one by one.
        compose.onNodeWithText(app.getString(R.string.tests_piece_classes)).performScrollTo().assertIsOff()
        compose.onNodeWithText(app.getString(R.string.tests_piece_test_classes)).performScrollTo().performClick()
        compose.onNodeWithText("Trial class").performScrollTo().assertIsOff().performClick().assertIsOn()
        compose.onNodeWithText(app.getString(R.string.tests_clear)).performScrollTo().performClick()
        // The review names the class that goes.
        compose.onNodeWithText(app.getString(R.string.tests_piece_test_classes) + ": Trial class").performScrollTo().assertExists()
        compose.onNodeWithText(app.getString(R.string.tests_remove_permanently)).performScrollTo().performClick()
        assertEquals(setOf(TestPiece.TEST_CLASSES), cleared)
        assertEquals(setOf("try"), choices?.wholeClasses)
    }

    /** Opens a module (a row that says its name and state, never a tick). */
    private fun open(module: String) {
        compose.onNode(androidx.compose.ui.test.hasContentDescription(module, substring = true)).performScrollTo().performClick()
    }

    @Test
    fun whatStaysButPointsToWhatGoesIsSaid() {
        // Reviewer, 2026-12-27: clearing members while keeping activities leaves names behind; said before clearing.
        val left = mv.mns.ngo.data.TestLinks.leftBehind(setOf(mv.mns.ngo.data.TestPiece.MEMBER_RECORDS))
        org.junit.Assert.assertTrue(mv.mns.ngo.data.TestLinks.Link.MEMBERS_IN_ACTIVITIES in left)
        // Both going: nothing left pointing.
        org.junit.Assert.assertTrue(mv.mns.ngo.data.TestLinks.leftBehind(setOf(mv.mns.ngo.data.TestPiece.MEMBER_RECORDS,
            mv.mns.ngo.data.TestPiece.ACTIVITIES, mv.mns.ngo.data.TestPiece.MEETINGS_HELD)).isEmpty())
    }
}
