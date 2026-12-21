package mv.mns.ngo.ui.members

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Application
import mv.mns.ngo.data.ApplicationView
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Person
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.ConfirmDialog
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.shown
import mv.mns.ngo.ui.spoken

/** Where an application came from, in words: "From Website membership form, 2026-09-12, p@example.com" or "Added by ...". */
@Composable
private fun fromWords(a: Application): String =
    if (a.source == Application.FROM_WEBSITE) listOfNotNull(stringResource(R.string.applications_from_source, a.connectionName.ifBlank { a.connection }),
        a.receivedOn.ifEmpty { null }, a.email.ifEmpty { null }).joinToString(", ")
    else stringResource(R.string.applications_asked_by, a.requestedBy)

/**
 * New members waiting for approval (owner, 2026-12-02: "like the money entries, a list with their names"): one line
 * each, the name then where it came from; opening one shows it in full. Focus returns to the one last opened.
 */
@Composable
internal fun ApplicationsScreen(
    applications: List<Pair<Application, ApplicationView>>,
    notice: Notice?,
    returnTo: String?,
    onOpen: (Application) -> Unit,
    onBack: () -> Unit
) {
    val openLabel = stringResource(R.string.org_open)
    val noName = stringResource(R.string.applications_no_name)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (applications.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.applications_none), live = true, tone = ClassicRow.EMPTY))
        applications.forEach { (a, view) ->
            add(ClassicRow.Item(a.id, view.name.ifBlank { noName }, fromWords(a), openLabel) { onOpen(a) })
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_members), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.applications_heading)) }, rows = rows, focusId = returnTo)
}

/**
 * One application in full: where it came from, every answer as matched, what fills no question or did not fit, and
 * any member it may already be. Approving opens the member form filled in from it, to check and complete before
 * anyone is added; rejecting asks first, with an optional reason kept in History.
 */
@Composable
internal fun ApplicationScreen(
    form: MemberForm,
    application: Application,
    view: ApplicationView,
    maybeMembers: List<Person>,
    busy: Boolean,
    notice: Notice?,
    onApprove: () -> Unit,
    onReject: (String) -> Unit,
    onBack: () -> Unit
) {
    var reason by rememberSaveable(application.id) { mutableStateOf("") }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val shownName = view.name.ifBlank { stringResource(R.string.applications_no_name) }
    Page(top = { Heading(shownName) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        // Someone the old system or a person already added: said first, so a second record is not made by mistake.
        if (maybeMembers.isNotEmpty()) StatusText(stringResource(R.string.applications_maybe_member, maybeMembers.joinToString(", ") { it.name }),
            isError = true, Modifier.padding(horizontal = 4.dp), live = false)
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(fromWords(application), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(answersSaid(form, view.values).ifEmpty { stringResource(R.string.applications_no_answers) },
                    style = MaterialTheme.typography.bodyLarge)
                // Nothing sent is lost: what fills no question yet, and what did not fit its question, are said.
                if (view.notMatched.isNotEmpty()) Text(stringResource(R.string.applications_not_matched,
                    view.notMatched.entries.joinToString(". ") { "${it.key}: ${it.value}" }), style = MaterialTheme.typography.bodyLarge)
                if (view.unread.isNotEmpty()) Text(stringResource(R.string.applications_unread,
                    view.unread.joinToString(". ") { "$it: ${application.received[it].orEmpty()}" }), style = MaterialTheme.typography.bodyLarge)
            }
        }
        Button(onClick = onApprove, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.applications_approve_check, shownName))
        }
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(reason, { reason = it }, stringResource(R.string.applications_reason), kind = InputKind.Lines, enabled = !busy)
            }
        }
        OutlinedButton(onClick = { confirming = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.applications_reject_named, shownName))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.applications_back))
        }
    }
    if (confirming) ConfirmDialog(
        title = stringResource(R.string.applications_reject_title, shownName),
        body = stringResource(R.string.applications_reject_body),
        yes = stringResource(R.string.applications_reject_yes),
        no = stringResource(R.string.cancel),
        onYes = { confirming = false; onReject(reason) },
        onDismiss = { confirming = false })
}

/** Every answer given, in the form's order: "Island: Hithadhoo. Phone: 7771234." */
@Composable
private fun answersSaid(form: MemberForm, values: Map<String, Any>): String =
    form.inUse.mapNotNull { f -> shownValue(f, values[f.id])?.let { "${f.shown}: $it" } }.joinToString(". ")
