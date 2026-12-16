package mv.mns.ngo

import mv.mns.ngo.data.AssessmentPart
import mv.mns.ngo.data.AssessmentPlan
import mv.mns.ngo.data.ClassPerson
import mv.mns.ngo.data.ClassResults
import mv.mns.ngo.data.ClassSession
import mv.mns.ngo.data.ClassTest
import mv.mns.ngo.data.WorkMarking
import mv.mns.ngo.data.WorkAnswers
import mv.mns.ngo.data.WorkQuestion
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.GradeBand
import mv.mns.ngo.data.PlanInput
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.data.SitCondition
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
        sitRules = listOf(SitRule("final", listOf(SitCondition(SitCondition.ATTENDANCE, 75)))))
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
    fun whoMaySitIsWorkedOutFromItsConditions_withExceptionsAndEarlyWarnings() {
        val aisha = ClassResults.standing(plan, "final", "a", sessions)!!
        assertTrue(aisha.meets)
        assertFalse(ClassResults.warns(aisha))
        val ibrahim = ClassResults.standing(plan, "final", "i", sessions)!!
        assertEquals(50.0, ibrahim.conditions.single().value!!, 0.001)
        assertFalse(ibrahim.meets)
        assertTrue(ClassResults.warns(ibrahim))
        // Let sit with a reason: no warning, the reason kept.
        val excused = ClassResults.standing(plan, "final", "i", sessions, allowed = "Ill, with a note")!!
        assertTrue(excused.meets)
        assertFalse(excused.meetsAll)
        assertFalse(ClassResults.warns(excused))
        // No rule for class tests.
        assertNull(ClassResults.standing(plan, "tests", "i", sessions))
    }

    @Test
    fun anyComponentCanBeACondition() {
        // Final exam: attendance at least 50% and class tests at least 50%.
        val both = plan.copy(sitRules = listOf(SitRule("final", listOf(SitCondition(SitCondition.ATTENDANCE, 50), SitCondition("tests", 50)))))
        val i = ClassResults.standing(both, "final", "i", sessions, listOf(test1, test2))!!
        assertEquals(listOf(true, false), i.conditions.map { it.meets })
        assertFalse(i.meets)
        assertTrue(ClassResults.standing(both, "final", "a", sessions, listOf(test1, test2))!!.meets)
    }

    @Test
    fun thePathToARuleIsTheSessionsStillToAttend() {
        // 2 of 4 attended, 75% needed: (2 + n) / (4 + n) >= 0.75 when n = 4.
        assertEquals(4, ClassResults.sessionsToReach(2, 4, 75))
        assertEquals(0, ClassResults.sessionsToReach(3, 4, 75))
        assertEquals(1, ClassResults.sessionsToReach(2, 3, 70))
        // A rule of 100% after one session missed can no longer be reached.
        assertNull(ClassResults.sessionsToReach(3, 4, 100))
        assertEquals(4, ClassResults.standing(plan, "final", "i", sessions)!!.sessionsToGo)
    }

    @Test
    fun theLastLessonIsFoundBeforeTheDayBeingMarked() {
        val withNotes = listOf(sessions[0].copy(notes = mapOf("a" to "Al-Mulk 1 to 10")), sessions[1].copy(notes = mapOf("a" to "Al-Mulk 11 to 20")))
        assertEquals("2026-03-08" to "Al-Mulk 11 to 20", ClassResults.lastNote("a", withNotes))
        assertEquals("2026-03-01" to "Al-Mulk 1 to 10", ClassResults.lastNote("a", withNotes, before = "2026-03-08"))
        assertNull(ClassResults.lastNote("i", withNotes))
    }

    @Test
    fun gradesAndThePlanAreTheOrganisationsOwn() {
        assertEquals("HD", AssessmentPlan(grades = listOf(GradeBand("P", 50), GradeBand("HD", 85), GradeBand("F", 0))).gradeOf(91.0))
        assertNull(PlanInput.problem(plan))
        assertEquals(R.string.class_plan_error_total, PlanInput.problem(plan.copy(parts = plan.parts.drop(1))))
        assertEquals(R.string.class_plan_error_rule, PlanInput.problem(plan.copy(sitRules = listOf(SitRule("gone", listOf(SitCondition(SitCondition.ATTENDANCE, 70)))))))
        assertEquals(R.string.class_plan_error_rule, PlanInput.problem(plan.copy(sitRules = listOf(SitRule("final", listOf(SitCondition("gone", 70)))))))
        assertEquals(R.string.class_plan_error_grades, PlanInput.problem(plan.copy(grades = listOf(GradeBand("A", 50), GradeBand("B", 50)))))
    }

    @Test
    fun aClassIsKeptAndReadBack_andAStudentSeesOnlyTheirOwn() {
        val c = SchoolClass("c1", "Arabic class 2026", teachers = listOf(ClassPerson("e:t", "Teacher", email = "t@x.mv")),
            students = listOf(ClassPerson("m:1", "Aisha", "1", "a@x.mv"), ClassPerson("n:ibrahim", "Ibrahim")), plan = plan,
            studentsSeeAttendance = false, reportsNeedApproval = true, runBy = "edu", committeeKeeps = true, keepers = listOf("k@x.mv"),
            monitors = listOf("m@x.mv"), monitorPositions = listOf("president"), teacherAttendance = true, teacherMarkers = listOf("s@x.mv"))
        // The students are kept apart (their classmates' emails are not in the class's own record): only their number is.
        assertEquals(c.copy(students = emptyList()), ClassesSource.read("c1", ClassesSource.write(c)))
        assertEquals(2, ClassesSource.read("c1", ClassesSource.write(c)).studentCount)
        assertFalse("studentEmails" in ClassesSource.write(c))
        assertEquals(listOf("t@x.mv"), ClassesSource.write(c)["teacherEmails"])
        assertEquals(listOf("a@x.mv"), ClassesSource.writeRoster(c)["studentEmails"])
        assertEquals(test1, ClassesSource.readTest("t1", ClassesSource.writeTest(test1)))
        val noted = sessions[0].copy(notes = mapOf("a" to "Al-Mulk 1 to 10"), teachersPresent = setOf("e:t"))
        assertEquals(noted, ClassesSource.readSession("s1", ClassesSource.writeSession(noted)))
        // A rule kept before conditions (attendance only) is read as an attendance condition.
        val old = ClassesSource.write(c).toMutableMap().apply {
            put("plan", (get("plan") as Map<*, *>).toMutableMap().apply { put("sitRules", listOf(mapOf("part" to "final", "minAttendance" to 70))) })
        }
        assertEquals(listOf(SitRule("final", listOf(SitCondition(SitCondition.ATTENDANCE, 70)))), ClassesSource.read("c1", old).plan.sitRules)
        // With attendance hidden, a session gives the student only their participation mark.
        assertFalse("attendance" in ClassesSource.mineOfSession(c, sessions[0], "a"))
        // A released test gives each student their own mark only.
        assertEquals(18.0, ClassesSource.mineOfTest(test1, "a")["mark"])
    }

    @Test
    fun workIsGivenWithWhatToDoAndWhenItIsDue_andMarksReachStudentsAsThePartSays() {
        // Owner, 2026-12-02: tutorials, assignments and tests given to students; marks released per kind.
        val tutorial = ClassTest("w1", "Reading practice", "", "2026-12-02", 0.0, how = ClassTest.HOW_NOTED,
            instructions = "Read pages 4 to 6", link = "https://example.org/lesson", dueOn = "2026-12-05", given = true)
        assertEquals(tutorial, ClassesSource.readTest("w1", ClassesSource.writeTest(tutorial)))
        assertFalse(tutorial.marked)
        // A test saved before work was given reads as marked and not given.
        val old = ClassesSource.writeTest(test1).filterKeys { it !in setOf("how", "given", "instructions", "link", "dueOn", "releaseAsked") }
        assertEquals(test1, ClassesSource.readTest("t1", old))
        // The student's view holds what to do and by when, the next due first.
        val later = tutorial.copy(id = "w2", name = "Essay", dueOn = "2026-12-20")
        val mine = ClassesSource.readMine(mapOf("work" to mapOf("w2" to ClassesSource.mineOfWork(later, "", "a"), "w1" to ClassesSource.mineOfWork(tutorial, "", "a"))), "a")
        assertEquals(listOf("w1", "w2"), mine.work.map { it.id })
        assertEquals("Read pages 4 to 6", mine.work.first().instructions)
        // When marks reach students is kept per part; parts needing approval are listed for the database's rules.
        val approvalPlan = plan.copy(parts = listOf(attendance, tests.copy(release = AssessmentPart.RELEASE_AT_ONCE), participation,
            final.copy(release = AssessmentPart.RELEASE_APPROVAL)))
        val c = SchoolClass("c1", "Arabic", plan = approvalPlan)
        assertEquals(approvalPlan, ClassesSource.read("c1", ClassesSource.write(c)).plan)
        assertEquals(listOf("final"), (ClassesSource.write(c)["plan"] as Map<*, *>)["approvalParts"])
    }

    @Test
    fun questionsAnsweredInTheApp_areMarkedByTheApp_writtenOnesByTheTeacher_andStudentsNeverGetTheRightAnswers() {
        // Owner, 2026-12-02 (stage 2): multiple choice, true or false, fill in the blank, written answers.
        val one = WorkQuestion("q1", WorkQuestion.ONE, "Capital of the Maldives?", listOf("Malé", "Addu"), listOf("Malé"), 2.0)
        val several = WorkQuestion("q2", WorkQuestion.SEVERAL, "Atolls in the south?", listOf("Addu", "Fuvahmulah", "Haa Alif"), listOf("Addu", "Fuvahmulah"), 2.0)
        val tf = WorkQuestion("q3", WorkQuestion.TRUE_FALSE, "Addu is an atoll.", listOf(WorkQuestion.TRUE, WorkQuestion.FALSE), listOf(WorkQuestion.TRUE), 1.0)
        val blank = WorkQuestion("q4", WorkQuestion.BLANK, "The capital is ____.", correct = listOf("Malé", "Male"), marks = 1.0)
        val essay = WorkQuestion("q5", WorkQuestion.LONG, "Write about your island.", marks = 4.0)
        val questions = listOf(one, several, tf, blank, essay)
        assertEquals(2.0, one.markOf(listOf("Malé")))
        assertEquals(0.0, one.markOf(listOf("Addu")))
        assertEquals(2.0, several.markOf(listOf("Fuvahmulah", "Addu")))
        assertEquals(0.0, several.markOf(listOf("Addu")))
        assertEquals(1.0, tf.markOf(listOf(WorkQuestion.TRUE)))
        assertEquals(1.0, blank.markOf(listOf("  male. ")))
        assertEquals(null, essay.markOf(listOf("My island is Hithadhoo")))
        assertEquals(null, WorkQuestion.problem(one))
        assertEquals(R.string.question_error_correct, WorkQuestion.problem(one.copy(correct = emptyList())))
        assertEquals(R.string.question_error_options, WorkQuestion.problem(one.copy(options = listOf("Malé"))))
        // A student's total waits for the written answer's mark, then adds it.
        val handedIn = WorkAnswers("w1", "a@x.mv", mapOf("q1" to listOf("Malé"), "q2" to listOf("Addu"), "q3" to listOf(WorkQuestion.TRUE),
            "q4" to listOf("male"), "q5" to listOf("...")), handedIn = true)
        assertEquals(null, WorkMarking.total(questions, handedIn, emptyMap()))
        assertEquals(7.5, WorkMarking.total(questions, handedIn, mapOf("q5" to 3.5))!!, 0.001)
        assertEquals(null, WorkMarking.total(questions, handedIn.copy(handedIn = false), mapOf("q5" to 3.5)))
        assertEquals(10.0, WorkMarking.outOf(questions), 0.001)
        // Kept and read back; the students' copy has no right answers.
        val work = ClassTest("w1", "Geography quiz", "tests", "2026-12-02", 10.0, how = ClassTest.HOW_IN_APP, given = true,
            questions = questions, written = mapOf("a" to mapOf("q5" to 3.5)))
        assertEquals(work, ClassesSource.readTest("w1", ClassesSource.writeTest(work)))
        val mine = ClassesSource.readMine(mapOf("work" to mapOf("w1" to ClassesSource.mineOfWork(work, "Class tests", "a"))), "a")
        assertEquals(questions.map { it.text }, mine.work.single().questions.map { it.text })
        assert(mine.work.single().questions.all { it.correct.isEmpty() })
        assertEquals(handedIn, ClassesSource.readAnswers(mapOf("work" to "w1", "email" to "a@x.mv", "answers" to handedIn.answers,
            "handedIn" to true, "handedInOn" to "")))
    }

    @Test
    fun attendanceKeptElsewhere_namesMatchedAndMarksGivenTheirMeaning_beforeAnythingComesIn() {
        // Owner, 2026-12-03: a form's sheet, names spelt by hand, marks in Dhivehi, a student who left.
        val im = mv.mns.ngo.data.ClassAttendanceImport
        val students = listOf(ClassPerson("a", "Aminath Ali"), ClassPerson("b", "Hassan Ibrahim"), ClassPerson("c", "Mariyam Saeed"))
        val register = listOf(listOf("Names of students", "01/11/2026", "2026-11-03", "2026-11-05", "2026-11-05"),
            listOf("Aiminath ali", "Haaziru", "Salaam", "Naadhey", "Haaziru"),
            listOf("hassan  ibrahim", "P", "Naadhey", "", ""),
            listOf("Someone Else", "Haaziru", "Haaziru", "Haaziru", "Haaziru"))
        val sheet = im.read(register)
        // The later of two columns for one day is kept (a correction).
        assertEquals(listOf("2026-11-01", "2026-11-03", "2026-11-05"), sheet.days.map { it.date })
        assertEquals(listOf("Aiminath ali", "hassan  ibrahim", "Someone Else"), sheet.names)
        // The same name at once, a close spelling too; a name like nobody's is left to be chosen.
        val guessed = im.guess(sheet.names, students)
        assertEquals("a", guessed["Aiminath ali"]); assertEquals("b", guessed["hassan  ibrahim"]); assertEquals(null, guessed["Someone Else"])
        assertEquals("Mariyam Saeed", im.closest("Mariyam Saeedh", students).first().name)
        // Usual marks known; others (in any language) chosen; an empty cell starts as absent.
        assertEquals(im.PRESENT, im.known("P")); assertEquals(null, im.known("Haaziru")); assertEquals(im.ABSENT, im.known(im.EMPTY))
        val who = mapOf("aiminath ali" to "a", "hassan ibrahim" to "b", "someone else" to "")
        val meaning = mapOf("haaziru" to im.PRESENT, "naadhey" to im.ABSENT, "salaam" to im.EXCUSED, "p" to im.PRESENT, im.EMPTY to im.AWAY)
        var n = 0
        val check = im.build(sheet, students, who, meaning, listOf(ClassSession("kept", "2026-11-01"))) { "s${n++}" }
        assertEquals(listOf("2026-11-01"), check.existingDays)
        assertEquals(listOf("Mariyam Saeed"), check.notInSheet)
        val (d3, d5) = check.ready.map { it.session }
        assertEquals(emptySet<String>(), d3.present); assertEquals(setOf("a"), d3.excused); assertEquals(setOf("c"), d3.away)
        assertEquals(setOf("a"), d5.present); assertEquals(setOf("b", "c"), d5.away)
        // Brought in again after Mariyam was added (on 2026-11-04): only her marks on the kept day are added.
        val withLate = students.map { if (it.key == "c") it.copy(joinedOn = "2026-11-04") else it }
        val again = im.build(im.read(register + listOf(listOf("Mariyam Saeed", "Haaziru", "", "", ""))), withLate,
            who + ("mariyam saeed" to "c"), meaning, listOf(ClassSession("kept", "2026-11-01", present = setOf("a"), away = setOf("c")))) { "t${n++}" }
        assertEquals(1, again.marksFilled)
        assertEquals(setOf("a", "c"), again.filled.single().present); assertEquals(emptySet<String>(), again.filled.single().away)
        assertEquals(mapOf("c" to "2026-11-01"), again.joinedBack)
        // Two names for one student are caught.
        assertEquals(listOf("Aminath Ali" to listOf("Aiminath ali", "hassan  ibrahim")),
            im.chosenTwice(mapOf("aiminath ali" to "a", "hassan ibrahim" to "a"), sheet.names, students))
        // A list: those named present, the others absent.
        val list = im.read(listOf(listOf("Date", "Topic", "Present", "Notes"), listOf("2026-11-07", "Surah Al-Mulk", "Aminath Ali; Hassan Ibrahim", "Revision"),
            listOf("not a day", "", "", "")))
        assertEquals(listOf(R.string.class_import_bad_date), list.problems.map { it.message })
        val l = im.build(list, students, im.guess(list.names, students).mapValues { it.value.orEmpty() }.mapKeys { im.simple(it.key) }, emptyMap(), emptyList()) { "x" }
        assertEquals("Surah Al-Mulk. Revision", l.ready.single().session.topic)
        assertEquals(setOf("a", "b"), l.ready.single().session.present)
        assertEquals(true, im.read(listOf(listOf("Something"))).notReadable)
    }

    @Test
    fun aTeachersSheetOfPairs_numbersAreParticipation_reasonsKept_andKeptDaysOnlyFilledIn() {
        // Owner, 2026-12-03: the Arabic teacher's sheet: each day two columns, the date over the names; 3, 2 or 1 for how
        // well they took part, 0 absent, a reason when excused; a name copied twice on a day; 33 written for 3.
        val im = mv.mns.ngo.data.ClassAttendanceImport
        val students = listOf(ClassPerson("a", "Aminath Ali"), ClassPerson("h", "Ahmed Haleem"), ClassPerson("z", "Zurwath Moosa"))
        val table = listOf(listOf("46047", "", "46054", "", "46061", ""),
            listOf("class 1", "", "class 2", "", "class 3", ""),
            listOf("ahmed haleem", "0", "ahmed haleem", "3", "ahmed haleem", "balive naadhevunee "),
            listOf("ayminath Ali ", "3", "ayminath Ali ", "2", "zurwath moosa", "33"),
            listOf("zurwath moosa", "3", "zurwath moosa", "", "", ""),
            listOf("", "", "zurwath moosa", "3", "", ""))
        val sheet = im.read(table)
        assertFalse(sheet.notReadable)
        assertEquals(listOf("2026-01-25", "2026-02-01", "2026-02-08"), sheet.days.map { it.date })
        assertEquals("class 1", sheet.days.first().topic)
        assertTrue(sheet.markNumbers)
        val who = mapOf("ahmed haleem" to "h", "ayminath ali" to "a", "zurwath moosa" to "z")
        val meaning = mapOf("balive naadhevunee" to im.EXCUSED)
        var n = 0
        val check = im.build(sheet, students, who, meaning, emptyList(), numbers = true, outOf = 3) { "s${n++}" }
        val (d1, d2, d3) = check.ready.map { it.session }
        assertEquals(setOf("a", "z"), d1.present); assertEquals(mapOf("a" to 3, "z" to 3), d1.participation)
        // The copy left empty is not counted: Zurwath came on the second day too.
        assertEquals(setOf("h", "a", "z"), d2.present); assertEquals(mapOf("h" to 3, "a" to 2, "z" to 3), d2.participation)
        // Excused with the reason as written; Aminath not on the day: not counted; 33 is too high: present, no mark.
        assertEquals(setOf("h"), d3.excused); assertEquals(mapOf("h" to "balive naadhevunee"), d3.reasons)
        assertEquals(setOf("a"), d3.away); assertEquals(setOf("z"), d3.present); assertEquals(emptyMap<String, Int>(), d3.participation)
        assertEquals(listOf(mv.mns.ngo.data.ClassAttendanceImport.TooHigh("2026-02-08", "zurwath moosa", 33)), check.tooHigh)
        // Brought in over days already kept (attendance from a form): marks and reasons are added, nothing else changes,
        // and where the sheet differs it is said; it changes only when chosen.
        val kept = listOf(ClassSession("k1", "2026-01-25", present = setOf("a", "z")),
            ClassSession("k2", "2026-02-01", present = setOf("h", "a")),
            ClassSession("k3", "2026-02-08", present = setOf("z"), excused = setOf("h"), away = setOf("a")))
        val over = im.build(sheet, students, who, meaning, kept, numbers = true, outOf = 3) { "o${n++}" }
        assertEquals(emptyList<Any>(), over.ready)
        assertEquals(4, over.participationAdded); assertEquals(1, over.reasonsAdded)
        assertEquals(listOf(mv.mns.ngo.data.ClassAttendanceImport.Difference("2026-02-01", "z", im.ABSENT, im.PRESENT, null, 3)), over.differences)
        val k2 = over.filled.first { it.id == "k2" }
        assertEquals(setOf("h", "a"), k2.present); assertEquals(mapOf("h" to 3, "a" to 2), k2.participation)
        assertEquals(mapOf("h" to "balive naadhevunee"), over.filled.first { it.id == "k3" }.reasons)
        val changed = im.build(sheet, students, who, meaning, kept, numbers = true, outOf = 3, change = true) { "c${n++}" }
        assertEquals(setOf("h", "a", "z"), changed.filled.first { it.id == "k2" }.present)
        assertEquals(3, changed.filled.first { it.id == "k2" }.participation["z"])
        // A register's dates are side by side: never read as pairs.
        assertTrue(im.read(listOf(listOf("", "2026-01-25", "2026-02-01"), listOf("Aminath", "P", "A"))).notReadable)
    }

    @Test
    fun theWeeklyTimesAndReasonsAreKept_andAStudentSeesTheirDaysWithTheirMarks() {
        val c = SchoolClass("c1", "Arabic", slots = listOf(mv.mns.ngo.data.ClassSlot(7, "20:00", "21:00", "Online"),
            mv.mns.ngo.data.ClassSlot(2, "20:00", "21:00")))
        assertEquals(listOf(2, 7), ClassesSource.read("c1", ClassesSource.write(c)).slots.map { it.day })
        val s = ClassSession("s1", "2026-03-01", present = setOf("a"), participation = mapOf("a" to 3), excused = setOf("b"),
            reasons = mapOf("b" to "Sick", "a" to "never kept for one present"))
        assertEquals(mapOf("b" to "Sick"), ClassesSource.readSession("s1", ClassesSource.writeSession(s)).reasons)
        val shown = SchoolClass("c1", "Arabic", studentsSeeAttendance = true)
        fun mineOf(key: String, cls: SchoolClass) = ClassesSource.mineOfSession(cls, s, key).mapValues { (_, v) ->
            (v as Map<*, *>).filterValues { it !is com.google.firebase.firestore.FieldValue } }
        val b = ClassesSource.readMine(mineOf("b", shown), "b").sessions.single()
        assertEquals(setOf("b"), b.excused); assertEquals("Sick", b.reasons["b"])
        // Where attendance is hidden, their marks still come with their days.
        val a = ClassesSource.readMine(mineOf("a", shown.copy(studentsSeeAttendance = false)), "a").sessions.single()
        assertEquals("2026-03-01", a.date); assertEquals(3, a.participation["a"])
    }

    @Test
    fun whoMarkedAndWhoGaveWork_withWhen_reachTheStudent() {
        // Owner, 2026-12-12: a class may have several teachers, and those who look after it mark too.
        val c = SchoolClass("c1", "Arabic", studentsSeeAttendance = true, teachers = listOf(ClassPerson("t:a", "Ali Amjad", email = "ali@x.mv")))
        val ali = mv.mns.ngo.data.Signature.of(c, "ali@x.mv", "ali", 1000L)
        assertEquals("Ali Amjad", ali.by)
        val manager = mv.mns.ngo.data.Signature.of(c, "naanu@x.mv", "Naanu", 2000L)
        assertEquals("Naanu", manager.by)
        // A day: signed when its students' marks change, kept as it was when only its topic changes.
        val day = mv.mns.ngo.data.Signature.session(ClassSession("s1", "2026-12-12", present = setOf("a"), participation = mapOf("a" to 4)), null, ali)
        assertEquals(ali, day.marked)
        assertEquals(ali, mv.mns.ngo.data.Signature.session(day.copy(topic = "Lesson 3"), day, manager).marked)
        assertEquals(manager, mv.mns.ngo.data.Signature.session(day.copy(participation = mapOf("a" to 5)), day, manager).marked)
        assertEquals(ali, ClassesSource.readSession("s1", ClassesSource.writeSession(day)).marked)
        // A test: given when new; its marks signed when they change.
        val given = mv.mns.ngo.data.Signature.test(ClassTest("t1", "Class test 1", "p1", "2026-12-12", 100.0), null, ali)
        assertEquals(ali, given.posted); assertNull(given.marksBy)
        val marked = mv.mns.ngo.data.Signature.test(given.copy(marks = mapOf("a" to 85.0), released = true), given, manager)
        assertEquals(ali, marked.posted); assertEquals(manager, marked.marksBy)
        assertEquals(marked.marksBy, ClassesSource.readTest("t1", ClassesSource.writeTest(marked)).marksBy)
        // In the student's own view: the name and the moment, never the email.
        val view = ClassesSource.mineOfSession(c, day, "a").mapValues { (_, v) -> (v as Map<*, *>).filterValues { it !is com.google.firebase.firestore.FieldValue } } +
            mapOf("marks" to mapOf("t1" to ClassesSource.mineOfTest(marked, "a")), "work" to mapOf("t1" to ClassesSource.mineOfWork(marked.copy(given = true), "Class tests", "a")))
        val mine = ClassesSource.readMine(view, "a")
        assertEquals(mv.mns.ngo.data.Signature("Ali Amjad", "", 1000L), mine.sessions.single().marked)
        assertEquals(mv.mns.ngo.data.Signature("Naanu", "", 2000L), mine.tests.single().marksBy)
        assertEquals(mv.mns.ngo.data.Signature("Ali Amjad", "", 1000L), mine.work.single().posted)
        assertFalse(view.toString().contains("@x.mv"))
    }

    @Test
    fun terms_countOnlyTheTermShown_keepTheirOwnPlan_andStudentsOnlyWhileInTheClass() {
        // Owner, 2026-12-03: a class going on since 2017; this year's attendance counted on its own, history kept.
        val t1 = mv.mns.ngo.data.ClassTerm("t1", "2026", "2026-01-01", "2026-12-31")
        val planNow = AssessmentPlan(excused = AssessmentPlan.EXCUSED_ATTENDED)
        val c = SchoolClass("c", "Hifz", plan = planNow, terms = listOf(t1),
            students = listOf(ClassPerson("a", "Aminath"), ClassPerson("b", "Hassan", leftOn = "2026-06-30"), ClassPerson("n", "New", joinedOn = "2027-01-10")))
        val terms = mv.mns.ngo.data.ClassTerms
        assertEquals("t1", terms.current(c, "2026-05-01")?.id)
        // The next term: the one before ends the day before and keeps the plan it was assessed by.
        val next = terms.withNext(c, mv.mns.ngo.data.ClassTerm("t2", "2027", "2027-01-01", ""), terms.dayBefore("2027-01-01"))
        assertEquals("2026-12-31", next[0].to); assertEquals(planNow, next[0].plan); assertEquals(null, next[1].plan)
        val c2 = c.copy(terms = next, plan = AssessmentPlan())
        assertEquals(planNow, terms.planOf(c2, next[0])); assertEquals(AssessmentPlan(), terms.planOf(c2, next[1]))
        assertEquals("t2", terms.current(c2, "2027-03-01")?.id)
        val sessions = listOf(ClassSession("s1", "2026-03-01", present = setOf("a")), ClassSession("s2", "2026-09-01", present = setOf("a")),
            ClassSession("s3", "2027-02-01", present = setOf("n")), ClassSession("s0", "2025-12-01", present = setOf("a")))
        // Days before the first term count in it; each term only its own.
        assertEquals(listOf("s1", "s2", "s0"), terms.sessions(c2, next[0], sessions).map { it.id })
        assertEquals(listOf("s3"), terms.sessions(c2, next[1], sessions).map { it.id })
        // Hassan left in June: not counted in September; the new student only from when they joined.
        val first = terms.sessions(c2, next[0], sessions)
        assertEquals(0 to 1, ClassResults.attendance(planNow, "b", first.filter { it.id != "s0" }))
        assertEquals(listOf("Aminath", "Hassan"), terms.view(c2, next[0]).students.map { it.name })
        assertEquals(listOf("Aminath", "New"), terms.view(c2, next[1]).students.map { it.name })
        assertEquals("2025-12-31", terms.dayBefore("2026-01-01"))
    }

    @Test
    fun excusedDays_countAsTheClassDecides_andDaysAwayAreNeverCounted() {
        val sessions = listOf(ClassSession("1", "2026-11-01", present = setOf("a")), ClassSession("2", "2026-11-02", excused = setOf("a")),
            ClassSession("3", "2026-11-03", away = setOf("a")), ClassSession("4", "2026-11-04"))
        fun plan(way: String) = mv.mns.ngo.data.AssessmentPlan(excused = way)
        assertEquals(2 to 3, ClassResults.attendance(plan(mv.mns.ngo.data.AssessmentPlan.EXCUSED_ATTENDED), "a", sessions))
        assertEquals(1 to 2, ClassResults.attendance(plan(mv.mns.ngo.data.AssessmentPlan.EXCUSED_LEFT_OUT), "a", sessions))
        assertEquals(1 to 3, ClassResults.attendance(plan(mv.mns.ngo.data.AssessmentPlan.EXCUSED_ABSENT), "a", sessions))
        // Kept and read back, and in the student's own view.
        val s = sessions[1]
        assertEquals(s, ClassesSource.readSession("2", ClassesSource.writeSession(s)))
    }

    @Test
    fun recitationTests_giveQuestionsByWhatWasMemorised_withTimeAndMistakesTakenOffATotal() {
        // Owner, 2026-12-03 (a Hifz class): 4 questions for every 5 juz, 2 minutes a question carried forward, out of 100.
        val jali = mv.mns.ngo.data.MistakeKind("k1", "Lahn jali", 2.0)
        val khafi = mv.mns.ngo.data.MistakeKind("k2", "Lahn khafi", 0.5)
        val rules = mv.mns.ngo.data.RecitationRules("Juz", 30, "Page", 20, blockSize = 5, perBlock = 4,
            timer = mv.mns.ngo.data.RecitationRules.TIMER_CARRY, minutes = 2.0, total = 100.0, mistakes = listOf(jali, khafi))
        val three = mv.mns.ngo.data.Memorised(1, 3)
        val seven = mv.mns.ngo.data.Memorised(1, 7)
        val eleven = mv.mns.ngo.data.Memorised(30, 20) // memorised from the last juz
        assertEquals(4, rules.questionCount(three))
        assertEquals(8, rules.questionCount(seven))
        assertEquals(12, rules.questionCount(eleven))
        assertEquals(16.0, rules.minutesFor(seven)!!, 0.001)
        // Every way of giving questions: how many numbers the student picks.
        assertEquals(0, rules.numbersToPick(seven))
        assertEquals(1, rules.copy(drawing = mv.mns.ngo.data.RecitationRules.DRAW_ONE_NUMBER).numbersToPick(seven))
        assertEquals(2, rules.copy(drawing = mv.mns.ngo.data.RecitationRules.DRAW_NUMBER_PER_BLOCK).numbersToPick(seven))
        assertEquals(8, rules.copy(drawing = mv.mns.ngo.data.RecitationRules.DRAW_NUMBER_PER_QUESTION).numbersToPick(seven))
        // Drawn inside what was memorised, never the same place twice; the same numbers always give the same questions.
        val perBlock = rules.copy(drawing = mv.mns.ngo.data.RecitationRules.DRAW_NUMBER_PER_BLOCK)
        val q = perBlock.draw(seven, "t1", "a", listOf(3, 17), 0)
        assertEquals(8, q.size)
        assert(q.all { it.part in 1..7 && it.place in 1..20 }) { q }
        assert(q.take(4).all { it.part in 1..5 } && q.drop(4).all { it.part in 6..7 }) { q }
        assertEquals(q.size, q.map { it.part to it.place }.distinct().size)
        assertEquals(q, perBlock.draw(seven, "t1", "a", listOf(3, 17), 0))
        assert(rules.draw(eleven, "t1", "a", emptyList(), 42).all { it.part in 20..30 })
        // Every block gets its questions, however they are given: never all from the first five parts.
        val ten = mv.mns.ngo.data.Memorised(1, 10)
        listOf(rules.draw(ten, "t1", "a", emptyList(), 42),
            rules.copy(drawing = mv.mns.ngo.data.RecitationRules.DRAW_ONE_NUMBER).draw(ten, "t1", "a", listOf(9), 0)).forEach { drawn ->
            assertEquals(4, drawn.count { it.part in 1..5 })
            assertEquals(4, drawn.count { it.part in 6..10 })
        }
        // The mark: the total less what the mistakes take off, never below 0.
        val sheet = mv.mns.ngo.data.RecitationSheet(seven, questions = listOf(mv.mns.ngo.data.RecitationQuestion(2, 5, mistakes = mapOf("k1" to 3, "k2" to 2)),
            mv.mns.ngo.data.RecitationQuestion(6, 1, mistakes = mapOf("k2" to 1))), finished = true, startedAt = 1_765_000_000_000, current = 1, currentAt = 1_765_000_120_000)
        assertEquals(92.5, sheet.mark(rules), 0.001)
        assertEquals(0.0, sheet.mark(rules.copy(total = 5.0)), 0.001)
        // Kept and read back as they were; ranges as written in sheets.
        assertEquals(rules, mv.mns.ngo.data.RecitationRules.read(mv.mns.ngo.data.RecitationRules.write(rules)))
        assertEquals(sheet, mv.mns.ngo.data.RecitationSheet.read(mv.mns.ngo.data.RecitationSheet.write(sheet)))
        assertEquals(seven, mv.mns.ngo.data.Memorised.read("1 to 7"))
        assertEquals(mv.mns.ngo.data.Memorised(26, 30), mv.mns.ngo.data.Memorised.read("26–30"))
        val students = listOf(ClassPerson("a", "Aminath Ali"), ClassPerson("b", "Hassan Ibrahim"))
        val (ranges, notFound) = mv.mns.ngo.ui.classes.RecitationImport.read(listOf(listOf("Name", "Memorised"), listOf("aminath ali", "1-7"),
            listOf("Someone", "1-3")), students)
        assertEquals(mapOf("a" to seven), ranges)
        assertEquals(listOf("Someone"), notFound)
        val work = ClassTest("r1", "Final", "final", "2026-12-10", 100.0, how = ClassTest.HOW_RECITATION, recitation = rules, sheets = mapOf("a" to sheet))
        assertEquals(work, ClassesSource.readTest("r1", ClassesSource.writeTest(work)))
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

    @Test
    fun theCalendar_meetingsByTheWeeklyTimes_noClassesOnHolidays_andWhatIsComingUp() {
        // Owner, 2026-12-03: a timetable and an academic calendar, so students can follow their classes and test days.
        val cal = mv.mns.ngo.data.ClassCalendar
        assertEquals(7, cal.weekday("2026-12-06")); assertEquals(1, cal.weekday("2026-12-07"))
        assertEquals("2027-01-01", cal.plusDays("2026-12-31", 1)); assertEquals("2026-02-28", mv.mns.ngo.data.ClassTerms.dayBefore("2026-03-01"))
        val arabic = SchoolClass("ar", "Arabic", startsOn = "2026-01-01", slots = listOf(mv.mns.ngo.data.ClassSlot(7, "20:00", "21:00", "Online"),
            mv.mns.ngo.data.ClassSlot(2, "20:00", "21:00")), terms = listOf(mv.mns.ngo.data.ClassTerm("t2", "2027", "2027-01-03", "")))
        val hifz = SchoolClass("hf", "Hifz", slots = listOf(mv.mns.ngo.data.ClassSlot(7, "16:00")))
        val ended = SchoolClass("old", "Old class", finished = true, slots = listOf(mv.mns.ngo.data.ClassSlot(7, "10:00")))
        val holiday = mv.mns.ngo.data.CalendarEntry("e1", "Break", "2026-12-06", kind = mv.mns.ngo.data.CalendarEntry.NO_CLASSES, classes = listOf("ar"))
        val week = cal.days("2026-12-06", 7, listOf(arabic, hifz, ended), listOf(holiday))
        // Sunday: the break is for Arabic only, so Hifz meets; a finished class never does.
        assertEquals(listOf("Hifz"), week[0].meetings.map { it.cls.name }); assertEquals(listOf("Break"), week[0].entries.map { it.title })
        assertEquals(listOf("Arabic"), week[2].meetings.map { it.cls.name })
        assertEquals(listOf(listOf(arabic.slots[1]), listOf(hifz.slots[0], arabic.slots[0])), cal.week(listOf(arabic, hifz, ended)).values.map { l -> l.map { it.slot } })
        // Coming up: a break already begun first, then tests and work due, and the next term, soonest first.
        val exams = mv.mns.ngo.data.CalendarEntry("e2", "Mid-year exams", "2026-12-20", "2026-12-24", mv.mns.ngo.data.CalendarEntry.EXAMS)
        val other = mv.mns.ngo.data.CalendarEntry("e3", "Not ours", "2026-12-10", classes = listOf("someone-elses"))
        val soon = cal.upcoming("2026-12-07", listOf(arabic, hifz), listOf(holiday.copy(to = "2026-12-08"), exams, other),
            listOf(mv.mns.ngo.data.ClassCalendar.Dated("ar", "Class test 2", "2026-12-13", ""), mv.mns.ngo.data.ClassCalendar.Dated("ar", "Homework", "2026-12-01", "2026-12-09"),
                mv.mns.ngo.data.ClassCalendar.Dated("ar", "Past test", "2026-11-01", "")))
        assertEquals(listOf("Break", "Homework", "Class test 2", "Mid-year exams", "2027"), soon.map { it.title })
        assertEquals(listOf(mv.mns.ngo.data.CalendarEntry.NO_CLASSES, cal.DUE, cal.TEST, mv.mns.ngo.data.CalendarEntry.EXAMS, cal.TERM_STARTS), soon.map { it.kind })
        // Kept and read back; one day kept without an end.
        assertEquals(exams, mv.mns.ngo.data.CalendarSource.read("e2", mv.mns.ngo.data.CalendarSource.write(exams)))
        assertEquals("", mv.mns.ngo.data.CalendarSource.write(holiday.copy(to = "2026-12-06"))["to"])
    }

    @Test
    fun aDayChanged_followsInTheCalendar_theNextClass_andWhatIsOnNow_andIsCounted() {
        // Owner, 2026-12-03: a teacher cancels a day and takes it another; students know the next class and join it.
        val cal = mv.mns.ngo.data.ClassCalendar
        val ar = SchoolClass("ar", "Arabic", onlineLink = "https://meet.google.com/abc",
            slots = listOf(mv.mns.ngo.data.ClassSlot(2, "17:45", "18:45", online = true)), leastHours = 10)
        val cancelled = mv.mns.ngo.data.ClassChange("c1", mv.mns.ngo.data.ClassChange.CANCELLED, "2026-12-08", reason = "Study break", by = "Aishath")
        val moved = mv.mns.ngo.data.ClassChange("c2", mv.mns.ngo.data.ClassChange.MOVED, "2026-12-15", "2026-12-17", "16:00", "17:00", place = "Hall", by = "Aishath")
        val extra = mv.mns.ngo.data.ClassChange("c3", mv.mns.ngo.data.ClassChange.EXTRA, "2026-12-19", from = "09:00", to = "10:00", online = true,
            link = "https://zoom.us/j/1", by = "Hassan")
        val changes = mapOf("ar" to listOf(cancelled, moved, extra))
        // Tuesday 8th: cancelled; Tuesday 15th: moved to Thursday 17th, in the hall; Saturday 19th: extra, by its own link.
        assertEquals(emptyList<String>(), cal.meetingsOn("2026-12-08", listOf(ar), emptyList(), changes).map { it.cls.id })
        assertEquals(emptyList<String>(), cal.meetingsOn("2026-12-15", listOf(ar), emptyList(), changes).map { it.cls.id })
        val thu = cal.meetingsOn("2026-12-17", listOf(ar), emptyList(), changes).single()
        assertEquals("16:00", thu.slot.from); assertEquals(null, thu.joinLink); assertEquals(moved, thu.change)
        assertEquals("https://zoom.us/j/1", cal.meetingsOn("2026-12-19", listOf(ar), emptyList(), changes).single().joinLink)
        assertEquals("https://meet.google.com/abc", cal.meetingsOn("2026-12-22", listOf(ar), emptyList(), changes).single().joinLink)
        // The next class from Monday 7th is the moved one; on the day itself, until it ends.
        assertEquals("2026-12-17", cal.next("2026-12-07", "10:00", listOf(ar), emptyList(), changes)["ar"]?.date)
        assertEquals("2026-12-17", cal.next("2026-12-17", "16:30", listOf(ar), emptyList(), changes)["ar"]?.date)
        assertEquals("2026-12-19", cal.next("2026-12-17", "17:00", listOf(ar), emptyList(), changes)["ar"]?.date)
        assertEquals(listOf("ar"), cal.onNow("2026-12-17", "16:30", listOf(ar), emptyList(), changes).map { it.cls.id })
        assertEquals(emptyList<String>(), cal.onNow("2026-12-17", "17:00", listOf(ar), emptyList(), changes).map { it.cls.id })
        // Counted, and by whom; hours held from the day's time (a session on a day with no time is said apart).
        val counted = cal.changed(changes.getValue("ar"))
        assertEquals(Triple(1, 1, 1), Triple(counted.cancelled, counted.moved, counted.extra))
        assertEquals(Triple(1, 1, 0), counted.byWho["Aishath"])
        val held = listOf(ClassSession("s1", "2026-12-01"), ClassSession("s2", "2026-12-17"), ClassSession("s3", "2026-12-18"))
        assertEquals(2.0 to 2, cal.hoursHeld(ar, held, changes.getValue("ar")))
        // Coming up says each change once, soonest first.
        assertEquals(listOf("c1", "c2", "c3"), cal.upcoming("2026-12-07", listOf(ar), emptyList(), emptyList(), changes).mapNotNull { it.change?.id })
        // Kept and read back.
        assertEquals(moved, ClassesSource.readChange("c2", ClassesSource.writeChange(moved)))
        assertEquals(ar.copy(students = emptyList()).slots, ClassesSource.read("ar", ClassesSource.write(ar)).slots)
        assertEquals("https://meet.google.com/abc", ClassesSource.read("ar", ClassesSource.write(ar)).onlineLink)
    }

    @Test
    fun places_fromTheLeastTotal_equalTotalsAsTheClassChooses_andLotsKept() {
        // Owner, 2026-12-03: first, second, third; equal totals shared, decided by a part, or drawn by lots.
        val pl = mv.mns.ngo.data.ClassPlaces
        fun e(id: String, total: Double, exam: Double = 0.0) = mv.mns.ngo.data.ClassPlaces.Entry(id, id, "Hifz", total, mapOf("final" to exam))
        val all = listOf(e("a", 92.0, 80.0), e("b", 88.004, 70.0), e("c", 88.0, 90.0), e("d", 75.0), e("f", 60.0))
        fun rule(ties: String, least: Int = 0) = mv.mns.ngo.data.PlacesRule(3, if (least > 0) List(3) { least } else emptyList(), ties, "final")
        // Shared: two second, then the next is fourth, past three places.
        val shared = pl.of(rule(mv.mns.ngo.data.PlacesRule.SHARED), all, emptyList())
        assertEquals(listOf(1 to listOf("a"), 2 to listOf("b", "c")), shared.places.map { it.place to it.entries.map { x -> x.id } })
        // A part decides: the final exam puts c before b.
        val byPart = pl.of(rule(mv.mns.ngo.data.PlacesRule.PART), all, emptyList())
        assertEquals(listOf(1 to "a", 2 to "c", 3 to "b"), byPart.places.map { it.place to it.entries.single().id })
        // A draw waits until lots are drawn, then follows them.
        val waiting = pl.of(rule(mv.mns.ngo.data.PlacesRule.DRAW), all, emptyList())
        assertEquals(listOf(2), waiting.waiting.map { it.place })
        val drawn = mv.mns.ngo.data.PlacesDraw("d1", listOf("c", "b"), listOf("c", "b"), "owner", "2026-12-20")
        val done = pl.of(rule(mv.mns.ngo.data.PlacesRule.DRAW), all, listOf(drawn))
        assertEquals(emptyList<Any>(), done.waiting)
        assertEquals(listOf(1 to "a", 2 to "c", 3 to "b"), done.places.map { it.place to it.entries.single().id })
        assertEquals(drawn, done.places[1].drawn)
        // The least total: nobody below it gets a place, even the highest.
        assertEquals(listOf("a"), pl.of(rule(mv.mns.ngo.data.PlacesRule.SHARED, least = 90), all, emptyList()).places.flatMap { it.entries.map { x -> x.id } })
        // No places given: none.
        assertEquals(emptyList<Any>(), pl.of(mv.mns.ngo.data.PlacesRule(), all, emptyList()).places)
        // Lots are a fair order of everyone tied.
        assertEquals(setOf("b", "c"), pl.draw(listOf("b", "c")).toSet())
        // Kept with the plan and read back.
        val plan = AssessmentPlan(places = rule(mv.mns.ngo.data.PlacesRule.PART).copy(rankedWith = listOf("hifz2")))
        assertEquals(plan.places, ClassesSource.readPlan(ClassesSource.writePlan(plan)).places)
    }

    @Test
    fun places_eachWithItsOwnLowestTotal_inThreeWays_andReportCardsLeaveThemOutUnlessChosen() {
        // Owner, 2026-12-16: first from 90, second from 80, third from 70; organisations differ in how, so all three ways.
        val pl = mv.mns.ngo.data.ClassPlaces
        val r = mv.mns.ngo.data.PlacesRule
        fun e(id: String, total: Double) = mv.mns.ngo.data.ClassPlaces.Entry(id, id, "Hifz", total, emptyMap())
        fun rule(way: String, ties: String = r.SHARED) = mv.mns.ngo.data.PlacesRule(3, listOf(90, 80, 70), ties, way = way)
        fun ids(rule: mv.mns.ngo.data.PlacesRule, all: List<mv.mns.ngo.data.ClassPlaces.Entry>) =
            pl.of(rule, all, emptyList()).places.map { it.place to it.entries.map { x -> x.id } }
        val all = listOf(e("a", 95.0), e("b", 92.0), e("c", 85.0), e("d", 72.0), e("f", 50.0))
        // In order of totals: the next best takes the next place it reaches.
        assertEquals(listOf(1 to listOf("a"), 2 to listOf("b"), 3 to listOf("c")), ids(rule(r.RANKED), all))
        // The top total is 70: first and second stay empty, it is third.
        assertEquals(listOf(3 to listOf("d")), ids(rule(r.RANKED), listOf(e("d", 70.0), e("f", 50.0))))
        // Top 85: no first; second, then 72 third.
        assertEquals(listOf(2 to listOf("c"), 3 to listOf("d")), ids(rule(r.RANKED), listOf(e("c", 85.0), e("d", 72.0))))
        // Everyone in a band shares its place.
        assertEquals(listOf(1 to listOf("a", "b"), 2 to listOf("c"), 3 to listOf("d")), ids(rule(r.BANDS_ALL), all))
        // Only the best in each band.
        assertEquals(listOf(1 to listOf("a"), 2 to listOf("c"), 3 to listOf("d")), ids(rule(r.BANDS_TOP), all))
        // Equal best in a band: settled as the class chose (here lots, waiting until drawn).
        val tied = listOf(e("a", 95.0), e("b", 95.0))
        val waiting = pl.of(rule(r.BANDS_TOP, r.DRAW), tied, emptyList())
        assertEquals(listOf(1), waiting.waiting.map { it.place })
        val drawn = mv.mns.ngo.data.PlacesDraw("d1", listOf("a", "b"), listOf("b", "a"), "owner", "2026-12-20")
        assertEquals(listOf(1 to listOf("b")), pl.of(rule(r.BANDS_TOP, r.DRAW), tied, listOf(drawn)).places.map { it.place to it.entries.map { x -> x.id } })
        // A total just under a lowest, shown as the same to two decimals, reaches it.
        assertEquals(listOf(1 to listOf("x")), ids(rule(r.BANDS_TOP), listOf(e("x", 89.999))))
        // Sensible lowest totals: each below the place before; by bands, all but the last given.
        assertTrue(r.fits(rule(r.RANKED)))
        assertTrue(r.fits(mv.mns.ngo.data.PlacesRule(3)))
        assertTrue(r.fits(mv.mns.ngo.data.PlacesRule(3, listOf(90, 90, 0))))
        assertFalse(r.fits(mv.mns.ngo.data.PlacesRule(3, listOf(80, 90, 70))))
        assertFalse(r.fits(mv.mns.ngo.data.PlacesRule(3, listOf(0, 80, 70))))
        assertFalse(r.fits(mv.mns.ngo.data.PlacesRule(3, listOf(90, 90, 70), way = r.BANDS_ALL)))
        assertFalse(r.fits(mv.mns.ngo.data.PlacesRule(3, listOf(90, 0, 0), way = r.BANDS_TOP)))
        assertTrue(r.fits(mv.mns.ngo.data.PlacesRule(3, listOf(90, 80, 0), way = r.BANDS_TOP)))
        assertEquals(mv.mns.ngo.R.string.class_plan_error_places,
            mv.mns.ngo.data.PlanInput.problem(AssessmentPlan.starting { it }.copy(places = mv.mns.ngo.data.PlacesRule(3, listOf(70, 80, 90)))))
        // Kept and read back; kept before as one least total, every place gets it, and report cards leave places out.
        val plan = AssessmentPlan(places = rule(r.BANDS_TOP).copy(onReport = true))
        assertEquals(plan.places, ClassesSource.readPlan(ClassesSource.writePlan(plan)).places)
        val old = ClassesSource.readPlan(mapOf("places" to mapOf("count" to 2, "least" to 85, "ties" to "shared"))).places
        assertEquals(mv.mns.ngo.data.PlacesRule(2, listOf(85, 85)), old)
        assertFalse(old.onReport)
    }

    @Test
    fun twoClassesCombined_studentsComeOverFromTheDay_historyCountsAcrossBoth_andImportsKeepEachClassesDays() {
        // Owner, 2026-12-03: Hifz batch 2 joined into batch 1 when few came; one student was in both already.
        val tests = AssessmentPart("t1", "Class tests", AssessmentPart.MARKS, 50)
        val one = SchoolClass("h1", "Hifz batch 1", plan = AssessmentPlan(listOf(tests, AssessmentPart("a1", "Attendance", AssessmentPart.ATTENDANCE, 50))),
            students = listOf(ClassPerson("m:1", "Aisha", "1"), ClassPerson("m:2", "Hassan", "2")))
        val two = SchoolClass("h2", "Hifz batch 2", plan = AssessmentPlan(listOf(AssessmentPart("t2", "Class tests", AssessmentPart.MARKS, 50))),
            students = listOf(ClassPerson("m:2", "Hassan", "2"), ClassPerson("m:3", "Mariyam", "3"), ClassPerson("m:4", "Left", "4", leftOn = "2026-05-01")))
        val (joined, left) = mv.mns.ngo.data.ClassJoins.combine(one, two, "2026-06-01")
        // Mariyam comes over from the day; Hassan is there already; one who had left stays behind.
        assertEquals(listOf("m:1", "m:2", "m:3"), joined.students.map { it.key })
        assertEquals("2026-06-01", joined.students.last().joinedOn)
        assertEquals(mapOf("m:2" to "m:2", "m:3" to "m:3"), joined.joinedFrom.single().keys)
        assertEquals("h1", left.joinedInto?.classId); assertEquals("2026-05-31", left.endsOn)
        assertEquals(listOf("2026-05-31", "2026-05-31", "2026-05-01"), left.students.map { it.leftOn })
        // Kept and read back on both.
        assertEquals(joined.joinedFrom, ClassesSource.read("h1", ClassesSource.write(joined)).joinedFrom)
        assertEquals(left.joinedInto, ClassesSource.read("h2", ClassesSource.write(left)).joinedInto)
        // Their days and marks in batch 2 before the day count in batch 1 (the test by its part's name); not after it.
        val (days, marks) = mv.mns.ngo.data.ClassJoins.history(joined, joined.joinedFrom.single(),
            listOf(ClassSession("s1", "2026-05-10", present = setOf("m:3"), participation = mapOf("m:3" to 3)), ClassSession("s2", "2026-06-05", present = setOf("m:3"))),
            listOf(ClassTest("x1", "Test 1", "t2", "2026-05-20", 20.0, mapOf("m:3" to 18.0, "m:4" to 10.0))), two.plan)
        assertEquals(listOf("2026-05-10"), days.map { it.date })
        assertEquals(setOf("m:3"), days.single().present); assertEquals(setOf("m:1"), days.single().away)
        assertEquals("t1", marks.single().part); assertEquals(mapOf("m:3" to 18.0), marks.single().marks)
        assertTrue(days.single().id.startsWith(mv.mns.ngo.data.ClassJoins.FROM))
        // Bringing in a file: into batch 2, days after it ended are left out; into batch 1, Mariyam's days before she came stay out.
        val im = mv.mns.ngo.data.ClassAttendanceImport
        val sheet = im.read(listOf(listOf("Name", "2026-05-20", "2026-06-10"), listOf("Mariyam", "P", "P")))
        val intoTwo = im.build(sheet, left.students, mapOf("mariyam" to "m:3"), emptyMap(), emptyList(), lastDay = left.endsOn) { "a" }
        assertEquals(1, intoTwo.afterEnd); assertEquals(listOf("2026-05-20"), intoTwo.ready.map { it.session.date })
        var n = 0
        val intoOne = im.build(sheet, joined.students, mapOf("mariyam" to "m:3"), emptyMap(), emptyList(), cameFrom = setOf("m:3")) { "b${n++}" }
        assertEquals(1, intoOne.beforeJoined)
        assertEquals(emptySet<String>(), intoOne.ready.first().session.present); assertEquals(setOf("m:3"), intoOne.ready.last().session.present)
    }
    @Test
    fun aTestCountsOnlyForThoseInTheClassOnItsDay() {
        // Owner, 2026-12-06: a class test of 27 June was marked for students who joined in October.
        val june = mv.mns.ngo.data.ClassTest("t", "Class test", "tests", "2026-06-27", 100.0, marks = mapOf("a" to 80.0, "late" to 90.0), released = true,
            sitters = setOf("a", "b"))
        assertEquals(80.0, ClassResults.score(plan, tests, "a", emptyList(), listOf(june)))
        // In the class then but not marked, once released: 0. Not in the class then: nothing, marked or not.
        assertEquals(0.0, ClassResults.score(plan, tests, "b", emptyList(), listOf(june)))
        assertEquals(null, ClassResults.score(plan, tests, "late", emptyList(), listOf(june)))
    }
    @Test
    fun studentsBroughtByAJoinedClass_areInThisClassFromTheDayItWasJoined() {
        // Owner, 2026-12-06: batch 2's students had no joined day in Hifzu Class 1, so a June test listed them.
        val c = mv.mns.ngo.data.SchoolClass("c1", "Hifzu Class 1", students = listOf(mv.mns.ngo.data.ClassPerson("a", "Habeeba"),
            mv.mns.ngo.data.ClassPerson("z", "Zuruath")), joinedFrom = listOf(mv.mns.ngo.data.ClassJoin("c2", "Hifzu Class 2", "2026-08-18", mapOf("z2" to "z"))))
        assertEquals(listOf("a"), c.studentsOn("2026-06-27").map { it.key })
        assertEquals(listOf("a", "z"), c.studentsOn("2026-10-04").map { it.key })
    }
    @Test
    fun aPartIsSaidAsThePointsOfItsWeight() {
        // Owner, 2026-12-06: "Class tests (20 points): 80%" was unclear; 16 of its 20 points is clear.
        assertEquals("16", ClassResults.points(80.0, 20))
        assertEquals("15.5", ClassResults.points(77.3, 20))
        assertEquals("10", ClassResults.points(100.0, 10))
        assertEquals("83.5", ClassResults.totalPoints(83.46))
    }
}
