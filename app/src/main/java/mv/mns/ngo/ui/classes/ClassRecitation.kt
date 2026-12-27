package mv.mns.ngo.ui.classes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import mv.mns.ngo.R
import mv.mns.ngo.data.ClassResults
import mv.mns.ngo.data.ClassTest
import mv.mns.ngo.data.Memorised
import mv.mns.ngo.data.Quran
import mv.mns.ngo.data.MistakeKind
import mv.mns.ngo.data.RecitationQuestion
import mv.mns.ngo.data.RecitationRules
import mv.mns.ngo.data.RecitationSheet
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/** The parts' name as the class wrote it ("Juz"), or the app's word. */
@Composable
private fun partWord(r: RecitationRules) = r.partName.ifBlank { stringResource(R.string.recitation_part_default) }

@Composable
private fun placeWord(r: RecitationRules) = r.placeName.ifBlank { stringResource(R.string.recitation_place_default) }

/** "Juz 1 to 7" */
@Composable
internal fun memorisedWords(r: RecitationRules?, m: Memorised?): String = if (m == null) stringResource(R.string.recitation_range_none)
else stringResource(if (m.from == m.to) R.string.recitation_range_one else R.string.recitation_range, r?.let { partWord(it) } ?: stringResource(R.string.recitation_part_default), m.from, m.to)

/** "An-Naba, verse 1 to An-Nas, verse 6": where what they memorised begins and ends, when it was chosen so. */
internal fun passageWords(res: android.content.res.Resources, m: Memorised?): String? {
    val (a, b) = (m?.start ?: return null) to (m.end ?: return null)
    val (first, last) = if (a <= b) a to b else b to a
    return recitedWords(res, Quran.Recited(first.surah, first.verse, last.verse, last.surah))
}

/** A question as the examiner says it: "Question 3: Juz 4, page 12 (number 7)". */
@Composable
private fun questionWords(r: RecitationRules, i: Int, q: RecitationQuestion): String =
    stringResource(R.string.recitation_question, i + 1, partWord(r), q.part, placeWord(r), q.place) +
        (q.number?.let { " " + stringResource(R.string.recitation_question_number, it) } ?: "")

/**
 * How a recitation test goes, set by those who keep the class (owner, 2026-12-03: every way of giving questions, the
 * time, and the mistakes that take marks off a total, chosen by each class).
 */
