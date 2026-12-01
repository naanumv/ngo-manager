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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Condition
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberFilter
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.ui.Countries
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.RadioChoices
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput

/** "Current members", or "Current members. Island: Hithadhoo or Maradhoo. Date of birth: age 18 to 35". */
@Composable
fun filterSummary(filter: MemberFilter, form: MemberForm): String =
    (listOf(whoName(filter.who)) + filter.conditions.mapNotNull { c -> form.field(c.field)?.let { conditionText(it, c) } }).joinToString(". ")

@Composable
private fun whoName(who: String): String {
    val words = LocalToolWords.current
    return stringResource(when (who) {
        MemberFilter.FORMER -> words.whoFormer
        MemberFilter.EVERYONE -> R.string.filter_who_everyone
        else -> words.whoCurrent
    })
}

/** One condition in words, for example "Island: Hithadhoo or Maradhoo". */
@Composable
internal fun conditionText(field: FormField, c: Condition): String {
    if (c.presence == Condition.FILLED) return stringResource(R.string.filter_is, field.shown, stringResource(R.string.filter_has_answer))
    if (c.presence == Condition.EMPTY) return stringResource(R.string.filter_is, field.shown, stringResource(R.string.filter_no_answer))
    val or = stringResource(R.string.filter_or)
    return when (field.type) {
        FieldType.Choice, FieldType.Choices -> stringResource(R.string.filter_is, field.shown, c.values.joinToString(" $or ") { field.shownChoice(it) })
        FieldType.Country -> stringResource(R.string.filter_is, field.shown, c.values.joinToString(" $or ") { Countries.name(it) })
        FieldType.YesNo -> stringResource(R.string.filter_is, field.shown, stringResource(if (c.values.firstOrNull() == "yes") R.string.yes else R.string.no))
        FieldType.Number -> stringResource(R.string.filter_is, field.shown, rangeText(c.from, c.to))
        FieldType.Date ->
            if (c.age) stringResource(R.string.filter_age, field.shown, rangeText(c.from, c.to))
            else stringResource(R.string.filter_is, field.shown, rangeText(c.from.takeIf { it.isNotEmpty() }?.let { Dates.shown(it) }.orEmpty(),
                c.to.takeIf { it.isNotEmpty() }?.let { Dates.shown(it) }.orEmpty()))
        else -> stringResource(if (c.notContains) R.string.filter_not_contains else R.string.filter_contains, field.shown, c.text)
    }
}

@Composable
private fun rangeText(from: String, to: String): String = when {
    from.isNotEmpty() && to.isNotEmpty() -> stringResource(R.string.filter_range, from, to)
    from.isNotEmpty() -> stringResource(R.string.filter_from, from)
    else -> stringResource(R.string.filter_up_to, to)
}

/**
 * Choosing which members to show (or export): Who (current, former, everyone) and conditions on
 * any of the organisation's questions, all of which must match. The number that match is said as
 * the filter changes. [fields]: the questions this person may filter by; [count]: how many members
 * a filter keeps; [choicesFor]: the answers offered for a choice or country question.
 */
@Composable
fun MemberFilterPage(
    title: String,
    form: MemberForm,
    fields: List<FormField>,
    start: MemberFilter,
    count: (MemberFilter) -> Int?,
    choicesFor: (FormField) -> List<Pair<String, String>>,
    onDone: (MemberFilter) -> Unit,
    onCancel: () -> Unit
) {
    var filter by remember { mutableStateOf(start) }
    var editing by remember { mutableStateOf<FormField?>(null) }
    val shown = editing
    if (shown != null) {
        ConditionPage(shown, filter.conditions.firstOrNull { it.field == shown.id }, choicesFor(shown),
            onSave = { c -> filter = filter.copy(conditions = filter.conditions.filter { it.field != c.field } + c); editing = null },
            onCancel = { editing = null })
        return
    }
    BackHandler(onBack = onCancel)
    val matching = count(filter)
    Page(top = {
        Heading(title)
        Button(onClick = { onDone(filter) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(if (matching == null) stringResource(R.string.filter_show) else pluralStringResource(LocalToolWords.current.filterShowCount, matching, matching))
        }
    }) {
        // Said as the filter changes, so the effect of each choice is heard at once.
        if (matching != null) StatusText(pluralStringResource(LocalToolWords.current.filterMatch, matching, matching), isError = false, Modifier.padding(horizontal = 4.dp))
        Section {
            DropDownChoice(
                label = stringResource(R.string.filter_who),
                options = listOf(MemberFilter.CURRENT, MemberFilter.FORMER, MemberFilter.EVERYONE).map { it to whoName(it) },
                selected = filter.who
            ) { filter = filter.copy(who = it) }
        }
        if (filter.conditions.isNotEmpty()) {
            SectionTitle(stringResource(R.string.filter_conditions))
            Section {
                filter.conditions.mapNotNull { c -> form.field(c.field)?.let { c to it } }.forEachIndexed { index, (c, field) -> key(c.field) {
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        val text = conditionText(field, c)
                        Text(text, style = MaterialTheme.typography.bodyLarge)
                        OutlinedButton(onClick = { editing = field }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.filter_change, field.shown))
                        }
                        OutlinedButton(onClick = { filter = filter.copy(conditions = filter.conditions - c) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.filter_remove, field.shown))
                        }
                    }
                } }
            }
        }
        val open = fields.filter { f -> filter.conditions.none { it.field == f.id } }
        if (open.isNotEmpty()) {
            Section {
                DropDownChoice(
                    label = stringResource(R.string.filter_add),
                    options = open.map { it.id to it.shown },
                    selected = null
                ) { id -> editing = form.field(id) }
            }
        }
        if (filter != MemberFilter()) {
            OutlinedButton(onClick = { filter = MemberFilter() }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.filter_clear))
            }
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
}

