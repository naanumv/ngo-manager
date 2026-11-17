package mv.mns.ngo.ui.notices

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import mv.mns.ngo.data.NoticeInput
import mv.mns.ngo.data.NoticeRead
import mv.mns.ngo.data.NoticeText
import mv.mns.ngo.data.NoticesSource
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.NoticeResponse
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Responding
import mv.mns.ngo.data.SelfServiceSource
import androidx.compose.ui.semantics.stateDescription
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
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
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

/**
 * The notice board for [actor] ([myName]: how they are named to whoever posts). [canPost]: may post, change and
 * take down notices. [startAt]: a notice to open first (from Home); back from it then returns to [onBack].
 */
@Composable
fun NoticesArea(orgId: String, actor: Actor, myName: String, canPost: Boolean, startAt: String? = null, onBack: () -> Unit,
                source: NoticesSource = NoticesSource()) {
    var notices by remember(orgId) { mutableStateOf<List<BoardNotice>?>(null) }
    var failed by remember(orgId) { mutableStateOf(false) }
    LaunchedEffect(orgId) {
        source.watch(orgId).collect { answer -> answer.onSuccess { notices = it; failed = false }.onFailure { failed = true } }
    }
    // The member form, for details a notice fills in from each responder's record and for asking them.
    var memberForm by remember(orgId) { mutableStateOf(MemberForm(emptyList())) }
    LaunchedEffect(orgId) { PeopleSource().watchForm(orgId).collect { answer -> answer.getOrNull()?.let { memberForm = it } } }
    var open by rememberSaveable { mutableStateOf(startAt) }
    // The notice whose response is being written.
    var respondingTo by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var writing by rememberSaveable { mutableStateOf(false) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val today = Conditions.today()

    if (writing) {
        val existing = notices?.firstOrNull { it.id == editing }
        NoticeFormPage(existing, memberForm, busy, notice,
            onSave = { n ->
                busy = true; notice = null
                scope.launch {
                    val posted = if (existing == null) n.copy(postedBy = actor.email, postedByName = myName, postedOn = today)
                        else n.copy(changedOn = today)
                    when (val result = source.save(orgId, posted, existing == null, actor)) {
                        ActionResult.Done -> { writing = false; editing = null; open = posted.id; notice = Notice(R.string.notice_saved, isError = false) }
                        is ActionResult.Problem -> notice = Notice(result.message)
                    }
                    busy = false
                }
            },
            onCancel = { writing = false; notice = null },
            earlier = notices.orEmpty())
        return
    }
    val shown = notices?.firstOrNull { it.id == open }
    val asking = shown?.responding
    if (respondingTo != null && shown != null && shown.id == respondingTo && asking != null) {
        RespondArea(orgId, shown, asking, memberForm, actor, myName, today, source,
            onDone = { sent -> respondingTo = null; notice = if (sent) Notice(R.string.notice_respond_sent, isError = false) else null })
        return
    }
    if (open != null && shown != null) {
        val back = { if (startAt != null && open == startAt) onBack() else { returnTo = "n-${shown.id}"; open = null; notice = null } }
        NoticePage(orgId, shown, actor, myName, canPost, busy, notice,
            onChange = { editing = shown.id; writing = true; notice = null },
            onRemove = {
                busy = true; notice = null
                scope.launch {
                    when (val result = source.remove(orgId, shown, actor)) {
                        ActionResult.Done -> { open = null; returnTo = "post"; notice = Notice(R.string.notice_removed, isError = false) }
                        is ActionResult.Problem -> notice = Notice(result.message)
                    }
                    busy = false
                }
            },
            onBack = back, source = source, memberForm = memberForm,
            onRespond = { respondingTo = shown.id; notice = null })
        return
    }
    BackHandler(onBack = onBack)
    NoticeBoardPage(notices, failed, actor.email, canPost, today, returnTo, notice, source, orgId,
        onOpen = { open = it; notice = null },
        onPost = { editing = null; writing = true; notice = null },
        onBack = onBack)
}

/** The board: what is on it now (pinned first, then the newest), each said new until read; past notices for those who post. */
@Composable
private fun NoticeBoardPage(notices: List<BoardNotice>?, failed: Boolean, email: String, canPost: Boolean, today: String, returnTo: String?,
                            notice: Notice?, source: NoticesSource, orgId: String, onOpen: (String) -> Unit, onPost: () -> Unit, onBack: () -> Unit) {
    val current = notices.orEmpty().filter { it.current(today) }
    val past = notices.orEmpty().filter { !it.current(today) }
    val read = rememberReads(orgId, current.map { it.id }, email, source)
    var showPast by rememberSaveable { mutableStateOf(false) }
    val open = stringResource(R.string.org_open)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (canPost) add(ClassicRow.Action("post", stringResource(R.string.notice_post), ClassicRow.FILLED, onClick = onPost))
        when {
            notices == null && failed -> add(ClassicRow.Line("failed", stringResource(R.string.notices_failed), error = true))
            notices == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true))
            current.isEmpty() -> add(ClassicRow.Line("none", stringResource(R.string.notices_none)))
        }
        current.forEach { n -> add(ClassicRow.Item("n-${n.id}", n.title, aboutWords(n, read[n.id]), open) { onOpen(n.id) }) }
        if (canPost && past.isNotEmpty()) {
            add(ClassicRow.Heading("h-past", pluralStringResource(R.plurals.notices_past, past.size, past.size)))
            add(ClassicRow.Action("past-show", stringResource(if (showPast) R.string.notices_past_hide else R.string.notices_past_show)) { showPast = !showPast })
            if (showPast) past.forEach { n -> add(ClassicRow.Item("n-${n.id}", n.title, aboutWords(n, null), open) { onOpen(n.id) }) }
        }
        add(ClassicRow.Action("back", stringResource(R.string.notices_back_home), onClick = onBack))
    }
    ClassicPage(top = { NoticeHeading(stringResource(R.string.notices_heading)) }, rows = rows, focusId = returnTo)
}