@Composable
internal fun RecitationRulesSection(r: RecitationRules, edit: Boolean, onChange: (RecitationRules) -> Unit) {
    fun int(s: String, d: Int) = s.filter { it.isDigit() }.take(4).toIntOrNull() ?: d
    fun num(s: String) = s.replace(',', '.').toDoubleOrNull()
    Section {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextInput(r.partName, { onChange(r.copy(partName = it)) }, stringResource(R.string.recitation_part_name), enabled = edit,
                help = stringResource(R.string.recitation_part_name_help))
            TextInput(r.parts.toString(), { onChange(r.copy(parts = int(it, 1))) }, stringResource(R.string.recitation_parts, partWord(r)), kind = InputKind.Number, enabled = edit)
            TextInput(r.placeName, { onChange(r.copy(placeName = it)) }, stringResource(R.string.recitation_place_name), enabled = edit,
                help = stringResource(R.string.recitation_place_name_help))
            TextInput(r.places.toString(), { onChange(r.copy(places = int(it, 1))) }, stringResource(R.string.recitation_places, placeWord(r), partWord(r)),
                kind = InputKind.Number, enabled = edit)
            TextInput(r.perBlock.toString(), { onChange(r.copy(perBlock = int(it, 1))) }, stringResource(R.string.recitation_per_block), kind = InputKind.Number, enabled = edit)
            TextInput(r.blockSize.toString(), { onChange(r.copy(blockSize = int(it, 1))) }, stringResource(R.string.recitation_block_size, partWord(r)),
                kind = InputKind.Number, enabled = edit, help = stringResource(R.string.recitation_block_help, r.perBlock, r.blockSize, partWord(r)))
        }
    }
    Section {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DropDownChoice(stringResource(R.string.recitation_drawing), RecitationRules.DRAWINGS.map { it to drawingWords(it) }, r.drawing, edit) { onChange(r.copy(drawing = it)) }
            if (r.drawing in setOf(RecitationRules.DRAW_ONE_NUMBER, RecitationRules.DRAW_NUMBER_PER_BLOCK, RecitationRules.DRAW_NUMBER_PER_QUESTION))
                TextInput(r.numbers.toString(), { onChange(r.copy(numbers = int(it, 1))) }, stringResource(R.string.recitation_numbers), kind = InputKind.Number, enabled = edit)
            DropDownChoice(stringResource(R.string.recitation_timer), RecitationRules.TIMERS.map { it to timerWords(it) }, r.timer, edit) { onChange(r.copy(timer = it)) }
            if (r.timer != RecitationRules.TIMER_NONE) {
                var minutes by remember { mutableStateOf(ClassResults.mark(r.minutes)) }
                TextInput(minutes, { t -> minutes = t.filter { it.isDigit() || it == '.' || it == ',' }.take(5); num(minutes)?.let { onChange(r.copy(minutes = it)) } },
                    stringResource(if (r.timer == RecitationRules.TIMER_STUDENT) R.string.recitation_minutes_student else R.string.recitation_minutes_question),
                    kind = InputKind.Number, enabled = edit)
            }
            var total by remember { mutableStateOf(ClassResults.mark(r.total)) }
            TextInput(total, { t -> total = t.filter { it.isDigit() || it == '.' || it == ',' }.take(6); num(total)?.let { onChange(r.copy(total = it)) } },
                stringResource(R.string.recitation_total), kind = InputKind.Number, enabled = edit, help = stringResource(R.string.recitation_total_help))
        }
    }
    Section {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.recitation_mistakes_heading), style = MaterialTheme.typography.titleMedium)
            r.mistakes.forEachIndexed { i, k ->
                var off by remember(k.id) { mutableStateOf(ClassResults.mark(k.takesOff)) }
                TextInput(k.name, { n -> onChange(r.copy(mistakes = r.mistakes.toMutableList().also { it[i] = k.copy(name = n) })) },
                    stringResource(R.string.recitation_mistake_name, i + 1), enabled = edit)
                TextInput(off, { t -> off = t.filter { it.isDigit() || it == '.' || it == ',' }.take(5)
                    num(off)?.let { v -> onChange(r.copy(mistakes = r.mistakes.toMutableList().also { it[i] = k.copy(takesOff = v) })) } },
                    stringResource(R.string.recitation_mistake_off, k.name.ifBlank { (i + 1).toString() }), kind = InputKind.Number, enabled = edit)
                if (edit) OutlinedButton(onClick = { onChange(r.copy(mistakes = r.mistakes.filter { it.id != k.id })) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.recitation_mistake_remove, k.name.ifBlank { (i + 1).toString() })) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            if (edit) OutlinedButton(onClick = { onChange(r.copy(mistakes = r.mistakes + MistakeKind(MistakeKind.newId(), "", 1.0))) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.recitation_mistake_add)) }
        }
    }
}

@Composable
private fun drawingWords(d: String) = stringResource(when (d) {
    RecitationRules.DRAW_ONE_NUMBER -> R.string.recitation_draw_one_number
    RecitationRules.DRAW_NUMBER_PER_BLOCK -> R.string.recitation_draw_per_block
    RecitationRules.DRAW_NUMBER_PER_QUESTION -> R.string.recitation_draw_per_question
    RecitationRules.DRAW_EXAMINER -> R.string.recitation_draw_examiner
    else -> R.string.recitation_draw_app
})

@Composable
private fun timerWords(t: String) = stringResource(when (t) {
    RecitationRules.TIMER_CARRY -> R.string.recitation_timer_carry
    RecitationRules.TIMER_EACH -> R.string.recitation_timer_each
    RecitationRules.TIMER_STUDENT -> R.string.recitation_timer_student
    else -> R.string.recitation_timer_none
})

