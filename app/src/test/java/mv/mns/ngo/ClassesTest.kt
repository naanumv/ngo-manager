package mv.mns.ngo

import mv.mns.ngo.data.AssessmentPart
import mv.mns.ngo.data.AssessmentPlan
import mv.mns.ngo.data.ClassPerson
import mv.mns.ngo.data.ClassResults
import mv.mns.ngo.data.ClassSession
import mv.mns.ngo.data.ClassTest
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.GradeBand
import mv.mns.ngo.data.PlanInput
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.data.SitRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Classes (owner, 2026-11-17): results worked out from the class's own plan, as a school's gradebook does. */
class ClassesTest {
    private val attendance = AssessmentPart("att", "Attendance", AssessmentPart.ATTENDANCE, 20)
    private val tests = AssessmentPart("tests", "Class tests", AssessmentPart.MARKS, 30)
    private val participation = AssessmentPart("part", "Participation", AssessmentPart.PARTICIPATION, 10)
    private val final = AssessmentPart("final", "Final exam", AssessmentPart.MARKS, 40)
    private val plan = AssessmentPlan(listOf(attendance, tests, participation, final), participationOutOf = 10,
        sitRules = listOf(SitRule("final", 75)))
    // Four sessions: Aisha came to all, Ibrahim to two.
    private val sessions = listOf(
        ClassSession("s1", "2026-03-01", present = setOf("a", "i"), participation = mapOf("a" to 8, "i" to 6)),
        ClassSession("s2", "2026-03-08", present = setOf("a", "i"), participation = mapOf("a" to 10)),
        ClassSession("s3", "2026-03-15", present = setOf("a"), participation = mapOf("a" to 9, "i" to 10)),
        ClassSession("s4", "2026-03-22", present = setOf("a")))
    private val test1 = ClassTest("t1", "Class test 1", "tests", "2026-03-10", 20.0, mapOf("a" to 18.0, "i" to 10.0), released = true)
    private val test2 = ClassTest("t2", "Class test 2", "tests", "2026-03-20", 20.0, mapOf("a" to 16.0), released = true)
    private val exam = ClassTest("t3", "Final exam", "final", "2026-03-30", 100.0, mapOf("a" to 80.0))

    @Test
    fun eachPartIsWorkedOutAsAPercentage_andTheTotalByWeight() {
        val a = ClassResults.of(plan, "a", sessions, listOf(test1, test2, exam))
        assertEquals(100.0, a.parts["att"]!!, 0.001)
        assertEquals(85.0, a.parts["tests"]!!, 0.001)
        assertEquals(90.0, a.parts["part"]!!, 0.001)
        assertEquals(80.0, a.parts["final"]!!, 0.001)
        // 20 x 100 + 30 x 85 + 10 x 90 + 40 x 80, over 100.
        assertEquals(86.5, a.total, 0.001)
        assertTrue(a.complete)
        assertEquals("A", a.grade)
        assertEquals(100, a.attendance)
    }

    @Test
    fun aReleasedTestNotSatCountsNothing_andAMarkGivenWhenAbsentIsNotCounted() {
        val i = ClassResults.of(plan, "i", sessions, listOf(test1, test2, exam))
        assertEquals(50.0, i.parts["att"]!!, 0.001)
        // Test 2 released without a mark: 0; test 1: 50%.
        assertEquals(25.0, i.parts["tests"]!!, 0.001)
        // Only the session they attended and were marked in (s3's mark while absent does not count).
        assertEquals(60.0, i.parts["part"]!!, 0.001)
        // The exam is not released and has no mark for them: nothing yet, so the total is so far.
        assertNull(i.parts["final"])
        assertFalse(i.complete)
    }

    @Test
    fun whoMaySitIsWorkedOutFromAttendance_withExceptionsAndEarlyWarnings() {
        val aisha = ClassResults.standing(plan, "final", "a", sessions)!!
        assertTrue(aisha.meets)
        assertFalse(ClassResults.warns(aisha))
        val ibrahim = ClassResults.standing(plan, "final", "i", sessions)!!
        assertEquals(50, ibrahim.attendance)
        assertFalse(ibrahim.meets)
        assertTrue(ClassResults.warns(ibrahim))
        // Let sit with a reason: no warning, the reason kept.
        assertFalse(ClassResults.warns(ClassResults.standing(plan, "final", "i", sessions, "Ill, with a note")!!))
        // No rule for class tests.
        assertNull(ClassResults.standing(plan, "tests", "i", sessions))
    }

    @Test
    fun gradesAndThePlanAreTheOrganisationsOwn() {
        assertEquals("HD", AssessmentPlan(grades = listOf(GradeBand("P", 50), GradeBand("HD", 85), GradeBand("F", 0))).gradeOf(91.0))
        assertNull(PlanInput.problem(plan))
        assertEquals(R.string.class_plan_error_total, PlanInput.problem(plan.copy(parts = plan.parts.drop(1))))
        assertEquals(R.string.class_plan_error_rule, PlanInput.problem(plan.copy(sitRules = listOf(SitRule("gone", 70)))))
        assertEquals(R.string.class_plan_error_grades, PlanInput.problem(plan.copy(grades = listOf(GradeBand("A", 50), GradeBand("B", 50)))))
    }

    @Test
    fun aClassIsKeptAndReadBack_andAStudentSeesOnlyTheirOwn() {
        val c = SchoolClass("c1", "Arabic class 2026", teachers = listOf(ClassPerson("e:t", "Teacher", email = "t@x.mv")),
            students = listOf(ClassPerson("m:1", "Aisha", "1", "a@x.mv"), ClassPerson("n:ibrahim", "Ibrahim")), plan = plan,
            studentsSeeAttendance = false, reportsNeedApproval = true)
        assertEquals(c, ClassesSource.read("c1", ClassesSource.write(c)))
        assertEquals(listOf("t@x.mv"), ClassesSource.write(c)["teacherEmails"])
        assertEquals(listOf("a@x.mv"), ClassesSource.write(c)["studentEmails"])
        assertEquals(test1, ClassesSource.readTest("t1", ClassesSource.writeTest(test1)))
        assertEquals(sessions[0], ClassesSource.readSession("s1", ClassesSource.writeSession(sessions[0])))
        // With attendance hidden, a session gives the student only their participation mark.
        assertFalse("attendance" in ClassesSource.mineOfSession(c, sessions[0], "a"))
        // A released test gives each student their own mark only.
        assertEquals(18.0, ClassesSource.mineOfTest(test1, "a")["mark"])
    }

    @Test
    fun aStudentsOwnViewGivesTheSameResultAsTheTeachersList() {
        val mine = ClassesSource.readMine(mapOf(
            "attendance" to sessions.associate { s -> s.id to mapOf("date" to s.date, "present" to ("a" in s.present)) },
            "participation" to sessions.mapNotNull { s -> s.participation["a"]?.let { s.id to it } }.toMap(),
            "marks" to listOf(test1, test2).associate { t -> t.id to ClassesSource.mineOfTest(t, "a") }), "a")
        val fromMine = ClassResults.of(plan, "a", mine.sessions, mine.tests)
        val fromAll = ClassResults.of(plan, "a", sessions, listOf(test1, test2))
        assertEquals(fromAll.parts, fromMine.parts)
        assertEquals(fromAll.total, fromMine.total, 0.001)
    }
}
