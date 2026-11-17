package mv.mns.ngo.data

import java.util.UUID
import kotlin.math.roundToInt

/*
 * Classes (owner, 2026-11-17; the design of 2026-10-21 had it as its own module): courses and classes with their
 * teachers and students (called so, not a committee's chairs and members), sessions with attendance and participation
 * marks, tests and exams with marks, and results worked out from the class's assessment plan, which each organisation
 * sets for itself: its parts and their weights, who may sit what (a share of the sessions attended), and its grades.
 *
 * As schools and universities do (Moodle and the like): teachers see everything in their classes; students see their
 * own attendance (unless the class turns it off) and their own marks once the teacher releases them; those who manage
 * classes see every class, and those who may only view classes see released marks unless the class lets them see all.
 */

/** A teacher or a student: a member from the register, someone with app access, or someone from outside by name. */
data class ClassPerson(val key: String, val name: String, val memberId: String? = null, val email: String? = null) {
    companion object {
        fun keyFor(memberId: String?, email: String?, name: String): String = GroupPerson.keyFor(memberId, email, name)
    }
}

/**
 * One part of the final result and its weight ([weight], in points; the parts usually add up to 100). [kind]:
 * [ATTENDANCE] (the share of sessions attended), [PARTICIPATION] (the marks given in sessions) or [MARKS] (the tests
 * and exams given under this part, such as "Class tests" or "Final exam").
 */
data class AssessmentPart(val id: String, val name: String, val kind: String, val weight: Int) {
    companion object {
        const val ATTENDANCE = "attendance"
        const val PARTICIPATION = "participation"
        const val MARKS = "marks"
        val KINDS = listOf(MARKS, ATTENDANCE, PARTICIPATION)
        fun newId(): String = "ap" + UUID.randomUUID().toString().replace("-", "").take(8)
    }
}

/** Who may sit the tests of [part]: those who attended at least [minAttendance] percent of the sessions held. */
data class SitRule(val part: String, val minAttendance: Int)

/** A grade and the lowest total that earns it ("A+" from 90). */
data class GradeBand(val grade: String, val from: Int)

/**
 * How a class is assessed: its [parts], the most a session's participation mark can be ([participationOutOf]), who
 * may sit what ([sitRules]), and the [grades], highest first.
 */
data class AssessmentPlan(
    val parts: List<AssessmentPart> = emptyList(),
    val participationOutOf: Int = 10,
    val sitRules: List<SitRule> = emptyList(),
    val grades: List<GradeBand> = DEFAULT_GRADES
) {
    val totalWeight: Int get() = parts.sumOf { it.weight }

    /** The grade a [total] (a percentage) earns, or "" when no band reaches it. */
    fun gradeOf(total: Double): String = grades.sortedByDescending { it.from }.firstOrNull { total >= it.from }?.grade.orEmpty()

    companion object {
        val DEFAULT_GRADES = listOf(GradeBand("A+", 90), GradeBand("A", 80), GradeBand("B", 70), GradeBand("C", 60), GradeBand("D", 50),
            GradeBand("F", 0))

        /** A plan to start from (owner's example, 2026-11-17), changed as each organisation decides. */
        fun starting(names: (String) -> String): AssessmentPlan = AssessmentPlan(parts = listOf(
            AssessmentPart(AssessmentPart.newId(), names(AssessmentPart.ATTENDANCE), AssessmentPart.ATTENDANCE, 20),
            AssessmentPart(AssessmentPart.newId(), names(TESTS_NAME), AssessmentPart.MARKS, 30),
            AssessmentPart(AssessmentPart.newId(), names(AssessmentPart.PARTICIPATION), AssessmentPart.PARTICIPATION, 10),
            AssessmentPart(AssessmentPart.newId(), names(FINAL_NAME), AssessmentPart.MARKS, 40)))

        /** Keys for the starting plan's names (the screen gives them in the app's language). */
        const val TESTS_NAME = "@tests"
        const val FINAL_NAME = "@final"
    }
}

