package mv.mns.ngo

import mv.mns.ngo.ui.notes.firstWords
import org.junit.Assert.assertEquals
import org.junit.Test

/** A note without a title is named by its first words, not by its whole first paragraph (owner, 2026-12-12). */
class NoteNameTest {
    @Test
    fun aShortFirstLineIsTheName() = assertEquals("Meeting with the council", firstWords("  Meeting with the council "))

    @Test
    fun aLongParagraphGivesItsFirstWholeWords() {
        val dhivehi = "މި ކުލާހުގެ މަސައްކަތް މި ފަހުގެ ދުވަސްތަކުގައި ކުރިއަށް ގޮސްފައިވާ ގޮތާއި، ދަރިވަރުންގެ ހާޒިރީ"
        val name = firstWords(dhivehi)
        assertEquals("މި ކުލާހުގެ މަސައްކަތް މި ފަހުގެ ދުވަސްތަކުގައި…", name)
        assertEquals("One two three…", firstWords("One two three four", most = 14))
        // No space within reach: cut at the most letters.
        assertEquals("abcde…", firstWords("abcdefghij", most = 5))
    }
}
