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
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import mv.mns.ngo.data.Minutes
import mv.mns.ngo.data.Decision
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.FollowUp
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.MeetingsSource
import mv.mns.ngo.data.SharedMeeting
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import androidx.compose.ui.platform.LocalUriHandler
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.TimeChoice
import mv.mns.ngo.ui.access.quorumWords
import mv.mns.ngo.ui.spoken

/** A group's meetings as loaded from the server. */
sealed interface MeetingsList {
    data object Loading : MeetingsList
    data class Loaded(val list: List<Meeting>) : MeetingsList
    data class Problem(val message: Int) : MeetingsList
}

@Composable
internal fun Heading(text: String) {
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

/** What this person may do with a group's meetings, worked out from the group (see GroupsArea). */
data class MeetingRights(
    /** Records its meetings: in it with "Record meetings", or holding a place that chairs or takes the minutes. */
    val canRecord: Boolean,
    /** In the group: reads its drafts and asks for corrections. */
    val inGroup: Boolean,
    /** Keys of those who may chair; empty: anyone present. */
    val chairKeys: Set<String>,
    /** Who approves its meetings (emails), and how many must. */
    val approvers: List<String>,
    val approvalsNeeded: Int,
    /** The group needs no approval: a meeting is approved as recorded. */
    val noApproval: Boolean,
    val myEmail: String,
    val myName: String
)

/**
 * A group's meetings, for those who see its work: coming ones (notices) and held ones, the
 * follow-ups still open, and one meeting to plan, record, approve or read. [people] are who can be
 * marked present (key, name); [startMeeting]: a meeting to open at once (from Home).
 */
@Composable
fun MeetingsArea(
    orgId: String,
    group: Group,
    people: List<Pair<String, String>>,
    rights: MeetingRights,
    actor: Actor,
    onBack: () -> Unit,
    startMeeting: String? = null,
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
    val template = minutesTemplateOf(group.minutesTemplate)
    val names = people.toMap()

    LaunchedEffect(group.id, reload) {
        source.watchList(orgId, group.id).collect { answer ->
            state = answer.fold({ MeetingsList.Loaded(it) }, { MeetingsList.Problem(messageForDatabaseError(it)) })
        }
    }
    val meetings = (state as? MeetingsList.Loaded)?.list.orEmpty()
    // The meeting asked for from Home, opened once the list has come.
    var pending by remember { mutableStateOf(startMeeting) }
    LaunchedEffect(state, pending) {
        val list = (state as? MeetingsList.Loaded)?.list ?: return@LaunchedEffect
        pending?.let { id -> list.firstOrNull { it.id == id }?.let { isNew = false; open = it } }
        pending = null
    }

    fun minutesOf(m: Meeting, outside: Boolean) = Minutes.write(template, m, group.name, names, Dates::full, outside)
    /** What those outside the group get of [m]: who came by name, and once approved its shared decisions and minutes. */
    fun outsideOf(m: Meeting) = MeetingsSource.sharedOf(m, group, m.present.mapNotNull { names[it] }, minutesOf(m, outside = true))
    fun act(done: Int, action: suspend () -> ActionResult, then: () -> Unit) {
        busy = true
        notice = null
        scope.launch {
            when (val result = action()) {
                ActionResult.Done -> { notice = Notice(done, isError = false); then() }
                is ActionResult.Problem -> notice = Notice(result.message)
            }
            busy = false
        }
    }
    /** [edited] as it is saved: numbered once official and held, and approved, sent back for approval or kept as it was. */
    fun prepared(edited: Meeting, before: Meeting): Meeting {
        var m = edited
        if (m.held && m.official && m.number.isBlank()) m = m.copy(number = Meeting.nextNumber(meetings, m.date))
        if (!isNew) m = m.afterEdit(before, rights.approvers, rights.approvalsNeeded)
        if (m.held && rights.noApproval) m = m.copy(status = Meeting.APPROVED)
        return m
    }
    val close = { open?.let { returnTo = it.id }; open = null }

    open?.let { meeting ->
        BackHandler(enabled = !busy, onBack = close)
        // Once approved, those who do not record it read it as its minutes.
        if (meeting.held && meeting.approved && !rights.canRecord) {
            MinutesPage(stringResource(R.string.meeting_heading, group.name), minutesOf(meeting, outside = false), null, onBack = close)
            return
        }
        key(meeting.id) {
            MeetingPage(meeting, group, people, rights, !isNew, busy, notice,
                onSave = { edited ->
                    val saved = prepared(edited, meeting)
                    act(R.string.meeting_saved, { source.save(orgId, group, saved, isNew, outsideOf(saved), actor) }) {
                        returnTo = saved.id; open = null
                    }
                },
                onSend = { edited ->
                    if (rights.approvers.isEmpty()) notice = Notice(R.string.meeting_no_approvers)
                    else {
                        val saved = prepared(edited, meeting).copy(status = Meeting.FOR_APPROVAL, approvers = rights.approvers,
                            approvalsNeeded = rights.approvalsNeeded, approvals = emptyList())
                        act(R.string.meeting_sent, { source.save(orgId, group, saved, isNew, outsideOf(saved), actor) }) {
                            isNew = false; open = saved
                        }
                    }
                },
                onApprove = { act(R.string.meeting_approved_done, { source.approve(orgId, group, meeting.id, ::outsideOf, actor) }) { returnTo = meeting.id; open = null } },
                onCorrection = { text ->
                    act(R.string.meeting_correction_sent, { source.askCorrection(orgId, group, meeting.id, rights.myName, text, actor) }) {}
                },
                minutesOf = { minutesOf(it, outside = false) },
                onBack = close)
        }
        return
    }

    BackHandler(onBack = onBack)
    val coming = meetings.filter { !it.held }.sortedWith(compareBy({ it.date }, { it.time }))
    val held = meetings.filter { it.held }
    val openFollowUps = held.flatMap { m -> m.followUps.filter { !it.done }.map { it to m } }
    val openLabel = stringResource(R.string.org_open)
    @Composable
    fun row(m: Meeting): ClassicRow {
        val present = m.present.count { key -> people.any { it.first == key } }
        val detail = listOfNotNull(
            stringResource(R.string.meeting_informal).takeIf { !m.official },
            kindName(m.kind).takeIf { m.kind != Meeting.ORDINARY },
            m.place.ifBlank { null },
            if (m.held) stringResource(R.string.meeting_present_count, present, people.size) else null,
            if (m.held) pluralStringResource(R.plurals.meeting_decisions_count, m.decisions.size, m.decisions.size) else null,
            if (m.held && !m.approved) approvalWords(m) else null
        ).joinToString(". ")
        return ClassicRow.Item(m.id, listOf(m.number, Dates.shown(m.date), m.time, m.title).filter { it.isNotBlank() }.joinToString(", "),
            detail.ifEmpty { null }, openLabel) { notice = null; isNew = false; open = m }
    }
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (rights.canRecord) {
            add(ClassicRow.Action("plan", stringResource(R.string.meeting_plan), ClassicRow.FILLED) {
                notice = null; isNew = true
                open = Meeting(source.newId(orgId, group.id), today, held = false, audience = group.meetingsAudience)
            })
            add(ClassicRow.Action("add", stringResource(R.string.meeting_add)) {
                notice = null; isNew = true
                open = Meeting(source.newId(orgId, group.id), today, present = people.map { it.first }, audience = group.meetingsAudience)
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
                // What waits for this person's approval first.
                val toApprove = held.filter { it.status == Meeting.FOR_APPROVAL && rights.myEmail in it.approvers && rights.myEmail !in it.approvals }
                if (toApprove.isNotEmpty()) {
                    add(ClassicRow.Heading("h-approve", pluralStringResource(R.plurals.meetings_to_approve, toApprove.size, toApprove.size)))
                    toApprove.forEach { add(row(it).let { r -> (r as ClassicRow.Item).copy(id = "a-${it.id}") }) }
                }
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

/** "By vote: 7 for, 2 against, 1 abstained. Passed." and the like, for a decision on the meeting page. */
@Composable
private fun decisionWords(d: Decision): String = when (d.how) {
    Decision.BY_VOTE -> stringResource(R.string.decision_by_vote_words, d.inFavour, d.against, d.abstained) + " " +
        stringResource(if (d.passed) R.string.decision_passed else R.string.decision_not_passed)
    Decision.BY_MOST -> stringResource(R.string.decision_how_most)
    else -> stringResource(R.string.decision_how_all)
} + when {
    d.sharedAlone -> " " + stringResource(R.string.decision_shared_alone)
    !d.shared -> " " + stringResource(R.string.decision_kept)
    else -> ""
}

/**
 * One meeting: kind, when and where, the agenda; once held, who was there (late, apologies), who
 * chaired, the decisions and how each was reached, notes and what is to be followed up; and where
 * it stands: a draft, waiting for approval (with corrections asked for), or approved. Read-only
 * for those who do not record meetings.
 */
@Composable
private fun MeetingPage(
    meeting: Meeting,
    group: Group,
    people: List<Pair<String, String>>,
    rights: MeetingRights,
    /** Already saved (not a meeting being added): only then can it be approved or corrected. */
    saved: Boolean,
    busy: Boolean,
    notice: Notice?,
    onSave: (Meeting) -> Unit,
    onSend: (Meeting) -> Unit,
    onApprove: () -> Unit,
    onCorrection: (String) -> Unit,
    /** The minutes of the meeting as it stands on the page, for the group. */
    minutesOf: (Meeting) -> List<String>,
    onBack: () -> Unit
) {
    val canRecord = rights.canRecord
    var kind by rememberSaveable { mutableStateOf(meeting.kind) }
    var held by rememberSaveable { mutableStateOf(meeting.held) }
    var date by rememberSaveable { mutableStateOf(meeting.date) }
    var time by rememberSaveable { mutableStateOf(meeting.time) }
    var endTime by rememberSaveable { mutableStateOf(meeting.endTime) }
    var number by rememberSaveable { mutableStateOf(meeting.number) }
    var title by rememberSaveable { mutableStateOf(meeting.title) }
    var place by rememberSaveable { mutableStateOf(meeting.place) }
    var agenda by rememberSaveable { mutableStateOf(meeting.agenda.joinToString("\n")) }
    // Everyone present by default when a planned meeting is marked as held.
    var present by rememberSaveable { mutableStateOf(meeting.present.ifEmpty { if (meeting.held) emptyList() else people.map { it.first } }) }
    var late by rememberSaveable { mutableStateOf(meeting.late) }
    var apologies by rememberSaveable { mutableStateOf(meeting.apologies) }
    var chair by rememberSaveable { mutableStateOf(meeting.chair) }
    var guests by rememberSaveable { mutableStateOf(meeting.guests.joinToString("\n")) }
    var decisions by remember { mutableStateOf(meeting.decisions) }
    var editingDecision by remember { mutableStateOf<Decision?>(null) }
    var minutes by rememberSaveable { mutableStateOf(meeting.minutes) }
    var closingNote by rememberSaveable { mutableStateOf(meeting.closingNote) }
    var followUps by remember { mutableStateOf(meeting.followUps) }
    var corrections by remember { mutableStateOf(meeting.corrections) }
    var newWhat by rememberSaveable { mutableStateOf("") }
    var newWho by rememberSaveable { mutableStateOf("") }
    var newDue by rememberSaveable { mutableStateOf("") }
    var official by rememberSaveable { mutableStateOf(meeting.official) }
    var link by rememberSaveable { mutableStateOf(meeting.link) }
    var where by rememberSaveable { mutableStateOf(meeting.whereKind) }
    var timeError by remember { mutableStateOf(false) }
    var audience by rememberSaveable { mutableStateOf(meeting.audience) }
    var correction by rememberSaveable { mutableStateOf("") }
    // Reading the minutes as they will be, without leaving this page (nothing typed is lost).
    var reading by rememberSaveable { mutableStateOf(false) }
    var agendaError by remember { mutableStateOf(false) }
    val agendaFocus = remember { InputFocus() }
    val uriHandler = LocalUriHandler.current
    val edit = canRecord && !busy
    val presentPeople = people.filter { it.first in present }

    /** The meeting as it stands on this page. */
    fun current() = meeting.copy(kind = kind, held = held, date = date, time = time.trim(), endTime = if (held) endTime.trim() else "",
        number = number.trim(), title = title.trim(), agenda = Meeting.lines(agenda),
        present = if (held) present else emptyList(), late = if (held) late.filter { it in present } else emptyList(),
        apologies = if (held) apologies.filter { it !in present } else emptyList(), chair = if (held) chair else "",
        guests = Meeting.lines(guests), decisions = if (held) decisions else emptyList(), minutes = minutes.trim(),
        closingNote = closingNote.trim(), followUps = followUps, corrections = corrections,
        official = official, where = where, place = if (where == Meeting.ONLINE) "" else place.trim(),
        link = if (where == Meeting.IN_PERSON) "" else link.trim(), audience = if (official) audience else Meeting.ONLY_GROUP,
        total = if (held) people.size else 0)
    /** Saves (or sends) what is on the page: a meeting is called for a time, and an official one with its agenda. */
    fun checked(then: (Meeting) -> Unit) {
        timeError = !held && time.isBlank()
        agendaError = official && !held && Meeting.lines(agenda).isEmpty()
        when {
            agendaError -> agendaFocus.request()
            !timeError -> then(current())
        }
    }

    if (reading) {
        val shown = current()
        BackHandler { reading = false }
        MinutesPage(stringResource(R.string.meeting_heading, group.name), minutesOf(shown),
            if (shown.approved) null else stringResource(R.string.minutes_draft_note), onBack = { reading = false })
        return
    }
    editingDecision?.let { d ->
        BackHandler { editingDecision = null }
        DecisionPage(d, Meeting.lines(agenda), presentPeople.map { it.second }, shareable = official && audience == Meeting.EVERYONE,
            informal = !official,
            isNew = decisions.none { it.id == d.id }, canChange = edit,
            onDone = { saved ->
                decisions = if (decisions.any { it.id == saved.id }) decisions.map { if (it.id == saved.id) saved else it } else decisions + saved
                editingDecision = null
            },
            onRemove = { decisions = decisions.filter { it.id != d.id }; editingDecision = null },
            onCancel = { editingDecision = null })
        return
    }

    Page(top = { Heading(stringResource(if (held) R.string.meeting_heading else R.string.meeting_plan_heading, group.name)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        // Where a held meeting stands, and what this person can do about it now.
        if (saved && meeting.held && !rights.noApproval) {
            StatusText(approvalWords(meeting), isError = false, Modifier.padding(horizontal = 4.dp))
        }
        if (held) {
            OutlinedButton(onClick = { reading = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.meeting_read_minutes))
            }
        }
        if (meeting.status == Meeting.FOR_APPROVAL && rights.myEmail in meeting.approvers && rights.myEmail !in meeting.approvals) {
            Button(onClick = onApprove, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.meeting_approve))
            }
        }
        // A meeting online: one button to join it, whatever service it is on.
        meeting.copy(link = link).joinLink?.takeIf { where != Meeting.IN_PERSON }?.let { url ->
            Button(onClick = { runCatching { uriHandler.openUri(url) } }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.meeting_join))
            }
        }
        Section {
            DropDownChoice(stringResource(R.string.meeting_official), listOf("official" to stringResource(R.string.meeting_official_yes),
                "informal" to stringResource(R.string.meeting_official_no)), if (official) "official" else "informal", edit) {
                official = it == "official"
                agendaError = false
            }
            Text(stringResource(if (official) R.string.meeting_official_yes_help else R.string.meeting_official_no_help),
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropDownChoice(stringResource(R.string.meeting_kind), Meeting.KINDS.map { it to kindName(it) }, kind, edit) { kind = it }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DateChoice(stringResource(R.string.meeting_date), date, enabled = edit) { if (it != null) date = it }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            // Picked on the clock; a meeting is called for a time.
            TimeChoice(stringResource(if (held) R.string.meeting_began else R.string.meeting_time), time.ifBlank { null }, edit,
                error = if (timeError) stringResource(R.string.error_meeting_time) else null) { time = it.orEmpty(); timeError = false }
            if (held) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TimeChoice(stringResource(R.string.meeting_ended), endTime.ifBlank { null }, edit) { endTime = it.orEmpty() }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            // In person, online or both: only the fields that fit are asked.
            DropDownChoice(stringResource(R.string.meeting_where), listOf(Meeting.IN_PERSON to stringResource(R.string.meeting_where_place),
                Meeting.ONLINE to stringResource(R.string.meeting_where_online), Meeting.BOTH to stringResource(R.string.meeting_where_both)),
                where, edit) { where = it }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (where != Meeting.ONLINE) {
                    TextInput(place, { place = it }, stringResource(R.string.meeting_place), kind = InputKind.Words, enabled = edit)
                }
                if (where != Meeting.IN_PERSON) {
                    TextInput(link, { link = it }, stringResource(R.string.meeting_link), kind = InputKind.Link,
                        help = stringResource(R.string.meeting_link_help), enabled = edit)
                }
                if (official) {
                    TextInput(number, { number = it }, stringResource(R.string.meeting_number),
                        help = stringResource(R.string.meeting_number_help), enabled = edit)
                }
                TextInput(title, { title = it }, stringResource(R.string.meeting_title), kind = InputKind.Words,
                    help = stringResource(R.string.meeting_title_help), enabled = edit)
                TextInput(agenda, { agenda = it; agendaError = false }, stringResource(R.string.meeting_agenda), kind = InputKind.Lines,
                    error = if (agendaError) stringResource(R.string.error_meeting_agenda) else null,
                    help = stringResource(R.string.meeting_lines_help), enabled = edit, focus = agendaFocus)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CheckRow(stringResource(R.string.meeting_held), stringResource(R.string.meeting_held_help), held, edit) { held = it }
            // Only an official meeting is shared; the line under the choice says what it does.
            if (official) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DropDownChoice(stringResource(R.string.meeting_audience), mv.mns.ngo.ui.access.audienceChoices(), audience, edit) { audience = it }
                Text(if (audience == Meeting.EVERYONE) stringResource(R.string.meeting_audience_everyone_help, group.name)
                    else stringResource(R.string.meeting_audience_group_help, group.name), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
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
                    if (presentPeople.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        MultiDropDownChoice(stringResource(R.string.meeting_late), presentPeople, late.filter { it in present }.toSet(), enabled = edit) { picked ->
                            late = presentPeople.map { it.first }.filter { it in picked }
                        }
                    }
                    val notPresent = people.filter { it.first !in present }
                    if (notPresent.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        MultiDropDownChoice(stringResource(R.string.meeting_apologies), notPresent, apologies.filter { it !in present }.toSet(), enabled = edit) { picked ->
                            apologies = notPresent.map { it.first }.filter { it in picked }
                        }
                    }
                    // Who chaired: those present who may chair (or anyone present when the group has not said).
                    val chairs = presentPeople.filter { rights.chairKeys.isEmpty() || it.first in rights.chairKeys }.map { it.second }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DropDownChoice(stringResource(R.string.meeting_chair), listOf("" to stringResource(R.string.meeting_chair_none)) +
                        (chairs + listOfNotNull(chair.ifBlank { null })).distinct().map { it to it }, chair, edit) { chair = it }
                }
                Column(Modifier.padding(16.dp)) {
                    TextInput(guests, { guests = it }, stringResource(R.string.meeting_guests), kind = InputKind.Lines,
                        help = stringResource(R.string.meeting_lines_help), enabled = edit)
                }
            }
            // Decisions, each opening its own page: what was decided, and how.
            SectionTitle(pluralStringResource(R.plurals.meeting_decisions_count, decisions.size, decisions.size))
            Section {
                if (decisions.isEmpty()) {
                    Text(stringResource(R.string.meeting_decisions_none), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                }
                decisions.forEachIndexed { index, d -> key(d.id) {
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .clickable(onClickLabel = stringResource(R.string.org_open), role = Role.Button) { editingDecision = d }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text("${index + 1}. ${d.text}", style = MaterialTheme.typography.titleMedium)
                        Text(decisionWords(d), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } }
            }
            if (canRecord) {
                OutlinedButton(onClick = { editingDecision = Decision(Decision.newId(), "") }, enabled = edit,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.decision_add)) }
            }
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextInput(minutes, { minutes = it }, stringResource(R.string.meeting_notes), kind = InputKind.Lines,
                        help = stringResource(R.string.meeting_notes_help), enabled = edit)
                    TextInput(closingNote, { closingNote = it }, stringResource(R.string.meeting_closing_note), kind = InputKind.Lines,
                        help = stringResource(R.string.meeting_closing_note_help), enabled = edit)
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
            // Corrections asked for by the group's people; those who record mark them done.
            if (corrections.isNotEmpty()) {
                SectionTitle(pluralStringResource(R.plurals.meeting_corrections_count, corrections.size, corrections.size))
                Section {
                    corrections.forEachIndexed { index, c -> key(c.id) {
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        CheckRow(stringResource(R.string.meeting_correction_by, c.by, c.text), stringResource(R.string.meeting_correction_done_help),
                            c.done, edit) { on -> corrections = corrections.map { if (it.id == c.id) it.copy(done = on) else it } }
                    } }
                }
            }
            if (rights.inGroup && saved && meeting.held && !meeting.approved && !rights.noApproval) {
                Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextInput(correction, { correction = it }, stringResource(R.string.meeting_correction), kind = InputKind.Lines,
                            help = stringResource(R.string.meeting_correction_help), enabled = !busy)
                        OutlinedButton(onClick = { if (correction.isNotBlank()) { onCorrection(correction); correction = "" } }, enabled = !busy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.meeting_correction_send)) }
                    }
                }
            }
        }
        if (canRecord) {
            Button(onClick = { checked(onSave) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.access_save_button))
            }
            if (held && meeting.status == Meeting.DRAFT && !rights.noApproval) {
                OutlinedButton(onClick = { checked(onSend) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.meeting_send))
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.meeting_back))
        }
    }
}

