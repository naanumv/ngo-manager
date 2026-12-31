package mv.mns.ngo.ui.notices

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.BoardNotice
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.NoticeAudience
import mv.mns.ngo.data.NoticeInput
import mv.mns.ngo.data.NoticeKinds
import mv.mns.ngo.data.NoticeRights
import mv.mns.ngo.data.NoticeRead
import mv.mns.ngo.data.NoticeText
import mv.mns.ngo.data.Paragraphs
import mv.mns.ngo.data.NoticesSource
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.NoticeResponse
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Responding
import mv.mns.ngo.data.SelfServiceSource
import androidx.compose.ui.semantics.stateDescription
import mv.mns.ngo.ui.rememberLiveForm
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.tapRows
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/*
 * The notice board (owner, 2026-11-12): the board, a notice read paragraph by paragraph with its numbers, emails and
 * links to tap, and the form to post one. Everyone in the organisation reads it; those with "Post notices" post,
 * change and take notices down, and see who has read each.
 */

@Composable
internal fun NoticeHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium.forWords(text), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

/**
 * The notice board for [actor] ([myName]: how they are named to whoever posts), or one group's notices when
 * [given] has a group. [given]: what they may post, change and see. [startAt]: a notice to open first (from Home);
 * back from it then returns to [onBack].
 */
