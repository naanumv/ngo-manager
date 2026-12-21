package mv.mns.ngo

import mv.mns.ngo.data.Conflicts
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Position
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Another administrator changes the same thing after the page showed its preview and before saving (reviewer,
 * 2026-12-21): the save stops instead of replacing their change. These are the checks the save makes inside its
 * transaction, from what is stored at that moment.
 */
class SaveConflictTest {
    @Test
    fun aPersonChangedMeanwhile_isAConflict() {
        assertFalse(Conflicts.person(isNew = false, exists = true, storedVersion = "h1", expected = "h1"))
        assertTrue(Conflicts.person(isNew = false, exists = true, storedVersion = "h2", expected = "h1"))
        // Saved before versions were kept: none on either side, no conflict.
        assertFalse(Conflicts.person(isNew = false, exists = true, storedVersion = null, expected = null))
        // Removed meanwhile.
        assertTrue(Conflicts.person(isNew = false, exists = false, storedVersion = null, expected = "h1"))
        // Added by someone else while this person was being added.
        assertTrue(Conflicts.person(isNew = true, exists = true, storedVersion = "h9", expected = null))
        assertFalse(Conflicts.person(isNew = true, exists = false, storedVersion = null, expected = null))
    }

    private val treasurer = Position("p1", "Treasurer", listOf(Permission.ViewFinance.id))
    private val secretary = Position("p2", "Secretary", listOf(Permission.ViewHistory.id))

    @Test
    fun positionsChangedMeanwhile_areAConflict() {
        val before = listOf(treasurer, secretary)
        assertFalse(Conflicts.positions(before, before, treasurer, listOf("h1" to "h1")))
        // The position being edited was changed by someone else after its page opened.
        val theirs = treasurer.copy(permissions = listOf(Permission.ViewFinance.id, Permission.RecordFinance.id))
        assertTrue(Conflicts.positions(listOf(theirs, secretary), listOf(theirs, secretary), treasurer, emptyList()))
        // Another position changed in the moment between working the change out and saving it.
        assertTrue(Conflicts.positions(listOf(treasurer, secretary.copy(name = "Secretary general")), before, treasurer, emptyList()))
        // Someone the change reaches had their access changed meanwhile.
        assertTrue(Conflicts.positions(before, before, treasurer, listOf("h2" to "h1")))
        // A new position: only the list and the people are checked.
        assertFalse(Conflicts.positions(before, before, null, emptyList()))
    }

    /** A committee or team changed meanwhile by someone else (reviewer, 2026-12-21): nothing is saved. */
    @Test
    fun aGroupChangedMeanwhile_isAConflict() {
        val opened = mv.mns.ngo.data.Group("g1", "Education committee")
        assertFalse(Conflicts.group(opened, opened, listOf("h1" to "h1")))
        assertTrue(Conflicts.group(opened.copy(name = "Education and training committee"), opened, emptyList()))
        // Someone it reaches was changed meanwhile.
        assertTrue(Conflicts.group(opened, opened, listOf("h2" to "h1")))
        // A new one: none stored yet; one with its id already saved by someone else.
        assertFalse(Conflicts.group(null, null, emptyList()))
        assertTrue(Conflicts.group(opened, null, emptyList()))
        // Taken away meanwhile.
        assertTrue(Conflicts.group(null, opened, emptyList()))
    }
}
