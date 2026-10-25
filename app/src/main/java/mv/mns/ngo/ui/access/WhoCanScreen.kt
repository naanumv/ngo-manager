package mv.mns.ngo.ui.access

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.PermissionArea
import mv.mns.ngo.data.Position
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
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
    val returnFocus = remember { FocusRequester() }
    Page(top = { Heading(stringResource(R.string.who_can_heading)) }) {
        Text(
            if (owners.isEmpty()) stringResource(R.string.who_can_no_owners)
            else stringResource(R.string.who_can_owners, owners.joinToString(", ")),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        val openLabel = stringResource(R.string.org_open)
        PermissionArea.entries.forEach { area ->
            SectionTitle(stringResource(area.title))
            Section {
                Permission.entries.filter { it.area == area }.forEachIndexed { index, permission ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val count = holders(everyone, permission).size
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .then(if (permission.id == returnTo) Modifier.focusRequester(returnFocus) else Modifier)
                            .clickable(onClickLabel = openLabel, role = Role.Button) { onOpen(permission) }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(stringResource(permission.title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (count == 0) stringResource(R.string.who_can_only_owners) else pluralStringResource(R.plurals.who_can_count, count, count),
                            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_people))
        }
    }
    LaunchedEffect(returnTo) { if (returnTo != null) runCatching { returnFocus.requestFocus() } }
}

/**
 * One permission and everyone with access, each a checkbox: ticked when they have it. Ticking or
 * unticking gives or takes it as a personal permission and saves at once. A permission that comes
 * with someone's position is changed in Positions, and nobody changes their own; those are said,
 * not changeable. People who may only see access get the same page without changing.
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
    onBack: () -> Unit
) {
    val people = everyone.filter { it.active && !it.owner }
    Page(top = { Heading(stringResource(permission.title)) }) {
        Text(stringResource(permission.description), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        if (people.isEmpty()) {
            Text(stringResource(R.string.who_can_nobody_else), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        } else {
            SectionTitle(pluralStringResource(R.plurals.who_can_count, holders(everyone, permission).size, holders(everyone, permission).size))
            Section {
                people.forEachIndexed { index, entry -> key(entry.email) {
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val position = positions.firstOrNull { it.id == entry.position }
                    // What the database checks is the stored list; "from the position" only when they really have it.
                    val fromPosition = position != null && permission.id in position.permissions && permission.id in entry.permissions
                    // A higher permission they have includes this one: changed through that one.
                    val includedIn = Permission.includedIn(permission.id, entry.permissions)
                    val why = when {
                        entry.email == myEmail -> stringResource(R.string.access_this_is_you)
                        fromPosition -> stringResource(R.string.who_can_from_position, position!!.name)
                        includedIn != null -> stringResource(R.string.perm_included_in, stringResource(includedIn.title))
                        permission.id in entry.permissions -> stringResource(R.string.who_can_personal)
                        else -> null
                    }
                    CheckRow(entry.email, why, permission.id in entry.permissions,
                        enabled = canChange && !busy && !fromPosition && includedIn == null && entry.email != myEmail) { on ->
                        val extras = entry.personal(positions)
                        onChange(entry.withPosition(positions, if (on) extras + permission.id else extras - permission.id))
                    }
                    }
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.who_can_back))
        }
    }
}
