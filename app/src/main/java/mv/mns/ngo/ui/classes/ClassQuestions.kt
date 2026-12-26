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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.ClassResults
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.MyWork
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.data.WorkAnswers
import mv.mns.ngo.data.WorkQuestion
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.ConfirmDialog
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.RadioChoices
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/** A question's kind, in words. */
@Composable
internal fun questionTypeWords(type: String): String = stringResource(when (type) {
    WorkQuestion.ONE -> R.string.question_type_one
    WorkQuestion.SEVERAL -> R.string.question_type_several
    WorkQuestion.TRUE_FALSE -> R.string.question_type_true_false
    WorkQuestion.BLANK -> R.string.question_type_blank
    WorkQuestion.LONG -> R.string.question_type_long
    else -> R.string.question_type_short
})

/** An option as shown: true or false in the reader's language, any other as written. */
@Composable
internal fun optionWords(option: String): String = when (option) {
    WorkQuestion.TRUE -> stringResource(R.string.question_true)
    WorkQuestion.FALSE -> stringResource(R.string.question_false)
    else -> option
}

/**
 * The questions of work answered in the app, as a list (the owner's rule: a long screen is a list): each opens to
 * change it; adding one; the total marks they come to.
 */
@Composable
internal fun QuestionsListPage(questions: List<WorkQuestion>, editable: Boolean, onChange: (List<WorkQuestion>) -> Unit, onDone: () -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    val editing = open
    if (editing != null) {
        val existing = questions.firstOrNull { it.id == editing }
        QuestionPage(existing ?: WorkQuestion(editing, WorkQuestion.ONE, ""), editable, isNew = existing == null,
            onSave = { q -> onChange(if (existing == null) questions + q else questions.map { if (it.id == q.id) q else it }); returnTo = "q-${q.id}"; open = null },
            onRemove = existing?.let { q -> { onChange(questions.filter { it.id != q.id }); returnTo = "add"; open = null } },
            onBack = { returnTo = existing?.let { "q-${it.id}" } ?: "add"; open = null })
        return
    }
    BackHandler(onBack = onDone)
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        add(ClassicRow.Line("total", pluralStringResource(R.plurals.questions_total_worth, questions.size, questions.size, marksWords(questions.sumOf { it.marks }))))
        if (editable) add(ClassicRow.Action("add", stringResource(R.string.question_add), ClassicRow.FILLED) { open = WorkQuestion.newId() })
        questions.forEachIndexed { i, q ->
            add(ClassicRow.Item("q-${q.id}", stringResource(R.string.question_line, i + 1, q.text.ifBlank { "?" }),
                listOf(questionTypeWords(q.type), marksWords(q.marks)).joinToString(". "),
                openWord) { open = q.id })
        }
        add(ClassicRow.Action("done", stringResource(R.string.class_part_done), onClick = onDone))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.questions_heading)) }, rows = rows, focusId = returnTo)
}

/**
 * One question: its kind, the question, the options and which are right (choice kinds), the accepted answers (fill in
 * the blank), and its marks. Written answers have no right answer: the teacher marks them.
 */
