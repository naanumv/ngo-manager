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
import mv.mns.ngo.ui.UnsavedChangesPage
import mv.mns.ngo.ui.spoken

/**
 * A class's work (owner, 2026-12-02): tutorials, exercises, assignments, tests and exams, each under the part it counts
 * towards (or none), given to the students with what to do and when it is due, marked or only noted as given. A teacher
 * enters marks (seeing who may sit it under the plan's rules), and the marks reach the students as the part says: as
 * soon as given, when the teacher releases them, or once one who looks after the class ([approves]) approves.
 */
@Composable
internal fun TestsArea(orgId: String, c: SchoolClass, sessions: List<ClassSession>, tests: List<ClassTest>?, keeps: Boolean, actor: Actor,
                       source: ClassesSource, onBack: () -> Unit, approves: Boolean = false,
                       /** The organisation has recitation tests; [examines]: a guest examiner, who only marks them. */
                       recitationOn: Boolean = false, examines: Boolean = false,
                       /** How much each student has memorised, for recitation tests. */
                       memorised: Map<String, mv.mns.ngo.data.Memorised> = emptyMap()) {
    val myName = LocalMyName.current
    var open by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    // A recitation test opens on its students; its details and rules open from there.
    var details by rememberSaveable(c.id) { mutableStateOf(false) }
    var examining by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var returnTo by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val markParts = c.plan.parts.filter { it.kind == AssessmentPart.MARKS }
    val test = if (open == NEW) null else tests?.firstOrNull { it.id == open }
    // Students' answers to the work open, when it is answered in the app.
    var submissions by remember(open) { mutableStateOf<List<mv.mns.ngo.data.WorkAnswers>>(emptyList()) }
    LaunchedEffect(open, test?.inApp) {
        val id = test?.takeIf { it.inApp }?.id
        if (id != null) source.watchAnswers(orgId, c.id, id).collect { r -> r.getOrNull()?.let { submissions = it } }
    }
    if (test != null && test.recited && !details) {
        val key = examining
        if (key != null) {
            // The next student still to examine, in the list's order.
            val order = recitationOrder(c, test, sessions, tests.orEmpty()).first
            val next = order.drop(order.indexOfFirst { it.key == key } + 1).firstOrNull { test.sheets[it.key]?.finished != true }
            RecitationStudentPage(c, test, key, memorised[key], busy, notice,
                onQuietSave = { sheet -> scope.launch { source.saveSheet(orgId, c, test, key, sheet, actor) } },
                next = next, onNext = { examining = next?.key; notice = null },
                onSave = { sheet ->
                    busy = true; notice = null
                    scope.launch {
                        notice = when (val r = source.saveSheet(orgId, c, test, key, sheet, actor)) {
                            ActionResult.Done -> Notice(if (sheet.finished) R.string.recitation_finished else R.string.recitation_saved, isError = false)
                            is ActionResult.Problem -> Notice(r.message, args = r.args)
                        }
                        busy = false
                    }
                },
                onBack = { returnTo = "st-$key"; examining = null; notice = null })
            return
        }
        RecitationTestPage(c, test, memorised, notice, returnTo, recitationOrder(c, test, sessions, tests.orEmpty()), onStudent = { examining = it; notice = null },
            onDetails = if (keeps) ({ details = true; notice = null }) else null,
            onBack = { returnTo = "t-${test.id}"; open = null; notice = null })
        return
    }
    if (open != null && (open == NEW || test != null) && !examines) {
        TestPage(c, sessions, test, keeps, busy, notice, others = tests.orEmpty().filter { it.id != test?.id }, approves = approves,
            submissions = submissions, recitationOn = recitationOn,
            onSave = { t ->
                busy = true; notice = null
                scope.launch {
                    when (val r = source.saveTest(orgId, c, t.copy(releasedOn = if (t.released) t.releasedOn.ifEmpty { Conditions.today() } else ""), actor, myName)) {
                        ActionResult.Done -> {
                            returnTo = "t-${t.id}"; open = null; details = false
                            notice = Notice(when {
                                t.released -> R.string.class_test_saved_released
                                t.releaseAsked -> R.string.class_work_saved_asked
                                else -> R.string.class_test_saved
                            }, isError = false)
                            // Told once, on the change: work newly given, marks newly released, approval newly asked
                            // (the helper reads the record and decides who hears).
                            if ((t.given && test?.given != true) || (t.released && test?.released != true) || (t.releaseAsked && test?.releaseAsked != true))
                                mv.mns.ngo.data.Push.tell(orgId, mv.mns.ngo.data.Push.CLASS_WORK, c.id, t.id)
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
            onBack = { if (details) details = false else { returnTo = test?.let { "t-${it.id}" } ?: "add"; open = null }; notice = null })
        return
    }
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (keeps && !c.finished) add(ClassicRow.Action("add", stringResource(R.string.class_test_add), ClassicRow.FILLED) { open = NEW; notice = null })
        when {
            tests == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            tests.isEmpty() -> add(ClassicRow.Line("none", stringResource(R.string.class_tests_none), tone = ClassicRow.EMPTY))
        }
        // Grouped by part, as the results are; then work that does not count towards the result.
        (markParts.map { it.id to it.name } + ("" to stringResource(R.string.class_work_not_counted))).forEach { (partId, partName) ->
            val inPart = tests.orEmpty().filter { it.part == partId || (partId == "" && markParts.none { p -> p.id == it.part }) }
            if (inPart.isNotEmpty()) add(ClassicRow.Heading("h-${partId.ifEmpty { "none" }}", partName))
            inPart.forEach { t ->
                add(ClassicRow.Item("t-${t.id}", t.name, listOfNotNull(
                    t.date.ifBlank { null }?.let { Dates.shown(it) },
                    t.dueOn.ifBlank { null }?.let { stringResource(R.string.class_work_due, Dates.shown(it)) },
                    if (t.marked) c.studentsOn(t.date.ifEmpty { Conditions.today() }).let { sat ->
                        stringResource(R.string.class_test_marked, t.marks.keys.count { k -> sat.any { it.key == k } }, sat.size) }
                    else stringResource(R.string.class_work_noted),
                    when {
                        !t.marked -> null
                        t.released -> stringResource(R.string.class_test_released)
                        t.releaseAsked -> stringResource(R.string.class_work_waiting_approval)
                        else -> stringResource(R.string.class_test_not_released)
                    }
                ).joinToString(". "), openWord) { open = t.id; notice = null })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.class_tests_heading, c.name)) }, rows = rows, focusId = returnTo)
}

private const val NEW = "@new"

/**
 * One test, as a list (owner's hard rule: a long screen is a list): its details; then each student with their mark and,
 * under the part's conditions, whether they may sit it; each opens a short page to enter the mark (and let them sit it
 * with a reason), with "Next student" so a class is marked in a row; then whether students see their marks.
 */
@Composable
private fun TestPage(c: SchoolClass, sessions: List<ClassSession>, existing: ClassTest?, keeps: Boolean, busy: Boolean, notice: Notice?,
                     onSave: (ClassTest) -> Unit, onRemove: (() -> Unit)?, onBack: () -> Unit,
                     /** The class's other tests, for conditions on other parts ("class tests at least 50%"). */
                     others: List<ClassTest> = emptyList(),
                     /** One who looks after the class: approves marks a part holds back for approval. */
                     approves: Boolean = false,
                     /** Students' answers, for work answered in the app (by email). */
                     submissions: List<mv.mns.ngo.data.WorkAnswers> = emptyList(),
                     /** The organisation has recitation tests (a feature it is given). */
                     recitationOn: Boolean = false) {
    val markParts = c.plan.parts.filter { it.kind == AssessmentPart.MARKS }
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var part by rememberSaveable { mutableStateOf(existing?.part ?: markParts.firstOrNull()?.id.orEmpty()) }
    var how by rememberSaveable { mutableStateOf(existing?.how ?: ClassTest.HOW_MARKED) }
    var instructions by rememberSaveable { mutableStateOf(existing?.instructions.orEmpty()) }
    var link by rememberSaveable { mutableStateOf(existing?.link.orEmpty()) }
    var dueOn by rememberSaveable { mutableStateOf(existing?.dueOn.orEmpty()) }
    // New work is given to the students as it is saved; work saved before this was only ever marks.
    var given by rememberSaveable { mutableStateOf(existing?.given ?: true) }
    var releaseAsked by rememberSaveable { mutableStateOf(existing?.releaseAsked ?: false) }
    var questions by remember { mutableStateOf(existing?.questions.orEmpty()) }
    var written by remember { mutableStateOf(existing?.written.orEmpty()) }
    var showQuestions by rememberSaveable { mutableStateOf(false) }
    var rules by remember { mutableStateOf(existing?.recitation ?: mv.mns.ngo.data.RecitationRules()) }
    val marked = how != ClassTest.HOW_NOTED
    val inApp = how == ClassTest.HOW_IN_APP
    val recited = how == ClassTest.HOW_RECITATION
    fun answersOf(key: String) = c.students.firstOrNull { it.key == key }?.email?.let { e -> submissions.firstOrNull { it.email == e } }
    // Answered in the app: each mark is the app's for questions with a right answer plus the teacher's for written ones.
    fun appMark(key: String): Double? = mv.mns.ngo.data.WorkMarking.total(questions, answersOf(key), written[key].orEmpty())
    val release = markParts.firstOrNull { it.id == part }?.release ?: AssessmentPart.RELEASE_TEACHER
    // Marks approved by one who looks after the class stay as approved (self-audit 2026-12-18, the rules agree): the
    // teacher still changes the rest of the work, never its part, what it is out of or its marks.
    val marksLocked = !approves && existing != null && existing.released && existing.part.isNotEmpty() &&
        markParts.firstOrNull { it.id == existing.part }?.release == AssessmentPart.RELEASE_APPROVAL
    var date by rememberSaveable { mutableStateOf(existing?.date ?: Conditions.today()) }
    var outOf by rememberSaveable { mutableStateOf(existing?.outOf?.let { ClassResults.mark(it) } ?: "") }
    // Live while open (owner, 2026-12-05: a second person on the same test saw "Not marked" after the marks were
    // saved): the marks and let-sits saved by anyone, with what this person has typed over them; a typed mark that is
    // now the one saved is no longer this person's own.
    val savedMarks = existing?.marks.orEmpty().mapValues { ClassResults.mark(it.value) }
    var markEdits by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var allowEdits by remember { mutableStateOf<Map<String, String?>>(emptyMap()) }
    LaunchedEffect(existing) {
        markEdits = markEdits.filter { (k, v) -> savedMarks[k].orEmpty() != v }
        allowEdits = allowEdits.filter { (k, v) -> existing?.allowed?.get(k) != v }
    }
    val marks = savedMarks + markEdits
    val allowed = (existing?.allowed.orEmpty() + allowEdits.filterValues { it != null }.mapValues { it.value.orEmpty() }) -
        allowEdits.filterValues { it == null }.keys
    var released by rememberSaveable { mutableStateOf(existing?.released ?: false) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    var details by rememberSaveable { mutableStateOf(existing == null) }
    var student by rememberSaveable { mutableStateOf<String?>(null) }
    var backFrom by rememberSaveable { mutableStateOf<String?>(null) }
    val edit = keeps && !busy
    val most = when {
        inApp -> mv.mns.ngo.data.WorkMarking.outOf(questions).takeIf { it > 0 }
        recited -> rules.total.takeIf { it > 0 }
        else -> outOf.replace(',', '.').toDoubleOrNull()
    }
    val nameProblem = if (name.isBlank()) R.string.class_test_error_name else null
    val outOfProblem = when {
        inApp && questions.isEmpty() -> R.string.class_work_error_questions
        recited && rules.mistakes.none { it.name.isNotBlank() } -> R.string.recitation_error_mistakes
        marked && (most == null || most <= 0) -> R.string.class_test_error_out_of
        else -> null
    }
    if (showQuestions) {
        QuestionsListPage(questions, keeps && !busy, onChange = { questions = it }, onDone = { showQuestions = false; backFrom = "questions" })
        return
    }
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
    // Where each student stands under the part's conditions, judged without this test itself.
    fun standingOf(key: String) = ClassResults.standing(c.plan, part, key, sessions, others, allowed[key])
    // Anything typed and not saved yet: leaving then asks first (owner, 2026-12-07: never thrown away by one Back).
    val changed = keeps && (if (existing == null)
        name.isNotBlank() || instructions.isNotBlank() || link.isNotBlank() || outOf.isNotBlank() || questions.isNotEmpty() || markEdits.isNotEmpty()
    else name != existing.name || part != existing.part || how != existing.how || instructions != existing.instructions ||
        link != existing.link || dueOn != existing.dueOn || given != existing.given || date != existing.date ||
        outOf != ClassResults.mark(existing.outOf) || questions != existing.questions || written != existing.written ||
        rules != (existing.recitation ?: mv.mns.ngo.data.RecitationRules()) || released != existing.released ||
        releaseAsked != existing.releaseAsked || markEdits.isNotEmpty() || allowEdits.isNotEmpty())
    var leaving by rememberSaveable { mutableStateOf(false) }
    val leave: () -> Unit = { if (changed) leaving = true else onBack() }

    if (details && keeps && !leaving) {
        val done = { checked = true; if (nameProblem == null && outOfProblem == null) { details = false; backFrom = "details" } }
        // Back leaves the details for the work's page once they are right; otherwise it asks whether to leave without
        // saving (owner, 2026-12-07: Back on new work with no name did nothing, and the app had to be closed).
        BackHandler(enabled = !busy && !leaving) { if (nameProblem == null && outOfProblem == null) done() else leave() }
        Page(top = { ClassHeading(stringResource(R.string.class_test_details)) }) {
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextInput(name, { name = it }, stringResource(R.string.class_test_name), kind = InputKind.Words, enabled = edit,
                        help = stringResource(R.string.class_test_name_help), error = if (checked) nameProblem?.let { stringResource(it) } else null)
                    DropDownChoice(stringResource(R.string.class_work_how), listOf(ClassTest.HOW_MARKED to stringResource(R.string.class_work_how_marked),
                        ClassTest.HOW_IN_APP to stringResource(R.string.class_work_how_app)) +
                        // Recitation tests only for organisations given them: others never see the word.
                        (if (recitationOn || existing?.recited == true) listOf(ClassTest.HOW_RECITATION to stringResource(R.string.class_work_how_recitation)) else emptyList()) +
                        listOf(ClassTest.HOW_NOTED to stringResource(R.string.class_work_how_noted)), how, edit) { how = it; if (it == ClassTest.HOW_NOTED) part = "" }
                    // Only marked work counts towards a part; tutorials and practice may count towards none.
                    if (marked) DropDownChoice(stringResource(R.string.class_test_part),
                        markParts.map { it.id to it.name } + ("" to stringResource(R.string.class_work_not_counted)), part, edit && !marksLocked) { part = it }
                    if (inApp) OutlinedButton(onClick = { showQuestions = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.class_work_questions, questions.size, ClassResults.mark(mv.mns.ngo.data.WorkMarking.outOf(questions))))
                    }
                    if (inApp && checked && outOfProblem != null) StatusText(stringResource(outOfProblem), isError = true)
                    if (marked && !inApp && !recited) TextInput(outOf, { outOf = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(6) }, stringResource(R.string.class_test_out_of),
                        kind = InputKind.Number, enabled = edit && !marksLocked, error = if (checked) outOfProblem?.let { stringResource(it) } else null)
                    TextInput(instructions, { instructions = it }, stringResource(R.string.class_work_instructions), kind = InputKind.Lines, enabled = edit,
                        help = stringResource(R.string.class_work_instructions_help))
                    TextInput(link, { link = it }, stringResource(R.string.class_work_link), kind = InputKind.Link, enabled = edit,
                        help = stringResource(R.string.class_work_link_help))
                }
                if (recited) {
                    if (checked && outOfProblem != null) StatusText(stringResource(outOfProblem), isError = true)
                    RecitationRulesSection(rules, edit) { rules = it }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DateChoice(stringResource(R.string.class_work_given_on), date, enabled = edit) { picked -> picked?.let { date = it } }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DateChoice(stringResource(R.string.class_work_due_on), dueOn.ifEmpty { null }, enabled = edit) { picked -> dueOn = picked.orEmpty() }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(stringResource(R.string.class_work_give), stringResource(R.string.class_work_give_help), given, edit) { given = it }
            }
            Button(onClick = done, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_part_done)) }
            OutlinedButton(onClick = leave, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
        }
        return
    }
    // Marked one after another in the order of those in the class on its day, never someone who was not there then.
    val inClassThen = c.studentsOn(date.ifEmpty { Conditions.today() })
    fun nextAfter(key: String) = inClassThen.getOrNull(inClassThen.indexOfFirst { it.key == key } + 1)
    val p = c.students.firstOrNull { it.key == student }
    // Answered in the app: their answers, what the app marked, and a mark for each written answer.
    if (p != null && keeps && inApp) {
        val next = nextAfter(p.key)
        val done = { student = null; backFrom = "m-${p.key}" }
        BackHandler(enabled = !busy, onBack = done)
        val a = answersOf(p.key)
        val mine = written[p.key].orEmpty()
        val byQuestion = mv.mns.ngo.data.WorkMarking.byQuestion(questions, a, mine)
        Page(top = { ClassHeading(p.name) }) {
            StatusText(when {
                p.email == null -> stringResource(R.string.class_work_no_app)
                a == null || !a.handedIn -> stringResource(R.string.class_work_not_handed_in)
                else -> appMark(p.key)?.let { stringResource(R.string.class_work_total, ClassResults.mark(it), ClassResults.mark(most ?: 0.0)) }
                    ?: stringResource(R.string.class_work_to_mark)
            }, isError = false)
            if (a != null) questions.forEachIndexed { i, q ->
                Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.question_line_marks, i + 1, q.text, ClassResults.mark(q.marks)), style = MaterialTheme.typography.titleMedium)
                        val given = a.answers[q.id].orEmpty().filter { it.isNotBlank() }
                        Text(stringResource(R.string.class_work_their_answer, given.map { optionWords(it) }.joinToString(", ").ifBlank { stringResource(R.string.class_work_no_answer) }),
                            style = MaterialTheme.typography.bodyLarge)
                        if (q.autoMarked) Text(stringResource(R.string.class_work_app_marked, ClassResults.mark(byQuestion[q.id] ?: 0.0), ClassResults.mark(q.marks)),
                            style = MaterialTheme.typography.bodyLarge)
                        else androidx.compose.runtime.key(p.key, q.id) {
                            var typed by remember { mutableStateOf(mine[q.id]?.let { ClassResults.mark(it) }.orEmpty()) }
                            val n = typed.replace(',', '.').toDoubleOrNull()
                            TextInput(typed, { t ->
                                typed = t.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(5)
                                val v = typed.replace(',', '.').toDoubleOrNull()
                                written = written + (p.key to (if (v != null && v <= q.marks) mine + (q.id to v) else mine - q.id))
                            }, stringResource(R.string.class_test_mark_out_of, ClassResults.mark(q.marks)), kind = InputKind.Number, enabled = edit,
                                error = if (n != null && n > q.marks) stringResource(R.string.class_test_error_mark_more) else null)
                        }
                    }
                }
            }
            if (next != null) Button(onClick = { student = next.key }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_next_student, next.name)) }
            OutlinedButton(onClick = done, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_part_done)) }
        }
        return
    }
    if (p != null && keeps) {
        val next = nextAfter(p.key)
        val problem = markProblem(marks[p.key].orEmpty())
        val done = { if (problem == null) { student = null; backFrom = "m-${p.key}" } }
        // Back with a mark that is not right (more than the most) asks: correct it, or leave without it (owner,
        // 2026-12-07: never stuck here, and nothing thrown away without asking).
        var wrongLeaving by rememberSaveable(p.key) { mutableStateOf(false) }
        val leaveMark = { markEdits = markEdits - p.key; wrongLeaving = false; student = null; backFrom = "m-${p.key}" }
        if (wrongLeaving && problem != null) {
            BackHandler { wrongLeaving = false }
            ClassicPage(top = { ClassHeading(p.name) }, rows = listOf(
                ClassicRow.Line("said", stringResource(R.string.class_mark_leave_said, p.name), live = true),
                ClassicRow.Action("fix", stringResource(R.string.class_mark_fix), ClassicRow.FILLED) { wrongLeaving = false },
                ClassicRow.Action("leave", stringResource(R.string.class_mark_leave), ClassicRow.DANGER, onClick = leaveMark)))
            return
        }
        BackHandler(enabled = !busy) { if (problem != null) wrongLeaving = true else { student = null; backFrom = "m-${p.key}" } }
        val standing = standingOf(p.key)
        Page(top = { ClassHeading(p.name) }) {
            if (standing != null && !standing.meetsAll) {
                StatusText(standingLines(c.plan, standing.copy(allowedBecause = null), forStudent = false).joinToString(" "), isError = standing.allowedBecause == null)
            }
            Section {
                Column(Modifier.padding(16.dp)) {
                    androidx.compose.runtime.key(p.key) {
                        TextInput(marks[p.key].orEmpty(), { t -> markEdits = markEdits + (p.key to t.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(6)) },
                            stringResource(R.string.class_test_mark_out_of, outOf.ifBlank { "?" }), kind = InputKind.Number, enabled = edit && !marksLocked,
                            error = problem?.let { stringResource(it) })
                    }
                }
                if (standing != null && !standing.meetsAll) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CheckRow(stringResource(R.string.class_test_allow, p.name), stringResource(R.string.class_test_allow_help), p.key in allowed, edit) { on ->
                        allowEdits = allowEdits + (p.key to if (on) "" else null)
                    }
                    if (p.key in allowed) Column(Modifier.padding(16.dp)) {
                        TextInput(allowed[p.key].orEmpty(), { t -> allowEdits = allowEdits + (p.key to t) }, stringResource(R.string.class_test_allow_reason),
                            enabled = edit, help = stringResource(R.string.class_test_allow_reason_help))
                    }
                }
            }
            if (next != null) Button(onClick = { if (problem == null) student = next.key }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_next_student, next.name)) }
            OutlinedButton(onClick = done, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_part_done)) }
        }
        return
    }
    val save: () -> Unit = {
        checked = true
        when {
            nameProblem != null || outOfProblem != null -> { leaving = false; details = true }
            !marked || inApp || recited || !anyMarkProblem -> {
                val given0 = when {
                    marksLocked -> existing!!.marks
                    // Only those in the class on its day (owner, 2026-12-06): a mark given to someone who came later is not kept.
                    inApp -> inClassThen.mapNotNull { s -> appMark(s.key)?.let { s.key to it } }.toMap()
                    // Recited: the marks of the sheets the examiner finished.
                    recited -> existing?.sheets.orEmpty().filter { (k, sh) -> sh.finished && inClassThen.any { it.key == k } }.mapValues { it.value.mark(rules) }
                    marked -> marks.mapNotNull { (k, v) -> v.trim().replace(',', '.').toDoubleOrNull()?.let { k to it } }.toMap()
                        .filterKeys { k -> inClassThen.any { it.key == k } }
                    else -> emptyMap()
                }
                // Released as the part says: at once when any mark is given; by approval only by one who looks after the class.
                val releasedNow = marked && when {
                    part.isNotEmpty() && release == AssessmentPart.RELEASE_AT_ONCE -> given0.isNotEmpty()
                    part.isNotEmpty() && release == AssessmentPart.RELEASE_APPROVAL && !approves -> existing?.released == true
                    else -> released
                }
                leaving = false
                onSave(ClassTest(existing?.id ?: ClassTest.newId(), name.trim(), if (marksLocked) existing!!.part else if (marked) part else "", date,
                    if (marksLocked) existing!!.outOf else if (marked) most!! else 0.0,
                    given0, allowed.filterKeys { k -> c.students.any { it.key == k } }, releasedNow, existing?.releasedOn.orEmpty(),
                    how, instructions.trim(), link.trim(), dueOn, given, releaseAsked && !releasedNow,
                    if (inApp) questions else emptyList(), if (inApp) written.filterKeys { k -> c.students.any { it.key == k } } else emptyMap(),
                    if (recited) rules else null, if (recited) existing?.sheets.orEmpty() else emptyMap()))
            }
            else -> leaving = false
        }
    }
    if (leaving) {
        UnsavedChangesPage(name.ifBlank { stringResource(R.string.class_test_add) }, busy, notice, heading = { ClassHeading(it) },
            onSave = save, onLeave = { leaving = false; onBack() }, onStay = { leaving = false })
        return
    }
    BackHandler(enabled = !busy, onBack = leave)
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        add(ClassicRow.Line("summary", listOfNotNull(name.ifBlank { null },
            markParts.firstOrNull { it.id == part }?.name ?: stringResource(R.string.class_work_not_counted), Dates.shown(date),
            dueOn.ifBlank { null }?.let { stringResource(R.string.class_work_due, Dates.shown(it)) },
            if (marked) most?.let { stringResource(R.string.class_test_out_of_said, ClassResults.mark(it)) } else stringResource(R.string.class_work_noted),
            stringResource(if (given) R.string.class_work_given else R.string.class_work_not_given)).joinToString(". ")))
        if (keeps) add(ClassicRow.Item("details", stringResource(R.string.class_test_details), null, openWord) { details = true })
        if (inApp) add(ClassicRow.Item("questions", stringResource(R.string.class_work_questions, questions.size, ClassResults.mark(most ?: 0.0)), null, openWord) { showQuestions = true })
        // Those in the class on its day (owner, 2026-12-05: one who left before it is not marked).
        val sitting = c.studentsOn(date.ifEmpty { Conditions.today() })
        if (recited) add(ClassicRow.Line("recited", stringResource(R.string.recitation_marks_from_sheets,
            sitting.count { existing?.sheets?.get(it.key)?.finished == true }, sitting.size)))
        if (marked && !recited) add(ClassicRow.Heading("h-marks", stringResource(R.string.class_test_marks)))
        if (marked && !recited) add(ClassicRow.Line("count", stringResource(R.string.class_test_marked,
            marks.count { (k, v) -> v.isNotBlank() && sitting.any { it.key == k } }, sitting.size)))
        if (marked && !recited && sitting.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.class_students_none), tone = ClassicRow.EMPTY))
        // Where the part has conditions, those who may sit it and those who may not yet, apart (owner, 2026-12-03).
        val ruled = marked && !recited && c.plan.sitRules.any { it.part == part && it.conditions.isNotEmpty() }
        val (maySit, mayNot) = sitting.partition { s -> standingOf(s.key)?.let { it.meetsAll || it.allowedBecause != null } ?: true }
        if (marked && !recited) (if (ruled) maySit + mayNot else sitting).forEach { s ->
            if (ruled && s.key == maySit.firstOrNull()?.key) add(ClassicRow.Heading("h-may", pluralStringResource(R.plurals.class_test_may_sit_count, maySit.size, maySit.size)))
            if (ruled && s.key == mayNot.firstOrNull()?.key) add(ClassicRow.Heading("h-may-not", pluralStringResource(R.plurals.class_test_may_not_sit_count, mayNot.size, mayNot.size)))
            val st = standingOf(s.key)
            add(ClassicRow.Item("m-${s.key}", s.name, listOfNotNull(
                if (inApp) appMark(s.key)?.let { stringResource(R.string.class_mark_out_of, ClassResults.mark(it), ClassResults.mark(most ?: 0.0)) }
                    ?: stringResource(if (answersOf(s.key)?.handedIn == true) R.string.class_work_to_mark else R.string.class_work_not_handed_in)
                else marks[s.key]?.ifBlank { null }?.let { stringResource(R.string.class_mark_out_of, it, outOf.ifBlank { "?" }) } ?: stringResource(R.string.class_not_marked),
                st?.takeIf { !it.meetsAll }?.let { x -> x.allowedBecause?.let { stringResource(R.string.class_test_let_sit, it.ifBlank { "-" }) }
                    ?: stringResource(R.string.class_test_may_not_sit) }
            ).joinToString(". "), if (keeps) openWord else null, onClick = if (keeps) ({ student = s.key }) else null))
        }
        // When marks reach the students, as the part says (owner, 2026-12-02).
        if (marked) when {
            part.isNotEmpty() && release == AssessmentPart.RELEASE_AT_ONCE ->
                add(ClassicRow.Line("released", stringResource(R.string.class_work_release_at_once)))
            part.isNotEmpty() && release == AssessmentPart.RELEASE_APPROVAL && !approves -> {
                if (released) {
                    add(ClassicRow.Line("released", stringResource(R.string.class_work_approved)))
                    if (marksLocked) add(ClassicRow.Line("locked", stringResource(R.string.class_work_approved_locked)))
                }
                else add(ClassicRow.Toggle("released", stringResource(R.string.class_work_ask_approval), stringResource(R.string.class_work_ask_approval_help),
                    releaseAsked, edit) { releaseAsked = it })
            }
            part.isNotEmpty() && release == AssessmentPart.RELEASE_APPROVAL ->
                add(ClassicRow.Toggle("released", stringResource(R.string.class_work_approve), stringResource(
                    if (releaseAsked) R.string.class_work_approve_asked else R.string.class_test_release_help), released, edit) { released = it })
            else -> add(ClassicRow.Toggle("released", stringResource(R.string.class_test_release), stringResource(R.string.class_test_release_help), released, edit) { released = it })
        }
        if (checked && (anyMarkProblem || nameProblem != null || outOfProblem != null)) {
            add(ClassicRow.Line("problem", stringResource(R.string.class_test_error_marks), error = true, live = true))
        }
        if (keeps) add(ClassicRow.Action("save", stringResource(R.string.notice_save), ClassicRow.FILLED, enabled = !busy, onClick = save))
        if (onRemove != null) {
            if (!confirming) add(ClassicRow.Action("remove", stringResource(R.string.class_test_remove), enabled = !busy) { confirming = true })
            else {
                add(ClassicRow.Line("remove-ask", stringResource(R.string.class_test_remove_ask), live = true))
                add(ClassicRow.Action("remove-yes", stringResource(R.string.class_remove_yes), ClassicRow.DANGER, enabled = !busy) { confirming = false; onRemove() })
                add(ClassicRow.Action("remove-no", stringResource(R.string.notice_remove_no)) { confirming = false })
            }
        }
        add(ClassicRow.Action("back", stringResource(if (keeps) R.string.notice_cancel else R.string.class_back), enabled = !busy, onClick = leave))
    }
    ClassicPage(top = { ClassHeading(existing?.name?.ifBlank { null } ?: stringResource(R.string.class_test_add)) }, rows = rows, focusId = backFrom)
}

/**
 * A recitation test's students (review, 2026-12-05): those in the class on its day (one who left before it, or came
 * after it, is not examined), split into those who may sit it under the part's conditions (or were let sit) and those
 * who may not yet.
 */
internal fun recitationOrder(c: SchoolClass, test: mv.mns.ngo.data.ClassTest, sessions: List<mv.mns.ngo.data.ClassSession>?,
                             tests: List<mv.mns.ngo.data.ClassTest>): Pair<List<mv.mns.ngo.data.ClassPerson>, List<mv.mns.ngo.data.ClassPerson>> {
    val inClass = c.students.filter { test.date.isEmpty() || it.inClassOn(test.date) }
    return inClass.partition { s ->
        ClassResults.standing(c.plan, test.part, s.key, sessions.orEmpty(), tests.filter { it.id != test.id }, test.allowed[s.key])
            ?.let { it.meetsAll || it.allowedBecause != null } ?: true
    }
}
