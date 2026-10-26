package mv.mns.ngo.ui.meetings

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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.FollowUp
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.MeetingsSource
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.access.quorumWords
import mv.mns.ngo.ui.spoken

/** A group's meetings as loaded from the server. */
sealed interface MeetingsList {
    data object Loading : MeetingsList
    data class Loaded(val list: List<Meeting>) : MeetingsList
    data class Problem(val message: Int) : MeetingsList
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

@Composable
private fun kindName(kind: String): String = stringResource(
    when (kind) {
        Meeting.SPECIAL -> R.string.meeting_kind_special
        Meeting.ANNUAL -> R.string.meeting_kind_annual
        Meeting.OTHER -> R.string.meeting_kind_other
        else -> R.string.meeting_kind_ordinary
    }
)

/** "Quorum met: 30 present, 26 needed", or not met; null when the group has no quorum. */
@Composable
private fun quorumLine(group: Group, present: Int, total: Int): String? {
    val needed = group.quorum.needed(total)
    if (needed <= 0) return null
    return stringResource(if (present >= needed) R.string.meeting_quorum_met else R.string.meeting_quorum_not_met, present, needed)
}

/** "Prepare the camp budget: Ali, by 15 Nov 2026" */
@Composable
private fun followUpWords(f: FollowUp): String = listOfNotNull(
    f.what,
    f.who.ifBlank { null },
    f.due.ifBlank { null }?.let { stringResource(R.string.follow_up_by, Dates.shown(it)) }
).joinToString(", ")

/**
 * A group's meetings: coming ones (notices) and held ones, the follow-ups still open, and one
 * meeting to plan, record or read. [people] are who can be marked present (key, name);
 * [canRecord]: in the group and allowed to record meetings.
 */
@Composable
fun MeetingsArea(
    orgId: String,
    group: Group,
    people: List<Pair<String, String>>,
    canRecord: Boolean,
    actor: Actor,
    onBack: () -> Unit,
    source: MeetingsSource = MeetingsSource()
) {
    var state by remember { mutableStateOf<MeetingsList>(MeetingsList.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<Meeting?>(null) }
    var isNew by remember { mutableStateOf(false) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    val scope = rememberCoroutineScope()
    val today = Conditions.today()

    LaunchedEffect(group.id, reload) {
        source.watchList(orgId, group.id).collect { answer ->
            state = answer.fold({ MeetingsList.Loaded(it) }, { MeetingsList.Problem(messageForDatabaseError(it)) })
        }
    }

    open?.let { meeting ->
        val close = { returnTo = meeting.id; open = null }
        BackHandler(enabled = !busy, onBack = close)
        key(meeting.id) {
            MeetingPage(meeting, group, people, canRecord, busy, notice,
                onSave = { saved ->
                    busy = true
                    notice = null
                    scope.launch {
                        when (val result = source.save(orgId, group, saved, isNew, actor)) {
                            ActionResult.Done -> { notice = Notice(R.string.meeting_saved, isError = false); returnTo = saved.id; open = null }
                            is ActionResult.Problem -> notice = Notice(result.message)
                        }
                        busy = false
                    }
                },
                onBack = close)
        }
        return
    }

    BackHandler(onBack = onBack)
    val meetings = (state as? MeetingsList.Loaded)?.list.orEmpty()
    val coming = meetings.filter { !it.held }.sortedWith(compareBy({ it.date }, { it.time }))
    val held = meetings.filter { it.held }
    val openFollowUps = held.flatMap { m -> m.followUps.filter { !it.done }.map { it to m } }
    val openLabel = stringResource(R.string.org_open)
    @Composable
    fun row(m: Meeting): ClassicRow {
        val present = m.present.count { key -> people.any { it.first == key } }
        val detail = listOfNotNull(
            kindName(m.kind).takeIf { m.kind != Meeting.ORDINARY },
            m.place.ifBlank { null },
            if (m.held) stringResource(R.string.meeting_present_count, present, people.size) else null,
            if (m.held) pluralStringResource(R.plurals.meeting_decisions_count, m.decisions.size, m.decisions.size) else null
        ).joinToString(". ")
        return ClassicRow.Item(m.id, listOf(Dates.shown(m.date), m.time, m.title).filter { it.isNotBlank() }.joinToString(", "),
            detail.ifEmpty { null }, openLabel) { notice = null; isNew = false; open = m }
    }
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (canRecord) {
            add(ClassicRow.Action("plan", stringResource(R.string.meeting_plan), ClassicRow.FILLED) {
                notice = null; isNew = true
                open = Meeting(source.newId(orgId, group.id), today, held = false)
            })
            add(ClassicRow.Action("add", stringResource(R.string.meeting_add)) {
                notice = null; isNew = true
                open = Meeting(source.newId(orgId, group.id), today, present = people.map { it.first })
            })
        }
        quorumWords(group.quorum)?.let { add(ClassicRow.Line("quorum", it)) }
        when (val s = state) {
            MeetingsList.Loading -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true))
            is MeetingsList.Problem -> {
                add(ClassicRow.Line("problem", stringResource(s.message), error = true, live = true))
                add(ClassicRow.Action("retry", stringResource(R.string.check_again)) { state = MeetingsList.Loading; reload++ })
            }
            is MeetingsList.Loaded -> {
                if (coming.isNotEmpty()) {
                    add(ClassicRow.Heading("h-coming", pluralStringResource(R.plurals.meetings_coming, coming.size, coming.size)))
                    coming.forEach { add(row(it)) }
                }
                if (openFollowUps.isNotEmpty()) {
                    add(ClassicRow.Heading("h-follow", pluralStringResource(R.plurals.follow_ups_open, openFollowUps.size, openFollowUps.size)))
                    openFollowUps.forEach { (f, m) ->
                        add(ClassicRow.Item("f-${f.id}", followUpWords(f), stringResource(R.string.follow_up_from, Dates.shown(m.date)), openLabel) {
                            notice = null; isNew = false; open = m
                        })
                    }
                }
                add(ClassicRow.Heading("count", pluralStringResource(R.plurals.meetings_count, held.size, held.size)))
                if (held.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.meetings_none)))
                held.forEach { add(row(it)) }
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_group), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.meetings_heading, group.name)) }, rows = rows, focusId = returnTo)
}

