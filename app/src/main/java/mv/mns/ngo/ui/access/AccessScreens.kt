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
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.AccessInput
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Position
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.MultiDropDownChoice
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
    members: Map<String, String> = emptyMap(),
    /** Opens the organisation's groups (committees, teams). */
    onGroups: (() -> Unit)? = null,
    groups: List<Group> = emptyList()
) {
    var query by rememberSaveable { mutableStateOf("") }
    val changeLabel = stringResource(R.string.access_change)
    val loaded = state as? AccessList.Loaded
    // Searched by email, or by the member's name the email belongs to.
    val found = loaded?.list.orEmpty().filter { e ->
        query.isBlank() || e.email.contains(query.trim(), ignoreCase = true) || members[e.email]?.contains(query.trim(), ignoreCase = true) == true
    }
    // Hundreds of members may have access: grouped so office holders and those who can do more
    // are found first, and people whose access is off last.
    val sections = listOf(
        R.string.access_group_owners to found.filter { it.active && it.owner },
        R.string.access_group_positions to found.filter { it.active && !it.owner && it.position != null },
        R.string.access_group_permissions to found.filter { it.active && !it.owner && it.position == null && it.permissions.isNotEmpty() },
        R.string.access_group_members to found.filter { it.active && !it.owner && it.position == null && it.permissions.isEmpty() },
        R.string.access_group_off to found.filter { !it.active }
    )
    @Composable
    fun row(entry: AccessEntry): ClassicRow {
        val isMe = entry.email == myEmail
        val name = members[entry.email]
        val detail = buildList {
            if (name != null) add(entry.email)
            positions.firstOrNull { it.id == entry.position }?.let { add(it.name) }
            groups.filter { it.id in entry.groups }.takeIf { it.isNotEmpty() }?.let { add(stringResource(R.string.access_in_groups, it.joinToString(", ") { g -> g.name })) }
            add(accessSummary(entry))
            if (isMe) add(stringResource(R.string.access_this_is_you))
        }.joinToString(". ")
        // Rows open only for people who may change access, and never one's own.
        val open = if (isMe || onAdd == null) null else ({ onOpen(entry) })
        return ClassicRow.Item(entry.email, name ?: entry.email, detail, changeLabel, open)
    }
    val rows = buildList {
        add(ClassicRow.Line("intro", stringResource(if (onAdd != null) R.string.access_intro else R.string.access_intro_view, orgName)))
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        // Tools come before the list, so they are found without going through every row.
        if (onWhoCan != null) add(ClassicRow.Action("whocan", stringResource(R.string.who_can_heading), onClick = onWhoCan))
        if (onPositions != null) add(ClassicRow.Action("positions", stringResource(R.string.positions_heading), onClick = onPositions))
        if (onGroups != null) add(ClassicRow.Action("groups", stringResource(R.string.groups_heading), onClick = onGroups))
        when (state) {
            AccessList.Loading -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true))
            is AccessList.Problem -> {
                add(ClassicRow.Line("problem", stringResource(state.message), error = true, live = true))
                add(ClassicRow.Action("retry", stringResource(R.string.check_again), ClassicRow.FILLED, onClick = onReload))
            }
            is AccessList.Loaded -> {
                if (query.isNotBlank()) add(ClassicRow.Line("found",
                    if (found.isEmpty()) stringResource(R.string.members_no_match) else stringResource(R.string.members_found, found.size), live = true))
                sections.forEach { (title, people) ->
                    if (people.isNotEmpty()) {
                        add(ClassicRow.Heading("h-$title", stringResource(R.string.access_group_count, stringResource(title), people.size)))
                        people.forEach { add(row(it)) }
                    }
                }
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack))
    }
    ClassicPage(top = {
        Heading(stringResource(R.string.access_heading))
        if (onAdd != null) {
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.access_add))
            }
        }
        if (loaded != null && loaded.list.size > 1) {
            TextInput(query, { query = it }, stringResource(R.string.access_search), kind = InputKind.Words)
        }
    }, rows = rows, focusId = returnTo)
}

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
    backText: String? = null,
    groups: List<Group> = emptyList()
) {
    var position by rememberSaveable { mutableStateOf(existing?.position.orEmpty()) }
    // Said once a position has ticked its permissions, so nobody is surprised by the change.
    var positionApplied by remember { mutableStateOf<String?>(null) }
    var email by rememberSaveable { mutableStateOf(existing?.email ?: startEmail) }
    var emailError by remember { mutableStateOf<Int?>(null) }
    var owner by rememberSaveable { mutableStateOf(existing?.owner ?: false) }
    var active by rememberSaveable { mutableStateOf(existing?.active ?: true) }
    // Only the permissions given personally are chosen here; the position's come with it.
    var extras by rememberSaveable { mutableStateOf(existing?.personal(positions, groups).orEmpty()) }
    var inGroups by rememberSaveable { mutableStateOf(existing?.groups.orEmpty()) }
    val fromPosition = positions.firstOrNull { it.id == position }
    val fromGroups = groups.filter { it.id in inGroups }
    // Each permission the position or a group gives, with where it comes from (said on its tick box).
    val given = linkedMapOf<String, String>()
    fromPosition?.let { p -> val why = stringResource(R.string.access_from_position, p.name); p.permissions.forEach { given.getOrPut(it) { why } } }
    fromGroups.forEach { g -> val why = stringResource(R.string.access_from_group, g.name); g.permissions.forEach { given.getOrPut(it) { why } } }
    val chosen = (given.keys + extras).distinct()
    val emailFocus = remember { InputFocus() }
    // Someone who is not an owner may look at an owner's entry but not change it (the rules agree).
    val locked = existing?.owner == true && !iAmOwner

    fun save() {
        if (existing == null) {
            emailError = AccessInput.emailProblem(email, everyone)
            if (emailError != null) { emailFocus.request(); return }
        }
        onSave(AccessEntry(email = existing?.email ?: AccessInput.cleanEmail(email), active = active, owner = owner,
            permissions = emptyList(), position = position.ifEmpty { null }, groups = inGroups).withRoles(positions, groups, extras))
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
            if (groups.isNotEmpty()) {
                Section {
                    MultiDropDownChoice(
                        label = stringResource(R.string.access_groups),
                        options = groups.map { it.id to it.name },
                        selected = inGroups.toSet(),
                        enabled = !busy
                    ) { picked ->
                        inGroups = groups.map { it.id }.filter { it in picked }
                        // What the groups now give is no longer needed as a personal extra.
                        extras = extras - groups.filter { it.id in picked }.flatMap { it.permissions }.toSet()
                    }
                }
            }
            if (!owner) {
                SectionTitle(stringResource(R.string.access_permissions_heading))
                PermissionChecks(chosen, enabled = !busy, locked = given) { now ->
                    extras = now - given.keys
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
