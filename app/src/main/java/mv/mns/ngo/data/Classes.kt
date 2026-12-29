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

/**
 * A teacher or a student: a member from the register, someone in People who is not a member ([personId], owner,
 * 2026-12-01: one person, linked everywhere), someone with app access, or someone from outside by name.
 */
data class ClassPerson(val key: String, val name: String, val memberId: String? = null, val email: String? = null, val personId: String? = null,
                       /**
                        * When they joined the class and when they left it ("" not known: from the start, still in it): not
                        * counted on any day outside these (owner, 2026-12-03), and their history kept after they leave.
                        */
                       val joinedOn: String = "", val leftOn: String = "") {
    /** Whether they were in the class on [day] ("2026-11-05"). */
    fun inClassOn(day: String): Boolean = (joinedOn.isEmpty() || day >= joinedOn) && (leftOn.isEmpty() || day <= leftOn)

    companion object {
        fun keyFor(memberId: String?, email: String?, name: String): String = GroupPerson.keyFor(memberId, email, name)
        fun keyForPerson(personId: String): String = "p:$personId"
    }
}

/**
 * One part of the final result and its weight ([weight], in points; the parts usually add up to 100). [kind]:
 * [ATTENDANCE] (the share of sessions attended), [PARTICIPATION] (the marks given in sessions) or [MARKS] (the tests
 * and exams given under this part, such as "Class tests" or "Final exam").
 */
data class AssessmentPart(val id: String, val name: String, val kind: String, val weight: Int,
                          /**
                           * When a [MARKS] part's marks reach the students (owner, 2026-12-02: set per kind of work by
                           * those who look after the class): [RELEASE_AT_ONCE] as soon as they are given, [RELEASE_TEACHER]
                           * when the teacher releases them, [RELEASE_APPROVAL] once one who looks after the class approves.
                           */
                          val release: String = RELEASE_TEACHER) {
    companion object {
        const val ATTENDANCE = "attendance"
        const val PARTICIPATION = "participation"
        const val MARKS = "marks"
        val KINDS = listOf(MARKS, ATTENDANCE, PARTICIPATION)
        const val RELEASE_AT_ONCE = "atOnce"
        const val RELEASE_TEACHER = "teacher"
        const val RELEASE_APPROVAL = "approval"
        val RELEASES = listOf(RELEASE_AT_ONCE, RELEASE_TEACHER, RELEASE_APPROVAL)
        fun newId(): String = "ap" + UUID.randomUUID().toString().replace("-", "").take(8)
    }
}

/**
 * One condition to sit a part's tests (owner, 2026-11-17: any component, not only attendance): at least [min] percent in
 * [source], which is [ATTENDANCE] (the share of sessions attended, whether or not attendance is a part of the result)
 * or a part's id ("class tests at least 50%").
 */
data class SitCondition(val source: String, val min: Int) {
    companion object {
        const val ATTENDANCE = "@attendance"
    }
}

/** Who may sit the tests of [part]: those who meet every one of its [conditions] (none: everyone). */
data class SitRule(val part: String, val conditions: List<SitCondition>)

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
    val grades: List<GradeBand> = DEFAULT_GRADES,
    /** How an excused absence counts: [EXCUSED_ATTENDED], [EXCUSED_LEFT_OUT] or [EXCUSED_ABSENT] (the class decides). */
    val excused: String = EXCUSED_LEFT_OUT,
    /** How places (first, second, third) are given, if at all. */
    val places: PlacesRule = PlacesRule(),
    /** What completing the course takes, for its certificate (owner, 2026-12-20); none: every student. */
    val completion: Completion = Completion()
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

        /** An excused day counts as attended. */
        const val EXCUSED_ATTENDED = "attended"
        /** An excused day is left out, as if no session was held for them. */
        const val EXCUSED_LEFT_OUT = "leftOut"
        /** An excused day counts as absent. */
        const val EXCUSED_ABSENT = "absent"
        val EXCUSED_WAYS = listOf(EXCUSED_ATTENDED, EXCUSED_LEFT_OUT, EXCUSED_ABSENT)
    }
}

/**
 * How a class gives places (owner, 2026-12-03: "the highest students ... first, second, third"): how many ([count]; 0
 * none), each place's lowest total ([from], first place first; 0 or missing: none), and the [way] they are given
 * (owner, 2026-12-16: organisations do it differently, so all three):
 * - [RANKED]: highest totals in order; each student gets the first place left that their total reaches, so a place
 *   nobody reaches stays empty (first from 90, second from 80: a top total of 85 is second, and there is no first);
 * - [BANDS_ALL]: like grades; everyone from a place's lowest total up to the place above it has that place;
 * - [BANDS_TOP]: like grades, but only the highest in each place's band gets it.
 * Equal totals: [SHARED] (both have the place), [PART] ([tiePart]'s score decides; still equal, shared) or [DRAW] (lots
 * drawn by the app, kept for all to see). [rankedWith]: other classes ranked together with this one as one group
 * (owner: the Hifz batches, one class divided in two). [onReport]: whether report cards say the place (owner: usually
 * not; places are announced at the prize-giving).
 */
data class PlacesRule(val count: Int = 0, val from: List<Int> = emptyList(), val ties: String = SHARED, val tiePart: String = "",
                      val rankedWith: List<String> = emptyList(), val way: String = RANKED, val onReport: Boolean = false) {
    /** The lowest total for [place] (1 first), 0 when it has none. */
    fun lowest(place: Int): Int = from.getOrNull(place - 1) ?: 0

    /** Whether equal totals can matter: not when everyone in a band shares its place anyway. */
    val tiesMatter: Boolean get() = way != BANDS_ALL

    companion object {
        const val SHARED = "shared"
        const val PART = "part"
        const val DRAW = "draw"
        val TIES = listOf(SHARED, PART, DRAW)

        const val RANKED = "ranked"
        const val BANDS_ALL = "bandsAll"
        const val BANDS_TOP = "bandsTop"
        val WAYS = listOf(RANKED, BANDS_ALL, BANDS_TOP)

        /** At most this many places (as the education ministry's awards: first to fifth). */
        const val MOST = 5

        /** The lowest totals are sensible: each 0 to 100 and below the place before; by bands, all but the last given. */
        fun fits(r: PlacesRule): Boolean {
            if (r.count <= 0) return true
            val lows = (1..r.count).map { r.lowest(it) }
            if (lows.any { it !in 0..100 }) return false
            return if (r.way == RANKED) lows.zipWithNext().all { (a, b) -> b == 0 || (a != 0 && b <= a) }
            else lows.dropLast(1).all { it > 0 } && lows.zipWithNext().all { (a, b) -> b < a }
        }
    }
}