/**
 * One decision: what was decided (picked from the agenda or written), and how: by vote (who
 * proposed and seconded it, from those present, and the count), agreed by everyone, or by most;
 * and, when the meeting is shared, whether this decision is shared or kept within the group for now.
 */
@Composable
private fun DecisionPage(
    start: Decision,
    agenda: List<String>,
    present: List<String>,
    shareable: Boolean,
    /** The meeting is informal: it is never shared, but this decision may be on its own. */
    informal: Boolean,
    isNew: Boolean,
    canChange: Boolean,
    onDone: (Decision) -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit
) {
    var d by remember { mutableStateOf(start) }
    var textError by remember { mutableStateOf(false) }
    val focus = remember { InputFocus() }
    fun count(typed: String) = typed.filter { it.isDigit() }.take(4).toIntOrNull() ?: 0
    val who = listOf("" to stringResource(R.string.decision_not_said)) + (present + listOf(d.proposedBy, d.secondedBy)).filter { it.isNotBlank() }
        .distinct().map { it to it }
    Page(top = { Heading(stringResource(if (isNew) R.string.decision_add else R.string.decision_heading)) }) {
        Section {
            if (agenda.isNotEmpty()) {
                DropDownChoice(stringResource(R.string.decision_agenda_item), listOf("-1" to stringResource(R.string.decision_no_item)) +
                    agenda.mapIndexed { index, item -> index.toString() to "${index + 1}. $item" }, d.agendaItem.toString(), canChange) { chosen ->
                    val item = chosen.toInt()
                    // Picked from the agenda, its words are a start, tidied as needed.
                    d = d.copy(agendaItem = item, text = d.text.ifBlank { agenda.getOrNull(item).orEmpty() })
                    textError = false
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Column(Modifier.padding(16.dp)) {
                TextInput(d.text, { d = d.copy(text = it); textError = false }, stringResource(R.string.decision_text), kind = InputKind.Lines,
                    error = if (textError) stringResource(R.string.error_decision_text) else null,
                    help = stringResource(R.string.decision_text_help), enabled = canChange, focus = focus)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropDownChoice(stringResource(R.string.decision_how), listOf(Decision.BY_VOTE to stringResource(R.string.decision_how_vote),
                Decision.BY_ALL to stringResource(R.string.decision_how_all), Decision.BY_MOST to stringResource(R.string.decision_how_most)),
                d.how, canChange) { d = d.copy(how = it) }
        }
        if (d.how == Decision.BY_VOTE) {
            SectionTitle(stringResource(R.string.decision_vote_heading))
            Section {
                DropDownChoice(stringResource(R.string.decision_proposed_by), who, d.proposedBy, canChange) { d = d.copy(proposedBy = it) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DropDownChoice(stringResource(R.string.decision_seconded_by), who, d.secondedBy, canChange) { d = d.copy(secondedBy = it) }
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextInput(d.inFavour.takeIf { it > 0 }?.toString().orEmpty(), { d = d.copy(inFavour = count(it)) },
                        stringResource(R.string.decision_for), kind = InputKind.Number, enabled = canChange)
                    TextInput(d.against.takeIf { it > 0 }?.toString().orEmpty(), { d = d.copy(against = count(it)) },
                        stringResource(R.string.decision_against), kind = InputKind.Number, enabled = canChange)
                    TextInput(d.abstained.takeIf { it > 0 }?.toString().orEmpty(), { d = d.copy(abstained = count(it)) },
                        stringResource(R.string.decision_abstained), kind = InputKind.Number, enabled = canChange)
                    StatusText(stringResource(R.string.decision_result, present.size,
                        stringResource(if (d.passed) R.string.decision_passed else R.string.decision_not_passed)), isError = !d.passed)
                }
            }
        }
        if (shareable) {
            Section {
                CheckRow(stringResource(R.string.decision_share), stringResource(R.string.decision_share_help), d.shared, canChange) {
                    d = d.copy(shared = it)
                }
            }
        }
        if (informal) {
            Section {
                CheckRow(stringResource(R.string.decision_share_alone), stringResource(R.string.decision_share_alone_help), d.sharedAlone, canChange) {
                    d = d.copy(sharedAlone = it)
                }
            }
        }
        if (canChange) {
            Button(onClick = {
                if (d.text.isBlank()) { textError = true; focus.request() } else onDone(d.copy(text = d.text.trim()))
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.decision_done)) }
            if (!isNew) {
                OutlinedButton(onClick = onRemove, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.decision_remove))
                }
            }
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.decision_back))
        }
    }
}

