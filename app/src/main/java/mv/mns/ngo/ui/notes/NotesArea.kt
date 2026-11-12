package mv.mns.ngo.ui.notes

import android.content.Context
import android.content.Intent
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import mv.mns.ngo.data.Note
import mv.mns.ngo.data.NoteInput
import mv.mns.ngo.data.NotesSource
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.meetings.meetingName
import mv.mns.ngo.ui.spoken

/*
 * Notes (owner, 2026-11-12): "My notes", for the one who writes them only, and each group's notes, for everyone in
 * that group ([groups]: the open groups this person is in, as Home already watches them). A note can be for a meeting. Each line of a note is read on its own. Only its writer changes a note.
 */

@Composable
private fun NotesHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

/** Where notes are kept: the person's own ([MINE]) or a group's id. */
private const val MINE = ""

@Composable
fun NotesArea(orgId: String, actor: Actor, myName: String, groups: List<Group>, onBack: () -> Unit, source: NotesSource = NotesSource()) {
    var mine by remember(orgId) { mutableStateOf<List<Note>?>(null) }
    var failed by remember(orgId) { mutableStateOf(false) }
    LaunchedEffect(orgId) { source.watchMine(orgId, actor.email).collect { a -> a.onSuccess { mine = it; failed = false }.onFailure { failed = true } } }
    // The group open (null: the first page), the note open, and a note being written or changed.
    var openGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    val group = groups.firstOrNull { it.id == openGroup }
    if (openGroup != null && group != null) {
        androidx.compose.runtime.key(group.id) {
            NotesPlace(orgId, actor, myName, group.id, group.name, groups, null, source) { returnTo = "g-${group.id}"; openGroup = null }
        }
        return
    }
    NotesPlace(orgId, actor, myName, MINE, stringResource(R.string.notes_heading), groups, mine, source, failed = failed,
        groupRows = groups.map { g ->
            ClassicRow.Item("g-${g.id}", g.name, stringResource(R.string.notes_group_detail), stringResource(R.string.org_open)) { openGroup = g.id }
        }, focusId = returnTo, onBack = onBack)
}

/**
 * The notes kept in one place ([where]: [MINE] or a group's id), with the note open and the form. [loaded]: the
 * person's own notes, already watched by [NotesArea]; a group's are watched here. [groupRows]: on the first page,
 * the groups whose notes can be opened.
 */
