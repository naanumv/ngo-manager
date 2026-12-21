package mv.mns.ngo.ui.members

import androidx.activity.compose.BackHandler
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
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.ExportChoice
import mv.mns.ngo.data.ExportTable
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberFilter
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Person
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.activities.memberDetail
import mv.mns.ngo.ui.spoken

/**
 * Exporting members in a few clear choices, each a button saying what is chosen now, so one tap
 * on Export works straight away: which members (as the list shows them, or their own filter),
 * which columns, anyone left out by hand, and the form (Excel, CSV, or text to paste into a
 * message), saved on the phone or shared. Quick exports keep a set of choices under a name.
 * [everyone]: every member with all their answers (null while loading).
 */
@Composable
fun ExportScreen(
    form: MemberForm,
    everyone: List<Pair<Person, Map<String, Any>>>?,
    listFilter: MemberFilter,
    start: ExportChoice,
    quick: List<Pair<String, ExportChoice>>,
    busy: Boolean,
    notice: Notice?,
    choicesFor: (FormField) -> List<Pair<String, String>>,
    onExport: (choice: ExportChoice, rows: List<List<String>>, share: Boolean) -> Unit,
    onSaveQuick: (String, ExportChoice) -> Unit,
    onBack: () -> Unit
) {
    var choice by remember { mutableStateOf(start) }
    var share by rememberSaveable { mutableStateOf(false) }
    var page by remember { mutableStateOf("") }
    var quickName by rememberSaveable { mutableStateOf("") }
    val today = remember { Conditions.today() }
    val nameColumn = stringResource(R.string.member_name)
    val activeColumn = stringResource(LocalToolWords.current.activeColumn)
    val joinedColumn = stringResource(R.string.member_joined_on)
    val leftColumn = stringResource(R.string.member_left_on)
    val allColumns = listOf(ExportChoice.NAME to nameColumn, ExportChoice.ACTIVE to activeColumn, ExportChoice.JOINED to joinedColumn,
        ExportChoice.LEFT to leftColumn) + form.inUse.map { it.id to it.label }
    val filter = choice.filter ?: listFilter
    fun matching(f: MemberFilter) = everyone.orEmpty().filter { (p, a) -> f.matches(form, p, a, today) }
    val inFilter = matching(filter)
    val chosen = inFilter.filter { it.first.id !in choice.leftOut }
    val columns = if (choice.columns.isEmpty()) allColumns.map { it.first } else allColumns.map { it.first }.filter { it in choice.columns }

    when (page) {
        "filter" -> {
            MemberFilterPage(stringResource(LocalToolWords.current.exportFilterHeading), form, form.inUse, filter,
                count = { f -> matching(f).size }, choicesFor = choicesFor,
                onDone = { choice = choice.copy(filter = it, leftOut = emptySet()); page = "" }, onCancel = { page = "" })
            return
        }
        "columns" -> {
            ColumnsPage(allColumns, columns, onDone = { picked -> choice = choice.copy(columns = if (picked.size == allColumns.size) emptyList() else picked); page = "" },
                onCancel = { page = "" })
            return
        }
        "people" -> {
            PeoplePage(form, inFilter.map { it.first }, choice.leftOut,
                onDone = { out -> choice = choice.copy(leftOut = out); page = "" }, onCancel = { page = "" })
            return
        }
    }

    BackHandler(enabled = !busy, onBack = onBack)
    // In four steps, as the reviewer asked (2026-12-21: "people, information, format, review"), on one page, so nothing
    // is hidden behind another screen: who, what information, the file, then a check of it all with the button.
    val exportButton: @Composable () -> Unit = {
        Button(
            onClick = { onExport(choice, ExportTable.rows(form.inUse, columns, chosen, nameColumn, activeColumn, joinedColumn, leftColumn), share && choice.format != ExportChoice.TEXT) },
            enabled = !busy && everyone != null && chosen.isNotEmpty() && columns.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            // Copying says Copy, so the button is found by what it does (owner, 2026-11-16).
            Text(stringResource(if (choice.format == ExportChoice.TEXT) R.string.activity_export_copy_go else R.string.export_go,
                pluralStringResource(LocalToolWords.current.exportCount, chosen.size, chosen.size),
                pluralStringResource(R.plurals.export_columns, columns.size, columns.size)))
        }
    }
    // Private and sensitive answers in the file are said before it leaves the app.
    val privateColumns = form.inUse.filter { it.id in columns && (it.sensitive || !it.inList) }.map { it.label }
    // The button is in the last step, after the check, and nowhere else: one button, said once.
    Page(top = { Heading(stringResource(LocalToolWords.current.exportHeading)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false)
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
            everyone == null -> StatusText(stringResource(R.string.working), isError = false)
        }
        SectionTitle(stringResource(R.string.export_step_who))
        if (quick.isNotEmpty()) {
            Section {
                DropDownChoice(stringResource(R.string.export_quick), quick.map { it.first to it.first }, null, enabled = !busy) { name ->
                    quick.firstOrNull { it.first == name }?.let { choice = it.second }
                }
            }
        }
        Section {
            DropDownChoice(
                stringResource(LocalToolWords.current.exportWho),
                listOf(
                    "list" to stringResource(R.string.export_members_list, filterSummary(listFilter, form), matching(listFilter).size),
                    "own" to stringResource(R.string.export_members_own)
                ),
                if (choice.filter == null) "list" else "own",
                enabled = !busy
            ) { if (it == "list") choice = choice.copy(filter = null, leftOut = emptySet()) else page = "filter" }
            if (choice.filter != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ChoiceLine(stringResource(R.string.export_filter_line, filterSummary(filter, form), inFilter.size), !busy) { page = "filter" }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ChoiceLine(
                if (choice.leftOut.none { id -> inFilter.any { it.first.id == id } }) stringResource(R.string.export_people_all, inFilter.size)
                else stringResource(R.string.export_people_some, chosen.size, inFilter.size),
                !busy
            ) { page = "people" }
        }
        SectionTitle(stringResource(R.string.export_step_information))
        Section {
            ChoiceLine(
                if (columns.size == allColumns.size) stringResource(R.string.export_columns_all, allColumns.size)
                else stringResource(R.string.export_columns_some, allColumns.filter { it.first in columns }.joinToString(", ") { it.second }),
                !busy
            ) { page = "columns" }
        }
        SectionTitle(stringResource(R.string.export_step_file))
        Section {
            DropDownChoice(
                stringResource(R.string.export_format),
                listOf(
                    ExportChoice.XLSX to stringResource(R.string.export_format_xlsx),
                    ExportChoice.CSV to stringResource(R.string.export_format_csv),
                    ExportChoice.TEXT to stringResource(R.string.export_format_text)
                ),
                choice.format,
                enabled = !busy
            ) { choice = choice.copy(format = it) }
            if (choice.format != ExportChoice.TEXT) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DropDownChoice(
                    stringResource(R.string.export_then),
                    listOf("save" to stringResource(R.string.export_then_save), "share" to stringResource(R.string.export_then_share)),
                    if (share) "share" else "save",
                    enabled = !busy
                ) { share = it == "share" }
            }
        }
        SectionTitle(stringResource(R.string.export_step_check))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (privateColumns.isNotEmpty()) StatusText(stringResource(R.string.export_check_private, privateColumns.joinToString(", ")), isError = true, live = false)
                exportButton()
            }
        }
        SectionTitle(stringResource(R.string.export_quick_heading))
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(quickName, { quickName = it }, stringResource(R.string.export_quick_name), kind = InputKind.Words,
                    help = stringResource(R.string.export_quick_help), enabled = !busy)
                OutlinedButton(
                    onClick = { onSaveQuick(quickName.trim(), choice); quickName = "" },
                    enabled = !busy && quickName.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) { Text(stringResource(R.string.export_quick_save)) }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(LocalToolWords.current.back))
        }
    }
}

