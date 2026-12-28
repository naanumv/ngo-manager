package mv.mns.ngo.ui.inventory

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
import mv.mns.ngo.data.ImportSamples
import mv.mns.ngo.data.InventoryImport
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.Table
import mv.mns.ngo.data.Thing
import mv.mns.ngo.data.Xlsx
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.FileGuide
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.chosenFileName
import mv.mns.ngo.ui.members.ProblemRows
import mv.mns.ngo.ui.spoken

/**
 * Bringing in earlier records (owner, 2026-12-28), with the same steps as the other imports: the column names, a file
 * (a spreadsheet or a CSV) or pasted rows, Check, each thing in one sentence as its page will say it, then Bring in.
 * [progress]: which thing is being brought in, of how many, while it runs.
 */
@Composable
internal fun InventoryImportPage(
    existing: List<Thing>, members: List<Person>, myKey: String?, myName: String, today: String, busy: Boolean,
    progress: Pair<Int, Int>?, notice: Notice?, onImport: (List<InventoryImport.Ready>) -> Unit, onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var fileName by rememberSaveable { mutableStateOf<String?>(null) }
    var fileTable by remember { mutableStateOf<List<List<String>>?>(null) }
    var pasted by rememberSaveable { mutableStateOf("") }
    var table by remember { mutableStateOf<List<List<String>>?>(null) }
    var status by remember { mutableStateOf<Int?>(null) }
    // Who keeps what the sheet does not say: oneself by default, or anyone chosen.
    // A member, or a place or group written in (owner, 2026-12-28: "what is this list?"), as when adding a thing.
    var keeper by rememberSaveable { mutableStateOf(myKey.orEmpty()) }
    var keeperTyped by rememberSaveable { mutableStateOf("") }
    val memberChoices = members.map { it.id to it.name }.ifEmpty { listOfNotNull(myKey?.let { it to myName }) }
    val keeperKey = if (keeper == ELSEWHERE) Thing.otherKey(keeperTyped) else keeper
    val keeperName = if (keeper == ELSEWHERE) keeperTyped.trim() else memberChoices.firstOrNull { it.first == keeper }?.second.orEmpty()
    val keeperChosen = keeperName.isNotBlank()
    val chooseFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            fileTable = if (Xlsx.isXlsx(bytes)) Xlsx.read(bytes) else Table.parse(bytes.toString(Charsets.UTF_8))
            fileName = chosenFileName(context, uri)
            table = null
            status = R.string.import_file_chosen
        }.onFailure { fileTable = null; fileName = null; status = R.string.import_file_unreadable }
    }
    val earlier = stringResource(R.string.inventory_import_note)
    val check = remember(table, existing, members, keeperKey, keeperName) {
        table?.let { InventoryImport.check(it, existing, members, keeperKey, keeperName, today, earlier, myName) }
    }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { InventoryHeading(stringResource(R.string.inventory_import)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, paragraph) }
        progress?.let { (n, of) -> StatusText(stringResource(R.string.inventory_import_working, n, of), isError = false, paragraph) }
        Text(stringResource(R.string.inventory_import_intro), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        SectionTitle(stringResource(R.string.import_prepare_heading))
        Text(stringResource(R.string.inventory_import_columns), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        Text(stringResource(R.string.import_your_columns, InventoryImport.COLUMN_NAMES.joinToString(", ")), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        OutlinedButton(onClick = {
            clipboard.setText(AnnotatedString(Table.line(InventoryImport.COLUMN_NAMES)))
            status = R.string.import_columns_copied
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_copy_columns)) }
        FileGuide(ImportSamples.inventory(), "Inventory", stringResource(R.string.inventory_heading))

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
        Text(stringResource(R.string.inventory_import_keeper_help), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        DropDownChoice(stringResource(R.string.inventory_import_keeper), memberChoices + (ELSEWHERE to stringResource(R.string.inventory_someone_else)),
            keeper.ifEmpty { null }, enabled = !busy,
            error = if (check != null && check.unsaid > 0 && !keeperChosen) stringResource(R.string.inventory_import_keeper_needed) else null) { keeper = it }
        if (keeper == ELSEWHERE) TextInput(keeperTyped, { keeperTyped = it.take(120) }, stringResource(R.string.inventory_place_or_person),
            help = stringResource(R.string.inventory_place_or_person_help), enabled = !busy)
        Button(onClick = { status = null; table = fileTable ?: Table.parse(pasted) }, enabled = !busy && (fileTable != null || pasted.isNotBlank()),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_check)) }

        check?.let { c ->
            SectionTitle(stringResource(R.string.import_check_heading))
            if (c.missing.isNotEmpty()) {
                StatusText(stringResource(R.string.finance_import_missing, c.missing.joinToString(", ")), isError = true, paragraph)
                return@let
            }
            StatusText(pluralStringResource(R.plurals.inventory_import_ready, c.ready.size, c.ready.size), isError = false, paragraph)
            if (c.already.isNotEmpty()) StatusText(stringResource(R.string.inventory_import_already, c.already.joinToString(", ")), isError = false, paragraph)
            if (c.problems.isNotEmpty()) ProblemRows(c.problems)
            if (c.ready.isNotEmpty() && (c.unsaid == 0 || keeperChosen)) {
                // Each thing in one sentence: how many, by size, kept by whom (a member or a place), from where.
                Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        c.ready.forEach { r -> ReadySentence(r, members) }
                    }
                }
                Button(onClick = { onImport(c.ready) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(pluralStringResource(R.plurals.inventory_import_do, c.ready.size, c.ready.size))
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

@Composable
private fun ReadySentence(r: InventoryImport.Ready, members: List<Person>) {
    val t = r.thing
    val total = r.moves.sumOf { it.count }
    val keepers = r.moves.groupBy { it.to }.map { (key, parts) ->
        val who = stringResource(if (members.any { it.id == key }) R.string.inventory_import_member else R.string.inventory_import_place, parts.first().toName)
        val split = parts.filter { it.size.isNotEmpty() }.map { it.size to it.count }
        stringResource(R.string.inventory_holder_line, who, if (split.isEmpty()) countSaid(t, parts.sumOf { it.count }) else sizesSaid(split))
    }
    Text(listOfNotNull(
        t.name,
        if (t.single) stringResource(R.string.inventory_kept_alone) else stringResource(R.string.inventory_import_in_all, countSaid(t, total)),
        t.serial.ifBlank { null }?.let { stringResource(R.string.inventory_serial_said, it) },
        keepers.joinToString("; ").ifBlank { null },
        r.moves.map { it.source }.filter { it.isNotBlank() }.distinct().joinToString(", ").ifBlank { null }?.let { stringResource(R.string.inventory_from_source, it) },
        t.note.ifBlank { null }
    ).joinToString(". "), style = MaterialTheme.typography.bodyLarge)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** "A place or someone else", written in. */
private const val ELSEWHERE = "@else"
