package mv.mns.ngo.ui.access

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.R
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.PermissionArea
import mv.mns.ngo.data.Position
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/** People (not owners, access on) who can do [permission]. */
private fun holders(everyone: List<AccessEntry>, permission: Permission) =
    everyone.filter { it.active && !it.owner && permission.id in it.permissions }

/**
 * "Who can do what": every permission with how many people have it ("See member details: 3
 * people"). Each opens the people who have it, to check and change them from one place, instead
 * of opening every person. Owners can do everything and are named once at the top.
 */
@Composable
fun WhoCanScreen(everyone: List<AccessEntry>, returnTo: String?, onOpen: (Permission) -> Unit, onBack: () -> Unit) {
    val owners = everyone.filter { it.active && it.owner }.map { it.email }
    val openLabel = stringResource(R.string.org_open)
    val rows = buildList {
        add(ClassicRow.Line("owners", if (owners.isEmpty()) stringResource(R.string.who_can_no_owners)
            else stringResource(R.string.who_can_owners, owners.joinToString(", "))))
        PermissionArea.entries.forEach { area ->
            add(ClassicRow.Heading("h-" + area.name, stringResource(area.title)))
            Permission.entries.filter { it.area == area }.forEach { permission ->
                val count = holders(everyone, permission).size
                add(ClassicRow.Item(permission.id, stringResource(permission.title),
                    if (count == 0) stringResource(R.string.who_can_only_owners) else pluralStringResource(R.plurals.who_can_count, count, count),
                    openLabel) { onOpen(permission) })
            }
            // Each role's own permissions (given on a person's, position's or group's page), with how many have them.
            if (area == PermissionArea.Members) LocalPeopleRoles.current.filter { it.on }.forEach { role ->
                listOf(role.viewPermission to R.string.perm_role_view_title, role.editPermission to R.string.perm_role_edit_title,
                    role.sensitivePermission to R.string.perm_role_sensitive_title).forEach { (id, title) ->
                    val count = everyone.count { it.active && !it.owner && id in it.permissions }
                    add(ClassicRow.Line(id, stringResource(title, role.name) + ": " +
                        if (count == 0) stringResource(R.string.who_can_only_owners) else pluralStringResource(R.plurals.who_can_count, count, count)))
                }
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_people), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.who_can_heading)) }, rows = rows, focusId = returnTo)
}

/**
 * One permission and everyone with access, each a checkbox: ticked when they have it. Ticking or
 * unticking gives or takes it as a personal permission and saves at once. A permission that comes
 * with someone's position is changed in Positions, and nobody changes their own; those are said,
 * not changeable. People who may only see access get the same page without changing. Hundreds of
 * people may be listed, so it is Android's own list, with a search.
 */
@Composable
fun PermissionPeopleScreen(
    permission: Permission,
    everyone: List<AccessEntry>,
    positions: List<Position>,
    myEmail: String,
    canChange: Boolean,
    busy: Boolean,
    notice: Notice?,
    onChange: (AccessEntry) -> Unit,
    onBack: () -> Unit,
    /** Email -> member's name, so people are found and said by name. */
    members: Map<String, String> = emptyMap(),
    groups: List<Group> = emptyList()
) {
    var query by rememberSaveable { mutableStateOf("") }
    val people = everyone.filter { it.active && !it.owner }
        .filter { e -> query.isBlank() || e.email.contains(query.trim(), ignoreCase = true) || members[e.email]?.contains(query.trim(), ignoreCase = true) == true }
        // Those who have it first, so the page answers "who can" at a glance.
        .sortedWith(compareByDescending<AccessEntry> { permission.id in it.permissions }.thenBy { members[it.email] ?: it.email })
    val count = holders(everyone, permission).size
    val rows = buildList {
        add(ClassicRow.Line("about", stringResource(permission.description)))
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        if (everyone.none { it.active && !it.owner }) {
            add(ClassicRow.Line("nobody", stringResource(R.string.who_can_nobody_else)))
        } else {
            add(ClassicRow.Heading("h-count", pluralStringResource(R.plurals.who_can_count, count, count)))
            people.forEach { entry ->
                val position = positions.firstOrNull { it.id == entry.position }
                // What the database checks is the stored list; "from the position" only when they really have it.
                val fromPosition = position != null && permission.id in position.permissions && permission.id in entry.permissions
                val fromGroup = groups.firstOrNull { permission.id in it.permissionsOf(entry) }
                    ?.takeIf { permission.id in entry.permissions }
                // A higher permission they have includes this one: changed through that one.
                val includedIn = Permission.includedIn(permission.id, entry.permissions)
                val why = when {
                    entry.email == myEmail -> stringResource(R.string.access_this_is_you)
                    fromPosition -> stringResource(R.string.who_can_from_position, position!!.name)
                    fromGroup != null -> stringResource(R.string.who_can_from_group, fromGroup.name)
                    includedIn != null -> stringResource(R.string.perm_included_in, stringResource(includedIn.title))
                    permission.id in entry.permissions -> stringResource(R.string.who_can_personal)
                    else -> null
                }
                val name = members[entry.email]
                add(ClassicRow.Toggle(entry.email, name ?: entry.email, listOfNotNull(entry.email.takeIf { name != null }, why).joinToString(". ").ifEmpty { null },
                    permission.id in entry.permissions,
                    enabled = canChange && !busy && !fromPosition && fromGroup == null && includedIn == null && entry.email != myEmail) { on ->
                    val extras = entry.personal(positions, groups)
                    onChange(entry.withRoles(positions, groups, if (on) extras + permission.id else extras - permission.id))
                })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.who_can_back), enabled = !busy, onClick = onBack))
    }
    ClassicPage(top = {
        Heading(stringResource(permission.title))
        if (everyone.count { it.active && !it.owner } > 1) {
            TextInput(query, { query = it }, stringResource(R.string.access_search), kind = InputKind.Words)
        }
    }, rows = rows, findable = false)
}