/** Whether [email] has read each of [ids], live (missing while not known yet). */
@Composable
internal fun rememberReads(orgId: String, ids: List<String>, email: String, source: NoticesSource = NoticesSource()): Map<String, Boolean> {
    var read by remember(orgId, email) { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    LaunchedEffect(orgId, email, ids) {
        coroutineScope {
            ids.forEach { id -> launch { source.watchRead(orgId, id, email).collect { answer -> answer.getOrNull()?.let { read = read + (id to it) } } } }
        }
    }
    return read
}

/** "Pinned. Posted by Ali Sameem on 12 Nov 2026. New." */
@Composable
internal fun aboutWords(n: BoardNotice, read: Boolean?): String = listOfNotNull(
    if (n.pinned) stringResource(R.string.notice_pinned) else null,
    stringResource(R.string.notice_posted_by, n.postedByName.ifBlank { n.postedBy }, Dates.shown(n.postedOn)),
    if (read == false) stringResource(R.string.notice_new) else null
).joinToString(" ")

/**
 * One notice: who posted it and when, then each paragraph on its own, each followed by what it has to tap ("Call
 * 7553755", "Write to info@bvism.mv", "Open www.bvism.mv"). Opening it marks it read. Those who post also see who has
 * read it, and change or take it down.
 */
@Composable
private fun NoticePage(orgId: String, n: BoardNotice, actor: Actor, myName: String, canPost: Boolean, busy: Boolean, notice: Notice?,
                       onChange: () -> Unit, onRemove: () -> Unit, onBack: () -> Unit, source: NoticesSource,
                       memberForm: MemberForm, onRespond: () -> Unit) {
    val context = LocalContext.current
    val today = Conditions.today()
    LaunchedEffect(n.id) { source.markRead(orgId, n.id, actor, myName, today) }
    var reads by remember(n.id) { mutableStateOf<List<NoticeRead>?>(null) }
    if (canPost) LaunchedEffect(n.id) { source.watchReads(orgId, n.id).collect { answer -> answer.getOrNull()?.let { reads = it } } }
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
        if (canPost) LaunchedEffect(n.id) { source.watchResponses(orgId, n.id).collect { answer -> answer.getOrNull()?.let { everyone = it } } }
    }
    var exportNotice by remember(n.id) { mutableStateOf<Notice?>(null) }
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
            ResponsePage(one, asking, files, onOpenFile = { fileOpen = it.id }, onBack = { responseOpen = null; backFrom = "resp-${one.email}" },
                focusId = backFrom?.takeIf { it.startsWith("file-") })
        }
        return
    }
    BackHandler(onBack = onBack)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("about", listOfNotNull(
            aboutWords(n, null),
            n.changedOn.ifBlank { null }?.let { stringResource(R.string.notice_changed_on, Dates.shown(it)) },
            n.until.ifBlank { null }?.let { stringResource(R.string.notice_until, Dates.shown(it)) }
        ).joinToString(" ")))
        NoticeText.paragraphs(n.text).forEachIndexed { i, p ->
            add(ClassicRow.Line("p-$i", p))
            NoticeText.taps(p).forEachIndexed { j, tap ->
                val words = when (tap.kind) {
                    NoticeText.Kind.PHONE -> stringResource(R.string.notice_tap_call, tap.text)
                    NoticeText.Kind.EMAIL -> stringResource(R.string.notice_tap_email, tap.text)
                    NoticeText.Kind.LINK -> stringResource(R.string.notice_tap_link, tap.text)
                }
                add(ClassicRow.Action("t-$i-$j", words) { openTap(context, tap) })
            }
        }
        add(ClassicRow.Action("share", stringResource(R.string.notice_share)) { share(context, n) })
        if (asking != null) {
            val table = everyone?.let { responsesTable(it, asking, memberForm) }
            exportNotice?.let { add(ClassicRow.Line("export-notice", it.spoken(), it.isError, live = true)) }
            addAll(responseRows(n, asking, count, mine, mineLoaded, today, everyone, canPost, showAll, onShowAll = { showAll = !showAll },
                onRespond = onRespond,
                onOpenResponse = { responseOpen = it.email; backFrom = null },
                onExport = { table?.let { exportNotice = mv.mns.ngo.ui.ShareFile.table(context, it, "Responses", n.title.take(60).replace(Regex("[\\\\/:*?\"<>|]"), "-") + " responses.xlsx") } }))
        }
        if (canPost) {
            val r = reads
            add(ClassicRow.Heading("h-reads", if (r == null) stringResource(R.string.notice_reads_heading_loading)
                else pluralStringResource(R.plurals.notice_reads_heading, r.size, r.size)))
            if (!r.isNullOrEmpty()) {
                add(ClassicRow.Action("reads-show", stringResource(if (showReads) R.string.notice_reads_hide else R.string.notice_reads_show)) { showReads = !showReads })
                if (showReads) r.forEach { add(ClassicRow.Line("r-${it.email}", stringResource(R.string.notice_read_line, it.name.ifBlank { it.email }, Dates.shown(it.on)))) }
            }
            add(ClassicRow.Action("change", stringResource(R.string.notice_change), enabled = !busy, onClick = onChange))
            if (!confirming) add(ClassicRow.Action("remove", stringResource(R.string.notice_remove), enabled = !busy) { confirming = true })
            else {
                add(ClassicRow.Line("remove-ask", stringResource(R.string.notice_remove_ask), live = true))
                add(ClassicRow.Action("remove-yes", stringResource(R.string.notice_remove_yes), enabled = !busy) { confirming = false; onRemove() })
                add(ClassicRow.Action("remove-no", stringResource(R.string.notice_remove_no)) { confirming = false })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.notices_back), onClick = onBack))
    }
    ClassicPage(top = { NoticeHeading(n.title) }, rows = rows, focusId = backFrom?.takeIf { it.startsWith("resp-") })
}

