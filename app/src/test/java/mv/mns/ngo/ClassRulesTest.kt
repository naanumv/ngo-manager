package mv.mns.ngo

import mv.mns.ngo.data.PoliciesSource
import mv.mns.ngo.data.Policy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rules for classes (owner, 2026-12-13): published for some classes or every class, read inside each. */
class ClassRulesTest {
    @Test
    fun aRuleIsForTheClassesChosen_onceItIsPublished() {
        val hifz = Policy("p1", "How memorising is marked", version = 1, classes = listOf("hifz1"))
        assertTrue(hifz.forClass("hifz1"))
        assertFalse(hifz.forClass("arabic1"))
        assertTrue(Policy("p2", "Conduct", version = 1, classes = listOf(Policy.ALL_CLASSES)).forClass("arabic1"))
        // A draft never reached a class.
        assertFalse(hifz.copy(version = 0).forClass("hifz1"))
        assertFalse(Policy("p3", "Finance", version = 1).forClass("hifz1"))
        assertEquals(listOf("hifz1"), PoliciesSource.read("p1", PoliciesSource.write(hifz)).classes)
    }
}
