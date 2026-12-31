package mv.mns.ngo.ui.notes

import mv.mns.ngo.ui.forWords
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.MeetingsSource
import mv.mns.ngo.data.Note
import mv.mns.ngo.data.NoteSeen
import mv.mns.ngo.data.NoteInput
import mv.mns.ngo.data.NotesSource
import mv.mns.ngo.data.NoteChange
import mv.mns.ngo.data.Paragraphs
import mv.mns.ngo.ui.rememberLiveForm
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.tapRows
import mv.mns.ngo.ui.WritingHelpPage
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.meetings.meetingName
import mv.mns.ngo.ui.spoken

/*
 * Notes (owner, 2026-11-12): "My notes", for the one who writes them only, and each group's notes, for everyone in
 * that group ([groups]: the open groups this person is in, as Home already watches them). A note can be for a meeting.
 * Each paragraph of a note is read on its own and changed on its own (owner, 2026-12-05). A group's notes are its
 * quiet posts: shown with its notices where the organisation has them, following the group's notice settings (who
 * posts, who changes, who takes down; owner, 2026-12-13), each change kept. Without notices: changed by everyone in the
 * group, removed by its writer.
 */

@Composable
internal fun NotesHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium.forWords(text), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

/** Where notes are kept: the person's own ([MINE]) or a group's id. */
internal const val MINE = ""

