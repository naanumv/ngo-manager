package mv.mns.ngo.ui.notices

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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.BoardNotice
import mv.mns.ngo.data.FieldInput
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.NoticeResponse
import mv.mns.ngo.data.Responding
import mv.mns.ngo.ui.ChoicePage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Countries
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.members.FieldAnswer
import mv.mns.ngo.ui.members.answersSaver
import mv.mns.ngo.ui.members.asAnswer
import mv.mns.ngo.ui.members.shownValue
import mv.mns.ngo.ui.shown
import mv.mns.ngo.ui.shownChoice
import mv.mns.ngo.ui.spoken

/*
 * Responses to a notice (owner, 2026-11-12, screens 2026-11-16): whoever posts may ask people to respond, with details
 * filled in from each person's own member record and questions asked for this notice only, a last day and, if wanted,
 * a most. Everyone sends and changes only their own response; whoever posts sees everyone's, and can export them.
 * The data and the database rules came first (data/Notices.kt); these are the screens on top.
 */

/** What a notice asks while it is being written: kept by the form page, so leaving to add a question loses nothing. */
internal class RespondingDraft(start: Responding?) {
    var on by mutableStateOf(start != null)
    var fromRecord by mutableStateOf(start?.fromRecord.orEmpty().toSet())
    var questions by mutableStateOf(start?.questions.orEmpty())
    var closesOn by mutableStateOf(start?.closesOn.orEmpty())
    var most by mutableStateOf(start?.most?.takeIf { it > 0 }?.toString().orEmpty())

    /** What is asked, in the record's order; null when nothing is asked (it needs a detail or a question). */
    fun made(form: MemberForm): Responding? = if (!on) null else Responding(
        fromRecord = form.inUse.map { it.id }.filter { it in fromRecord },
        questions = questions,
        closesOn = closesOn,
        most = most.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
    )

    /** Why it cannot be saved yet (a text resource), or null. */
    fun problem(form: MemberForm): Int? = when {
        !on -> null
        made(form)!!.let { it.fromRecord.isEmpty() && it.questions.none { q -> !q.retired } } -> R.string.notice_respond_error_nothing
        most.isNotBlank() && most.trim().toIntOrNull()?.takeIf { it > 0 } == null -> R.string.notice_respond_error_most
        else -> null
    }
}

/** The part of the notice form that asks for responses: on or off, then what is asked. */
@Composable
internal fun RespondingSection(draft: RespondingDraft, memberForm: MemberForm, busy: Boolean, problem: String?,
                               onAddQuestion: () -> Unit, onChangeQuestion: (String) -> Unit) {
    SectionTitle(stringResource(R.string.notice_respond_heading))
    Section {
        mv.mns.ngo.ui.CheckRow(stringResource(R.string.notice_respond_ask), stringResource(R.string.notice_respond_ask_help), draft.on, !busy) {
            draft.on = it
        }
        if (draft.on) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (memberForm.inUse.isNotEmpty()) {
                    MultiDropDownChoice(stringResource(R.string.notice_respond_from_record),
                        memberForm.inUse.map { it.id to it.shown }, draft.fromRecord, enabled = !busy) { draft.fromRecord = it }
                    Text(stringResource(R.string.notice_respond_from_record_help), style = MaterialTheme.typography.bodyMedium)
                }
                val asked = draft.questions.filter { !it.retired }
                Text(if (asked.isEmpty()) stringResource(R.string.notice_respond_no_questions)
                    else pluralStringResource(R.plurals.notice_respond_questions, asked.size, asked.size), style = MaterialTheme.typography.bodyLarge)
                asked.forEach { q ->
                    OutlinedButton(onClick = { onChangeQuestion(q.id) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.notice_respond_change_question, q.shown))
                    }
                }
                OutlinedButton(onClick = onAddQuestion, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.notice_respond_add_question))
                }
                DateChoice(stringResource(R.string.notice_respond_closes), draft.closesOn.ifEmpty { null }, enabled = !busy) { draft.closesOn = it.orEmpty() }
                TextInput(draft.most, { draft.most = it.filter { c -> c.isDigit() } }, stringResource(R.string.notice_respond_most),
                    kind = InputKind.Number, help = stringResource(R.string.notice_respond_most_help), enabled = !busy)
                problem?.let { StatusText(it, isError = true) }
            }
        }
    }
}

/**
 * The responding part of a notice's page: what is asked and until when, the person's own response (or Respond), and
 * for whoever posts, everyone's responses with a way to export them.
 */
