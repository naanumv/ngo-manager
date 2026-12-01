package mv.mns.ngo

import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.ChoiceWords
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FinanceImport
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.FinanceSource
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.FormFields
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.MemberImport
import mv.mns.ngo.data.Table
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * An organisation's own questions in each of the app's languages (members, activities, money
 * entries): read in the person's language, answers stored once, imports read in any language.
 */
class QuestionWordsTest {

    private val gender = FormField(
        "g", "Gender", FieldType.Choice, choices = listOf("Male", "Female"),
        words = mapOf("dv" to "ޖިންސު"),
        choiceWords = mapOf("Male" to mapOf("dv" to "ފިރިހެން"), "Female" to mapOf("dv" to "އަންހެން"))
    )
    private val skills = FormField(
        "s", "Skills", FieldType.Choices, choices = listOf("Braille", "Computer"),
        choiceWords = mapOf("Braille" to mapOf("dv" to "ބްރެއިލް"))
    )

    @Test
    fun eachLanguageSeesItsOwnWords_otherwiseTheOrganisationsOwn() {
        assertEquals("ޖިންސު", gender.labelIn("dv"))
        assertEquals("Gender", gender.labelIn("en"))
        // A language added later, with no words yet, shows the organisation's own words.
        assertEquals("Gender", gender.labelIn("ar"))
        assertEquals("އަންހެން", gender.choiceIn("Female", "dv"))
        assertEquals("Female", gender.choiceIn("Female", "en"))
        assertEquals("Computer", skills.choiceIn("Computer", "dv"))
    }

    @Test
    fun wordsAreKeptWhenSavedAndRead_andOldFormsStillRead() {
        val read = FormFields.fromStored(FormFields.toStored(listOf(gender, skills)))
        assertEquals(listOf(gender, skills), read)
        // A form saved before this had no words at all: it reads as before.
        val old = FormFields.fromStored(listOf(mapOf("id" to "g", "label" to "Gender", "type" to "choice", "choices" to listOf("Male", "Female"))))
        assertTrue(old.single().words.isEmpty() && old.single().choiceWords.isEmpty())
        // A choice with a dot in it is safe: choices are stored in a list, not as map keys.
        val dotted = gender.copy(choices = listOf("G.Dh. Thinadhoo"), choiceWords = mapOf("G.Dh. Thinadhoo" to mapOf("dv" to "ގދ. ތިނަދޫ")))
        assertEquals(dotted, FormFields.fromStored(FormFields.toStored(listOf(dotted))).single())
    }

    @Test
    fun moneyQuestionsKeepTheirWordsToo() {
        val s = FinanceSettings(questions = MemberForm(listOf(gender)))
        assertEquals(gender, FinanceSource.readSettings(FinanceSource.writeSettings(s)).questions.fields.single())
    }

    @Test
    fun choicesInAnotherLanguage_oneLinePerChoice() {
        val choices = listOf("Male", "Female", "Other")
        assertEquals(ChoiceWords.Read.Words(mapOf("Male" to "ފިރިހެން", "Female" to "އަންހެން")),
            ChoiceWords.read("ފިރިހެން\nއަންހެން\n", choices))
        // A blank line in the middle keeps that choice in its own words.
        assertEquals(ChoiceWords.Read.Words(mapOf("Male" to "ފިރިހެން", "Other" to "އެހެން")), ChoiceWords.read("ފިރިހެން\n\nއެހެން", choices))
        // Enter pressed after the last line is not an extra line.
        assertEquals(ChoiceWords.Read.Words(mapOf("Male" to "a", "Female" to "b", "Other" to "c")), ChoiceWords.read("a\nb\nc\n\n", choices))
        assertEquals(ChoiceWords.Read.Words(emptyMap()), ChoiceWords.read("  \n", choices))
        // A missed or extra line would shift every choice after it, so nothing is taken.
        assertEquals(ChoiceWords.Read.WrongCount(2, 3), ChoiceWords.read("a\nb", choices))
        assertEquals(ChoiceWords.Read.WrongCount(4, 3), ChoiceWords.read("a\nb\nc\nd", choices))
    }

    @Test
    fun whatIsAlreadyTranslatedComesBackReadyToChange() {
        assertEquals("ފިރިހެން\nއަންހެން", ChoiceWords.text(gender, "dv"))
        assertEquals("ބްރެއިލް\n", ChoiceWords.text(skills, "dv"))
        assertEquals("", ChoiceWords.text(gender, "en"))
        // Read back, it gives the same words.
        assertEquals(ChoiceWords.Read.Words(mapOf("Braille" to "ބްރެއިލް")), ChoiceWords.read(ChoiceWords.text(skills, "dv"), skills.choices))
        assertEquals(mapOf("Male" to mapOf("dv" to "ފ", "en" to "M")),
            ChoiceWords.byChoice(mapOf("dv" to mapOf("Male" to "ފ"), "en" to mapOf("Male" to "M"))))
    }

