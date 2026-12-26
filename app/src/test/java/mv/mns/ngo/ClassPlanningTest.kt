package mv.mns.ngo

import mv.mns.ngo.data.CalendarEntry
import mv.mns.ngo.data.ClassCalendar
import mv.mns.ngo.data.ClassChange
import mv.mns.ngo.data.ClassSession
import mv.mns.ngo.data.ClassSlot
import mv.mns.ngo.data.SchoolClass
import org.junit.Assert.assertEquals
import org.junit.Test

/** What a timetable comes to, and the days on it not marked yet (owner, 2026-12-05). */
class ClassPlanningTest {

    // Tuesdays and Saturdays, an hour each.
    private val c = SchoolClass("c1", "Hifz", slots = listOf(ClassSlot(2, "17:45", "18:45"), ClassSlot(6, "20:00", "21:00")),
        startsOn = "2026-11-01")

    @Test
    fun theTimetableCounted_lessBreaksAndChanges() {
        // 1 to 30 November 2026: four Tuesdays and four Saturdays.
        assertEquals(ClassCalendar.Planned(8, 480), ClassCalendar.planned(c, "2026-11-01", "2026-11-30", emptyList(), emptyList()))
        // A week's break (16 to 22 Nov: one Tuesday, one Saturday) and one class cancelled, one added.
        val breakWeek = CalendarEntry("b", "Break", "2026-11-16", "2026-11-22", CalendarEntry.NO_CLASSES)
        val changes = listOf(ClassChange("x", ClassChange.CANCELLED, "2026-11-03"), ClassChange("y", ClassChange.EXTRA, "2026-11-05", from = "17:00", to = "18:30"))
        assertEquals(ClassCalendar.Planned(6, 480 - 60 - 120 + 90), ClassCalendar.planned(c, "2026-11-01", "2026-11-30", listOf(breakWeek), changes))
        // No time, or the wrong way round: nothing.
        assertEquals(ClassCalendar.Planned(0, 0), ClassCalendar.planned(c, "2026-11-30", "2026-11-01", emptyList(), emptyList()))
    }

    @Test
    fun afterTheLastTermEnds_noClassesUntilTheNextBegins() {
        // Owner, 2026-12-06: after the year's last exams the timetable kept showing next week's classes.
        val year = c.copy(terms = listOf(mv.mns.ngo.data.ClassTerm("t1", "2026", "2026-01-01", "2026-12-13")))
        assertEquals(1, ClassCalendar.meetingsOn("2026-12-12", listOf(year), emptyList(), emptyMap()).size)
        assertEquals(0, ClassCalendar.meetingsOn("2026-12-15", listOf(year), emptyList(), emptyMap()).size)
        // The next term begun (open, no end): the classes go on.
        val next = year.copy(terms = year.terms + mv.mns.ngo.data.ClassTerm("t2", "2027", "2027-01-02", ""))
        assertEquals(1, ClassCalendar.meetingsOn("2027-01-05", listOf(next), emptyList(), emptyMap()).size)
    }

    @Test
    fun anExamPeriodSavedBeforeTheQuestion_stopsTheUsualClasses() {
        // Owner, 2026-12-06: final exams 10 to 13 December saved before build 227; the Hifz class still showed on the 13th.
        val old = mv.mns.ngo.data.CalendarSource.read("x", mapOf("title" to "Final exams", "from" to "2026-12-10", "to" to "2026-12-13", "kind" to "exams"))
        assertEquals(true, old.noClasses)
        assertEquals(0, ClassCalendar.meetingsOn("2026-12-12", listOf(c), listOf(old), emptyMap()).size)
        // Said otherwise on the entry: the classes go on (a test week inside the usual timetable).
        val kept = mv.mns.ngo.data.CalendarSource.read("y", mapOf("title" to "Tests", "from" to "2026-12-10", "to" to "2026-12-13", "kind" to "exams", "noClasses" to false))
        assertEquals(1, ClassCalendar.meetingsOn("2026-12-12", listOf(c), listOf(kept), emptyMap()).size)
    }

