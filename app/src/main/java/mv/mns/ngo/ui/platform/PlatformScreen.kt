package mv.mns.ngo.ui.platform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.TextInput

/** The registered organisations, as loaded from the server. */
sealed interface PlatformList {
    data object Loading : PlatformList
    data class Loaded(val list: List<RegisteredOrganisation>) : PlatformList
    data class Problem(val message: Int) : PlatformList
}

/**
 * The platform admin's area (owner, 2026-11-17: "more organised ... different screens"): a home with one button per
 * tool, each opening its own page: requests waiting (only when there are), the organisations (each with its own page),
 * registering one, signing in, the platform admins and the history. It says plainly that the platform cannot see any
 * organisation's members or records.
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
    /** [ADMINS], [HISTORY] or an organisation's features ("org-<id>") when coming back from there, so focus returns. */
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
    var page by rememberSaveable { mutableStateOf(HOME) }
    // The organisation whose page is open, by id, and where focus goes back to on the page before.
    var orgOpen by rememberSaveable { mutableStateOf<String?>(null) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmPause by remember { mutableStateOf<RegisteredOrganisation?>(null) }
    val existing = (organisations as? PlatformList.Loaded)?.list.orEmpty()
    fun open(to: String) { returnTo = to; page = to }
    fun home() { page = HOME }
    val heading = @Composable { text: String ->
        Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
    }

    val org = existing.firstOrNull { it.id == orgOpen }
    when {
        page == ORGS && org != null -> {
            androidx.activity.compose.BackHandler(enabled = !busy) { returnTo = "org-${org.id}"; orgOpen = null }
            OrganisationPage(org, busy, listNotice, onPause = { confirmPause = it }, onResume = { onSetPaused(it, false) },
                onFeatures = onFeatures, onBack = { returnTo = "org-${org.id}"; orgOpen = null },
                focusId = if (backFrom == FEATURES) "features-open" else null)
        }
        page == ORGS -> {
            androidx.activity.compose.BackHandler(enabled = !busy) { home() }
            val rows = buildList {
                listNotice?.let { add(mv.mns.ngo.ui.ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
                when (organisations) {
                    PlatformList.Loading -> add(mv.mns.ngo.ui.ClassicRow.Line("loading", stringResource(R.string.working), live = true))
                    is PlatformList.Problem -> {
                        add(mv.mns.ngo.ui.ClassicRow.Line("problem", stringResource(organisations.message), error = true, live = true))
                        add(mv.mns.ngo.ui.ClassicRow.Action("reload", stringResource(R.string.check_again), onClick = onReload))
                    }
                    is PlatformList.Loaded -> {
                        if (organisations.list.isEmpty()) add(mv.mns.ngo.ui.ClassicRow.Line("none", stringResource(R.string.registered_none)))
                        // Active ones first, each a line to open: name, then whether it is open and who owns it.
                        organisations.list.sortedWith(compareBy<RegisteredOrganisation> { !it.active }.thenBy { it.name.lowercase() }).forEach { o ->
                            add(mv.mns.ngo.ui.ClassicRow.Item("org-${o.id}", o.name, orgDetail(o)) { orgOpen = o.id })
                        }
                    }
                }
                add(mv.mns.ngo.ui.ClassicRow.Action("back", stringResource(R.string.platform_back)) { home() })
            }
            mv.mns.ngo.ui.ClassicPage(top = { heading(stringResource(R.string.registered_heading)) }, rows = rows,
                focusId = returnTo?.takeIf { it.startsWith("org-") })
        }
        page == REGISTER -> {
            androidx.activity.compose.BackHandler(enabled = !busy) { home() }
            Page(top = { heading(stringResource(R.string.register_heading)) }) {
                Text(stringResource(R.string.platform_register_intro), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
                RegisterForm(existing, busy, registerNotice, onRegister)
                OutlinedButton(onClick = { home() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.platform_back))
                }
            }
        }
        page == REQUESTS && requests.isNotEmpty() -> {
            androidx.activity.compose.BackHandler(enabled = !busy) { home() }
            Page(top = { heading(stringResource(R.string.platform_requests_page)) }) {
                OrgRequestsSection(requests, existing, busy, requestNotice, onApprove, onDecline)
                OutlinedButton(onClick = { home() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.platform_back))
                }
            }
        }
        page == SIGN_IN -> {
            androidx.activity.compose.BackHandler(enabled = !busy) { home() }
            // Refusing unknown accounts: turned on only once every organisation's sign-in list is ready (its access
            // managers opened People with access once), so nobody using the app is locked out.
            val active = existing.filter { it.active }
            val ready = active.count { it.signInReady }
            Page(top = { heading(stringResource(R.string.platform_sign_in_heading)) }) {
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
                listNotice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
                OutlinedButton(onClick = { home() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.platform_back))
                }
            }
        }
        else -> {
            androidx.activity.compose.BackHandler(onBack = onBack)
            // Home: one line per tool, each saying what is there now.
            val active = existing.count { it.active }
            val rows = buildList {
                add(mv.mns.ngo.ui.ClassicRow.Line("intro", stringResource(R.string.platform_intro)))
                if (requests.isNotEmpty()) add(mv.mns.ngo.ui.ClassicRow.Item(REQUESTS,
                    pluralStringResource(R.plurals.platform_requests_waiting, requests.size, requests.size),
                    requests.joinToString(", ") { it.name }) { open(REQUESTS) })
                add(mv.mns.ngo.ui.ClassicRow.Item(ORGS, stringResource(R.string.registered_heading),
                    when (organisations) {
                        is PlatformList.Loaded -> pluralStringResource(R.plurals.platform_orgs_count, existing.size, existing.size, active)
                        is PlatformList.Problem -> stringResource(organisations.message)
                        PlatformList.Loading -> stringResource(R.string.working)
                    }) { open(ORGS) })
                add(mv.mns.ngo.ui.ClassicRow.Item(REGISTER, stringResource(R.string.register_heading),
                    stringResource(R.string.platform_register_detail)) { open(REGISTER) })
                add(mv.mns.ngo.ui.ClassicRow.Item(SIGN_IN, stringResource(R.string.platform_sign_in_heading),
                    when (refusing) {
                        true -> stringResource(R.string.platform_sign_in_detail_on)
                        false -> stringResource(R.string.platform_sign_in_detail_off)
                        null -> null
                    }) { open(SIGN_IN) })
                add(mv.mns.ngo.ui.ClassicRow.Item(ADMINS, stringResource(R.string.platform_admins_heading),
                    stringResource(R.string.platform_admins_detail)) { returnTo = ADMINS; onAdmins() })
                add(mv.mns.ngo.ui.ClassicRow.Item(HISTORY, stringResource(R.string.platform_history_heading),
                    stringResource(R.string.platform_history_detail)) { returnTo = HISTORY; onHistory() })
                add(mv.mns.ngo.ui.ClassicRow.Action("back", stringResource(R.string.back_to_organisations), onClick = onBack))
            }
            mv.mns.ngo.ui.ClassicPage(top = { heading(stringResource(R.string.platform_heading)) }, rows = rows,
                focusId = backFrom?.takeIf { it != FEATURES } ?: returnTo)
        }
    }

    // Pausing closes the organisation for all its members, so it is confirmed first.
    confirmPause?.let { o ->
        AlertDialog(
            onDismissRequest = { confirmPause = null },
            title = { Text(stringResource(R.string.pause_confirm_title, o.name)) },
            text = { Text(stringResource(R.string.pause_confirm_body)) },
            confirmButton = {
                TextButton(onClick = { confirmPause = null; onSetPaused(o, true) }) {
                    Text(stringResource(R.string.pause))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmPause = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

/** "Active. First owner: head@bvism.mv. Members, Activities, Finance." One organisation in a line. */
@Composable
private fun orgDetail(o: RegisteredOrganisation): String = listOfNotNull(
    stringResource(if (o.active) R.string.status_active else R.string.status_paused) + ".",
    o.firstOwner?.let { stringResource(R.string.first_owner_is, it) + "." },
    if (o.askedFor.isNotEmpty()) stringResource(R.string.platform_orgs_asked) else null
).joinToString(" ")

/** One organisation's page: who owns it, whether it is open, its features, and pausing or resuming it. */
@Composable
private fun OrganisationPage(org: RegisteredOrganisation, busy: Boolean, notice: Notice?, onPause: (RegisteredOrganisation) -> Unit,
                             onResume: (RegisteredOrganisation) -> Unit, onFeatures: (RegisteredOrganisation) -> Unit, onBack: () -> Unit,
                             focusId: String? = null) {
    val rows = buildList {
        when {
            busy -> add(mv.mns.ngo.ui.ClassicRow.Line("busy", stringResource(R.string.working), live = true))
            notice != null -> add(mv.mns.ngo.ui.ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(mv.mns.ngo.ui.ClassicRow.Line("status", stringResource(if (org.active) R.string.status_active else R.string.status_paused)))
        org.firstOwner?.let { add(mv.mns.ngo.ui.ClassicRow.Line("owner", stringResource(R.string.first_owner_is, it))) }
        add(mv.mns.ngo.ui.ClassicRow.Heading("h-features", stringResource(R.string.platform_org_features_heading)))
        add(mv.mns.ngo.ui.ClassicRow.Line("features", featureNames(org.features)))
        // What it asked for is said, so it is not missed.
        if (org.askedFor.isNotEmpty()) add(mv.mns.ngo.ui.ClassicRow.Line("asked", stringResource(R.string.platform_asked_for,
            org.askedFor.mapNotNull { mv.mns.ngo.data.Feature.byId(it) }.map { stringResource(it.title) }.joinToString(", ")).trim()))
        add(mv.mns.ngo.ui.ClassicRow.Action("features-open", stringResource(R.string.platform_org_features_change), enabled = !busy) { onFeatures(org) })
        add(mv.mns.ngo.ui.ClassicRow.Heading("h-open", stringResource(R.string.platform_org_open_heading)))
        if (org.active) add(mv.mns.ngo.ui.ClassicRow.Action("pause", stringResource(R.string.pause_named, org.name), mv.mns.ngo.ui.ClassicRow.DANGER,
            enabled = !busy) { onPause(org) })
        else add(mv.mns.ngo.ui.ClassicRow.Action("resume", stringResource(R.string.resume_named, org.name), enabled = !busy) { onResume(org) })
        add(mv.mns.ngo.ui.ClassicRow.Action("back", stringResource(R.string.platform_back_orgs), onClick = onBack))
    }
    mv.mns.ngo.ui.ClassicPage(top = {
        Text(org.name, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
    }, rows = rows, focusId = focusId)
}

private const val HOME = "home"
private const val ORGS = "orgs"
private const val REGISTER = "register"
private const val SIGN_IN = "sign-in"
private const val REQUESTS = "requests"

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

/** "Members, Activities": what the organisation has (before the platform chooses, the first ones; see [mv.mns.ngo.data.Feature.given]). */
@Composable
internal fun featureNames(features: List<String>?): String =
    mv.mns.ngo.data.Feature.given(features).mapNotNull { mv.mns.ngo.data.Feature.byId(it) }.map { stringResource(it.title) }.joinToString(", ")
        .ifEmpty { stringResource(R.string.platform_no_features) }

/** The features one organisation has, each a tick box; saving gives exactly those. */
@Composable
fun OrganisationFeaturesScreen(org: RegisteredOrganisation, busy: Boolean, notice: Notice?, onSave: (List<String>) -> Unit, onBack: () -> Unit) {
    var chosen by remember(org.id) { mutableStateOf(mv.mns.ngo.data.Feature.given(org.features)) }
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
