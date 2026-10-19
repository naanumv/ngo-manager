package mv.mns.ngo.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.auth.SignedInPerson
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText

/** After creating an email account: confirm the email first, so nobody can use someone else's address. */
@Composable
fun ConfirmEmailScreen(
    person: SignedInPerson,
    busy: Boolean,
    notice: Notice?,
    onConfirmed: () -> Unit,
    onResend: () -> Unit,
    onSignOut: () -> Unit
) {
    Page {
        PageHeading(stringResource(R.string.confirm_heading))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.confirm_body, person.email), style = MaterialTheme.typography.bodyLarge)
                Button(
                    onClick = onConfirmed,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) { Text(stringResource(R.string.confirm_check)) }
                OutlinedButton(
                    onClick = onResend,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) { Text(stringResource(R.string.confirm_resend)) }
                Status(busy, notice)
                TextButton(onClick = onSignOut, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.use_another_account))
                }
            }
        }
    }
}

/** Signed in and confirmed. The organisation's information comes here in the next steps. */
@Composable
fun SignedInScreen(person: SignedInPerson, onSignOut: () -> Unit) {
    Page {
        PageHeading(stringResource(R.string.signed_in_heading))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.signed_in_as, person.name?.takeIf { it.isNotBlank() } ?: person.email),
                    style = MaterialTheme.typography.bodyLarge
                )
                if (!person.name.isNullOrBlank()) {
                    Text(person.email, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    stringResource(R.string.signed_in_next),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.sign_out))
                }
            }
        }
    }
}

@Composable
private fun PageHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() }
    )
}

@Composable
private fun Status(busy: Boolean, notice: Notice?) {
    when {
        busy -> StatusText(stringResource(R.string.working), isError = false)
        notice != null -> StatusText(stringResource(notice.text), notice.isError)
    }
}