    @Test
    fun aClassTakesItsTermsFromTheAcademicCalendar() {
        val t1 = CalendarEntry("t1", "Term 1 2026", "2026-02-01", "2026-12-13", CalendarEntry.TERM)
        val t2 = CalendarEntry("t2", "Term 1 2027", "2027-01-02", kind = CalendarEntry.TERM, open = true)
        val other = CalendarEntry("b", "Break", "2026-06-01", "2026-06-10", CalendarEntry.NO_CLASSES)
        assertEquals(listOf("Term 1 2026" to "2026-12-13", "Term 1 2027" to ""),
            mv.mns.ngo.data.ClassTerms.fromCalendar(c, listOf(t2, other, t1)).map { it.name to it.to })
        // Already taken, or beginning before its last term: not offered; a short course keeps its own dates.
        val taken = c.copy(terms = listOf(mv.mns.ngo.data.ClassTerm("x", "Term 1 2026", "2026-02-01", "2026-12-13")))
        assertEquals(listOf("Term 1 2027"), mv.mns.ngo.data.ClassTerms.fromCalendar(taken, listOf(t1, t2)).map { it.name })
        assertEquals(emptyList<String>(), mv.mns.ngo.data.ClassTerms.fromCalendar(c.copy(ownDates = true), listOf(t1, t2)).map { it.name })
    }

    @Test
    fun homeRemindsThoseWhoRunAClassToStartItsNextTerm_neverOneWhoLearnsInIt() {
        val ended = c.copy(terms = listOf(mv.mns.ngo.data.ClassTerm("t1", "2026", "2026-01-01", "2026-12-13")), keepers = listOf("keeper@x.mv"),
            students = listOf(mv.mns.ngo.data.ClassPerson("e:s@x.mv", "Sara", email = "s@x.mv")))
        assertEquals(listOf("c1"), ClassCalendar.termsToStart(listOf(ended), "keeper@x.mv", false, "2026-12-15").map { it.id })
        assertEquals(emptyList<String>(), ClassCalendar.termsToStart(listOf(ended), "keeper@x.mv", false, "2026-12-13").map { it.id })
        assertEquals(emptyList<String>(), ClassCalendar.termsToStart(listOf(ended), "other@x.mv", false, "2026-12-15").map { it.id })
        assertEquals(listOf("c1"), ClassCalendar.termsToStart(listOf(ended), "other@x.mv", true, "2026-12-15").map { it.id })
        assertEquals(emptyList<String>(), ClassCalendar.termsToStart(listOf(ended), "s@x.mv", true, "2026-12-15").map { it.id })
        assertEquals(emptyList<String>(), ClassCalendar.termsToStart(listOf(ended.copy(finished = true)), "other@x.mv", true, "2026-12-15").map { it.id })
    }