@Composable
fun NoticesArea(orgId: String, actor: Actor, myName: String, given: NoticeRights, startAt: String? = null,
                /**
                 * A group's page with its quiet posts too (its notes; owner, 2026-12-05: one place per group, posted with
                 * a notification or quietly, the same list from the group and from Home's notes).
                 */
                quietPosts: Boolean = false, onBack: () -> Unit,
                /** Opened writing what was shared into the app: a quiet post here, or a notice. */
                startQuiet: mv.mns.ngo.data.Note? = null, startNotice: BoardNotice? = null) {
    // Every group, so who a notice reaches is worked out from the whole ladder (not only this person's groups).
    var allGroups by remember(orgId) { mutableStateOf<List<Group>?>(null) }
    LaunchedEffect(orgId) { mv.mns.ngo.data.GroupsSource().watchList(orgId).collect { answer -> answer.getOrNull()?.let { allGroups = it } } }
    val rights = allGroups?.let { NoticeRights(given.me, given.canPostEveryone, given.mine, it, given.group, given.boardKinds) } ?: given
    val group = rights.group
    // The board: the organisation's notices and those of the groups this person is in; a group's page: its own.
    val source = remember(group?.id) { NoticesSource(group = group?.id) }
    val boardGroups = rights.mine.filter { it.includes(rights.me) }.map { it.id }
    var notices by remember(orgId, group?.id) { mutableStateOf<List<BoardNotice>?>(null) }
    var failed by remember(orgId, group?.id) { mutableStateOf(false) }
    // Those who post on the board also follow the notices they sent to chosen groups only.
    val sentIn = if (group == null && rights.canPostEveryone) allGroups.orEmpty().map { it.id } else emptyList()
    LaunchedEffect(orgId, group?.id, boardGroups, sentIn) {
        (if (group != null) source.watch(orgId)
            else source.watchBoard(orgId, boardGroups, rights.me.email.takeIf { sentIn.isNotEmpty() }, sentIn))
            .collect { answer -> answer.onSuccess { notices = it; failed = false }.onFailure { failed = true } }
    }
    // The member form, for details a notice fills in from each responder's record and for asking them.
    var membersForm by remember(orgId) { mutableStateOf(MemberForm(emptyList())) }
    LaunchedEffect(orgId) { PeopleSource().watchForm(orgId).collect { answer -> answer.getOrNull()?.let { membersForm = it } } }
    var peopleForm by remember(orgId) { mutableStateOf(MemberForm(emptyList())) }
    LaunchedEffect(orgId) { mv.mns.ngo.data.PeopleQuestionsSource().watchForm(orgId).collect { answer -> answer.getOrNull()?.let { peopleForm = it } } }
    // The details a response may take from one's own record (owner, 2026-12-07: anyone in People, not only members):
    // the member form's questions, then People's everyday ones (sensitive answers never).
    val memberForm = MemberForm(membersForm.fields + peopleForm.fields.filter { f -> !f.sensitive && membersForm.field(f.id) == null })
    // Classes a notice can open for joining: those this person may see in full (looking after classes); none otherwise.
    var classes by remember(orgId) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    LaunchedEffect(orgId) { mv.mns.ngo.data.ClassesSource().watchAll(orgId).collect { a -> a.getOrNull()?.let { all -> classes = all.filter { !it.finished }.map { it.id to it.name } } } }
    var open by rememberSaveable { mutableStateOf(startAt) }
    // The group's quiet posts (its notes), for those in it; one open, one being written, and the choice of how to post.
    val notesSource = remember { mv.mns.ngo.data.NotesSource() }
    val quietHere = quietPosts && group != null && group.includes(rights.me)
    val quiet = if (quietHere) mv.mns.ngo.ui.notes.rememberGroupNotes(orgId, group!!.id, notesSource).first else null
    var openNote by rememberSaveable { mutableStateOf<String?>(null) }
    var writingNote by rememberSaveable { mutableStateOf(startQuiet != null) }
    var choosingHow by rememberSaveable { mutableStateOf(false) }
    // Bringing in posts kept elsewhere, when the group's set-up allows it, by those who post its notices.
    var bringingIn by rememberSaveable { mutableStateOf(false) }
    val bringsIn = quietHere && group!!.importsPosts && rights.canPostHere
    // The notice whose response is being written.
    var respondingTo by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var writing by rememberSaveable { mutableStateOf(startNotice != null) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val today = Conditions.today()

    val myGroups = rights.mine.filter { it.includes(rights.me) }
    // Posting, quietly or with a notification, is for those the group's "Who can post" names (owner, 2026-12-13: the
    // setting decides who posts at all; each post then asks how).
    if (writingNote && quietHere && rights.canPostHere) {
        mv.mns.ngo.ui.notes.NoteWrite(orgId, actor, myName, group!!.id, myGroups, notesSource,
            onSaved = { id -> writingNote = false; openNote = id; notice = Notice(R.string.note_saved, isError = false) },
            onCancel = { writingNote = false; notice = null; if (startQuiet != null) onBack() }, start = startQuiet)
        return
    }
    if (bringingIn && bringsIn) {
        mv.mns.ngo.ui.notes.PostsImportPage(group!!.name, quiet.orEmpty(), busy, notice,
            onBringIn = { posts ->
                busy = true; notice = null
                scope.launch {
                    notice = when (val r = notesSource.bringIn(orgId, group.id, posts, "i" + System.currentTimeMillis(), actor, myName, today)) {
                        ActionResult.Done -> { bringingIn = false; returnTo = "bring-in"; Notice(R.string.posts_import_saved, args = listOf(posts.size.toString()), isError = false) }
                        is ActionResult.Problem -> Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            },
            onUndo = { id ->
                busy = true; notice = null
                scope.launch {
                    notice = when (val r = notesSource.undoBringIn(orgId, group.id, id, actor)) {
                        ActionResult.Done -> Notice(R.string.posts_import_undone, isError = false)
                        is ActionResult.Problem -> Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            },
            onBack = { bringingIn = false; returnTo = "bring-in"; notice = null })
        return
    }
    val noteOpen = quiet?.firstOrNull { it.id == openNote }
    if (openNote != null && noteOpen != null) {
        mv.mns.ngo.ui.notes.NoteOpen(orgId, actor, myName, noteOpen, myGroups, notesSource, startNotice = notice,
            postsIn = myGroups.filter { it.postsNotices(rights.me) },
            canChange = rights.changesNote(noteOpen, group!!), canRemove = rights.managesNote(noteOpen, group),
            onRemoved = { openNote = null; returnTo = "post"; notice = Notice(R.string.note_removed, isError = false) },
            onBack = { returnTo = "q-${noteOpen.id}"; openNote = null; notice = null })
        return
    }
    if (choosingHow) {
        // How to post (owner, 2026-12-05: as Telegram asks, with a notification or without).
        BackHandler { choosingHow = false }
        val rows = buildList {
            add(ClassicRow.Action("loud", stringResource(R.string.post_with_notification), ClassicRow.FILLED) {
                choosingHow = false; editing = null; writing = true; notice = null
            })
            add(ClassicRow.Action("quiet", stringResource(R.string.post_quietly)) { choosingHow = false; writingNote = true; notice = null })
            add(ClassicRow.Line("help", stringResource(R.string.post_how_help)))
            add(ClassicRow.Action("back", stringResource(R.string.notice_cancel)) { choosingHow = false })
        }
        ClassicPage(top = { NoticeHeading(stringResource(R.string.notice_post)) }, rows = rows)
        return
    }
    if (writing && allGroups == null) {
        BackHandler { writing = false }
        Page(top = { NoticeHeading(stringResource(R.string.notice_post)) }) { StatusText(stringResource(R.string.working), isError = false) }
        return
    }
    if (writing) {
        // The notice as it was when its change began, against the live one (independent review, 2026-11-17): a change
        // made meanwhile by someone else is said, as on other screens, and a notice taken down meanwhile is not
        // posted again as a new one.
        val live = notices?.firstOrNull { it.id == editing }
        val existing = remember(editing) { live }
        val gone = editing != null && existing != null && notices != null && live == null
        // The form follows the notice as saved now (LiveForm), so a change made meanwhile is taken in or said at once.
        NoticeFormPage(live ?: existing, memberForm, busy, notice ?: if (gone) Notice(R.string.removed_elsewhere) else null,
            onSave = { n ->
                if (gone) return@NoticeFormPage
                busy = true; notice = null
                scope.launch {
                    val posted = if (existing == null) n.copy(postedBy = actor.email, postedByName = myName, postedOn = today)
                        else n.copy(changedOn = today, changedByName = myName, changedAt = System.currentTimeMillis())
                    // Kept where it belongs: the group's notices, or (for everyone) the organisation's board.
                    val where = if (posted.group == null) NoticesSource() else NoticesSource(group = posted.group)
                    when (val result = where.save(orgId, posted, existing, actor)) {
                        ActionResult.Done -> {
                            // A new notice reaches those it is for on their phones too; a change does not notify again.
                            if (existing == null) mv.mns.ngo.data.Push.tell(orgId, mv.mns.ngo.data.Push.NOTICE,
                                *listOfNotNull(posted.group, posted.id).toTypedArray())
                            writing = false; editing = null; open = posted.id; notice = Notice(R.string.notice_saved, isError = false)
                        }
                        is ActionResult.Problem -> notice = Notice(result.message)
                    }
                    busy = false
                }
            },
            onCancel = { writing = false; notice = null; if (startNotice != null && existing == null) onBack() },
            prefill = startNotice.takeIf { existing == null },
            earlier = notices.orEmpty(), group = group, groups = rights.all, canPostEveryone = rights.canPostEveryone, classes = classes,
            boardKinds = rights.boardKinds)
        return
    }
    val shown = notices?.firstOrNull { it.id == open }
    val asking = shown?.responding
    if (respondingTo != null && shown != null && shown.id == respondingTo && asking != null) {
        RespondArea(orgId, shown, asking, memberForm, actor, myName, today, source.of(shown), rights.via(shown),
            onDone = { sent -> respondingTo = null; notice = if (sent) Notice(R.string.notice_respond_sent, isError = false) else null })
        return
    }
    if (open != null && shown != null) {
        // Read here: its notification goes from the phone, as in Telegram.
        mv.mns.ngo.ui.SeenHere(mv.mns.ngo.Notifications.noticeTopic(orgId, shown.id))
        val back = { if (startAt != null && open == startAt) onBack() else { returnTo = "n-${shown.id}"; open = null; notice = null } }
        // Who it reaches, said on it (owner, 2026-12-13: a committee's notice was on the organisation's board, and those
        // who did not post it could not tell what was chosen).
        val seenBy = when {
            shown.group == null && shown.groupName.isNotBlank() -> stringResource(R.string.notice_audience_everyone_said)
            shown.group != null -> stringResource(R.string.notice_audience_said, (shown.targets.ifEmpty { listOf(shown.group) })
                .mapNotNull { id -> (rights.all + rights.mine).firstOrNull { it.id == id }?.name }.distinct().joinToString(", "))
            else -> null
        }
        NoticePage(orgId, shown, actor, myName, rights.manages(shown), busy, notice, seenBy = seenBy, canChange = rights.changes(shown),
            seesResponses = rights.seesResponses(shown),
            // Adding to a class: those who manage classes, or people of a committee the responses are shared with (it may
            // look after the class); the database decides in the end.
            addsToClasses = rights.me.owner || mv.mns.ngo.data.Permission.ManageClasses.id in rights.me.permissions ||
                shown.responding?.sharedWith.orEmpty().any { id -> rights.mine.any { it.id == id && it.includes(rights.me) } },
            // Who has seen a group's notice: everyone in the group that posted it, its work being shared (owner, 2026-12-06).
            seesReads = rights.manages(shown) || (shown.group != null && rights.mine.any { it.id == shown.group }),
            onChange = { editing = shown.id; writing = true; notice = null },
            postsIn = myGroups.filter { it.postsNotices(rights.me) },
            fromName = (rights.all + rights.mine).firstOrNull { it.id == shown.group }?.name ?: shown.groupName.ifBlank { stringResource(R.string.notices_heading) },
            onChangeText = { change, done ->
                // Applied to the notice as it is saved now, so someone else's change meanwhile is never overwritten.
                val now = notices?.firstOrNull { it.id == shown.id }
                val after = now?.let { change(it.text) }
                when {
                    now == null -> { notice = Notice(R.string.removed_elsewhere); done(false) }
                    after == null -> { notice = Notice(R.string.note_changed_meanwhile); done(false) }
                    after.isBlank() -> { notice = Notice(R.string.notice_error_text); done(false) }
                    else -> {
                        busy = true; notice = null
                        scope.launch {
                            val changed = now.copy(text = after.trim(), changedOn = today, changedByName = myName, changedAt = System.currentTimeMillis())
                            when (val result = source.of(now).save(orgId, changed, now, actor)) {
                                ActionResult.Done -> { notice = Notice(R.string.notice_saved, isError = false); done(true) }
                                is ActionResult.Problem -> { notice = Notice(result.message); done(false) }
                            }
                            busy = false
                        }
                    }
                }
            },
            onRemove = {
                busy = true; notice = null
                scope.launch {
                    when (val result = source.of(shown).remove(orgId, shown, actor)) {
                        ActionResult.Done -> { open = null; returnTo = "post"; notice = Notice(R.string.notice_removed, isError = false) }
                        is ActionResult.Problem -> notice = Notice(result.message)
                    }
                    busy = false
                }
            },
            onBack = back, source = source.of(shown), via = rights.via(shown), memberForm = memberForm,
            onRespond = { respondingTo = shown.id; notice = null })
        return
    }
    BackHandler(onBack = onBack)
    NoticeBoardPage(notices, failed, actor.email, rights, today, returnTo, notice, orgId,
        onOpen = { open = it; notice = null },
        // Asked how to post where the group keeps quiet posts too; else straight to the notice.
        onPost = { if (quietHere) choosingHow = true else { editing = null; writing = true }; notice = null },
        onBack = onBack, quiet = quiet, onOpenQuiet = { openNote = it; notice = null },
        onBringIn = if (bringsIn) ({ bringingIn = true; notice = null }) else null)
}

/** Where a board opens: the organisation's on its own notices, a group's ([group]) on all of its own. */
internal fun boardOpensOn(group: String?): String = if (group == null) ORGANISATION else ""

/** The notices [from] one place: "" everywhere, [ORGANISATION] the organisation's own, or one group's by its id. */
internal fun noticesFrom(notices: List<BoardNotice>, from: String): List<BoardNotice> =
    notices.filter { n -> from.isEmpty() || (from == ORGANISATION && n.group == null) || n.group == from }

/** The board: what is on it now (pinned first, then the newest), each said new until read; past notices for those who post. */
@Composable
private fun NoticeBoardPage(notices: List<BoardNotice>?, failed: Boolean, email: String, rights: NoticeRights, today: String, returnTo: String?,
                            notice: Notice?, orgId: String, onOpen: (String) -> Unit, onPost: () -> Unit, onBack: () -> Unit,
                            /** The group's quiet posts (null: none here), each opened with [onOpenQuiet]. */
                            quiet: List<mv.mns.ngo.data.Note>? = null, onOpenQuiet: (String) -> Unit = {},
                            /** Brings in posts kept elsewhere; null when this group does not allow it or this person may not. */
                            onBringIn: (() -> Unit)? = null) {
    // On the board, notices from several places can be narrowed to one: the organisation's own, or one group's. The
    // organisation's board opens on its own notices (owner, 2026-12-20: a group's are on My notes and group notes);
    // Everywhere and each group stay a choice away.
    var from by rememberSaveable { mutableStateOf(boardOpensOn(rights.group?.id)) }
    val places = notices.orEmpty().mapNotNull { it.group }.distinct()
    val fromChoices = if (rights.group == null && places.isNotEmpty()) listOf("" to stringResource(R.string.notices_from_all),
        ORGANISATION to stringResource(R.string.notices_from_organisation)) +
        places.mapNotNull { id -> (rights.all + rights.mine).firstOrNull { it.id == id }?.let { id to it.name } }.distinctBy { it.first } else emptyList()
    val shown = noticesFrom(notices.orEmpty(), from)
    val current = shown.filter { it.current(today) }
    // Past notices for those who may change them.
    val past = shown.filter { !it.current(today) && rights.manages(it) }
    val read = rememberReads(orgId, current, email)
    var showPast by rememberSaveable { mutableStateOf(false) }
    val open = stringResource(R.string.org_open)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (rights.canPostHere) add(ClassicRow.Action("post", stringResource(R.string.notice_post), ClassicRow.FILLED, onClick = onPost))
        if (fromChoices.size > 2) add(ClassicRow.Choice("from", stringResource(R.string.notices_from), fromChoices, from) { from = it })
        when {
            notices == null && failed -> add(ClassicRow.Line("failed", stringResource(R.string.notices_failed), error = true))
            notices == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            current.isEmpty() && quiet.isNullOrEmpty() -> add(ClassicRow.Line("none", stringResource(R.string.notices_none), tone = ClassicRow.EMPTY))
        }
        // One list in the order things were posted (owner, 2026-12-16): quietly or with a notification is only how it was
        // sent, said on the post itself. Pinned notices stay first.
        val quietWord = stringResource(R.string.posts_quiet_mark)
        PostsOrder.merged(current, quiet.orEmpty()).forEach { post ->
            when (post) {
                is BoardNotice -> add(ClassicRow.Item("n-${post.id}", post.title, aboutWords(post, read[post.id]), open) { onOpen(post.id) })
                is mv.mns.ngo.data.Note -> add(ClassicRow.Item("q-${post.id}", mv.mns.ngo.ui.notes.noteName(post),
                    quietWord + " " + mv.mns.ngo.ui.notes.aboutNote(post, withWriter = true), open) { onOpenQuiet(post.id) })
            }
        }
        if (past.isNotEmpty()) {
            add(ClassicRow.Heading("h-past", pluralStringResource(R.plurals.notices_past, past.size, past.size)))
            add(ClassicRow.Action("past-show", stringResource(if (showPast) R.string.notices_past_hide else R.string.notices_past_show)) { showPast = !showPast })
            if (showPast) past.forEach { n -> add(ClassicRow.Item("n-${n.id}", n.title, aboutWords(n, null), open) { onOpen(n.id) }) }
        }
        if (onBringIn != null) add(ClassicRow.Action("bring-in", stringResource(R.string.posts_import_open), onClick = onBringIn))
        add(ClassicRow.Action("back", stringResource(if (rights.group == null) R.string.notices_back_home else R.string.group_notices_back),
            onClick = onBack))
    }
    ClassicPage(top = { NoticeHeading(rights.group?.let { stringResource(R.string.group_notices_heading, it.name) }
        ?: stringResource(R.string.notices_heading)) }, rows = rows, focusId = returnTo)
}

/** The board's own notices, in the choice of where notices are from. */
internal const val ORGANISATION = "@organisation"

/** Whether [email] has read each of [notices], live (missing while not known yet); each read where the notice is kept. */
@Composable
internal fun rememberReads(orgId: String, notices: List<BoardNotice>, email: String): Map<String, Boolean> {
    var read by remember(orgId, email) { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    val keys = notices.map { it.id to it.group }
    LaunchedEffect(orgId, email, keys) {
        coroutineScope {
            keys.forEach { (id, group) ->
                launch { NoticesSource(group = group).watchRead(orgId, id, email).collect { answer -> answer.getOrNull()?.let { read = read + (id to it) } } }
            }
        }
    }
    return read
}

/** "New. Pinned. Asks for a response by 20 Nov 2026. From the Education committee. Posted by Ali Sameem on 12 Nov 2026." */
@Composable
internal fun aboutWords(n: BoardNotice, read: Boolean?): String = listOfNotNull(
    // What matters most first (independent review, 2026-11-17): new, then pinned, then whether it asks for a response.
    if (read == false) stringResource(R.string.notice_new) else null,
    if (n.pinned) stringResource(R.string.notice_pinned) else null,
    n.responding?.let { r -> if (r.closesOn.isBlank()) stringResource(R.string.notice_asks_response)
        else stringResource(R.string.notice_asks_response_until, Dates.shown(r.closesOn)) },
    n.groupName.ifBlank { null }?.let { stringResource(R.string.notice_from_group, it) },
    // To the minute where it is known (owner, 2026-12-16), the day alone for a notice posted before.
    stringResource(R.string.notice_posted_by, n.postedByName.ifBlank { n.postedBy }, if (n.postedAt > 0) Dates.moment(n.postedAt) else Dates.shown(n.postedOn))
).joinToString(" ")

/**
 * One notice: who posted it and when, then each paragraph on its own, each followed by what it has to tap ("Call
 * 7553755", "Write to info@bvism.mv", "Open www.bvism.mv"). Opening it marks it read. Those who post also see who has
 * read it, and change or take it down.
 */
@Composable
private fun NoticePage(orgId: String, n: BoardNotice, actor: Actor, myName: String, canPost: Boolean, busy: Boolean, notice: Notice?,
                       /** Who it reaches, in words; null for the organisation's own notices (everyone). */
                       seenBy: String?,
                       /** Changes it, being one who manages it ([canPost]) or in a group whose notices everyone changes. */
                       canChange: Boolean, seesReads: Boolean,
                       /** Everyone's responses (see NoticeRights.seesResponses), and whether people are added to its classes from them. */
                       seesResponses: Boolean, addsToClasses: Boolean,
                       onChange: () -> Unit, onRemove: () -> Unit, onBack: () -> Unit, source: NoticesSource, via: String?,
                       memberForm: MemberForm, onRespond: () -> Unit,
                       /**
                        * Changes its text as it is saved now with [change] (null: changed meanwhile), then [done] with
                        * whether it was saved: a paragraph at a time, as a quiet post (owner, 2026-12-13: with a
                        * notification or quietly is only how it reaches people, never what can be done with it).
                        */
                       onChangeText: (change: (String) -> String?, done: (Boolean) -> Unit) -> Unit,
                       /** The groups this person posts in, to share a copy into (as a quiet post's), and where it is shared from. */
                       postsIn: List<Group> = emptyList(), fromName: String = "") {
    var postPage by rememberSaveable(n.id) { mutableStateOf<String?>(null) }
    var postBack by rememberSaveable(n.id) { mutableStateOf<String?>(null) }
    val pageScope = androidx.compose.runtime.rememberCoroutineScope()
    var sharing by remember(n.id) { mutableStateOf(false) }
    var shareNotice by remember(n.id) { mutableStateOf<Notice?>(null) }
    if (postPage == HISTORY_PAGE && seesReads) {
        var changes by remember(n.id) { mutableStateOf<List<mv.mns.ngo.data.NoteChange>?>(null) }
        LaunchedEffect(n.id) { source.watchChanges(orgId, n.id).collect { a -> a.getOrNull()?.let { changes = it } } }
        mv.mns.ngo.ui.notes.ChangesPage(stringResource(R.string.note_changes_heading, n.title), changes,
            stringResource(R.string.notice_back_to_notice)) { postPage = null; postBack = "history" }
        return
    }
    if (postPage == SHARE_PAGE) {
        val today0 = Conditions.today()
        mv.mns.ngo.ui.notes.ShareToGroupPage(n.title, postsIn.filter { it.id != n.group }, sharing, shareNotice, onShare = { g ->
            sharing = true; shareNotice = null
            pageScope.launch {
                val copy = mv.mns.ngo.data.Note(mv.mns.ngo.data.Note.newId(), n.title, n.text)
                when (val r = mv.mns.ngo.data.NotesSource().shareTo(orgId, copy, g.id, fromName, actor, myName, today0)) {
                    ActionResult.Done -> { postPage = null; postBack = "to-group"; shareNotice = Notice(R.string.note_shared_to, args = listOf(g.name), isError = false) }
                    is ActionResult.Problem -> shareNotice = Notice(r.message)
                }
                sharing = false
            }
        }, onCancel = { postPage = null; postBack = "to-group" })
        return
    }
    var paragraphOpen by rememberSaveable(n.id) { mutableStateOf<String?>(null) }
    var opened by rememberSaveable(n.id) { mutableStateOf("") }
    var paragraphBack by rememberSaveable(n.id) { mutableStateOf<String?>(null) }
    val page = paragraphOpen
    if (page != null && canChange) {
        val i = page.removePrefix("p-").toIntOrNull() ?: -1
        val was = opened
        fun changeText(focus: String, change: (String) -> String?) = onChangeText(change) { saved -> if (saved) { paragraphOpen = null; paragraphBack = focus } }
        mv.mns.ngo.ui.notes.ParagraphPage(was, adding = page == mv.mns.ngo.ui.notes.ADD_START, canJoin = i > 0, busy, notice,
            onSave = { written ->
                if (page == mv.mns.ngo.ui.notes.ADD_START) changeText("add-start") { now -> Paragraphs.addAfter(now, -1, "", written) }
                else changeText(page) { now -> Paragraphs.change(now, i, was, written) }
            },
            onAddAfter = { written -> changeText(page) { now -> Paragraphs.addAfter(now, i, was, written) } },
            onJoin = {
                changeText("p-${i - 1}") { now ->
                    val ps = Paragraphs.of(now)
                    val k = ps.indexOf(was).takeIf { ps.count { it == was } == 1 } ?: i
                    Paragraphs.joinAbove(now, k, was, ps.getOrElse(k - 1) { "" })
                }
            },
            onCancel = { paragraphOpen = null; paragraphBack = page })
        return
    }
    val context = LocalContext.current
    val today = Conditions.today()
    // A group's notice is marked read through a group of theirs it reaches (a monitor only reading it marks nothing).
    LaunchedEffect(n.id) { if (n.group == null || via != null) source.markRead(orgId, n.id, actor, myName, today, via) }
    var reads by remember(n.id) { mutableStateOf<List<NoticeRead>?>(null) }
    if (seesReads) LaunchedEffect(n.id) { source.watchReads(orgId, n.id).collect { answer -> answer.getOrNull()?.let { reads = it } } }
    var showReads by rememberSaveable(n.id) { mutableStateOf(false) }
    // Responses, when the notice asks for them: how many, one's own, and everyone's for whoever posts.
    val asking = n.responding
    var count by remember(n.id) { mutableStateOf<Int?>(null) }
    var mine by remember(n.id) { mutableStateOf<NoticeResponse?>(null) }
    var mineLoaded by remember(n.id) { mutableStateOf(false) }
    var everyone by remember(n.id) { mutableStateOf<List<NoticeResponse>?>(null) }
    var showAll by rememberSaveable(n.id) { mutableStateOf(false) }
    if (asking != null) {
        LaunchedEffect(n.id) { source.watchCount(orgId, n.id).collect { answer -> answer.getOrNull()?.let { count = it } } }
        LaunchedEffect(n.id) { source.watchMyResponse(orgId, n.id, actor.email).collect { answer -> answer.onSuccess { mine = it; mineLoaded = true } } }
        if (seesResponses) LaunchedEffect(n.id) { source.watchResponses(orgId, n.id).collect { answer -> answer.getOrNull()?.let { everyone = it } } }
    }
    // Where responses stand: one's own, and everyone's for those who see them (each kept apart from the response).
    var myHandling by remember(n.id) { mutableStateOf<mv.mns.ngo.data.ResponseHandling?>(null) }
    var handlings by remember(n.id) { mutableStateOf<Map<String, mv.mns.ngo.data.ResponseHandling>>(emptyMap()) }
    if (asking != null && mine != null) LaunchedEffect(n.id) {
        source.watchHandling(orgId, n.id, actor.email).collect { answer -> answer.getOrNull()?.let { myHandling = it } }
    }
    val responders = everyone.orEmpty().map { it.email }
    if (asking != null && seesResponses) LaunchedEffect(n.id, responders) {
        responders.forEach { email -> launch { source.watchHandling(orgId, n.id, email).collect { answer -> answer.getOrNull()?.let { handlings = handlings + (email to it) } } } }
    }
    var exportNotice by remember(n.id) { mutableStateOf<Notice?>(null) }
    var tapNotice by remember(n.id) { mutableStateOf<Notice?>(null) }
    var confirming by rememberSaveable(n.id) { mutableStateOf(false) }
    // One person's response opened by whoever posted, and a file of it.
    var responseOpen by rememberSaveable(n.id) { mutableStateOf<String?>(null) }
    var fileOpen by rememberSaveable(n.id) { mutableStateOf<String?>(null) }
    var backFrom by remember(n.id) { mutableStateOf<String?>(null) }
    val one = everyone?.firstOrNull { it.email == responseOpen }
    if (asking != null && one != null) {
        var files by remember(one.email) { mutableStateOf<List<mv.mns.ngo.data.ResponseFile>?>(null) }
        LaunchedEffect(one.email) { source.watchFiles(orgId, n.id, one.email).collect { answer -> answer.getOrNull()?.let { files = it } } }
        val f = files?.firstOrNull { it.id == fileOpen }
        if (f != null) {
            mv.mns.ngo.ui.finance.PaperPage(orgId, asPaper(f), one.name.ifBlank { one.email }, mv.mns.ngo.data.FinanceDocumentsSource(), false, null,
                onRemove = null, onBack = { fileOpen = null; backFrom = "file-${f.id}" },
                load = { source.file(orgId, n.id, one.email, f) }, heading = f.name)
        } else {
            // One who asked to join the class the notice opened, added by whoever posted it.
            var adding by remember(one.email) { mutableStateOf(false) }
            var said by remember(one.email) { mutableStateOf<Notice?>(null) }
            val addScope = rememberCoroutineScope()
            ResponsePage(one, asking, files, onOpenFile = { fileOpen = it.id }, onBack = { responseOpen = null; backFrom = "resp-${one.email}" },
                focusId = backFrom?.takeIf { it.startsWith("file-") },
                onAddToClass = if (addsToClasses && asking.joinsClasses.isNotEmpty()) ({ classId ->
                    val className = asking.joinsClasses.firstOrNull { it.first == classId }?.second.orEmpty()
                    adding = true; said = null
                    addScope.launch {
                        said = when (val r = mv.mns.ngo.data.ClassesSource().addStudent(orgId, classId, one.name, one.email, actor)) {
                            mv.mns.ngo.data.ActionResult.Done -> Notice(R.string.notice_response_added_to_class, args = listOf(one.name.ifBlank { one.email }, className), isError = false)
                            is mv.mns.ngo.data.ActionResult.Problem -> Notice(r.message, args = r.args)
                        }
                        adding = false
                    }
                }) else null, busy = adding, said = said,
                handling = handlings[one.email] ?: mv.mns.ngo.data.ResponseHandling(), myEmail = actor.email,
                onStatus = { status ->
                    val h = handlings[one.email] ?: mv.mns.ngo.data.ResponseHandling()
                    // Marking it handled by nobody yet makes the one marking it its handler.
                    val takes = status != mv.mns.ngo.data.ResponseHandling.RECEIVED && h.handler.isEmpty()
                    adding = true; said = null
                    addScope.launch {
                        said = when (val r = source.setHandling(orgId, n.id, one.email, status, if (takes) actor.email else h.handler,
                            if (takes) myName else h.handlerName, actor, myName)) {
                            mv.mns.ngo.data.ActionResult.Done -> Notice(R.string.notice_handling_saved, isError = false)
                            is mv.mns.ngo.data.ActionResult.Problem -> Notice(r.message, args = r.args)
                        }
                        adding = false
                    }
                },
                onTake = {
                    val h = handlings[one.email] ?: mv.mns.ngo.data.ResponseHandling()
                    adding = true; said = null
                    addScope.launch {
                        said = when (val r = source.setHandling(orgId, n.id, one.email,
                            if (h.status == mv.mns.ngo.data.ResponseHandling.RECEIVED) mv.mns.ngo.data.ResponseHandling.HANDLING else h.status,
                            actor.email, myName, actor, myName)) {
                            mv.mns.ngo.data.ActionResult.Done -> Notice(R.string.notice_handling_saved, isError = false)
                            is mv.mns.ngo.data.ActionResult.Problem -> Notice(r.message, args = r.args)
                        }
                        adding = false
                    }
                })
        }
        return
    }
    BackHandler(onBack = onBack)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
            tapNotice != null -> add(ClassicRow.Line("tap-notice", tapNotice!!.spoken(), true, live = true))
        }
        add(ClassicRow.Line("about", listOfNotNull(
            aboutWords(n, null),
            // Who changed it last and when, so the others know (owner, 2026-12-13).
            if (n.changedByName.isNotBlank() && n.changedAt > 0) stringResource(R.string.notice_changed_by, n.changedByName, Dates.moment(n.changedAt))
            else n.changedOn.ifBlank { null }?.let { stringResource(R.string.notice_changed_on, Dates.shown(it)) },
            n.until.ifBlank { null }?.let { stringResource(R.string.notice_until, Dates.shown(it)) },
            seenBy
        ).joinToString(" ")))
        val changeWord = stringResource(R.string.note_paragraph_change)
        // The paragraphs read as a page, without arrows; those who may change them are told once how.
        if (canChange) add(ClassicRow.Line("p-how", stringResource(R.string.paragraphs_tap_to_change), tone = ClassicRow.WAIT))
        NoticeText.paragraphs(n.text).forEachIndexed { i, p ->
            if (Paragraphs.isSeparator(p)) { add(ClassicRow.Divider("p-$i")); return@forEachIndexed }
            if (canChange) add(ClassicRow.Item("p-$i", p, null, changeWord, paragraph = true) { opened = p; paragraphOpen = "p-$i" })
            else add(ClassicRow.Line("p-$i", p, paragraph = true))
            addAll(tapRows("t-$i", p) { tapNotice = Notice(R.string.notice_tap_no_app) })
        }
        if (canChange) add(ClassicRow.Action("add-start", stringResource(R.string.note_paragraph_add_start), enabled = !busy) { opened = ""; paragraphOpen = mv.mns.ngo.ui.notes.ADD_START })
        // Actions in groups (reviewer, 2026-12-27): sharing; then responses and who read it; then editing and history;
        // taking it off set apart last.
        add(ClassicRow.Heading("h-share", stringResource(R.string.notice_actions_share)))
        add(ClassicRow.Action("share", stringResource(R.string.notice_share)) { share(context, n) })
        shareNotice?.let { add(ClassicRow.Line("share-notice", it.spoken(), it.isError, live = true)) }
        if (postsIn.any { it.id != n.group }) add(ClassicRow.Action("to-group", stringResource(R.string.note_share_group), enabled = !busy) { postPage = SHARE_PAGE; shareNotice = null })
        val table = if (asking != null) everyone?.let { responsesTable(it, asking, memberForm) } else null
        val sheetName = stringResource(R.string.notice_export_sheet)
        val fileName = stringResource(R.string.notice_export_file, n.title.take(60).replace(Regex("[\\\\/:*?\"<>|]"), "-"))
        val export = { table?.let { exportNotice = mv.mns.ngo.ui.ShareFile.table(context, it, sheetName, fileName) } }
        if (asking != null) {
            exportNotice?.let { add(ClassicRow.Line("export-notice", it.spoken(), it.isError, live = true)) }
            addAll(responseRows(n, asking, count, mine, mineLoaded, today, everyone, seesResponses, showAll, onShowAll = { showAll = !showAll },
                onRespond = onRespond,
                onOpenResponse = { responseOpen = it.email; backFrom = null }, canRespond = n.group == null || via != null,
                myHandling = myHandling, handlings = handlings,
                onExport = { export() }))
        }
        if (seesReads) {
            val r = reads
            add(ClassicRow.Heading("h-reads", if (r == null) stringResource(R.string.notice_reads_heading_loading)
                else pluralStringResource(R.plurals.notice_reads_heading, r.size, r.size)))
            if (!r.isNullOrEmpty()) {
                add(ClassicRow.Action("reads-show", stringResource(if (showReads) R.string.notice_reads_hide else R.string.notice_reads_show)) { showReads = !showReads })
                if (showReads) r.forEach { add(ClassicRow.Line("r-${it.email}", stringResource(R.string.notice_read_line, it.name.ifBlank { it.email }, if (it.at > 0) Dates.moment(it.at) else Dates.shown(it.on)))) }
                // Read it, but not responded yet (independent review, 2026-11-17: someone to follow up with).
                val answered = everyone?.map { it.email }?.toSet()
                if (asking != null && answered != null) {
                    val waiting = r.filter { it.email !in answered }
                    if (waiting.isNotEmpty()) add(ClassicRow.Line("not-responded", pluralStringResource(R.plurals.notice_read_not_responded,
                        waiting.size, waiting.size, waiting.joinToString(", ") { it.name.ifBlank { it.email } })))
                }
            }
        }
        if (canChange || seesReads) add(ClassicRow.Heading("h-manage", stringResource(R.string.notice_actions_manage)))
        if (canChange) add(ClassicRow.Action("change", stringResource(R.string.notice_change), enabled = !busy, onClick = onChange))
        if (seesReads) add(ClassicRow.Action("history", stringResource(R.string.note_changes_open)) { postPage = HISTORY_PAGE })
        if (canPost) {
            add(ClassicRow.Divider("d-remove"))
            if (!confirming) add(ClassicRow.Action("remove", stringResource(R.string.notice_remove), ClassicRow.REMOVES, enabled = !busy) { confirming = true })
            else {
                // What goes with it, said plainly (independent review, 2026-11-17): responses and their files too,
                // with a chance to keep the responses first.
                val responses = everyone?.size ?: count ?: 0
                add(ClassicRow.Line("remove-ask", if (asking != null && responses > 0)
                    pluralStringResource(R.plurals.notice_remove_ask_responses, responses, responses) else stringResource(R.string.notice_remove_ask), live = true))
                if (asking != null && responses > 0 && table != null) add(ClassicRow.Action("remove-export", stringResource(R.string.notice_remove_export_first)) { export() })
                add(ClassicRow.Action("remove-yes", stringResource(R.string.notice_remove_yes), ClassicRow.DANGER, enabled = !busy) { confirming = false; onRemove() })
                add(ClassicRow.Action("remove-no", stringResource(R.string.notice_remove_no)) { confirming = false })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.notices_back), onClick = onBack))
    }
    ClassicPage(top = { NoticeHeading(n.title) }, rows = rows, focusId = postBack ?: paragraphBack ?: backFrom?.takeIf { it.startsWith("resp-") }, findable = true)
}

/** Opens a number, an email or a link in the phone's own app; false when no app on this phone can (said to the person). */
private fun share(context: Context, n: BoardNotice) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, n.title)
        .putExtra(Intent.EXTRA_TEXT, n.title + "\n\n" + n.text)
    context.startActivity(Intent.createChooser(send, n.title))
}