/** Checks for the assessment plan: a text resource, or null when it can be saved. */
object PlanInput {
    fun problem(plan: AssessmentPlan): Int? = when {
        plan.parts.isEmpty() -> mv.mns.ngo.R.string.class_plan_error_parts
        plan.parts.any { it.name.isBlank() } -> mv.mns.ngo.R.string.class_plan_error_name
        plan.parts.any { it.weight <= 0 } -> mv.mns.ngo.R.string.class_plan_error_weight
        plan.totalWeight != 100 -> mv.mns.ngo.R.string.class_plan_error_total
        plan.participationOutOf <= 0 -> mv.mns.ngo.R.string.class_plan_error_out_of
        plan.sitRules.any { it.minAttendance !in 1..100 || plan.parts.none { p -> p.id == it.part } } -> mv.mns.ngo.R.string.class_plan_error_rule
        plan.grades.isEmpty() || plan.grades.any { it.grade.isBlank() || it.from !in 0..100 } ||
            plan.grades.map { it.from }.distinct().size != plan.grades.size -> mv.mns.ngo.R.string.class_plan_error_grades
        else -> null
    }
}

/**
 * A class ("Arabic class 2026, batch 1"). [schedule]: when it meets, in words ("Saturdays, 8 pm"). [finished]: kept
 * for its record, nothing more taken. Settings: whether students see their own attendance ([studentsSeeAttendance]);
 * whether those who may only view classes see marks not released yet ([viewersSeeAll]); whether report cards need
 * the approval of one who manages classes before students see them ([reportsNeedApproval]).
 */
