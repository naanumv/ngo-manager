package mv.mns.ngo

import mv.mns.ngo.data.Note
import mv.mns.ngo.data.NoteInput
import mv.mns.ngo.data.NotesSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Notes as kept and read back, in their order, and the check before saving (owner, 2026-11-12). */
class NotesTest {
    @Test
    fun aNoteIsReadBackAsItWasWritten() {
        val n = Note("n", "Ideas", "Ask for a hall", "board", "a@b.mv", "Ali", "board", "m1", "3, 20 Nov 2026", "2026-11-12", "2026-11-13")
        assertEquals(n, NotesSource.read("n", "board", NotesSource.write(n)))
    }

    @Test
    fun theNewestFirst_byTheDayChangedOrWritten() {
        val old = Note("a", "Old", "", writtenOn = "2026-10-01")
        val changed = Note("b", "Changed", "", writtenOn = "2026-09-01", changedOn = "2026-11-01")
        val new = Note("c", "New", "", writtenOn = "2026-10-20")
        assertEquals(listOf("b", "c", "a"), listOf(old, changed, new).sortedWith(Note.ORDER).map { it.id })
    }

    @Test
    fun aNoteNeedsATitleOrSomeText() {
        assertEquals(R.string.note_error_empty, NoteInput.problem(" ", "\n"))
        assertNull(NoteInput.problem("", "Only text"))
        assertNull(NoteInput.problem("Only a title", ""))
    }
}
