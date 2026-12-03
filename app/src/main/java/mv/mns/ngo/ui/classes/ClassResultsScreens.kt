package mv.mns.ngo.ui.classes

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.AssessmentPart
import mv.mns.ngo.data.ClassPerson
import mv.mns.ngo.data.ClassResults
import mv.mns.ngo.data.ClassSession
import mv.mns.ngo.data.ClassTest
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.MyClassRecord
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.data.StudentResult
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.ShareFile
import mv.mns.ngo.ui.spoken

/**
 * The class's results for its teachers and those who manage or view classes: each student's total and grade, highest
 * first, each opening their report card; the results shared as a spreadsheet; and the report cards released to the
 * students (by those who manage classes, when the class needs their approval).
 */
@Composable
internal fun ResultsArea(orgId: String, c: SchoolClass, role: ClassRole, sessions: List<ClassSession>, tests: List<ClassTest>, actor: Actor,
                         source: ClassesSource, onBack: () -> Unit) {
    val context = LocalContext.current
    val table = ClassResults.table(c, sessions, tests)
    var open by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var returnTo by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val one = table.firstOrNull { it.first.key == open }
    if (one != null) {
        val back = { returnTo = "r-${one.first.key}"; open = null }
        BackHandler(onBack = back)
        ClassicPage(top = { ClassHeading(one.first.name) }, rows = reportRows(c, one.first, one.second, sessions, tests) +
            ClassicRow.Action("back", stringResource(R.string.class_results_back), onClick = back))
        return
    }
    BackHandler(onBack = onBack)
    val mayRelease = role == ClassRole.MANAGER || (role == ClassRole.TEACHER && !c.reportsNeedApproval)
    val sheet = resultsTable(c, table)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        add(ClassicRow.Line("plan", c.plan.parts.map { stringResource(R.string.class_part_weight, it.name, it.weight) }.joinToString(", ")
            .ifBlank { stringResource(R.string.class_plan_empty) }))
        add(ClassicRow.Line("reports", when {
            c.reportsReleased -> listOfNotNull(stringResource(R.string.class_reports_released_on, Dates.shown(c.reportsReleasedOn)),
                c.reportsApprovedBy.ifBlank { null }?.let { stringResource(R.string.class_reports_approved_by, it) }).joinToString(" ")
            c.reportsNeedApproval -> stringResource(R.string.class_reports_waiting_approval)
            else -> stringResource(R.string.class_reports_not_released)
        }, tone = if (c.reportsReleased) ClassicRow.GOOD else ClassicRow.PLAIN))
        if (mayRelease && c.students.isNotEmpty()) add(ClassicRow.Action("release",
            stringResource(if (c.reportsReleased) R.string.class_reports_take_back else R.string.class_reports_release),
            if (c.reportsReleased) ClassicRow.OUTLINED else ClassicRow.FILLED, enabled = !busy) {
            busy = true; notice = null
            scope.launch {
                val release = !c.reportsReleased
                val by = if (role == ClassRole.MANAGER && c.reportsNeedApproval) actor.email else ""
                when (val r = source.releaseReports(orgId, c, release, table.map { it.second }, by, Conditions.today(), actor)) {
                    ActionResult.Done -> notice = Notice(if (release) R.string.class_reports_released else R.string.class_reports_taken_back, isError = false)
                    is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                }
                busy = false
            }
        })
        // The sheet's and the file's names in the person's language, as the notices' export does.
        val sheetName = stringResource(R.string.class_results_sheet)
        val fileName = stringResource(R.string.class_results_file, c.name.take(60).replace(Regex("[\\\\/:*?\"<>|]"), "-"))
        if (table.isNotEmpty()) add(ClassicRow.Action("share", stringResource(R.string.class_results_share)) {
            notice = ShareFile.table(context, sheet, sheetName, fileName)
        })
        add(ClassicRow.Heading("h-students", stringResource(R.string.class_results_heading)))
        if (table.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.class_students_none)))
        table.forEachIndexed { i, (p, r) ->
            add(ClassicRow.Item("r-${p.key}", stringResource(R.string.class_result_line, i + 1, p.name),
                resultWords(r), stringResource(R.string.class_report_open)) { open = p.key })
        }
        add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.class_results_title, c.name)) }, rows = rows, focusId = returnTo)
}