@Composable
private fun NotesPlace(orgId: String, actor: Actor, myName: String, where: String, title: String, groups: List<Group>, loaded: List<Note>?,
                       source: NotesSource, failed: Boolean = false, groupRows: List<ClassicRow> = emptyList(), focusId: String? = null,
                       onBack: () -> Unit) {
    var groupNotes by remember(where) { mutableStateOf<List<Note>?>(null) }
    var groupFailed by remember(where) { mutableStateOf(false) }
    if (where != MINE) LaunchedEffect(where) {
        source.watchGroup(orgId, where).collect { a -> a.onSuccess { groupNotes = it; groupFailed = false }.onFailure { groupFailed = true } }
    }
    val notes = if (where == MINE) loaded else groupNotes
    val notesFailed = if (where == MINE) failed else groupFailed
    var open by rememberSaveable(where) { mutableStateOf<String?>(null) }
    var writing by rememberSaveable(where) { mutableStateOf(false) }
    var editing by rememberSaveable(where) { mutableStateOf(false) }
    var returnTo by rememberSaveable(where) { mutableStateOf<String?>(null) }
    var notice by remember(where) { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val today = Conditions.today()
    val note = notes?.firstOrNull { it.id == open }

    if (writing || (editing && note != null)) {
        NoteFormPage(orgId, if (editing) note else null, where, groups, busy, notice, onSave = { n ->
            busy = true; notice = null
            val isNew = !editing
            val saved = if (isNew) n.copy(author = actor.email, authorName = myName, writtenOn = today) else n.copy(changedOn = today)
            scope.launch {
                when (val r = source.save(orgId, saved, isNew, actor)) {
                    ActionResult.Done -> { writing = false; editing = false; open = saved.id; notice = Notice(R.string.note_saved, isError = false) }
                    is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                }
                busy = false
            }
        }, onCancel = { writing = false; editing = false; notice = null })
        return
    }
    if (open != null && note != null) {
        NotePage(note, mine = note.author == actor.email, busy, notice,
            onChange = { editing = true; notice = null },
            onRemove = {
                busy = true; notice = null
                scope.launch {
                    when (val r = source.remove(orgId, note, actor)) {
                        ActionResult.Done -> { open = null; returnTo = "write"; notice = Notice(R.string.note_removed, isError = false) }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            },
            onBack = { returnTo = "n-${note.id}"; open = null; notice = null })
        return
    }
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        add(ClassicRow.Action("write", stringResource(if (where == MINE) R.string.note_write_mine else R.string.note_write_group), ClassicRow.FILLED) {
            writing = true; notice = null
        })
        add(ClassicRow.Heading("h-notes", stringResource(if (where == MINE) R.string.notes_mine else R.string.notes_of_group)))
        when {
            notes == null && notesFailed -> add(ClassicRow.Line("failed", stringResource(R.string.notes_failed), error = true))
            notes == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true))
            notes.isEmpty() -> add(ClassicRow.Line("none", stringResource(R.string.notes_none)))
        }
        notes.orEmpty().forEach { n -> add(ClassicRow.Item("n-${n.id}", noteName(n), aboutNote(n, where != MINE), openWord) { open = n.id; notice = null }) }
        if (groupRows.isNotEmpty()) {
            add(ClassicRow.Heading("h-groups", stringResource(R.string.notes_groups)))
            addAll(groupRows)
        }
        add(ClassicRow.Action("back", stringResource(if (where == MINE) R.string.notices_back_home else R.string.notes_back), onClick = onBack))
    }
    ClassicPage(top = { NotesHeading(title) }, rows = rows, focusId = returnTo ?: focusId)
}

/** A note's name: its title, or its first line when it has none. */
private fun noteName(n: Note): String = n.title.ifBlank { n.text.lines().firstOrNull { it.isNotBlank() }.orEmpty().trim() }

/** "For the meeting 3, 20 Nov 2026. Written by Ali, changed 21 Nov 2026." */
@Composable
private fun aboutNote(n: Note, withWriter: Boolean): String = listOfNotNull(
    n.meetingName.ifBlank { null }?.let { stringResource(R.string.note_for_meeting, it) },
    if (withWriter) stringResource(R.string.note_written_by, n.authorName.ifBlank { n.author }) else null,
    Dates.shown(n.changedOn.ifEmpty { n.writtenOn }).ifBlank { null }?.let { stringResource(R.string.note_on, it) }
).joinToString(" ")

@Composable
private fun NotePage(n: Note, mine: Boolean, busy: Boolean, notice: Notice?, onChange: () -> Unit, onRemove: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var confirming by rememberSaveable(n.id) { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("about", aboutNote(n, n.groupId.isNotEmpty())))
        n.text.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEachIndexed { i, line -> add(ClassicRow.Line("l-$i", line)) }
        add(ClassicRow.Action("share", stringResource(R.string.note_share)) { share(context, n) })
        if (mine) {
            add(ClassicRow.Action("change", stringResource(R.string.note_change), enabled = !busy, onClick = onChange))
            if (!confirming) add(ClassicRow.Action("remove", stringResource(R.string.note_remove), enabled = !busy) { confirming = true })
            else {
                add(ClassicRow.Line("remove-ask", stringResource(R.string.note_remove_ask), live = true))
                add(ClassicRow.Action("remove-yes", stringResource(R.string.policy_remove_yes), enabled = !busy) { confirming = false; onRemove() })
                add(ClassicRow.Action("remove-no", stringResource(R.string.notice_remove_no)) { confirming = false })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.notes_back), onClick = onBack))
    }
    ClassicPage(top = { NotesHeading(noteName(n)) }, rows = rows)
}

