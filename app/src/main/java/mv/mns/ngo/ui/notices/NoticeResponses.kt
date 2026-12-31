package mv.mns.ngo.ui.notices

import mv.mns.ngo.ui.inOwnDirection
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
    var canChange by mutableStateOf(start?.canChange ?: true)
    var files by mutableStateOf(start?.files ?: 0)
    var filesAsk by mutableStateOf(start?.filesAsk.orEmpty())
    var fileRequired by mutableStateOf(start?.fileRequired ?: false)
    var joinsClasses by mutableStateOf(start?.joinsClasses.orEmpty())
    var sharedWith by mutableStateOf(start?.sharedWith.orEmpty().toSet())

    /** Everything set here, to tell whether anything was changed. */
    fun state(): List<Any?> = listOf(on, fromRecord, questions, closesOn, most, canChange, files, filesAsk, fileRequired, joinsClasses, sharedWith)

    /** Back to [r] as saved (someone else's change taken in while the notice was open). */
    fun reset(r: Responding?) {
        on = r != null; fromRecord = r?.fromRecord.orEmpty().toSet(); questions = r?.questions.orEmpty(); closesOn = r?.closesOn.orEmpty()
        most = r?.most?.takeIf { it > 0 }?.toString().orEmpty(); canChange = r?.canChange ?: true; files = r?.files ?: 0
        filesAsk = r?.filesAsk.orEmpty(); fileRequired = r?.fileRequired ?: false; joinsClasses = r?.joinsClasses.orEmpty()
        sharedWith = r?.sharedWith.orEmpty().toSet()
    }

    /** Starts from what an earlier notice asked (its details, questions and files); the last day and the most are its own. */
    fun copyFrom(r: Responding) {
        fromRecord = r.fromRecord.toSet(); questions = r.questions.filter { !it.retired }
        canChange = r.canChange; files = r.files; filesAsk = r.filesAsk; fileRequired = r.fileRequired
    }

    /** What is asked, in the record's order; null when nothing is asked (it needs a detail or a question). */
    fun made(form: MemberForm): Responding? = if (!on) null else Responding(
        fromRecord = form.inUse.map { it.id }.filter { it in fromRecord },
        questions = questions,
        closesOn = closesOn,
        most = most.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0,
        canChange = canChange,
        files = files.coerceIn(0, Responding.MAX_FILES),
        filesAsk = if (files > 0) filesAsk.trim() else "",
        fileRequired = files > 0 && fileRequired,
        joinsClasses = joinsClasses,
        sharedWith = sharedWith.toList().take(Responding.MAX_SHARED)
    )

    /** Why it cannot be saved yet (a text resource), or null. */
    fun problem(form: MemberForm): Int? = when {
        !on -> null
        // Asking to join a class needs nothing more: who responds is known.
        made(form)!!.let { it.joinsClasses.isEmpty() && it.fromRecord.isEmpty() && it.questions.none { q -> !q.retired } && it.files == 0 } ->
            R.string.notice_respond_error_nothing
        most.isNotBlank() && most.trim().toIntOrNull()?.takeIf { it > 0 } == null -> R.string.notice_respond_error_most
        else -> null
    }
}

