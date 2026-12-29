package mv.mns.ngo

import mv.mns.ngo.data.ClassAttendanceImport
import mv.mns.ngo.data.ClassPerson
import mv.mns.ngo.data.ClassSession
import mv.mns.ngo.data.TeacherAttendance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The teachers' attendance (owner, 2026-12-07): totals, and the class managers' Google Form brought in. */
class TeacherAttendanceTest {
    // As the owner's form keeps it: when it was sent (Excel's day count), the class day, the class, and one column per
    // teacher for each class (Google Forms numbers a name asked again: "Abdhuh rasheedh mohamed 2").
    private val head = listOf("Timestamp", "Email Address", "Column 2", "ހާޒިރީ މާކް ކުރާން ބޭނުންވާ ކުލާސް", "Abdhuh rasheedh mohamed",
        "Sibghathullah ahmed", "Abdhuh rasheedh mohamed 2", "Sibghathullah ahmed 2", "Ali amjadh", "Ali amjadh 2")
    private val table = listOf(head,
        listOf("46046.97", "a@x.mv", "2026-01-24", "Hifz class bech 1", "Haaziru", "Haaziru", "", "", "", ""),
        listOf("46048.89", "a@x.mv", "2026-01-26", "Hifz class bech 2", "", "", "Naadhey", "Haaziru", "", ""),
        // 18 April sent on 12 April (written wrong), then sent again on 18 April: the later is kept.
        listOf("46124.97", "a@x.mv", "2026-04-18", "Hifz class bech 1", "Haaziru", "Haaziru", "", "", "", ""),
        listOf("46130.90", "a@x.mv", "2026-04-18", "Hifz class bech 1", "Haaziru", "Salaam", "", "", "", ""),
        listOf("46047.70", "f@x.mv", "2026-01-25", "Arabi class bech 1", "", "", "", "", "Haaziru", ""))
    private val abdhuh = ClassPerson("t:a", "Abdhuh Rasheed Mohamed")
    private val sibghath = ClassPerson("t:s", "Sibghathullah Ahmed")

    @Test
    fun aFormIsReadWithItsDateClassAndTeachers() {
        val form = TeacherAttendance.form(table)!!
        assertEquals(2, form.dateCol)
        assertEquals(0, form.sentCol)
        assertEquals(3, form.classCol)
        // A column with nothing in it ("Ali amjadh 2" here) is left out.
        assertEquals(listOf("Abdhuh rasheedh mohamed", "Sibghathullah ahmed", "Abdhuh rasheedh mohamed", "Sibghathullah ahmed", "Ali amjadh"),
            form.teacherCols.map { it.second })
        assertEquals(listOf("Hifz class bech 1" to 3, "Hifz class bech 2" to 1, "Arabi class bech 1" to 1), form.labels)
        assertEquals("Hifz class bech 1", TeacherAttendance.likelyLabel(form, "Hifz class batch 1"))
        assertNull(TeacherAttendance.likelyLabel(form, "Quran recitation"))
    }

    @Test
    fun onlyTheChosenClassIsTakenAndAWrongDateIsSaid() {
        val form = TeacherAttendance.form(table)!!
        val one = TeacherAttendance.sheet(form, setOf("Hifz class bech 1"))
        assertEquals(listOf("2026-01-24", "2026-04-18"), one.days.map { it.date })
        assertEquals(listOf("Abdhuh rasheedh mohamed", "Sibghathullah ahmed"), one.names)
        // The later of the two 18 April rows.
        assertEquals("salaam", one.days.last().marks["sibghathullah ahmed"])
        assertEquals(listOf(4), one.problems.map { it.line })
        assertEquals(listOf("2026-04-18", "2026-04-12"), one.problems.single().args)
        // The other batch's columns ("... 2") are the same teachers.
        val two = TeacherAttendance.sheet(form, setOf("Hifz class bech 2"))
        assertEquals(mapOf("abdhuh rasheedh mohamed" to "naadhey", "sibghathullah ahmed" to "haaziru"), two.days.single().marks)
    }

    @Test
    fun aRegisterIsNotAForm() {
        assertNull(TeacherAttendance.form(listOf(listOf("Names of Teachers", "2026-01-24", "2026-01-27"), listOf("Ali amjadh", "Haaziru", "Salaam"))))
        val sheet = ClassAttendanceImport.read(listOf(listOf("Names of Teachers", "2026-01-24", "2026-01-27"), listOf("Ali amjadh", "Haaziru", "Salaam")))
        assertEquals(listOf("Ali amjadh"), sheet.names)
        assertEquals(2, sheet.days.size)
    }

    @Test
    fun daysKeptGetOnlyTheMissingMarksAndNewDaysHoldOnlyTheTeachers() {
        val sheet = TeacherAttendance.sheet(TeacherAttendance.form(table)!!, setOf("Hifz class bech 1"))
        val who = mapOf("abdhuh rasheedh mohamed" to abdhuh.key, "sibghathullah ahmed" to sibghath.key)
        val meaning = mapOf("haaziru" to ClassAttendanceImport.PRESENT, "salaam" to ClassAttendanceImport.EXCUSED)
        // The students' day of 24 January has Abdhuh marked absent already, Sibghathullah not marked.
        val kept = ClassSession("s1", "2026-01-24", present = setOf("m:1"), teachersAbsent = setOf(abdhuh.key))
        var n = 0
        val check = TeacherAttendance.build(sheet, listOf(abdhuh, sibghath), who, meaning, listOf(kept), change = false) { "new${n++}" }
        val fresh = check.fresh.single()
        assertEquals("2026-04-18", fresh.date)
        assertTrue(fresh.teachersOnly)
        assertEquals(setOf(abdhuh.key), fresh.teachersPresent)
        assertEquals(setOf(sibghath.key), fresh.teachersExcused)
        val updated = check.kept.single()
        assertEquals(setOf(sibghath.key), updated.teachersPresent)
        assertEquals(setOf(abdhuh.key), updated.teachersAbsent)
        assertEquals(setOf("m:1"), updated.present)
        assertEquals(listOf(ClassAttendanceImport.Difference("2026-01-24", abdhuh.key, ClassAttendanceImport.ABSENT, ClassAttendanceImport.PRESENT)),
            check.differences)
        // Changed only when chosen.
        val changed = TeacherAttendance.build(sheet, listOf(abdhuh, sibghath), who, meaning, listOf(kept), change = true) { "x" }
        assertEquals(setOf(abdhuh.key, sibghath.key), changed.kept.single().teachersPresent)
        assertTrue(changed.kept.single().teachersAbsent.isEmpty())
    }