@Composable
private fun QuestionPage(start: WorkQuestion, editable: Boolean, isNew: Boolean, onSave: (WorkQuestion) -> Unit, onRemove: (() -> Unit)?, onBack: () -> Unit) {
    var type by rememberSaveable { mutableStateOf(start.type) }
    var text by rememberSaveable { mutableStateOf(start.text) }
    var options by remember { mutableStateOf(start.options.ifEmpty { listOf("", "") }) }
    var correct by remember { mutableStateOf(start.correct.toSet()) }
    var accepted by rememberSaveable { mutableStateOf(if (start.type == WorkQuestion.BLANK) start.correct.joinToString("\n") else "") }
    var marks by rememberSaveable { mutableStateOf(ClassResults.mark(start.marks)) }
    var problem by remember { mutableStateOf<Int?>(null) }
    BackHandler(onBack = onBack)
    fun built(): WorkQuestion {
        val opts = when (type) {
            WorkQuestion.TRUE_FALSE -> listOf(WorkQuestion.TRUE, WorkQuestion.FALSE)
            WorkQuestion.ONE, WorkQuestion.SEVERAL -> options.map { it.trim() }.filter { it.isNotEmpty() }
            else -> emptyList()
        }
        val right = when (type) {
            WorkQuestion.BLANK -> accepted.lines().map { it.trim() }.filter { it.isNotEmpty() }
            WorkQuestion.SHORT, WorkQuestion.LONG -> emptyList()
            else -> correct.filter { it in opts }
        }
        return WorkQuestion(start.id, type, text.trim(), opts, right, marks.replace(',', '.').toDoubleOrNull() ?: 0.0)
    }
    Page(top = { ClassHeading(stringResource(if (isNew) R.string.question_add else R.string.question_change)) }) {
        problem?.let { StatusText(stringResource(it), isError = true, Modifier.padding(horizontal = 4.dp)) }
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DropDownChoice(stringResource(R.string.question_type), WorkQuestion.TYPES.map { it to questionTypeWords(it) }, type, editable) {
                    type = it; correct = emptySet()
                }
                TextInput(text, { text = it }, stringResource(R.string.question_text), kind = InputKind.Lines, enabled = editable,
                    help = stringResource(if (type == WorkQuestion.BLANK) R.string.question_text_blank_help else R.string.question_text_help))
                TextInput(marks, { marks = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(5) }, stringResource(R.string.question_marks),
                    kind = InputKind.Number, enabled = editable)
            }
        }
        when (type) {
            WorkQuestion.ONE, WorkQuestion.SEVERAL -> Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    options.forEachIndexed { i, o ->
                        TextInput(o, { v -> val old = options[i]; options = options.toMutableList().also { it[i] = v }
                            if (old in correct) correct = correct - old + v.trim() },
                            stringResource(R.string.question_option, i + 1), enabled = editable)
                    }
                    if (editable) OutlinedButton(onClick = { options = options + "" }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.question_option_add))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val filled = options.map { it.trim() }.filter { it.isNotEmpty() }
                if (type == WorkQuestion.ONE) RadioChoices(stringResource(R.string.question_right_one), filled.map { it to it }, correct.firstOrNull(), editable) {
                    correct = setOf(it)
                } else filled.forEach { o ->
                    CheckRow(stringResource(R.string.question_right_this, o), null, o in correct, editable) { on -> correct = if (on) correct + o else correct - o }
                }
            }
            WorkQuestion.TRUE_FALSE -> Section {
                RadioChoices(stringResource(R.string.question_right_one), listOf(WorkQuestion.TRUE, WorkQuestion.FALSE).map { it to optionWords(it) },
                    correct.firstOrNull(), editable) { correct = setOf(it) }
            }
            WorkQuestion.BLANK -> Section {
                Column(Modifier.padding(16.dp)) {
                    TextInput(accepted, { accepted = it }, stringResource(R.string.question_accepted), kind = InputKind.Lines, enabled = editable,
                        help = stringResource(R.string.question_accepted_help))
                }
            }
            else -> Text(stringResource(R.string.question_written_help), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        }
        if (editable) Button(onClick = {
            val q = built()
            problem = WorkQuestion.problem(q)
            if (problem == null) onSave(q)
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_part_done)) }
        if (editable && onRemove != null) OutlinedButton(onClick = onRemove, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.question_remove))
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_cancel)) }
    }
}

/**
 * A student answers work in the app (owner, 2026-12-02): every question on one page, as real radio buttons, tick
 * boxes and text fields; their answers are kept as they go ("Keep my answers") and handed in once, after asking.
 * Handed in, the answers are shown and no longer change.
 */