data class SchoolClass(
    val id: String,
    val name: String,
    val about: String = "",
    val startsOn: String = "",
    val endsOn: String = "",
    val schedule: String = "",
    val teachers: List<ClassPerson> = emptyList(),
    val students: List<ClassPerson> = emptyList(),
    val plan: AssessmentPlan = AssessmentPlan(),
    val finished: Boolean = false,
    val studentsSeeAttendance: Boolean = true,
    val viewersSeeAll: Boolean = true,
    val reportsNeedApproval: Boolean = false,
    /** Report cards: released to the students ([reportsReleasedOn]), and approved ([reportsApprovedBy], a name). */
    val reportsReleased: Boolean = false,
    val reportsReleasedOn: String = "",
    val reportsApprovedBy: String = ""
) {
    val teacherEmails: List<String> get() = teachers.mapNotNull { it.email }.distinct()
    val studentEmails: List<String> get() = students.mapNotNull { it.email }.distinct()

    companion object {
        fun newId(): String = "cls" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/** A session held on [date]: who was present (students' keys) and the participation marks given ([participation]). */
data class ClassSession(val id: String, val date: String, val topic: String = "", val present: Set<String> = emptySet(),
                        val participation: Map<String, Int> = emptyMap()) {
    companion object {
        fun newId(): String = "ses" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * A test or exam under [part], marked out of [outOf]. [marks]: each student's mark (by key); [allowed]: students let sit
 * it though they did not meet its rule, with the reason ("Ill, with a note"). [released]: students see their marks.
 */
data class ClassTest(val id: String, val name: String, val part: String, val date: String, val outOf: Double,
                     val marks: Map<String, Double> = emptyMap(), val allowed: Map<String, String> = emptyMap(),
                     val released: Boolean = false, val releasedOn: String = "") {
    companion object {
        fun newId(): String = "tst" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/** One student's standing: attendance, each part's score (a percentage, null while there is nothing yet), the total and grade. */
data class StudentResult(
    val key: String,
    val attended: Int,
    val held: Int,
    val parts: Map<String, Double?>,
    /** The weighted total of the parts that have a score, out of 100; [complete] when every part has one. */
    val total: Double,
    val complete: Boolean,
    val grade: String
) {
    /** The share of sessions attended, a whole percentage; null before any session. */
    val attendance: Int? get() = if (held == 0) null else (attended * 100.0 / held).roundToInt()
}

/** What a student may sit: for each part with a rule, whether they meet it now, and what is needed. */
data class SitStanding(val part: String, val needed: Int, val attendance: Int?, val meets: Boolean, val allowedBecause: String?)

/** Results worked out from a class's plan: the same for the teacher's list, the report card and the student's own page. */
object ClassResults {
    /** [key]'s result from the [sessions] held and the [tests] (as the viewer may see them: released only, for a student). */
    fun of(plan: AssessmentPlan, key: String, sessions: List<ClassSession>, tests: List<ClassTest>): StudentResult {
        val held = sessions.size
        val attended = sessions.count { key in it.present }
        val scores = plan.parts.associate { part -> part.id to score(plan, part, key, sessions, tests) }
        val scored = plan.parts.filter { scores[it.id] != null }
        val total = scored.sumOf { it.weight * scores[it.id]!! } / plan.totalWeight.coerceAtLeast(1)
        return StudentResult(key, attended, held, scores, total, scored.size == plan.parts.size && plan.parts.isNotEmpty(), plan.gradeOf(total))
    }

    /**
     * A part's score for [key], as a percentage: attendance; the average participation mark over the sessions they
     * attended and were marked in; or the average of their tests under it. A released test without a mark counts as
     * nothing (not sat); one not released yet counts only once marked.
     */
    fun score(plan: AssessmentPlan, part: AssessmentPart, key: String, sessions: List<ClassSession>, tests: List<ClassTest>): Double? =
        when (part.kind) {
            AssessmentPart.ATTENDANCE -> if (sessions.isEmpty()) null else sessions.count { key in it.present } * 100.0 / sessions.size
            AssessmentPart.PARTICIPATION -> sessions.mapNotNull { s -> s.participation[key]?.takeIf { key in s.present } }
                .takeIf { it.isNotEmpty() }?.let { marks -> marks.average() * 100.0 / plan.participationOutOf.coerceAtLeast(1) }
            else -> tests.filter { it.part == part.id && it.outOf > 0 }
                .mapNotNull { t -> t.marks[key]?.let { it * 100.0 / t.outOf } ?: if (t.released) 0.0 else null }
                .takeIf { it.isNotEmpty() }?.average()
        }

    /** Whether [key] may sit the tests of [part] now: no rule, enough attendance, or let sit with a reason ([allowed]). */
    fun standing(plan: AssessmentPlan, part: String, key: String, sessions: List<ClassSession>, allowed: String? = null): SitStanding? {
        val rule = plan.sitRules.firstOrNull { it.part == part } ?: return null
        val attendance = if (sessions.isEmpty()) null else (sessions.count { key in it.present } * 100.0 / sessions.size).roundToInt()
        return SitStanding(part, rule.minAttendance, attendance, (attendance ?: 0) >= rule.minAttendance, allowed)
    }

    /**
     * Whether [key] is close to missing a rule: below it already, or within [margin] points of it, so they are told
     * early (as universities warn students before barring them from an exam).
     */
    fun warns(standing: SitStanding, margin: Int = 10): Boolean =
        standing.allowedBecause == null && standing.attendance != null && standing.attendance < standing.needed + margin

    /** A percentage as said: "86%", or "86.5%" when it is not whole. */
    fun percent(value: Double): String {
        val rounded = (value * 10).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) "${rounded.toInt()}%" else "$rounded%"
    }

    /** A mark as said: "17" or "17.5". */
    fun mark(value: Double): String = if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()

    /** The class's results for its teacher: each student, sorted by total, highest first, then by name. */
    fun table(c: SchoolClass, sessions: List<ClassSession>, tests: List<ClassTest>): List<Pair<ClassPerson, StudentResult>> =
        c.students.map { it to of(c.plan, it.key, sessions, tests) }
            .sortedWith(compareByDescending<Pair<ClassPerson, StudentResult>> { it.second.total }.thenBy { it.first.name.lowercase() })
}
