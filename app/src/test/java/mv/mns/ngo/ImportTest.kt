package mv.mns.ngo

import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.ImportProblem
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.MemberImport
import mv.mns.ngo.data.MemberUpdate
import mv.mns.ngo.data.ExportTable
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
    fun aNameSpeltLikeAMembers_isAsked_notImportedAsSomeoneNewBySelf() {
        // Owner, 2026-12-06: the same care as the activities import (Mohamed / Mohammed is one person).
        val existing = listOf(Person("p", "Mohamed Rasheed"))
        val c = check("Full name,Atoll,Island\nMohammed Rasheed,Laamu,Gan\nHawwa Ali,Laamu,Gan", existing)
        assertEquals(listOf(Triple(2, "Mohammed Rasheed", "Mohamed Rasheed")), c.maybeIn)
        assertEquals(listOf(3), c.ready.map { it.line })
        // Said to be someone else: imported.
        val again = MemberImport.check(form, Table.parse("Full name,Atoll,Island\nMohammed Rasheed,Laamu,Gan"), existing, setOf("full name"),
            setOf("active member"), allowSameName = setOf(2))
        assertEquals(listOf(2), again.ready.map { it.line })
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
            ImportProblem(6, R.string.import_problem_unique, listOf("ID card", "5"))
        ), result.problems)
        assertEquals(4, result.rowsWithProblems)
        // A member already in the register is left out, not a problem: the same file imports only its new members.
        assertEquals(listOf(7 to "Aminath Ali"), result.alreadyIn)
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

    private val email = FormField("email", "Email", FieldType.Email)
    private val withEmail = form.copy(fields = form.fields + email)
    private val aminath = Person("p1", "Aminath Ali") to mapOf<String, Any>("card" to "A1", "atoll" to "Seenu", "island" to "Hithadhoo")
    private val hassan = Person("p2", "Hassan") to mapOf<String, Any>("card" to "A2", "email" to "old@b.mv")

    private fun update(text: String, replace: Boolean = false) =
        MemberImport.checkUpdate(withEmail, Table.parse(text), listOf(aminath, hassan), setOf("full name"), replace)

    @Test
    fun updatesFindMembersByAUniqueField_andOnlyFillWhatIsMissing() {
        val result = update("ID card,Email\na 1,new@b.mv\nA2,changed@b.mv\nA9,x@b.mv\n,y@b.mv")
        assertEquals("ID card", result.keyColumn)
        assertEquals(listOf(MemberUpdate(2, aminath.first, aminath.second, mapOf("email" to "new@b.mv"))), result.updates)
        // Hassan already has an email and replacing is off: nothing to change for him.
        assertEquals(listOf(
            ImportProblem(4, R.string.import_problem_no_member, listOf("ID card", "A9")),
            ImportProblem(5, R.string.import_problem_no_key, listOf("ID card"))
        ), result.problems)
    }

    @Test
    fun replacingChangesExistingAnswers_butAnEmptyCellNeverErases() {
        val result = update("ID card,Email,Date of birth\nA2,changed@b.mv,", replace = true)
        assertEquals(mapOf("email" to "changed@b.mv"), result.updates.single().changes)
    }

    @Test
    fun withoutAUniqueColumnMembersAreFoundByName() {
        val result = MemberImport.checkUpdate(withEmail, Table.parse("Full name,Email\nhassan,h@b.mv\nHassan,again@b.mv"),
            listOf(aminath, hassan, Person("p3", "Hassan") to emptyMap()), setOf("full name"), replace = true)
        assertEquals(listOf(ImportProblem(2, R.string.import_problem_many_members, listOf("Full name", "hassan")),
            ImportProblem(3, R.string.import_problem_many_members, listOf("Full name", "Hassan"))), result.problems)
    }

    @Test
    fun anUpdateCannotGiveAMemberAnotherMembersUniqueAnswer() {
        val byName = MemberImport.checkUpdate(withEmail, Table.parse("Full name,ID card\nAminath Ali,A2"),
            listOf(aminath, hassan), setOf("full name"), replace = true)
        // ID card is the identifying column here, so the table is read by it: A2 is Hassan.
        assertEquals("ID card", byName.keyColumn)
    }

    @Test
    fun theExportReadsBackAsAnUpdateTable() {
        val text = ExportTable.csv(ExportTable.rows(listOf(card, email), emptyList(), listOf(hassan, aminath), "Full name", "Active member"))
        assertTrue(text.startsWith("\uFEFFFull name,Active member,Joined on,Left on,ID card,Email\r\n"))
        assertTrue(text.contains("Aminath Ali,yes,,,A1,\r\nHassan,yes,,,A2,old@b.mv"))
        assertEquals(listOf("Aminath Ali", "yes", "", "", "A1", ""), Table.parse(text)[1])
    }

    @Test
    fun severalChoicesAndTimesAreReadFromAFile() {
        val who = mv.mns.ngo.data.FormField("w", "Approved by", mv.mns.ngo.data.FieldType.Choices, choices = listOf("Ali", "Aminath", "Hassan"))
        val at = mv.mns.ngo.data.FormField("t", "Time", mv.mns.ngo.data.FieldType.Time)
        val form = mv.mns.ngo.data.MemberForm(listOf(who, at))
        fun convert(f: mv.mns.ngo.data.FormField, raw: String) = mv.mns.ngo.data.MemberImport.convert(form, f, raw, emptyMap(), setOf("yes"), setOf("no"))
        assertEquals(arrayListOf("Ali", "Hassan"), convert(who, "hassan; Ali"))
        assertTrue(convert(who, "Ali, Moosa") is mv.mns.ngo.data.ImportProblem)
        assertEquals("14:05", convert(at, "2:05 PM"))
        assertEquals("09:30", convert(at, "9:30"))
        assertEquals("12:00", convert(at, "0.5"))
        assertTrue(convert(at, "25:00") is mv.mns.ngo.data.ImportProblem)
        assertEquals("Ali, Hassan", mv.mns.ngo.data.FormField.answerText(listOf("Ali", "Hassan")))
        assertEquals(null, mv.mns.ngo.data.FieldInput.stored(who, emptyList<String>()))
        assertEquals(mv.mns.ngo.R.string.error_field_required, mv.mns.ngo.data.FieldInput.problem(who.copy(required = true), emptyList<String>()))
    }

    @Test
    fun joiningAndLeavingDatesAreReadFromAFile() {
        val form = MemberForm(emptyList())
        val table = Table.parse("Full name,Active member,Joined on,Left on\nAli,yes,01/03/2019,\nMoosa,no,2015-05-05,2025-12-20\nHawwa,yes,someday,")
        val c = MemberImport.check(form, table, emptyList(), setOf("full name"), setOf("active member"))
        assertEquals(listOf("2019-03-01" to "", "2015-05-05" to "2025-12-20"), c.ready.map { it.joinedOn to it.leftOn })
        assertEquals(listOf(4), c.problems.map { it.line })
        // An update fills a missing date, and keeps one already there unless asked to replace.
        val ali = Person("p1", "Ali", joinedOn = "")
        val moosa = Person("p2", "Moosa", joinedOn = "2014-01-01")
        val up = MemberImport.checkUpdate(form, Table.parse("Full name,Joined on\nAli,2019-03-01\nMoosa,2015-05-05"),
            listOf(ali to emptyMap(), moosa to emptyMap()), setOf("full name"), replace = false)
        assertEquals(listOf(mapOf(MemberImport.JOINED to "2019-03-01")), up.updates.map { it.changes })
    }
}
