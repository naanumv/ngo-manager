package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.PermissionChange
import mv.mns.ngo.data.Position
import mv.mns.ngo.ui.access.AccessEditScreen
import mv.mns.ngo.ui.access.PositionEditScreen
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Direct, inherited and effective access, and what saving changes (redesign stage 4). */
@RunWith(RobolectricTestRunner::class)
class PermissionChangeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun countsWhatIsGivenAndTakenAway_withWhatTheyInclude() {
        assertTrue(PermissionChange.of(listOf(Permission.ViewFinance.id), listOf(Permission.ViewFinance.id)).none)
        val c = PermissionChange.of(listOf(Permission.ViewFinance.id), listOf(Permission.ViewHistory.id))
        val finance = Permission.withIncluded(listOf(Permission.ViewFinance.id)).toSet()
        val history = Permission.withIncluded(listOf(Permission.ViewHistory.id)).toSet()
        assertEquals((finance - history).size, c.taken)
        assertEquals((history - finance).size, c.given)
        // The same permissions in another order, or with what they already include spelled out: no change.
        val manage = Permission.withIncluded(listOf(Permission.ManageAccess.id))
        assertTrue(PermissionChange.of(listOf(Permission.ManageAccess.id), manage.reversed()).none)
    }

    @Test
    fun aPositionChange_countsWhatEachPersonAlreadyHasFromElsewhere() {
        val treasurer = Position("p1", "Treasurer", listOf(Permission.ViewFinance.id))
        // Ali already sees the history personally; Mariyam does not; the owner and the person saving are not changed.
        val ali = AccessEntry("ali@bvism.mv", true, false, Permission.withIncluded(listOf(Permission.ViewFinance.id, Permission.ViewHistory.id)),
            position = "p1", extras = listOf(Permission.ViewHistory.id))
        val mariyam = AccessEntry("mariyam@bvism.mv", true, false, Permission.withIncluded(listOf(Permission.ViewFinance.id)), position = "p1", extras = emptyList())
        val owner = AccessEntry("owner@bvism.mv", true, true, emptyList(), position = "p1")
        val me = mariyam.copy(email = "me@bvism.mv")
        val people = listOf(ali, mariyam, owner, me)
        val withHistory = treasurer.copy(permissions = Permission.withIncluded(listOf(Permission.ViewFinance.id, Permission.ViewHistory.id)))
        val changes = PermissionChange.forPeople(withHistory, listOf(treasurer), people, emptyList(), "me@bvism.mv").toMap()
        assertEquals(setOf("mariyam@bvism.mv"), changes.keys)
        assertEquals(Permission.withIncluded(listOf(Permission.ViewHistory.id)).toSet().minus(Permission.withIncluded(listOf(Permission.ViewFinance.id)).toSet()).size,
            changes.getValue("mariyam@bvism.mv").given)
        // Taking finance away from the position: Ali keeps history, loses finance.
        val taken = PermissionChange.forPeople(treasurer.copy(permissions = emptyList()), listOf(treasurer), people, emptyList(), "me@bvism.mv").toMap()
        assertTrue(taken.getValue("ali@bvism.mv").taken > 0)
        assertEquals(0, taken.getValue("ali@bvism.mv").given)
    }

    @Test
    fun aPersonsAccessSaysWhereItComesFrom() {
        val treasurer = Position("p1", "Treasurer", listOf(Permission.ViewFinance.id))
        val entry = AccessEntry("ali@bvism.mv", true, false, Permission.withIncluded(listOf(Permission.ViewFinance.id, Permission.ViewHistory.id)),
            position = "p1", extras = listOf(Permission.ViewHistory.id))
        compose.setContent { NgoTheme { AccessEditScreen(entry, listOf(entry), iAmOwner = true, busy = false, notice = null, onSave = {}, onCancel = {},
            positions = listOf(treasurer)) } }
        compose.onNodeWithText("2 permissions in all: 1 from the position, 1 given personally.", substring = true).assertExists()
        // Nothing changed yet: nothing said about saving.
        assertEquals(0, compose.onAllNodes(androidx.compose.ui.test.hasText("Saving gives", substring = true)).fetchSemanticsNodes().size)
    }

    @Test
    fun changedBySomeoneElseMeanwhile_savingIsSaidAgainstWhatIsStoredNow() {
        // Opened with finance only; meanwhile another administrator also gave the history. Saving what is chosen here
        // (finance only) takes the history away again, and the page says so.
        val opened = AccessEntry("ali@bvism.mv", true, false, Permission.withIncluded(listOf(Permission.ViewFinance.id)),
            extras = listOf(Permission.ViewFinance.id))
        val now = opened.copy(permissions = Permission.withIncluded(listOf(Permission.ViewFinance.id, Permission.ViewHistory.id)),
            extras = listOf(Permission.ViewFinance.id, Permission.ViewHistory.id))
        compose.setContent { NgoTheme { AccessEditScreen(opened, listOf(now), iAmOwner = true, busy = false, notice = null, onSave = {}, onCancel = {},
            stored = now) } }
        compose.onNodeWithText("Saving takes away", substring = true).assertExists()
    }

    @Test
    fun aPositionSaysWhatSavingChanges() {
        val treasurer = Position("p1", "Treasurer", listOf(Permission.ViewFinance.id))
        compose.setContent { NgoTheme { PositionEditScreen(treasurer.copy(permissions = listOf(Permission.ViewFinance.id)), emptyList(), 1,
            busy = false, notice = null, onSave = {}, onRemove = {}, onCancel = {}) } }
        assertEquals(0, compose.onAllNodes(androidx.compose.ui.test.hasText("Saving gives", substring = true)).fetchSemanticsNodes().size)
    }
}
