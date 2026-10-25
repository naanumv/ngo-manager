package mv.mns.ngo.ui.access

import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.AccessInput
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Position
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.spoken
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.readAsOne

/** The people with access, as loaded from the server. */
sealed interface AccessList {
    data object Loading : AccessList
    data class Loaded(val list: List<AccessEntry>) : AccessList
    data class Problem(val message: Int) : AccessList
}

/**
 * Everyone who may use the app in this organisation, and a way to add someone. Each person is a
 * button that opens their access; the signed-in person's own row is not, because nobody changes
 * their own access. [returnTo] is the email just edited, so focus goes back to that row.
 */
@Composable
fun AccessListScreen(
    orgName: String,
    myEmail: String,
    state: AccessList,
    notice: Notice?,
    returnTo: String?,
    /** Adding and changing people; null for people who may only see the list. */
    onAdd: (() -> Unit)?,
    onOpen: (AccessEntry) -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit,
    positions: List<Position> = emptyList(),
    /** Opens "Who can do what". */
    onWhoCan: (() -> Unit)? = null,
    /** Opens the organisation's positions; only for people who may manage the organisation. */
    onPositions: (() -> Unit)? = null,
    /** Who is also a member (email -> member's name); empty for people who may not see members. */
    members: Map<String, String> = emptyMap()
) {
    Page(top = {
        Heading(stringResource(R.string.access_heading))
        if (onAdd != null) {
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.access_add))
            }
        }
    }) {
        Text(
            stringResource(if (onAdd != null) R.string.access_intro else R.string.access_intro_view, orgName),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        if (notice != null) StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))

        // Tools come before the list, so they are found without going through every row.
        if (onWhoCan != null) {
            OutlinedButton(onClick = onWhoCan, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.who_can_heading))
            }
        }
        if (onPositions != null) {
            OutlinedButton(onClick = onPositions, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.positions_heading))
            }
        }
        SectionTitle(stringResource(R.string.access_everyone))
        when (state) {
            AccessList.Loading -> StatusText(stringResource(R.string.working), isError = false)
            is AccessList.Problem -> Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatusText(stringResource(state.message), isError = true)
                    Button(onClick = onReload, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.check_again))
                    }
                }
            }
            is AccessList.Loaded -> PeopleRows(state.list, myEmail, returnTo, positions, if (onAdd != null) onOpen else null, members)
        }

        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_home))
        }
    }
}