/** Lots drawn between those with equal totals ([among], as "classId/key"), in the [order] drawn, by [by] on [on]. */
data class PlacesDraw(val id: String, val among: List<String>, val order: List<String>, val by: String, val on: String)

/**
 * Places worked out from the results of one class or a group ranked together: highest total first, from the least total
 * up; equal totals as the rule says. Places stop at the rule's count (shared places may go past one number: two first,
 * then third, as competitions count).
 */
object ClassPlaces {
    /** One student's result for places: who ("classId/key"), their [total], and each part's score. */
    data class Entry(val id: String, val name: String, val className: String, val total: Double, val parts: Map<String, Double?>)

    /** A place: its number, who has it, and whether lots decided it. */
    data class Place(val place: Int, val entries: List<Entry>, val drawn: PlacesDraw? = null)

    /** Equal totals waiting for lots to be drawn, for [place]. */
    data class Tie(val place: Int, val entries: List<Entry>)

    data class Result(val places: List<Place>, val waiting: List<Tie>)

    /** The same total, to two decimals (worked out totals differ only in the last digits). */
    private fun same(t: Double) = Math.round(t * 100)

    /** Whether [total] reaches [lowest] (to two decimals, as totals are shown). */
    private fun reaches(total: Double, lowest: Int) = same(total) >= lowest * 100L

    fun of(rule: PlacesRule, entries: List<Entry>, draws: List<PlacesDraw>): Result {
        if (rule.count <= 0) return Result(emptyList(), emptyList())
        val places = mutableListOf<Place>(); val waiting = mutableListOf<Tie>()
        if (rule.way == PlacesRule.RANKED) {
            var next = 1
            val groups = entries.groupBy { same(it.total) }.toSortedMap(compareByDescending { it }).values
            for (group in groups) {
                // Places this total does not reach stay empty; it takes the first one it reaches.
                while (next <= rule.count && !reaches(group.first().total, rule.lowest(next))) next++
                if (next > rule.count) break
                settle(rule, group, next, rule.count, draws, places, waiting)
                next += group.size
            }
        } else {
            for (place in 1..rule.count) {
                val above = if (place == 1) null else rule.lowest(place - 1)
                val band = entries.filter { reaches(it.total, rule.lowest(place)) && (above == null || !reaches(it.total, above)) }
                    .sortedByDescending { it.total }
                if (band.isEmpty()) continue
                if (rule.way == PlacesRule.BANDS_ALL) { places += Place(place, band); continue }
                val top = band.filter { same(it.total) == same(band.first().total) }
                settle(rule, top, place, place, draws, places, waiting)
            }
        }
        return Result(places, waiting)
    }

    /** Places from [at] (not past [last]) for one [group] with equal totals, as the rule settles equal totals. */
    private fun settle(rule: PlacesRule, group: List<Entry>, at: Int, last: Int, draws: List<PlacesDraw>,
                       places: MutableList<Place>, waiting: MutableList<Tie>) {
        when {
            group.size == 1 -> places += Place(at, group)
            rule.ties == PlacesRule.PART && rule.tiePart.isNotEmpty() -> {
                // The chosen part decides; those equal in it too share.
                var n = at
                group.groupBy { same(it.parts[rule.tiePart] ?: 0.0) }.toSortedMap(compareByDescending { it }).values.forEach { sub ->
                    if (n <= last) places += Place(n, sub)
                    n += sub.size
                }
            }
            rule.ties == PlacesRule.DRAW -> {
                val among = group.map { it.id }.sorted()
                val draw = draws.firstOrNull { it.among.sorted() == among }
                if (draw == null) { waiting += Tie(at, group); places += Place(at, group) }
                else draw.order.mapNotNull { id -> group.firstOrNull { it.id == id } }.forEachIndexed { i, e ->
                    if (at + i <= last) places += Place(at + i, listOf(e), draw)
                }
            }
            else -> places += Place(at, group)
        }
    }

    /** Lots drawn fairly among [ids]: a random order from the phone's secure source. */
    fun draw(ids: List<String>, random: java.util.Random = java.security.SecureRandom()): List<String> = ids.shuffled(random)
}

/**
 * What completing a course takes (owner, 2026-12-20: "certificates only for those who completed: attended, sat the final
 * exam, passed"), each class choosing any of: attending at least [minAttendance] percent of the sessions, having sat
 * the tests of each part in [mustSit], and a total of at least [passMark] out of 100. Nothing chosen: every student
 * completes, as before.
 */
data class Completion(val minAttendance: Int = 0, val mustSit: List<String> = emptyList(), val passMark: Int = 0) {
    val any: Boolean get() = minAttendance > 0 || mustSit.isNotEmpty() || passMark > 0
}

/**
 * Where a student stands against the class's [Completion]: each condition met or not (null: not asked), as known now.
 * [completed] only when every condition is met; a total not complete yet (marks still to come) has not passed.
 */