@Composable
fun NotesArea(orgId: String, actor: Actor, myName: String, groups: List<Group>, onBack: () -> Unit, source: NotesSource = NotesSource(),
              /** The groups this person posts in (their "Who can post"), offered to share a note into. */
              postsIn: List<Group> = groups,
              /**
               * A group's own place, its notices with its quiet posts, when the organisation has notices (owner,
               * 2026-12-05: one place per group, the same from Home and from the group), opened writing [Note] when
               * one is given; null: its notes here.
               */
              groupPlace: (@Composable (Group, Note?, () -> Unit) -> Unit)? = null,
              /** Opened writing a note shared into the app: where ([MINE] or a group's id) and its title and text. */
              startWrite: Pair<String, Note>? = null) {
    var mine by remember(orgId) { mutableStateOf<List<Note>?>(null) }
    var failed by remember(orgId) { mutableStateOf(false) }
    LaunchedEffect(orgId) { source.watchMine(orgId, actor.email).collect { a -> a.onSuccess { mine = it; failed = false }.onFailure { failed = true } } }
    // The group open (null: the first page).
    var openGroup by rememberSaveable { mutableStateOf(startWrite?.first?.takeIf { it != MINE }) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    val group = groups.firstOrNull { it.id == openGroup }
    if (openGroup != null && group != null) {
        // Opened for something shared: Back leaves (to Home), as it was not opened from this list.
        val shared = startWrite?.takeIf { it.first == group.id }?.second
        val back = if (shared != null) onBack else ({ returnTo = "g-${group.id}"; openGroup = null })
        androidx.compose.runtime.key(group.id) {
            if (groupPlace != null) groupPlace(group, shared, back)
            else NotesPlace(orgId, actor, myName, group.id, group.name, groups, null, source, onBack = back, start = shared, postsIn = postsIn)
        }
        return
    }
    NotesPlace(orgId, actor, myName, MINE, stringResource(R.string.notes_heading), groups, mine, source, failed = failed, postsIn = postsIn,
        start = startWrite?.takeIf { it.first == MINE }?.second,
        groupRows = groups.map { g ->
            ClassicRow.Item("g-${g.id}", g.name, stringResource(if (groupPlace != null) R.string.notes_group_place_detail else R.string.notes_group_detail),
                stringResource(R.string.org_open)) { openGroup = g.id }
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
                       onBack: () -> Unit,
                       /** A note to start writing with (shared into the app). */
                       start: Note? = null, postsIn: List<Group> = groups) {
    val groupNotes = if (where != MINE) rememberGroupNotes(orgId, where, source) else null
    val notes = if (where == MINE) loaded else groupNotes?.first
    val notesFailed = if (where == MINE) failed else groupNotes?.second == true
    var open by rememberSaveable(where) { mutableStateOf<String?>(null) }
    var writing by rememberSaveable(where) { mutableStateOf(start != null) }
    var returnTo by rememberSaveable(where) { mutableStateOf<String?>(null) }
    var notice by remember(where) { mutableStateOf<Notice?>(null) }
    val note = notes?.firstOrNull { it.id == open }

    if (writing) {
        NoteWrite(orgId, actor, myName, where, groups, source, onSaved = { id -> writing = false; open = id; notice = Notice(R.string.note_saved, isError = false) },
            onCancel = { writing = false; notice = null; if (start != null) onBack() }, start = start)
        return
    }
    if (open != null && note != null) {
        NoteOpen(orgId, actor, myName, note, groups, source, startNotice = notice, postsIn = postsIn,
            onRemoved = { open = null; returnTo = "write"; notice = Notice(R.string.note_removed, isError = false) },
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
            notes == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notes.isEmpty() -> add(ClassicRow.Line("none", stringResource(R.string.notes_none), tone = ClassicRow.EMPTY))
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

/** A group's notes, live, and whether reading them failed. */
@Composable
internal fun rememberGroupNotes(orgId: String, groupId: String, source: NotesSource = NotesSource()): Pair<List<Note>?, Boolean> {
    var notes by remember(orgId, groupId) { mutableStateOf<List<Note>?>(null) }
    var failed by remember(orgId, groupId) { mutableStateOf(false) }
    LaunchedEffect(orgId, groupId) {
        source.watchGroup(orgId, groupId).collect { a -> a.onSuccess { notes = it; failed = false }.onFailure { failed = true } }
    }
    return notes to failed
}

/**
 * A note's name: its title, or, without one, the first words of its first line (owner, 2026-12-12: a note of one long
 * paragraph had all of it as its heading as well, so it was read twice).
 */
internal fun noteName(n: Note): String = n.title.ifBlank { mv.mns.ngo.data.firstWords(n.text.lines().firstOrNull { it.isNotBlank() }.orEmpty()) }


/** "For the meeting 3, 20 Nov 2026. Written by Ali. Changed by Aisha, 21 Nov 2026." */
@Composable
internal fun aboutNote(n: Note, withWriter: Boolean): String = listOfNotNull(
    n.sharedFrom.ifBlank { null }?.let { stringResource(R.string.note_shared_from, it) },
    n.meetingName.ifBlank { null }?.let { stringResource(R.string.note_for_meeting, it) },
    if (withWriter) stringResource(R.string.note_written_by, n.authorName.ifBlank { n.author }) else null,
    if (withWriter && n.changedByName.isNotBlank() && n.changedOn.isNotBlank()) stringResource(R.string.note_changed_by, n.changedByName, Dates.shown(n.changedOn))
    // To the minute when it is known and not changed since (owner, 2026-12-16), else the day.
    else (if (n.changedOn.isEmpty() && n.writtenAt > 0) Dates.moment(n.writtenAt) else Dates.shown(n.changedOn.ifEmpty { n.writtenOn }))
        .ifBlank { null }?.let { stringResource(R.string.note_on, it) }
).joinToString(" ")

/** Writing a new note in [where] ([MINE] or a group): [onSaved] gets its id. */
@Composable
internal fun NoteWrite(orgId: String, actor: Actor, myName: String, where: String, groups: List<Group>, source: NotesSource,
                       onSaved: (String) -> Unit, onCancel: () -> Unit, start: Note? = null) {
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    val scope = rememberCoroutineScope()
    NoteFormPage(orgId, null, where, groups, busy, notice, onSave = { n ->
        busy = true; notice = null
        val saved = n.copy(author = actor.email, authorName = myName, writtenOn = Conditions.today())
        scope.launch {
            when (val r = source.save(orgId, saved, isNew = true, actor = actor)) {
                ActionResult.Done -> onSaved(saved.id)
                is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
            }
            busy = false
        }
    }, onCancel = onCancel, start = start)
}

/**
 * One note open, live: read paragraph by paragraph; each paragraph changed on its own by whoever may change it (its
 * writer for one's own; everyone in the group for a group's), the whole note changed at once, its changes listed, and
 * shared with another group.
 */
@Composable
internal fun NoteOpen(orgId: String, actor: Actor, myName: String, note: Note, groups: List<Group>, source: NotesSource,
                      startNotice: Notice? = null, onRemoved: () -> Unit, onBack: () -> Unit,
                      /** The groups this person posts in: a note is shared only into those (owner, 2026-12-13). */
                      postsIn: List<Group> = groups,
                      /**
                       * A group's quiet post, as its group's settings say ([mv.mns.ngo.data.NoticeRights.changesNote]); null
                       * where the organisation has no notices: everyone in the group changes it, its writer takes it down.
                       */
                      canChange: Boolean? = null, canRemove: Boolean? = null) {
    var page by rememberSaveable(note.id) { mutableStateOf<String?>(null) }
    // The paragraph's words as it was opened: kept while it is changed, whatever others change meanwhile.
    var opened by rememberSaveable(note.id) { mutableStateOf("") }
    var returnTo by rememberSaveable(note.id) { mutableStateOf<String?>(null) }
    var notice by remember(note.id) { mutableStateOf(startNotice) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val today = Conditions.today()
    val mine = note.author == actor.email
    val changes = canChange ?: (mine || note.groupId.isNotEmpty())
    val removes = canRemove ?: mine
    val paragraphs = Paragraphs.of(note.text)
    // A group's note: opening it marks it seen; everyone in the group sees who has, and when (owner, 2026-12-06).
    var seen by remember(note.id) { mutableStateOf<List<NoteSeen>?>(null) }
    var showSeen by rememberSaveable(note.id) { mutableStateOf(false) }
    if (note.groupId.isNotEmpty()) {
        LaunchedEffect(note.id) { source.markSeen(orgId, note, actor, myName) }
        LaunchedEffect(note.id) { source.watchSeen(orgId, note).collect { a -> a.getOrNull()?.let { seen = it } } }
    }
    fun done(focus: String?, message: Int?) { page = null; returnTo = focus; notice = message?.let { Notice(it, isError = false) } }
    fun changeText(focus: String?, change: (String) -> String?) {
        busy = true; notice = null
        scope.launch {
            when (val r = source.changeText(orgId, note, actor, myName, today, change)) {
                ActionResult.Done -> done(focus, R.string.note_saved)
                is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
            }
            busy = false
        }
    }
    when {
        page == WHOLE && changes -> {
            NoteFormPage(orgId, note, note.groupId, groups, busy, notice, onSave = { n ->
                busy = true; notice = null
                scope.launch {
                    when (val r = source.save(orgId, n.copy(changedOn = today, changedByName = if (mine) "" else myName), isNew = false, actor = actor,
                        before = note, name = myName)) {
                        ActionResult.Done -> done("change", R.string.note_saved)
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            }, onCancel = { done("change", null) })
            return
        }
        page == HISTORY -> { NoteChangesPage(orgId, note, source) { done("history", null) }; return }
        page == SHARE -> {
            ShareToGroupPage(noteName(note), postsIn.filter { it.id != note.groupId }, busy, notice, onShare = { g ->
                busy = true; notice = null
                scope.launch {
                    val from = groups.firstOrNull { it.id == note.groupId }?.name ?: myName
                    when (val r = source.shareTo(orgId, note, g.id, from, actor, myName, today)) {
                        ActionResult.Done -> { page = null; returnTo = "to-group"; notice = Notice(R.string.note_shared_to, args = listOf(g.name), isError = false) }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            }, onCancel = { done("to-group", null) })
            return
        }
        page != null && changes && (page == ADD_START || page!!.startsWith("p-")) -> {
            val i = page!!.removePrefix("p-").toIntOrNull() ?: -1
            val was = opened
            ParagraphPage(was, adding = page == ADD_START, canJoin = i > 0, busy, notice,
                onSave = { written ->
                    if (page == ADD_START) changeText("add-start") { now -> Paragraphs.addAfter(now, -1, "", written) }
                    else changeText("p-$i") { now -> Paragraphs.change(now, i, was, written) }
                },
                onAddAfter = { written -> changeText("p-$i") { now -> Paragraphs.addAfter(now, i, was, written) } },
                onJoin = {
                    changeText("p-${i - 1}") { now ->
                        // The one above as it is now, where this paragraph is now.
                        val ps = Paragraphs.of(now)
                        val k = ps.indexOf(was).takeIf { ps.count { it == was } == 1 } ?: i
                        Paragraphs.joinAbove(now, k, was, ps.getOrElse(k - 1) { "" })
                    }
                },
                onCancel = { done(page, null) })
            return
        }
    }
    val context = LocalContext.current
    var confirming by rememberSaveable(note.id) { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    val change = stringResource(R.string.note_paragraph_change)
    val about = aboutNote(note, note.groupId.isNotEmpty())
    val orgName = mv.mns.ngo.ui.classes.LocalOrgName.current
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice!!.spoken(), notice!!.isError, live = true))
        }
        add(ClassicRow.Line("about", about))
        // Each paragraph on its own, opened to change it (owner, 2026-12-05: "edit the middle of the paragraph").
        if (changes && paragraphs.isNotEmpty()) add(ClassicRow.Line("p-how", stringResource(R.string.paragraphs_tap_to_change), tone = ClassicRow.WAIT))
        paragraphs.forEachIndexed { i, line ->
            // A separator line is drawn as one (changed with the whole note), never an entry to open.
            if (mv.mns.ngo.data.Paragraphs.isSeparator(line)) { add(ClassicRow.Divider("p-$i")); return@forEachIndexed }
            if (changes) add(ClassicRow.Item("p-$i", line, null, change, paragraph = true) { opened = line; page = "p-$i"; notice = null })
            else add(ClassicRow.Line("p-$i", line, paragraph = true))
            addAll(tapRows("t-$i", line) { notice = Notice(R.string.notice_tap_no_app) })
        }
        if (changes) {
            add(ClassicRow.Action("add-start", stringResource(R.string.note_paragraph_add_start), enabled = !busy) { opened = ""; page = ADD_START; notice = null })
            add(ClassicRow.Action("change", stringResource(R.string.note_change), enabled = !busy) { page = WHOLE; notice = null })
        }
        seen?.let { s ->
            add(ClassicRow.Heading("h-seen", pluralStringResource(R.plurals.notice_reads_heading, s.size, s.size)))
            if (s.isNotEmpty()) {
                add(ClassicRow.Action("seen-show", stringResource(if (showSeen) R.string.notice_reads_hide else R.string.notice_reads_show)) { showSeen = !showSeen })
                if (showSeen) s.forEach { p -> add(ClassicRow.Line("seen-${p.email}", if (p.at > 0) stringResource(R.string.notice_read_line,
                    p.name.ifBlank { p.email }, Dates.moment(p.at)) else p.name.ifBlank { p.email })) }
            }
        }
        // Shared as text, a Word file or a PDF (owner, 2026-12-27), the files with the organisation's letterhead.
        add(ClassicRow.Action("share", stringResource(R.string.note_share_text)) { share(context, note) })
        add(ClassicRow.Action("share-word", stringResource(R.string.note_share_word)) {
            notice = mv.mns.ngo.ui.ShareFile.share(context, mv.mns.ngo.data.Docx.fromHtml(noteWord(note, orgName)), fileNameOf(note) + ".docx",
                mv.mns.ngo.ui.home.SharedContent.DOCX)
        })
        add(ClassicRow.Action("share-pdf", stringResource(R.string.note_share_pdf)) {
            // The organisation's look read when asked for, so the note's page itself never waits for it.
            scope.launch {
                val look = runCatching { mv.mns.ngo.data.LookSource().watch(orgId).first().getOrNull() }.getOrNull() ?: mv.mns.ngo.data.OrgLook()
                notice = runCatching { notePdf(note, about, look, orgName) }.fold(
                    { mv.mns.ngo.ui.ShareFile.share(context, it, fileNameOf(note) + ".pdf", "application/pdf") }, { Notice(R.string.export_failed) })
            }
        })
        if (postsIn.any { it.id != note.groupId }) add(ClassicRow.Action("to-group", stringResource(R.string.note_share_group), enabled = !busy) { page = SHARE; notice = null })
        if (note.groupId.isNotEmpty()) add(ClassicRow.Action("history", stringResource(R.string.note_changes_open)) { page = HISTORY; notice = null })
        if (removes) {
            if (!confirming) add(ClassicRow.Action("remove", stringResource(R.string.note_remove), enabled = !busy) { confirming = true })
            else {
                add(ClassicRow.Line("remove-ask", stringResource(R.string.note_remove_ask), live = true))
                add(ClassicRow.Action("remove-yes", stringResource(R.string.policy_remove_yes), enabled = !busy) {
                    confirming = false; busy = true; notice = null
                    scope.launch {
                        when (val r = source.remove(orgId, note, actor)) {
                            ActionResult.Done -> onRemoved()
                            is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                        }
                        busy = false
                    }
                })
                add(ClassicRow.Action("remove-no", stringResource(R.string.notice_remove_no)) { confirming = false })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.notes_back), onClick = onBack))
    }
    ClassicPage(top = { NotesHeading(noteName(note)) }, rows = rows, focusId = returnTo, findable = true)
}

private const val WHOLE = "whole"
private const val HISTORY = "history"
private const val SHARE = "share"
internal const val ADD_START = "add-start"

/**
 * One paragraph changed on its own: a new line written in it makes two paragraphs there; all its words taken out
 * removes it; joined onto the one above; or a new paragraph put after it ([adding]: a new one at the start).
 */
@Composable
internal fun ParagraphPage(was: String, adding: Boolean, canJoin: Boolean, busy: Boolean, notice: Notice?, onSave: (String) -> Unit,
                          onAddAfter: (String) -> Unit, onJoin: () -> Unit, onCancel: () -> Unit) {
    var text by rememberSaveable(was) { mutableStateOf(if (adding) "" else was) }
    var after by rememberSaveable(was) { mutableStateOf("") }
    var addingAfter by rememberSaveable(was) { mutableStateOf(false) }
    BackHandler(enabled = !busy, onBack = onCancel)
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { NotesHeading(stringResource(if (adding) R.string.note_paragraph_add_start else R.string.note_paragraph_heading)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            notice != null -> StatusText(notice.spoken(), notice.isError, paragraph)
        }
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!addingAfter) TextInput(text, { text = it }, stringResource(R.string.note_paragraph), kind = InputKind.Lines, enabled = !busy,
                    help = stringResource(R.string.note_paragraph_help))
                else TextInput(after, { after = it }, stringResource(R.string.note_paragraph_new), kind = InputKind.Lines, enabled = !busy)
            }
        }
        if (addingAfter) {
            Button(onClick = { onAddAfter(after) }, enabled = !busy && after.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.note_paragraph_add_save))
            }
            OutlinedButton(onClick = { addingAfter = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.notice_cancel))
            }
        } else {
            Button(onClick = { onSave(text) }, enabled = !busy && (text != was || adding), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.note_paragraph_save))
            }
            if (!adding) {
                OutlinedButton(onClick = { addingAfter = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.note_paragraph_add_after))
                }
                if (canJoin) OutlinedButton(onClick = onJoin, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.note_paragraph_join))
                }
            }
            OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_cancel)) }
        }
    }
}

