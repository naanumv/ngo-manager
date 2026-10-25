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
import mv.mns.ngo.data.ActivityColumns
import mv.mns.ngo.data.ActivityImport
import mv.mns.ngo.data.ActivityImportCheck
import mv.mns.ngo.data.ActivityRow
import mv.mns.ngo.data.ActivitySettings
import mv.mns.ngo.data.ImportResult
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.Table
import mv.mns.ngo.data.Xlsx
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.members.Paragraph
import mv.mns.ngo.ui.members.ProblemRows

/** English names that are always understood, whatever language the app is in. */
private val ENGLISH_KINDS = mapOf(
    "meeting" to "@meeting", "workshop" to "@workshop", "training" to "@training", "awareness programme" to "@awareness",
    "awareness" to "@awareness", "event" to "@event", "visit" to "@visit", "other" to "@other"
)
private val ENGLISH_INVOLVEMENT = mapOf(
    "we held it" to Activity.HELD, "held" to Activity.HELD, "we attended" to Activity.ATTENDED, "attended" to Activity.ATTENDED,
    "we took part" to Activity.TOOK_PART, "took part" to Activity.TOOK_PART
)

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
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var fileName by remember { mutableStateOf<String?>(null) }
    var fileTable by remember { mutableStateOf<List<List<String>>?>(null) }
    var pasted by remember { mutableStateOf("") }
    var check by remember { mutableStateOf<ActivityImportCheck?>(null) }
    var status by remember { mutableStateOf<Int?>(null) }

    @Composable
    fun names(id: Int, vararg english: String) = (listOf(stringResource(id)) + english).map { it.lowercase() }.toSet()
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
        kindWords = ENGLISH_KINDS + settings.allKinds.associateBy { kindName(it).lowercase() },
        involvementWords = ENGLISH_INVOLVEMENT + Activity.INVOLVEMENTS.associateBy { involvementWords(it).lowercase() }
    )
    val header = listOf(R.string.activity_date, R.string.activity_kind, R.string.activity_involvement, R.string.activity_partners,
        R.string.activity_place, R.string.activity_members, R.string.activity_guests, R.string.activity_series,
        R.string.activity_title, R.string.activity_notes).map { stringResource(it) } + settings.form.inUse.map { it.label }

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
            onClick = { status = null; check = ActivityImport.check(settings, fileTable ?: Table.parse(pasted), members, columns) },
            enabled = !busy && (fileTable != null || pasted.isNotBlank()),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) { Text(stringResource(R.string.import_check)) }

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
            if (found.unusedColumns.isNotEmpty()) Paragraph(stringResource(R.string.import_unused_columns, found.unusedColumns.joinToString(", ")))
            ProblemRows(found.problems)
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
private fun involvementWords(involvement: String): String = stringResource(
    when (involvement) {
        Activity.ATTENDED -> R.string.involvement_attended
        Activity.TOOK_PART -> R.string.involvement_took_part
        else -> R.string.involvement_held
    }
)
