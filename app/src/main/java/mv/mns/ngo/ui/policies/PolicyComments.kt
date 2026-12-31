package mv.mns.ngo.ui.policies

import mv.mns.ngo.ui.forWords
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Policy
import mv.mns.ngo.data.PolicyComment
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/*
 * Comments on a policy before it is final (owner, 2026-12-13): those who manage policies open a policy for comments by
 * every member or by up to three committees; those asked read the draft and comment on the whole policy or on one part,
 * and answer each other's comments. Everyone who may comment reads the comments; those who manage policies and those
 * who see the drafts always do. Closing it keeps the comments.
 */

/** "Open for comments by every member." / "... by Education committee." / "Not open for comments." */
@Composable
internal fun commentsWords(p: Policy, groups: List<Group>): String = when {
    p.commentsEveryone -> stringResource(R.string.policy_comments_open_everyone)
    p.commentsGroups.isNotEmpty() -> stringResource(R.string.policy_comments_open_groups,
        p.commentsGroups.map { id -> groups.firstOrNull { it.id == id }?.name ?: "?" }.joinToString(", "))
    else -> stringResource(R.string.policy_comments_closed)
}

/** "Aminath Ali, 13 Dec 2026, 09:12. Changed." */
@Composable
private fun byLine(c: PolicyComment): String = listOfNotNull(
    stringResource(R.string.policy_comments_by, c.byName.ifBlank { c.byEmail },
        if (c.at == Long.MAX_VALUE) stringResource(R.string.working) else Dates.moment(c.at)),
    if (c.changed) stringResource(R.string.policy_comments_changed) else null
).joinToString(". ")

/**
 * The comments on [p], newest conversation last, each with its answers. [partHere]: the heading of the part that was
 * open, offered as what a new comment is about. [canComment]: this person is asked now; [canManage]: takes any off.
 */
@Composable
internal fun PolicyCommentsPage(p: Policy, groups: List<Group>, comments: List<PolicyComment>, myEmail: String, canComment: Boolean,
                                canManage: Boolean, partHere: String?, busy: Boolean, notice: Notice?,
                                onAdd: (text: String, part: String, replyTo: String, done: () -> Unit) -> Unit,
                                onChange: (PolicyComment, String, () -> Unit) -> Unit, onRemove: (PolicyComment) -> Unit,
                                onBack: () -> Unit, startWriting: Boolean = false) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    // What is being written: a new comment (""), an answer to a comment (its id), or a change of one's own ("c:" + id).
    var writing by rememberSaveable { mutableStateOf<String?>(if (startWriting && canComment) "" else null) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = comments.firstOrNull { it.id == open }
    writing?.let { w ->
        val changing = w.removePrefix("c:").takeIf { w.startsWith("c:") }?.let { id -> comments.firstOrNull { it.id == id } }
        val answering = comments.firstOrNull { it.id == w }
        CommentWritePage(
            heading = stringResource(when { changing != null -> R.string.policy_comments_change; answering != null -> R.string.policy_comments_reply
                else -> R.string.policy_comments_write }),
            start = changing?.text.orEmpty(),
            // A new comment is about the whole policy, or the part that was open when it was started.
            parts = if (changing == null && answering == null && partHere != null) listOf("" to stringResource(R.string.policy_comments_about_whole), partHere to partHere) else null,
            startPart = partHere.orEmpty(), busy = busy, notice = notice,
            onSave = { text, part ->
                val done = { returnTo = if (changing != null || answering != null) "c-${open}" else null; writing = null }
                when {
                    changing != null -> onChange(changing, text, done)
                    answering != null -> onAdd(text, "", answering.id, done)
                    else -> onAdd(text, part, "", done)
                }
            },
            onCancel = { writing = null })
        return
    }
    if (shown != null) {
        // One comment with its answers, and what may be done with it.
        val back = { returnTo = "c-${shown.id}"; open = null }
        BackHandler(onBack = back)
        val answers = comments.filter { it.replyTo == shown.id }
        val rows = buildList {
            notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
            if (shown.part.isNotEmpty()) add(ClassicRow.Line("about", stringResource(R.string.policy_comments_on_part, shown.part)))
            add(ClassicRow.Line("text", shown.text))
            add(ClassicRow.Line("by", byLine(shown)))
            if (answers.isNotEmpty()) add(ClassicRow.Heading("h-answers", pluralStringResource(R.plurals.policy_comments_answers, answers.size, answers.size)))
            answers.forEach { a ->
                add(ClassicRow.Item("a-${a.id}", a.text, byLine(a)))
                if (a.byEmail == myEmail && canComment) add(ClassicRow.Action("a-change-${a.id}", stringResource(R.string.policy_comments_change), enabled = !busy) { writing = "c:${a.id}" })
                if (a.byEmail == myEmail || canManage) add(ClassicRow.Action("a-remove-${a.id}", stringResource(R.string.policy_comments_remove), ClassicRow.DANGER, enabled = !busy) { onRemove(a) })
            }
            if (canComment) add(ClassicRow.Action("reply", stringResource(R.string.policy_comments_reply), ClassicRow.FILLED, enabled = !busy) { writing = shown.id })
            if (shown.byEmail == myEmail && canComment) add(ClassicRow.Action("change", stringResource(R.string.policy_comments_change), enabled = !busy) { writing = "c:${shown.id}" })
            if (shown.byEmail == myEmail || canManage) add(ClassicRow.Action("remove", stringResource(R.string.policy_comments_remove), ClassicRow.DANGER, enabled = !busy) {
                onRemove(shown); open = null
            })
            add(ClassicRow.Action("back", stringResource(R.string.policy_comments_back_list), onClick = back))
        }
        ClassicPage(top = { CommentsHeading(shown.byName.ifBlank { shown.byEmail }) }, rows = rows, focusId = returnTo, findable = true)
        return
    }
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val started = comments.filter { it.replyTo.isEmpty() || comments.none { c -> c.id == it.replyTo } }
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        add(ClassicRow.Line("open", commentsWords(p, groups)))
        if (canComment) add(ClassicRow.Action("write", stringResource(R.string.policy_comments_write), ClassicRow.FILLED, enabled = !busy) { writing = "" })
        if (started.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.policy_comments_none), tone = ClassicRow.EMPTY))
        started.forEach { c ->
            val answers = comments.count { it.replyTo == c.id }
            val detail = listOfNotNull(
                c.part.ifEmpty { null }?.let { stringResource(R.string.policy_comments_on_part, it) },
                byLine(c),
                if (answers > 0) pluralStringResource(R.plurals.policy_comments_answers, answers, answers) else null
            ).joinToString(" ")
            add(ClassicRow.Item("c-${c.id}", c.text, detail, openWord) { open = c.id })
        }
        add(ClassicRow.Action("back", stringResource(R.string.policy_comments_back), onClick = onBack))
    }
    ClassicPage(top = { CommentsHeading(stringResource(R.string.policy_comments_heading, p.title)) }, rows = rows, focusId = returnTo, findable = true)
}