/** A group's note's changes, newest first: who, when, and what was taken out and written. */
@Composable
private fun NoteChangesPage(orgId: String, note: Note, source: NotesSource, onBack: () -> Unit) {
    var changes by remember(note.id) { mutableStateOf<List<NoteChange>?>(null) }
    LaunchedEffect(note.id) { source.watchChanges(orgId, note).collect { a -> a.getOrNull()?.let { changes = it } } }
    ChangesPage(stringResource(R.string.note_changes_heading, noteName(note)), changes, stringResource(R.string.note_back_to_note), onBack)
}

/**
 * A post's changes, newest first: who, when, and what was taken out and written. The same for a quiet post and a notice
 * (owner, 2026-12-24: with a notification or quietly is only how a post reaches people).
 */
@Composable
internal fun ChangesPage(heading: String, changes: List<NoteChange>?, backWord: String, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val rows = buildList {
        when {
            changes == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            changes.isEmpty() -> add(ClassicRow.Line("none", stringResource(R.string.note_changes_none), tone = ClassicRow.EMPTY))
        }
        changes.orEmpty().forEachIndexed { k, c ->
            add(ClassicRow.Heading("h-$k", stringResource(R.string.note_changed_by, c.by, Dates.shown(c.on))))
            val before = Paragraphs.of(c.before); val after = Paragraphs.of(c.after)
            before.filter { it !in after }.forEachIndexed { i, p -> add(ClassicRow.Line("o-$k-$i", stringResource(R.string.note_change_out, p))) }
            after.filter { it !in before }.forEachIndexed { i, p -> add(ClassicRow.Line("i-$k-$i", stringResource(R.string.note_change_in, p))) }
        }
        add(ClassicRow.Action("back", backWord, onClick = onBack))
    }
    ClassicPage(top = { NotesHeading(heading) }, rows = rows)
}