/** One condition, asked by the question's kind of answer. */
@Composable
private fun ConditionPage(field: FormField, start: Condition?, choices: List<Pair<String, String>>, onSave: (Condition) -> Unit, onCancel: () -> Unit) {
    BackHandler(onBack = onCancel)
    var values by rememberSaveable { mutableStateOf(start?.values.orEmpty()) }
    var text by rememberSaveable { mutableStateOf(start?.text.orEmpty()) }
    var notContains by rememberSaveable { mutableStateOf(start?.notContains ?: false) }
    var from by rememberSaveable { mutableStateOf(start?.from.orEmpty()) }
    var to by rememberSaveable { mutableStateOf(start?.to.orEmpty()) }
    // Dates are filtered by age by default: that is what a date of birth is usually asked about.
    var age by rememberSaveable { mutableStateOf(start?.age ?: true) }
    var missing by remember { mutableStateOf(false) }
    // By its answer, or simply whether there is one (for example: members with no email).
    var presence by rememberSaveable { mutableStateOf(start?.presence.orEmpty()) }
    Page(top = { Heading(field.shown) }) {
        Section {
            DropDownChoice(
                stringResource(LocalToolWords.current.showWhose),
                listOf("" to stringResource(R.string.filter_by_answer), Condition.FILLED to stringResource(R.string.filter_has_answer),
                    Condition.EMPTY to stringResource(R.string.filter_no_answer)),
                presence
            ) { presence = it; missing = false }
        }
        if (presence.isEmpty()) when (field.type) {
            // A drop-down with tick boxes: Android's own list stays quick even for every country.
            FieldType.Choice, FieldType.Choices, FieldType.Country -> Section {
                MultiDropDownChoice(stringResource(R.string.filter_is_one_of), choices, values.toSet()) { chosen ->
                    values = choices.map { it.first }.filter { it in chosen }; missing = false
                }
            }
            FieldType.YesNo -> Section {
                RadioChoices(null, listOf("yes" to stringResource(R.string.yes), "no" to stringResource(R.string.no)), values.firstOrNull()) {
                    values = listOf(it); missing = false
                }
            }
            FieldType.Number -> Section {
                Column(Modifier.padding(16.dp)) {
                    TextInput(from, { from = it; missing = false }, stringResource(R.string.filter_from_label), kind = InputKind.Number)
                    TextInput(to, { to = it; missing = false }, stringResource(R.string.filter_to_label), kind = InputKind.Number)
                }
            }
            FieldType.Date -> {
                Section {
                    RadioChoices(null, listOf("age" to stringResource(R.string.filter_by_age), "date" to stringResource(R.string.filter_by_date)),
                        if (age) "age" else "date") { age = it == "age"; from = ""; to = "" }
                }
                Section {
                    Column(Modifier.padding(16.dp)) {
                        if (age) {
                            TextInput(from, { from = it; missing = false }, stringResource(R.string.filter_age_from), kind = InputKind.Number)
                            TextInput(to, { to = it; missing = false }, stringResource(R.string.filter_age_to), kind = InputKind.Number)
                        } else {
                            DateChoice(stringResource(R.string.filter_from_label), from.ifEmpty { null }) { from = it.orEmpty(); missing = false }
                            DateChoice(stringResource(R.string.filter_to_label), to.ifEmpty { null }) { to = it.orEmpty(); missing = false }
                        }
                    }
                }
            }
            else -> Section {
                DropDownChoice(
                    stringResource(R.string.filter_answer),
                    listOf("contains" to stringResource(R.string.filter_contains_label), "not" to stringResource(R.string.filter_not_contains_label)),
                    if (notContains) "not" else "contains"
                ) { notContains = it == "not" }
                Column(Modifier.padding(16.dp)) {
                    TextInput(text, { text = it; missing = false }, stringResource(R.string.filter_words), kind = InputKind.Words)
                }
            }
        }
        if (missing) StatusText(stringResource(R.string.filter_nothing_chosen), isError = true, Modifier.padding(horizontal = 4.dp))
        Button(onClick = {
            val c = if (presence.isNotEmpty()) Condition(field.id, presence = presence)
                else Condition(field.id, values = values, text = text.trim(), from = from.trim(), to = to.trim(), age = age && field.type == FieldType.Date,
                    notContains = notContains)
            val empty = presence.isEmpty() && when (field.type) {
                FieldType.Choice, FieldType.Choices, FieldType.Country, FieldType.YesNo -> values.isEmpty()
                FieldType.Number, FieldType.Date -> c.from.isEmpty() && c.to.isEmpty()
                else -> c.text.isEmpty()
            }
            if (empty) missing = true else onSave(c)
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.filter_use))
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
}