@Composable
internal fun responseRows(n: BoardNotice, r: Responding, count: Int?, mine: NoticeResponse?, mineLoaded: Boolean, today: String,
                          everyone: List<NoticeResponse>?, canPost: Boolean, showAll: Boolean, onShowAll: () -> Unit,
                          onRespond: () -> Unit, onExport: () -> Unit): List<ClassicRow> = buildList {
    add(ClassicRow.Heading("h-respond", stringResource(R.string.notice_respond_heading)))
    val open = r.open(today, count ?: 0)
    add(ClassicRow.Line("respond-about", listOfNotNull(
        r.closesOn.ifBlank { null }?.let { stringResource(R.string.notice_respond_closes_on, Dates.shown(it)) },
        if (r.most > 0 && count != null) pluralStringResource(R.plurals.notice_respond_places_left, (r.most - count).coerceAtLeast(0),
            (r.most - count).coerceAtLeast(0), r.most) else null
    ).joinToString(" ").ifBlank { stringResource(R.string.notice_respond_no_close) }))
    when {
        !mineLoaded -> add(ClassicRow.Line("mine-loading", stringResource(R.string.working)))
        mine != null -> {
            add(ClassicRow.Line("mine", stringResource(R.string.notice_respond_sent_on, Dates.shown(mine.changedOn.ifBlank { mine.on }))))
            responseLines(mine, r).forEachIndexed { i, line -> add(ClassicRow.Line("mine-$i", line)) }
            if (r.changeable(today)) add(ClassicRow.Action("respond", stringResource(R.string.notice_respond_change), onClick = onRespond))
        }
        open -> add(ClassicRow.Action("respond", stringResource(R.string.notice_respond_now), ClassicRow.FILLED, onClick = onRespond))
        else -> add(ClassicRow.Line("closed", stringResource(R.string.notice_respond_closed_now)))
    }
    if (canPost) {
        val all = everyone
        add(ClassicRow.Heading("h-responses", if (all == null) stringResource(R.string.notice_responses_loading)
            else pluralStringResource(R.plurals.notice_responses_heading, all.size, all.size)))
        if (!all.isNullOrEmpty()) {
            add(ClassicRow.Action("responses-show", stringResource(if (showAll) R.string.notice_responses_hide else R.string.notice_responses_show), onClick = onShowAll))
            if (showAll) all.forEach { one ->
                add(ClassicRow.Item("resp-${one.email}", one.name.ifBlank { one.email },
                    (listOf(stringResource(R.string.notice_respond_sent_on, Dates.shown(one.changedOn.ifBlank { one.on })))+ responseLines(one, r)).joinToString(" ")))
            }
            add(ClassicRow.Action("responses-export", stringResource(R.string.notice_responses_export), onClick = onExport))
        }
    }
}

/** A response as lines: each detail from the record, then each answer ("Phone: 7771234"). */
@Composable
private fun responseLines(one: NoticeResponse, r: Responding): List<String> =
    one.record.filter { it.second.isNotBlank() }.map { (label, value) -> "$label: $value" } +
        r.questions.mapNotNull { q -> one.values[q.id]?.let { shownValue(q, it) }?.let { "${q.shown}: $it" } }

/** Everyone's responses as a table for Excel: name, when, each detail from the record, each question. */
@Composable
internal fun responsesTable(all: List<NoticeResponse>, r: Responding, memberForm: MemberForm): List<List<String>> {
    val details = r.fromRecord.mapNotNull { memberForm.field(it)?.label }
    val header = listOf(stringResource(R.string.member_name), stringResource(R.string.notice_responses_col_on)) + details + r.questions.map { it.label }
    return listOf(header) + all.map { one ->
        val record = one.record.toMap()
        listOf(one.name.ifBlank { one.email }, one.changedOn.ifBlank { one.on }) + details.map { record[it].orEmpty() } +
            r.questions.map { q -> one.values[q.id]?.let { mv.mns.ngo.data.FormField.answerText(it) }.orEmpty() }
    }
}

/**
 * Sending or changing one's own response: the details from one's own record, shown as they will be sent (changed in
 * My details, not here), then the notice's questions, answered like any form in the app.
 */
