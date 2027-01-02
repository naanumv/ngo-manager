package mv.mns.ngo.ui.activities

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.shownLines
import mv.mns.ngo.data.ActivityColumns
import mv.mns.ngo.data.ActivityImport
import mv.mns.ngo.data.ActivityImportCheck
import mv.mns.ngo.data.ActivityRow
import mv.mns.ngo.data.ActivitySettings
import mv.mns.ngo.data.ImportResult
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.Table
import mv.mns.ngo.data.Xlsx
import mv.mns.ngo.ui.inEveryLanguage
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.members.Paragraph
import mv.mns.ngo.ui.members.ProblemRows
import mv.mns.ngo.ui.members.ColumnMatches
import mv.mns.ngo.ui.members.FixInput
import mv.mns.ngo.ui.members.RowFixPage

/** English names that are always understood, whatever language the app is in. */
/**
 * Importing activities from a spreadsheet (turned on in Set up activities): the column names to
 * copy, an Excel or CSV file or pasted rows, a check that lists every problem by row, then the
 * rows without problems are imported.
 */
@Composable
fun ActivityImportScreen(
    settings: ActivitySettings,
    members: List<Person>,
    busy: Boolean,
    result: ImportResult?,
    onImport: (List<ActivityRow>) -> Unit,
    onBack: () -> Unit,
    /** The member form, so a member offered when fixing shows what the members list shows. */
    memberForm: mv.mns.ngo.data.MemberForm? = null,
    /** The activities already recorded (their rows are left out); null while they load, and checking waits. */
    existing: List<Activity>? = emptyList(),
    /** Everyone in People who is not a member, with their groups: a guest with one of their names is linked. */
    people: List<Pair<mv.mns.ngo.data.ActivityMember, String>> = emptyList()
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var fileName by remember { mutableStateOf<String?>(null) }
    var fileTable by remember { mutableStateOf<List<List<String>>?>(null) }
    var pasted by remember { mutableStateOf("") }
    var check by remember { mutableStateOf<ActivityImportCheck?>(null) }
    var status by remember { mutableStateOf<Int?>(null) }
    // The table being checked, with the person's fixes (rows fixed, columns matched, members chosen).
    var table by remember { mutableStateOf<List<List<String>>?>(null) }
    var chosenMembers by remember { mutableStateOf(emptyMap<Int, Map<String, String>>()) }
    // Rows maybe already recorded under another title that the person ticked to import anyway.
    var includeMaybe by remember { mutableStateOf(emptySet<Int>()) }
    var fixing by remember { mutableStateOf<Int?>(null) }
    var focusLine by remember { mutableStateOf<Int?>(null) }

    @Composable
    fun names(id: Int, vararg english: String) = (inEveryLanguage(id) + english).map { it.lowercase() }.toSet()
    val columns = ActivityColumns(
        date = names(R.string.activity_date, "date"),
        kind = names(R.string.activity_kind, "kind", "kind of activity"),
        involvement = names(R.string.activity_involvement, "how we were involved", "involvement"),
        partners = names(R.string.activity_partners, "partners", "partner"),
        place = names(R.string.activity_place, "place"),
        members = names(R.string.activity_members, "members who took part", "members"),
        guests = names(R.string.activity_guests, "guests from outside", "guests"),
        series = names(R.string.activity_series, "part of a series", "series"),
        title = names(R.string.activity_title, "short title", "title"),
        notes = names(R.string.activity_notes, "notes"),
        // Ready-made kinds and involvement in every language the app offers, then the organisation's own kinds.
        kindWords = ActivityImport.ENGLISH_KINDS + READY_KINDS.flatMap { (kind, id) -> inEveryLanguage(id).map { it.lowercase() to kind } } +
            settings.allKinds.associateBy { kindName(it).lowercase() },
        involvementWords = ActivityImport.ENGLISH_INVOLVEMENT +
            Activity.INVOLVEMENTS.flatMap { i -> inEveryLanguage(involvementWords(i)).map { it.lowercase() to i } },
        reached = names(R.string.activity_reach_heading, "people reached", "reached"),
        reachedBy = names(R.string.activity_reach_by_group, "reached by group")
    )
    val header = listOf(R.string.activity_date, R.string.activity_kind, R.string.activity_involvement, R.string.activity_partners,
        R.string.activity_place, R.string.activity_members, R.string.activity_guests, R.string.activity_series,
        R.string.activity_title, R.string.activity_notes, R.string.activity_reach_heading, R.string.activity_reach_by_group)
        .map { stringResource(it) } + settings.form.inUse.map { it.label }

    /** Checks [t]; after a fix, focus goes to the next row with a problem after [fixed]. */
    fun runCheck(t: List<List<String>>, fixed: Int? = null) {
        table = t
        status = null
        val found = ActivityImport.check(settings, t, members, columns, chosenMembers = chosenMembers, existing = existing.orEmpty(),
            people = people, includeMaybe = includeMaybe)
        check = found
        if (fixed != null) {
            val lines = found.problems.map { it.line }.distinct().sorted()
            focusLine = lines.firstOrNull { it > fixed } ?: lines.firstOrNull()
        }
    }

    // Once imported, the check is put away, so the same rows cannot be imported twice; checking again finds them recorded.
    LaunchedEffect(result) { if (result != null && result.problem == null) check = null }

    val shownTable = table
    val fixLine = fixing
    if (fixLine != null && shownTable != null) {
        val rowHeader = shownTable.first()
        val problems = check?.problems.orEmpty().filter { it.line == fixLine }
        // Names in the members cell that need the person to say who they are.
        val unclear = problems.filter { it.message == R.string.import_problem_unknown_member || it.message == R.string.import_problem_many_named }
            .mapNotNull { it.args.firstOrNull() }
        val chosen = remember(fixLine) { androidx.compose.runtime.mutableStateMapOf(*(chosenMembers[fixLine].orEmpty()).toList().toTypedArray()) }
        val kindNames = settings.allKinds.map { kindName(it) }
        val involvementNames = Activity.INVOLVEMENTS.map { stringResource(involvementWords(it)) }
        RowFixPage(
            line = fixLine,
            header = rowHeader,
            cells = shownTable.getOrNull(fixLine - 1).orEmpty(),
            problems = problems,
            inputFor = { index ->
                val column = rowHeader[index].trim()
                val field = settings.form.inUse.firstOrNull { it.isNamed(column) }
                when {
                    column.lowercase() in columns.kind -> FixInput.Choice(kindNames)
                    column.lowercase() in columns.involvement -> FixInput.Choice(involvementNames)
                    field?.type == mv.mns.ngo.data.FieldType.Choice -> FixInput.Choice((field.choices + field.choiceGroups.values.flatten()).distinct())
                    else -> FixInput.Text
                }
            },
            onSave = { cells ->
                chosenMembers = chosenMembers + (fixLine to chosen.toMap())
                fixing = null
                runCheck(shownTable.mapIndexed { i, row -> if (i == fixLine - 1) cells else row }, fixed = fixLine)
            },
            onCancel = { fixing = null; focusLine = fixLine },
            dateColumns = rowHeader.indices.filter { i -> rowHeader[i].trim().lowercase() in listOf("date", "day") ||
                settings.form.inUse.any { it.type == mv.mns.ngo.data.FieldType.Date && it.isNamed(rowHeader[i]) } }.toSet()
        ) {
            if (unclear.isNotEmpty()) {
                SectionTitle(stringResource(R.string.import_fix_who))
                Section {
                    unclear.forEachIndexed { index, name ->
                        if (index > 0) androidx.compose.material3.HorizontalDivider(color = androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant)
                        // Namesakes first (told apart by what the members list shows), then
                        // members sharing a word of the name, then everyone else A to Z.
                        val words = name.lowercase().split(' ').filter { it.length > 1 }
                        val candidates = members.sortedWith(
                            compareByDescending<Person> { it.name.equals(name, ignoreCase = true) }
                                .thenByDescending { p -> words.count { p.name.lowercase().contains(it) } }
                                .thenBy { it.name.lowercase() }
                        )
                        val leaveOut = stringResource(R.string.import_fix_leave_name_out)
                        mv.mns.ngo.ui.DropDownChoice(
                            label = stringResource(R.string.import_fix_who_is, name),
                            options = listOf("" to leaveOut, ActivityImport.AS_GUEST to stringResource(R.string.import_fix_as_guest, name)) + candidates.map { p ->
                                p.id to (listOfNotNull(p.name, memberDetail(p, memberForm, null)).joinToString(", "))
                            },
                            selected = chosen[name.lowercase()]
                        ) { chosen[name.lowercase()] = it }
                    }
                }
            }
        }
        return
    }
    fun missingColumns(t: List<List<String>>?): List<String> {
        val present = t?.firstOrNull().orEmpty().map { it.trim().lowercase() }.toSet()
        return header.filter { it.lowercase() !in present }
    }
    fun matchColumn(column: String, target: String) {
        val t = table ?: return
        runCheck(listOf(t.first().map { if (it.trim() == column) target else it }) + t.drop(1))
    }

    val chooseFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            fileTable = if (Xlsx.isXlsx(bytes)) Xlsx.read(bytes) else Table.parse(bytes.toString(Charsets.UTF_8))
            fileName = name ?: "?"
            check = null
            status = R.string.import_file_chosen
        }.onFailure { status = R.string.import_file_unreadable }
    }
    LaunchedEffect(result) { if (result != null && result.problem == null) check = null }

    Page(top = { Heading(stringResource(R.string.activity_import_heading)) }) {
        Paragraph(stringResource(R.string.activity_import_intro))
        Paragraph(stringResource(R.string.import_your_columns, header.joinToString(", ")))
        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(Table.line(header))); status = R.string.import_columns_copied },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_copy_columns)) }
        // The sample is in the export's columns, with members' names from the register so they are found.
        mv.mns.ngo.ui.FileGuide(mv.mns.ngo.data.ImportSamples.activities(settings.form, members.filter { it.current }.map { it.name }),
            "Activities", stringResource(R.string.activity_import_heading))

        SectionTitle(stringResource(R.string.import_add_heading))
        if (fileName == null) {
            Button(
                onClick = { chooseFile.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) },
                enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text(stringResource(R.string.import_choose_file)) }
            TextInput(pasted, { pasted = it; check = null }, stringResource(R.string.import_paste), kind = InputKind.Lines,
                help = stringResource(R.string.import_paste_help), enabled = !busy)
        } else {
            Paragraph(stringResource(R.string.import_file_name, fileName.orEmpty()))
            TextButton(onClick = { fileName = null; fileTable = null; check = null; status = null }, enabled = !busy,
                modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.import_remove_file)) }
        }
        status?.let { StatusText(stringResource(it), isError = it == R.string.import_file_unreadable, Modifier.padding(horizontal = 4.dp)) }
        Button(
            onClick = { chosenMembers = emptyMap(); focusLine = null; runCheck(fileTable ?: Table.parse(pasted)) },
            enabled = !busy && existing != null && (fileTable != null || pasted.isNotBlank()),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) { Text(stringResource(R.string.import_check)) }
        if (existing == null) StatusText(stringResource(R.string.activity_import_loading), isError = false)

        check?.let { found ->
            SectionTitle(stringResource(R.string.import_check_heading))
            if (found.missingColumns.isNotEmpty()) {
                StatusText(stringResource(R.string.activity_import_missing, found.missingColumns.joinToString(", ")), isError = true)
            } else {
                val rowsWithProblems = found.problems.map { it.line }.distinct().size
                StatusText(
                    if (rowsWithProblems == 0) pluralStringResource(R.plurals.activity_import_ready, found.ready.size, found.ready.size)
                    else stringResource(R.string.import_update_some, pluralStringResource(R.plurals.activity_import_ready, found.ready.size, found.ready.size), rowsWithProblems),
                    isError = found.ready.isEmpty()
                )
            }
            if (found.already.isNotEmpty()) {
                val range = stringResource(R.string.import_lines_range)
                StatusText(pluralStringResource(R.plurals.activity_import_already, found.already.size, found.already.size,
                    shownLines(found.already) { a, b -> String.format(range, a, b) }), isError = false)
                // Adding a few to a file imported before: the new ones named, so the person knows exactly what goes in.
                found.ready.forEach { row ->
                    Paragraph(stringResource(R.string.activity_import_new_row, row.line,
                        listOf(mv.mns.ngo.ui.Dates.shown(row.activity.date), kindName(row.activity.kind), row.activity.title).filter { it.isNotBlank() }.joinToString(", ")))
                }
            }
            // Maybe already recorded under another title (owner, 2026-12-06): left out unless ticked, both titles said.
            if (found.maybe.isNotEmpty() || includeMaybe.isNotEmpty()) {
                StatusText(pluralStringResource(R.plurals.activity_import_maybe, found.maybe.size, found.maybe.size), isError = false)
                (found.maybe.map { it.line to it } + includeMaybe.filter { l -> found.maybe.none { it.line == l } }.map { it to null }).sortedBy { it.first }
                    .forEach { (line, m) ->
                        val words = m?.let { stringResource(R.string.activity_import_maybe_row, line, it.title.ifBlank { "…" }, it.recorded.ifBlank { "…" }) }
                            ?: stringResource(R.string.activity_import_maybe_chosen, line)
                        mv.mns.ngo.ui.CheckRow(words, null, line in includeMaybe, !busy) { on ->
                            includeMaybe = if (on) includeMaybe + line else includeMaybe - line
                            table?.let { runCheck(it) }
                        }
                    }
            }
            // Guests found in People by their names and linked, said so they can be corrected on the activity.
            if (found.linkedGuests.isNotEmpty()) {
                val res = androidx.compose.ui.platform.LocalContext.current.resources
                StatusText(stringResource(R.string.activity_import_guests_linked,
                    found.linkedGuests.joinToString("; ") { (line, who) -> res.getString(R.string.activity_import_row_said, line, who) }), isError = false)
            }
            ColumnMatches(found.unusedColumns, missingColumns(table), !busy, ::matchColumn)
            ProblemRows(found.problems, onFix = { fixing = it }, focusLine = focusLine)
            if (found.ready.isNotEmpty()) {
                Button(onClick = { onImport(found.ready) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(pluralStringResource(R.plurals.activity_import_button, found.ready.size, found.ready.size))
                }
            }
        }
        when {
            busy -> StatusText(stringResource(R.string.import_working), isError = false)
            result?.problem != null -> StatusText(stringResource(result.problem), isError = true)
            result != null -> StatusText(pluralStringResource(R.plurals.activity_imported, result.imported, result.imported), isError = false)
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_activities))
        }
    }
}

@Composable
private fun involvementWords(involvement: String): Int = when (involvement) {
    Activity.ATTENDED -> R.string.involvement_attended
    Activity.TOOK_PART -> R.string.involvement_took_part
    else -> R.string.involvement_held
}
