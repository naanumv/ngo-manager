package mv.mns.ngo

import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.ImportProblem
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.MemberImport
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.Table
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Importing members: every row is checked against the form before anything is saved. */
class ImportTest {

    private val atoll = FormField("atoll", "Atoll", FieldType.Choice, choices = listOf("Seenu", "Laamu"))
    private val island = FormField("island", "Island", FieldType.Choice, required = true, choices = listOf("Hithadhoo", "Gan"),
        choicesFrom = "atoll", choiceGroups = linkedMapOf("Seenu" to listOf("Hithadhoo"), "Laamu" to listOf("Gan", "Hithadhoo")))
    private val card = FormField("card", "ID card", FieldType.Text, unique = true)
    private val born = FormField("born", "Date of birth", FieldType.Date)
    private val volunteer = FormField("vol", "Volunteer", FieldType.YesNo)
    private val skills = FormField("skills", "Skills", FieldType.Text, showWhenField = "vol", showWhenValue = "yes")
    // Island comes before Atoll on purpose: the check must still read the atoll first.
    private val form = MemberForm(listOf(island, atoll, card, born, volunteer, skills))

    private fun check(text: String, existing: List<Person> = emptyList()) =
        MemberImport.check(form, Table.parse(text), existing, setOf("full name"), setOf("active member"))

    @Test
    fun spreadsheetTablesAreReadWithCommasTabsAndQuotes() {
        assertEquals(listOf(listOf("Full name", "Note"), listOf("Ali, Moosa", "said \"hi\"\nthen left")),
            Table.parse("﻿Full name,Note\r\n\"Ali, Moosa\",\"said \"\"hi\"\"\nthen left\"\r\n\r\n"))
        assertEquals(listOf(listOf("Full name", "Atoll"), listOf("Ali", "Seenu")), Table.parse("Full name\tAtoll\nAli\tSeenu"))
        assertEquals(listOf(listOf("a", "b")), Table.parse("a;b"))
        assertEquals("Full name,\"Island, home\"", Table.line(listOf("Full name", "Island, home")))
    }

    @Test
    fun goodRowsAreReady_withAnswersStoredAsTheFormStoresThem() {
        val result = check("full name,ATOLL,Island,ID card,Date of birth,Volunteer,Skills,Active member,Shoe size\n" +
            "Aminath Ali,seenu,hithadhoo, A123 ,20/10/1990,yes,Braille,no,42")
        assertEquals(emptyList<ImportProblem>(), result.problems)
        assertEquals(listOf("Shoe size"), result.unusedColumns)
        val row = result.ready.single()
        assertEquals("Aminath Ali", row.name)
        assertEquals(false, row.current)
        assertEquals(mapOf("atoll" to "Seenu", "island" to "Hithadhoo", "card" to "A123", "born" to "1990-10-20",
            "vol" to true, "skills" to "Braille"), row.answers)
    }

    @Test
    fun answersToQuestionsThatWouldNotBeAskedAreLeftOut() {
        val row = check("Full name,Atoll,Island,Volunteer,Skills\nAli,Laamu,Gan,no,Braille").ready.single()
        assertNull(row.answers["skills"])
    }

    @Test
    fun eachProblemIsGivenWithItsRow() {
        val result = check(
            "Full name,Atoll,Island,ID card,Date of birth\n" +
                "Ali,Seenu,Gan,A1,\n" +          // Gan is in Laamu, not Seenu
                ",Seenu,Hithadhoo,A2,\n" +       // no name
                "Hassan,Laamu,,A3,31/02/1990\n" + // island required; no 31 February
                "Moosa,Laamu,Gan,a 1,\n" +        // fine (the first A1 row was not ready)
                "Moosa Ibrahim,Laamu,Gan,A1,\n" + // same ID card as row 5
                "Aminath Ali,Laamu,Gan,,",        // already a member
            existing = listOf(Person("p", "aminath ali"))
        )
        assertEquals(listOf(5), result.ready.map { it.line })
        assertEquals(listOf(
            ImportProblem(2, R.string.import_problem_choice, listOf("Island", "Gan")),
            ImportProblem(3, R.string.import_problem_no_name),
            ImportProblem(4, R.string.import_problem_date, listOf("Date of birth", "31/02/1990")),
            ImportProblem(4, R.string.import_problem_required, listOf("Island")),
            ImportProblem(6, R.string.import_problem_unique, listOf("ID card", "5")),
            ImportProblem(7, R.string.import_problem_same_name, listOf("Aminath Ali"))
        ), result.problems)
        assertEquals(5, result.rowsWithProblems)
    }

    @Test
    fun aRepeatedNameInTheTableIsToldApartFromOneInTheRegister_andCanBeAllowed() {
        val table = "Full name,Atoll,Island\nAli,Seenu,Hithadhoo\nali,Seenu,Hithadhoo"
        assertEquals(listOf(ImportProblem(3, R.string.import_problem_same_name_in_file, listOf("ali", "2"))), check(table).problems)
        val sharedNames = form.copy(nameCheck = false)
        val result = MemberImport.check(sharedNames, Table.parse(table), listOf(Person("p", "Ali")), setOf("full name"), setOf("active member"))
        assertEquals(2, result.ready.size)
    }

    @Test
    fun aTableWithoutNamesIsRefusedAsAWhole() {
        assertTrue(check("Name of person,Atoll\nAli,Seenu").noNameColumn)
    }

    @Test
    fun datesAndCountriesAreUnderstoodInCommonForms() {
        assertEquals("2026-10-05", MemberImport.date("2026-10-5"))
        assertEquals("2026-10-05", MemberImport.date("5.10.2026"))
        assertNull(MemberImport.date("10/2026"))
        assertEquals("MV", MemberImport.countryCode("maldives"))
        assertEquals("MV", MemberImport.countryCode("mv"))
        assertNull(MemberImport.countryCode("Atlantis"))
    }
}
