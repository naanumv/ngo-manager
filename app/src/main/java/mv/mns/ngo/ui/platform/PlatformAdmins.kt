package mv.mns.ngo.ui.platform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.RegisterInput
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/** What can be wrong with an email typed to make someone a platform admin. A text resource, or null. */
internal fun adminEmailProblem(email: String, admins: List<String>): Int? =
    RegisterInput.ownerProblem(email) ?: if (RegisterInput.cleanOwner(email) in admins) R.string.platform_admin_already else null

/**
 * The platform admins: who they are, adding another (so others can help look after many
 * organisations), and removing one. Nobody removes themselves, so there is always at least one.
 * [admins] is null while loading.
 */
@Composable
fun PlatformAdminsScreen(
    admins: List<String>?,
    me: String,
    busy: Boolean,
    notice: Notice?,
    onAdd: (email: String, onDone: () -> Unit) -> Unit,
    onRemove: (String) -> Unit,
    onBack: () -> Unit
) {
    var email by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<Int?>(null) }
    var confirmRemove by remember { mutableStateOf<String?>(null) }
    val focus = remember { InputFocus() }

    fun submit() {
        error = adminEmailProblem(email, admins.orEmpty())
        if (error != null) focus.request() else onAdd(email) { email = "" }
    }

    Page {
        Text(
            stringResource(R.string.platform_admins_heading),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() }
        )
        Text(
            stringResource(R.string.platform_admins_intro),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        if (admins == null) {
            StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
        } else {
            Section {
                admins.forEachIndexed { index, admin -> key(admin) {
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        val you = admin.equals(me, ignoreCase = true)
                        Text(
                            if (you) stringResource(R.string.platform_admin_you, admin) else admin,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        if (!you) {
                            val spoken = stringResource(R.string.platform_admin_remove_named, admin)
                            TextButton(
                                onClick = { confirmRemove = admin },
                                enabled = !busy,
                                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken }
                            ) { Text(stringResource(R.string.platform_admin_remove)) }
                        }
                    }
                } }
            }
        }

        SectionTitle(stringResource(R.string.platform_admin_add_heading))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(
                    value = email,
                    onValueChange = { email = it; error = null },
                    label = stringResource(R.string.platform_admin_email),
                    kind = InputKind.Email,
                    error = error?.let { stringResource(it) },
                    help = stringResource(R.string.platform_admin_email_help),
                    enabled = !busy && admins != null,
                    focus = focus,
                    onDone = { submit() }
                )
                Button(onClick = { submit() }, enabled = !busy && admins != null, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.platform_admin_add))
                }
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_platform))
        }
    }

    // Removing takes away every platform power at once, so it is confirmed first.
    confirmRemove?.let { admin ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text(stringResource(R.string.platform_admin_remove_title, admin)) },
            text = { Text(stringResource(R.string.platform_admin_remove_body)) },
            confirmButton = {
                TextButton(onClick = { confirmRemove = null; onRemove(admin) }) { Text(stringResource(R.string.platform_admin_remove)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}