/**
 * A recitation test's students: each with what they memorised and where their sheet stands; one opens to examine.
 * [onDetails]: those who keep the class change its details and rules, and release the marks.
 */
@Composable
internal fun RecitationTestPage(c: SchoolClass, test: ClassTest, memorised: Map<String, Memorised>, notice: Notice?, returnTo: String?,
                                /** Those who may sit it, and those who may not yet ([recitationOrder]). */
                                order: Pair<List<mv.mns.ngo.data.ClassPerson>, List<mv.mns.ngo.data.ClassPerson>>,
                                onStudent: (String) -> Unit, onDetails: (() -> Unit)?, onBack: () -> Unit) {
    val rules = test.recitation ?: RecitationRules()
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        val (maySit, mayNot) = order
        val done = maySit.count { test.sheets[it.key]?.finished == true }
        add(ClassicRow.Line("count", stringResource(R.string.recitation_done_count, done, maySit.size)))
        if (onDetails != null) add(ClassicRow.Item("details", stringResource(R.string.recitation_details), null, openWord, onClick = onDetails))
        if (mayNot.isNotEmpty() && maySit.isNotEmpty()) add(ClassicRow.Heading("h-may", pluralStringResource(R.plurals.class_test_may_sit_count, maySit.size, maySit.size)))
        (maySit + mayNot).forEach { s ->
            if (s.key == mayNot.firstOrNull()?.key) add(ClassicRow.Heading("h-may-not", pluralStringResource(R.plurals.class_test_may_not_sit_count, mayNot.size, mayNot.size)))
            val sheet = test.sheets[s.key]
            val said = listOfNotNull(
                memorisedWords(rules, sheet?.memorised ?: memorised[s.key]),
                when {
                    sheet?.finished == true -> stringResource(R.string.class_mark_out_of, ClassResults.mark(sheet.mark(rules)), ClassResults.mark(rules.total))
                    sheet != null -> stringResource(R.string.recitation_started)
                    else -> stringResource(R.string.recitation_not_started)
                }).joinToString(". ")
            // One who may not sit it yet is not examined, unless they are let sit it on the test's details (owner's rule).
            if (s in mayNot) add(ClassicRow.Line("st-${s.key}", s.name + ". " + said))
            else add(ClassicRow.Item("st-${s.key}", s.name, said, openWord) { onStudent(s.key) })
        }
        add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(test.name) }, rows = rows, focusId = returnTo)
}

/**
 * Examining one student (owner, 2026-12-03): what they memorised (filled from the class's record, changeable here),
 * the numbers they pick when the class gives questions by numbers, their questions, the time (started with the first
 * question, said aloud at one minute left and at the end), and each mistake marked with one tap per kind (with take
 * back). Saved as the examiner goes; "Finish" gives the mark: the total less what the mistakes take off.
 */
