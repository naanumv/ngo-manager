package mv.mns.ngo.ui.classes

import androidx.activity.compose.BackHandler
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
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.ExcuseRequest
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/** "Tuesday, 8 Dec 2026: sick. Accepted: get well soon." */
@Composable
internal fun excuseWords(e: ExcuseRequest, withName: Boolean): String = listOfNotNull(
    if (withName) (if (e.teacher) stringResource(R.string.class_excuse_teacher, e.name) else e.name) else null,
    stringResource(R.string.calendar_day_said, Dates.shown(e.date), e.reason),
    stringResource(when (e.status) {
        ExcuseRequest.ACCEPTED -> R.string.class_excuse_accepted
        ExcuseRequest.DECLINED -> R.string.class_excuse_declined
        else -> R.string.class_excuse_waiting
    }) + (e.answer.ifBlank { null }?.let { ": $it" } ?: "")
).joinToString(". ")

/**
 * A student asks to be excused from a coming class (owner, 2026-12-03): the day and why; their teacher is told and
 * answers. Changed or taken back while it is not answered.
 */
@Composable
internal fun AskExcusePage(c: SchoolClass, existing: ExcuseRequest?, startDate: String, busy: Boolean, notice: Notice?,
                           onAsk: (date: String, reason: String) -> Unit, onWithdraw: (() -> Unit)?, onBack: () -> Unit,
                           /** Asked by a teacher: those who look after the class answer (and arrange cover). */
                           teacher: Boolean = false) {
    var date by rememberSaveable { mutableStateOf(existing?.date ?: startDate) }
    var reason by rememberSaveable { mutableStateOf(existing?.reason.orEmpty()) }
    var checked by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = !busy, onBack = onBack)
    val problem = when {
        date < Conditions.today() -> R.string.class_excuse_error_past
        reason.isBlank() -> R.string.class_excuse_error_reason
        else -> null
    }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { ClassHeading(stringResource(R.string.class_excuse_ask)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            notice != null -> StatusText(notice.spoken(), notice.isError, paragraph)
        }
        Text(stringResource(if (teacher) R.string.class_excuse_ask_help_teacher else R.string.class_excuse_ask_help, c.name), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        Section {
            DateChoice(stringResource(R.string.class_change_day), date, enabled = !busy) { picked -> picked?.let { date = it } }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.padding(16.dp)) {
                TextInput(reason, { reason = it }, stringResource(R.string.class_excuse_reason), enabled = !busy,
                    help = stringResource(R.string.class_session_reason_help))
            }
        }
        if (checked && problem != null) StatusText(stringResource(problem), isError = true, paragraph)
        Button(onClick = { checked = true; if (problem == null) onAsk(date, reason.trim()) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_excuse_send)) }
        if (onWithdraw != null) OutlinedButton(onClick = onWithdraw, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.class_excuse_withdraw))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/**
 * Requests to be excused, for the class's teachers and those who look after it: waiting ones first, each answered on
 * its own page (accepted, that day's marking starts the student as excused with the reason).
 */
@Composable
internal fun ExcusesArea(orgId: String, c: SchoolClass, requests: List<ExcuseRequest>?, actor: Actor, source: ClassesSource, onBack: () -> Unit,
                         /** Looks after the class: only they answer its teachers' requests (a teacher reads them). */
                         manages: Boolean = true) {
    var open by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var backFrom by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val one = requests?.firstOrNull { it.id == open }
    if (one != null) {
        var answer by rememberSaveable(one.id) { mutableStateOf(one.answer) }
        val done = { backFrom = "e-${one.id}"; open = null }
        BackHandler(enabled = !busy, onBack = done)
        fun decide(accepted: Boolean) {
            busy = true; notice = null
            // Kept with who answered: their name as the class knows them, else their email.
            val by = c.teachers.firstOrNull { it.email == actor.email }?.name ?: actor.email
            scope.launch {
                when (val r = source.answerExcuse(orgId, c, one, accepted, answer, by, actor)) {
                    ActionResult.Done -> { done(); notice = Notice(if (accepted) R.string.class_excuse_accepted_now else R.string.class_excuse_declined_now, isError = false) }
                    is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                }
                busy = false
            }
        }
        val paragraph = Modifier.padding(horizontal = 4.dp)
        Page(top = { ClassHeading(one.name) }) {
            when {
                busy -> StatusText(stringResource(R.string.working), isError = false, paragraph)
                notice != null -> StatusText(notice!!.spoken(), notice!!.isError, paragraph)
            }
            Text(excuseWords(one, withName = false), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
            if (one.answeredBy.isNotBlank()) Text(stringResource(R.string.class_excuse_answered_by, one.answeredBy), style = MaterialTheme.typography.bodyLarge,
                modifier = paragraph)
            if (one.teacher && !manages) Text(stringResource(R.string.class_excuse_teacher_answered_by), style = MaterialTheme.typography.bodyLarge,
                modifier = paragraph)
            else {
                Section {
                    Column(Modifier.padding(16.dp)) {
                        TextInput(answer, { answer = it }, stringResource(R.string.class_excuse_answer), enabled = !busy,
                            help = stringResource(if (one.teacher) R.string.class_excuse_answer_help_teacher else R.string.class_excuse_answer_help))
                    }
                }
                Button(onClick = { decide(true) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.class_excuse_accept))
                }
                OutlinedButton(onClick = { decide(false) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.class_excuse_decline))
                }
            }
            OutlinedButton(onClick = done, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_back)) }
        }
        return
    }
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val today = Conditions.today()
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (requests == null) add(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
        val (waiting, answered) = requests.orEmpty().partition { it.status == ExcuseRequest.ASKED }
        if (requests != null && requests.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.class_excuses_none), tone = ClassicRow.EMPTY))
        listOf(R.string.class_excuses_waiting to waiting.sortedBy { it.date },
            R.string.class_excuses_answered to answered.sortedByDescending { it.date }).forEach { (title, items) ->
            if (items.isEmpty()) return@forEach
            add(ClassicRow.Heading("h-$title", stringResource(title)))
            items.forEach { e ->
                add(ClassicRow.Item("e-${e.id}", excuseWords(e, withName = true), if (e.date < today) stringResource(R.string.class_excuse_past) else null,
                    openWord) { open = e.id; notice = null })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.class_excuses_heading, c.name)) }, rows = rows, focusId = backFrom)
}