/** The part of the notice form that asks for responses: on or off, then what is asked. */
@Composable
internal fun RespondingSection(draft: RespondingDraft, memberForm: MemberForm, busy: Boolean, problem: String?,
                               onAddQuestion: () -> Unit, onChangeQuestion: (String) -> Unit,
                               /** Earlier notices that asked for responses, to start from their questions. */
                               earlier: List<BoardNotice> = emptyList(),
                               /** Classes this person looks after, which those who respond may ask to join (id to name). */
                               classes: List<Pair<String, String>> = emptyList(),
                               /** Committees and teams the responses may also be shared with (id to name). */
                               committees: List<Pair<String, String>> = emptyList(),
                               /** The committee posts only forms or class openings: responses are always asked. */
                               mustAsk: Boolean = false) {
    SectionTitle(stringResource(R.string.notice_respond_heading))
    Section {
        if (mustAsk) LaunchedEffect(Unit) { draft.on = true }
        mv.mns.ngo.ui.CheckRow(stringResource(R.string.notice_respond_ask),
            stringResource(if (mustAsk) R.string.notice_respond_ask_always else R.string.notice_respond_ask_help), draft.on, !busy && !mustAsk) {
            draft.on = it
        }
        if (draft.on) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Classes opened for joining (owner, 2026-12-03; several, 2026-12-07): each response is a request to join
                // the ones its sender picks, added from the responses. A class no longer offered stays while chosen.
                if (classes.isNotEmpty() || draft.joinsClasses.isNotEmpty()) {
                    val offered = classes + draft.joinsClasses.filter { c -> classes.none { it.first == c.first } }
                    MultiDropDownChoice(stringResource(R.string.notice_respond_joins_class), offered,
                        draft.joinsClasses.map { it.first }.toSet(), enabled = !busy) { ids ->
                        draft.joinsClasses = offered.filter { it.first in ids }
                    }
                    Text(stringResource(R.string.notice_respond_joins_help), style = MaterialTheme.typography.bodyMedium)
                }
                // Responses seen by a committee too (owner, 2026-12-07): a class committee accepts the students who apply.
                if (committees.isNotEmpty() || draft.sharedWith.isNotEmpty()) {
                    MultiDropDownChoice(stringResource(R.string.notice_respond_shared_with), committees, draft.sharedWith, enabled = !busy) { ids ->
                        draft.sharedWith = ids.take(Responding.MAX_SHARED).toSet()
                    }
                    Text(stringResource(R.string.notice_respond_shared_with_help), style = MaterialTheme.typography.bodyMedium)
                }
                // The same questions as an earlier notice (a yearly T-shirt registration) in one choice.
                if (earlier.isNotEmpty()) {
                    mv.mns.ngo.ui.DropDownChoice(stringResource(R.string.notice_respond_copy), listOf("" to stringResource(R.string.notice_respond_copy_none)) +
                        earlier.map { it.id to it.title }, "", enabled = !busy) { id ->
                        earlier.firstOrNull { it.id == id }?.responding?.let { draft.copyFrom(it) }
                    }
                }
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
                // Files: a CV, a letter, a photo; PDF or picture.
                mv.mns.ngo.ui.DropDownChoice(stringResource(R.string.notice_respond_files),
                    (0..Responding.MAX_FILES).map { it.toString() to if (it == 0) stringResource(R.string.notice_respond_files_none)
                        else pluralStringResource(R.plurals.notice_respond_files_up_to, it, it) },
                    draft.files.toString(), enabled = !busy) { draft.files = it.toInt() }
                if (draft.files > 0) {
                    TextInput(draft.filesAsk, { draft.filesAsk = it }, stringResource(R.string.notice_respond_files_ask),
                        help = stringResource(R.string.notice_respond_files_ask_help), enabled = !busy)
                }
                DateChoice(stringResource(R.string.notice_respond_closes), draft.closesOn.ifEmpty { null }, enabled = !busy) { draft.closesOn = it.orEmpty() }
                TextInput(draft.most, { draft.most = it.filter { c -> c.isDigit() } }, stringResource(R.string.notice_respond_most),
                    kind = InputKind.Number, help = stringResource(R.string.notice_respond_most_help), enabled = !busy)
                problem?.let { StatusText(it, isError = true) }
            }
            if (draft.files > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                mv.mns.ngo.ui.CheckRow(stringResource(R.string.notice_respond_file_required), null, draft.fileRequired, !busy) { draft.fileRequired = it }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            mv.mns.ngo.ui.CheckRow(stringResource(R.string.notice_respond_can_change), stringResource(R.string.notice_respond_can_change_help),
                draft.canChange, !busy) { draft.canChange = it }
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
                          onRespond: () -> Unit, onExport: () -> Unit, onOpenResponse: (NoticeResponse) -> Unit = {},
                          /** False for someone who sees it without being among those asked (a group's monitor). */
                          canRespond: Boolean = true,
                          /** Where one's own response stands, and everyone's (by email), as far as known. */
                          myHandling: mv.mns.ngo.data.ResponseHandling? = null,
                          handlings: Map<String, mv.mns.ngo.data.ResponseHandling> = emptyMap()): List<ClassicRow> = buildList {
    add(ClassicRow.Heading("h-respond", stringResource(R.string.notice_respond_heading)))
    val open = r.open(today, count ?: 0)
    add(ClassicRow.Line("respond-about", listOfNotNull(
        r.closesOn.ifBlank { null }?.let { stringResource(R.string.notice_respond_closes_on, Dates.shown(it)) },
        if (r.most > 0 && count != null) pluralStringResource(R.plurals.notice_respond_places_left, (r.most - count).coerceAtLeast(0),
            (r.most - count).coerceAtLeast(0), r.most) else null
    ).joinToString(" ").ifBlank { stringResource(R.string.notice_respond_no_close) }))
    when {
        !mineLoaded -> add(ClassicRow.Line("mine-loading", stringResource(R.string.working), tone = ClassicRow.WAIT))
        mine != null -> {
            add(ClassicRow.Line("mine", stringResource(R.string.notice_respond_sent_on, Dates.shown(mine.changedOn.ifBlank { mine.on }))))
            myHandling?.let { add(ClassicRow.Line("mine-status", handlingSaid(it), tone = handlingTone(it))) }
            responseLines(mine, r).forEachIndexed { i, line -> add(ClassicRow.Line("mine-$i", line)) }
            if (r.changeable(today)) add(ClassicRow.Action("respond", stringResource(R.string.notice_respond_change), onClick = onRespond))
        }
        !canRespond -> Unit
        open -> add(ClassicRow.Action("respond", stringResource(R.string.notice_respond_now), ClassicRow.FILLED, onClick = onRespond))
        else -> add(ClassicRow.Line("closed", stringResource(R.string.notice_respond_closed_now)))
    }
    if (canPost) {
        val all = everyone
        add(ClassicRow.Heading("h-responses", if (all == null) stringResource(R.string.notice_responses_loading)
            else pluralStringResource(R.plurals.notice_responses_heading, all.size, all.size)))
        if (!all.isNullOrEmpty()) {
            // How many wait, are being handled, and are done, when anyone has followed them up.
            if (handlings.values.any { it.status != mv.mns.ngo.data.ResponseHandling.RECEIVED }) {
                val by = all.groupingBy { (handlings[it.email] ?: mv.mns.ngo.data.ResponseHandling()).status }.eachCount()
                add(ClassicRow.Line("responses-standing", stringResource(R.string.notice_handling_counts,
                    by[mv.mns.ngo.data.ResponseHandling.RECEIVED] ?: 0, by[mv.mns.ngo.data.ResponseHandling.HANDLING] ?: 0,
                    by[mv.mns.ngo.data.ResponseHandling.DONE] ?: 0)))
            }
            add(ClassicRow.Action("responses-show", stringResource(if (showAll) R.string.notice_responses_hide else R.string.notice_responses_show), onClick = onShowAll))
            if (showAll) all.forEach { one ->
                // Name and day only (independent review, 2026-11-17: every answer in one item was too long to hear);
                // the response opens with all of it.
                add(ClassicRow.Item("resp-${one.email}", one.name.ifBlank { one.email },
                    stringResource(R.string.notice_respond_sent_on, Dates.shown(one.changedOn.ifBlank { one.on })) +
                        (handlings[one.email]?.let { " " + handlingSaid(it) } ?: ""),
                    stringResource(R.string.org_open), onClick = { onOpenResponse(one) }))
            }
            add(ClassicRow.Action("responses-export", stringResource(R.string.notice_responses_export), onClick = onExport))
        }
    }
}

/** The classes [one] asks to join, of those the notice opens (a response from before choosing: the one it opened). */
internal fun askedClasses(one: NoticeResponse, r: Responding): List<Pair<String, String>> =
    if (one.classes.isEmpty()) r.joinsClasses.take(1).takeIf { r.joinsClasses.size == 1 }.orEmpty()
    else r.joinsClasses.filter { it.first in one.classes }

/** A response as lines: the classes asked to join, each detail from the record, then each answer ("Phone: 7771234"). */
@Composable
private fun responseLines(one: NoticeResponse, r: Responding): List<String> =
    listOfNotNull(askedClasses(one, r).takeIf { it.isNotEmpty() }?.let { c ->
        stringResource(R.string.notice_response_asks_classes, c.joinToString(", ") { it.second }) }) +
    one.record.filter { it.second.isNotBlank() }.map { (label, value) -> "$label: $value" } +
        r.questions.mapNotNull { q -> one.values[q.id]?.let { shownValue(q, it) }?.let { "${q.shown}: $it" } }

/** Everyone's responses as a table for Excel: name, when, each detail from the record, each question. */
@Composable
internal fun responsesTable(all: List<NoticeResponse>, r: Responding, memberForm: MemberForm): List<List<String>> {
    val details = r.fromRecord.mapNotNull { memberForm.field(it)?.label }
    // The classes each asks to join, when the notice opens more than one (owner, 2026-12-07).
    val classesColumn = r.joinsClasses.size > 1
    val header = listOf(stringResource(R.string.member_name), stringResource(R.string.notice_responses_col_on)) +
        listOfNotNull(stringResource(R.string.notice_responses_col_classes).takeIf { classesColumn }) + details + r.questions.map { it.label }
    return listOf(header) + all.map { one ->
        val record = one.record.toMap()
        listOf(one.name.ifBlank { one.email }, one.changedOn.ifBlank { one.on }) +
            listOfNotNull(askedClasses(one, r).joinToString(", ") { it.second }.takeIf { classesColumn }) + details.map { record[it].orEmpty() } +
            r.questions.map { q -> one.values[q.id]?.let { mv.mns.ngo.data.FormField.answerText(it) }.orEmpty() }
    }
}

/**
 * Sending or changing one's own response: the details from one's own record, shown as they will be sent (changed in
 * My details, not here), then the notice's questions, answered like any form in the app.
 */
@Composable
internal fun NoticeRespondPage(n: BoardNotice, r: Responding, memberForm: MemberForm, myRecord: Map<String, Any>?, hasRecord: Boolean,
                               mine: NoticeResponse?, busy: Boolean, notice: Notice?,
                               /** The details, the answers, and the classes asked to join (ids). */
                               onSend: (List<Pair<String, String>>, Map<String, Any>, List<String>) -> Unit,
                               onCancel: () -> Unit,
                               /** The files sent with it so far, adding one, and opening one. */
                               files: List<mv.mns.ngo.data.ResponseFile> = emptyList(), onAddFile: () -> Unit = {},
                               onOpenFile: (mv.mns.ngo.data.ResponseFile) -> Unit = {}, focusFiles: Boolean = false) {
    val form = r.form
    val answers = rememberSaveable(saver = answersSaver) {
        mutableStateMapOf<String, Any?>().apply { mine?.values?.forEach { (id, value) -> put(id, asAnswer(value)) } }
    }
    val errors = remember { mutableStateMapOf<String, Int>() }
    val focuses = remember { mutableMapOf<String, InputFocus>() }
    // The classes asked to join (owner, 2026-12-07: one or more of those the notice opens); one opened is asked by itself.
    val offered = r.joinsClasses
    var chosenClasses by rememberSaveable { mutableStateOf(
        (mine?.classes?.filter { id -> offered.any { it.first == id } }?.takeIf { it.isNotEmpty() }
            ?: offered.singleOrNull()?.let { listOf(it.first) } ?: emptyList()).joinToString("\n")) }
    val classIds = chosenClasses.split('\n').filter { it.isNotEmpty() }
    var classMissing by remember { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedFrom by remember { mutableStateOf<String?>(null) }
    val pickFocus = remember { FocusRequester() }
    val filesFocus = remember { FocusRequester() }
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
        Text(n.title, style = MaterialTheme.typography.titleMedium.inOwnDirection(), modifier = Modifier.padding(horizontal = 4.dp))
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
        if (offered.size == 1) Text(stringResource(R.string.notice_respond_asks_class, offered.first().second),
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        if (offered.size > 1) {
            SectionTitle(stringResource(R.string.notice_respond_which_classes))
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MultiDropDownChoice(stringResource(R.string.notice_respond_which_classes), offered, classIds.toSet(), enabled = !busy) { ids ->
                        chosenClasses = offered.map { it.first }.filter { it in ids }.joinToString("\n"); classMissing = false
                    }
                    if (classMissing) StatusText(stringResource(R.string.notice_respond_class_missing), isError = true)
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
        // Files (a CV, a letter): each opens to be seen or taken off; a new one is attached at once.
        var fileMissing by remember { mutableStateOf(false) }
        if (r.files > 0) {
            SectionTitle(stringResource(R.string.notice_respond_files_heading))
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(listOfNotNull(r.filesAsk.trim().ifBlank { null }?.let { if (it.last() in ".?!:؟") it else "$it." }, pluralStringResource(R.plurals.notice_respond_files_count, r.files, files.size, r.files),
                        if (r.fileRequired) stringResource(R.string.notice_respond_file_required_said) else null).joinToString(" "),
                        style = MaterialTheme.typography.bodyLarge)
                    files.forEach { f ->
                        OutlinedButton(onClick = { onOpenFile(f) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.notice_respond_file_open, f.name))
                        }
                    }
                    if (files.size < r.files) OutlinedButton(onClick = onAddFile, enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).let { if (focusFiles) it.focusRequester(filesFocus) else it }) {
                        Text(stringResource(R.string.notice_respond_file_add))
                    }
                    if (fileMissing) StatusText(stringResource(R.string.notice_respond_file_needed), isError = true)
                }
            }
        }
        notice?.let { StatusText(it.spoken(), it.isError) }
        Button(onClick = {
            errors.clear()
            asked.forEach { f -> FieldInput.problem(f, answers[f.id])?.let { errors[f.id] = it } }
            fileMissing = r.fileRequired && files.isEmpty()
            classMissing = offered.isNotEmpty() && classIds.isEmpty()
            val first = asked.firstOrNull { it.id in errors }
            if (first != null) focuses[first.id]?.request()
            else if (fileMissing || classMissing) Unit
            else onSend(record, asked.associate { it.id to FieldInput.stored(it, answers[it.id]) }.filterValues { it != null }.mapValues { it.value!! }, classIds)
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
    LaunchedEffect(focusFiles) { if (focusFiles) runCatching { filesFocus.requestFocus() } }
}

/** One person's response, for whoever posted: who, when, each detail and answer, and the files they sent to open. */
@Composable
internal fun ResponsePage(one: NoticeResponse, r: Responding, files: List<mv.mns.ngo.data.ResponseFile>?, onOpenFile: (mv.mns.ngo.data.ResponseFile) -> Unit,
                          onBack: () -> Unit, focusId: String? = null,
                          /** Adds them to one of the classes they asked to join (its id); null when not offered here. */
                          onAddToClass: ((String) -> Unit)? = null, busy: Boolean = false, said: mv.mns.ngo.ui.Notice? = null,
                          /** Where it stands, and saying so (null: not offered here). [myEmail]: to offer taking it. */
                          handling: mv.mns.ngo.data.ResponseHandling? = null, myEmail: String = "",
                          onStatus: ((String) -> Unit)? = null, onTake: (() -> Unit)? = null) {
    BackHandler(onBack = onBack)
    val rows = buildList {
        add(ClassicRow.Line("who", listOf(one.email, stringResource(R.string.notice_respond_sent_on, Dates.shown(one.on)),
            one.changedOn.ifBlank { null }?.let { stringResource(R.string.notice_response_changed_on, Dates.shown(it)) }).filterNotNull().joinToString(" ")))
        said?.let { add(ClassicRow.Line("said", it.spoken(), it.isError, live = true)) }
        responseLines(one, r).forEachIndexed { i, line -> add(ClassicRow.Line("l-$i", line)) }
        if (handling != null) {
            add(ClassicRow.Heading("h-status", stringResource(R.string.notice_handling_heading)))
            add(ClassicRow.Line("status", handlingSaid(handling), tone = handlingTone(handling)))
            if (onStatus != null) add(ClassicRow.Choice("status-choice", stringResource(R.string.notice_handling_status),
                mv.mns.ngo.data.ResponseHandling.ALL.map { it to stringResource(handlingWord(it)) }, handling.status) { if (!busy) onStatus(it) })
            if (onTake != null && !handling.handler.equals(myEmail, ignoreCase = true))
                add(ClassicRow.Action("take", stringResource(R.string.notice_handling_take), enabled = !busy) { onTake() })
        }
        if (onAddToClass != null) askedClasses(one, r).forEach { (id, name) ->
            add(ClassicRow.Action("add-class-$id", stringResource(R.string.notice_response_add_to_class, name), ClassicRow.FILLED, enabled = !busy) { onAddToClass(id) })
        }
        if (r.files > 0) {
            add(ClassicRow.Heading("h-files", stringResource(R.string.notice_respond_files_heading)))
            when {
                files == null -> add(ClassicRow.Line("files-loading", stringResource(R.string.working), tone = ClassicRow.WAIT))
                files.isEmpty() -> add(ClassicRow.Line("files-none", stringResource(R.string.notice_response_no_files), tone = ClassicRow.EMPTY))
                else -> files.forEach { f -> add(ClassicRow.Action("file-${f.id}", stringResource(R.string.notice_respond_file_open, f.name)) { onOpenFile(f) }) }
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.notice_response_back), onClick = onBack))
    }
    mv.mns.ngo.ui.ClassicPage(top = { NoticeHeading(one.name.ifBlank { one.email }) }, rows = rows, focusId = focusId)
}

private fun handlingWord(status: String) = when (status) {
    mv.mns.ngo.data.ResponseHandling.HANDLING -> R.string.notice_handling_handling
    mv.mns.ngo.data.ResponseHandling.DONE -> R.string.notice_handling_done
    else -> R.string.notice_handling_received
}

private fun handlingTone(h: mv.mns.ngo.data.ResponseHandling) =
    if (h.status == mv.mns.ngo.data.ResponseHandling.DONE) ClassicRow.GOOD else ClassicRow.PLAIN

/** "Being handled by Mariyam." / "Done." / "Received." */
@Composable
internal fun handlingSaid(h: mv.mns.ngo.data.ResponseHandling): String = when {
    h.status == mv.mns.ngo.data.ResponseHandling.HANDLING && h.handlerName.isNotBlank() -> stringResource(R.string.notice_handling_by, h.handlerName)
    h.status == mv.mns.ngo.data.ResponseHandling.DONE && h.handlerName.isNotBlank() -> stringResource(R.string.notice_handling_done_by, h.handlerName)
    else -> stringResource(handlingWord(h.status)) + "."
}

/** A response file as the finance paper page shows it (seen, read aloud, shared), without a finance kind. */
internal fun asPaper(f: mv.mns.ngo.data.ResponseFile): mv.mns.ngo.data.FinanceDocument =
    mv.mns.ngo.data.FinanceDocument(f.id, mv.mns.ngo.data.FinanceDocument.OTHER, f.type, f.name, f.size, f.pieces, "", "", "", "", f.on)
