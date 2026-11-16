package mv.mns.ngo.ui.activities

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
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
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivityImport
import mv.mns.ngo.data.ActivitySettings
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Heading
import mv.mns.ngo.ui.spoken

/** How an export leaves the app. */
internal enum class ExportFormat { EXCEL, CSV, TEXT }

/**
 * Exporting activities as the members export does (owner, 2026-11-16): which activities (a year, a kind, how the
 * organisation was involved), which columns and how. The file is always in the import's columns, so an export of
 * everything with the date and kind imports again; with fewer columns it is a table to read.
 */
@Composable
internal fun ActivityExportPage(all: List<Activity>, settings: ActivitySettings, busy: Boolean, notice: mv.mns.ngo.ui.Notice?,
                                onExport: (rows: List<List<String>>, format: ExportFormat) -> Unit, onBack: () -> Unit) {
    var year by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf("") }
    var involvement by rememberSaveable { mutableStateOf("") }
    var format by rememberSaveable { mutableStateOf(ExportFormat.EXCEL.name) }
    val allColumns = ActivityImport.ENGLISH_COLUMNS + settings.form.inUse.map { it.label }
    var leftOut by androidx.compose.runtime.remember { mutableStateOf(listOf<String>()) }
    val chosen = all.filter { a ->
        (year.isEmpty() || a.date.take(4) == year) && (kind.isEmpty() || a.kind == kind) && (involvement.isEmpty() || a.involvement == involvement)
    }
    val columns = allColumns.filter { it !in leftOut }
    val any = stringResource(R.string.activity_export_any)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        val years = all.map { it.date.take(4) }.distinct().sortedDescending()
        add(ClassicRow.Choice("year", stringResource(R.string.activities_year), listOf("" to stringResource(R.string.activities_all_years)) + years.map { it to it }, year) { year = it })
        add(ClassicRow.Choice("kind", stringResource(R.string.activity_kind), listOf("" to any) + settings.allKinds.map { it to kindName(it) }, kind) { kind = it })
        add(ClassicRow.Choice("involvement", stringResource(R.string.activity_involvement), listOf("" to any,
            Activity.HELD to didWord(Activity.HELD), Activity.ATTENDED to didWord(Activity.ATTENDED), Activity.TOOK_PART to didWord(Activity.TOOK_PART)), involvement) { involvement = it })
        add(ClassicRow.Choice("format", stringResource(R.string.export_format), listOf(
            ExportFormat.EXCEL.name to stringResource(R.string.export_format_xlsx),
            ExportFormat.CSV.name to stringResource(R.string.export_format_csv),
            ExportFormat.TEXT.name to stringResource(R.string.export_format_text)), format) { format = it })
        add(ClassicRow.Heading("h-columns", stringResource(R.string.activity_export_columns)))
        // Said while true, so nobody keeps a file thinking it imports again when it cannot.
        add(ClassicRow.Line("importable", stringResource(if (ActivityImport.NEEDED_COLUMNS.all { it in columns }) R.string.activity_export_importable
            else R.string.activity_export_not_importable), live = true))
        allColumns.forEach { column ->
            add(ClassicRow.Toggle("c-$column", column, null, column !in leftOut, enabled = !busy) { on -> leftOut = if (on) leftOut - column else leftOut + column })
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_activities), onClick = onBack))
    }
    val ready = chosen.isNotEmpty() && columns.isNotEmpty() && !busy
    val n = pluralStringResource(R.plurals.activity_export_count, chosen.size, chosen.size)
    val m = pluralStringResource(R.plurals.export_columns, columns.size, columns.size)
    ClassicPage(top = {
        Heading(stringResource(R.string.activity_export_heading))
        Button(onClick = { onExport(ActivityImport.exportRows(chosen, settings.form, columns), ExportFormat.valueOf(format)) }, enabled = ready,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (format == ExportFormat.TEXT.name) R.string.activity_export_copy_go else R.string.activity_export_go, n, m))
        }
    }, rows = rows)
}

