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
    fun aPositionSaysWhatSavingChanges() {
        val treasurer = Position("p1", "Treasurer", listOf(Permission.ViewFinance.id))
        compose.setContent { NgoTheme { PositionEditScreen(treasurer.copy(permissions = listOf(Permission.ViewFinance.id)), emptyList(), 1,
            busy = false, notice = null, onSave = {}, onRemove = {}, onCancel = {}) } }
        assertEquals(0, compose.onAllNodes(androidx.compose.ui.test.hasText("Saving gives", substring = true)).fetchSemanticsNodes().size)
    }
}
