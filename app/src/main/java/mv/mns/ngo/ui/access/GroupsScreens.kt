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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Permission
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/** "Executive committee: 7 people. Can: ..." for the list of groups. */
@Composable
private fun groupDetail(group: Group, people: Int): String {
    val names = group.permissions.mapNotNull { Permission.byId(it) }.map { stringResource(it.title) }
    return listOfNotNull(
        group.description.ifBlank { null },
        pluralStringResource(R.plurals.groups_people, people, people),
        if (names.isEmpty()) stringResource(R.string.groups_no_permissions) else stringResource(R.string.access_can, names.joinToString(", "))
    ).joinToString(". ")
}

/**
 * The organisation's groups (committees, teams), each with what it is for, how many people are in
 * it and what it can do. [returnTo] is the group just changed, so focus goes back to it.
 */
@Composable
fun GroupsScreen(
    groups: List<Group>,
    peopleIn: (Group) -> Int,
    canChange: Boolean,
    busy: Boolean,
    notice: Notice?,
    returnTo: String?,
    onAdd: () -> Unit,
    onOpen: (Group) -> Unit,
    onBack: () -> Unit
) {
    val returnFocus = remember { FocusRequester() }
    Page(top = {
        Heading(stringResource(R.string.groups_heading))
        if (canChange) {
            Button(onClick = onAdd, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.groups_add))
            }
        }
    }) {
        Text(stringResource(R.string.groups_intro), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        if (groups.isEmpty()) {
            Text(stringResource(R.string.groups_none), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        } else {
            SectionTitle(pluralStringResource(R.plurals.groups_count, groups.size, groups.size))
            val openLabel = stringResource(if (canChange) R.string.access_change else R.string.org_open)
            Section {
                groups.forEachIndexed { index, group -> key(group.id) {
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .then(if (group.id == returnTo) Modifier.focusRequester(returnFocus) else Modifier)
                            .clickable(enabled = !busy, onClickLabel = openLabel, role = Role.Button) { onOpen(group) }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(group.name, style = MaterialTheme.typography.titleMedium)
                        Text(groupDetail(group, peopleIn(group)), style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_people))
        }
    }
    LaunchedEffect(returnTo, groups) {
        if (returnTo != null && groups.any { it.id == returnTo }) runCatching { returnFocus.requestFocus() }
    }
}

/**
 * Adding a group ([existing] null) or changing one: its name, what it is for, who is in it and
 * what it can do. Saving reaches everyone in it at once; their own extras stay. Removing a group
 * keeps what its people could do, as their own permissions. [people] are those who may be put in
 * a group (everyone with access except the person saving, who cannot change their own access).
 * Without [canChange] (only seeing access), the page shows the group and changes nothing.
 */
@Composable
fun GroupEditScreen(
    existing: Group?,
    others: List<Group>,
    members: Set<String>,
    people: List<Pair<String, String>>,
    canChange: Boolean,
    busy: Boolean,
    notice: Notice?,
    onSave: (Group, Set<String>) -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(existing?.description.orEmpty()) }
    var chosen by rememberSaveable { mutableStateOf(existing?.permissions.orEmpty()) }
    var inIt by rememberSaveable { mutableStateOf(members.toList()) }
    var confirmingRemove by rememberSaveable { mutableStateOf(false) }
    var nameError by remember { mutableStateOf<Int?>(null) }
    val nameFocus = remember { InputFocus() }

    fun save() {
        nameError = when {
            name.isBlank() -> R.string.error_group_name
            others.any { it.name.trim().equals(name.trim(), ignoreCase = true) } -> R.string.error_group_exists
            else -> null
        }
        if (nameError != null) nameFocus.request()
        else onSave(Group(existing?.id ?: Group.newId(), name.trim(), description.trim(), Permission.withIncluded(chosen)), inIt.toSet())
    }

    Page {
        Heading(existing?.name ?: stringResource(R.string.groups_add))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(name, { name = it; nameError = null }, stringResource(R.string.group_name),
                    error = nameError?.let { stringResource(it) }, help = stringResource(R.string.group_name_help),
                    enabled = !busy && canChange, focus = nameFocus)
                TextInput(description, { description = it }, stringResource(R.string.group_description),
                    kind = InputKind.Lines, help = stringResource(R.string.group_description_help), enabled = !busy && canChange)
            }
        }
        SectionTitle(stringResource(R.string.group_people_heading))
        Section {
            if (people.isEmpty()) {
                Text(stringResource(R.string.group_people_none), style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(16.dp))
            } else {
                MultiDropDownChoice(stringResource(R.string.group_people), people, inIt.toSet(), enabled = !busy && canChange) { picked ->
                    inIt = people.map { it.first }.filter { it in picked }
                }
            }
        }
        SectionTitle(stringResource(R.string.group_permissions_heading))
        PermissionChecks(chosen, enabled = !busy && canChange) { chosen = it }
        if (canChange) {
            Button(onClick = { save() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(if (existing == null) R.string.access_add_button else R.string.access_save_button))
            }
        }
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false)
            notice != null -> StatusText(notice.spoken(), notice.isError)
        }
        if (existing != null && canChange) {
            if (!confirmingRemove) {
                OutlinedButton(onClick = { confirmingRemove = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.group_remove))
                }
            } else {
                StatusText(stringResource(R.string.group_remove_confirm, existing.name), isError = true, Modifier.padding(horizontal = 4.dp))
                Button(onClick = { confirmingRemove = false; onRemove() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.group_remove_yes))
                }
                OutlinedButton(onClick = { confirmingRemove = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.position_remove_no))
                }
            }
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_groups))
        }
    }
}

/** A person as a group's list says them: their member name and email, or the email alone. */
internal fun personWords(entry: AccessEntry, members: Map<String, String>): String =
    members[entry.email]?.let { "$it, ${entry.email}" } ?: entry.email
