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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Application
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.shown
import mv.mns.ngo.ui.spoken

/**
 * New members waiting for approval (owner, 2026-12-02): each with who asked and every answer given, to approve
 * (added as any new member, with the same checks) or reject with a reason.
 */
@Composable
internal fun ApplicationsScreen(
    form: MemberForm,
    applications: List<Application>,
    busy: Boolean,
    notice: Notice?,
    onApprove: (Application) -> Unit,
    onReject: (Application, String) -> Unit,
    onBack: () -> Unit
) {
    Page(top = { Heading(stringResource(R.string.applications_heading)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        if (applications.isEmpty()) StatusText(stringResource(R.string.applications_none), isError = false, Modifier.padding(horizontal = 4.dp))
        applications.forEach { a -> key(a.id) {
            var reason by rememberSaveable(a.id) { mutableStateOf("") }
            SectionTitle(a.name)
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.applications_asked_by, a.requestedBy),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(answersSaid(form, a.values).ifEmpty { stringResource(R.string.applications_no_answers) },
                        style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = { onApprove(a) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.applications_approve_named, a.name))
                    }
                    TextInput(reason, { reason = it }, stringResource(R.string.applications_reason), kind = InputKind.Lines, enabled = !busy)
                    OutlinedButton(onClick = { onReject(a, reason) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.applications_reject_named, a.name))
                    }
                }
            }
        } }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_members))
        }
    }
}

/** Every answer given, in the form's order: "Island: Hithadhoo. Phone: 7771234." */
@Composable
private fun answersSaid(form: MemberForm, values: Map<String, Any>): String =
    form.inUse.mapNotNull { f -> shownValue(f, values[f.id])?.let { "${f.shown}: $it" } }.joinToString(". ")