/** "Total 78% so far, grade B. Attendance 85%." */
@Composable
private fun resultWords(r: StudentResult): String = listOfNotNull(
    stringResource(if (r.complete) R.string.class_total else R.string.class_total_so_far, ClassResults.percent(r.total)),
    r.grade.ifBlank { null }?.let { stringResource(R.string.class_grade, it) },
    r.attendance?.let { stringResource(R.string.class_attendance_short, it) }
).joinToString(" ")

/** A report card: each part with its weight and score, the total and grade, and what the student may sit. */
@Composable
private fun reportRows(c: SchoolClass, p: ClassPerson, r: StudentResult, sessions: List<ClassSession>, tests: List<ClassTest>): List<ClassicRow> =
    buildList {
        add(ClassicRow.Line("total", resultWords(r), tone = ClassicRow.GOOD))
        add(ClassicRow.Heading("h-parts", stringResource(R.string.class_report_parts)))
        c.plan.parts.forEach { part ->
            val score = r.parts[part.id]
            add(ClassicRow.Line("part-${part.id}", stringResource(R.string.class_report_part, part.name, part.weight,
                score?.let { ClassResults.percent(it) } ?: stringResource(R.string.class_not_yet))))
            if (part.kind == AssessmentPart.MARKS) tests.filter { it.part == part.id }.forEach { t ->
                add(ClassicRow.Line("t-${t.id}", stringResource(R.string.class_report_test, t.name,
                    t.marks[p.key]?.let { stringResource(R.string.class_mark_out_of, ClassResults.mark(it), ClassResults.mark(t.outOf)) }
                        ?: stringResource(R.string.class_not_marked))))
            }
        }
        val standings = c.plan.sitRules.mapNotNull { rule -> ClassResults.standing(c.plan, rule.part, p.key, sessions, tests) }
        if (standings.isNotEmpty()) {
            add(ClassicRow.Heading("h-sit", stringResource(R.string.class_report_sit)))
            standings.forEach { st ->
                add(ClassicRow.Line("sit-${st.part}", standingLines(c.plan, st, forStudent = false).joinToString(" "),
                    tone = if (ClassResults.warns(st)) ClassicRow.WARN else ClassicRow.GOOD))
            }
        }
        ClassResults.lastNote(p.key, sessions)?.let { (day, note) ->
            add(ClassicRow.Line("last", stringResource(R.string.class_last_lesson, Dates.shown(day), note)))
        }
    }

/** The results as a spreadsheet: each student, each part's score, the total and grade, and attendance. */
@Composable
private fun resultsTable(c: SchoolClass, table: List<Pair<ClassPerson, StudentResult>>): List<List<String>> {
    val header = listOf(stringResource(R.string.class_col_place), stringResource(R.string.member_name)) +
        c.plan.parts.map { stringResource(R.string.class_part_weight, it.name, it.weight) } +
        listOf(stringResource(R.string.class_col_total), stringResource(R.string.class_col_grade), stringResource(R.string.class_col_attendance))
    return listOf(header) + table.mapIndexed { i, (p, r) ->
        listOf("${i + 1}", p.name) + c.plan.parts.map { part -> r.parts[part.id]?.let { ClassResults.percent(it) }.orEmpty() } +
            listOf(ClassResults.percent(r.total), r.grade, r.attendance?.let { "$it%" }.orEmpty())
    }
}

/**
 * A student's own page (owner, 2026-11-17: as students see their own in a university's system): their attendance and
 * what they may sit, said early when they are close to a rule; their marks once released; and their report card once
 * released.
 */
