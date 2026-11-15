package mv.mns.ngo

import mv.mns.ngo.data.Contact
import mv.mns.ngo.data.ContactMembers
import mv.mns.ngo.data.ContactMembers.Standing
import mv.mns.ngo.data.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** One person, one contact, whether they join later or leave (owner, 2026-11-15). */
class ContactMembersTest {
    private val sibqa = Person("m1", "Sibqathulla Ahmed", joinedOn = "2025-06-01")
    private val aminath1 = Person("m2", "Aminath Ali")
    private val aminath2 = Person("m3", "Aminath Ali")

    @Test
    fun aContactWithAMembersName_isAskedAbout_caseAndSpacesAside() {
        val contacts = listOf(Contact("k1", " sibqathulla  AHMED"), Contact("k2", "Buruzu catering"))
        assertEquals(mapOf("k1" to listOf(sibqa)), ContactMembers.sameNamed(contacts, listOf(sibqa)))
    }

    @Test
    fun namesakes_areAllOffered_andThoseSaidToBeSomeoneElseAreNot() {
        val contact = Contact("k1", "Aminath Ali", notMembers = listOf("m2"))
        assertEquals(listOf(aminath2), ContactMembers.sameNamed(listOf(contact), listOf(aminath1, aminath2))["k1"])
    }

    @Test
    fun alreadyLinked_isNotAskedAgain_norAMemberLinkedToAnotherContact() {
        val contacts = listOf(Contact("k1", "Aminath Ali", member = "m2"), Contact("k2", "Aminath Ali"))
        assertEquals(mapOf("k2" to listOf(aminath2)), ContactMembers.sameNamed(contacts, listOf(aminath1, aminath2)))
    }

    @Test
    fun aPaymentsDate_saysBeforeJoiningOrAfterLeaving() {
        assertEquals(Standing.BEFORE_JOINING, ContactMembers.standing(sibqa, "2025-02-18"))
        assertNull(ContactMembers.standing(sibqa, "2025-06-01"))
        val left = sibqa.copy(current = false, leftOn = "2026-03-01")
        assertNull(ContactMembers.standing(left, "2026-03-01"))
        assertEquals(Standing.AFTER_LEAVING, ContactMembers.standing(left, "2026-04-10"))
        // Dates not known: nothing is said.
        assertNull(ContactMembers.standing(Person("m4", "X", current = false), "2020-01-01"))
    }
}
