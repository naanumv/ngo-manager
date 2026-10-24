package mv.mns.ngo.ui.access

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.PermissionArea
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.readAsOne

/**
 * "Who can do what": every permission with the people who have it, so access can be checked at a
 * glance (for example after a position was removed and people kept its permissions). Owners can
 * do everything and are named once at the top; people whose access is off are left out.
 */
@Composable
fun WhoCanScreen(everyone: List<AccessEntry>, onBack: () -> Unit) {
    val active = everyone.filter { it.active }
    val owners = active.filter { it.owner }.map { it.email }
    Page(top = { Heading(stringResource(R.string.who_can_heading)) }) {
        Text(
            if (owners.isEmpty()) stringResource(R.string.who_can_no_owners)
            else stringResource(R.string.who_can_owners, owners.joinToString(", ")),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        PermissionArea.entries.forEach { area ->
            SectionTitle(stringResource(area.title))
            Section {
                Permission.entries.filter { it.area == area }.forEachIndexed { index, permission ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val title = stringResource(permission.title)
                    val people = active.filter { !it.owner && permission.id in it.permissions }.map { it.email }
                    val who = if (people.isEmpty()) stringResource(R.string.who_can_only_owners) else people.joinToString(", ")
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).readAsOne(title, who)
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        Text(who, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_people))
        }
    }
}
