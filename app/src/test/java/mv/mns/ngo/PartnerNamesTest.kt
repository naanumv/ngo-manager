package mv.mns.ngo

import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.PartnerNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Partner names written differently (owner, 2026-11-16): shown together, never merged by themselves. */
class PartnerNamesTest {
    private fun a(id: String, vararg partners: String) = Activity(id, "2026-01-0$id", "@meeting", Activity.ATTENDED, partners = partners.toList())

    @Test
    fun capitalsSpacesPunctuationAndTheAreLeftOut_lettersAreNot() {
        assertEquals(PartnerNames.key("Ministry of Health, Family and Welfare."), PartnerNames.key("ministry of health  family & welfare"))
        assertEquals(PartnerNames.key("The UNDP"), PartnerNames.key("UNDP"))
        assertNotEquals(PartnerNames.key("UNDP"), PartnerNames.key("UNFPA"))
        // Thaana's vowel marks are part of the word: two different words never become one.
        assertNotEquals(PartnerNames.key("ކައުންސިލް"), PartnerNames.key("ކައުންސލް"))
    }

    @Test
    fun groupsMostUsedFirst_andThoseKeptApartAreNotOffered() {
        val all = listOf(a("1", "Ministry of Health, Family and Welfare"), a("2", "Ministry of Health, Family and Welfare", "UNDP"),
            a("3", "Ministry of health family & welfare."), a("4", "UNDP"))
        val groups = PartnerNames.alike(all, emptyList())
        assertEquals(listOf(listOf("Ministry of Health, Family and Welfare" to 2, "Ministry of health family & welfare." to 1)), groups)
        assertEquals(emptyList<Any>(), PartnerNames.alike(all, listOf(PartnerNames.key("Ministry of health family & welfare."))))
    }

    @Test
    fun renamingKeepsEachPartnerOnce() {
        assertEquals(listOf("Ministry of Health, Family and Welfare", "UNDP"),
            PartnerNames.renamed(listOf("Ministry of health family & welfare.", "UNDP", "Ministry of Health, Family and Welfare"),
                listOf("Ministry of health family & welfare."), "Ministry of Health, Family and Welfare"))
    }
}