    @Test
    fun theAcademicCalendarsTermsBreaksUntilFurtherNoticeAndExamPeriods() {
        // Owner, 2026-12-06: the organisation's terms in the calendar, the same for every class; a break until further
        // notice; an exam period without the usual classes.
        val term = CalendarEntry("t", "Term 1", "2026-02-01", "2026-12-13", CalendarEntry.TERM)
        assertEquals(1, ClassCalendar.meetingsOn("2026-12-12", listOf(c), listOf(term), emptyMap()).size)
        assertEquals(0, ClassCalendar.meetingsOn("2026-12-15", listOf(c), listOf(term), emptyMap()).size)
        // A short course keeps its own dates.
        assertEquals(1, ClassCalendar.meetingsOn("2026-12-15", listOf(c.copy(ownDates = true)), listOf(term), emptyMap()).size)
        // Until further notice: no classes from its first day, until the next term begins.
        val yearEnd = CalendarEntry("y", "Year-end break", "2026-12-14", kind = CalendarEntry.NO_CLASSES, open = true)
        assertEquals(0, ClassCalendar.meetingsOn("2027-01-05", listOf(c), listOf(yearEnd), emptyMap()).size)
        val nextTerm = CalendarEntry("t2", "Term 1 2027", "2027-01-02", "2027-12-12", CalendarEntry.TERM)
        assertEquals(1, ClassCalendar.meetingsOn("2027-01-05", listOf(c), listOf(yearEnd, term, nextTerm), emptyMap()).size)
        assertEquals(CalendarEntry.OPEN_END, yearEnd.until)
        // Exams: the usual classes stop only when the period says so.
        val exams = CalendarEntry("e", "Final exams", "2026-12-10", "2026-12-13", CalendarEntry.EXAMS, noClasses = true)
        assertEquals(0, ClassCalendar.meetingsOn("2026-12-12", listOf(c), listOf(exams), emptyMap()).size)
        assertEquals(1, ClassCalendar.meetingsOn("2026-12-12", listOf(c), listOf(exams.copy(noClasses = false)), emptyMap()).size)
        // Kept as written, read back the same.
        assertEquals(yearEnd, mv.mns.ngo.data.CalendarSource.read("y", mv.mns.ngo.data.CalendarSource.write(yearEnd)))
        assertEquals(exams, mv.mns.ngo.data.CalendarSource.read("e", mv.mns.ngo.data.CalendarSource.write(exams)))
    }

    @Test
    fun daysOnTheTimetableNotMarked_todayFirst() {
        // Saturday 5 December 2026; marked on Tuesday 1 December only.
        val sessions = listOf(ClassSession("s1", "2026-12-01"))
        assertEquals(listOf("2026-12-05", "2026-11-28", "2026-11-24"),
            ClassCalendar.unmarked(c, "2026-12-05", sessions, emptyList(), emptyList(), back = 12))
        // Not before the class began.
        assertEquals(listOf("2026-11-03"),
            ClassCalendar.unmarked(c.copy(startsOn = "2026-11-02"), "2026-11-03", emptyList(), emptyList(), emptyList(), back = 5))
    }

    @Test
    fun teachersDaysNotMarked_asTheRemindersCountThem() {
        val t = c.copy(teacherAttendance = true, teachers = listOf(mv.mns.ngo.data.ClassPerson("t:a", "Ali"), mv.mns.ngo.data.ClassPerson("t:s", "Sibghath")))
        val days = listOf(
            // Saturday 5 Dec: both marked, one on a teachers-only day of that date.
            ClassSession("s1", "2026-12-05", teachersPresent = setOf("t:a")),
            ClassSession("s2", "2026-12-05", teachersOnly = true, teachersExcused = setOf("t:s")),
            // Tuesday 1 Dec: only one marked.
            ClassSession("s3", "2026-12-01", teachersAbsent = setOf("t:a")))
        assertEquals(listOf("2026-12-01", "2026-11-28"), ClassCalendar.teachersUnmarked(t, "2026-12-05", days, emptyList(), emptyList(), back = 7))
        // Not kept for this class, or no teachers: nothing.
        assertEquals(emptyList<String>(), ClassCalendar.teachersUnmarked(t.copy(teacherAttendance = false), "2026-12-05", days, emptyList(), emptyList()))
        assertEquals(emptyList<String>(), ClassCalendar.teachersUnmarked(c.copy(teacherAttendance = true), "2026-12-05", days, emptyList(), emptyList()))
    }

