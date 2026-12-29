package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.data.InventoryImport
import mv.mns.ngo.data.InventoryRules
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.Thing
import mv.mns.ngo.data.ThingMove
import mv.mns.ngo.ui.inventory.InventoryListPage
import mv.mns.ngo.ui.inventory.ThingFormPage
import mv.mns.ngo.ui.inventory.ThingPage
import mv.mns.ngo.ui.theme.NgoTheme
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
            returnTo = null, onOpen = {}, onAdd = {}, onImport = {}, onBack = {}) } }
        val rows = compose.classicRows()
        assertEquals("Add a thing", rows.first())
        assertEquals("Bring in earlier records", rows[1])
        assertTrue(rows.toString(), rows.indexOf("What you keep") < rows.indexOf("1 thing"))
        assertTrue(rows.toString(), rows.any { it.startsWith("T-shirts. 20 pieces") })
        // Who keeps them, by name, the one keeping most first (owner, 2026-12-28: not "kept by 2").
        assertTrue(rows.toString(), rows.any { it.startsWith("T-shirts. 50 pieces, kept by Store and Ali") })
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

    private val sized = Thing("s1", "T-shirts 2025", sizes = listOf("Small", "Large"), counts = mapOf("p1" to 38),
        bySize = mapOf("p1" to mapOf("Small" to 14, "Large" to 24)), names = mapOf("p1" to "Ali"))
    private fun sizedMove(kind: String, count: Int, size: String, from: String = "", to: String = "") =
        ThingMove("", "s1", "T-shirts 2025", kind, count, "2026-12-28", from = from, to = to, toName = if (to.isEmpty()) "" else "Aisha", size = size)

    @Test
    fun sizesKeepOneRecordRight_eachSizeOnItsOwn() {
        val sold = InventoryRules.after(sized, sizedMove(ThingMove.GIVEN, 2, "Large", from = "p1"))
        assertEquals(mapOf("Small" to 14, "Large" to 22), sold.bySize["p1"])
        assertEquals(36, sold.counts["p1"])
        val passed = InventoryRules.after(sized, sizedMove(ThingMove.PASSED, 14, "Small", from = "p1", to = "p2"))
        assertEquals(mapOf("Large" to 24), passed.bySize["p1"])
        assertEquals(mapOf("Small" to 14), passed.bySize["p2"])
        assertEquals(listOf("Small" to 14, "Large" to 24), passed.sizeTotals())
        // A count put right for one size only.
        assertEquals(mapOf("Small" to 10, "Large" to 24), InventoryRules.after(sized, sizedMove(ThingMove.COUNTED, 10, "Small", from = "p1")).bySize["p1"])
        // Which size must be said, and not more than kept of it.
        assertEquals(R.string.inventory_size_needed, InventoryRules.problem(sized, sizedMove(ThingMove.GIVEN, 1, "", from = "p1")))
        assertEquals(R.string.inventory_size_needed, InventoryRules.problem(sized, sizedMove(ThingMove.GIVEN, 1, "Medium", from = "p1")))
        assertEquals(R.string.inventory_more_than_held, InventoryRules.problem(sized, sizedMove(ThingMove.GIVEN, 15, "Small", from = "p1")))
        assertNull(InventoryRules.problem(sized, sizedMove(ThingMove.GIVEN, 14, "Small", from = "p1")))
    }

    @Test
    fun sizesCanBeAddedButNotTakenWhileHeld() {
        // Each once, as first written; commas and empty lines are fine.
        assertEquals(listOf("Small", "Medium", "Large"), InventoryRules.sizesOf("Small\n Medium, \nmedium\nLarge\n"))
        assertNull(InventoryRules.sizesProblem(sized, sized.copy(sizes = listOf("Small", "Large", "Extra Large"))))
        assertEquals(R.string.inventory_size_in_use, InventoryRules.sizesProblem(sized, sized.copy(sizes = listOf("Small"))))
        // Sizes for what is already counted: only with each keeper's pieces split among them exactly.
        assertEquals(R.string.inventory_sizes_split_wrong, InventoryRules.sizesProblem(shirts, shirts.copy(sizes = listOf("Small"))))
        val split = shirts.copy(sizes = listOf("Small", "Large"), bySize = mapOf("p1" to mapOf("Small" to 5, "Large" to 15), "x:store" to mapOf("Small" to 30, "Large" to 0)))
        assertNull(InventoryRules.sizesProblem(shirts, split))
        assertEquals(R.string.inventory_sizes_split_wrong, InventoryRules.sizesProblem(shirts, split.copy(bySize = split.bySize + ("p1" to mapOf("Small" to 5)))))
        assertEquals(R.string.inventory_sizes_twice, InventoryRules.sizesProblem(null, Thing("", "Caps", sizes = listOf("Red", "red"))))
    }

    private val members = listOf(Person("m1", "Saddam Hussain"), Person("m2", "Ali Amjad"), Person("m3", "Ali Shameem"))
    private fun import(table: List<List<String>>, existing: List<Thing> = emptyList()) =
        InventoryImport.check(table, existing, members, "m2", "Ali Amjad", "2026-12-28", "Brought in from earlier records", "Naanu")

    @Test
    fun anImportReadsItsOwnColumnsAndCommonOtherNames_rowsOfOneThingMakeOneRecord() {
        val c = import(listOf(
            listOf("Total Asset Types", "11"),
            listOf("Item ID", "Item Name", "Size", "Current Stock", "Current Handler / Responsible Person", "Donor / Funding Source", "Notes"),
            listOf("FR-002", "T-shirts 2025", "Small", "14", "Saddam (General Secretary)", "NGO Fund", "Fundraising"),
            listOf("FR-002", "t-shirts 2025", "Large", "24", "Office store", "NGO Fund", ""),
            listOf("PH-001", "Nokia E63 Phone", "", "1", "", "Saddam", ""),
            listOf("XX", "", "", "3", "", "", ""),
            listOf("MC-001", "White canes", "", "many", "", "", "")))
        assertEquals(listOf("T-shirts 2025", "Nokia E63 Phone"), c.ready.map { it.thing.name })
        val shirts = c.ready[0]
        assertEquals(listOf("Small", "Large"), shirts.thing.sizes)
        assertEquals("Fundraising", shirts.thing.note)
        // Saddam found by the start of his name, the role in brackets left out; a place kept by its name.
        assertEquals(listOf("m1" to "Small", "x:office-store" to "Large"), shirts.moves.map { it.to to it.size })
        assertTrue(shirts.moves.all { it.kind == ThingMove.RECEIVED && it.note == "Brought in from earlier records" && it.source == "NGO Fund" })
        // Not said who keeps it: the one chosen on the page. The sheet's own codes are not used.
        assertEquals("m2", c.ready[1].moves.single().to)
        assertEquals("", c.ready[1].thing.serial)
        assertEquals(listOf(6, 7), c.problems.map { it.line })
    }

    @Test
    fun theListShowsOneKindAtATime() {
        val laptop = Thing("l", "Laptop", single = true, counts = mapOf("p1" to 1))
        val canes = Thing("c", "Canes", counts = mapOf("x:store" to 9))
        val all = listOf(laptop, canes)
        assertEquals(listOf(laptop), all.filter { InventoryRules.shows(it, InventoryRules.SHOW_SINGLE) })
        assertEquals(listOf(canes), all.filter { InventoryRules.shows(it, InventoryRules.SHOW_COUNTED) })
        assertEquals(listOf(laptop), all.filter { InventoryRules.shows(it, InventoryRules.SHOW_PEOPLE) })
        assertEquals(listOf(canes), all.filter { InventoryRules.shows(it, InventoryRules.SHOW_PLACES) })
        assertEquals(all, all.filter { InventoryRules.shows(it, InventoryRules.SHOW_ALL) })
    }

    /** Each part received on its real day when the sheet says it (reviewer, 2026-12-28), never on a day still to come. */
    @Test
    fun anImportKeepsTheDayEachThingWasReceived() {
        val c = import(listOf(listOf("Thing", "How many", "Date received"),
            listOf("Braille slates", "4", "15/03/2024"), listOf("Canes", "2", ""), listOf("Radios", "1", "01/01/2030")))
        assertEquals(listOf("2024-03-15", "2026-12-28"), c.ready.map { it.moves.single().date })
        assertEquals(listOf(4), c.problems.map { it.line })
    }

    @Test
    fun anImportLeavesWhatIsThereAndAsksWhenItCannotTell() {
        val c = import(listOf(listOf("Thing", "How many", "Kept by", "Its number"),
            listOf("Laptop", "1", "Ali", "LT-02"),
            listOf("T-shirts", "5", "", "")), existing = listOf(shirts))
        assertEquals(listOf("T-shirts"), c.already)
        val laptop = c.ready.single()
        // One with its own number is kept one by one; "Ali" could be two members, so it is kept as written.
        assertTrue(laptop.thing.single)
        assertEquals("LT-02", laptop.thing.serial)
        assertEquals("x:ali", laptop.moves.single().to)
        assertEquals(listOf(InventoryImport.THING), import(listOf(listOf("Name of the person", "Age"))).missing)
        assertEquals(1, InventoryImport.count(""))
        assertEquals(89, InventoryImport.count("89 pieces"))
        assertNull(InventoryImport.count("many"))
    }

    @Test
    fun addingAThingStartsWithWhatWeHaveNow_eachSizeReceivedToday() {
        var saved: Pair<Thing, List<ThingMove>>? = null
        compose.setContent { NgoTheme { ThingFormPage(null, myKey = "m1", myName = "Saddam Hussain", persons = members, today = "2026-12-28",
            busy = false, notice = null, onSave = { t, start -> saved = t to start }, onBack = {}) } }
        compose.type("What it is", "Caps")
        compose.type("Sizes or kinds", "Red\nBlue")
        compose.type("How many Red", "10")
        compose.type("How many Blue", "4")
        compose.onNode(hasText("Add") and hasClickAction()).performScrollTo().performClick()
        val (thing, start) = saved!!
        assertEquals(listOf("Red", "Blue"), thing.sizes)
        assertEquals(listOf("Red" to 10, "Blue" to 4), start.map { it.size to it.count })
        assertTrue(start.all { it.kind == ThingMove.RECEIVED && it.to == "m1" && it.date == "2026-12-28" })
    }

    /** Owner, 2026-12-28: a name written for a keeper ("Saddam") becomes the one person in People, never a new one. */
    @Test
    fun aWrittenKeeperIsLinkedToTheirPerson() {
        val laptops = Thing("l1", "Laptops", counts = mapOf("x:saddam" to 2, "m2" to 1), names = mapOf("x:saddam" to "Saddam", "m2" to "Ali Amjad"))
        val canes = Thing("c1", "Canes", counts = mapOf("x:bvism-distribution-team" to 160), names = mapOf("x:bvism-distribution-team" to "BVISM Distribution Team"))
        assertEquals(listOf("x:bvism-distribution-team" to "BVISM Distribution Team", "x:saddam" to "Saddam"), InventoryRules.unlinked(listOf(laptops, canes)))
        val linked = InventoryRules.linked(laptops, "x:saddam", "m1", "Saddam Hussain")
        assertEquals(mapOf("m2" to 1, "m1" to 2), linked.counts)
        assertEquals("Saddam Hussain", linked.names["m1"])
        assertFalse("x:saddam" in linked.names)
        // Sizes go with them, added to what the person already keeps.
        val sizedThing = Thing("s1", "T-shirts", sizes = listOf("S", "M"), counts = mapOf("x:store" to 3, "m1" to 1),
            bySize = mapOf("x:store" to mapOf("S" to 2, "M" to 1), "m1" to mapOf("S" to 1)))
        assertEquals(mapOf("m1" to mapOf("S" to 3, "M" to 1)), InventoryRules.linked(sizedThing, "x:store", "m1", "Saddam Hussain").bySize)
    }

    @Test
    fun theLinkPagesNameEachWrittenKeeperAndWhatTheyKeep() {
        val laptops = Thing("l1", "Laptops", counts = mapOf("x:saddam" to 2), names = mapOf("x:saddam" to "Saddam"))
        compose.setContent { NgoTheme { mv.mns.ngo.ui.inventory.LinkNamesPage(listOf("x:saddam" to "Saddam"), listOf(laptops), null, null, {}, {}) } }
        assertTrue(compose.classicRows().toString(), compose.classicRows().any { it.startsWith("Saddam. Keeps: Laptops") })
    }

    /** Reviewer, 2026-12-28: two people with the same name are told apart when choosing who a keeper is. */
    @Test
    fun samenamedPeopleAreToldApart() {
        val people = listOf(mv.mns.ngo.data.Person("a", "Ali Ahmed", listValues = mapOf("no" to "12")),
            mv.mns.ngo.data.Person("b", "Ali Ahmed", joinedOn = "2020-01-05"), mv.mns.ngo.data.Person("c", "Saddam"))
        assertEquals(listOf("a" to "Ali Ahmed (12)", "b" to "Ali Ahmed (2020-01-05)", "c" to "Saddam"), InventoryRules.personChoices(people))
    }
}
