package mv.mns.ngo

import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.SamePerson
import org.junit.Assert.assertEquals
import org.junit.Test

/** Finding a member being added among the people of other groups (owner, 2026-12-03). */
class SamePersonTest {
    private val idCard = FormField("idcard", "ID card number", FieldType.Text, unique = true)
    private val memberForm = MemberForm(listOf(idCard))
    // A group asks the same question under its own id, with the same words.
    private val peopleForm = MemberForm(listOf(FormField("p1", "ID card  number", FieldType.Text)))
    private fun record(id: String, name: String, answers: Map<String, Any> = emptyMap()) = SamePerson.Record(id, name, listOf("Volunteers"), answers)

    @Test
    fun sameAnswerIsAMatchWhateverTheName() {
        val found = SamePerson.matches("Aminath Ali", mapOf("idcard" to "A123456"), memberForm, peopleForm,
            listOf(record("v1", "Aminaa", mapOf("p1" to "a 123456"))))
        assertEquals(listOf("v1"), found.map { it.id })
        assertEquals("ID card number", found.single().question)
    }

    @Test
    fun differentAnswerIsAnotherPersonEvenWithTheSameName() {
        val found = SamePerson.matches("Aminath Ali", mapOf("idcard" to "A123456"), memberForm, peopleForm,
            listOf(record("v1", "Aminath Ali", mapOf("p1" to "A999999"))))
        assertEquals(emptyList<String>(), found.map { it.id })
    }

    @Test
    fun withoutTheAnswerNamesWrittenAlikeAreAMatch() {
        val found = SamePerson.matches("Aminath Ali", mapOf("idcard" to "A123456"), memberForm, peopleForm,
            listOf(record("v1", "Aminath  Ali"), record("v2", "Ali Aminath"), record("v3", "Mariyam Ali")))
        assertEquals(listOf("v1"), found.map { it.id })
        assertEquals(null, found.single().question)
    }

    @Test
    fun aGroupNotAskingTheQuestionIsMatchedByName() {
        val found = SamePerson.matches("Ahmed Rashid", mapOf("idcard" to "A1"), memberForm, MemberForm(emptyList()),
            listOf(record("g1", "Ahmed Rashid Nasheed"), record("g2", "Rashid Ahmed")))
        assertEquals(listOf("g1"), found.map { it.id })
    }

    @Test
    fun aMembersQuestionAlsoAskedOfAGroupIsTheSameQuestionThere() {
        // Owner, 2026-12-03: an ID card number asked of members (required) and of those paid (not required).
        val shared = idCard.copy(required = true, askedOf = listOf("payees"), requiredOf = emptyList())
        val form = mv.mns.ngo.data.PeopleAnswers.withShared(MemberForm(emptyList()), MemberForm(listOf(shared)))
        val there = form.field("idcard")!!
        assertEquals(listOf("payees"), there.askedOf)
        assertEquals(false, there.requiredIn(listOf("payees")))
        assertEquals(true, form.field("idcard")!!.copy(requiredOf = listOf("payees")).requiredIn(listOf("payees")))
        // Then the same answer in that group finds the member being added, by the question itself.
        val found = SamePerson.matches("Someone", mapOf("idcard" to "A1"), MemberForm(listOf(shared)), form,
            listOf(record("p1", "Other Name", mapOf("idcard" to "A1"))))
        assertEquals(listOf("p1"), found.map { it.id })
    }

    @Test
    fun aJoinedRecordIsNeverShownOnItsOwnAgain_evenWithSomethingOfItLeftInAGroup() {
        // Owner, 2026-12-03: pairs already answered came back.
        val m = mv.mns.ngo.data.Person("m1", "Ahmed Rashid")
        val payees = mv.mns.ngo.data.PeopleRole("payees", "Paid or paying")
        val guests = mv.mns.ngo.data.PeopleRole("guests", "Guests")
        val left = mapOf("payees" to listOf(mv.mns.ngo.data.RolePerson("p1", "Ahmed Rashid Nasheed")),
            "guests" to listOf(mv.mns.ngo.data.RolePerson("m1", "Ahmed Rashid", member = true), mv.mns.ngo.data.RolePerson("p1", "Ahmed Rashid N")))
        val all = mv.mns.ngo.data.Everyone.merge(listOf(m), left, listOf(payees, guests), joined = mapOf("p1" to "m1"))
        assertEquals(listOf("m1"), all.map { it.id })
        // In both groups, as the one kept: its own place in Guests first.
        assertEquals(listOf("payees", "guests"), all.single().roles.map { it.first.id }.sorted().reversed())
        assertEquals("m1", all.single().roles.first { it.first.id == "guests" }.second.id)
        assertEquals(listOf("m1", "p1"), all.single().ids)
    }
}
