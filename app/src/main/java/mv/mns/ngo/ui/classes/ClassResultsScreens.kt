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
        if (table.isNotEmpty()) add(ClassicRow.Action("share", stringResource(R.string.class_results_share)) {
            notice = ShareFile.table(context, sheet, "Results", c.name.take(60).replace(Regex("[\\\\/:*?\"<>|]"), "-") + " results.xlsx")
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
        val standings = c.plan.sitRules.mapNotNull { rule ->
            val part = c.plan.parts.firstOrNull { it.id == rule.part } ?: return@mapNotNull null
            part to (ClassResults.standing(c.plan, rule.part, p.key, sessions) ?: return@mapNotNull null)
        }
        if (standings.isNotEmpty()) {
            add(ClassicRow.Heading("h-sit", stringResource(R.string.class_report_sit)))
            standings.forEach { (part, st) ->
                add(ClassicRow.Line("sit-${part.id}", stringResource(if (st.meets) R.string.class_sit_yes else R.string.class_sit_no, part.name,
                    st.attendance ?: 0, st.needed), tone = if (st.meets) ClassicRow.GOOD else ClassicRow.WARN))
            }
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
    val key = c.students.firstOrNull { it.email == actor.email }?.key
    var record by remember(c.id) { mutableStateOf<MyClassRecord?>(null) }
    var failed by remember(c.id) { mutableStateOf(false) }
    if (key != null) LaunchedEffect(c.id) {
        source.watchMyRecord(orgId, c.id, actor.email, key).collect { a -> a.onSuccess { record = it; failed = false }.onFailure { failed = true } }
    }
    BackHandler(onBack = onBack)
    val mine = record
    val rows = buildList {
        add(ClassicRow.Line("about", listOfNotNull(c.about.ifBlank { null },
            c.teachers.joinToString(", ") { it.name }.ifBlank { null }?.let { stringResource(R.string.class_teachers_said, it) },
            c.schedule.ifBlank { null }).joinToString(" ").ifBlank { stringResource(R.string.class_no_details) }))
        when {
            key == null -> add(ClassicRow.Line("not", stringResource(R.string.class_not_your_record)))
            mine == null && failed -> add(ClassicRow.Line("failed", stringResource(R.string.classes_failed), error = true))
            mine == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true))
        }
        if (key != null && mine != null) {
            // Attendance, when the class shows it, with what it means for each rule, said early.
            if (c.studentsSeeAttendance) {
                add(ClassicRow.Heading("h-attendance", stringResource(R.string.class_my_attendance)))
                val held = mine.sessions.size
                val attended = mine.sessions.count { key in it.present }
                add(ClassicRow.Line("attendance", if (held == 0) stringResource(R.string.class_no_sessions_yet)
                    else stringResource(R.string.class_attendance_said, ClassResults.percent(attended * 100.0 / held), attended, held)))
                c.plan.sitRules.forEach { rule ->
                    val part = c.plan.parts.firstOrNull { it.id == rule.part } ?: return@forEach
                    val st = ClassResults.standing(c.plan, rule.part, key, mine.sessions) ?: return@forEach
                    add(ClassicRow.Line("sit-${part.id}", stringResource(when {
                        !st.meets -> R.string.class_my_rule_below
                        ClassResults.warns(st) -> R.string.class_my_rule_close
                        else -> R.string.class_my_rule_fine
                    }, part.name, rule.minAttendance), tone = if (!st.meets || ClassResults.warns(st)) ClassicRow.WARN else ClassicRow.GOOD))
                }
            }
            add(ClassicRow.Heading("h-marks", stringResource(R.string.class_my_marks)))
            if (mine.tests.isEmpty()) add(ClassicRow.Line("no-marks", stringResource(R.string.class_my_marks_none)))
            mine.tests.forEach { t ->
                add(ClassicRow.Line("t-${t.id}", stringResource(R.string.class_report_test, t.name,
                    t.marks[key]?.let { stringResource(R.string.class_mark_out_of, ClassResults.mark(it), ClassResults.mark(t.outOf)) }
                        ?: stringResource(R.string.class_not_sat))))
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