    @Test
    fun aMemberImportReadsColumnsAndChoicesInAnyLanguage_andStoresTheChoiceOnce() {
        val form = MemberForm(listOf(gender, skills))
        val check = MemberImport.check(form, Table.parse("Full name,ޖިންސު,Skills\nAli,އަންހެން,ބްރެއިލް; Computer\nAisha,Female,"),
            emptyList(), setOf("full name"), setOf("active member"))
        assertTrue(check.problems.toString(), check.problems.isEmpty())
        assertEquals(listOf("Female", "Female"), check.ready.map { it.answers["g"] })
        assertEquals(listOf("Braille", "Computer"), check.ready[0].answers["s"])
        assertFalse(check.unusedColumns.contains("ޖިންސު"))
    }

    @Test
    fun aMoneyImportReadsAQuestionNamedInAnyLanguage() {
        val table = listOf(listOf("Date", "Category", "Cash out", "ޖިންސު", "Contact"), listOf("07/01/2025", "Taxi", "50", "ފިރިހެން", "Taxi"))
        val c = FinanceImport.check(table, "main", Actor("u", "naanu@x.mv"), "Naanu", questions = MemberForm(listOf(gender)),
            kindNames = mapOf("taxi" to "Taxi"))
        assertTrue(c.problems.toString(), c.problems.isEmpty())
        assertEquals("Male", c.ready.single().entry.values["g"])
        assertTrue(c.unknownColumns.isEmpty())
    }

    @Test
    fun aPersonColumnMarksWhichNewContactsArePeople() {
        val table = listOf(listOf("Date", "Category", "Cash out", "Contact", "Person"),
            listOf("07/01/2025", "Taxi", "50", "Ali Ahmed", "Yes"),
            listOf("08/01/2025", "Taxi", "60", "City Taxi Pvt Ltd", ""),
            listOf("09/01/2025", "Taxi", "70", "Seagull Cafe", "No"),
            listOf("10/01/2025", "Taxi", "80", "Hawwa Leeshaa", ""),
            listOf("11/01/2025", "Taxi", "90", "ali ahmed", ""),
            listOf("12/01/2025", "Taxi", "20", "Old Shop", ""))
        val c = FinanceImport.check(table, "main", Actor("u", "naanu@x.mv"), "Naanu", kindNames = mapOf("taxi" to "Taxi"))
        assertTrue(c.problems.toString(), c.problems.isEmpty())
        // Yes, not said, No: as the file says, nothing guessed yet.
        assertEquals(listOf(true, null, false, null, null, null), c.ready.map { it.person })
        assertTrue(c.unknownColumns.isEmpty())
        // The new contacts, each once (not one already in Contacts), ticked as the file says or else by the name.
        val known = listOf(mv.mns.ngo.data.Contact("k1", "Old Shop"))
        val new = FinanceImport.newContacts(c.ready, known)
        assertEquals(listOf("Ali Ahmed", "City Taxi Pvt Ltd", "Seagull Cafe", "Hawwa Leeshaa"), new.map { it.name })
        assertEquals(listOf(true, false, false, true), new.map { it.startsAsPerson })
        // Decided on the page: only the names ticked are people, on every row that names them.
        val decided = FinanceImport.decided(c.ready, setOf("ali ahmed", "seagull cafe"))
        assertEquals(listOf(true, false, true, false, true, false), decided.map { it.person })
    }

    @Test
    fun namesOfShopsAndCompaniesAreToldApartFromPeople() {
        assertTrue(mv.mns.ngo.data.ContactKinds.looksLikeBody("City Taxi Pvt Ltd"))
        assertTrue(mv.mns.ngo.data.ContactKinds.looksLikeBody("Seagull Cafe"))
        assertFalse(mv.mns.ngo.data.ContactKinds.looksLikeBody("Ali Ahmed"))
        assertTrue(mv.mns.ngo.data.ContactKinds.looksLikeBody("MTCC"))
        assertTrue(mv.mns.ngo.data.ContactKinds.looksLikeBody("LEMONGRASS P.L."))
        assertTrue(mv.mns.ngo.data.ContactKinds.looksLikeBody("Khidhumaiy Jamiyyaa"))
        assertTrue(mv.mns.ngo.data.ContactKinds.looksLikeBody("ތިނަދޫ ކައުންސިލް"))
        assertFalse(mv.mns.ngo.data.ContactKinds.looksLikeBody("DAVID IAN JESSUP"))
        assertFalse(mv.mns.ngo.data.ContactKinds.looksLikeBody("Mohamed"))
        assertFalse(mv.mns.ngo.data.ContactKinds.looksLikeBody("ALI"))
        assertFalse(mv.mns.ngo.data.ContactKinds.looksLikeBody("އަޙްމަދު ޢަލީ"))
    }
}
