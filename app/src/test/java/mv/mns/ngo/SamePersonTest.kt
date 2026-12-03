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
}
