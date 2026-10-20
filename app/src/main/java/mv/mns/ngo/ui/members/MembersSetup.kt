package mv.mns.ngo.ui.members

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.RadioChoices
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput

/**
 * Setting up the members register: the form's fields and their order, and how the members list is
 * sorted. Each change is saved at once and said aloud. [focusField] is the field just changed or
 * moved, so focus stays with it.
 */
@Composable
fun MembersSetupScreen(
    form: MemberForm,
    busy: Boolean,
    notice: Notice?,
    focusField: String?,
    onField: (FormField?) -> Unit,
    onMove: (FormField, Int) -> Unit,
    onSortBy: (String) -> Unit,
    onBack: () -> Unit
) {
    Page {
        Heading(stringResource(R.string.setup_heading))
        Text(
            stringResource(R.string.setup_intro),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, modifier = Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(stringResource(notice.text), notice.isError, Modifier.padding(horizontal = 4.dp))
        }

        SectionTitle(stringResource(R.string.setup_form_heading))
        Text(
            stringResource(R.string.setup_name_always),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        FieldRows(form.inUse, busy, focusField, onField, onMove)
        Button(onClick = { onField(null) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.setup_add_field))
        }

        SectionTitle(stringResource(R.string.setup_list_heading))
        Text(
            if (form.listFields.isEmpty()) stringResource(R.string.setup_list_only_names)
            else stringResource(R.string.setup_list_shows, form.listFields.joinToString(", ") { it.label }),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Section {
            RadioChoices(
                label = stringResource(R.string.setup_sort_by),
                options = listOf(MemberForm.SORT_BY_NAME to stringResource(R.string.member_name)) +
                    form.listFields.map { it.id to it.label },
                selected = form.sortBy,
                enabled = !busy,
                onSelect = onSortBy
            )
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_members))
        }
    }
}

@Composable
private fun FieldRows(
    fields: List<FormField>,
    busy: Boolean,
    focusField: String?,
    onField: (FormField) -> Unit,
    onMove: (FormField, Int) -> Unit
) {
    val returnFocus = remember { FocusRequester() }
    val changeLabel = stringResource(R.string.access_change)
    Section {
        fields.forEachIndexed { index, field ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val about = fieldSummary(field)
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .then(if (field.id == focusField) Modifier.focusRequester(returnFocus) else Modifier)
                    .clickable(enabled = !busy, onClickLabel = changeLabel, role = Role.Button) { onField(field) }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(field.label, style = MaterialTheme.typography.titleMedium)
                Text(about, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Moving with buttons, not dragging, so it works the same with every screen reader.
            Row(horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                if (index > 0) {
                    val spoken = stringResource(R.string.setup_move_up_named, field.label)
                    TextButton(onClick = { onMove(field, -1) }, enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken }) {
                        Text(stringResource(R.string.setup_move_up))
                    }
                }
                if (index < fields.lastIndex) {
                    val spoken = stringResource(R.string.setup_move_down_named, field.label)
                    TextButton(onClick = { onMove(field, 1) }, enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken }) {
                        Text(stringResource(R.string.setup_move_down))
                    }
                }
            }
        }
    }
    LaunchedEffect(focusField, fields) {
        if (focusField != null && fields.any { it.id == focusField }) runCatching { returnFocus.requestFocus() }
    }
}

/** "Date, required, shown in the members list" */
@Composable
private fun fieldSummary(field: FormField): String = buildList {
    add(stringResource(field.type.title))
    if (field.required) add(stringResource(R.string.setup_summary_required))
    add(stringResource(if (field.inList) R.string.setup_summary_in_list else R.string.setup_summary_private))
}.joinToString(", ")

/**
 * Adding a field ([existing] null) or changing one. The kind of answer is chosen once: changing it
 * later would make answers already recorded meaningless. A field no longer needed is retired,
 * never deleted, so recorded answers are kept.
 */
@Composable
fun FieldEditScreen(
    existing: FormField?,
    canMoveAnswers: Boolean,
    busy: Boolean,
    notice: Notice?,
    onSave: (FormField) -> Unit,
    onCancel: () -> Unit
) {
    var label by rememberSaveable { mutableStateOf(existing?.label.orEmpty()) }
    var type by rememberSaveable { mutableStateOf(existing?.type?.id ?: FieldType.Text.id) }
    var choices by rememberSaveable { mutableStateOf(existing?.choices?.joinToString(", ").orEmpty()) }
    var required by rememberSaveable { mutableStateOf(existing?.required ?: false) }
    var inList by rememberSaveable { mutableStateOf(existing?.inList ?: false) }
    var retired by rememberSaveable { mutableStateOf(existing?.retired ?: false) }
    var labelError by remember { mutableStateOf<Int?>(null) }
    var choicesError by remember { mutableStateOf<Int?>(null) }
    val labelFocus = remember { InputFocus() }
    val choicesFocus = remember { InputFocus() }
    val isChoice = type == FieldType.Choice.id

    fun save() {
        val choiceList = choices.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        labelError = if (label.isBlank()) R.string.error_field_label_missing else null
        choicesError = if (isChoice && choiceList.size < 2) R.string.error_field_choices else null
        when {
            labelError != null -> labelFocus.request()
            choicesError != null -> choicesFocus.request()
            else -> onSave(
                FormField(
                    id = existing?.id ?: FormField.newId(),
                    label = label.trim(),
                    type = FieldType.byId(type),
                    required = required,
                    // A retired field's answers go back to the private part, out of the list.
                    inList = inList && !retired,
                    choices = if (isChoice) choiceList else emptyList(),
                    retired = retired
                )
            )
        }
    }

    Page {
        Heading(if (existing == null) stringResource(R.string.setup_add_field) else existing.label)
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(label, { label = it; labelError = null }, stringResource(R.string.field_label),
                    error = labelError?.let { stringResource(it) }, help = stringResource(R.string.field_label_help),
                    enabled = !busy, focus = labelFocus)
            }
        }
        Section {
            if (existing == null) {
                RadioChoices(
                    label = stringResource(R.string.field_type_heading),
                    options = FieldType.entries.map { it.id to stringResource(it.title) },
                    selected = type,
                    enabled = !busy
                ) { type = it }
            } else {
                val typeName = stringResource(existing.type.title)
                Text(
                    stringResource(R.string.field_type_fixed, typeName),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                )
            }
        }
        if (isChoice) {
            Section {
                Column(Modifier.padding(16.dp)) {
                    TextInput(choices, { choices = it; choicesError = null }, stringResource(R.string.field_choices),
                        error = choicesError?.let { stringResource(it) }, help = stringResource(R.string.field_choices_help),
                        enabled = !busy, focus = choicesFocus)
                }
            }
        }
        Section {
            CheckRow(stringResource(R.string.field_required_title), stringResource(R.string.field_required_description),
                required, !busy) { required = it }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CheckRow(
                stringResource(R.string.field_in_list_title),
                stringResource(if (canMoveAnswers) R.string.field_in_list_description else R.string.field_in_list_needs_edit),
                inList,
                enabled = !busy && canMoveAnswers
            ) { inList = it }
            if (existing != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(stringResource(R.string.field_retire_title), stringResource(R.string.field_retire_description),
                    retired, !busy) { retired = it }
            }
        }
        Button(onClick = { save() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (existing == null) R.string.access_add_button else R.string.access_save_button))
        }
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false)
            notice != null -> StatusText(stringResource(notice.text), notice.isError)
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
}
