package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.data.InventoryRules
import mv.mns.ngo.data.Thing
import mv.mns.ngo.data.ThingMove
import mv.mns.ngo.ui.inventory.InventoryListPage
import mv.mns.ngo.ui.inventory.ThingPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Inventory (owner, 2026-12-28): things, who keeps how many, and movements that keep the counts right. */
@RunWith(RobolectricTestRunner::class)
class InventoryTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val shirts = Thing("t1", "T-shirts", unit = "pieces", counts = mapOf("p1" to 20, "x:store" to 30), names = mapOf("p1" to "Ali", "x:store" to "Store"))
    private fun move(kind: String, count: Int, from: String = "", to: String = "", toName: String = "") =
        ThingMove("", "t1", "T-shirts", kind, count, "2026-12-28", from = from, to = to, toName = toName)

    @Test
    fun movementsChangeOnlyTheCountsTheyShould() {
        // Received into a new holder's keeping: named, the total up.
        val received = InventoryRules.after(shirts, move(ThingMove.RECEIVED, 10, to = "p2", toName = "Aisha"))
        assertEquals(mapOf("p1" to 20, "x:store" to 30, "p2" to 10), received.counts)
        assertEquals("Aisha", received.names["p2"])
        assertEquals(60, received.total)
        // Given out: out of the giver's keeping only.
        assertEquals(mapOf("p1" to 15, "x:store" to 30), InventoryRules.after(shirts, move(ThingMove.GIVEN, 5, from = "p1")).counts)
        // Passed on: the total stays; a holder left with none is no longer listed.
        val passed = InventoryRules.after(shirts, move(ThingMove.PASSED, 20, from = "p1", to = "p2", toName = "Aisha"))
        assertEquals(mapOf("x:store" to 30, "p2" to 20), passed.counts)
        assertEquals(50, passed.total)
        assertTrue("p1" !in passed.names)
        // A count put right: the number they keep now.
        assertEquals(mapOf("p1" to 18, "x:store" to 30), InventoryRules.after(shirts, move(ThingMove.COUNTED, 18, from = "p1")).counts)
    }

    @Test
    fun aMovementThatCannotBeIsRefusedBeforeSaving() {
        assertEquals(R.string.inventory_more_than_held, InventoryRules.problem(shirts, move(ThingMove.GIVEN, 21, from = "p1")))
        assertEquals(R.string.inventory_count_wrong, InventoryRules.problem(shirts, move(ThingMove.GIVEN, 0, from = "p1")))
        assertEquals(R.string.inventory_holder_needed, InventoryRules.problem(shirts, move(ThingMove.RECEIVED, 5)))
        assertEquals(R.string.inventory_holder_needed, InventoryRules.problem(shirts, move(ThingMove.PASSED, 5, from = "p1", to = "p1")))
        assertNull(InventoryRules.problem(shirts, move(ThingMove.GIVEN, 20, from = "p1")))
        // A thing kept one by one is never more than one.
        val laptop = Thing("t2", "Laptop", single = true, counts = mapOf("p1" to 1))
        assertEquals(R.string.inventory_single_one, InventoryRules.problem(laptop, move(ThingMove.RECEIVED, 1, to = "p2")))
        assertNull(InventoryRules.problem(laptop, move(ThingMove.PASSED, 1, from = "p1", to = "p2")))
    }

    @Test
    fun aPlaceOrSomeoneOutsideHasAKeyOfItsOwn() {
        assertEquals("x:office-store", Thing.otherKey("  Office store "))
        assertEquals(listOf("T-shirts" to 20), InventoryRules.heldBy(listOf(shirts, Thing("t3", "Canes")), "p1").map { it.first.name to it.second })
    }

    @Test
    fun aHolderSeesWhatTheyKeepFirst_andEveryThingWhenAllowed() {
        compose.setContent { NgoTheme { InventoryListPage(listOf(shirts), myKey = "p1", seesAll = true, records = true, problem = null, notice = null,
            returnTo = null, onOpen = {}, onAdd = {}, onBack = {}) } }
        val rows = compose.classicRows()
        assertEquals("Add a thing", rows.first())
        assertTrue(rows.toString(), rows.indexOf("What you keep") < rows.indexOf("1 thing"))
        assertTrue(rows.toString(), rows.any { it.startsWith("T-shirts. 20 pieces") })
        assertTrue(rows.toString(), rows.any { it.startsWith("T-shirts. 50 pieces, kept by 2") })
    }

    @Test
    fun aHolderWithoutTheRightGivesOutOnlyFromTheirOwn() {
        compose.setContent { NgoTheme { ThingPage(shirts, emptyList(), myKey = "p1", records = false, nameOf = { shirts.names[it] ?: it }, busy = false,
            notice = null, returnTo = null, onMove = {}, onChange = {}, onBack = {}) } }
        val rows = compose.classicRows()
        assertTrue(rows.toString(), "Give out" in rows && "Pass on to someone" in rows)
        assertTrue(rows.toString(), "Record what was received" !in rows && "Change this thing" !in rows && "Put a count right" !in rows)
        assertTrue(rows.toString(), rows.indexOf("Store: 30 pieces") > rows.indexOf("Who keeps them"))
    }
}