@Composable
private fun CommentsHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium.forWords(text), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

/** Writing a comment, an answer or a change: the words, and (a new comment) what it is about. */
@Composable
private fun CommentWritePage(heading: String, start: String, parts: List<Pair<String, String>>?, startPart: String, busy: Boolean,
                             notice: Notice?, onSave: (String, String) -> Unit, onCancel: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(start) }
    var part by rememberSaveable { mutableStateOf(startPart) }
    var checked by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = !busy, onBack = onCancel)
    val problem = if (text.isBlank()) R.string.policy_comments_empty else null
    Page(top = { CommentsHeading(heading) }) {
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (parts != null) mv.mns.ngo.ui.DropDownChoice(stringResource(R.string.policy_comments_about), parts, part, enabled = !busy) { part = it }
                TextInput(text, { text = it.take(4000) }, stringResource(R.string.policy_comments_text), kind = InputKind.Lines, enabled = !busy,
                    error = if (checked) problem?.let { stringResource(it) } else null)
            }
        }
        if (notice != null) StatusText(notice.spoken(), isError = notice.isError)
        Button(onClick = { checked = true; if (problem == null) onSave(text.trim(), part) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.policy_comments_send)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_cancel)) }
    }
}

/** Who may comment: nobody (closed), every member, or up to three committees. */
@Composable
internal fun OpenForCommentsPage(p: Policy, groups: List<Group>, busy: Boolean, notice: Notice?,
                                 onSave: (everyone: Boolean, groups: List<String>) -> Unit, onCancel: () -> Unit) {
    var who by rememberSaveable { mutableStateOf(when { p.commentsEveryone -> WHO_EVERYONE; p.commentsGroups.isNotEmpty() -> WHO_GROUPS; else -> WHO_NOBODY }) }
    var chosen by rememberSaveable { mutableStateOf(p.commentsGroups) }
    var checked by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = !busy, onBack = onCancel)
    val open = groups.filter { !it.closed }
    val problem = if (who == WHO_GROUPS && (chosen.isEmpty() || chosen.size > Policy.MOST_COMMENT_GROUPS)) R.string.policy_comments_groups_error else null
    Page(top = { CommentsHeading(stringResource(R.string.policy_comments_open_action)) }) {
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                mv.mns.ngo.ui.DropDownChoice(stringResource(R.string.policy_comments_who), listOf(
                    WHO_NOBODY to stringResource(R.string.policy_comments_who_none),
                    WHO_EVERYONE to stringResource(R.string.policy_comments_who_everyone),
                    WHO_GROUPS to stringResource(R.string.policy_comments_who_groups)), who, enabled = !busy) { who = it }
                if (who == WHO_GROUPS) {
                    mv.mns.ngo.ui.MultiDropDownChoice(stringResource(R.string.policy_comments_groups),
                        Group.inLadderOrder(open).map { it.first }.map { it.id to it.name }, chosen.toSet(), enabled = !busy) { picked -> chosen = picked.toList() }
                    if (checked && problem != null) StatusText(stringResource(problem), isError = true)
                }
                Text(stringResource(R.string.policy_comments_help), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (notice != null) StatusText(notice.spoken(), isError = notice.isError)
        Button(onClick = {
            checked = true
            if (problem == null) onSave(who == WHO_EVERYONE, if (who == WHO_GROUPS) chosen else emptyList())
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_save)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_cancel)) }
    }
}

private const val WHO_NOBODY = "nobody"
private const val WHO_EVERYONE = "everyone"
private const val WHO_GROUPS = "groups"