    @Test
    fun aClassCombinedIntoAnotherTakesNoDaysAfterIt() {
        // Owner, 2026-12-22: the days after combining belong to the class it joined, as the students' import does.
        val sheet = TeacherAttendance.sheet(TeacherAttendance.form(table)!!, setOf("Hifz class bech 1"))
        val who = mapOf("abdhuh rasheedh mohamed" to abdhuh.key, "sibghathullah ahmed" to sibghath.key)
        val meaning = mapOf("haaziru" to ClassAttendanceImport.PRESENT, "salaam" to ClassAttendanceImport.EXCUSED)
        val check = TeacherAttendance.build(sheet, listOf(abdhuh, sibghath), who, meaning, emptyList(), change = false, lastDay = "2026-02-01") { "n" }
        assertEquals(listOf("2026-01-24"), (check.fresh + check.kept).map { it.date })
        assertEquals(1, check.afterEnd)
    }

    @Test
    fun totalsCountOnlyTheDaysMarkedEachDateOnce() {
        val days = listOf(
            ClassSession("a", "2026-01-24", teachersPresent = setOf("t:a"), teachersExcused = setOf("t:s")),
            ClassSession("b", "2026-01-27", teachersAbsent = setOf("t:a")),
            ClassSession("c", "2026-01-31", teachersPresent = setOf("t:a", "t:s")))
        val totals = TeacherAttendance.totals(listOf(abdhuh, sibghath, ClassPerson("t:x", "New teacher")), days)
        assertEquals(TeacherAttendance.Total("t:a", 2, 1, 0), totals[0])
        assertEquals(TeacherAttendance.Total("t:s", 1, 0, 1), totals[1])
        assertEquals(50.0, totals[1].percent!!, 0.001)
        assertNull(totals[2].percent)
        assertEquals(null, TeacherAttendance.markOf("t:s", days[1]))
    }

    @Test
    fun theTeachersMarksAreSignedOnlyWhenTheyChange() {
        val before = ClassSession("a", "2026-12-07", teachersPresent = setOf("t:a"), teachersMarkedBy = "old@x.mv", teachersMarkedAt = 1)
        // A teacher saving their students' marks: who marked the teachers stays.
        val students = TeacherAttendance.signed(before.copy(present = setOf("m:1")), before, "teacher@x.mv", 5)
        assertEquals("old@x.mv", students.teachersMarkedBy)
        assertEquals(1L, students.teachersMarkedAt)
        // The marks changed: signed by who changed them.
        val changed = TeacherAttendance.signed(TeacherAttendance.marked(before, "t:a", ClassAttendanceImport.ABSENT), before, "marker@x.mv", 9)
        assertEquals("marker@x.mv", changed.teachersMarkedBy)
        assertEquals(9L, changed.teachersMarkedAt)
        // A new day with no teachers marked is signed by nobody.
        assertEquals("", TeacherAttendance.signed(ClassSession("b", "2026-12-08"), null, "marker@x.mv", 9).teachersMarkedBy)
    }

    @Test
    fun aTeachersAcceptedRequestStartsTheirNewDayAsOnLeave() {
        // Owner, 2026-12-29: teachers ask to be excused as students do; those who look after the class answer.
        val asked = mv.mns.ngo.data.ExcuseRequest("e1", "2027-01-10", "Workshop", "t:a", "Abdhuh", "a@x.mv", teacher = true)
        val accepted = asked.copy(status = mv.mns.ngo.data.ExcuseRequest.ACCEPTED)
        val student = accepted.copy(id = "e2", key = "t:s", teacher = false)
        val day = TeacherAttendance.withExcused(ClassSession("d", "2027-01-10"), listOf(accepted, student, asked.copy(id = "e3", key = "t:b")))
        assertEquals(setOf("t:a"), day.teachersExcused)
        // Another day, or a teacher already marked, is left as it is.
        assertTrue(TeacherAttendance.withExcused(ClassSession("d", "2027-01-11"), listOf(accepted)).teachersExcused.isEmpty())
        assertEquals(setOf("t:a"), TeacherAttendance.withExcused(ClassSession("d", "2027-01-10", teachersPresent = setOf("t:a")), listOf(accepted)).teachersPresent)
        // Only those who look after the class answer a teacher's request; a student's, its teachers too.
        assertTrue(asked.answerable(manages = true) && !asked.answerable(manages = false))
        assertTrue(asked.copy(teacher = false).answerable(manages = false))
        // Kept when saved and read back.
        assertTrue(mv.mns.ngo.data.ClassesSource.readExcuse("e1", mv.mns.ngo.data.ClassesSource.writeExcuse(asked)).teacher)
    }
}