/**
 * A group's meetings as those outside it see them: only what it has shared with everyone (when,
 * who came, the decisions), newest first. [startMeeting]: one to open at once (from Home).
 */
@Composable
fun SharedMeetingsArea(
    orgId: String,
    group: Group,
    startMeeting: String?,
    onBack: () -> Unit,
    source: MeetingsSource = MeetingsSource()
) {
    var list by remember { mutableStateOf<List<SharedMeeting>?>(null) }
    var problem by remember { mutableStateOf<Int?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<String?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(group.id, reload) {
        source.watchShared(orgId, group.id).collect { answer ->
            answer.fold({ list = it; problem = null }, { problem = messageForDatabaseError(it) })
        }
    }
    var pending by remember { mutableStateOf(startMeeting) }
    LaunchedEffect(list, pending) {
        val loaded = list ?: return@LaunchedEffect
        pending?.let { id -> if (loaded.any { it.id == id }) open = id }
        pending = null
    }
    list?.firstOrNull { it.id == open }?.let { meeting ->
        val close = { returnTo = meeting.id; open = null }
        BackHandler(onBack = close)
        SharedMeetingPage(meeting, onBack = close)
        return
    }
    BackHandler(onBack = onBack)
    val openLabel = stringResource(R.string.org_open)
    val rows = buildList {
        add(ClassicRow.Line("intro", stringResource(R.string.meetings_shared_intro, group.name)))
        val p = problem
        val loaded = list
        when {
            p != null -> {
                add(ClassicRow.Line("problem", stringResource(p), error = true, live = true))
                add(ClassicRow.Action("retry", stringResource(R.string.check_again)) { problem = null; reload++ })
            }
            loaded == null -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true))
            loaded.isEmpty() -> add(ClassicRow.Line("none", stringResource(R.string.meetings_shared_none)))
            else -> loaded.forEach { m ->
                add(ClassicRow.Item(m.id, listOf(Dates.shown(m.date), m.time, m.title).filter { it.isNotBlank() }.joinToString(", "),
                    sharedDetail(m), openLabel) { open = m.id })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_group), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.meetings_heading, group.name)) }, rows = rows, focusId = returnTo)
}

