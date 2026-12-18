package mv.mns.ngo.ui.platform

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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.ui.shown
import mv.mns.ngo.data.OrgRequest
import mv.mns.ngo.data.OrgRequestInput
import mv.mns.ngo.data.RegisterInput
import mv.mns.ngo.data.RegisteredOrganisation
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.readAsOne
import mv.mns.ngo.ui.spoken

/**
 * Requests to register a new organisation (owner, 2026-11-10), at the top of the platform page while any wait.
 * Each is read as one item (who asks, for which organisation, how to reach them); Approve registers the
 * organisation with the requester as its first owner, Decline asks why, and the requester reads the answer.
 */
@Composable
internal fun OrgRequestsSection(
    requests: List<OrgRequest>,
    existing: List<RegisteredOrganisation>,
    busy: Boolean,
    notice: Notice?,
    onApprove: (OrgRequest) -> Unit,
    onDecline: (OrgRequest, reason: String) -> Unit,
    /** The platform's own questions, to say each answer with its question. */
    form: mv.mns.ngo.data.MemberForm = mv.mns.ngo.data.MemberForm(emptyList())
) {
    if (requests.isEmpty() && notice == null) return
    // The request being declined: its reason field is shown under it.
    var declining by rememberSaveable { mutableStateOf<String?>(null) }
    var reason by rememberSaveable { mutableStateOf("") }
    var reasonError by remember { mutableStateOf<Int?>(null) }
    var nameError by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val reasonFocus = remember { InputFocus() }
    // Declining: focus goes to the reason field once it is there.
    LaunchedEffect(declining) { if (declining != null) reasonFocus.request(showKeyboard = true) }

    SectionTitle(pluralStringResource(R.plurals.org_requests_heading, requests.size, requests.size))
    notice?.let { StatusText(it.spoken(), it.isError) }
    requests.forEach { r ->
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val lines = listOf(
                    r.name,
                    stringResource(R.string.org_request_from, r.ownerName, r.email),
                    stringResource(R.string.org_request_phone, r.phone),
                    r.registration.takeIf { it.isNotBlank() }?.let { stringResource(R.string.org_request_registration, it) },
                    r.notes.takeIf { it.isNotBlank() },
                    r.sentOn.takeIf { it.isNotBlank() }?.let { stringResource(R.string.org_request_sent_on, Dates.shown(it)) }
                ) + form.fields.mapNotNull { f -> mv.mns.ngo.ui.members.shownValue(f, r.answers[f.id])?.let { "${f.shown}: $it" } }
                Text(lines.filterNotNull().joinToString("\n"), style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().readAsOne(*lines.toTypedArray()))
                nameError?.takeIf { it.first == r.uid }?.let { StatusText(stringResource(it.second), isError = true) }
                if (declining == r.uid) {
                    TextInput(reason, { reason = it; reasonError = null }, stringResource(R.string.org_request_reason_label),
                        kind = InputKind.Lines, error = reasonError?.let { stringResource(it) }, enabled = !busy, focus = reasonFocus)
                    Button(onClick = {
                        reasonError = OrgRequestInput.reasonProblem(reason)
                        if (reasonError != null) reasonFocus.request() else { onDecline(r, reason); declining = null; reason = "" }
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.org_request_decline_send))
                    }
                    OutlinedButton(onClick = { declining = null; reason = ""; reasonError = null }, enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
                } else {
                    Button(onClick = {
                        // The same check as registering by hand: no second organisation of that name.
                        val problem = RegisterInput.nameProblem(r.name, existing)
                        nameError = problem?.let { r.uid to it }
                        if (problem == null) onApprove(r)
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.org_request_approve))
                    }
                    OutlinedButton(onClick = { declining = r.uid; reason = ""; reasonError = null },
                        enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.org_request_decline))
                    }
                }
            }
        }
    }
}