private fun openTap(context: Context, tap: NoticeText.Tap) {
    val action = if (tap.kind == NoticeText.Kind.PHONE) Intent.ACTION_DIAL else if (tap.kind == NoticeText.Kind.EMAIL) Intent.ACTION_SENDTO else Intent.ACTION_VIEW
    try {
        context.startActivity(Intent(action, Uri.parse(tap.target)))
    } catch (_: ActivityNotFoundException) {
        // No app on this phone for it: nothing to open.
    }
}

private fun share(context: Context, n: BoardNotice) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, n.title)
        .putExtra(Intent.EXTRA_TEXT, n.title + "\n\n" + n.text)
    context.startActivity(Intent.createChooser(send, n.title))
}

/** Posting a notice, or changing one ([existing]): its title, its text (one paragraph a line), pinned, and its last day. */
@Composable
private fun NoticeFormPage(existing: BoardNotice?, memberForm: MemberForm, busy: Boolean, notice: Notice?, onSave: (BoardNotice) -> Unit,
                           onCancel: () -> Unit, earlier: List<BoardNotice> = emptyList()) {
    var title by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    var text by rememberSaveable { mutableStateOf(existing?.text.orEmpty()) }
    var pinned by rememberSaveable { mutableStateOf(existing?.pinned ?: false) }
    var until by rememberSaveable { mutableStateOf(existing?.until.orEmpty()) }
    var checked by rememberSaveable { mutableStateOf(false) }
    // Only the title and the words at first (owner, 2026-11-17: no crowded screen); the rest under More choices,
    // open when the notice already uses any of them.
    var more by rememberSaveable { mutableStateOf(existing != null && (existing.pinned || existing.until.isNotEmpty() || existing.responding != null)) }
    // Asking for responses; kept here, before the question page below, so adding a question loses nothing.
    val draft = remember { RespondingDraft(existing?.responding) }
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
    BackHandler(enabled = !busy, onBack = onCancel)
    val titleProblem = NoticeInput.titleProblem(title)
    val textProblem = NoticeInput.textProblem(text)
    val respondProblem = draft.problem(memberForm)
    Page(top = { NoticeHeading(stringResource(if (existing == null) R.string.notice_post else R.string.notice_change)) }) {
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(title, { title = it }, stringResource(R.string.notice_title), kind = InputKind.Words, enabled = !busy,
                    error = if (checked) titleProblem?.let { stringResource(it) } else null)
                TextInput(text, { text = it }, stringResource(R.string.notice_text), kind = InputKind.Lines, enabled = !busy,
                    help = stringResource(R.string.notice_text_help), error = if (checked) textProblem?.let { stringResource(it) } else null)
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
                DateChoice(stringResource(R.string.notice_until_choose), until.ifEmpty { null }, enabled = !busy) { picked -> until = picked.orEmpty() }
            }
            RespondingSection(draft, memberForm, busy, if (checked) respondProblem?.let { stringResource(it) } else null,
                onAddQuestion = { question = NEW_QUESTION }, onChangeQuestion = { question = it },
                earlier = earlier.filter { it.responding != null && it.id != existing?.id })
        }
        // A problem in a part that is closed opens it, so it is seen.
        LaunchedEffect(checked, respondProblem) { if (checked && respondProblem != null) more = true }
        if (notice != null) StatusText(notice.spoken(), isError = notice.isError)
        Button(onClick = {
            checked = true
            if (titleProblem == null && textProblem == null && respondProblem == null) {
                // A change keeps what was asked before unless changed here, so responses already sent still fit.
                onSave(BoardNotice(existing?.id ?: BoardNotice.newId(), title.trim(), text.trim(), existing?.postedBy.orEmpty(),
                    existing?.postedByName.orEmpty(), existing?.postedOn.orEmpty(), pinned, until, responding = draft.made(memberForm)))
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (existing == null) R.string.notice_post_now else R.string.notice_save))
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.notice_cancel))
        }
    }
}

