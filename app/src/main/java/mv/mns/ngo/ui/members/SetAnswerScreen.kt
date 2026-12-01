package mv.mns.ngo.ui.members

import mv.mns.ngo.ui.shownChoice
import mv.mns.ngo.ui.shown
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.ImportResult
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.MemberUpdate
import mv.mns.ngo.data.Person
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.Countries
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput

/**
 * Setting one answer for many members at once (the members the list shows, with its filter): for
 * example the category of 40 members, or the island of everyone imported without one. By default
 * only members with no answer yet change, so nobody's answer is replaced by mistake. Each member
 * is saved as a change by hand (unique answers, history), through Update existing members' way.
 * Unique questions are not offered: one answer cannot belong to many members.
 */
@Composable
fun SetAnswerScreen(
    form: MemberForm,
    members: List<Pair<Person, Map<String, Any>>>?,
    busy: Boolean,
    result: ImportResult?,
    onApply: (List<MemberUpdate>) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(enabled = !busy, onBack = onBack)
    val fields = form.inUse.filter { !it.unique }
    var fieldId by rememberSaveable { mutableStateOf(form.categories?.id ?: fields.firstOrNull()?.id.orEmpty()) }
    var value by rememberSaveable { mutableStateOf("") }
    var onlyEmpty by rememberSaveable { mutableStateOf(true) }
    val field = form.field(fieldId)
    val stored: Any? = field?.let { storedAnswer(it, value) }
    val updates = if (field == null || stored == null) emptyList() else members.orEmpty().mapIndexedNotNull { index, (person, answers) ->
        val now = answers[field.id]
        when {
            onlyEmpty && !FormField.answerText(now).isNullOrBlank() -> null
            FormField.answerText(now) == FormField.answerText(stored) -> null
            else -> MemberUpdate(index + 1, person, answers, mapOf(field.id to stored))
        }
    }
    Page(top = {
        Heading(stringResource(R.string.set_answer_heading))
        Button(onClick = { onApply(updates) }, enabled = !busy && updates.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(pluralStringResource(LocalToolWords.current.setButton, updates.size, updates.size))
        }
    }) {
        Text(
            if (members == null) stringResource(R.string.working)
            else pluralStringResource(LocalToolWords.current.setIntro, members.size, members.size),
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp)
        )
        Section {
            DropDownChoice(stringResource(R.string.set_answer_question), fields.map { it.id to it.shown }, fieldId, enabled = !busy) {
                fieldId = it; value = ""
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (field != null) AnswerInput(field, value, !busy) { value = it }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CheckRow(stringResource(LocalToolWords.current.onlyEmpty), stringResource(R.string.set_answer_only_empty_help), onlyEmpty, !busy) {
                onlyEmpty = it
            }
        }
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            result?.problem != null -> StatusText(stringResource(result.problem), isError = true, Modifier.padding(horizontal = 4.dp))
            result != null -> {
                StatusText(pluralStringResource(LocalToolWords.current.updated, result.imported, result.imported), isError = false,
                    Modifier.padding(horizontal = 4.dp))
                ProblemRows(result.skipped)
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(LocalToolWords.current.back))
        }
    }
}

/** The answer, asked by the question's kind: a choice from its list, yes or no, a date, or typed. */
@Composable
private fun AnswerInput(field: FormField, value: String, enabled: Boolean, onChange: (String) -> Unit) {
    val label = stringResource(R.string.set_answer_value, field.shown)
    when (field.type) {
        FieldType.Choice -> DropDownChoice(label, (field.choices + field.choiceGroups.values.flatten()).distinct().map { it to field.shownChoice(it) },
            value.ifEmpty { null }, enabled = enabled, onSelect = onChange)
        FieldType.YesNo -> DropDownChoice(label, listOf("yes" to stringResource(R.string.yes), "no" to stringResource(R.string.no)),
            value.ifEmpty { null }, enabled = enabled, onSelect = onChange)
        FieldType.Country -> DropDownChoice(label, Countries.all(), value.ifEmpty { null }, enabled = enabled, onSelect = onChange)
        FieldType.Date -> DateChoice(label, value.ifEmpty { null }, enabled = enabled) { onChange(it.orEmpty()) }
        FieldType.Time -> mv.mns.ngo.ui.TimeChoice(label, value.ifEmpty { null }, enabled = enabled) { onChange(it.orEmpty()) }
        // Several choices: setting one choice for many members at once.
        FieldType.Choices -> DropDownChoice(label, field.choices.map { it to field.shownChoice(it) }, value.ifEmpty { null }, enabled = enabled, onSelect = onChange)
        else -> Column(Modifier.padding(16.dp)) {
            TextInput(value, onChange, label, kind = if (field.type == FieldType.Number) InputKind.Number else InputKind.Words, enabled = enabled)
        }
    }
}

/** The answer as it is stored for the question's kind; null while nothing usable is chosen or typed. */
private fun storedAnswer(field: FormField, value: String): Any? {
    val text = value.trim().takeIf { it.isNotEmpty() } ?: return null
    return when (field.type) {
        FieldType.YesNo -> text == "yes"
        // As the member form stores numbers (FieldInput.stored).
        FieldType.Number -> text.toDoubleOrNull()
        FieldType.Choices -> arrayListOf(text)
        else -> text
    }
}