@Composable
internal fun MyClassPage(orgId: String, c: SchoolClass, actor: Actor, source: ClassesSource, onBack: () -> Unit) {
    val context = LocalContext.current
    var record by remember(c.id) { mutableStateOf<MyClassRecord?>(null) }
    var myKey by remember(c.id) { mutableStateOf<String?>(null) }
    var failed by remember(c.id) { mutableStateOf(false) }
    // Their own view holds their key in the class; they never read the list of students.
    LaunchedEffect(c.id) {
        source.watchMyRecord(orgId, c.id, actor.email).collect { a -> a.onSuccess { record = it.first; myKey = it.second; failed = false }.onFailure { failed = true } }
    }
    // Work being answered in the app, by id.
    var answering by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    val answeringWork = record?.work?.firstOrNull { it.id == answering && it.questions.isNotEmpty() }
    if (answeringWork != null) {
        AnswerWorkPage(orgId, c, answeringWork, actor, source, onBack = { answering = null })
        return
    }
    BackHandler(onBack = onBack)
    val mine = record
    val key = myKey.orEmpty()
    // Their next class and any day changed, so they know when and how to join (owner, 2026-12-03).
    val changes = rememberChanges(orgId, listOf(c), source)[c.id].orEmpty()
    val entries = rememberEntries(orgId)
    val (clockDay, clockNow) = rememberClock()
    val rows = buildList {
        add(ClassicRow.Line("about", listOfNotNull(c.about.ifBlank { null },
            c.teachers.joinToString(", ") { it.name }.ifBlank { null }?.let { stringResource(R.string.class_teachers_said, it) },
            timetableWords(c)?.let { "$it." }).joinToString(" ").ifBlank { stringResource(R.string.class_no_details) }))
        mv.mns.ngo.data.ClassCalendar.next(clockDay, clockNow, listOf(c), entries, mapOf(c.id to changes))[c.id]?.let { n ->
            addAll(nextRows(listOf(n), clockDay, clockNow, showClass = false))
        }
        changes.filter { maxOf(it.date, it.heldOn.orEmpty()) >= clockDay }.forEach { ch ->
            add(ClassicRow.Line("chg-${ch.id}", changeWords(ch, ""), tone = ClassicRow.WARN))
        }
        when {
            mine != null && key.isEmpty() -> add(ClassicRow.Line("not", stringResource(R.string.class_not_your_record)))
            mine == null && failed -> add(ClassicRow.Line("failed", stringResource(R.string.classes_failed), error = true))
            mine == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true))
        }
        if (key.isNotEmpty() && mine != null) {
            // Attendance, when the class shows it, with what it means for each rule, said early.
            if (c.studentsSeeAttendance) {
                add(ClassicRow.Heading("h-attendance", stringResource(R.string.class_my_attendance)))
                val (attended, held) = ClassResults.attendance(c.plan, key, mine.sessions)
                add(ClassicRow.Line("attendance", if (held == 0) stringResource(R.string.class_no_sessions_yet)
                    else stringResource(R.string.class_attendance_said, ClassResults.percent(attended * 100.0 / held), attended, held)))
            }
            // How well they take part, as the teachers mark it (owner, 2026-12-03: students see their participation too).
            val partOn = c.plan.parts.any { it.kind == AssessmentPart.PARTICIPATION }
            if (partOn) add(ClassicRow.Line("rate", ClassResults.participation(c.plan, key, mine.sessions)
                ?.let { stringResource(R.string.class_participation_rate, ClassResults.percent(it)) } ?: stringResource(R.string.class_participation_none)))
            // What they may sit and the path to it (owner, 2026-11-17: a smart feature): attendance when the class shows
            // it, and released marks.
            c.plan.sitRules.forEach { rule ->
                val st = ClassResults.standing(c.plan, rule.part, key, if (c.studentsSeeAttendance) mine.sessions else emptyList(), mine.tests)
                    ?.let { s -> if (c.studentsSeeAttendance) s else s.copy(conditions = s.conditions.filter { it.source != mv.mns.ngo.data.SitCondition.ATTENDANCE }) }
                    ?.takeIf { it.conditions.isNotEmpty() } ?: return@forEach
                add(ClassicRow.Line("sit-${st.part}", standingLines(c.plan, st, forStudent = true).joinToString(" "),
                    tone = if (ClassResults.warns(st)) ClassicRow.WARN else ClassicRow.GOOD))
            }
            // Work given to them, first: what to do and by when (owner, 2026-12-02).
            if (mine.work.isNotEmpty()) {
                add(ClassicRow.Heading("h-work", stringResource(R.string.class_my_work)))
                val today = Conditions.today()
                mine.work.forEach { w ->
                    // Under a part with conditions they do not meet yet (owner, 2026-12-03): seen, with what is missing,
                    // but not opened, unless the teacher let them sit it. Judged by what they can see of their own record.
                    val blocked = if (w.allowed) null else ClassResults.standing(c.plan, w.partId, key,
                        if (c.studentsSeeAttendance) mine.sessions else emptyList(), mine.tests)
                        ?.let { s -> if (c.studentsSeeAttendance) s else s.copy(conditions = s.conditions.filter { it.source != mv.mns.ngo.data.SitCondition.ATTENDANCE }) }
                        ?.takeIf { it.conditions.isNotEmpty() && !it.meetsAll }
                    add(ClassicRow.Line("w-${w.id}", listOfNotNull(w.name, w.part.ifBlank { null },
                        w.dueOn.ifBlank { null }?.let { due -> stringResource(if (due < today) R.string.class_work_was_due else R.string.class_work_due, Dates.shown(due)) },
                        w.instructions.ifBlank { null }, w.link.ifBlank { null },
                        blocked?.let { standingLines(c.plan, it, forStudent = true).joinToString(" ") }).joinToString(". "),
                        tone = if (blocked != null || (w.dueOn.isNotEmpty() && w.dueOn >= today)) ClassicRow.WARN else ClassicRow.PLAIN))
                    if (w.questions.isNotEmpty() && blocked == null) add(ClassicRow.Action("answer-${w.id}", stringResource(R.string.answers_open, w.name)) { answering = w.id })
                }
            }
            if (mine.lessons.isNotEmpty()) {
                add(ClassicRow.Heading("h-lessons", stringResource(R.string.class_my_lessons)))
                mine.lessons.take(10).forEachIndexed { i, (day, note) ->
                    add(ClassicRow.Line("lesson-$i", stringResource(R.string.class_lesson_line, Dates.shown(day), note)))
                }
            }
            add(ClassicRow.Heading("h-marks", stringResource(R.string.class_my_marks)))
            if (mine.tests.isEmpty()) add(ClassicRow.Line("no-marks", stringResource(R.string.class_my_marks_none)))
            mine.tests.forEach { t ->
                add(ClassicRow.Line("t-${t.id}", stringResource(R.string.class_report_test, t.name,
                    t.marks[key]?.let { stringResource(R.string.class_mark_out_of, ClassResults.mark(it), ClassResults.mark(t.outOf)) }
                        ?: stringResource(R.string.class_not_sat))))
            }
            // Each day, newest first: there or not (when the class shows attendance), their mark, and why they were away.
            val days = mine.sessions.filter { c.studentsSeeAttendance || it.participation[key] != null }.sortedByDescending { it.date }
            if (days.isNotEmpty() && (c.studentsSeeAttendance || partOn)) {
                add(ClassicRow.Heading("h-days", stringResource(R.string.class_my_days)))
                val words = attendanceWords().toMap()
                days.forEach { s ->
                    val mark = mv.mns.ngo.data.ClassAttendanceImport.markOf(key, s.present, s.excused, s.away)
                    add(ClassicRow.Line("day-${s.id}", dayWords(Dates.shown(s.date), words[mark].orEmpty(),
                        s.participation[key]?.takeIf { partOn }, c.plan.participationOutOf, s.reasons[key])))
                }
            }
            val report = mine.report
            if (c.reportsReleased && report != null) {
                add(ClassicRow.Heading("h-report", stringResource(R.string.class_my_report)))
                add(ClassicRow.Line("report-total", listOfNotNull(stringResource(R.string.class_total, ClassResults.percent(report.total)),
                    report.grade.ifBlank { null }?.let { stringResource(R.string.class_grade, it) }).joinToString(" "), tone = ClassicRow.GOOD))
                c.plan.parts.forEach { part ->
                    add(ClassicRow.Line("rp-${part.id}", stringResource(R.string.class_report_part, part.name, part.weight,
                        report.parts[part.id]?.let { ClassResults.percent(it) } ?: stringResource(R.string.class_not_yet))))
                }
                val words = reportText(c, report.total, report.grade, report.parts)
                add(ClassicRow.Action("share", stringResource(R.string.class_my_report_share)) { shareText(context, c.name, words) })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.classes_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(c.name) }, rows = rows)
}

/** A report card as text, to share: the class, each part, the total and the grade. */
@Composable
private fun reportText(c: SchoolClass, total: Double, grade: String, parts: Map<String, Double?>): String = (listOf(c.name) +
    c.plan.parts.map { part -> stringResource(R.string.class_report_part, part.name, part.weight,
        parts[part.id]?.let { ClassResults.percent(it) } ?: stringResource(R.string.class_not_yet)) } +
    listOfNotNull(stringResource(R.string.class_total, ClassResults.percent(total)), grade.ifBlank { null }?.let { stringResource(R.string.class_grade, it) }))
    .joinToString("\n")

private fun shareText(context: Context, subject: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, subject))
}