/** Posting a notice, or changing one ([existing]): its title, its text (one paragraph a line), pinned, and its last day. */
@Composable
private fun NoticeFormPage(existing: BoardNotice?, memberForm: MemberForm, busy: Boolean, notice: Notice?, onSave: (BoardNotice) -> Unit,
                           onCancel: () -> Unit, earlier: List<BoardNotice> = emptyList(),
                           /** The group posting it (null: the board), every group (to choose who sees it), and whether it may go to everyone. */
                           group: Group? = null, groups: List<Group> = emptyList(), canPostEveryone: Boolean = false,
                           /** The kinds this person posts on the board (owner, 2026-12-19: given kind by kind). */
                           boardKinds: List<String> = if (canPostEveryone) NoticeKinds.ALL else emptyList(),
                           classes: List<Pair<String, String>> = emptyList(),
                           /** A new notice's title and text to start from (shared into the app). */
                           prefill: BoardNotice? = null) {
    // The group whose notice it is: the one posting, or (changing one) the one that posted it. None: the board's own.
    val home = if (existing != null) existing.group?.let { id -> groups.firstOrNull { it.id == id } } else group
    val audiences = home?.let { h -> buildList {
        add(NoticeAudience.GROUP)
        if (h.parent != null) add(NoticeAudience.UP)
        if (groups.any { !it.closed && it.parent == h.id }) add(NoticeAudience.DOWN)
        if (groups.any { !it.closed && it.id != h.id }) add(NoticeAudience.CHOSEN)
        // Posted to everyone, a notice is the board's; one already posted to groups stays with them.
        if (existing == null && canPostEveryone) add(NoticeAudience.EVERYONE)
    } }.orEmpty()
    var audience by rememberSaveable { mutableStateOf((existing?.audience ?: home?.noticesSeenBy ?: NoticeAudience.GROUP)
        .takeIf { it in audiences } ?: NoticeAudience.GROUP) }
    var chosen by rememberSaveable { mutableStateOf(existing?.takeIf { it.audience == NoticeAudience.CHOSEN }?.targets.orEmpty()
        .filter { it != home?.id }) }
    var title by rememberSaveable { mutableStateOf(existing?.title ?: prefill?.title.orEmpty()) }
    var text by rememberSaveable { mutableStateOf(existing?.text ?: prefill?.text.orEmpty()) }
    var pinned by rememberSaveable { mutableStateOf(existing?.pinned ?: false) }
    var until by rememberSaveable { mutableStateOf(existing?.until.orEmpty()) }
    var checked by rememberSaveable { mutableStateOf(false) }
    // Only the title and the words at first (owner, 2026-11-17: no crowded screen); the rest under More choices,
    // open when the notice already uses any of them.
    var more by rememberSaveable { mutableStateOf(existing != null && (existing.pinned || existing.until.isNotEmpty() || existing.responding != null)) }
    // Asking for responses; kept here, before the question page below, so adding a question loses nothing.
    val draft = remember { RespondingDraft(existing?.responding) }
    // Live (LiveForm): someone else changing this notice while it is being changed here reaches this page at once.
    fun onPage() = listOf(audience, chosen, title, text, pinned, until, draft.state())
    var startedWith by remember { mutableStateOf(onPage()) }
    val live = rememberLiveForm(existing, unchangedHere = { onPage() == startedWith }) { n ->
        audience = n.audience.takeIf { it in audiences } ?: NoticeAudience.GROUP
        chosen = n.takeIf { it.audience == NoticeAudience.CHOSEN }?.targets.orEmpty().filter { it != home?.id }
        title = n.title; text = n.text; pinned = n.pinned; until = n.until; draft.reset(n.responding); startedWith = onPage()
    }
    var question by remember { mutableStateOf<String?>(null) }
    var backFromQuestion by remember { mutableStateOf(false) }
    question?.let { id ->
        val asked = MemberForm(draft.questions)
        BackHandler { question = null; backFromQuestion = true }
        mv.mns.ngo.ui.members.FieldEditScreen(asked, asked.field(id), canMoveAnswers = false, busy = false, notice = null,
            onSave = { q -> draft.questions = asked.withField(q).fields; question = null; backFromQuestion = true },
            onCancel = { question = null; backFromQuestion = true },
            forMembers = false, requiredHelp = R.string.notice_respond_required)
        return
    }
    var helping by rememberSaveable { mutableStateOf(false) }
    if (helping) { mv.mns.ngo.ui.WritingHelpPage(forPolicy = false, onBack = { helping = false }); return }
    BackHandler(enabled = !busy, onBack = onCancel)
    val textProblem = NoticeInput.textProblem(text)
    // The first field with a problem takes the focus on saving (independent review, 2026-11-17).
    val textFocus = remember { mv.mns.ngo.ui.InputFocus() }
    // The kinds of notice the committee posts (owner, 2026-12-18); posted to everyone, it is the board's, which posts any.
    val kinds = if (home == null || audience == NoticeAudience.EVERYONE) boardKinds else NoticeKinds.allowed(home)
    val kindProblem = if (NoticeKinds.of(draft.made(memberForm)) in kinds) null else R.string.notice_kind_not_allowed
    val respondProblem = draft.problem(memberForm) ?: kindProblem
    val targets = home?.let { h -> if (audience == NoticeAudience.EVERYONE) emptyList() else NoticeAudience.targets(audience, h, groups, chosen) }.orEmpty()
    val audienceProblem = if (home != null && audience == NoticeAudience.CHOSEN && targets.size < 2) R.string.notice_audience_choose_error else null
    // From the board, a new notice may go to chosen groups only instead of everyone (owner, 2026-12-18: simple filters;
    // a kind of member is a group that fills itself from the members' answers, made in setting up members).
    val boardChooses = home == null && existing == null && canPostEveryone && groups.any { !it.closed }
    var onlyGroups by rememberSaveable { mutableStateOf(false) }
    var boardChosen by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val boardProblem = if (boardChooses && onlyGroups && boardChosen.isEmpty()) R.string.notice_only_groups_error else null
    Page(top = { NoticeHeading(stringResource(if (existing == null) R.string.notice_post else R.string.notice_change)) }) {
        live.Shown(busy)
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Optional: left empty, the text's first words become the title (owner, 2026-12-27).
                TextInput(title, { title = it }, stringResource(R.string.note_title), kind = InputKind.Words, enabled = !busy)
                // Typing "/" on its own puts in a link, phone number or email (owner, 2026-12-06).
                val slashContext = LocalContext.current
                TextInput(text, { new -> mv.mns.ngo.ui.SlashMenu.watch(slashContext, textFocus, text, new, mv.mns.ngo.ui.SlashMenu.WRITING); text = new },
                    stringResource(R.string.notice_text), kind = InputKind.Lines, enabled = !busy,
                    help = stringResource(R.string.notice_text_help) + " " + stringResource(R.string.slash_help_short), error = if (checked) textProblem?.let { stringResource(it) } else null,
                    focus = textFocus)
                OutlinedButton(onClick = { helping = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.writing_help_open))
                }
            }
        }
        // Who sees a group's notice, said in full under the choice ("Seen by: Education committee, Executive committee").
        if (home != null) Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                mv.mns.ngo.ui.DropDownChoice(stringResource(R.string.notice_audience), audiences.map { it to audienceWords(it) }, audience,
                    enabled = !busy) { audience = it }
                if (audience == NoticeAudience.CHOSEN) {
                    mv.mns.ngo.ui.MultiDropDownChoice(stringResource(R.string.notice_audience_groups),
                        Group.inLadderOrder(groups).map { it.first }.filter { !it.closed && it.id != home.id }.map { it.id to it.name },
                        chosen.toSet(), enabled = !busy) { picked -> chosen = picked.toList() }
                }
                StatusText(if (audience == NoticeAudience.EVERYONE) stringResource(R.string.notice_audience_everyone_said)
                    else stringResource(R.string.notice_audience_said, targets.mapNotNull { id -> groups.firstOrNull { it.id == id }?.name }.joinToString(", ")),
                    isError = checked && audienceProblem != null)
                if (checked && audienceProblem != null) StatusText(stringResource(audienceProblem), isError = true)
            }
        }
        if (boardChooses) Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                mv.mns.ngo.ui.DropDownChoice(stringResource(R.string.notice_audience), listOf(
                    "all" to stringResource(R.string.notice_audience_everyone), "some" to stringResource(R.string.notice_only_groups)),
                    if (onlyGroups) "some" else "all", enabled = !busy) { onlyGroups = it == "some" }
                if (onlyGroups) {
                    mv.mns.ngo.ui.MultiDropDownChoice(stringResource(R.string.notice_audience_groups),
                        Group.inLadderOrder(groups).map { it.first }.filter { !it.closed }.map { it.id to it.name },
                        boardChosen.toSet(), enabled = !busy) { picked -> boardChosen = picked.toList() }
                    StatusText(stringResource(R.string.notice_only_groups_help), isError = false)
                    if (checked && boardProblem != null) StatusText(stringResource(boardProblem), isError = true)
                }
            }
        }
        // More choices, said as a button that opens and closes (expanded or collapsed for screen readers).
        val moreWords = stringResource(R.string.notice_more_choices)
        val moreState = stringResource(if (more) R.string.notice_more_open else R.string.notice_more_closed)
        OutlinedButton(onClick = { more = !more }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .semantics { stateDescription = moreState }) {
            Text(moreWords)
        }
        if (more) {
            Section {
                CheckRow(stringResource(R.string.notice_pin), stringResource(R.string.notice_pin_help), pinned, !busy) { pinned = it }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DateChoice(stringResource(R.string.notice_until_choose), until.ifEmpty { null }, enabled = !busy) { picked ->
                    until = picked.orEmpty()
                    // One date for both when responses have none yet (independent review, 2026-11-17: two dates confused).
                    if (draft.on && draft.closesOn.isBlank()) draft.closesOn = until
                }
            }
            if (NoticeKinds.FORM in kinds || NoticeKinds.CLASSES in kinds || draft.on)
                RespondingSection(draft, memberForm, busy, if (checked) respondProblem?.let {
                        if (it == R.string.notice_kind_not_allowed) stringResource(it, kinds.map { k -> kindWords(k) }.joinToString(", ")) else stringResource(it)
                    } else null,
                    onAddQuestion = { question = NEW_QUESTION }, onChangeQuestion = { question = it },
                    earlier = earlier.filter { it.responding != null && it.id != existing?.id },
                    classes = if (NoticeKinds.CLASSES in kinds) classes else emptyList(),
                    committees = groups.filter { !it.closed && !it.allMembers }.map { it.id to it.name },
                    mustAsk = NoticeKinds.ANNOUNCEMENT !in kinds)
        }
        // A problem in a part that is closed opens it, so it is seen.
        LaunchedEffect(checked, respondProblem) { if (checked && respondProblem != null) more = true }
        if (notice != null) StatusText(notice.spoken(), isError = notice.isError)
        Button(onClick = {
            checked = true
            if (textProblem != null) textFocus.request()
            if (textProblem == null && respondProblem == null && audienceProblem == null && boardProblem == null) {
                // A change keeps what was asked before unless changed here, so responses already sent still fit.
                val made = BoardNotice(existing?.id ?: BoardNotice.newId(), NoticeInput.titleOf(title, text), text.trim(), existing?.postedBy.orEmpty(),
                    existing?.postedByName.orEmpty(), existing?.postedOn.orEmpty(), postedAt = existing?.postedAt ?: 0L, pinned = pinned,
                    until = until, responding = draft.made(memberForm),
                    groupName = home?.name ?: existing?.groupName.orEmpty())
                onSave(when {
                    // Only to chosen groups, from the board: kept with the first of them, copied to the others.
                    boardChooses && onlyGroups -> {
                        val picked = Group.inLadderOrder(groups).map { it.first.id }.filter { it in boardChosen }
                        made.copy(group = picked.first(), audience = NoticeAudience.CHOSEN, targets = picked, groupName = "")
                    }
                    home == null || audience == NoticeAudience.EVERYONE -> made
                    else -> made.copy(group = home.id, audience = audience, targets = targets)
                })
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (existing == null) R.string.notice_post_now else R.string.notice_save))
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.notice_cancel))
        }
    }
}

