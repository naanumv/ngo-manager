package mv.mns.ngo.ui.members

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ImportCheck
import mv.mns.ngo.data.ImportProblem
import mv.mns.ngo.data.ImportResult
import mv.mns.ngo.data.ImportRow
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.MemberImport
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.Table
import mv.mns.ngo.data.Xlsx
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput

/**
 * Importing members from a spreadsheet: a CSV file, or rows copied from a spreadsheet and pasted.
 * Step 1 explains the table and copies the column names; step 2 takes the table; "Check" shows
 * every problem by row before anything is saved; then the rows without problems are imported.
 */
@Composable
fun ImportScreen(
    form: MemberForm,
    everyone: List<Person>,
    busy: Boolean,
    result: ImportResult?,
    onImport: (List<ImportRow>) -> Unit,
    /** Checks the ready rows against answers already in the register (on the server). */
    onCheckRegister: suspend (ImportCheck) -> Result<ImportCheck> = { Result.success(it) },
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    // Kept in memory only: a whole table can be too big to keep across a screen rotation.
    var fileName by remember { mutableStateOf<String?>(null) }
    var fileTable by remember { mutableStateOf<List<List<String>>?>(null) }
    var pasted by remember { mutableStateOf("") }
    var check by remember { mutableStateOf<ImportCheck?>(null) }
    var status by remember { mutableStateOf<Int?>(null) }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val columns = listOf(stringResource(R.string.member_name)) + form.inUse.map { it.label } + stringResource(R.string.member_current_title)
    val nameColumns = setOf(stringResource(R.string.member_name).lowercase(), "full name", "name")
    val activeColumns = setOf(stringResource(R.string.member_current_title).lowercase(), "active member", "active")
    val yesWord = stringResource(R.string.yes)
    val noWord = stringResource(R.string.no)

    val chooseFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            // Excel (.xlsx) or a text table (CSV), told apart by the file's first bytes, not its name.
            fileTable = if (Xlsx.isXlsx(bytes)) Xlsx.read(bytes) else Table.parse(bytes.toString(Charsets.UTF_8))
            fileName = name ?: "?"
            check = null
            status = R.string.import_file_chosen
        }.onFailure { status = R.string.import_file_unreadable }
    }

    // After an import, the checked rows are done: checking again starts from the updated register.
    LaunchedEffect(result) { if (result != null && result.problem == null) check = null }

    Page {
        Heading(stringResource(R.string.import_heading))
        Paragraph(stringResource(R.string.import_intro))

        SectionTitle(stringResource(R.string.import_prepare_heading))
        Paragraph(stringResource(R.string.import_prepare_columns))
        Paragraph(stringResource(R.string.import_your_columns, columns.joinToString(", ")))
        Paragraph(stringResource(R.string.import_prepare_answers))
        OutlinedButton(
            onClick = {
                clipboard.setText(AnnotatedString(Table.line(columns)))
                status = R.string.import_columns_copied
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) { Text(stringResource(R.string.import_copy_columns)) }

        SectionTitle(stringResource(R.string.import_add_heading))
        if (fileName == null) {
            Button(
                onClick = { chooseFile.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text(stringResource(R.string.import_choose_file)) }
            TextInput(pasted, { pasted = it; check = null }, stringResource(R.string.import_paste),
                kind = InputKind.Lines, help = stringResource(R.string.import_paste_help), enabled = !busy)
        } else {
            Paragraph(stringResource(R.string.import_file_name, fileName.orEmpty()))
            TextButton(
                onClick = { fileName = null; fileTable = null; check = null; status = null },
                enabled = !busy,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(stringResource(R.string.import_remove_file)) }
        }
        status?.let { StatusText(stringResource(it), isError = it == R.string.import_file_unreadable || it == R.string.import_check_failed, Modifier.padding(horizontal = 4.dp)) }
        Button(
            onClick = {
                val table = fileTable ?: Table.parse(pasted)
                status = null
                check = null
                checking = true
                val inFile = MemberImport.check(form, table, everyone, nameColumns, activeColumns, setOf(yesWord), setOf(noWord))
                scope.launch {
                    onCheckRegister(inFile)
                        .onSuccess { check = it }
                        .onFailure { status = R.string.import_check_failed }
                    checking = false
                }
            },
            enabled = !busy && !checking && (fileTable != null || pasted.isNotBlank()),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) { Text(stringResource(R.string.import_check)) }

        if (checking) StatusText(stringResource(R.string.import_checking), isError = false)
        check?.let { found ->
            SectionTitle(stringResource(R.string.import_check_heading))
            when {
                found.noNameColumn -> StatusText(stringResource(R.string.import_no_name_column), isError = true)
                else -> StatusText(
                    if (found.rowsWithProblems == 0) stringResource(R.string.import_all_ready, found.ready.size)
                    else stringResource(R.string.import_some_ready, found.ready.size, found.rowsWithProblems),
                    isError = found.ready.isEmpty()
                )
            }
            if (found.unusedColumns.isNotEmpty()) {
                Paragraph(stringResource(R.string.import_unused_columns, found.unusedColumns.joinToString(", ")))
            }
            ProblemRows(found.problems)
            if (found.ready.isNotEmpty()) {
                Button(onClick = { onImport(found.ready) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.import_button, found.ready.size))
                }
            }
        }

        when {
            busy -> StatusText(stringResource(R.string.import_working), isError = false)
            result?.problem != null -> StatusText(stringResource(result.problem), isError = true)
            result != null -> {
                StatusText(
                    if (result.skipped.isEmpty()) stringResource(R.string.import_done, result.imported)
                    else stringResource(R.string.import_done_skipped, result.imported, result.skipped.size),
                    isError = false
                )
                ProblemRows(result.skipped)
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_members))
        }
    }
}

/** Each problem as one line: "Row 5: Island: Hithadu is not one of the choices." */
@Composable
private fun ProblemRows(problems: List<ImportProblem>) {
    if (problems.isEmpty()) return
    Section {
        Column {
            problems.forEachIndexed { index, problem ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    stringResource(R.string.import_row, problem.line, stringResource(problem.message, *problem.args.toTypedArray())),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
}