@Composable
internal fun NoticeRespondPage(n: BoardNotice, r: Responding, memberForm: MemberForm, myRecord: Map<String, Any>?, hasRecord: Boolean,
                               mine: NoticeResponse?, busy: Boolean, notice: Notice?, onSend: (List<Pair<String, String>>, Map<String, Any>) -> Unit,
                               onCancel: () -> Unit) {
    val form = r.form
    val answers = rememberSaveable(saver = answersSaver) {
        mutableStateMapOf<String, Any?>().apply { mine?.values?.forEach { (id, value) -> put(id, asAnswer(value)) } }
    }
    val errors = remember { mutableStateMapOf<String, Int>() }
    val focuses = remember { mutableMapOf<String, InputFocus>() }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedFrom by remember { mutableStateOf<String?>(null) }
    val pickFocus = remember { FocusRequester() }
    fun answer(field: FormField, value: Any?) {
        answers[field.id] = value
        errors.remove(field.id)
        // A choice the new answer no longer offers (an island of another atoll) is cleared.
        form.inUse.filter { it.choicesFrom != null }.forEach { other ->
            val chosen = answers[other.id] as? String
            if (!chosen.isNullOrEmpty() && chosen !in form.options(other, answers)) answers.remove(other.id)
        }
    }
    picking?.let { id -> form.field(id) }?.let { field ->
        BackHandler { pickedFrom = field.id; picking = null }
        val options = if (field.type == FieldType.Country) Countries.all() else form.options(field, answers).map { it to field.shownChoice(it) }
        ChoicePage(field.shown, options, answers[field.id] as? String, if (field.required) null else stringResource(R.string.field_not_chosen),
            onPick = { answer(field, it.ifEmpty { null }); pickedFrom = field.id; picking = null },
            onCancel = { pickedFrom = field.id; picking = null })
        return
    }
    BackHandler(enabled = !busy, onBack = onCancel)
    // The details as they are on the record now, in the words people read.
    val record = r.fromRecord.mapNotNull { id -> memberForm.field(id) }.map { f ->
        f.label to (myRecord?.get(f.id)?.let { shownValue(f, it) }.orEmpty())
    }
    val shownRecord = r.fromRecord.mapNotNull { id -> memberForm.field(id) }.map { f -> f.shown to (myRecord?.get(f.id)?.let { shownValue(f, it) }.orEmpty()) }
    Page(top = { NoticeHeading(stringResource(if (mine == null) R.string.notice_respond_now else R.string.notice_respond_change)) }) {
        Text(n.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 4.dp))
        if (record.isNotEmpty()) {
            SectionTitle(stringResource(R.string.notice_respond_your_details))
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(if (hasRecord) R.string.notice_respond_details_help else R.string.notice_respond_no_record),
                        style = MaterialTheme.typography.bodyMedium)
                    shownRecord.forEach { (label, value) ->
                        Text("$label: ${value.ifBlank { stringResource(R.string.member_not_given) }}", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
        val asked = form.inUse.filter { form.shows(it, answers) }
        if (asked.isNotEmpty()) SectionTitle(stringResource(R.string.notice_respond_questions_heading))
        asked.forEach { field ->
            Section {
                Column(Modifier.padding(vertical = 8.dp)) {
                    FieldAnswer(
                        field = field,
                        options = form.options(field, answers),
                        value = answers[field.id],
                        error = errors[field.id]?.let { stringResource(it) },
                        enabled = !busy,
                        focus = focuses.getOrPut(field.id) { InputFocus() },
                        pickModifier = if (field.id == pickedFrom) Modifier.focusRequester(pickFocus) else Modifier,
                        onPick = { picking = field.id }
                    ) { answer(field, it) }
                }
            }
        }
        notice?.let { StatusText(it.spoken(), it.isError) }
        Button(onClick = {
            errors.clear()
            asked.forEach { f -> FieldInput.problem(f, answers[f.id])?.let { errors[f.id] = it } }
            val first = asked.firstOrNull { it.id in errors }
            if (first != null) focuses[first.id]?.request()
            else onSend(record, asked.associate { it.id to FieldInput.stored(it, answers[it.id]) }.filterValues { it != null }.mapValues { it.value!! })
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (mine == null) R.string.notice_respond_send else R.string.notice_respond_save))
        }
        if (errors.isNotEmpty()) StatusText(stringResource(R.string.member_check_answers), isError = true)
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.notice_cancel))
        }
    }
    // Back from choosing an answer on its own page: focus returns to that question.
    LaunchedEffect(pickedFrom) { if (pickedFrom != null) runCatching { pickFocus.requestFocus() } }
}
