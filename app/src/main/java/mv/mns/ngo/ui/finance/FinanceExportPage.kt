package mv.mns.ngo.ui.finance

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Budget
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceImport
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.activities.ExportFormat
import mv.mns.ngo.ui.spoken

/**
 * Exporting the entries the list shows, as members and activities are exported (owner, 2026-11-16: one export, and
 * when it holds everything it imports again): one account at a time, as an import goes into one account; in the
 * import's own columns, only the approved entries (as an import saves them); which columns, and Excel, CSV or copy.
 * The audit pack, with every receipt and paper, stays on the list as its own thing.
 */
@Composable
internal fun FinanceExportPage(shown: List<FinanceEntry>, s: FinanceSettings, budgets: List<Budget>, startAccount: String, fromTheStart: Boolean,
                               busy: Boolean, notice: Notice?,
                               /** The entries list's filter in words, so it is clear which entries go out (owner, 2026-11-16). */
                               filterText: String,
                               onExport: (rows: List<List<String>>, format: ExportFormat, accountName: String) -> Unit,
                               onBack: () -> Unit) {
    var accountId by rememberSaveable { mutableStateOf(s.account(startAccount)?.id ?: s.accounts.firstOrNull()?.id.orEmpty()) }
    var format by rememberSaveable { mutableStateOf(ExportFormat.EXCEL.name) }
    var leftOut by remember { mutableStateOf(listOf<String>()) }
    val account = s.account(accountId)
    val names = shown.flatMap { e -> e.lines.map { it.kind } }.filter { it.isNotEmpty() }.distinct().associateWith { kindName(it) }
    val file = account?.let { FinanceImport.asFile(it, s.accounts, shown, budgets, s.questions.fields, { k -> names[k] ?: k }, opening = fromTheStart) }.orEmpty()
    val allColumns = file.firstOrNull().orEmpty()
    val columns = allColumns.filter { it !in leftOut }
    val count = shown.count { account != null && (it.account == account.id || it.toAccount == account.id) && it.status == FinanceEntry.APPROVED }
    val notApproved = shown.count { account != null && (it.account == account.id || it.toAccount == account.id) && it.status != FinanceEntry.APPROVED }
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        add(ClassicRow.Line("from-filter", stringResource(R.string.export_from_filter, filterText)))
        add(ClassicRow.Choice("account", stringResource(R.string.finance_col_account), s.accounts.map { it.id to it.name }, accountId) { accountId = it })
        if (notApproved > 0) add(ClassicRow.Line("left", pluralStringResource(R.plurals.finance_export_for_import_left, notApproved, notApproved)))
        add(ClassicRow.Choice("format", stringResource(R.string.export_format), listOf(
            ExportFormat.EXCEL.name to stringResource(R.string.export_format_xlsx),
            ExportFormat.CSV.name to stringResource(R.string.export_format_csv),
            ExportFormat.TEXT.name to stringResource(R.string.export_format_text)), format) { format = it })
        add(ClassicRow.Heading("h-columns", stringResource(R.string.activity_export_columns)))
        add(ClassicRow.Line("importable", stringResource(if (FinanceImport.importable(columns)) R.string.finance_export_importable
            else R.string.finance_export_not_importable), live = true))
        allColumns.forEach { column ->
            add(ClassicRow.Toggle("c-$column", column, null, column !in leftOut, enabled = !busy) { on -> leftOut = if (on) leftOut - column else leftOut + column })
        }
        add(ClassicRow.Action("back", stringResource(R.string.finance_back_to_entries), onClick = onBack))
    }
    val n = pluralStringResource(R.plurals.finance_export_count, count, count)
    val m = pluralStringResource(R.plurals.export_columns, columns.size, columns.size)
    ClassicPage(top = {
        FinanceHeading(stringResource(R.string.finance_export_heading))
        Button(onClick = { account?.let { onExport(FinanceImport.only(file, columns), ExportFormat.valueOf(format), it.name) } },
            enabled = !busy && account != null && count > 0 && columns.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (format == ExportFormat.TEXT.name) R.string.activity_export_copy_go else R.string.activity_export_go, n, m))
        }
    }, rows = rows)
}
