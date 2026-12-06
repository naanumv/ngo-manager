package mv.mns.ngo

import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FixedCondition
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import org.junit.Assert.assertEquals
import org.junit.Test

class PayeeQuestionsTest {
    @Test
    fun paidOrPayingQuestions_forAPersonOrForAShopOrCompany() {
        // Owner, 2026-12-06: "a person: ID card; a company: registration number".
        val card = FormField("card", "ID card", FieldType.Text, askedOf = listOf("payees"), showWhenField = FixedCondition.PAYEE_KIND, showWhenValue = FixedCondition.PERSON)
        val reg = FormField("reg", "Registration number", FieldType.Text, askedOf = listOf("payees"), showWhenField = FixedCondition.PAYEE_KIND, showWhenValue = FixedCondition.COMPANY)
        val phone = FormField("phone", "Phone", FieldType.Text, askedOf = listOf("payees"))
        val form = MemberForm(listOf(card, reg, phone))
        fun asked(kind: String?) = form.inUse.filter { form.shows(it, kind?.let { mapOf(FixedCondition.PAYEE_KIND to it) } ?: emptyMap()) }.map { it.id }
        assertEquals(listOf("card", "phone"), asked(FixedCondition.PERSON))
        assertEquals(listOf("reg", "phone"), asked(FixedCondition.COMPANY))
        // In People everyone is a person, so the person's questions show there.
        assertEquals(listOf("card", "phone"), asked(null))
    }
}