@Composable
internal fun RecitationStudentPage(c: SchoolClass, test: ClassTest, key: String, known: Memorised?, busy: Boolean, notice: Notice?,
                                   onSave: (RecitationSheet) -> Unit, onBack: () -> Unit,
                                   /** Saves without a word said: as mistakes are tapped, so nothing is lost if the phone stops. */
                                   onQuietSave: (RecitationSheet) -> Unit = {},
                                   /** The next student not examined yet, opened once this one is finished. */
                                   next: mv.mns.ngo.data.ClassPerson? = null, onNext: () -> Unit = {}) {
    val rules = test.recitation ?: RecitationRules()
    val student = c.students.firstOrNull { it.key == key } ?: return
    val start = test.sheets[key]
    var from by rememberSaveable(key) { mutableStateOf((start?.memorised ?: known)?.from?.toString().orEmpty()) }
    var to by rememberSaveable(key) { mutableStateOf((start?.memorised ?: known)?.to?.toString().orEmpty()) }
    var picked by remember(key) { mutableStateOf(start?.picked?.map { it.toString() }.orEmpty()) }
    var questions by remember(key) { mutableStateOf(start?.questions.orEmpty()) }
    var note by rememberSaveable(key) { mutableStateOf(start?.note.orEmpty()) }
    var current by rememberSaveable(key) { mutableStateOf(start?.current ?: 0) }
    var askPart by rememberSaveable(key) { mutableStateOf("") }
    var askPlace by rememberSaveable(key) { mutableStateOf("") }
    var problem by remember(key) { mutableStateOf<Int?>(null) }
    val m = from.toIntOrNull()?.let { f -> to.toIntOrNull()?.let { t -> Memorised(f, t) } }?.takeIf { it.low >= 1 && it.high <= rules.parts }
    val finished = start?.finished == true
    val edit = !busy && !finished
    // The timer: started at the first question; time carried forward unless each question has its own. Kept on the
    // sheet, so the time goes on from where it was when the page, or the phone, is left and opened again.
    var startedAt by rememberSaveable(key) { mutableLongStateOf(start?.startedAt ?: 0L) }
    var questionStartedAt by rememberSaveable(key) { mutableLongStateOf(start?.currentAt ?: 0L) }
    fun sheet(done: Boolean) = RecitationSheet(m ?: Memorised(1, 1), picked.mapNotNull { it.toIntOrNull() }, questions,
        start?.seed ?: System.currentTimeMillis(), done, note, startedAt, current, questionStartedAt)
    // Saved quietly a few seconds after each change (a mistake tapped, a note written), while being examined.
    // Never after Finish (it would open the sheet again).
    var finishing by remember(key) { mutableStateOf(false) }
    LaunchedEffect(questions, note, finished) {
        if (finished || questions.isEmpty() || (questions == start?.questions.orEmpty() && note == start?.note.orEmpty())) return@LaunchedEffect
        delay(3000)
        if (!finishing) onQuietSave(sheet(false))
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var said by remember(key) { mutableStateOf<Int?>(null) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(startedAt) { while (startedAt > 0) { now = System.currentTimeMillis(); delay(1000) } }
    val limit = m?.let { rules.minutesFor(it) }
    val leftSeconds: Long? = when {
        startedAt == 0L || limit == null -> null
        rules.timer == RecitationRules.TIMER_EACH -> (rules.minutes * 60).toLong() - (now - questionStartedAt) / 1000
        else -> (limit * 60).toLong() - (now - startedAt) / 1000
    }
    // Said once at one minute left and once at the end, with a buzz (not every second: TalkBack would talk over the student).
    LaunchedEffect(leftSeconds != null && leftSeconds <= 60, leftSeconds != null && leftSeconds <= 0) {
        val next = when { leftSeconds == null -> null; leftSeconds <= 0 -> R.string.recitation_time_up; leftSeconds <= 60 -> R.string.recitation_one_minute; else -> null }
        if (next != null && next != said) { said = next; haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
    BackHandler(enabled = !busy, onBack = onBack)
    Page(top = { ClassHeading(student.name) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        problem?.let { StatusText(stringResource(it), isError = true, Modifier.padding(horizontal = 4.dp)) }
        said?.let { StatusText(stringResource(it), isError = it == R.string.recitation_time_up, Modifier.padding(horizontal = 4.dp)) }
        if (finished) StatusText(stringResource(R.string.recitation_finished_mark, ClassResults.mark(start!!.mark(rules)), ClassResults.mark(rules.total)),
            isError = false, Modifier.padding(horizontal = 4.dp), live = false)
        // What they memorised: from the class's record, changeable here before the questions are given.
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(memorisedWords(rules, m), style = MaterialTheme.typography.titleMedium)
                if (questions.isEmpty() && edit) {
                    TextInput(from, { from = it.filter { ch -> ch.isDigit() }.take(3) }, stringResource(R.string.recitation_from, partWord(rules)), kind = InputKind.Number)
                    TextInput(to, { to = it.filter { ch -> ch.isDigit() }.take(3) }, stringResource(R.string.recitation_to, partWord(rules)), kind = InputKind.Number)
                    // Written, but not inside the class's parts: said, so the questions are not simply missing.
                    if (m == null && from.isNotEmpty() && to.isNotEmpty())
                        StatusText(stringResource(R.string.recitation_range_problem, partWord(rules), rules.parts), isError = true)
                }
                if (m != null) Text(listOfNotNull(pluralStringResource(R.plurals.recitation_questions_count, rules.questionCount(m), rules.questionCount(m)),
                    limit?.let { stringResource(R.string.recitation_minutes_total, ClassResults.mark(it)) }).joinToString(". "), style = MaterialTheme.typography.bodyLarge)
            }
        }
        // Giving the questions, as the class gives them.
        if (questions.isEmpty() && edit && m != null) {
            val toPick = rules.numbersToPick(m)
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (toPick > 0) {
                        Text(stringResource(R.string.recitation_pick_numbers, toPick, rules.numbers), style = MaterialTheme.typography.bodyLarge)
                        val blocks = rules.blocks(m)
                        (0 until toPick).forEach { i ->
                            val label = if (rules.drawing == RecitationRules.DRAW_NUMBER_PER_BLOCK)
                                stringResource(R.string.recitation_number_for_block, partWord(rules), blocks[i].first(), blocks[i].last())
                            else stringResource(R.string.recitation_number, i + 1)
                            TextInput(picked.getOrElse(i) { "" }, { v -> picked = (0 until toPick).map { j -> if (j == i) v.filter { it.isDigit() }.take(3) else picked.getOrElse(j) { "" } } },
                                label, kind = InputKind.Number)
                        }
                    }
                    if (rules.drawing != RecitationRules.DRAW_EXAMINER) Button(onClick = {
                        val nums = picked.mapNotNull { it.toIntOrNull() }
                        problem = if (nums.size < toPick || nums.any { it !in 1..rules.numbers }) R.string.recitation_numbers_problem else null
                        if (problem == null) {
                            questions = rules.draw(m, test.id, key, nums, start?.seed ?: System.currentTimeMillis())
                            onSave(sheet(false).copy(questions = questions))
                        }
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.recitation_give_questions)) }
                }
            }
        }
        // The examiner's own questions: where each started, checked to be inside what was memorised.
        if (rules.drawing == RecitationRules.DRAW_EXAMINER && edit && m != null && questions.size < rules.questionCount(m)) Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(askPart, { askPart = it.filter { ch -> ch.isDigit() }.take(3) }, partWord(rules), kind = InputKind.Number)
                TextInput(askPlace, { askPlace = it.filter { ch -> ch.isDigit() }.take(4) }, placeWord(rules), kind = InputKind.Number)
                Button(onClick = {
                    val part = askPart.toIntOrNull(); val place = askPlace.toIntOrNull()
                    problem = when {
                        part == null || place == null -> R.string.recitation_ask_problem
                        part !in m.low..m.high -> R.string.recitation_outside_range
                        place !in 1..rules.places -> R.string.recitation_ask_problem
                        else -> null
                    }
                    if (problem == null) { questions = questions + RecitationQuestion(part!!, place!!); askPart = ""; askPlace = ""; onSave(sheet(false)) }
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.recitation_add_question)) }
            }
        }
        if (questions.isNotEmpty()) {
            if (limit != null && startedAt == 0L && !finished) Button(onClick = {
                startedAt = System.currentTimeMillis(); questionStartedAt = startedAt; now = startedAt; onQuietSave(sheet(false))
            }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.recitation_start)) }
            if (leftSeconds != null && !finished) Text(stringResource(R.string.recitation_time_left, timeWords(leftSeconds.coerceAtLeast(0)),
                timeWords((now - startedAt) / 1000)), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 4.dp))
            questions.forEachIndexed { i, q ->
                Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(questionWords(rules, i, q), style = MaterialTheme.typography.titleMedium)
                        if (q.part !in (m?.low ?: 1)..(m?.high ?: rules.parts)) StatusText(stringResource(R.string.recitation_outside_range), isError = true)
                        // The examiner's own question, written wrongly: taken back while nothing is marked on it.
                        if (edit && rules.drawing == RecitationRules.DRAW_EXAMINER && q.mistakes.isEmpty()) OutlinedButton(onClick = {
                            questions = questions.filterIndexed { j, _ -> j != i }; onSave(sheet(false))
                        }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.recitation_question_remove, i + 1)) }
                        rules.mistakes.forEach { k ->
                            val n = q.mistakes[k.id] ?: 0
                            fun change(by: Int) {
                                val updated = q.copy(mistakes = (q.mistakes + (k.id to (n + by).coerceAtLeast(0))).filterValues { it > 0 })
                                questions = questions.toMutableList().also { it[i] = updated }; current = i
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            // One tap per mistake: big buttons, the count said in the button.
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { change(1) }, enabled = edit, modifier = Modifier.weight(3f).heightIn(min = 56.dp)) {
                                    Text(stringResource(R.string.recitation_mistake_tap, k.name, n))
                                }
                                OutlinedButton(onClick = { change(-1) }, enabled = edit && n > 0, modifier = Modifier.weight(2f).heightIn(min = 56.dp)) {
                                    Text(stringResource(R.string.recitation_mistake_undo, k.name))
                                }
                            }
                        }
                        if (edit && rules.timer == RecitationRules.TIMER_EACH && startedAt > 0 && i == current && i < questions.size - 1)
                            OutlinedButton(onClick = { current = i + 1; questionStartedAt = System.currentTimeMillis(); said = null; onSave(sheet(false)) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.recitation_next_question)) }
                    }
                }
            }
            val takenOff = RecitationSheet(m ?: Memorised(1, 1), questions = questions).takenOff(rules)
            Text(stringResource(R.string.recitation_running_mark, ClassResults.mark((rules.total - takenOff).coerceAtLeast(0.0)), ClassResults.mark(rules.total)),
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 4.dp))
            Section {
                Column(Modifier.padding(16.dp)) {
                    TextInput(note, { note = it }, stringResource(R.string.recitation_note), kind = InputKind.Lines, enabled = edit)
                }
            }
            if (!finished) {
                OutlinedButton(onClick = { onSave(sheet(false)) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.recitation_save))
                }
                Button(onClick = { finishing = true; startedAt = 0; onSave(sheet(true)) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.recitation_finish))
                }
            } else {
                // Finished: straight on to the next student (review, 2026-12-05: back to the list each time was slow).
                if (next != null) Button(onClick = onNext, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.class_next_student, next.name))
                }
                OutlinedButton(onClick = { finishing = false; onSave(start!!.copy(finished = false)) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.recitation_reopen))
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_back)) }
    }
}