/** "7 of 9 present. 3 decisions." */
@Composable
private fun sharedDetail(m: SharedMeeting): String = listOfNotNull(
    kindName(m.kind).takeIf { m.kind != Meeting.ORDINARY },
    m.place.ifBlank { null },
    when {
        m.total > 0 -> stringResource(R.string.meeting_present_count, m.present.size, m.total)
        m.present.isNotEmpty() -> pluralStringResource(R.plurals.meeting_present_only, m.present.size, m.present.size)
        else -> null
    },
    if (m.approved) pluralStringResource(R.plurals.meeting_decisions_count, m.decisions.size, m.decisions.size)
    else stringResource(R.string.meeting_minutes_to_follow)
).joinToString(". ")

/**
 * One shared meeting, read only: once approved, its minutes as written for those outside the
 * group; before, when and where and who came, with the decisions and minutes to follow.
 */
@Composable
private fun SharedMeetingPage(m: SharedMeeting, onBack: () -> Unit) {
    if (m.approved && m.minutes.isNotEmpty()) {
        MinutesPage(stringResource(R.string.meeting_heading, m.groupName), m.minutes, null, onBack)
        return
    }
    val rows = buildList {
        add(ClassicRow.Line("when", listOfNotNull(m.number.ifBlank { null }, Dates.shown(m.date), m.time.ifBlank { null }, kindName(m.kind),
            m.title.ifBlank { null }, m.place.ifBlank { null }).joinToString(". ")))
        // An informal meeting shares a decision alone, not who came.
        if (m.total > 0 || m.present.isNotEmpty()) {
            add(ClassicRow.Heading("h-present", if (m.total > 0) stringResource(R.string.meeting_present_count, m.present.size, m.total)
                else pluralStringResource(R.plurals.meeting_present_only, m.present.size, m.present.size)))
            m.present.forEachIndexed { index, name -> add(ClassicRow.Line("p$index", name)) }
        }
        if (m.approved) {
            add(ClassicRow.Heading("h-decisions", pluralStringResource(R.plurals.meeting_decisions_count, m.decisions.size, m.decisions.size)))
            m.decisions.forEachIndexed { index, d -> add(ClassicRow.Line("d$index", stringResource(R.string.meeting_decision_numbered, index + 1, d))) }
        } else {
            add(ClassicRow.Line("later", stringResource(R.string.meeting_minutes_to_follow)))
        }
        add(ClassicRow.Action("back", stringResource(R.string.meeting_back), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.meeting_heading, m.groupName)) }, rows = rows)
}
