package mv.mns.ngo.ui.reports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.R
import mv.mns.ngo.data.AnnualReport
import mv.mns.ngo.data.ReportImport
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.spoken
import mv.mns.ngo.ui.home.SharedContent

/**
 * A report written in Word, brought in section by section (owner, 2026-12-29): the file is read and shown first, each
 * section with the words found for it and whether they would replace words already there; headings matching no
 * section and sections not found are named. Nothing is saved until [onPut], with the sections and their words.
 */
@Composable
internal fun ReportImportPage(r: AnnualReport, busy: Boolean, notice: Notice?, onPut: (Map<String, String>) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    // "Not written yet" as the app writes it in each of its languages, whichever the report was saved in.
    val notWritten = remember { listOf("en", "dv").map { lang ->
        context.createConfigurationContext(android.content.res.Configuration(context.resources.configuration).apply {
            setLocale(java.util.Locale.forLanguageTag(lang)) }).getString(R.string.reports_not_written) }.toSet() }
    var fileName by rememberSaveable { mutableStateOf<String?>(null) }
    var read by remember { mutableStateOf<ReportImport.Read?>(null) }
    var unreadable by remember { mutableStateOf(false) }
    val chooseFile = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            val small = mutableSetOf<Int>()
            val paragraphs = SharedContent.docxParagraphs(bytes, small) ?: error("not a Word file")
            read = ReportImport.read(paragraphs, r.sections, notWritten, small)
            fileName = mv.mns.ngo.ui.chosenFileName(context, uri)
            unreadable = false
        }.onFailure { read = null; unreadable = true }
    }
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (unreadable) add(ClassicRow.Line("unreadable", stringResource(R.string.reports_import_unreadable), error = true, live = true))
        add(ClassicRow.Line("how", stringResource(R.string.reports_import_how)))
        fileName?.let { add(ClassicRow.Line("file", stringResource(R.string.import_file_name, it))) }
        add(ClassicRow.Action("choose", stringResource(if (read == null) R.string.import_choose_word else R.string.reports_import_other_file),
            if (read == null) ClassicRow.FILLED else ClassicRow.OUTLINED, enabled = !busy) { chooseFile.launch(arrayOf(SharedContent.DOCX)) })
        read?.let { found ->
            val replacing = found.texts.count { (id, words) -> r.text(id).isNotBlank() && r.text(id).trim() != words.trim() }
            add(ClassicRow.Heading("h-found", pluralStringResource(R.plurals.reports_import_found, found.texts.size, found.texts.size, r.sections.size)))
            r.sections.forEachIndexed { i, s ->
                val words = found.texts[s.id] ?: return@forEachIndexed
                val replaces = r.text(s.id).isNotBlank() && r.text(s.id).trim() != words.trim()
                val count = words.split(Regex("\\s+")).count { it.isNotBlank() }
                add(ClassicRow.Line("s-${s.id}", "${i + 1}. ${s.title}. " + listOfNotNull(
                    pluralStringResource(R.plurals.reports_import_words, count, count),
                    if (replaces) stringResource(R.string.reports_import_replaces) else null, previewOf(words)).joinToString(". "),
                    tone = if (replaces) ClassicRow.WARN else ClassicRow.GOOD))
            }
            if (found.notMatched.isNotEmpty()) {
                add(ClassicRow.Heading("h-unmatched", stringResource(R.string.reports_import_unmatched)))
                found.notMatched.forEachIndexed { i, h -> add(ClassicRow.Line("u-$i", h, tone = ClassicRow.WARN)) }
            }
            if (found.notFound.isNotEmpty()) {
                add(ClassicRow.Heading("h-missing", stringResource(R.string.reports_import_not_found)))
                r.sections.filter { it.id in found.notFound }.forEach { s -> add(ClassicRow.Line("m-${s.id}", "${r.sections.indexOf(s) + 1}. ${s.title}")) }
            }
            if (found.texts.isNotEmpty()) add(ClassicRow.Action("put",
                if (replacing > 0) pluralStringResource(R.plurals.reports_import_put_replacing, replacing, found.texts.size, replacing)
                else pluralStringResource(R.plurals.reports_import_put, found.texts.size, found.texts.size),
                ClassicRow.FILLED, enabled = !busy) { onPut(found.texts) })
        }
        add(ClassicRow.Action("back", stringResource(R.string.reports_back), onClick = onBack))
    }
    ClassicPage(top = { ReportHeading(stringResource(R.string.reports_import_heading)) }, rows = rows, focusId = if (read != null) "h-found" else null)
}
