package mv.mns.ngo.ui.classes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.AssessmentPart
import mv.mns.ngo.data.ClassResults
import mv.mns.ngo.data.ClassSession
import mv.mns.ngo.data.ClassTest
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/**
 * A class's tests and exams, each with its part, how many are marked and whether students see it; a teacher adds one,
 * enters marks (seeing who may sit it under the plan's rules, and letting someone sit it with a reason), and releases
 * it to the students when ready.
 */
@Composable
internal fun TestsArea(orgId: String, c: SchoolClass, sessions: List<ClassSession>, tests: List<ClassTest>?, keeps: Boolean, actor: Actor,
                       source: ClassesSource, onBack: () -> Unit) {
    var open by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var returnTo by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val markParts = c.plan.parts.filter { it.kind == AssessmentPart.MARKS }
    val test = if (open == NEW) null else tests?.firstOrNull { it.id == open }
    if (open != null && (open == NEW || test != null)) {
        TestPage(c, sessions, test, keeps, busy, notice,
            onSave = { t ->
                busy = true; notice = null
                scope.launch {
                    when (val r = source.saveTest(orgId, c, t.copy(releasedOn = if (t.released) t.releasedOn.ifEmpty { Conditions.today() } else ""), actor)) {
                        ActionResult.Done -> {
                            returnTo = "t-${t.id}"; open = null
                            notice = Notice(if (t.released) R.string.class_test_saved_released else R.string.class_test_saved, isError = false)
                        }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            },
            onRemove = test?.takeIf { keeps }?.let { t -> {
                busy = true; notice = null
                scope.launch {
                    when (val r = source.removeTest(orgId, c, t, actor)) {
                        ActionResult.Done -> { returnTo = "add"; open = null; notice = Notice(R.string.class_test_removed, isError = false) }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            } },
            onBack = { returnTo = test?.let { "t-${it.id}" } ?: "add"; open = null; notice = null })
        return
    }
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (keeps && !c.finished) {
            if (markParts.isEmpty()) add(ClassicRow.Line("no-parts", stringResource(R.string.class_tests_no_parts)))
            else add(ClassicRow.Action("add", stringResource(R.string.class_test_add), ClassicRow.FILLED) { open = NEW; notice = null })
        }
        when {
            tests == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true))
            tests.isEmpty() -> add(ClassicRow.Line("none", stringResource(R.string.class_tests_none)))
        }
        // Grouped by part, as the results are.
        markParts.forEach { part ->
            val inPart = tests.orEmpty().filter { it.part == part.id }
            if (inPart.isNotEmpty()) add(ClassicRow.Heading("h-${part.id}", part.name))
            inPart.forEach { t ->
                add(ClassicRow.Item("t-${t.id}", t.name, listOfNotNull(
                    t.date.ifBlank { null }?.let { Dates.shown(it) },
                    stringResource(R.string.class_test_marked, t.marks.keys.count { k -> c.students.any { it.key == k } }, c.students.size),
                    stringResource(if (t.released) R.string.class_test_released else R.string.class_test_not_released)
                ).joinToString(". "), openWord) { open = t.id; notice = null })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.class_tests_heading, c.name)) }, rows = rows, focusId = returnTo)
}

private const val NEW = "@new"

/**
 * One test: its name, part, day and the most marks; then each student's mark, with who may not sit it under the
 * plan's rule (and a way to let them, with the reason kept); then whether students see it.
 */
