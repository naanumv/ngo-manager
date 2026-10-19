package mv.mns.ngo.ui.platform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.RegisterInput
import mv.mns.ngo.data.RegisteredOrganisation
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText

/** The registered organisations, as loaded from the server. */
sealed interface PlatformList {
    data object Loading : PlatformList
    data class Loaded(val list: List<RegisteredOrganisation>) : PlatformList
    data class Problem(val message: Int) : PlatformList
}

/**
 * The platform admin's area: register an organisation with its first owner, and pause or resume
 * organisations. It says plainly that the platform cannot see any organisation's members or records.
 */
@Composable
fun PlatformScreen(
    organisations: PlatformList,
    busy: Boolean,
    registerNotice: Notice?,
    listNotice: Notice?,
    onRegister: (name: String, owner: String, onDone: () -> Unit) -> Unit,
    onSetPaused: (RegisteredOrganisation, Boolean) -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit
) {
    var confirmPause by remember { mutableStateOf<RegisteredOrganisation?>(null) }
    val existing = (organisations as? PlatformList.Loaded)?.list.orEmpty()

    Page {
        Text(
            stringResource(R.string.platform_heading),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() }
        )
        Text(
            stringResource(R.string.platform_intro),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        SectionTitle(stringResource(R.string.register_heading))
        RegisterForm(existing, busy, registerNotice, onRegister)

        SectionTitle(stringResource(R.string.registered_heading))
        listNotice?.let { StatusText(stringResource(it.text), it.isError, Modifier.padding(horizontal = 4.dp)) }
        when (organisations) {
            PlatformList.Loading -> StatusText(stringResource(R.string.working), isError = false)
            is PlatformList.Problem -> Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatusText(stringResource(organisations.message), isError = true)
                    Button(onClick = onReload, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.check_again))
                    }
                }
            }
            is PlatformList.Loaded ->
                if (organisations.list.isEmpty()) {
                    Text(
                        stringResource(R.string.registered_none),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                } else {
                    OrganisationRows(organisations.list, busy,
                        onPause = { confirmPause = it },
                        onResume = { onSetPaused(it, false) })
                }
        }

        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_organisations))
        }
    }

    // Pausing closes the organisation for all its members, so it is confirmed first.
    confirmPause?.let { org ->
        AlertDialog(
            onDismissRequest = { confirmPause = null },
            title = { Text(stringResource(R.string.pause_confirm_title, org.name)) },
            text = { Text(stringResource(R.string.pause_confirm_body)) },
            confirmButton = {
                TextButton(onClick = { confirmPause = null; onSetPaused(org, true) }) {
                    Text(stringResource(R.string.pause))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmPause = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun RegisterForm(
    existing: List<RegisteredOrganisation>,
    busy: Boolean,
    notice: Notice?,
    onRegister: (String, String, () -> Unit) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var owner by rememberSaveable { mutableStateOf("") }
    var nameError by remember { mutableStateOf<Int?>(null) }
    var ownerError by remember { mutableStateOf<Int?>(null) }
    val nameFocus = remember { FocusRequester() }
    val ownerFocus = remember { FocusRequester() }

    fun submit() {
        nameError = RegisterInput.nameProblem(name, existing)
        ownerError = RegisterInput.ownerProblem(owner)
        when {
            nameError != null -> nameFocus.requestFocus()
            ownerError != null -> ownerFocus.requestFocus()
            else -> onRegister(name, owner) { name = ""; owner = "" }
        }
    }

    Section {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val nameErrorText = nameError?.let { stringResource(it) }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; nameError = null },
                label = { Text(stringResource(R.string.org_name_label)) },
                isError = nameErrorText != null,
                supportingText = nameErrorText?.let { { Text(it) } },
                singleLine = true,
                enabled = !busy,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { ownerFocus.requestFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(nameFocus)
                    .semantics { if (nameErrorText != null) error(nameErrorText) }
            )
            val ownerErrorText = ownerError?.let { stringResource(it) }
            OutlinedTextField(
                value = owner,
                onValueChange = { owner = it; ownerError = null },
                label = { Text(stringResource(R.string.first_owner_label)) },
                isError = ownerErrorText != null,
                // The explanation stays visible under the field until there is an error to show.
                supportingText = { Text(ownerErrorText ?: stringResource(R.string.first_owner_help)) },
                singleLine = true,
                enabled = !busy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(ownerFocus)
                    .semantics { if (ownerErrorText != null) error(ownerErrorText) }
            )
            Button(
                onClick = { submit() },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text(stringResource(R.string.register_button)) }
            when {
                busy -> StatusText(stringResource(R.string.working), isError = false)
                notice != null -> StatusText(stringResource(notice.text), notice.isError)
            }
        }
    }
}

@Composable
private fun OrganisationRows(
    list: List<RegisteredOrganisation>,
    busy: Boolean,
    onPause: (RegisteredOrganisation) -> Unit,
    onResume: (RegisteredOrganisation) -> Unit
) {
    Section {
        list.forEachIndexed { index, org ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val status = stringResource(if (org.active) R.string.status_active else R.string.status_paused)
            val ownerLine = org.firstOwner?.let { stringResource(R.string.first_owner_is, it) }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                // Name, status and owner are one item for TalkBack; the button is the next one.
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                    Text(org.name, style = MaterialTheme.typography.titleMedium)
                    Text(status, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (ownerLine != null) {
                        Text(ownerLine, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val action = stringResource(if (org.active) R.string.pause else R.string.resume)
                val spoken = stringResource(if (org.active) R.string.pause_named else R.string.resume_named, org.name)
                TextButton(
                    onClick = { if (org.active) onPause(org) else onResume(org) },
                    enabled = !busy,
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken }
                ) { Text(action) }
            }
        }
    }
}
