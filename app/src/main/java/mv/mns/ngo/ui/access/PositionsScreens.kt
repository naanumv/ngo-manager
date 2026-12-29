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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.PermissionArea
import mv.mns.ngo.data.Position
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/**
 * The organisation's positions, each a button with its permissions and how many people hold it.
 * [returnTo] is the position just changed, so focus goes back to it.
 */
@Composable
fun PositionsScreen(
    positions: List<Position>,
    peopleIn: (Position) -> Int,
    busy: Boolean,
    notice: Notice?,
    returnTo: String?,
    onAdd: () -> Unit,
    onOpen: (Position) -> Unit,
    onBack: () -> Unit
) {
    val returnFocus = remember { FocusRequester() }
    Page(top = {
        Heading(stringResource(R.string.positions_heading))
        Button(onClick = onAdd, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.positions_add))
        }
    }) {
        Text(stringResource(R.string.positions_intro), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        if (positions.isEmpty()) {
            Text(stringResource(R.string.positions_none), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        } else {
            SectionTitle(stringResource(R.string.positions_list_heading, positions.size))
            val changeLabel = stringResource(R.string.access_change)
            Section {
                positions.forEachIndexed { index, position -> key(position.id) {
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val names = position.permissions.mapNotNull { Permission.byId(it) }.map { stringResource(it.title) }
                    val detail = listOf(
                        if (names.isEmpty()) stringResource(R.string.access_no_permissions) else stringResource(R.string.access_can, names.joinToString(", ")),
                        pluralStringResource(R.plurals.positions_people, peopleIn(position), peopleIn(position))
                    ).joinToString(". ")
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .then(if (position.id == returnTo) Modifier.focusRequester(returnFocus) else Modifier)
                            .clickable(enabled = !busy, onClickLabel = changeLabel, role = Role.Button) { onOpen(position) }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(position.name, style = MaterialTheme.typography.titleMedium)
                        Text(detail, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    }
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_people))
        }
    }
    LaunchedEffect(returnTo, positions) {
        if (returnTo != null && positions.any { it.id == returnTo }) runCatching { returnFocus.requestFocus() }
    }
}

/**
 * Adding a position ([existing] null) or changing one: its name and the permissions people in it
 * usually need. Saving updates the people in it at once (their personal extras stay). Removing a
 * position keeps everyone's permissions as they are, as personal ones.
 */
@Composable
fun PositionEditScreen(
    existing: Position?,
    others: List<Position>,
    peopleInIt: Int,
    busy: Boolean,
    notice: Notice?,
    onSave: (Position) -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit,
    /** The position as stored now (live), so what saving changes is said against it (reviewer, 2026-12-21). */
    stored: Position? = existing,
    /** For the position as it would be saved: each person in it whose access would change, and how. */
    changesFor: (Position) -> List<Pair<String, mv.mns.ngo.data.PermissionChange.Counts>> = { emptyList() }
) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var chosen by rememberSaveable { mutableStateOf(existing?.permissions.orEmpty()) }
    var chairs by rememberSaveable { mutableStateOf(existing?.chairsMeetings ?: false) }
    var plans by rememberSaveable { mutableStateOf(existing?.plansMeetings ?: false) }
    var names by remember { mutableStateOf(existing?.names.orEmpty()) }
    var confirmingRemove by rememberSaveable { mutableStateOf(false) }
    var nameError by remember { mutableStateOf<Int?>(null) }
    val nameFocus = remember { InputFocus() }

    fun save() {
        nameError = when {
            name.isBlank() -> R.string.error_position_name
            others.any { it.name.trim().equals(name.trim(), ignoreCase = true) } -> R.string.error_position_exists
            else -> null
        }
        if (nameError != null) nameFocus.request()
        // Spaces tidied ("Hingaa  secretary" typed with two), so the name reads cleanly in letters and reports.
        else onSave(Position(existing?.id ?: Position.newId(), name.trim().replace(Regex("\\s+"), " "), Permission.withIncluded(chosen), chairs, plans, names))
    }

    val atTop = notice?.text in SAID_AT_TOP
    Page {
        Heading(existing?.name ?: stringResource(R.string.positions_add))
        // Someone else's change, said first (as on a person's page).
        if (atTop && !busy) StatusText(notice!!.spoken(), notice.isError)
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(name, { name = it; nameError = null }, stringResource(R.string.position_name),
                    error = nameError?.let { stringResource(it) }, help = stringResource(R.string.position_name_help),
                    enabled = !busy, focus = nameFocus)
                mv.mns.ngo.ui.OtherNamesInput(names, { names = it }, enabled = !busy)
            }
        }
        SectionTitle(stringResource(R.string.position_permissions_heading))
        // The usual meeting roles sit in the Meetings group, beside the meeting permissions they go with.
        // They give no access: they only fill in a group's set-up when the position is added to it.
        val roles = listOfNotNull(
            stringResource(R.string.position_chairs).takeIf { chairs },
            stringResource(R.string.position_plans).takeIf { plans }
        ).joinToString(", ").replaceFirstChar { it.lowercase() }
        PermissionChecks(chosen, enabled = !busy,
            areaExtras = mapOf(PermissionArea.Meetings to {
                CheckRow(stringResource(R.string.position_chairs), null, chairs, !busy) { chairs = it }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(stringResource(R.string.position_plans), null, plans, !busy) { plans = it }
                Text(stringResource(R.string.position_meetings_help), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            }),
            areaSummary = mapOf(PermissionArea.Meetings to roles)
        ) { chosen = it }
        // Before saving, what saving changes in this position (redesign stage 4).
        if (existing != null) changeWords(mv.mns.ngo.data.PermissionChange.of((stored ?: existing).permissions, chosen))?.let {
            StatusText(it, isError = false, Modifier.padding(horizontal = 4.dp))
        }
        if (existing != null && peopleInIt > 0) {
            // Said plainly: saving changes what these people can do, straight away.
            Text(pluralStringResource(R.plurals.position_reaches, peopleInIt, peopleInIt), style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 4.dp))
            // What each of them would really gain or lose, counting what they have from elsewhere.
            if (Permission.withIncluded(chosen).toSet() != Permission.withIncluded((stored ?: existing).permissions).toSet()) {
                val people = changesFor(existing.copy(permissions = Permission.withIncluded(chosen)))
                val res = androidx.compose.ui.platform.LocalContext.current.resources
                val words = if (people.isEmpty()) stringResource(R.string.access_people_no_change)
                    else people.joinToString(" ") { (email, c) -> listOfNotNull(
                        res.getQuantityString(R.plurals.access_person_gains, c.given, email, c.given).takeIf { c.given > 0 },
                        res.getQuantityString(R.plurals.access_person_loses, c.taken, email, c.taken).takeIf { c.taken > 0 }).joinToString(" ") }
                StatusText(words, isError = false, Modifier.padding(horizontal = 4.dp), live = false)
            }
        }
        Button(onClick = { save() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (existing == null) R.string.access_add_button else R.string.access_save_button))
        }
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false)
            notice != null && !atTop -> StatusText(notice.spoken(), notice.isError)
        }
        if (existing != null) {
            if (!confirmingRemove) {
                OutlinedButton(onClick = { confirmingRemove = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.position_remove))
                }
            } else {
                StatusText(stringResource(R.string.position_remove_confirm, existing.name), isError = true, Modifier.padding(horizontal = 4.dp))
                Button(onClick = { confirmingRemove = false; onRemove() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.position_remove_yes))
                }
                OutlinedButton(onClick = { confirmingRemove = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.position_remove_no))
                }
            }
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_positions))
        }
    }
}