/** Choosing a group to give a copy of a post ([name]) to: a quiet post or a notice alike. */
@Composable
internal fun ShareToGroupPage(name: String, groups: List<Group>, busy: Boolean, notice: Notice?, onShare: (Group) -> Unit, onCancel: () -> Unit) {
    BackHandler(enabled = !busy, onBack = onCancel)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("help", stringResource(R.string.note_share_group_help)))
        groups.forEach { g -> add(ClassicRow.Item("g-${g.id}", g.name, null, stringResource(R.string.note_share_here)) { if (!busy) onShare(g) }) }
        add(ClassicRow.Action("back", stringResource(R.string.notice_cancel), onClick = onCancel))
    }
    ClassicPage(top = { NotesHeading(stringResource(R.string.note_share_group_heading, name)) }, rows = rows)
}

/** A file name from the note's name, without characters phones refuse. */
private fun fileNameOf(n: Note): String = noteName(n).take(80).replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().ifBlank { "Note" }

/** The note as a Word file: its name as the title, then its paragraphs, lists and tables as the report's are written. */
internal fun noteWord(n: Note, orgName: String): String =
    mv.mns.ngo.ui.reports.reportDocument(noteName(n), listOf("" to n.text), org = orgName)

/**
 * The note as a PDF with the organisation's letterhead: its name, who wrote it and when, then its words, carried on
 * from page to page however long it is (owner, 2026-12-27).
 */