@Composable
private fun TestPage(c: SchoolClass, sessions: List<ClassSession>, existing: ClassTest?, keeps: Boolean, busy: Boolean, notice: Notice?,
                     onSave: (ClassTest) -> Unit, onRemove: (() -> Unit)?, onBack: () -> Unit) {
    val markParts = c.plan.parts.filter { it.kind == AssessmentPart.MARKS }
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var part by rememberSaveable { mutableStateOf(existing?.part ?: markParts.firstOrNull()?.id.orEmpty()) }
    var date by rememberSaveable { mutableStateOf(existing?.date ?: Conditions.today()) }
    var outOf by rememberSaveable { mutableStateOf(existing?.outOf?.let { ClassResults.mark(it) } ?: "") }
    var marks by remember { mutableStateOf(existing?.marks.orEmpty().mapValues { ClassResults.mark(it.value) }) }
    var allowed by remember { mutableStateOf(existing?.allowed.orEmpty()) }
    var released by rememberSaveable { mutableStateOf(existing?.released ?: false) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val edit = keeps && !busy
    BackHandler(enabled = !busy, onBack = onBack)
    val most = outOf.replace(',', '.').toDoubleOrNull()
    val nameProblem = if (name.isBlank()) R.string.class_test_error_name else null
    val outOfProblem = if (most == null || most <= 0) R.string.class_test_error_out_of else null
    // A mark that is not a number, or more than the most, is said on its own field.
    fun markProblem(v: String): Int? = v.trim().takeIf { it.isNotEmpty() }?.let { t ->
        val n = t.replace(',', '.').toDoubleOrNull()
        when {
            n == null || n < 0 -> R.string.class_test_error_mark
            most != null && n > most -> R.string.class_test_error_mark_more
            else -> null
        }
    }
    val anyMarkProblem = marks.values.any { markProblem(it) != null }
    Page(top = { ClassHeading(existing?.name?.ifBlank { null } ?: stringResource(R.string.class_test_add)) }) {
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(name, { name = it }, stringResource(R.string.class_test_name), kind = InputKind.Words, enabled = edit,
                    help = stringResource(R.string.class_test_name_help), error = if (checked) nameProblem?.let { stringResource(it) } else null)
                DropDownChoice(stringResource(R.string.class_test_part), markParts.map { it.id to it.name }, part, edit) { part = it }
                TextInput(outOf, { outOf = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(6) }, stringResource(R.string.class_test_out_of),
                    kind = InputKind.Number, enabled = edit, error = if (checked) outOfProblem?.let { stringResource(it) } else null)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DateChoice(stringResource(R.string.class_test_date), date, enabled = edit) { picked -> picked?.let { date = it } }
        }
        SectionTitle(stringResource(R.string.class_test_marks))
        StatusText(stringResource(R.string.class_test_marked, marks.count { it.value.isNotBlank() }, c.students.size), isError = false)
        if (c.students.isEmpty()) Text(stringResource(R.string.class_students_none), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(4.dp))
        c.students.forEach { p ->
            val standing = ClassResults.standing(c.plan, part, p.key, sessions, allowed[p.key])
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Who may not sit it, and why, said before the mark.
                    if (standing != null && !standing.meets) {
                        StatusText(stringResource(R.string.class_test_not_eligible, p.name, standing.attendance ?: 0, standing.needed),
                            isError = standing.allowedBecause == null)
                    }
                    val v = marks[p.key].orEmpty()
                    TextInput(v, { t -> marks = marks + (p.key to t.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(6)) },
                        stringResource(R.string.class_test_mark_of, p.name, outOf.ifBlank { "?" }), kind = InputKind.Number, enabled = edit,
                        error = markProblem(v)?.let { stringResource(it) })
                }
                if (standing != null && !standing.meets) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CheckRow(stringResource(R.string.class_test_allow, p.name), stringResource(R.string.class_test_allow_help), p.key in allowed, edit) { on ->
                        allowed = if (on) allowed + (p.key to "") else allowed - p.key
                    }
                    if (p.key in allowed) Column(Modifier.padding(16.dp)) {
                        TextInput(allowed[p.key].orEmpty(), { t -> allowed = allowed + (p.key to t) }, stringResource(R.string.class_test_allow_reason),
                            enabled = edit, help = stringResource(R.string.class_test_allow_reason_help))
                    }
                }
            }
        }
        // Released: each student sees their own mark, in the same step as it is saved.
        Section {
            CheckRow(stringResource(R.string.class_test_release), stringResource(R.string.class_test_release_help), released, edit) { released = it }
        }
        if (checked && anyMarkProblem) StatusText(stringResource(R.string.class_test_error_marks), isError = true)
        if (notice != null) StatusText(notice.spoken(), isError = notice.isError)
        if (keeps) Button(onClick = {
            checked = true
            if (nameProblem == null && outOfProblem == null && !anyMarkProblem && part.isNotEmpty()) {
                onSave(ClassTest(existing?.id ?: ClassTest.newId(), name.trim(), part, date, most!!,
                    marks.mapNotNull { (k, v) -> v.trim().replace(',', '.').toDoubleOrNull()?.let { k to it } }.toMap()
                        .filterKeys { k -> c.students.any { it.key == k } },
                    allowed.filterKeys { k -> c.students.any { it.key == k } }, released, existing?.releasedOn.orEmpty()))
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_save)) }
        if (onRemove != null) {
            if (!confirming) OutlinedButton(onClick = { confirming = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.class_test_remove))
            } else {
                StatusText(stringResource(R.string.class_test_remove_ask), isError = false)
                Button(onClick = { confirming = false; onRemove() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.class_remove_yes))
                }
                OutlinedButton(onClick = { confirming = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.notice_remove_no))
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (keeps) R.string.notice_cancel else R.string.class_back))
        }
    }
}
