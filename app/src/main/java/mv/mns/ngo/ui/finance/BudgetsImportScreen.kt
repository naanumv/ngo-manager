package mv.mns.ngo.ui.finance

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Budget
import mv.mns.ngo.data.BudgetsImport
import mv.mns.ngo.data.Money
import mv.mns.ngo.data.Table
import mv.mns.ngo.data.Xlsx
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/** What the one import page brings in (owner, 2026-11-10): entries by default, or budgets. */
internal enum class ImportWhat { ENTRIES, BUDGETS }

/** "What to import", at the top of the import page; shown only when this person may import both. */
@Composable
internal fun ImportWhatChoice(selected: ImportWhat, choices: List<ImportWhat>, enabled: Boolean, onSelect: (ImportWhat) -> Unit) {
    DropDownChoice(stringResource(R.string.import_what), choices.map { it.name to stringResource(when (it) {
        ImportWhat.ENTRIES -> R.string.import_what_entries
        ImportWhat.BUDGETS -> R.string.import_what_budgets
    }) }, selected.name, enabled = enabled) { onSelect(ImportWhat.valueOf(it)) }
}

/**
 * Importing budgets (owner, 2026-11-10), chosen on the import page, with the same steps as the other imports: the column names to copy, a file
 * or pasted rows, Check, each budget in one sentence, then Import. Budgets already made are left as they are; each
 * made budget can still be opened and changed by hand afterwards.
 */
@Composable
internal fun BudgetsImportPage(existing: List<Budget>, kindNames: Map<String, String>, busy: Boolean, notice: Notice?,
                               chooser: @Composable () -> Unit = {}, onImport: (List<Budget>) -> Unit, onBack: () -> Unit) {
    BackHandler(enabled = !busy, onBack = onBack)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var fileName by rememberSaveable { mutableStateOf<String?>(null) }
    var fileTable by remember { mutableStateOf<List<List<String>>?>(null) }
    var pasted by rememberSaveable { mutableStateOf("") }
    var table by remember { mutableStateOf<List<List<String>>?>(null) }
    var status by remember { mutableStateOf<Int?>(null) }
    val chooseFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            fileTable = if (Xlsx.isXlsx(bytes)) Xlsx.read(bytes) else Table.parse(bytes.toString(Charsets.UTF_8))
            fileName = mv.mns.ngo.ui.chosenFileName(context, uri)
            table = null
            status = R.string.import_file_chosen
        }.onFailure { fileTable = null; fileName = null; status = R.string.import_file_unreadable }
    }
    // The ids stay while the page is open, so checking again makes the same budgets.
    val check = remember(table, existing) { table?.let { BudgetsImport.check(it, existing, kindNames) } }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { FinanceHeading(stringResource(R.string.finance_import)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, paragraph) }
        chooser()
        Text(stringResource(R.string.budgets_import_intro), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        SectionTitle(stringResource(R.string.import_prepare_heading))
        Text(stringResource(R.string.budgets_import_columns), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        Text(stringResource(R.string.import_your_columns, BudgetsImport.COLUMN_NAMES.joinToString(", ")), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        OutlinedButton(onClick = {
            clipboard.setText(AnnotatedString(Table.line(BudgetsImport.COLUMN_NAMES)))
            status = R.string.import_columns_copied
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_copy_columns)) }
        mv.mns.ngo.ui.FileGuide(mv.mns.ngo.data.ImportSamples.budgets(), "Budgets", stringResource(R.string.import_what_budgets))

        SectionTitle(stringResource(R.string.import_add_heading))
        if (fileName == null) {
            Button(onClick = { chooseFile.launch(arrayOf("*/*")) }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_choose_file)) }
            TextInput(pasted, { pasted = it; table = null }, stringResource(R.string.import_paste), kind = InputKind.Lines,
                help = stringResource(R.string.import_paste_help), enabled = !busy)
        } else {
            Text(stringResource(R.string.import_file_name, fileName.orEmpty()), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
            TextButton(onClick = { fileName = null; fileTable = null; table = null; status = null }, enabled = !busy,
                modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.import_remove_file)) }
        }
        status?.let { StatusText(stringResource(it), isError = it == R.string.import_file_unreadable, paragraph) }
        Button(onClick = { status = null; table = fileTable ?: Table.parse(pasted) }, enabled = !busy && (fileTable != null || pasted.isNotBlank()),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_check)) }

        check?.let { c ->
            SectionTitle(stringResource(R.string.import_check_heading))
            if (c.missing.isNotEmpty()) {
                StatusText(stringResource(R.string.finance_import_missing, c.missing.joinToString(", ")), isError = true, paragraph)
                return@let
            }
            StatusText(pluralStringResource(R.plurals.budgets_import_ready, c.ready.size, c.ready.size), isError = false, paragraph)
            if (c.alreadyMade.isNotEmpty()) StatusText(stringResource(R.string.budgets_import_already, c.alreadyMade.joinToString(", ")), isError = false, paragraph)
            if (c.problems.isNotEmpty()) mv.mns.ngo.ui.members.ProblemRows(c.problems)
            if (c.ready.isNotEmpty()) {
                // Each budget in one sentence, as its page will say it.
                Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        c.ready.forEach { b ->
                            Text(listOfNotNull(
                                b.name,
                                stringResource(if (b.kind == Budget.ANNUAL) R.string.finance_budget_annual else R.string.finance_budget_event),
                                b.from.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.budgets_import_from, Dates.shown(it)) },
                                stringResource(R.string.finance_part_passed_is, Money.shown(b.total)),
                                if (b.lines.isEmpty()) null else pluralStringResource(R.plurals.budgets_import_lines, b.lines.size, b.lines.size, Money.shown(b.allocated)),
                                if (b.quarters.isEmpty()) null else stringResource(R.string.budgets_import_quarters, b.quarters.joinToString(", ") { Money.shown(it) }),
                                b.decision.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.finance_budget_decision_is, it) }
                            ).joinToString(". "), style = MaterialTheme.typography.bodyLarge)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
                Button(onClick = { onImport(c.ready) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(pluralStringResource(R.plurals.budgets_import_do, c.ready.size, c.ready.size))
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}