data class CompletionStanding(
    val attendance: Int?, val attendanceMet: Boolean?,
    /** Each part to sit, and whether they sat it (have a mark in one of its tests). */
    val sat: List<Pair<String, Boolean>>,
    val total: Double, val totalKnown: Boolean, val passed: Boolean?
) {
    val completed: Boolean get() = attendanceMet != false && sat.all { it.second } && passed != false

    companion object {
        /** [key]'s standing in a class with [plan], from their [result] and the [tests] as the viewer sees them. */
        fun of(plan: AssessmentPlan, key: String, result: StudentResult, tests: List<ClassTest>): CompletionStanding {
            val c = plan.completion
            val attendance = result.attendance
            // Marks not released yet count as not yet known (approved design, round 2): no pass on them. Having sat an
            // exam is known as soon as its mark is in.
            val totalKnown = result.complete && tests.filter { t -> plan.parts.any { it.id == t.part } }.all { it.released }
            return CompletionStanding(
                attendance = attendance,
                attendanceMet = if (c.minAttendance <= 0) null else (attendance ?: 0) >= c.minAttendance,
                sat = c.mustSit.filter { id -> plan.parts.any { it.id == id } }.map { id ->
                    id to tests.any { t -> t.part == id && (t.sitters == null || key in t.sitters) && t.marks[key] != null }
                },
                total = result.total, totalKnown = totalKnown,
                passed = if (c.passMark <= 0) null else totalKnown && result.total >= c.passMark
            )
        }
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
        plan.sitRules.any { rule -> plan.parts.none { p -> p.id == rule.part } || rule.conditions.any { c ->
            c.min !in 1..100 || (c.source != SitCondition.ATTENDANCE && plan.parts.none { p -> p.id == c.source }) || c.source == rule.part } } ->
            mv.mns.ngo.R.string.class_plan_error_rule
        plan.grades.isEmpty() || plan.grades.any { it.grade.isBlank() || it.from !in 0..100 } ||
            plan.grades.map { it.from }.distinct().size != plan.grades.size -> mv.mns.ngo.R.string.class_plan_error_grades
        !PlacesRule.fits(plan.places) -> mv.mns.ngo.R.string.class_plan_error_places
        plan.completion.minAttendance !in 0..100 || plan.completion.passMark !in 0..100 ||
            plan.completion.mustSit.any { id -> plan.parts.none { it.id == id && it.kind == AssessmentPart.MARKS } } -> mv.mns.ngo.R.string.class_completion_error
        else -> null
    }
}