/** "Announcements", "Forms", "Class openings". */
@Composable
private fun kindWords(kind: String): String = stringResource(when (kind) {
    NoticeKinds.FORM -> R.string.notice_kind_form
    NoticeKinds.CLASSES -> R.string.notice_kind_classes
    else -> R.string.notice_kind_announcement
})

/** "Only this group", "This group and the groups above it"... */
@Composable
private fun audienceWords(audience: String): String = stringResource(when (audience) {
    NoticeAudience.UP -> R.string.notice_audience_up
    NoticeAudience.DOWN -> R.string.notice_audience_down
    NoticeAudience.CHOSEN -> R.string.notice_audience_chosen
    NoticeAudience.EVERYONE -> R.string.notice_audience_everyone
    else -> R.string.notice_audience_group
})

/** A question being added, not changed (question ids never look like this). */
private const val NEW_QUESTION = "@new"

/**
 * Writing one's own response to [n]: one's member record (linked by email) is read for the details asked, then the
 * response is sent; [onDone] says whether it was.
 */
@Composable
private fun RespondArea(orgId: String, n: BoardNotice, r: Responding, memberForm: MemberForm, actor: Actor, myName: String, today: String,
                        source: NoticesSource, via: String?, onDone: (Boolean) -> Unit) {
    val self = remember { SelfServiceSource() }
    val personLinks = remember { mv.mns.ngo.data.PersonLinksSource() }
    val peopleAnswers = remember { mv.mns.ngo.data.PeopleQuestionsSource() }
    var memberId by remember { mutableStateOf<String?>(null) }
    var linkKnown by remember { mutableStateOf(false) }
    var person by remember { mutableStateOf<Pair<String, String>?>(null) }
    var personKnown by remember { mutableStateOf(false) }
    var memberValues by remember { mutableStateOf<Map<String, Any>?>(null) }
    var memberName by remember { mutableStateOf<String?>(null) }
    var peopleValues by remember { mutableStateOf<Map<String, Any>>(emptyMap()) }
    var mine by remember { mutableStateOf<NoticeResponse?>(null) }
    var mineKnown by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<Notice?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(n.id) { source.watchMyResponse(orgId, n.id, actor.email).collect { answer -> answer.onSuccess { mine = it }; mineKnown = true } }
    // Who they are in the one record (owner, 2026-12-07): a member, or anyone in People, linked by the email they sign
    // in with; their name and details come from there, not from the account they signed in with.
    LaunchedEffect(orgId) { self.watchMyMember(orgId, actor.email).collect { answer -> memberId = answer.getOrNull(); linkKnown = true } }
    LaunchedEffect(orgId) { personLinks.watchMine(orgId, actor.email).collect { answer -> person = answer.getOrNull(); personKnown = true } }
    val id = memberId
    if (id != null) LaunchedEffect(id) { self.watchMyRecord(orgId, id).collect { answer -> answer.getOrNull()?.let { memberValues = it.second; memberName = it.first.name } } }
    val personId = id ?: person?.first
    if (personId != null && r.fromRecord.isNotEmpty()) LaunchedEffect(personId) {
        peopleAnswers.watch(orgId, personId).collect { answer -> peopleValues = answer.getOrNull()?.values.orEmpty() }
    }
    val record = if (personId == null) null else peopleValues + memberValues.orEmpty()
    val theirName = memberName?.ifBlank { null } ?: person?.second?.ifBlank { null } ?: myName
    // The details asked are named by the form, so it must have loaded too, or they would be sent empty.
    val ready = mineKnown && linkKnown && personKnown && (id == null || memberValues != null) &&
        (r.fromRecord.isEmpty() || r.fromRecord.all { memberForm.field(it) != null || memberForm.fields.isNotEmpty() })
    if (!ready) {
        BackHandler { onDone(false) }
        Page(top = { NoticeHeading(n.title) }) { StatusText(stringResource(R.string.working), isError = false) }
        return
    }
    // Files sent with it (a CV, a letter): attached at once, each opened to be seen or taken off.
    var files by remember { mutableStateOf<List<mv.mns.ngo.data.ResponseFile>>(emptyList()) }
    LaunchedEffect(n.id) { source.watchFiles(orgId, n.id, actor.email).collect { answer -> answer.getOrNull()?.let { files = it } } }
    var attaching by rememberSaveable { mutableStateOf(false) }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    var backToFiles by remember { mutableStateOf(false) }
    var fileNotice by remember { mutableStateOf<Notice?>(null) }
    // The answers typed so far are kept while a file is attached or looked at.
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    // Taking a file off: before sending, or while responses may still be changed.
    val mayChange = mine == null || r.changeable(today)
    if (attaching) {
        mv.mns.ngo.ui.finance.AddPaperPage(n.title, mv.mns.ngo.data.FinanceDocument.OTHER, busy, fileNotice,
            onAdd = { _, type, name, bytes ->
                busy = true; fileNotice = null
                scope.launch {
                    when (val result = source.addFile(orgId, n, name, type, bytes, actor, today, via)) {
                        ActionResult.Done -> { attaching = false; backToFiles = true }
                        is ActionResult.Problem -> fileNotice = Notice(result.message)
                    }
                    busy = false
                }
            },
            onCancel = { attaching = false; fileNotice = null; backToFiles = true },
            heading = stringResource(R.string.notice_respond_file_add))
        return
    }
    files.firstOrNull { it.id == viewing }?.let { f ->
        mv.mns.ngo.ui.finance.PaperPage(orgId, asPaper(f), n.title, mv.mns.ngo.data.FinanceDocumentsSource(), busy, fileNotice,
            onRemove = if (mayChange) ({
                busy = true; fileNotice = null
                scope.launch {
                    when (val result = source.removeFile(orgId, n, f, actor)) {
                        ActionResult.Done -> { viewing = null; backToFiles = true }
                        is ActionResult.Problem -> fileNotice = Notice(result.message)
                    }
                    busy = false
                }
            }) else null,
            onBack = { viewing = null; fileNotice = null; backToFiles = true },
            load = { source.file(orgId, n.id, actor.email, f) }, heading = f.name)
        return
    }
    // keyed by the response loaded, so its answers start the form
    pages.SaveableStateProvider("respond") { androidx.compose.runtime.key(mine?.changedOn, mine?.on) {
        NoticeRespondPage(n, r, memberForm, record, hasRecord = personId != null, mine = mine, busy = busy, notice = problem,
            onSend = { details, values, classes ->
                busy = true; problem = null
                scope.launch {
                    val response = NoticeResponse(actor.email, theirName, details, values, today, classes = classes)
                    when (val result = source.respond(orgId, n, response, actor, today, via)) {
                        ActionResult.Done -> onDone(true)
                        is ActionResult.Problem -> problem = Notice(result.message)
                    }
                    busy = false
                }
            },
            onCancel = { onDone(false) },
            files = files, onAddFile = { backToFiles = false; attaching = true }, onOpenFile = { backToFiles = false; viewing = it.id },
            focusFiles = backToFiles)
    } }
}

/** A group's notices and quiet posts as one list, newest posted first (owner, 2026-12-16), pinned notices before all. */
internal object PostsOrder {
    fun merged(notices: List<BoardNotice>, quiet: List<mv.mns.ngo.data.Note>): List<Any> {
        val pinned = notices.filter { it.pinned }.sortedWith(mv.mns.ngo.data.NoticesSource.ORDER)
        // Each by the day it was posted, then the time when it is known; a quiet post by when it was written, not changed.
        val rest = notices.filter { !it.pinned }.map { Triple(it.postedOn, it.postedAt, it as Any) } +
            quiet.map { Triple(it.writtenOn, it.writtenAt, it as Any) }
        return pinned + rest.sortedWith(compareByDescending<Triple<String, Long, Any>> { it.first }.thenByDescending { it.second }).map { it.third }
    }
}

private const val HISTORY_PAGE = "history"
private const val SHARE_PAGE = "share"
