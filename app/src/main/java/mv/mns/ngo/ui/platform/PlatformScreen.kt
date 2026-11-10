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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.RegisterInput
import mv.mns.ngo.data.RegisteredOrganisation
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.spoken
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.readAsOne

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
    onBack: () -> Unit,
    /** Opens which features an organisation has. */
    onFeatures: (RegisteredOrganisation) -> Unit = {},
    onAdmins: () -> Unit = {},
    onHistory: () -> Unit = {},
    /** [ADMINS] or [HISTORY] when coming back from there, so focus returns to its button. */
    backFrom: String? = null,
    /** Whether accounts no organisation added are refused before signing in; null while unknown. */
    refusing: Boolean? = null,
    onRefusing: (Boolean) -> Unit = {},
    /** Requests to register a new organisation, waiting for an answer. */
    requests: List<mv.mns.ngo.data.OrgRequest> = emptyList(),
    requestNotice: Notice? = null,
    onApprove: (mv.mns.ngo.data.OrgRequest) -> Unit = {},
    onDecline: (mv.mns.ngo.data.OrgRequest, String) -> Unit = { _, _ -> }
) {
    var confirmPause by remember { mutableStateOf<RegisteredOrganisation?>(null) }
    val adminsFocus = remember { FocusRequester() }
    val historyFocus = remember { FocusRequester() }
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

        // Requests first: someone is waiting for them.
        OrgRequestsSection(requests, existing, busy, requestNotice, onApprove, onDecline)

        // The platform's own pages first, so they are found without going through every organisation.
        OutlinedButton(onClick = onAdmins, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).focusRequester(adminsFocus)) {
            Text(stringResource(R.string.platform_admins_heading))
        }
        OutlinedButton(onClick = onHistory, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).focusRequester(historyFocus)) {
            Text(stringResource(R.string.platform_history_heading))
        }

        // Refusing unknown accounts: turned on only once every organisation's sign-in list is ready
        // (its access managers opened People with access once), so nobody using the app is locked out.
        val active = existing.filter { it.active }
        val ready = active.count { it.signInReady }
        SectionTitle(stringResource(R.string.platform_sign_in_heading))
        Section {
            Text(stringResource(R.string.platform_sign_in_ready, ready, active.size), style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth().padding(16.dp))
            active.filter { !it.signInReady }.takeIf { it.isNotEmpty() }?.let { waiting ->
                Text(stringResource(R.string.platform_sign_in_waiting, waiting.joinToString(", ") { it.name }),
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp))
            }
            if (refusing != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(stringResource(R.string.platform_sign_in_refuse), stringResource(R.string.platform_sign_in_refuse_help),
                    refusing, enabled = !busy && (refusing || ready == active.size)) { onRefusing(it) }
            }
        }

        SectionTitle(stringResource(R.string.register_heading))
        RegisterForm(existing, busy, registerNotice, onRegister)

        SectionTitle(stringResource(R.string.registered_heading))
        listNotice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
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
                        onResume = { onSetPaused(it, false) },
                        onFeatures = onFeatures)
                }
        }

        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_organisations))
        }
    }

    LaunchedEffect(backFrom) {
        when (backFrom) {
            ADMINS -> runCatching { adminsFocus.requestFocus() }
            HISTORY -> runCatching { historyFocus.requestFocus() }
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
    val nameFocus = remember { InputFocus() }
    val ownerFocus = remember { InputFocus() }

    fun submit() {
        nameError = RegisterInput.nameProblem(name, existing)
        ownerError = RegisterInput.ownerProblem(owner)
        when {
            nameError != null -> nameFocus.request()
            ownerError != null -> ownerFocus.request()
            else -> onRegister(name, owner) { name = ""; owner = "" }
        }
    }

    Section {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextInput(
                value = name,
                onValueChange = { name = it; nameError = null },
                label = stringResource(R.string.org_name_label),
                kind = InputKind.Words,
                error = nameError?.let { stringResource(it) },
                enabled = !busy,
                focus = nameFocus,
                onNext = { ownerFocus.request(showKeyboard = true) }
            )
            TextInput(
                value = owner,
                onValueChange = { owner = it; ownerError = null },
                label = stringResource(R.string.first_owner_label),
                kind = InputKind.Email,
                error = ownerError?.let { stringResource(it) },
                help = stringResource(R.string.first_owner_help),
                enabled = !busy,
                focus = ownerFocus,
                onDone = { submit() }
            )
            Button(
                onClick = { submit() },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text(stringResource(R.string.register_button)) }
            when {
                busy -> StatusText(stringResource(R.string.working), isError = false)
                notice != null -> StatusText(notice.spoken(), notice.isError)
            }
        }
    }
}

@Composable
private fun OrganisationRows(
    list: List<RegisteredOrganisation>,
    busy: Boolean,
    onPause: (RegisteredOrganisation) -> Unit,
    onResume: (RegisteredOrganisation) -> Unit,
    onFeatures: (RegisteredOrganisation) -> Unit
) {
    Section {
        list.forEachIndexed { index, org -> key(org.id) {
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val status = stringResource(if (org.active) R.string.status_active else R.string.status_paused)
            val ownerLine = org.firstOwner?.let { stringResource(R.string.first_owner_is, it) }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                // Name, status and owner are one item for screen readers; the button is the next one.
                Column(Modifier.weight(1f).readAsOne(org.name, status, ownerLine)) {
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
            // Which features it has; what it asked for is said first, so it is not missed.
            val features = stringResource(R.string.platform_features_line, featureNames(org.features),
                if (org.askedFor.isEmpty()) "" else stringResource(R.string.platform_asked_for,
                    org.askedFor.mapNotNull { mv.mns.ngo.data.Feature.byId(it) }.map { stringResource(it.title) }.joinToString(", ")))
            OutlinedButton(onClick = { onFeatures(org) }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
                Text(features)
            }
            }
        }
    }
}

/** "Members, Activities", or "every feature" when the organisation has them all. */
@Composable
internal fun featureNames(features: List<String>?): String =
    if (features == null) stringResource(R.string.platform_all_features)
    else features.mapNotNull { mv.mns.ngo.data.Feature.byId(it) }.map { stringResource(it.title) }.joinToString(", ")
        .ifEmpty { stringResource(R.string.platform_no_features) }

/** The features one organisation has, each a tick box; saving gives exactly those. */
@Composable
fun OrganisationFeaturesScreen(org: RegisteredOrganisation, busy: Boolean, notice: Notice?, onSave: (List<String>) -> Unit, onBack: () -> Unit) {
    var chosen by remember(org.id) { mutableStateOf(org.features ?: mv.mns.ngo.data.Feature.entries.map { it.id }) }
    Page(top = { Text(org.name, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() }) }) {
        Text(stringResource(R.string.platform_features_intro), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            mv.mns.ngo.data.Feature.entries.forEachIndexed { index, feature ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val asked = if (feature.id in org.askedFor) stringResource(R.string.platform_feature_asked) + " " else ""
                mv.mns.ngo.ui.CheckRow(stringResource(feature.title), asked + stringResource(feature.description), feature.id in chosen, !busy) { on ->
                    chosen = if (on) chosen + feature.id else chosen - feature.id
                }
            }
        }
        Button(onClick = { onSave(mv.mns.ngo.data.Feature.entries.map { it.id }.filter { it in chosen }) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.access_save_button)) }
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false)
            notice != null -> StatusText(notice.spoken(), notice.isError)
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.platform_back))
        }
    }
}
