package mv.mns.ngo.ui.access

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.PeopleRole
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.PermissionArea
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.Section

/**
 * The open organisation's roles of people (volunteers, people it serves...), so every place that gives permissions
 * offers each role's own "See" and "Add and change" with the members' permissions. Provided where the organisation
 * is open; empty elsewhere.
 */
val LocalPeopleRoles = staticCompositionLocalOf<List<PeopleRole>> { emptyList() }

/** One role permission as a choice: its words, and the permission that includes it (seeing is included in changing). */
private data class RoleChoice(val id: String, val title: String, val description: String, val includedIn: String?)

/**
 * Each role's own permissions (seeing, adding and changing, and seeing sensitive details), for roles in use and for any
 * role whose permission is already given. Seeing is included in each of the other two.
 */
@Composable
private fun roleChoices(chosen: Collection<String>): List<RoleChoice> =
    LocalPeopleRoles.current.filter { r -> r.on || listOf(r.viewPermission, r.editPermission, r.sensitivePermission).any { it in chosen } }.flatMap { role ->
        listOf(
            RoleChoice(role.viewPermission, stringResource(R.string.perm_role_view_title, role.name),
                stringResource(R.string.perm_role_view_description, role.name),
                listOf(role.editPermission, role.sensitivePermission).firstOrNull { it in chosen }),
            RoleChoice(role.editPermission, stringResource(R.string.perm_role_edit_title, role.name),
                stringResource(R.string.perm_role_edit_description, role.name), null),
            RoleChoice(role.sensitivePermission, stringResource(R.string.perm_role_sensitive_title, role.name),
                stringResource(R.string.perm_role_sensitive_description, role.name), null)
        )
    }

/**
 * Permissions grouped by part of the app (Members, Activities, Meetings, Finance, People with
 * access, Organisation). Each group is one button saying how many are chosen ("Members: 2 of 5 chosen") that
 * opens its checkboxes, so the page stays short however many permissions the app gets.
 */
@Composable
fun PermissionChecks(
    chosen: List<String>,
    enabled: Boolean,
    /** Permissions that come from elsewhere (the person's position), with the reason said instead of the description. */
    locked: Map<String, String> = emptyMap(),
    /** When not null, only these can be chosen (a sub-group never reaches more than the group above); the others say [limitReason]. */
    limit: Collection<String>? = null,
    limitReason: String = "",
    /** More choices that belong in an area without being permissions (a position's usual meeting roles), shown at its end. */
    areaExtras: Map<PermissionArea, @Composable () -> Unit> = emptyMap(),
    /** Said after an area's count while it is closed, so what [areaExtras] holds is heard without opening it. */
    areaSummary: Map<PermissionArea, String> = emptyMap(),
    onChange: (List<String>) -> Unit
) {
    val roles = roleChoices(chosen)
    PermissionArea.entries.forEach { area ->
        val inArea = Permission.entries.filter { it.area == area }
        val areaRoles = if (area == PermissionArea.Members) roles else emptyList()
        var open by rememberSaveable(area.name) { mutableStateOf(false) }
        // What is chosen, with what each choice includes: those show ticked and fixed.
        val effective = Permission.withIncluded(chosen)
        val count = inArea.count { it.id in effective } + areaRoles.count { it.id in chosen || it.includedIn != null }
        val title = stringResource(area.title)
        val state = stringResource(if (open) R.string.perm_area_open else R.string.perm_area_closed)
        Section {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(role = Role.Button) { open = !open }
                    .semantics {
                        heading()
                        stateDescription = state
                        if (open) collapse { open = false; true } else expand { open = true; true }
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // A sign that it opens, turned over when open (reviewer, 2026-12-21: "clear visual expansion indicators");
                // for screen readers its state is said in words (stateDescription above).
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        val counted = stringResource(R.string.perm_area_count, count, inArea.size + areaRoles.size)
                        Text(areaSummary[area]?.takeIf { it.isNotBlank() }?.let { "$counted, $it" } ?: counted, style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_expand), contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 12.dp).size(28.dp).graphicsLayer { rotationZ = if (open) 180f else 0f })
                }
            }
            if (open) {
                inArea.forEach { permission ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val includedIn = Permission.includedIn(permission.id, chosen)
                    val reason = locked[permission.id]
                        ?: includedIn?.let { stringResource(R.string.perm_included_in, stringResource(it.title)) }
                        ?: limitReason.takeIf { limit != null && permission.id !in limit && permission.id !in effective }
                    CheckRow(stringResource(permission.title), reason ?: stringResource(permission.description),
                        permission.id in effective, enabled && reason == null) { on ->
                        onChange(if (on) chosen + permission.id else chosen - permission.id)
                    }
                }
                areaRoles.forEach { role ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val reason = locked[role.id]
                        ?: role.includedIn?.let { including -> roles.firstOrNull { it.id == including }?.let { stringResource(R.string.perm_included_in, it.title) } }
                        ?: limitReason.takeIf { limit != null && role.id !in limit && role.id !in chosen }
                    CheckRow(role.title, reason ?: role.description, role.id in chosen || role.includedIn != null, enabled && reason == null) { on ->
                        onChange(if (on) chosen + role.id else chosen - role.id)
                    }
                }
                areaExtras[area]?.let { extra ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    extra()
                }
            }
        }
    }
}
