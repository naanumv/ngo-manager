package mv.mns.ngo.ui.members

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.ImportProblem
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput

/*
 * Fixing an import inside the app, never blocking: every problem row has a Fix button that opens
 * the row as a small form (its cells by column name, with choices as drop-downs); saving puts the
 * corrected row back in the table, which is checked again at once, and focus moves to the next
 * row with a problem. A column the app does not recognise can be matched to a question with a
 * drop-down instead of renaming it in the spreadsheet. Shared by member and activity import.
 */

/** How one column is filled in when fixing a row: typed, or chosen from [options]. */
sealed interface FixInput {
    data object Text : FixInput
    data class Choice(val options: List<String>) : FixInput
}

/**
 * The problems, one item per row ("Row 5: Island: Hithadu is not one of the choices."), each
 * with "Fix row 5" when [onFix] is given. Focus goes to row [focusLine] (the next one to fix).
 */
@Composable
internal fun ProblemRows(problems: List<ImportProblem>, onFix: ((Int) -> Unit)? = null, focusLine: Int? = null) {
    if (problems.isEmpty()) return
    val rows = problems.groupBy { it.line }
    Section {
        Column {
            rows.entries.forEachIndexed { index, (line, rowProblems) -> key(line) {
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val focus = remember { FocusRequester() }
                Text(
                    stringResource(R.string.import_row, line, rowProblems.map { problemText(it) }.joinToString(" ")),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp)
                )
                if (onFix != null) {
                    OutlinedButton(
                        onClick = { onFix(line) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp).padding(bottom = 10.dp)
                            .focusRequester(focus)
                    ) { Text(stringResource(R.string.import_fix_row, line)) }
                    LaunchedEffect(focusLine) { if (focusLine == line) runCatching { focus.requestFocus() } }
                }
            } }
        }
    }
}

@Composable
internal fun problemText(problem: ImportProblem): String = stringResource(problem.message, *problem.args.toTypedArray())

/**
 * Columns the app did not recognise, each with a drop-down: which question it is for, or "Leave
 * it out" (as now). [targets]: the column names still missing from the table.
 */
@Composable
internal fun ColumnMatches(unused: List<String>, targets: List<String>, enabled: Boolean, onMatch: (column: String, target: String) -> Unit) {
    if (unused.isEmpty()) return
    Paragraph(stringResource(R.string.import_unused_columns, unused.joinToString(", ")))
    if (targets.isEmpty()) return
    Section {
        unused.forEachIndexed { index, column -> key(column) {
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropDownChoice(
                label = stringResource(R.string.import_column_is_for, column),
                options = listOf("" to stringResource(R.string.import_column_leave_out)) + targets.map { it to it },
                selected = "",
                enabled = enabled
            ) { target -> if (target.isNotEmpty()) onMatch(column, target) }
        } }
    }
}

/** An Excel day count ("45704") as the date it is ("16/02/2025", read back the same way); anything else as written. */
internal fun readableDate(cell: String): String =
    if (Regex("^\\d{5}(\\.\\d+)?$").matches(cell.trim()))
        mv.mns.ngo.data.MemberImport.date(cell)?.split('-')?.let { (y, m, d) -> "$d/$m/$y" } ?: cell
    else cell

/**
 * One row of the table as a small form: its problems at the top, then each column by name, typed
 * or chosen. Focus starts on the first column with a problem. [extra]: what only this kind of
 * import needs (who a member is; "a different person with the same name").
 */
@Composable
internal fun RowFixPage(
    line: Int,
    header: List<String>,
    cells: List<String>,
    problems: List<ImportProblem>,
    inputFor: (Int) -> FixInput,
    onSave: (List<String>) -> Unit,
    onCancel: () -> Unit,
    /** Columns holding a date: an Excel file keeps a date as a day count (45704), shown here as the date it is. */
    dateColumns: Set<Int> = emptySet(),
    extra: @Composable ColumnScope.() -> Unit = {}
) {
    BackHandler(onBack = onCancel)
    val values = remember(line) {
        mutableStateListOf(*header.indices.map { i -> cells.getOrNull(i).orEmpty().let { if (i in dateColumns) readableDate(it) else it } }.toTypedArray())
    }
    // The column a problem is about: problems name it first (a question's name or the column's).
    val troubled = problems.mapNotNull { p -> p.args.firstOrNull()?.let { name -> header.indexOfFirst { it.equals(name, ignoreCase = true) } } }
        .filter { it >= 0 }.toSet()
    val firstTroubled = troubled.minOrNull()
    val textFocus = remember(line) { InputFocus() }
    val choiceFocus = remember(line) { FocusRequester() }
    Page(top = {
        Heading(stringResource(R.string.import_fix_heading, line))
    }) {
        problems.forEach { StatusText(problemText(it), isError = true, Modifier.padding(horizontal = 4.dp)) }
        SectionTitle(stringResource(R.string.import_fix_cells))
        Section {
            Column(Modifier.padding(16.dp)) {
                header.forEachIndexed { index, column ->
                    if (column.isBlank()) return@forEachIndexed
                    when (val input = inputFor(index)) {
                        is FixInput.Choice -> DropDownChoice(
                            label = column,
                            options = listOf("" to stringResource(R.string.import_fix_empty)) + input.options.map { it to it },
                            selected = input.options.firstOrNull { it.equals(values[index], ignoreCase = true) } ?: values[index].takeIf { it.isEmpty() },
                            modifier = if (index == firstTroubled) Modifier.focusRequester(choiceFocus) else Modifier
                        ) { values[index] = it }
                        FixInput.Text -> TextInput(
                            values[index], { values[index] = it }, column,
                            kind = InputKind.Words,
                            focus = if (index == firstTroubled) textFocus else null
                        )
                    }
                }
            }
        }
        extra()
        Button(onClick = { onSave(values.toList()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.import_fix_save))
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
    LaunchedEffect(line) {
        if (firstTroubled == null) return@LaunchedEffect
        if (inputFor(firstTroubled) is FixInput.Text) textFocus.request() else runCatching { choiceFocus.requestFocus() }
    }
}