@Composable
private fun PeopleRows(
    list: List<AccessEntry>, myEmail: String, returnTo: String?, positions: List<Position>, onOpen: ((AccessEntry) -> Unit)?,
    members: Map<String, String>
) {
    val returnFocus = remember { FocusRequester() }
    Section {
        list.forEachIndexed { index, entry -> key(entry.email) {
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val isMe = entry.email == myEmail
            val detail = buildList {
                positions.firstOrNull { it.id == entry.position }?.let { add(it.name) }
                add(accessSummary(entry))
                members[entry.email]?.let { add(stringResource(R.string.access_member_named, it)) }
                if (isMe) add(stringResource(R.string.access_this_is_you))
            }.joinToString(". ")
            val changeLabel = stringResource(R.string.access_change)
            // One item for every screen reader: "aminath@bvism.mv. Can: See member records".
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .then(if (entry.email == returnTo) Modifier.focusRequester(returnFocus) else Modifier)
                    .then(
                        // Rows open only for people who may change access; others read each row as one line.
                        if (isMe || onOpen == null) Modifier.readAsOne(entry.email, detail)
                        else Modifier.clickable(onClickLabel = changeLabel, role = Role.Button) { onOpen(entry) }
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(entry.email, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            }
        }
    }
    LaunchedEffect(returnTo, list) {
        if (returnTo != null && list.any { it.email == returnTo && it.email != myEmail }) {
            runCatching { returnFocus.requestFocus() }
        }
    }
}

/** "Owner", "Access off", "Can: …" or "Can sign in, no extra permissions". */
@Composable
internal fun accessSummary(entry: AccessEntry): String {
    if (!entry.active) return stringResource(R.string.access_off)
    if (entry.owner) return stringResource(R.string.role_owner)
    val names = entry.permissions.mapNotNull { Permission.byId(it) }.map { stringResource(it.title) }
    return if (names.isEmpty()) stringResource(R.string.access_no_permissions)
    else stringResource(R.string.access_can, names.joinToString(", "))
}

/**
 * Adding a person ([existing] is null) or changing someone's access. Only owners can make someone
 * an owner or change an owner. Owners can do everything, so the permission list is hidden for them.
 */
@Composable
fun AccessEditScreen(
    existing: AccessEntry?,
    everyone: List<AccessEntry>,
    iAmOwner: Boolean,
    busy: Boolean,
    notice: Notice?,
    onSave: (AccessEntry) -> Unit,
    onCancel: () -> Unit,
    positions: List<Position> = emptyList(),
    /** A new entry's email already filled in (Give app access, from a member's page). */
    startEmail: String = "",
    /** The member this email belongs to, if any, and a way to open their record. */
    memberName: String? = null,
    onOpenMember: (() -> Unit)? = null,
    /** What Back says when this was opened from a member's page. */
    backText: String? = null
) {
    var position by rememberSaveable { mutableStateOf(existing?.position.orEmpty()) }
    // Said once a position has ticked its permissions, so nobody is surprised by the change.
    var positionApplied by remember { mutableStateOf<String?>(null) }
    var email by rememberSaveable { mutableStateOf(existing?.email ?: startEmail) }
    var emailError by remember { mutableStateOf<Int?>(null) }
    var owner by rememberSaveable { mutableStateOf(existing?.owner ?: false) }
    var active by rememberSaveable { mutableStateOf(existing?.active ?: true) }
    // Only the permissions given personally are chosen here; the position's come with it.
    var extras by rememberSaveable { mutableStateOf(existing?.personal(positions).orEmpty()) }
    val fromPosition = positions.firstOrNull { it.id == position }
    val chosen = (fromPosition?.permissions.orEmpty() + extras).distinct()
    val emailFocus = remember { InputFocus() }
    // Someone who is not an owner may look at an owner's entry but not change it (the rules agree).
    val locked = existing?.owner == true && !iAmOwner

    fun save() {
        if (existing == null) {
            emailError = AccessInput.emailProblem(email, everyone)
            if (emailError != null) { emailFocus.request(); return }
        }
        onSave(AccessEntry(email = existing?.email ?: AccessInput.cleanEmail(email), active = active, owner = owner,
            permissions = emptyList(), position = position.ifEmpty { null }).withPosition(positions, extras))
    }

    Page {
        Heading(
            if (existing == null) stringResource(R.string.access_add)
            else stringResource(R.string.access_change_for, existing.email)
        )
        if (memberName != null) {
            if (onOpenMember != null) {
                OutlinedButton(onClick = onOpenMember, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.access_open_member, memberName))
                }
            } else {
                Text(stringResource(R.string.access_member_named, memberName), style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 4.dp))
            }
        }
        if (existing == null) {
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextInput(
                        value = email,
                        onValueChange = { email = it; emailError = null },
                        label = stringResource(R.string.access_email_label),
                        kind = InputKind.Email,
                        error = emailError?.let { stringResource(it) },
                        help = stringResource(R.string.access_email_help),
                        enabled = !busy,
                        focus = emailFocus
                    )
                }
            }
        }

        if (locked) {
            Text(
                stringResource(R.string.access_owner_locked),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        } else {
            if (existing != null) {
                SectionTitle(stringResource(R.string.access_status_heading))
                Section {
                    CheckRow(
                        title = stringResource(R.string.access_active_title),
                        description = stringResource(R.string.access_active_description),
                        checked = active,
                        enabled = !busy
                    ) { active = it }
                }
            }
            if (iAmOwner) {
                SectionTitle(stringResource(R.string.access_owner_heading))
                Section {
                    CheckRow(
                        title = stringResource(R.string.access_owner_title),
                        description = stringResource(R.string.access_owner_description),
                        checked = owner,
                        enabled = !busy
                    ) { owner = it }
                }
            }
            if (positions.isNotEmpty()) {
                Section {
                    DropDownChoice(
                        label = stringResource(R.string.access_position_heading),
                        options = listOf("" to stringResource(R.string.access_no_position)) + positions.map { it.id to it.name },
                        selected = position,
                        enabled = !busy
                    ) { id ->
                        position = id
                        // What the new position already gives is no longer needed as a personal extra.
                        positions.firstOrNull { it.id == id }?.let { p -> extras = extras - p.permissions.toSet(); positionApplied = p.name }
                    }
                }
                if (positionApplied != null && !owner) {
                    StatusText(stringResource(R.string.access_position_applied, positionApplied.orEmpty()), isError = false,
                        Modifier.padding(horizontal = 4.dp))
                }
            }
            if (!owner) {
                SectionTitle(stringResource(R.string.access_permissions_heading))
                val reason = fromPosition?.let { stringResource(R.string.access_from_position, it.name) }
                PermissionChecks(chosen, enabled = !busy,
                    locked = fromPosition?.permissions.orEmpty().associateWith { reason.orEmpty() }) { now ->
                    extras = now - fromPosition?.permissions.orEmpty().toSet()
                }
            }
            Button(onClick = { save() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(if (existing == null) R.string.access_add_button else R.string.access_save_button))
            }
        }
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false)
            notice != null -> StatusText(notice.spoken(), notice.isError)
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(backText ?: stringResource(R.string.back_to_people))
        }
    }
}

@Composable
internal fun Heading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() }
    )
}
