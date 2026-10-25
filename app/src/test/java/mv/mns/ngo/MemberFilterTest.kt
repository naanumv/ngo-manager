package mv.mns.ngo

import mv.mns.ngo.data.Condition
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.ExportTable
import mv.mns.ngo.data.ExportChoice
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberFilter
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Filtering members by any of the organisation's questions, and what an export holds. */
class MemberFilterTest {
    private val island = FormField("island", "Island", FieldType.Choice, inList = true, choices = listOf("Hithadhoo", "Maradhoo"))
    private val born = FormField("born", "Date of birth", FieldType.Date)
    private val volunteer = FormField("vol", "Volunteer", FieldType.YesNo)
    private val address = FormField("address", "Address", FieldType.Text)
    private val form = MemberForm(listOf(island, born, volunteer, address))
    private val today = "2026-10-25"
    private val aminath = Person("p1", "Aminath Ali")
    private val former = Person("p2", "Ibrahim", current = false)
    private val answers = mapOf("island" to "Hithadhoo", "born" to "2008-10-26", "vol" to true, "address" to "Ivory, Hithadhoo")

    @Test
    fun whoAndEachKindOfConditionMatch() {
        assertTrue(MemberFilter().matches(form, aminath, answers, today))
        assertFalse(MemberFilter().matches(form, former, answers, today))
        assertTrue(MemberFilter(MemberFilter.EVERYONE).matches(form, former, answers, today))
        fun with(c: Condition) = MemberFilter(conditions = listOf(c)).matches(form, aminath, answers, today)
        assertTrue(with(Condition("island", values = listOf("Maradhoo", "Hithadhoo"))))
        assertFalse(with(Condition("island", values = listOf("Maradhoo"))))
        assertTrue(with(Condition("vol", values = listOf("yes"))))
        assertTrue(with(Condition("address", text = "ivory")))
        // Born 26 October 2008: still 17 on 25 October 2026.
        assertEquals(17, Conditions.ageOn("2008-10-26", today))
        assertFalse(with(Condition("born", from = "18", to = "35", age = true)))
        assertTrue(with(Condition("born", to = "17", age = true)))
        assertTrue(with(Condition("born", from = "2008-01-01", to = "2008-12-31")))
        assertTrue(MemberFilter(conditions = listOf(Condition("born", to = "17", age = true))).needsDetails(form))
        // Whether there is an answer at all, whatever the kind of question.
        assertTrue(with(Condition("address", presence = Condition.FILLED)))
        assertFalse(with(Condition("address", presence = Condition.EMPTY)))
        assertTrue(MemberFilter(conditions = listOf(Condition("address", presence = Condition.EMPTY))).matches(form, aminath, emptyMap(), today))
    }

    @Test
    fun anExportHasTheChosenColumnsInOrder_andCopiesAsPlainLines() {
        val rows = ExportTable.rows(form.inUse, listOf(ExportChoice.NAME, "island"), listOf(aminath to answers), "Full name", "Active member")
        assertEquals(listOf(listOf("Full name", "Island"), listOf("Aminath Ali", "Hithadhoo")), rows)
        assertEquals("Aminath Ali – Hithadhoo", ExportTable.text(rows))
    }
}