/** "3 minutes 20 seconds" */
@Composable
private fun timeWords(seconds: Long): String = stringResource(R.string.recitation_time, seconds / 60, seconds % 60)

/**
 * How much each student has memorised (owner, 2026-12-03: kept by the class teacher, so a guest examiner knows each
 * student's range): one line per student; one opens to change; or brought in from a sheet (Name, and "1-7", or From
 * and To).
 */
@Composable
internal fun MemorisedPage(c: SchoolClass, rules: RecitationRules?, ranges: Map<String, Memorised>, busy: Boolean, notice: Notice?,
                           /** The class's days: each student's last surah and verses, said with their range. */
                           sessions: List<mv.mns.ngo.data.ClassSession> = emptyList(),
                           onSave: (Map<String, Memorised>) -> Unit, onBack: () -> Unit) {
    val res = androidx.compose.ui.platform.LocalContext.current.resources
    /** "Last: Al-Mulk, verses 11 to 20, 12 Dec 2026." from the student's days; null when none was chosen. */
    fun lastWords(key: String) = mv.mns.ngo.data.MemorisedDays.recited(key, sessions).firstOrNull()?.let { (day, r) ->
        res.getString(R.string.recitation_last_recited, recitedWords(res, r),
            mv.mns.ngo.ui.Dates.shown(day))
    }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var importing by rememberSaveable { mutableStateOf(false) }
    val student = c.students.firstOrNull { it.key == open }
    if (student != null) {
        // Chosen by surah and verse, as each day is (owner, 2026-12-22): where it begins and where it ends; the parts
        // follow from them. Either way round, as some memorise from the end.
        val kept = ranges[student.key]
        var startSurah by rememberSaveable(student.key) { mutableStateOf(kept?.start?.surah?.toString().orEmpty()) }
        var startVerse by rememberSaveable(student.key) { mutableStateOf(kept?.start?.verse?.toString().orEmpty()) }
        var endSurah by rememberSaveable(student.key) { mutableStateOf(kept?.end?.surah?.toString().orEmpty()) }
        var endVerse by rememberSaveable(student.key) { mutableStateOf(kept?.end?.verse?.toString().orEmpty()) }
        fun place(surah: String, verse: String) = surah.toIntOrNull()?.let { n -> verse.trim().toIntOrNull()?.let { Quran.Place(n, it) } }?.takeIf { it.fits }
        val start = place(startSurah, startVerse)
        val end = place(endSurah, endVerse)
        val chosen = if (start != null && end != null) Memorised.of(start, end) else null
        val surahs = Quran.SURAHS.map { it.number.toString() to "${it.number}. ${it.name}" }
        @Composable
        fun verseError(surah: String, verse: String) = surah.toIntOrNull()?.takeIf { verse.isNotBlank() && place(surah, verse) == null }
            ?.let { stringResource(R.string.class_recited_verses_wrong, Quran.SURAHS[it - 1].verses) }
        BackHandler { open = null }
        Page(top = { ClassHeading(student.name) }) {
            // Filled from the days as they are marked; changed here for what they memorised before (owner, 2026-12-13).
            StatusText(listOfNotNull(lastWords(student.key), stringResource(R.string.recitation_from_days)).joinToString(" "), isError = false,
                modifier = Modifier.padding(horizontal = 4.dp), live = false)
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DropDownChoice(stringResource(R.string.recitation_from, stringResource(R.string.class_recited_surah)), surahs, startSurah, !busy, search = true) {
                        startSurah = it; if (startVerse.isBlank()) startVerse = "1"
                    }
                    TextInput(startVerse, { startVerse = it.filter { ch -> ch.isDigit() }.take(3) }, stringResource(R.string.class_recited_from),
                        kind = InputKind.Number, enabled = !busy, error = verseError(startSurah, startVerse))
                    DropDownChoice(stringResource(R.string.recitation_to, stringResource(R.string.class_recited_surah)), surahs, endSurah, !busy, search = true) {
                        endSurah = it; if (endVerse.isBlank()) endVerse = it.toIntOrNull()?.let { n -> Quran.SURAHS[n - 1].verses.toString() }.orEmpty()
                    }
                    TextInput(endVerse, { endVerse = it.filter { ch -> ch.isDigit() }.take(3) }, stringResource(R.string.class_recited_to),
                        kind = InputKind.Number, enabled = !busy, error = verseError(endSurah, endVerse))
                    // What it comes to, said as it is chosen: the parts recitation tests ask from.
                    Text(memorisedWords(rules, chosen ?: kept), style = MaterialTheme.typography.bodyLarge)
                }
            }
            val nothing = startSurah.isEmpty() && endSurah.isEmpty()
            Button(onClick = {
                onSave(if (chosen != null) ranges + (student.key to chosen) else ranges - student.key); open = null
            }, enabled = !busy && (chosen != null || nothing), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.access_save_button)) }
            OutlinedButton(onClick = { open = null }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
        }
        return
    }
    if (importing) {
        MemorisedImportPage(c, busy, onImport = { found -> onSave(ranges + found); importing = false }, onBack = { importing = false })
        return
    }
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        add(ClassicRow.Action("import", stringResource(R.string.recitation_import_open)) { importing = true })
        add(ClassicRow.Line("from-days", stringResource(R.string.recitation_from_days)))
        c.students.forEach { s -> add(ClassicRow.Item("mr-${s.key}", s.name, listOfNotNull(passageWords(res, ranges[s.key]), memorisedWords(rules, ranges[s.key]), lastWords(s.key)).joinToString(". "),
            openWord) { open = s.key }) }
        add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.recitation_memorised_heading)) }, rows = rows, focusId = open?.let { "mr-$it" })
}

