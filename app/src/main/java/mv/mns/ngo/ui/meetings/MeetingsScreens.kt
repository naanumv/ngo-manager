package mv.mns.ngo.ui.meetings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.MeetingsSource
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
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

/**
 * A group's meetings: the list, and one meeting to record or read. [people] are who can be marked
 * present (key, name); [canRecord]: in the group and allowed to record meetings.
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
    var reload by remember { mutableStateOf(0) }
    var open by remember { mutableStateOf<Meeting?>(null) }
    var isNew by remember { mutableStateOf(false) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(group.id, reload) {
        source.watchList(orgId, group.id).collect { answer ->
            state = answer.fold({ MeetingsList.Loaded(it) }, { MeetingsList.Problem(messageForDatabaseError(it)) })
        }
    }

    open?.let { meeting ->
        val close = { returnTo = meeting.id; open = null }
        BackHandler(enabled = !busy, onBack = close)
        key(meeting.id) {
            MeetingPage(meeting, group.name, people, canRecord, busy, notice,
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
    val openLabel = stringResource(R.string.org_open)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (canRecord) add(ClassicRow.Action("add", stringResource(R.string.meeting_add), ClassicRow.FILLED) {
            notice = null
            isNew = true
            open = Meeting(source.newId(orgId, group.id), Conditions.today(), present = people.map { it.first })
        })
        when (val s = state) {
            MeetingsList.Loading -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true))
            is MeetingsList.Problem -> {
                add(ClassicRow.Line("problem", stringResource(s.message), error = true, live = true))
                add(ClassicRow.Action("retry", stringResource(R.string.check_again)) { state = MeetingsList.Loading; reload++ })
            }
            is MeetingsList.Loaded -> {
                add(ClassicRow.Heading("count", pluralStringResource(R.plurals.meetings_count, meetings.size, meetings.size)))
                if (meetings.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.meetings_none)))
                meetings.forEach { m ->
                    val present = m.present.count { key -> people.any { it.first == key } }
                    val detail = listOfNotNull(
                        m.place.ifBlank { null },
                        stringResource(R.string.meeting_present_count, present, people.size),
                        pluralStringResource(R.plurals.meeting_decisions_count, m.decisions.size, m.decisions.size)
                    ).joinToString(". ")
                    add(ClassicRow.Item(m.id, listOf(Dates.shown(m.date), m.title).filter { it.isNotBlank() }.joinToString(", "), detail, openLabel) {
                        notice = null; isNew = false; open = m
                    })
                }
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_group), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.meetings_heading, group.name)) }, rows = rows, focusId = returnTo)
}

/** One meeting: when and where, the agenda, who was there, the decisions and the minutes. Read-only without [canRecord]. */
@Composable
private fun MeetingPage(
    meeting: Meeting,
    groupName: String,
    people: List<Pair<String, String>>,
    canRecord: Boolean,
    busy: Boolean,
    notice: Notice?,
    onSave: (Meeting) -> Unit,
    onBack: () -> Unit
) {
    var date by rememberSaveable { mutableStateOf(meeting.date) }
    var title by rememberSaveable { mutableStateOf(meeting.title) }
    var place by rememberSaveable { mutableStateOf(meeting.place) }
    var agenda by rememberSaveable { mutableStateOf(meeting.agenda.joinToString("\n")) }
    var present by rememberSaveable { mutableStateOf(meeting.present) }
    var guests by rememberSaveable { mutableStateOf(meeting.guests.joinToString("\n")) }
    var decisions by rememberSaveable { mutableStateOf(meeting.decisions.joinToString("\n")) }
    var minutes by rememberSaveable { mutableStateOf(meeting.minutes) }
    val edit = canRecord && !busy
    Page(top = { Heading(stringResource(R.string.meeting_heading, groupName)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        Section {
            DateChoice(stringResource(R.string.meeting_date), date, enabled = edit) { if (it != null) date = it }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(title, { title = it }, stringResource(R.string.meeting_title), kind = InputKind.Words,
                    help = stringResource(R.string.meeting_title_help), enabled = edit)
                TextInput(place, { place = it }, stringResource(R.string.meeting_place), kind = InputKind.Words, enabled = edit)
                TextInput(agenda, { agenda = it }, stringResource(R.string.meeting_agenda), kind = InputKind.Lines,
                    help = stringResource(R.string.meeting_lines_help), enabled = edit)
            }
        }
        SectionTitle(stringResource(R.string.meeting_attendance))
        Section {
            if (people.isEmpty()) {
                Text(stringResource(R.string.meeting_no_people), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
            } else {
                MultiDropDownChoice(stringResource(R.string.meeting_present), people, present.toSet(), enabled = edit) { picked ->
                    present = people.map { it.first }.filter { it in picked }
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
        if (canRecord) {
            Button(onClick = {
                onSave(meeting.copy(date = date, title = title.trim(), place = place.trim(), agenda = Meeting.lines(agenda),
                    present = present, guests = Meeting.lines(guests), decisions = Meeting.lines(decisions), minutes = minutes.trim()))
            }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.access_save_button))
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.meeting_back))
        }
    }
}