/** One choice shown as a line that says what is chosen now; opening it changes it. */
@Composable
private fun ChoiceLine(text: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 8.dp, vertical = 6.dp)) {
        Text(text)
    }
}

@Composable
private fun ColumnsPage(all: List<Pair<String, String>>, start: List<String>, onDone: (List<String>) -> Unit, onCancel: () -> Unit) {
    BackHandler(onBack = onCancel)
    var picked by rememberSaveable { mutableStateOf(start) }
    Page(top = {
        Heading(stringResource(R.string.export_columns_heading))
        Button(onClick = { onDone(all.map { it.first }.filter { it in picked }) }, enabled = picked.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(pluralStringResource(R.plurals.export_columns_done, picked.size, picked.size))
        }
    }) {
        OutlinedButton(onClick = { picked = if (picked.size == all.size) emptyList() else all.map { it.first } },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (picked.size == all.size) R.string.export_untick_all else R.string.export_tick_all))
        }
        Section {
            all.forEachIndexed { index, (id, label) -> key(id) {
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(label, null, id in picked) { on -> picked = if (on) picked + id else picked - id }
            } }
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** Everyone in the export, ticked; untick anyone to leave them out. Search finds people quickly. */
@Composable
private fun PeoplePage(form: MemberForm, people: List<Person>, leftOut: Set<String>, onDone: (Set<String>) -> Unit, onCancel: () -> Unit) {
    BackHandler(onBack = onCancel)
    var out by remember { mutableStateOf(leftOut) }
    var query by rememberSaveable { mutableStateOf("") }
    val kept = people.count { it.id !in out }
    Page(top = {
        Heading(stringResource(R.string.export_people_heading))
        Button(onClick = { onDone(out) }, enabled = kept > 0, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(pluralStringResource(R.plurals.activity_members_done, kept, kept))
        }
    }) {
        TextInput(query, { query = it }, stringResource(R.string.members_search), kind = InputKind.Words)
        val shown = people.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }.sortedBy { it.name.lowercase() }
        Section {
            shown.forEachIndexed { index, person -> key(person.id) {
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(person.name, memberDetail(person, form, null), person.id !in out) { on -> out = if (on) out - person.id else out + person.id }
            } }
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}