/** Bringing in what each student memorised: a sheet with a Name column, and either one column ("1-7") or From and To. */
@Composable
private fun MemorisedImportPage(c: SchoolClass, busy: Boolean, onImport: (Map<String, Memorised>) -> Unit, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var table by remember { mutableStateOf<List<List<String>>?>(null) }
    var pasted by rememberSaveable { mutableStateOf("") }
    val chooseFile = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            table = if (mv.mns.ngo.data.Xlsx.isXlsx(bytes)) mv.mns.ngo.data.Xlsx.read(bytes) else mv.mns.ngo.data.Table.parse(bytes.toString(Charsets.UTF_8))
        }
    }
    val found = (table ?: pasted.takeIf { it.isNotBlank() }?.let { mv.mns.ngo.data.Table.parse(it) })?.let { RecitationImport.read(it, c.students) }
    BackHandler(enabled = !busy, onBack = onBack)
    Page(top = { ClassHeading(stringResource(R.string.recitation_import_open)) }) {
        Text(stringResource(R.string.recitation_import_intro), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        mv.mns.ngo.ui.FileGuide(mv.mns.ngo.data.ImportSamples.memorised(c.students.map { it.name }), "Memorised",
            stringResource(R.string.recitation_import_open))
        Button(onClick = { chooseFile.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.import_choose_file))
        }
        TextInput(pasted, { pasted = it; table = null }, stringResource(R.string.import_paste), kind = InputKind.Lines, enabled = !busy)
        found?.let { (ranges, notFound) ->
            StatusText(pluralStringResource(R.plurals.recitation_import_found, ranges.size, ranges.size), isError = false, Modifier.padding(horizontal = 4.dp))
            if (notFound.isNotEmpty()) StatusText(stringResource(R.string.recitation_import_not_found, notFound.joinToString(", ")), isError = true,
                Modifier.padding(horizontal = 4.dp))
            if (ranges.isNotEmpty()) Button(onClick = { onImport(ranges) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.recitation_import_button))
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_back)) }
    }
}

