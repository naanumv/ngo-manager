package mv.mns.ngo

import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivityColumns
import mv.mns.ngo.data.ActivityImport
import mv.mns.ngo.data.ActivitySettings
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.BudgetsImport
import mv.mns.ngo.data.ClassAttendanceImport
import mv.mns.ngo.data.ClassPerson
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FinanceImport
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.ImportSamples
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.MeetingsImport
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.MemberImport
import mv.mns.ngo.data.PostsImport
import mv.mns.ngo.ui.classes.RecitationImport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every import's sample file imports as it is (owner, 2026-12-27: a sample that fails would teach the wrong shape). */
class ImportSamplesTest {
    private val form = MemberForm(listOf(FormField("island", "Island", FieldType.Choice, choices = listOf("Hithadhoo", "Feydhoo")),
        FormField("since", "Member since", FieldType.Date), FormField("braille", "Reads Braille", FieldType.YesNo)))

    @Test
    fun theMembersSampleImportsBothPeopleWithTheirAnswers() {
        val columns = listOf("Full name") + form.inUse.map { it.label } + listOf("Current member", "Joined on", "Left on")
        val c = MemberImport.check(form, ImportSamples.members(columns, form, "Yes"), emptyList(), setOf("full name"), setOf("current member"))
        assertTrue(c.problems.toString(), c.problems.isEmpty())
        assertEquals(2, c.ready.size)
        assertEquals("Hithadhoo", c.ready.first().answers["island"])
    }

    @Test
    fun theActivitiesSampleImportsAsTheExportDoes() {
        val c = ActivityImport.ENGLISH_COLUMNS.map { setOf(it.lowercase()) }
        val columns = ActivityColumns(c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7], c[8], c[9],
            ActivityImport.ENGLISH_KINDS, ActivityImport.ENGLISH_INVOLVEMENT)
        val found = ActivityImport.check(ActivitySettings(form = form), ImportSamples.activities(form, listOf("Aisha Ali", "Ibrahim Hassan")),
            listOf(mv.mns.ngo.data.Person("p1", "Aisha Ali"), mv.mns.ngo.data.Person("p2", "Ibrahim Hassan")), columns)
        assertTrue(found.problems.toString(), found.problems.isEmpty())
        assertEquals(listOf("2025-03-08", "2025-04-15"), found.ready.map { it.activity.date })
        assertEquals(Activity.HELD, found.ready.first().activity.involvement)
        assertEquals(listOf("Aisha Ali", "Ibrahim Hassan"), found.ready.first().activity.members.map { it.name })
    }

    @Test
    fun theFinanceSampleImportsBothEntries() {
        val c = FinanceImport.check(ImportSamples.finance(), "main", Actor("u", "a@x.mv"), "Aminath",
            kindNames = mapOf("membership fees" to "@fees", "printing" to "@printing"))
        assertTrue(c.problems.toString(), c.problems.isEmpty())
        assertEquals(2, c.ready.size)
    }

    @Test
    fun theBudgetsSampleMakesOneBudgetWithItsTwoLines() {
        val c = BudgetsImport.check(ImportSamples.budgets(), emptyList(), mapOf("printing" to "@printing", "refreshments" to "@refreshments"))
        assertTrue(c.problems.toString(), c.problems.isEmpty())
        assertEquals(2, c.ready.single().lines.size)
    }

    @Test
    fun theMeetingsSampleFindsTheGroupsPeople() {
        val people = listOf("m:1" to "Hussain Shareef", "m:2" to "Ali Sameem")
        val c = MeetingsImport.check(ImportSamples.meetings(people.map { it.second }), people, emptyList(), "i1", "2026-12-27",
            Meeting.EVERYONE, newId = { "new" })
        assertTrue(c.problems.toString(), c.problems.isEmpty())
        val m = c.ready.single()
        assertEquals(listOf("m:1", "m:2"), m.meeting.present)
        assertTrue(m.notInGroup.isEmpty())
        assertEquals("2025-02-13", m.meeting.date)
    }

    @Test
    fun theClassSamplesReadWithTheClasssOwnNames() {
        val students = listOf(ClassPerson("m:1", "Aisha"), ClassPerson("n:i", "Ibrahim"))
        val sheet = ClassAttendanceImport.read(ImportSamples.attendance(students.map { it.name }))
        assertTrue(sheet.problems.toString(), sheet.problems.isEmpty())
        assertEquals(2, sheet.days.size)
        assertEquals(listOf("Aisha", "Ibrahim"), sheet.names)
        val (ranges, notFound) = RecitationImport.read(ImportSamples.memorised(students.map { it.name }), students)
        assertTrue(notFound.isEmpty())
        assertEquals(setOf("m:1", "n:i"), ranges.keys)
    }

    @Test
    fun thePostsSampleReadsItsPost() {
        val post = PostsImport.read(ImportSamples.posts()).single()
        assertEquals("Awareness walk", post.title)
        assertEquals("2025-03-01", post.date)
    }
}
