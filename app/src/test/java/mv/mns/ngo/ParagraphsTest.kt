package mv.mns.ngo

import mv.mns.ngo.data.Paragraphs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

/** A note changed one paragraph at a time, never the wrong one, never two people's words lost (owner, 2026-12-05). */
class ParagraphsTest {
    private val text = "Next meeting\n\nSaturday at 8.\nBring the budget.\nAgenda below."

    @Test
    fun changingOneParagraphChangesExactlyThatLine() {
        assertEquals(listOf("Next meeting", "Saturday at 8.", "Bring the budget.", "Agenda below."), Paragraphs.of(text))
        assertEquals("Next meeting\n\nSunday at 8.\nBring the budget.\nAgenda below.", Paragraphs.change(text, 1, "Saturday at 8.", "Sunday at 8."))
        // A new line written inside it splits it in two, at that place.
        assertEquals("Next meeting\n\nSaturday\nat 8.\nBring the budget.\nAgenda below.", Paragraphs.change(text, 1, "Saturday at 8.", "Saturday\nat 8."))
        // All its words taken out: it is removed.
        assertEquals("Next meeting\n\nSaturday at 8.\nAgenda below.", Paragraphs.change(text, 2, "Bring the budget.", ""))
    }

    @Test
    fun anotherPersonsChangeMeanwhile_isNeverOverwritten() {
        // Someone added a paragraph above: the one opened is found where it is now.
        val added = "Next meeting\nAll welcome.\n\nSaturday at 8.\nBring the budget.\nAgenda below."
        assertEquals("Next meeting\nAll welcome.\n\nSaturday at 8.\nBring last year's budget.\nAgenda below.",
            Paragraphs.change(added, 2, "Bring the budget.", "Bring last year's budget."))
        // Someone changed the very paragraph: nothing is changed.
        assertNull(Paragraphs.change(text.replace("Bring the budget.", "Bring both budgets."), 2, "Bring the budget.", "Bring it."))
    }

    @Test
    fun joiningWithTheOneAbove_andAddingBetween() {
        assertEquals("Next meeting\n\nSaturday at 8. Bring the budget.\nAgenda below.", Paragraphs.joinAbove(text, 2, "Bring the budget.", "Saturday at 8."))
        // Over a blank line too.
        assertEquals("Next meeting Saturday at 8.\nBring the budget.\nAgenda below.", Paragraphs.joinAbove(text, 1, "Saturday at 8.", "Next meeting"))
        assertNull(Paragraphs.joinAbove(text, 0, "Next meeting", ""))
        assertEquals("Next meeting\n\nSaturday at 8.\nIn the office.\nBring the budget.\nAgenda below.",
            Paragraphs.addAfter(text, 1, "Saturday at 8.", "In the office."))
        assertEquals("Hello\nNext meeting\n\nSaturday at 8.\nBring the budget.\nAgenda below.", Paragraphs.addAfter(text, -1, "", "Hello"))
    }

    /** Separator lines are told apart from words (reviewer, 2026-12-21: no arrows on separator lines). */
    @Test
    fun separatorLines() {
        listOf("-----", "* * *", "_____", "═══════", "- - - - -", "#####", "...").forEach { assertTrue(it, Paragraphs.isSeparator(it)) }
        listOf("--", "- Item one", "1.", "Agenda ---", "ހ---", "***A***").forEach { assertFalse(it, Paragraphs.isSeparator(it)) }
    }
}