/** Reading what each student memorised from a sheet; rows whose name is not in the class are said, not guessed. */
internal object RecitationImport {
    fun read(table: List<List<String>>, students: List<mv.mns.ngo.data.ClassPerson>): Pair<Map<String, Memorised>, List<String>> {
        fun simple(s: String) = s.trim().lowercase(java.util.Locale.ROOT).replace(Regex("\\s+"), " ")
        val headAt = table.indexOfFirst { r -> r.any { simple(it) in setOf("name", "student", "full name") } }
        if (headAt < 0) return emptyMap<String, Memorised>() to emptyList()
        val head = table[headAt].map(::simple)
        val name = head.indexOfFirst { it in setOf("name", "student", "full name") }
        val from = head.indexOfFirst { it in setOf("from", "first") }
        val to = head.indexOfFirst { it in setOf("to", "last", "up to") }
        val one = head.indexOfFirst { it in setOf("memorised", "memorized", "range", "juz", "hifz", "parts") }
        val byName = students.associateBy { simple(it.name) }
        val ranges = mutableMapOf<String, Memorised>()
        val notFound = mutableListOf<String>()
        table.drop(headAt + 1).forEach { r ->
            val n = r.getOrNull(name).orEmpty()
            val s = byName[simple(n)] ?: run { if (n.isNotBlank()) notFound += n.trim(); return@forEach }
            val m = if (from >= 0 && to >= 0) Memorised.read("${r.getOrNull(from).orEmpty()} ${r.getOrNull(to).orEmpty()}")
                else Memorised.read(r.getOrNull(one).orEmpty())
            if (m != null) ranges[s.key] = m
        }
        return ranges to notFound
    }
}