    @Test
    fun attendanceIsMarkedOnlyOnDaysTheClassMeets() {
        // Tuesday 1 Dec 2026 is a class day; Wednesday 2 Dec is not; the 8th has not come yet on the 2nd.
        assertEquals(null, ClassCalendar.markingProblem(c, "2026-12-01", "2026-12-02", emptyList(), emptyList()))
        assertEquals(R.string.class_day_not_a_class, ClassCalendar.markingProblem(c, "2026-12-02", "2026-12-02", emptyList(), emptyList()))
        assertEquals(R.string.class_day_not_yet, ClassCalendar.markingProblem(c, "2026-12-08", "2026-12-02", emptyList(), emptyList()))
        // Added as an extra class first, the Wednesday can be marked; a Tuesday moved away cannot.
        val extra = listOf(ClassChange("x", ClassChange.EXTRA, "2026-12-02", from = "17:00"))
        assertEquals(null, ClassCalendar.markingProblem(c, "2026-12-02", "2026-12-02", emptyList(), extra))
        val moved = listOf(ClassChange("m", ClassChange.MOVED, "2026-12-01", toDate = "2026-12-02", from = "17:00"))
        assertEquals(R.string.class_day_not_a_class, ClassCalendar.markingProblem(c, "2026-12-01", "2026-12-02", emptyList(), moved))
        assertEquals(null, ClassCalendar.markingProblem(c, "2026-12-02", "2026-12-02", emptyList(), moved))
        // A class with no timetable yet has no days to hold to (but never a day still to come).
        val plain = SchoolClass("p", "Plain")
        assertEquals(null, ClassCalendar.markingProblem(plain, "2026-12-02", "2026-12-02", emptyList(), emptyList()))
        assertEquals(R.string.class_day_not_yet, ClassCalendar.markingProblem(plain, "2026-12-03", "2026-12-02", emptyList(), emptyList()))
    }

    @Test
    fun needsYourAttentionCountsDaysNotMarkedBeforeTodayAndRequestsWaiting() {
        // Reviewer, 2026-12-21: a dashboard of what needs the teacher; today is not counted (it can still be marked).
        val sessions = listOf(ClassSession("s1", "2026-12-01"))
        val said = mv.mns.ngo.ui.classes.attentionOf(listOf(c), mapOf(c.id to sessions), mapOf(c.id to 2), "2026-12-05", emptyList(), emptyMap())
        assertEquals(listOf("sessions" to ClassCalendar.unmarked(c, "2026-12-05", sessions, emptyList(), emptyList()).count { it < "2026-12-05" },
            "excuses" to 2), said.map { it.page to it.count })
        // A class not read yet says nothing rather than a wrong count.
        assertEquals(emptyList<Any>(), mv.mns.ngo.ui.classes.attentionOf(listOf(c), emptyMap(), emptyMap(), "2026-12-05", emptyList(), emptyMap()))
    }

    @Test
    fun classManagersFiguresCountEachPersonOnceAndTellMembersApart() {
        // Owner, 2026-12-26: one teacher in two classes is one teacher; students who left are not counted.
        val aishath = mv.mns.ngo.data.ClassPerson("m:a", "Aishath", memberId = "a")
        val one = c.copy(id = "c1", teachers = listOf(aishath), students = listOf(mv.mns.ngo.data.ClassPerson("m:s", "Sara", memberId = "s"),
            mv.mns.ngo.data.ClassPerson("n:x", "Visitor"), mv.mns.ngo.data.ClassPerson("n:l", "Left", leftOn = "2026-10-01")))
        val two = c.copy(id = "c2", teachers = listOf(aishath, mv.mns.ngo.data.ClassPerson("p:t", "Tutor", personId = "t")),
            students = listOf(mv.mns.ngo.data.ClassPerson("m:s", "Sara", memberId = "s")))
        val done = c.copy(id = "c3", finished = true, teachers = listOf(mv.mns.ngo.data.ClassPerson("n:o", "Old")))
        val f = mv.mns.ngo.data.ClassStats.of(listOf(one, two, done), emptyMap())
        assertEquals(2, f.classes)
        assertEquals(mv.mns.ngo.data.ClassStats.Count(2, 1), f.teachers)
        assertEquals(mv.mns.ngo.data.ClassStats.Count(2, 1), f.students)
    }
}
