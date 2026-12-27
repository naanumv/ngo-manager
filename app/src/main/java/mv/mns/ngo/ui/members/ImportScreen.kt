package mv.mns.ngo.ui.members

import mv.mns.ngo.ui.inEveryLanguage
import mv.mns.ngo.ui.shown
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
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.Table
import mv.mns.ngo.data.Xlsx
import mv.mns.ngo.data.MemberUpdate
import mv.mns.ngo.data.UpdateCheck
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.RadioChoices
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.pluralStringResource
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
    onBack: () -> Unit,
    /** Every member with all their answers, for "Update existing members". */
    loadAnswers: suspend () -> Result<List<Pair<Person, Map<String, Any>>>> = { Result.success(everyone.map { it to it.listValues }) },
    onUpdate: (List<MemberUpdate>) -> Unit = {}
) {
    // "add": new members; "update": answers of members already in the register.
    var mode by rememberSaveable { mutableStateOf("add") }
    var replace by rememberSaveable { mutableStateOf(false) }
    var updateCheck by remember { mutableStateOf<UpdateCheck?>(null) }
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
    // The table being checked, with the person's fixes in it (rows fixed in the app, columns matched).
    var table by remember { mutableStateOf<List<List<String>>?>(null) }
    var allowSameName by remember { mutableStateOf(emptySet<Int>()) }
    var fixing by remember { mutableStateOf<Int?>(null) }
    var focusLine by remember { mutableStateOf<Int?>(null) }

    val joinedWord = stringResource(R.string.member_joined_on)
    val leftWord = stringResource(R.string.member_left_on)
    val columns = listOf(stringResource(R.string.member_name)) + form.inUse.map { it.label } + stringResource(R.string.member_current_title) +
        joinedWord + leftWord
    // The built-in columns are read in every language the app offers, whatever language is chosen now.
    val joinedColumns = MemberImport.JOINED_COLUMNS + inEveryLanguage(R.string.member_joined_on).map { it.lowercase() }
    val leftColumns = MemberImport.LEFT_COLUMNS + inEveryLanguage(R.string.member_left_on).map { it.lowercase() }
    val nameColumns = setOf("full name", "name") + inEveryLanguage(R.string.member_name).map { it.lowercase() }
    val activeColumns = setOf("active member", "active") + inEveryLanguage(R.string.member_current_title).map { it.lowercase() }
    val yesWord = stringResource(R.string.yes)
    val noWord = stringResource(R.string.no)
    val yesWords = inEveryLanguage(R.string.yes)
    val noWords = inEveryLanguage(R.string.no)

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

    /** Checks [t]; after a fix, focus goes to the next row with a problem after [fixed]. */
    fun runCheck(t: List<List<String>>, fixed: Int? = null) {
        table = t
        status = null
        check = null
        updateCheck = null
        checking = true
        scope.launch {
            if (mode == "update") {
                loadAnswers()
                    .onSuccess { updateCheck = MemberImport.checkUpdate(form, t, it, nameColumns, replace, yesWords, noWords, joinedColumns, leftColumns) }
                    .onFailure { status = R.string.import_check_failed }
            } else {
                onCheckRegister(MemberImport.check(form, t, everyone, nameColumns, activeColumns, yesWords, noWords, allowSameName,
                    joinedColumns, leftColumns))
                    .onSuccess { check = it }
                    .onFailure { status = R.string.import_check_failed }
            }
            checking = false
            if (fixed != null) {
                val lines = (check?.problems ?: updateCheck?.problems).orEmpty().map { it.line }.distinct().sorted()
                focusLine = lines.firstOrNull { it > fixed } ?: lines.firstOrNull()
            }
        }
    }

    val shownTable = table
    val fixLine = fixing
    if (fixLine != null && shownTable != null) {
        val header = shownTable.first()
        val problems = (check?.problems ?: updateCheck?.problems).orEmpty().filter { it.line == fixLine }
        val sameName = problems.any { it.message == R.string.import_problem_same_name_in_file }
        var differentPerson by remember(fixLine) { mutableStateOf(fixLine in allowSameName) }
        RowFixPage(
            line = fixLine,
            header = header,
            cells = shownTable.getOrNull(fixLine - 1).orEmpty(),
            problems = problems,
            inputFor = { index ->
                val column = header[index].trim()
                val field = form.inUse.firstOrNull { it.isNamed(column) }
                when {
                    column.lowercase() in activeColumns || field?.type == mv.mns.ngo.data.FieldType.YesNo -> FixInput.Choice(listOf(yesWord, noWord))
                    field?.type == mv.mns.ngo.data.FieldType.Choice ->
                        FixInput.Choice((field.choices + field.choiceGroups.values.flatten()).distinct())
                    else -> FixInput.Text
                }
            },
            onSave = { cells ->
                allowSameName = if (differentPerson) allowSameName + fixLine else allowSameName - fixLine
                fixing = null
                runCheck(shownTable.mapIndexed { i, row -> if (i == fixLine - 1) cells else row }, fixed = fixLine)
            },
            onCancel = { fixing = null; focusLine = fixLine },
            dateColumns = header.indices.filter { i -> form.inUse.any { it.type == mv.mns.ngo.data.FieldType.Date && it.isNamed(header[i]) } }.toSet()
        ) {
            if (sameName) {
                Section {
                    CheckRow(stringResource(R.string.import_fix_different_person), stringResource(R.string.import_fix_different_person_help),
                        differentPerson) { differentPerson = it }
                }
            }
        }
        return
    }
    // Columns the table lacks, offered for a column the app did not recognise.
    fun missingColumns(t: List<List<String>>?): List<String> {
        val present = t?.firstOrNull().orEmpty().map { it.trim().lowercase() }.toSet()
        return columns.filter { it.lowercase() !in present }
    }
    fun matchColumn(column: String, target: String) {
        val t = table ?: return
        runCheck(listOf(t.first().map { if (it.trim() == column) target else it }) + t.drop(1))
    }

    // After an import, the checked rows are done: checking again starts from the updated register.
    LaunchedEffect(result) { if (result != null && result.problem == null) { check = null; updateCheck = null } }

    Page {
        Heading(stringResource(R.string.import_heading))
        Paragraph(stringResource(R.string.import_intro))
        Section {
            RadioChoices(
                label = stringResource(R.string.import_mode),
                options = listOf("add" to stringResource(R.string.import_mode_add), "update" to stringResource(R.string.import_mode_update)),
                selected = mode,
                enabled = !busy && !checking
            ) { mode = it; check = null; updateCheck = null }
            if (mode == "update") {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(stringResource(R.string.import_replace_title), stringResource(R.string.import_replace_description), replace,
                    !busy && !checking) { replace = it; updateCheck = null }
            }
        }

        SectionTitle(stringResource(R.string.import_prepare_heading))
        Paragraph(stringResource(if (mode == "update") R.string.import_prepare_update else R.string.import_prepare_columns))
        Paragraph(stringResource(R.string.import_your_columns, columns.joinToString(", ")))
        Paragraph(stringResource(R.string.import_prepare_answers))
        OutlinedButton(
            onClick = {
                clipboard.setText(AnnotatedString(Table.line(columns)))
                status = R.string.import_columns_copied
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) { Text(stringResource(R.string.import_copy_columns)) }
        if (mode != "update") mv.mns.ngo.ui.FileGuide(mv.mns.ngo.data.ImportSamples.members(columns, form, yesWord), "Members",
            stringResource(R.string.import_heading))

        SectionTitle(stringResource(R.string.import_add_heading))
        if (fileName == null) {
            Button(
                onClick = { chooseFile.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text(stringResource(R.string.import_choose_file)) }
            TextInput(pasted, { pasted = it; check = null; updateCheck = null }, stringResource(R.string.import_paste),
                kind = InputKind.Lines, help = stringResource(R.string.import_paste_help), enabled = !busy)
        } else {
            Paragraph(stringResource(R.string.import_file_name, fileName.orEmpty()))
            TextButton(
                onClick = { fileName = null; fileTable = null; check = null; updateCheck = null; status = null },
                enabled = !busy,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(stringResource(R.string.import_remove_file)) }
        }
        status?.let { StatusText(stringResource(it), isError = it == R.string.import_file_unreadable || it == R.string.import_check_failed, Modifier.padding(horizontal = 4.dp)) }
        Button(
            onClick = { allowSameName = emptySet(); focusLine = null; runCheck(fileTable ?: Table.parse(pasted)) },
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
            ColumnMatches(found.unusedColumns, missingColumns(table), !busy && !checking, ::matchColumn)
            // Members already in the register: left out, said by row; each can still come in as a different person.
            if (found.alreadyIn.isNotEmpty()) {
                val range = stringResource(R.string.import_lines_range)
                Paragraph(pluralStringResource(R.plurals.import_already_in, found.alreadyIn.size, found.alreadyIn.size,
                    mv.mns.ngo.data.shownLines(found.alreadyIn.map { it.first }) { a, b -> String.format(range, a, b) }))
                found.alreadyIn.forEach { (line, name) ->
                    TextButton(onClick = { allowSameName = allowSameName + line; runCheck(table ?: return@TextButton, fixed = line) },
                        enabled = !busy && !checking, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.import_already_someone_else, line, name))
                    }
                }
            }
            // Names written like a member's (another spelling): maybe already in; left out unless said to be someone else.
            if (found.maybeIn.isNotEmpty()) {
                Paragraph(pluralStringResource(R.plurals.import_maybe_in, found.maybeIn.size, found.maybeIn.size))
                found.maybeIn.forEach { (line, name, member) ->
                    TextButton(onClick = { allowSameName = allowSameName + line; runCheck(table ?: return@TextButton, fixed = line) },
                        enabled = !busy && !checking, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.import_maybe_someone_else, line, name, member))
                    }
                }
            }
            ProblemRows(found.problems, onFix = { fixing = it }, focusLine = focusLine)
            if (found.ready.isNotEmpty()) {
                Button(onClick = { onImport(found.ready) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.import_button, found.ready.size))
                }
            }
        }

        updateCheck?.let { found ->
            SectionTitle(stringResource(R.string.import_check_heading))
            if (found.noKeyColumn) {
                StatusText(stringResource(R.string.import_no_key_column), isError = true)
            } else {
                val rowsWithProblems = found.problems.map { it.line }.distinct().size
                StatusText(
                    if (rowsWithProblems == 0) pluralStringResource(R.plurals.import_update_ready, found.updates.size, found.updates.size)
                    else stringResource(R.string.import_update_some, pluralStringResource(R.plurals.import_update_ready, found.updates.size, found.updates.size), rowsWithProblems),
                    isError = found.updates.isEmpty()
                )
                Paragraph(stringResource(R.string.import_found_by, found.keyColumn.orEmpty()))
            }
            ColumnMatches(found.unusedColumns, missingColumns(table), !busy && !checking, ::matchColumn)
            UpdateRows(form, found.updates)
            ProblemRows(found.problems, onFix = { fixing = it }, focusLine = focusLine)
            if (found.updates.isNotEmpty()) {
                Button(onClick = { onUpdate(found.updates) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(pluralStringResource(R.plurals.import_update_button, found.updates.size, found.updates.size))
                }
            }
        }

        when {
            busy -> StatusText(stringResource(R.string.import_working), isError = false)
            result?.problem != null -> StatusText(stringResource(result.problem), isError = true)
            result != null -> {
                StatusText(
                    when {
                        mode == "update" && result.skipped.isEmpty() -> pluralStringResource(R.plurals.import_updated, result.imported, result.imported)
                        mode == "update" -> stringResource(R.string.import_done_skipped_update,
                            pluralStringResource(R.plurals.import_updated, result.imported, result.imported), result.skipped.size)
                        result.skipped.isEmpty() -> stringResource(R.string.import_done, result.imported)
                        else -> stringResource(R.string.import_done_skipped, result.imported, result.skipped.size)
                    },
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

/** Each member an update changes, as one line: "Row 2, Aminath Ali: Email: a@b.mv; Phone: 7771234 → 7779999". */
@Composable
private fun UpdateRows(form: MemberForm, updates: List<MemberUpdate>) {
    if (updates.isEmpty()) return
    Section {
        Column {
            updates.forEachIndexed { index, update ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val parts = update.changes.mapNotNull { (id, value) ->
                    // The built-in dates, named as the form names them.
                    if (id == MemberImport.JOINED || id == MemberImport.LEFT) {
                        val label = stringResource(if (id == MemberImport.JOINED) R.string.member_joined_on else R.string.member_left_on)
                        val old = (if (id == MemberImport.JOINED) update.person.joinedOn else update.person.leftOn).ifEmpty { null }
                        return@mapNotNull if (old == null) stringResource(R.string.import_change_added, label, Dates.shown(value.toString()))
                        else stringResource(R.string.import_change_replaced, label, Dates.shown(old), Dates.shown(value.toString()))
                    }
                    val field = form.field(id) ?: return@mapNotNull null
                    val new = shownValue(field, value).orEmpty()
                    val old = shownValue(field, update.before[id])
                    if (old == null) stringResource(R.string.import_change_added, field.shown, new)
                    else stringResource(R.string.import_change_replaced, field.shown, old, new)
                }
                Text(
                    stringResource(R.string.import_update_row, update.line, update.person.name, parts.joinToString("; ")),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
internal fun Paragraph(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
}
