package mv.mns.ngo

import mv.mns.ngo.data.AssessmentPart
import mv.mns.ngo.data.AssessmentPlan
import mv.mns.ngo.data.ClassTest
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Completion
import mv.mns.ngo.data.CompletionStanding
import mv.mns.ngo.data.PlanInput
import mv.mns.ngo.data.StudentResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Certificates only for students who completed the course (owner, 2026-12-20), as each class decides. */
class CourseCompletionTest {
    private val final = AssessmentPart("final", "Final exam", AssessmentPart.MARKS, 50)
    private val plan = AssessmentPlan(listOf(AssessmentPart("att", "Attendance", AssessmentPart.ATTENDANCE, 50), final),
        completion = Completion(minAttendance = 80, mustSit = listOf("final"), passMark = 50))
    private val exam = ClassTest("t1", "Final", "final", "2026-12-15", 50.0, marks = mapOf("rugiyya" to 36.0), released = true)

    private fun result(attended: Int, total: Double, complete: Boolean = true) =
        StudentResult("x", attended, 100, mapOf("att" to attended.toDouble(), "final" to null), total, complete, "")

    @Test
    fun meetingEveryConditionCompletes() {
        val s = CompletionStanding.of(plan, "rugiyya", result(96, 85.2), listOf(exam))
        assertTrue(s.completed)
        assertEquals(true, s.attendanceMet)
        assertEquals(listOf("final" to true), s.sat)
        assertEquals(true, s.passed)
    }

    @Test
    fun missingTheFinalExam_lowAttendance_orBelowThePassMark_doesNot() {
        assertFalse(CompletionStanding.of(plan, "ali", result(96, 85.2), listOf(exam)).completed)
        assertFalse(CompletionStanding.of(plan, "rugiyya", result(70, 85.2), listOf(exam)).completed)
        assertFalse(CompletionStanding.of(plan, "rugiyya", result(96, 40.0), listOf(exam)).completed)
        // Marks still to come: not passed yet.
        assertFalse(CompletionStanding.of(plan, "rugiyya", result(96, 85.2, complete = false), listOf(exam)).completed)
    }

    @Test
    fun marksNotReleasedYet_countAsNotYetKnown() {
        val s = CompletionStanding.of(plan, "rugiyya", result(96, 85.2), listOf(exam.copy(released = false)))
        assertFalse(s.completed)
        assertFalse(s.totalKnown)
        assertEquals(listOf("final" to true), s.sat)
    }

    @Test
    fun aClassWithoutConditions_completesEveryone_asBefore() {
        val s = CompletionStanding.of(plan.copy(completion = Completion()), "ali", result(10, 5.0), emptyList())
        assertTrue(s.completed)
        assertNull(s.attendanceMet)
        assertNull(s.passed)
    }

    @Test
    fun theConditionsAreKeptWithThePlan_andChecked() {
        assertEquals(plan.completion, ClassesSource.readPlan(ClassesSource.writePlan(plan)).completion)
        // Kept before this existed: no conditions.
        assertEquals(Completion(), ClassesSource.readPlan(mapOf("parts" to emptyList<Any>())).completion)
        assertEquals(R.string.class_completion_error,
            PlanInput.problem(plan.copy(completion = plan.completion.copy(mustSit = listOf("gone")))))
    }
}
