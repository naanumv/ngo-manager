package mv.mns.ngo

import mv.mns.ngo.ui.SlashMenu
import org.junit.Assert.assertEquals
import org.junit.Test

class SlashMenuTest {
    @Test
    fun onlyASlashTypedOnItsOwnOpensTheList() {
        // Owner, 2026-12-06: "/" while writing offers Insert, links, phones and emails, as Telegram's commands do.
        assertEquals(0, SlashMenu.typedAt("", "/"))
        assertEquals(6, SlashMenu.typedAt("Hello ", "Hello /"))
        assertEquals(7, SlashMenu.typedAt("Line 1\n", "Line 1\n/"))
        assertEquals(7, SlashMenu.typedAt("Line 1\n\nLine 2", "Line 1\n/\nLine 2"))
        // Inside words and links it is written as typed.
        assertEquals(null, SlashMenu.typedAt("https:/", "https://"))
        assertEquals(null, SlashMenu.typedAt("1", "1/"))
        assertEquals(null, SlashMenu.typedAt("Hello 2", "Hello /2"))
        // Pasting or more than one letter: never.
        assertEquals(null, SlashMenu.typedAt("Hello", "Hello / there"))
    }
}
