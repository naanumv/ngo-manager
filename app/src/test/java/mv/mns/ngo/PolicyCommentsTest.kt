package mv.mns.ngo

import mv.mns.ngo.data.PoliciesSource
import mv.mns.ngo.data.Policy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A policy open for comments (owner, 2026-12-13): who is asked is kept with it, and saving its details keeps it. */
class PolicyCommentsTest {
    @Test
    fun whoIsAskedIsKeptWithThePolicy() {
        val p = Policy("p1", "Rules", commentsGroups = listOf("edu", "exec"))
        val back = PoliciesSource.read("p1", PoliciesSource.write(p))
        assertEquals(listOf("edu", "exec"), back.commentsGroups)
        assertFalse(back.commentsEveryone)
        assertTrue(back.openForComments)
    }

    @Test
    fun closedWhenNobodyIsAsked() {
        assertFalse(Policy("p1", "Rules").openForComments)
        assertTrue(Policy("p1", "Rules", commentsEveryone = true).openForComments)
    }
}