/** A question being added, not changed (question ids never look like this). */
private const val NEW_QUESTION = "@new"

/**
 * Writing one's own response to [n]: one's member record (linked by email) is read for the details asked, then the
 * response is sent; [onDone] says whether it was.
 */
@Composable
private fun RespondArea(orgId: String, n: BoardNotice, r: Responding, memberForm: MemberForm, actor: Actor, myName: String, today: String,
                        source: NoticesSource, onDone: (Boolean) -> Unit) {
    val self = remember { SelfServiceSource() }
    var memberId by remember { mutableStateOf<String?>(null) }
    var linkKnown by remember { mutableStateOf(false) }
    var record by remember { mutableStateOf<Map<String, Any>?>(null) }
    var mine by remember { mutableStateOf<NoticeResponse?>(null) }
    var mineKnown by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<Notice?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(n.id) { source.watchMyResponse(orgId, n.id, actor.email).collect { answer -> answer.onSuccess { mine = it }; mineKnown = true } }
    if (r.fromRecord.isNotEmpty()) {
        LaunchedEffect(orgId) { self.watchMyMember(orgId, actor.email).collect { answer -> memberId = answer.getOrNull(); linkKnown = true } }
        val id = memberId
        if (id != null) LaunchedEffect(id) { self.watchMyRecord(orgId, id).collect { answer -> answer.getOrNull()?.let { record = it.second } } }
    }
    // The details asked are named by the member form, so it must have loaded too, or they would be sent empty.
    val ready = mineKnown && (r.fromRecord.isEmpty() || (linkKnown && (memberId == null || record != null) &&
        r.fromRecord.all { memberForm.field(it) != null || memberForm.fields.isNotEmpty() }))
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
                    when (val result = source.addFile(orgId, n, name, type, bytes, actor, today)) {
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
        NoticeRespondPage(n, r, memberForm, record, hasRecord = memberId != null, mine = mine, busy = busy, notice = problem,
            onSend = { details, values ->
                busy = true; problem = null
                scope.launch {
                    val response = NoticeResponse(actor.email, myName, details, values, today)
                    when (val result = source.respond(orgId, n, response, actor, today)) {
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
