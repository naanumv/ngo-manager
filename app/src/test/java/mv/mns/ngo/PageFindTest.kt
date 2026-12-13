package mv.mns.ngo

import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.findIn
import org.junit.Assert.assertEquals
import org.junit.Test

/** Finding a word in a note, a notice or a policy (owner, 2026-12-13): the places it is, in order. */
class PageFindTest {
    private val rows = listOf(
        ClassicRow.Line("about", "Posted by Ali on 9 Dec 2026."),
        ClassicRow.Heading("h", "Budget"),
        ClassicRow.Line("p-0", "The budget for the camp is 20,000."),
        ClassicRow.Item("q-1", "Travel", "Budget line for tickets"),
        ClassicRow.Action("change", "Change the budget") {},
        ClassicRow.Line("p-1", "ބަޖެޓް ފާސްކުރެވިއްޖެ."))

    @Test
    fun everyPlaceWithTheWordInOrder_buttonsLeftOut() {
        assertEquals(listOf("h", "p-0", "q-1"), findIn(rows, " budget "))
        assertEquals(listOf("p-1"), findIn(rows, "ބަޖެޓް"))
        assertEquals(emptyList<String>(), findIn(rows, "  "))
        assertEquals(emptyList<String>(), findIn(rows, "hall"))
    }
}