@Composable
internal fun AnswerWorkPage(orgId: String, c: SchoolClass, work: MyWork, actor: Actor, source: ClassesSource, onBack: () -> Unit) {
    var kept by remember(work.id) { mutableStateOf<WorkAnswers?>(null) }
    var answers by remember(work.id) { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    var loaded by remember(work.id) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(work.id) {
        source.watchMyAnswers(orgId, c.id, work.id, actor.email).collect { r -> r.getOrNull()?.let { a ->
            kept = a
            if (!loaded) { answers = a.answers; loaded = true }
        } }
    }
    val handedIn = kept?.handedIn == true
    fun save(handIn: Boolean) {
        busy = true; notice = null
        scope.launch {
            val a = WorkAnswers(work.id, actor.email, answers.filterValues { v -> v.any { it.isNotBlank() } }, handIn, if (handIn) Conditions.today() else "")
            notice = when (val r = source.saveAnswers(orgId, c, a, actor)) {
                ActionResult.Done -> Notice(if (handIn) R.string.answers_handed_in else R.string.answers_kept, isError = false)
                is ActionResult.Problem -> Notice(r.message, args = r.args)
            }
            busy = false
        }
    }
    BackHandler(enabled = !busy, onBack = onBack)
    Page(top = { ClassHeading(work.name) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice!!.spoken(), notice!!.isError, Modifier.padding(horizontal = 4.dp))
        }
        Text(listOfNotNull(work.instructions.ifBlank { null },
            work.dueOn.ifBlank { null }?.let { stringResource(R.string.class_work_due, Dates.shown(it)) },
            if (handedIn) stringResource(R.string.answers_handed_in_on, Dates.shown(kept?.handedInOn.orEmpty())) else null).joinToString(". "),
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        work.questions.forEachIndexed { i, q ->
            val given = answers[q.id].orEmpty()
            fun set(v: List<String>) { answers = answers + (q.id to v) }
            Section {
                Text(stringResource(R.string.question_line_marks, i + 1, q.text, ClassResults.mark(q.marks)), style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(16.dp))
                val edit = !handedIn && !busy
                when (q.type) {
                    WorkQuestion.ONE, WorkQuestion.TRUE_FALSE -> RadioChoices(null, q.options.map { it to optionWords(it) }, given.firstOrNull(), edit) { set(listOf(it)) }
                    WorkQuestion.SEVERAL -> q.options.forEach { o ->
                        CheckRow(o, null, o in given, edit) { on -> set(if (on) given + o else given - o) }
                    }
                    else -> Column(Modifier.padding(16.dp)) {
                        TextInput(given.firstOrNull().orEmpty(), { set(listOf(it)) }, stringResource(R.string.answer_label, i + 1),
                            kind = if (q.type == WorkQuestion.LONG) InputKind.Lines else InputKind.Text, enabled = edit)
                    }
                }
            }
        }
        if (!handedIn) {
            OutlinedButton(onClick = { save(false) }, enabled = !busy && loaded, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.answers_keep))
            }
            Button(onClick = { confirming = true }, enabled = !busy && loaded, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.answers_hand_in))
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_back)) }
    }
    if (confirming) {
        val left = work.questions.count { q -> answers[q.id].orEmpty().none { it.isNotBlank() } }
        ConfirmDialog(
            title = stringResource(R.string.answers_hand_in_title),
            body = if (left > 0) androidx.compose.ui.res.pluralStringResource(R.plurals.answers_unanswered, left, left) else stringResource(R.string.answers_hand_in_body),
            yes = stringResource(R.string.answers_hand_in),
            no = stringResource(R.string.cancel),
            onYes = { confirming = false; save(true) },
            onDismiss = { confirming = false })
    }
}

/** "1 mark", "2 marks", "1.5 marks" (owner, 2026-12-21: "1 marks" read wrongly). */
@Composable
internal fun marksWords(value: Double): String =
    if (value == 1.0) stringResource(R.string.one_mark) else stringResource(R.string.question_marks_said, ClassResults.mark(value))