internal fun notePdf(n: Note, about: String, look: mv.mns.ngo.data.OrgLook, orgName: String): ByteArray {
    val rtl = (noteName(n) + n.text).any { it in '\u0780'..'\u07BF' }
    return mv.mns.ngo.ui.documents.DocumentPdf.make(look, mv.mns.ngo.data.DocDesign(), orgName, rtl) {
        title(noteName(n))
        text(about, 10f, after = 10f)
        n.text.lines().forEach { line -> if (line.isBlank()) gap(6f) else text(line, 11.5f, after = 5f) }
    }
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
                         onSave: (Note) -> Unit, onCancel: () -> Unit, meetingsSource: MeetingsSource = MeetingsSource(),
                         /** A new note's title and text to start from (shared into the app). */
                         start: Note? = null) {
    var title by rememberSaveable { mutableStateOf(existing?.title ?: start?.title.orEmpty()) }
    var text by rememberSaveable { mutableStateOf(existing?.text ?: start?.text.orEmpty()) }
    // A new note can start for a meeting (a joint meeting's committee note, kept by another committee).
    var meetingGroup by rememberSaveable { mutableStateOf(existing?.meetingGroup?.ifEmpty { null } ?: start?.meetingGroup?.ifEmpty { null } ?: where) }
    var meetingId by rememberSaveable { mutableStateOf(existing?.meetingId ?: start?.meetingId.orEmpty()) }
    // Live (LiveForm): someone else saving this note while it is being changed here reaches this page at once.
    fun onPage() = listOf(title, text, meetingGroup, meetingId)
    var startedWith by remember { mutableStateOf(onPage()) }
    val live = rememberLiveForm(existing, unchangedHere = { onPage() == startedWith }) { n ->
        title = n.title; text = n.text; meetingGroup = n.meetingGroup.ifEmpty { where }; meetingId = n.meetingId; startedWith = onPage()
    }
    var checked by rememberSaveable { mutableStateOf(false) }
    var helping by rememberSaveable { mutableStateOf(false) }
    if (helping) { WritingHelpPage(forPolicy = false, onBack = { helping = false }); return }
    var meetings by remember(meetingGroup) { mutableStateOf<List<Meeting>>(emptyList()) }
    if (meetingGroup.isNotEmpty()) LaunchedEffect(meetingGroup) {
        meetingsSource.watchList(orgId, meetingGroup).collect { a -> a.onSuccess { meetings = it.sortedByDescending { m -> m.date + m.time } } }
    }
    BackHandler(enabled = !busy, onBack = onCancel)
    val problem = NoteInput.problem(title, text)
    val none = stringResource(R.string.note_meeting_none)
    // A meeting no longer listed (removed) keeps its name, so the note still says what it was for.
    val from = existing ?: start
    val keptName = from?.meetingName?.takeIf { from.meetingId == meetingId && meetingId.isNotEmpty() && meetings.none { it.id == meetingId } }
    Page(top = { NotesHeading(stringResource(if (existing == null) R.string.note_write else R.string.note_change)) }) {
        live.Shown(busy)
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(title, { title = it }, stringResource(R.string.note_title), kind = InputKind.Words, enabled = !busy)
                // Typing "/" on its own puts in a link, phone number or email (owner, 2026-12-06).
                val slashContext = LocalContext.current
                val textFocus = remember { mv.mns.ngo.ui.InputFocus() }
                TextInput(text, { new -> mv.mns.ngo.ui.SlashMenu.watch(slashContext, textFocus, text, new, mv.mns.ngo.ui.SlashMenu.WRITING); text = new },
                    stringResource(R.string.note_text), kind = InputKind.Lines, enabled = !busy,
                    error = if (checked) problem?.let { stringResource(it) } else null, focus = textFocus, help = stringResource(R.string.slash_help_short))
                OutlinedButton(onClick = { helping = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.writing_help_open))
                }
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
                onSave((existing ?: Note(start?.id?.ifEmpty { null } ?: Note.newId(), "", "", groupId = where)).copy(title = title.trim(), text = text.trim(),
                    meetingGroup = if (meetingId.isEmpty()) "" else meetingGroup, meetingId = meetingId, meetingName = name))
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.note_save)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_cancel)) }
    }
}