/**
 * A class ("Arabic class 2026, batch 1"). [slots]: when it meets each week (its timetable); [schedule]: anything more
 * about when it meets, in words ("not during Ramadan"). [finished]: kept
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
    val slots: List<ClassSlot> = emptyList(),
    /** Classes joined into this one, each from its day (owner, 2026-12-03: the Hifz batches combined again). */
    val joinedFrom: List<ClassJoin> = emptyList(),
    /** The class this one was joined into, from its day (its students go on there; what came before stays here). */
    val joinedInto: ClassJoin? = null,
    /**
     * Keeps its own dates (a short course), instead of the academic calendar's terms, which every class follows by
     * default (owner, 2026-12-06: "the term start day and end day will be the same through the university").
     */
    val ownDates: Boolean = false,
    /** The link its online times are joined by (Google Meet, Zoom, Teams or any), changed once when it changes. */
    val onlineLink: String = "",
    /** The least number of classes, and of hours, to be held in a term (0: none); its progress is said on its page. */
    val leastClasses: Int = 0,
    val leastHours: Int = 0,
    val teachers: List<ClassPerson> = emptyList(),
    /** The students: kept apart from the class's record (its students read that record too); [studentCount] is kept with it. */
    val students: List<ClassPerson> = emptyList(),
    val studentCount: Int = students.size,
    val plan: AssessmentPlan = AssessmentPlan(),
    val finished: Boolean = false,
    val studentsSeeAttendance: Boolean = true,
    /**
     * Its terms, oldest first (owner, 2026-12-03: classes going on since 2017, a year or a semester at a time): none for a
     * class that is one course. The last one's plan is [plan]; each earlier one keeps the plan it was assessed by.
     */
    val terms: List<ClassTerm> = emptyList(),
    /**
     * Whether attendance kept elsewhere may be brought in from a file (owner, 2026-12-03: off until those who look after
     * the class turn it on, as members', finance and activity imports); then its teachers and keepers may.
     */
    val attendanceImport: Boolean = false,
    /**
     * Participation can be given for many recorded days at once (owner, 2026-12-05: for days kept before the app, off
     * unless its managers turn it on, so marking each day stays the usual way).
     */
    val manyDaysParticipation: Boolean = false,
    val viewersSeeAll: Boolean = true,
    val reportsNeedApproval: Boolean = false,
    /** Report cards: released to the students ([reportsReleasedOn]), and approved ([reportsApprovedBy], a name). */
    val reportsReleased: Boolean = false,
    val reportsReleasedOn: String = "",
    val reportsApprovedBy: String = "",
    /** Who released the report cards, as the cards show it (owner, 2026-12-20). */
    val reportsSigner: Signer? = null,
    /**
     * Who looks after it (owner, 2026-11-17: through a committee, chosen people, or the permission): the committee that
     * runs it ([runBy], a group's id), whether anyone in that committee looks after it ([committeeKeeps]; otherwise its
     * people see it), and people chosen by email ([keepers]). Those who look after a class change it like those who
     * manage classes.
     */
    /** Guest examiners (emails) of its recitation tests: they mark those tests and see nothing else of the class. */
    val examiners: List<String> = emptyList(),
    val runBy: String? = null,
    val committeeKeeps: Boolean = false,
    val keepers: List<String> = emptyList(),
    /** Who watches it without changing it: people by email, and holders of organisation positions; also the committee's monitors. */
    val monitors: List<String> = emptyList(),
    val monitorPositions: List<String> = emptyList(),
    /** Whether the teachers' attendance is kept, and who marks it besides those who look after the class (anyone, even a student). */
    val teacherAttendance: Boolean = false,
    val teacherMarkers: List<String> = emptyList(),
    /**
     * Whether this class memorises (Hifz), where the organisation has recitation ([Feature.Recitation]): what each
     * student has memorised, recitation tests and their examiners, and the surah and verses noted each day. Only in the
     * classes it is turned on for (owner, 2026-12-12: it showed in the Arabic class too).
     */
    val recitation: Boolean = false
) {
    val teacherEmails: List<String> get() = teachers.mapNotNull { it.email }.distinct()

    /** [onlineLink] when it can be opened (starts with https:// or http://), else null (as a meeting's). */
    val joinLink: String? get() = onlineLink.trim().takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
    val studentEmails: List<String> get() = students.mapNotNull { it.email }.distinct()

    /** Those in the class on [day] ("2026-11-05"): joined by then and not left yet (owner, 2026-12-05). */
    fun studentsOn(day: String): List<ClassPerson> = students.filter { it.inClassOn(day) && !cameLaterFromJoined(it, day) }

    /**
     * Whether [p] came from a class joined into this one after [day], with no joined day of their own here (owner,
     * 2026-12-06: batch 2's students were added to Hifzu Class 1 by its attendance sheet before the classes were combined,
     * so they had no joined day, and a test of June listed them). Such a student is in this class from the day it was joined.
     */
    private fun cameLaterFromJoined(p: ClassPerson, day: String): Boolean =
        p.joinedOn.isEmpty() && joinedFrom.any { j -> j.on > day && p.key in j.keys.values }

    /** Those still in the class: not left, or leaving later than [today]. */
    fun currentStudents(today: String): List<ClassPerson> = students.filter { it.leftOn.isEmpty() || it.leftOn >= today }

    /** The class [p] moved to, when they left it by this class being joined into another (not a leaving of their own). */
    fun movedTo(p: ClassPerson): ClassJoin? = joinedInto?.takeIf { p.leftOn.isNotEmpty() && p.leftOn == ClassCalendar.plusDays(it.on, -1) }

    /** The class [p] came from, when they joined this class by another being joined into it. */
    fun cameFrom(p: ClassPerson): ClassJoin? = joinedFrom.firstOrNull { p.joinedOn.isNotEmpty() && p.joinedOn == it.on }

    companion object {
        fun newId(): String = "cls" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * One weekly time a class meets (owner, 2026-12-03: a timetable students and teachers can follow): the day of the week
 * ([day], 1 Monday to 7 Sunday, as java.time counts), from and to ("20:00", 24 hours), [online] (joined by the class's
 * link) or in person at [place] ("Room 2"), and what is taught then ([subject], for classes with subjects; "" for none).
 */
data class ClassSlot(val day: Int, val from: String, val to: String = "", val place: String = "", val subject: String = "",
                     val online: Boolean = false) {
    companion object {
        val DAYS = 1..7

        /** In the order of the week, earliest first. */
        fun sorted(slots: List<ClassSlot>): List<ClassSlot> = slots.sortedWith(compareBy({ it.day }, { it.from }))
    }
}

/**
 * Two classes combined (owner, 2026-12-03: "very few students are regularly coming, that's why we combine again the 2
 * classes"): the other class ([classId], [name]) and the day it took effect ([on]). Kept on both: the class joined into
 * lists those joined from; the one joined says where it went. [keys]: each student's key in the class joined from, to
 * their key in this one (the same person keeps one key where they can).
 */
data class ClassJoin(val classId: String, val name: String, val on: String, val keys: Map<String, String> = emptyMap())

/** Combining classes, and the history the class joined into reads from the one joined from. */
object ClassJoins {
    /** Prefix of a session or test that belongs to a class joined from, read here only (never changed here). */
    const val FROM = "from:"

    /**
     * [into] after [from] is joined into it on [on]: [from]'s students still in it on that day come over, counted from
     * [on], each matched to the same person already in [into] (member, person or email) or keeping their own key.
     */
    fun combine(into: SchoolClass, from: SchoolClass, on: String): Pair<SchoolClass, SchoolClass> {
        val keys = mutableMapOf<String, String>()
        val added = mutableListOf<ClassPerson>()
        from.students.filter { it.leftOn.isEmpty() || it.leftOn >= on }.forEach { p ->
            val same = into.students.firstOrNull { q -> q.key == p.key || (p.memberId != null && q.memberId == p.memberId) ||
                (p.personId != null && q.personId == p.personId) || (p.email != null && q.email == p.email) }
            if (same != null) keys[p.key] = same.key
            else { keys[p.key] = p.key; added += p.copy(joinedOn = on, leftOn = "") }
        }
        val before = ClassTerms.dayBefore(on)
        val joined = into.copy(students = into.students + added,
            joinedFrom = into.joinedFrom.filter { it.classId != from.id } + ClassJoin(from.id, from.name, on, keys))
        val left = from.copy(joinedInto = ClassJoin(into.id, into.name, on), endsOn = before,
            students = from.students.map { if (it.leftOn.isEmpty() || it.leftOn > before) it.copy(leftOn = before) else it })
        return joined to left
    }

    /**
     * The days and marks the students brought over had in [join]'s class before it was joined (only theirs, by their key
     * here), so attendance, participation and tests count across both. A test's part is the part of the same name here
     * (classes combined teach the same); one with no such part is left out.
     */
    fun history(into: SchoolClass, join: ClassJoin, sessions: List<ClassSession>, tests: List<ClassTest>, fromPlan: AssessmentPlan): Pair<List<ClassSession>, List<ClassTest>> {
        fun keys(set: Set<String>) = set.mapNotNull { join.keys[it] }.toSet()
        fun <V> keyed(m: Map<String, V>) = m.mapNotNull { (k, v) -> join.keys[k]?.let { it to v } }.toMap()
        val days = sessions.filter { it.date < join.on && !it.teachersOnly }.map { s ->
            s.copy(id = "$FROM${join.classId}:${s.id}", present = keys(s.present), participation = keyed(s.participation), notes = keyed(s.notes),
                // Those here who did not come from that class were not in it then: not counted that day.
                teachersPresent = emptySet(), teachersExcused = emptySet(), teachersAbsent = emptySet(), excused = keys(s.excused),
                away = keys(s.away) + into.students.map { it.key }.filter { it !in join.keys.values },
                reasons = keyed(s.reasons))
        }
        val marks = tests.filter { (it.date.ifEmpty { it.dueOn }).let { d -> d.isEmpty() || d < join.on } }.mapNotNull { t ->
            val name = fromPlan.parts.firstOrNull { it.id == t.part }?.name ?: return@mapNotNull null
            val part = into.plan.parts.firstOrNull { it.name.trim().equals(name.trim(), ignoreCase = true) } ?: return@mapNotNull null
            t.copy(id = "$FROM${join.classId}:${t.id}", part = part.id, marks = keyed(t.marks), allowed = keyed(t.allowed),
                sitters = join.keys.values.toSet())
        }
        return days to marks
    }
}

/**
 * A student asking to be excused from a coming class (owner, 2026-12-03): the [date], their [reason], who ([key] in the
 * class, [name], [email]); answered by a teacher or one who looks after the class ([status], [answer], [answeredBy]).
 * Accepted, that day's marking starts them as excused with the reason, still the teacher's to change (one who comes
 * after all is marked present).
 */
data class ExcuseRequest(val id: String, val date: String, val reason: String, val key: String, val name: String, val email: String,
                         val status: String = ASKED, val answer: String = "", val answeredBy: String = "", val askedOn: String = "",
                         /** Asked by one of its teachers (owner, 2026-12-29): answered by those who look after the class, who arrange cover. */
                         val teacher: Boolean = false) {
    companion object {
        const val ASKED = "asked"
        const val ACCEPTED = "accepted"
        const val DECLINED = "declined"
        val STATUSES = listOf(ASKED, ACCEPTED, DECLINED)

        fun newId(): String = "exc" + UUID.randomUUID().toString().replace("-", "").take(10)
    }

    /** Waiting for this person's answer: a teacher's request only for those who look after the class ([manages]). */
    fun answerable(manages: Boolean): Boolean = status == ASKED && (!teacher || manages)
}

/**
 * One day of a class changed (owner, 2026-12-03: "the teacher may cancel the class and take it another day"): its
 * usual day [date] [CANCELLED], or [MOVED] to [toDate], or an [EXTRA] class on [date]; a moved or extra one at [from]
 * to [to], online (by its own [link], or the class's) or at [place]. [reason] as written, [by] who did it (a name) and
 * [byEmail], so the class's record counts what was cancelled and made up, and by whom.
 */
data class ClassChange(val id: String, val kind: String, val date: String, val toDate: String = "", val from: String = "", val to: String = "",
                       val online: Boolean = false, val place: String = "", val link: String = "", val reason: String = "",
                       val by: String = "", val byEmail: String = "") {
    /** The day it is held on now; null for one cancelled. */
    val heldOn: String? get() = when (kind) {
        CANCELLED -> null
        MOVED -> toDate
        else -> date
    }

    companion object {
        const val CANCELLED = "cancelled"
        const val MOVED = "moved"
        const val EXTRA = "extra"
        val KINDS = listOf(CANCELLED, MOVED, EXTRA)

        fun newId(): String = "chg" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * Who did something and when (owner, 2026-12-12: students see who marked them and when, as a class may have several
 * teachers, and those who look after it mark too): their name as the class knows them, their email, and the moment.
 */
data class Signature(val by: String, val email: String, val at: Long) {
    companion object {
        /** [email] in [c] at [at]: their name as one of its teachers, else [myName]. */
        fun of(c: SchoolClass, email: String, myName: String, at: Long) =
            Signature(c.teachers.firstOrNull { it.email == email }?.name ?: myName.ifBlank { email }, email, at)

        /** [s] signed by [by] when its students' marks differ from [before] (null: a new day); else as it was signed. */
        fun session(s: ClassSession, before: ClassSession?, by: Signature): ClassSession =
            s.copy(marked = if (s.studentsMarks != before?.studentsMarks) by else before?.marked)

        /** [t] given by [by] when new, and its marks signed by [by] when they changed; else as it was. */
        fun test(t: ClassTest, before: ClassTest?, by: Signature): ClassTest = t.copy(
            posted = if (before == null) by else before.posted,
            marksBy = if (t.marks != before?.marks.orEmpty() && t.marks.isNotEmpty()) by else before?.marksBy)

        fun write(s: Signature?): Map<String, Any>? = s?.let { mapOf("by" to it.by, "email" to it.email, "at" to it.at) }

        /** As students see it in their own view: the name and the moment, not the email. */
        fun forStudents(s: Signature?): Map<String, Any>? = s?.let { mapOf("by" to it.by, "at" to it.at) }

        fun read(v: Any?): Signature? = (v as? Map<*, *>)?.let { m ->
            val by = m["by"] as? String ?: return null
            Signature(by, m["email"] as? String ?: "", (m["at"] as? Number)?.toLong() ?: 0L)
        }
    }
}

/** A session held on [date]: who was present (students' keys) and the participation marks given ([participation]). */
data class ClassSession(val id: String, val date: String, val topic: String = "", val present: Set<String> = emptySet(),
                        val participation: Map<String, Int> = emptyMap(),
                        /** What each student did (owner, 2026-11-17: "memorized Al-Mulk 1 to 10"), by key. */
                        val notes: Map<String, String> = emptyMap(),
                        /** The teachers present (by key), when the class keeps teachers' attendance. */
                        val teachersPresent: Set<String> = emptySet(),
                        /** Absent with a reason given (owner, 2026-12-03: "Salaam"); counted as the class's plan says. */
                        val excused: Set<String> = emptySet(),
                        /** Not counted that day at all: not in the class yet, or no longer (left unmarked in a sheet brought in). */
                        val away: Set<String> = emptySet(),
                        /** Why an excused student was away, by key, as the teacher wrote it (owner, 2026-12-03: "balive naadhevunee"). */
                        val reasons: Map<String, String> = emptyMap(),
                        /**
                         * The teachers on leave and the teachers absent (owner, 2026-12-07: "Salaam" and "Naadhey" in the
                         * teachers' sheet). A teacher in none of [teachersPresent], these two is not marked that day.
                         */
                        val teachersExcused: Set<String> = emptySet(),
                        val teachersAbsent: Set<String> = emptySet(),
                        /**
                         * A day holding only the teachers' attendance (marked or brought in where no students' day was
                         * kept): never a day of the students, so it counts for none of them.
                         */
                        val teachersOnly: Boolean = false,
                        /**
                         * Who last marked or changed the teachers' attendance, and when (owner, 2026-12-07: those who mark
                         * it see what they did, and its history). The database allows only one's own email here.
                         */
                        val teachersMarkedBy: String = "",
                        val teachersMarkedAt: Long = 0,
                        /** Who last marked or changed the students' attendance and marks, and when (owner, 2026-12-12). */
                        val marked: Signature? = null) {
    /** The students' attendance and marks of the day, to tell whether a save changed them. */
    val studentsMarks: List<Any> get() = listOf(present, excused, away, participation, notes, reasons)

    companion object {
        fun newId(): String = "ses" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * Work given to a class (owner, 2026-12-02: tutorials, exercises, assignments, class tests, exams): under [part] when
 * it counts towards the result ("" when it does not, such as a tutorial or practice), given on [date]. [how]: marked
 * ([HOW_MARKED], out of [outOf]; done outside the app, the teacher records the marks), answered in the app
 * ([HOW_IN_APP]: its [questions], marked by the app or, written answers, by the teacher in [written], by student key
 * and question), or only noted as given ([HOW_NOTED]). [given]: the students see it ([instructions], [link], due on [dueOn]) and are told. [marks]: each
 * student's mark (by key); [allowed]: students let sit it though they did not meet its rule, with the reason.
 * [released]: students see their marks; [releaseAsked]: the teacher asked for approval, when the part needs it.
 */
data class ClassTest(val id: String, val name: String, val part: String, val date: String, val outOf: Double,
                     val marks: Map<String, Double> = emptyMap(), val allowed: Map<String, String> = emptyMap(),
                     val released: Boolean = false, val releasedOn: String = "",
                     val how: String = HOW_MARKED,
                     val instructions: String = "",
                     val link: String = "",
                     val dueOn: String = "",
                     val given: Boolean = false,
                     val releaseAsked: Boolean = false,
                     val questions: List<WorkQuestion> = emptyList(),
                     val written: Map<String, Map<String, Double>> = emptyMap(),
                     /** A recitation test ([HOW_RECITATION]): how it goes, and each student's sheet by key. */
                     val recitation: RecitationRules? = null,
                     val sheets: Map<String, RecitationSheet> = emptyMap(),
                     /**
                      * Who it is for, worked out where it is read (never kept): those in the class on its day, or those who came
                      * from the class it was held in. Null: everyone (owner, 2026-12-06: a test of June counted for students
                      * who joined in October). Others' marks and zeros are not counted.
                      */
                     val sitters: Set<String>? = null,
                     /** Who gave it (put it up for the class), and when; null for work given before this was kept. */
                     val posted: Signature? = null,
                     /** Who last gave or changed its marks, and when (owner, 2026-12-12: some classes have several teachers). */
                     val marksBy: Signature? = null) {
    val marked: Boolean get() = how != HOW_NOTED
    val inApp: Boolean get() = how == HOW_IN_APP
    val recited: Boolean get() = how == HOW_RECITATION

    companion object {
        fun newId(): String = "tst" + UUID.randomUUID().toString().replace("-", "").take(10)
        const val HOW_MARKED = "marked"
        const val HOW_NOTED = "noted"
        const val HOW_IN_APP = "app"
        /** Recited to an examiner, marked on a sheet (see [RecitationRules]); only with [Feature.Recitation]. */
        const val HOW_RECITATION = "recitation"
        val HOWS = listOf(HOW_MARKED, HOW_IN_APP, HOW_RECITATION, HOW_NOTED)
    }
}

/**
 * One term of a class: its [name] ("2026", "Semester 1"), its days [from] to [to] ("" open), and the [plan] it was
 * assessed by (null while it is the class's last term: then the class's own plan, which those who look after it change).
 */
data class ClassTerm(val id: String, val name: String, val from: String, val to: String, val plan: AssessmentPlan? = null) {
    fun holds(day: String): Boolean = day.isNotEmpty() && (from.isEmpty() || day >= from) && (to.isEmpty() || day <= to)

    companion object {
        fun newId(): String = "t" + UUID.randomUUID().toString().replace("-", "").take(8)
    }
}

/**
 * A class as seen in one term: the term's plan, the students who were in the class during it, and only its sessions and
 * work, each session counting only those in the class that day. Earlier terms stay as they were assessed; nothing is
 * cleared (owner, 2026-12-03: "not clear in their entries, but looking at their back history, we should see it").
 */
/**
 * Participation given for many days at once (owner, 2026-12-05 and 2026-12-06): one mark for everyone, or each student
 * their own mark (their average so far to start from), given on each day they were present (never absent or excused
 * days), with any single day changed before saving. Pure, so it is tested.
 */
object ManyDaysParticipation {
    /** [key]'s average mark so far on the days they came and were marked, rounded; null when they have none. */
    fun average(key: String, sessions: List<ClassSession>): Int? =
        sessions.mapNotNull { s -> s.participation[key]?.takeIf { key in s.present } }.takeIf { it.isNotEmpty() }
            ?.let { kotlin.math.round(it.average()).toInt() }

    /** A day's own mark for one student, kept as "date|key". */
    fun dayKey(date: String, key: String) = "$date|$key"

    /**
     * The days changed: on each session from [from] to [to], each of [students] present gets [markOf] their key, or the
     * mark set for that day ([dayMarks]); with [keepGiven], those already marked that day keep theirs.
     */
    fun give(sessions: List<ClassSession>, students: Set<String>, from: String, to: String, keepGiven: Boolean,
             markOf: (String) -> Int, dayMarks: Map<String, Int> = emptyMap()): List<ClassSession> =
        sessions.filter { it.date in from..to }.mapNotNull { s ->
            val given = s.present.filter { k -> k in students && (!keepGiven || s.participation[k] == null) }
                .associateWith { k -> dayMarks[dayKey(s.date, k)] ?: markOf(k) }
                .filter { (k, m) -> s.participation[k] != m }
            if (given.isEmpty()) null else s.copy(participation = s.participation + given)
        }
}

object ClassTerms {
    /**
     * The academic calendar's terms [c] can take (owner, 2026-12-06: the organisation's terms, the same for every class):
     * not for a class keeping its own dates, none already among its terms (by first day), and only those beginning after
     * its last term began. Each as a class term (an open calendar term has no last day yet).
     */
    fun fromCalendar(c: SchoolClass, entries: List<CalendarEntry>): List<ClassTerm> {
        if (c.ownDates || c.finished) return emptyList()
        val lastFrom = c.terms.maxOfOrNull { it.from }.orEmpty()
        return entries.filter { it.kind == CalendarEntry.TERM && it.from.isNotEmpty() && c.terms.none { t -> t.from == it.from } && it.from > lastFrom }
            .sortedBy { it.from }
            .map { e -> ClassTerm("cal-" + e.id, e.title, e.from, if (e.open) "" else e.to) }
    }

    /** The term counted now: the one [today] falls in, else the last one begun, else the first; null without terms. */
    fun current(c: SchoolClass, today: String): ClassTerm? =
        c.terms.firstOrNull { it.holds(today) } ?: c.terms.lastOrNull { it.from.isEmpty() || it.from <= today } ?: c.terms.firstOrNull()

    /** The plan [term] is assessed by. */
    fun planOf(c: SchoolClass, term: ClassTerm?): AssessmentPlan =
        if (term == null || term.id == c.terms.lastOrNull()?.id) c.plan else term.plan ?: c.plan

    /** Whether [day] belongs to [term] (null: all terms). Days before the first term belong to it; after the last, to the last. */
    fun inTerm(c: SchoolClass, term: ClassTerm?, day: String): Boolean {
        if (term == null) return true
        if (term.holds(day)) return true
        val first = c.terms.firstOrNull(); val last = c.terms.lastOrNull()
        val inNone = c.terms.none { it.holds(day) }
        return inNone && ((term.id == first?.id && first.from.isNotEmpty() && day < first.from) ||
            (term.id == last?.id && last.to.isNotEmpty() && day > last.to))
    }

    /** The class in [term]: its plan, its students then, its sessions (each counting those in the class that day). */
    fun view(c: SchoolClass, term: ClassTerm?): SchoolClass = c.copy(plan = planOf(c, term), students = c.students.filter { p ->
        term == null || ((p.joinedOn.isEmpty() || term.to.isEmpty() || p.joinedOn <= term.to) && (p.leftOn.isEmpty() || term.from.isEmpty() || p.leftOn >= term.from))
    })

    fun sessions(c: SchoolClass, term: ClassTerm?, all: List<ClassSession>): List<ClassSession> =
        all.filter { inTerm(c, term, it.date) }.map { s ->
            val notThen = c.students.filter { !it.inClassOn(s.date) && it.key !in s.present }.map { it.key }.toSet()
            if (notThen.isEmpty()) s else s.copy(away = s.away + notThen)
        }

    fun tests(c: SchoolClass, term: ClassTerm?, all: List<ClassTest>): List<ClassTest> =
        all.filter { t -> (t.date.ifEmpty { t.dueOn }).let { it.isEmpty() || inTerm(c, term, it) } }

    /** The day before [day] ("2026-01-01" gives "2025-12-31"). */
    fun dayBefore(day: String): String = ClassCalendar.plusDays(day, -1)

    /**
     * The terms after a new one, [next], begins: the term before it ends the day before [next] begins and keeps the plan
     * it was assessed by; every earlier one keeps its own.
     */
    fun withNext(c: SchoolClass, next: ClassTerm, dayBefore: String): List<ClassTerm> =
        c.terms.mapIndexed { i, t ->
            val last = i == c.terms.lastIndex
            t.copy(to = if (last && (t.to.isEmpty() || t.to >= next.from)) dayBefore else t.to, plan = t.plan ?: c.plan)
        } + next.copy(plan = null)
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

/** One condition as a student stands now: their [value] (a percentage; null while there is nothing yet) against [min]. */
data class ConditionStanding(val source: String, val min: Int, val value: Double?) {
    val meets: Boolean get() = (value ?: 0.0) >= min
}

/**
 * What a student may sit: each condition of the part's rule as they stand now; [meets] when all are met, or they were
 * let sit it with a reason ([allowedBecause]). [sessionsToGo]: attending every session from now, how many more it takes
 * to meet the attendance condition (0: met; null: it cannot be reached any more, or there is none).
 */
data class SitStanding(val part: String, val conditions: List<ConditionStanding>, val allowedBecause: String?, val sessionsToGo: Int?) {
    val meetsAll: Boolean get() = conditions.all { it.meets }
    val meets: Boolean get() = meetsAll || allowedBecause != null
}

/** Results worked out from a class's plan: the same for the teacher's list, the report card and the student's own page. */
object ClassResults {
    /** [key]'s result from the [sessions] held and the [tests] (as the viewer may see them: released only, for a student). */
    fun of(plan: AssessmentPlan, key: String, sessions: List<ClassSession>, tests: List<ClassTest>): StudentResult {
        val (attended, held) = attendance(plan, key, sessions)
        val scores = plan.parts.associate { part -> part.id to score(plan, part, key, sessions, tests) }
        val scored = plan.parts.filter { scores[it.id] != null }
        val total = scored.sumOf { it.weight * scores[it.id]!! } / plan.totalWeight.coerceAtLeast(1)
        return StudentResult(key, attended, held, scores, total, scored.size == plan.parts.size && plan.parts.isNotEmpty(), plan.gradeOf(total))
    }

    /**
     * [key]'s sessions attended and sessions counted: a day they were away (not in the class then) is never counted; an
     * excused day counts as the plan says (attended, left out, or absent).
     */
    fun attendance(plan: AssessmentPlan, key: String, sessions: List<ClassSession>): Pair<Int, Int> {
        val counted = sessions.filter { s -> key !in s.away && !(key in s.excused && key !in s.present && plan.excused == AssessmentPlan.EXCUSED_LEFT_OUT) }
        val attended = counted.count { s -> key in s.present || (key in s.excused && plan.excused == AssessmentPlan.EXCUSED_ATTENDED) }
        return attended to counted.size
    }

    /** [key]'s participation rate: the average of their marks on the days they came and were marked, as a percentage. */
    fun participation(plan: AssessmentPlan, key: String, sessions: List<ClassSession>): Double? =
        sessions.mapNotNull { s -> s.participation[key]?.takeIf { key in s.present } }
            .takeIf { it.isNotEmpty() }?.let { marks -> marks.average() * 100.0 / plan.participationOutOf.coerceAtLeast(1) }

    /**
     * A part's score for [key], as a percentage: attendance; the average participation mark over the sessions they
     * attended and were marked in; or the average of their tests under it. A released test without a mark counts as
     * nothing (not sat); one not released yet counts only once marked.
     */
    fun score(plan: AssessmentPlan, part: AssessmentPart, key: String, sessions: List<ClassSession>, tests: List<ClassTest>): Double? =
        when (part.kind) {
            AssessmentPart.ATTENDANCE -> attendance(plan, key, sessions).let { (attended, held) -> if (held == 0) null else attended * 100.0 / held }
            AssessmentPart.PARTICIPATION -> participation(plan, key, sessions)
            else -> tests.filter { it.part == part.id && it.outOf > 0 }
                .filter { t -> t.sitters == null || key in t.sitters }
                .mapNotNull { t -> t.marks[key]?.let { it * 100.0 / t.outOf } ?: if (t.released) 0.0 else null }
                .takeIf { it.isNotEmpty() }?.average()
        }

    /**
     * Whether [key] may sit the tests of [part] now (null: the part has no rule): each condition as they stand, from the
     * [sessions] held and the [tests] as the viewer sees them; let sit with a reason ([allowed]) whatever they stand at.
     */
    fun standing(plan: AssessmentPlan, part: String, key: String, sessions: List<ClassSession>, tests: List<ClassTest> = emptyList(),
                 allowed: String? = null,
                 /** Sessions still planned before the class ends, when known: a target beyond them cannot be reached (reviewer, 2026-12-27). */
                 remaining: Int? = null): SitStanding? {
        val rule = plan.sitRules.firstOrNull { it.part == part }?.takeIf { it.conditions.isNotEmpty() } ?: return null
        val (attended, held) = attendance(plan, key, sessions)
        val conditions = rule.conditions.map { c ->
            ConditionStanding(c.source, c.min, if (c.source == SitCondition.ATTENDANCE) {
                if (held == 0) null else attended * 100.0 / held
            } else plan.parts.firstOrNull { it.id == c.source }?.let { score(plan, it, key, sessions, tests) })
        }
        val toGo = rule.conditions.filter { it.source == SitCondition.ATTENDANCE }.maxOfOrNull { it.min }?.let { sessionsToReach(attended, held, it) }
            ?.takeIf { remaining == null || it <= remaining }
        return SitStanding(part, conditions, allowed, toGo)
    }

    /**
     * The path to a rule (owner, 2026-11-17: something smart few systems do): attending every session from now, how many
     * more sessions it takes for [attended] of [held] to reach [min] percent. 0 when already there; null when it can no
     * longer be reached (a rule of 100% after a session missed).
     */
    fun sessionsToReach(attended: Int, held: Int, min: Int): Int? {
        if (held == 0 || attended * 100 >= min * held) return 0
        if (min >= 100) return null
        // (attended + n) / (held + n) >= min / 100, so n >= (min x held - 100 x attended) / (100 - min).
        val needed = min * held - 100 * attended
        return (needed + (100 - min) - 1) / (100 - min)
    }

    /**
     * Whether [key] should be told early: a condition not met yet, or attendance within [margin] points of its minimum
     * (as universities warn students before barring them from an exam). Not once let sit with a reason.
     */
    fun warns(standing: SitStanding, margin: Int = 10): Boolean = standing.allowedBecause == null && standing.conditions.any { c ->
        !c.meets || (c.source == SitCondition.ATTENDANCE && c.value != null && c.value < c.min + margin)
    }

    /** A percentage as said: "86%", or "86.5%" when it is not whole. */
    fun percent(value: Double): String {
        val rounded = (value * 10).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) "${rounded.toInt()}%" else "$rounded%"
    }

    /** A mark as said: "17" or "17.5". */
    fun mark(value: Double): String = if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()

    /**
     * A part's score as the points it gives of its [weight] (owner, 2026-12-06: "Class tests: 16 of 20 points", as set
     * in how it is assessed, not a percentage beside the weight), to one decimal place.
     */
    fun points(score: Double, weight: Int): String = mark((score * weight / 10.0).roundToInt() / 10.0)

    /** The total, out of 100, to one decimal place ("84" or "83.5"). */
    fun totalPoints(total: Double): String = mark((total * 10).roundToInt() / 10.0)

    /** [key]'s last lesson note before [before] (a session's date; "" for the latest), with its date, so the teacher starts from there. */
    fun lastNote(key: String, sessions: List<ClassSession>, before: String = ""): Pair<String, String>? =
        sessions.filter { (before.isEmpty() || it.date < before) && !it.notes[key].isNullOrBlank() }.maxByOrNull { it.date }
            ?.let { it.date to it.notes.getValue(key) }

    /** The class's results for its teacher: each student, sorted by total, highest first, then by name. */
    fun table(c: SchoolClass, sessions: List<ClassSession>, tests: List<ClassTest>): List<Pair<ClassPerson, StudentResult>> =
        c.students.map { it to of(c.plan, it.key, sessions, tests) }
            .sortedWith(compareByDescending<Pair<ClassPerson, StudentResult>> { it.second.total }.thenBy { it.first.name.lowercase() })
}
