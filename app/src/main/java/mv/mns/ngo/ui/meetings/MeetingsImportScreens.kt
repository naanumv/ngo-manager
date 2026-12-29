package mv.mns.ngo.ui.meetings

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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.MeetingsImport
import mv.mns.ngo.data.Table
import mv.mns.ngo.data.Xlsx
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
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

/**
 * Importing a group's past meetings (owner, 2026-11-08), with the same steps as the other imports: the column names
 * to copy, a file or pasted rows, Check, then each meeting as it will read before anything is saved. Unknown columns
 * are matched by the person; rows that cannot be read are listed with why; meetings already recorded are skipped.
 */
@Composable
internal fun MeetingsImportPage(
    group: Group,
    people: List<Pair<String, String>>,
    existing: List<Meeting>,
    importId: String,
    today: String,
    busy: Boolean,
    notice: Notice?,
    /** How many were in the committee on a day, given those marked at the meeting (its records of who joined and left). */
    membersOn: (date: String, marked: List<String>) -> Int,
    /** The meetings as they will read (its minutes), for "Read it". */
    minutesOf: (Meeting) -> List<String>,
    newId: () -> String,
    onImport: (List<Meeting>) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var fileName by rememberSaveable { mutableStateOf<String?>(null) }
    var fileTable by remember { mutableStateOf<List<List<String>>?>(null) }
    var pasted by rememberSaveable { mutableStateOf("") }
    var table by remember { mutableStateOf<List<List<String>>?>(null) }
    var status by remember { mutableStateOf<Int?>(null) }
    var columnsMatched by remember { mutableStateOf(mapOf<String, String>()) }
    // Who each name is, as chosen here (by its simple form).
    var whoChosen by remember { mutableStateOf(mapOf<String, String>()) }
    // A meeting opened to read as it will be kept, and the row to come back to.
    var reading by remember { mutableStateOf<MeetingsImport.Row?>(null) }
    var backTo by remember { mutableStateOf<Int?>(null) }
    val chooseFile = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            fileTable = if (Xlsx.isXlsx(bytes)) Xlsx.read(bytes) else Table.parse(bytes.toString(Charsets.UTF_8))
            fileName = mv.mns.ngo.ui.chosenFileName(context, uri)
            table = null
            status = R.string.import_file_chosen
        }.onFailure { fileTable = null; fileName = null; status = R.string.import_file_unreadable }
    }
    // The ids stay the same while the page is open, so checking again does not change the meetings.
    val ids = remember { mutableMapOf<Int, String>() }
    fun checked(cols: Map<String, String>) = table?.let { t ->
        var row = 0
        MeetingsImport.check(t, people, existing, importId, today, group.meetingsAudience, newId = { ids.getOrPut(row++) { newId() } }, columns = cols, membersOn = membersOn,
            chosen = whoChosen)
    }
    val check = checked(columnsMatched)
    val unknownColumns = checked(emptyMap())?.unknownColumns.orEmpty()

    reading?.let { row ->
        BackHandler { backTo = row.line; reading = null }
        MinutesPage(stringResource(R.string.meetings_import_row, row.line), minutesOf(row.meeting),
            if (row.notInGroup.isEmpty()) null else stringResource(R.string.meetings_import_not_in_group, row.notInGroup.joinToString(", ")),
            onBack = { backTo = row.line; reading = null })
        return
    }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { Heading(stringResource(R.string.meetings_import_heading, group.shownName)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, paragraph) }
        Text(stringResource(R.string.meetings_import_intro), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        SectionTitle(stringResource(R.string.import_prepare_heading))
        Text(stringResource(R.string.meetings_import_columns), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        Text(stringResource(R.string.import_your_columns, MeetingsImport.COLUMN_NAMES.joinToString(", ")), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        OutlinedButton(onClick = {
            clipboard.setText(AnnotatedString(Table.line(MeetingsImport.COLUMN_NAMES)))
            status = R.string.import_columns_copied
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_copy_columns)) }
        // The group's own people are those present in the sample, so it imports as it is.
        mv.mns.ngo.ui.FileGuide(mv.mns.ngo.data.ImportSamples.meetings(people.map { it.second }), "Meetings",
            stringResource(R.string.meetings_import_heading, group.shownName))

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
        Button(onClick = { status = null; ids.clear(); table = fileTable ?: Table.parse(pasted) },
            enabled = !busy && (fileTable != null || pasted.isNotBlank()),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_check)) }

        check?.let { c ->
            SectionTitle(stringResource(R.string.import_check_heading))
            // Columns it does not know: each matched to what it holds, or left out (never guessed).
            if (unknownColumns.isNotEmpty()) {
                Text(stringResource(R.string.finance_import_unknown_columns), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
                Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        unknownColumns.forEach { name ->
                            val key = name.trim().lowercase()
                            DropDownChoice(stringResource(R.string.finance_import_column_is, name),
                                listOf("" to stringResource(R.string.finance_import_column_leave)) + MeetingsImport.COLUMN_NAMES.map { it to it },
                                columnsMatched[key] ?: "", !busy) { chosen -> columnsMatched = columnsMatched + (key to chosen) }
                        }
                    }
                }
            }
            if (c.missing.isNotEmpty()) {
                StatusText(stringResource(R.string.finance_import_missing, c.missing.joinToString(", ")), isError = true, paragraph)
                return@let
            }
            // Each name not written exactly as one of the group: a close spelling chosen already (check it), the others
            // chosen here, closest first; a guest is kept as written (owner, 2026-12-29: the members import asks this too).
            if (c.who.isNotEmpty()) {
                SectionTitle(stringResource(R.string.class_import_who))
                Text(stringResource(R.string.meetings_import_who_intro), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
                val asWritten = stringResource(R.string.meetings_import_keep_as_written)
                Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        c.who.forEach { (name, key) ->
                            val closest = people.sortedByDescending { mv.mns.ngo.data.ClassAttendanceImport.closeness(name, it.second) }
                            DropDownChoice(stringResource(R.string.import_fix_who_is, name),
                                closest + (MeetingsImport.AS_WRITTEN to asWritten), key ?: MeetingsImport.AS_WRITTEN, !busy) { chosen ->
                                whoChosen = whoChosen + (MeetingsImport.simple(name) to chosen)
                            }
                        }
                    }
                }
            }
            StatusText(pluralStringResource(R.plurals.meetings_import_ready, c.ready.size, c.ready.size), isError = false, paragraph)
            if (c.problems.isNotEmpty()) mv.mns.ngo.ui.members.ProblemRows(c.problems)
            if (c.duplicates.isNotEmpty()) StatusText(stringResource(R.string.meetings_import_duplicates, c.duplicates.joinToString(", ")), isError = false, paragraph)
            // Each meeting in one sentence, and "Read it" to hear it as it will be kept.
            if (c.ready.isNotEmpty()) {
                Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        c.ready.forEach { row -> androidx.compose.runtime.key(row.line) {
                            val m = row.meeting
                            // Back from reading a meeting, focus returns to its "Read it" button.
                            val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                            androidx.compose.runtime.LaunchedEffect(backTo) { if (backTo == row.line) runCatching { focus.requestFocus() } }
                            Text(listOfNotNull(
                                stringResource(R.string.meetings_import_row, row.line),
                                listOf(Dates.shown(m.date), listOf(m.time, m.endTime).filter { it.isNotEmpty() }.joinToString("–")).filter { it.isNotEmpty() }.joinToString(", "),
                                pluralStringResource(R.plurals.meeting_present_only, m.present.size, m.present.size),
                                if (row.notInGroup.isEmpty()) null else stringResource(R.string.meetings_import_not_in_group, row.notInGroup.joinToString(", ")),
                                pluralStringResource(R.plurals.meetings_import_agenda, m.agenda.size, m.agenda.size),
                                pluralStringResource(R.plurals.meeting_decisions_count, m.decisions.size, m.decisions.size)
                            ).joinToString(". "), style = MaterialTheme.typography.bodyLarge)
                            OutlinedButton(onClick = { reading = row }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                .focusRequester(focus)) {
                                Text(stringResource(R.string.meetings_import_read, row.line))
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        } }
                    }
                }
                Button(onClick = { onImport(c.ready.map { it.meeting }) }, enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(pluralStringResource(R.plurals.meetings_import_do, c.ready.size, c.ready.size))
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** The imports done, newest first, each undone together (asked again first). */
@Composable
internal fun MeetingImportsPage(
    group: Group,
    batches: List<Triple<String, String, List<Meeting>>>,
    busy: Boolean,
    notice: Notice?,
    onUndo: (List<Meeting>) -> Unit,
    onBack: () -> Unit
) {
    var asking by remember { mutableStateOf<String?>(null) }
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("intro", stringResource(R.string.meetings_imports_intro)))
        if (batches.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.meetings_imports_none), tone = ClassicRow.EMPTY))
        batches.forEach { (id, on, list) ->
            add(ClassicRow.Heading("h-$id", stringResource(R.string.meetings_imports_done_on, Dates.shown(on.ifEmpty { list.first().date }))))
            add(ClassicRow.Line("w-$id", pluralStringResource(R.plurals.meetings_imports_what, list.size, list.size,
                Dates.shown(list.first().date), Dates.shown(list.last().date))))
            if (asking != id) {
                add(ClassicRow.Action("u-$id", stringResource(R.string.meetings_imports_undo), ClassicRow.OUTLINED, enabled = !busy) { asking = id })
            } else {
                add(ClassicRow.Line("s-$id", pluralStringResource(R.plurals.meetings_imports_sure, list.size, list.size), error = true, live = true))
                add(ClassicRow.Action("y-$id", stringResource(R.string.meetings_imports_undo_yes), ClassicRow.DANGER, enabled = !busy) { asking = null; onUndo(list) })
                add(ClassicRow.Action("k-$id", stringResource(R.string.meetings_imports_keep), enabled = !busy) { asking = null })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_meetings), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.meetings_imports_heading, group.shownName)) }, rows = rows, focusId = asking?.let { "s-$it" })
}