/**
 * One meeting: kind, when and where, the agenda; once held, who was there (and whether the quorum
 * was met), the decisions, the minutes and what is to be followed up. A meeting not yet held is
 * its notice. Read-only without [canRecord], except that nothing can be changed then at all.
 */
@Composable
private fun MeetingPage(
    meeting: Meeting,
    group: Group,
    people: List<Pair<String, String>>,
    canRecord: Boolean,
    busy: Boolean,
    notice: Notice?,
    onSave: (Meeting) -> Unit,
    onBack: () -> Unit
) {
    var kind by rememberSaveable { mutableStateOf(meeting.kind) }
    var held by rememberSaveable { mutableStateOf(meeting.held) }
    var date by rememberSaveable { mutableStateOf(meeting.date) }
    var time by rememberSaveable { mutableStateOf(meeting.time) }
    var title by rememberSaveable { mutableStateOf(meeting.title) }
    var place by rememberSaveable { mutableStateOf(meeting.place) }
    var agenda by rememberSaveable { mutableStateOf(meeting.agenda.joinToString("\n")) }
    // Everyone present by default when a planned meeting is marked as held.
    var present by rememberSaveable { mutableStateOf(meeting.present.ifEmpty { if (meeting.held) emptyList() else people.map { it.first } }) }
    var guests by rememberSaveable { mutableStateOf(meeting.guests.joinToString("\n")) }
    var decisions by rememberSaveable { mutableStateOf(meeting.decisions.joinToString("\n")) }
    var minutes by rememberSaveable { mutableStateOf(meeting.minutes) }
    var followUps by remember { mutableStateOf(meeting.followUps) }
    var newWhat by rememberSaveable { mutableStateOf("") }
    var newWho by rememberSaveable { mutableStateOf("") }
    var newDue by rememberSaveable { mutableStateOf("") }
    val edit = canRecord && !busy
    Page(top = { Heading(stringResource(if (held) R.string.meeting_heading else R.string.meeting_plan_heading, group.name)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        Section {
            DropDownChoice(stringResource(R.string.meeting_kind), Meeting.KINDS.map { it to kindName(it) }, kind, edit) { kind = it }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DateChoice(stringResource(R.string.meeting_date), date, enabled = edit) { if (it != null) date = it }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(time, { time = it }, stringResource(R.string.meeting_time), help = stringResource(R.string.meeting_time_help), enabled = edit)
                TextInput(title, { title = it }, stringResource(R.string.meeting_title), kind = InputKind.Words,
                    help = stringResource(R.string.meeting_title_help), enabled = edit)
                TextInput(place, { place = it }, stringResource(R.string.meeting_place), kind = InputKind.Words, enabled = edit)
                TextInput(agenda, { agenda = it }, stringResource(R.string.meeting_agenda), kind = InputKind.Lines,
                    help = stringResource(R.string.meeting_lines_help), enabled = edit)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CheckRow(stringResource(R.string.meeting_held), stringResource(R.string.meeting_held_help), held, edit) { held = it }
        }
        if (held) {
            SectionTitle(stringResource(R.string.meeting_attendance))
            Section {
                if (people.isEmpty()) {
                    Text(stringResource(R.string.meeting_no_people), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                } else {
                    MultiDropDownChoice(stringResource(R.string.meeting_present), people, present.toSet(), enabled = edit) { picked ->
                        present = people.map { it.first }.filter { it in picked }
                    }
                    quorumLine(group, present.size, people.size)?.let {
                        StatusText(it, isError = present.size < group.quorum.needed(people.size), Modifier.padding(horizontal = 16.dp))
                    }
                }
                Column(Modifier.padding(16.dp)) {
                    TextInput(guests, { guests = it }, stringResource(R.string.meeting_guests), kind = InputKind.Lines,
                        help = stringResource(R.string.meeting_lines_help), enabled = edit)
                }
            }
            SectionTitle(stringResource(R.string.meeting_outcome))
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextInput(decisions, { decisions = it }, stringResource(R.string.meeting_decisions), kind = InputKind.Lines,
                        help = stringResource(R.string.meeting_decisions_help), enabled = edit)
                    TextInput(minutes, { minutes = it }, stringResource(R.string.meeting_minutes), kind = InputKind.Lines, enabled = edit)
                }
            }
            // What is to be done after the meeting, followed up until done.
            SectionTitle(stringResource(R.string.follow_ups_heading))
            Section {
                if (followUps.isEmpty()) {
                    Text(stringResource(R.string.follow_ups_none), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                }
                followUps.forEachIndexed { index, f -> key(f.id) {
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CheckRow(followUpWords(f), stringResource(R.string.follow_up_done_help), f.done, edit) { on ->
                        followUps = followUps.map { if (it.id == f.id) it.copy(done = on) else it }
                    }
                    if (edit) {
                        val spoken = stringResource(R.string.follow_up_remove_named, f.what)
                        TextButton(onClick = { followUps = followUps.filter { it.id != f.id } },
                            modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = 48.dp).semantics { contentDescription = spoken }) {
                            Text(stringResource(R.string.follow_up_remove))
                        }
                    }
                } }
                if (edit) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextInput(newWhat, { newWhat = it }, stringResource(R.string.follow_up_what), enabled = edit)
                        TextInput(newWho, { newWho = it }, stringResource(R.string.follow_up_who), kind = InputKind.Words, enabled = edit)
                    }
                    DateChoice(stringResource(R.string.follow_up_due), newDue.ifEmpty { null }, enabled = edit) { newDue = it.orEmpty() }
                    OutlinedButton(onClick = {
                        if (newWhat.isNotBlank()) {
                            followUps = followUps + FollowUp(FollowUp.newId(), newWhat.trim(), newWho.trim(), newDue)
                            newWhat = ""; newWho = ""; newDue = ""
                        }
                    }, enabled = edit, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.follow_up_add))
                    }
                }
            }
        }
        if (canRecord) {
            Button(onClick = {
                onSave(meeting.copy(kind = kind, held = held, date = date, time = time.trim(), title = title.trim(), place = place.trim(),
                    agenda = Meeting.lines(agenda), present = if (held) present else emptyList(), guests = Meeting.lines(guests),
                    decisions = Meeting.lines(decisions), minutes = minutes.trim(), followUps = followUps))
            }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.access_save_button))
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.meeting_back))
        }
    }
}