private fun share(context: Context, n: Note) {
    val name = noteName(n)
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, name)
        .putExtra(Intent.EXTRA_TEXT, if (n.title.isBlank()) n.text else n.title + "\n\n" + n.text)
    context.startActivity(Intent.createChooser(send, name))
}

/**
 * Writing a note, or changing one ([existing]): its title, its text, and the meeting it is for. A group's note is for
 * one of that group's meetings; one's own note for a meeting of any group they are in.
 */
@Composable
private fun NoteFormPage(orgId: String, existing: Note?, where: String, groups: List<Group>, busy: Boolean, notice: Notice?,
                         onSave: (Note) -> Unit, onCancel: () -> Unit, meetingsSource: MeetingsSource = MeetingsSource()) {
    var title by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    var text by rememberSaveable { mutableStateOf(existing?.text.orEmpty()) }
    var meetingGroup by rememberSaveable { mutableStateOf(existing?.meetingGroup?.ifEmpty { null } ?: where) }
    var meetingId by rememberSaveable { mutableStateOf(existing?.meetingId.orEmpty()) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var meetings by remember(meetingGroup) { mutableStateOf<List<Meeting>>(emptyList()) }
    if (meetingGroup.isNotEmpty()) LaunchedEffect(meetingGroup) {
        meetingsSource.watchList(orgId, meetingGroup).collect { a -> a.onSuccess { meetings = it.sortedByDescending { m -> m.date + m.time } } }
    }
    BackHandler(enabled = !busy, onBack = onCancel)
    val problem = NoteInput.problem(title, text)
    val none = stringResource(R.string.note_meeting_none)
    // A meeting no longer listed (removed) keeps its name, so the note still says what it was for.
    val keptName = existing?.meetingName?.takeIf { existing.meetingId == meetingId && meetingId.isNotEmpty() && meetings.none { it.id == meetingId } }
    Page(top = { NotesHeading(stringResource(if (existing == null) R.string.note_write else R.string.note_change)) }) {
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(title, { title = it }, stringResource(R.string.note_title), kind = InputKind.Words, enabled = !busy)
                TextInput(text, { text = it }, stringResource(R.string.note_text), kind = InputKind.Lines, enabled = !busy,
                    error = if (checked) problem?.let { stringResource(it) } else null)
                if (where == MINE && groups.isNotEmpty()) {
                    DropDownChoice(stringResource(R.string.note_meeting_group), listOf(MINE to none) + groups.map { it.id to it.name }, meetingGroup,
                        enabled = !busy) { picked -> if (picked != meetingGroup) { meetingGroup = picked; meetingId = "" } }
                }
                if (meetingGroup.isNotEmpty()) {
                    val options = listOf("" to none) + listOfNotNull(keptName?.let { meetingId to it }) + meetings.map { it.id to meetingName(it) }
                    DropDownChoice(stringResource(R.string.note_meeting), options, meetingId, enabled = !busy) { meetingId = it }
                }
            }
        }
        if (notice != null) StatusText(notice.spoken(), isError = notice.isError)
        Button(onClick = {
            checked = true
            if (problem == null) {
                val name = if (meetingId.isEmpty()) "" else meetings.firstOrNull { it.id == meetingId }?.let { meetingName(it) } ?: keptName.orEmpty()
                onSave((existing ?: Note(Note.newId(), "", "", groupId = where)).copy(title = title.trim(), text = text.trim(),
                    meetingGroup = if (meetingId.isEmpty()) "" else meetingGroup, meetingId = meetingId, meetingName = name))
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.note_save)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_cancel)) }
    }
}
