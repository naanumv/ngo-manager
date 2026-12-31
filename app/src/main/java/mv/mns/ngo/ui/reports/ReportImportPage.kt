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
 * section are kept inside the section they are in and named, and sections not found are named. Nothing is saved until [onPut], with the sections and their words.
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
            if (found.keptInside.isNotEmpty()) {
                add(ClassicRow.Heading("h-kept", stringResource(R.string.reports_import_kept_heading)))
                found.keptInside.forEachIndexed { i, (h, id) ->
                    val at = r.sections.indexOfFirst { it.id == id }
                    add(ClassicRow.Line("k-$i", stringResource(R.string.reports_import_kept_inside, h, "${at + 1}. ${r.sections[at].title}")))
                }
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

/**
 * A past year's report written in Word, brought in as it was written (owner, 2026-12-31): read and shown first, each
 * part with its heading and how many words, the page headings taken out as repeats named, and the words counted, so
 * the person can see nothing is missing; then kept, with [onKeep], as that year's finished report for members to read.
 * [titles]: the organisation's sections, to know where the report's sections start ([mv.mns.ngo.data.PastReport]);
 * [taken]: years already in the app, never written over.
 */
@Composable
internal fun PastReportImportPage(titles: List<String>, taken: Set<String>, busy: Boolean, notice: Notice?,
                                  onKeep: (mv.mns.ngo.data.PublishedReport) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var fileName by rememberSaveable { mutableStateOf<String?>(null) }
    var read by remember { mutableStateOf<mv.mns.ngo.data.PastReport.Read?>(null) }
    var unreadable by remember { mutableStateOf(false) }
    val thisYear = mv.mns.ngo.data.Conditions.today().take(4).toInt()
    var year by rememberSaveable { mutableStateOf(thisYear - 1) }
    val chooseFile = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            val small = mutableSetOf<Int>()
            val bold = mutableSetOf<Int>()
            val paragraphs = SharedContent.docxParagraphs(bytes, small, bold) ?: error("not a Word file")
            val found = mv.mns.ngo.data.PastReport.read(paragraphs, titles, small, bold)
            if (found.parts.isEmpty()) error("no words")
            read = found
            // The year the report names, when it is a past one.
            found.year?.toIntOrNull()?.takeIf { it < thisYear }?.let { year = it }
            fileName = mv.mns.ngo.ui.chosenFileName(context, uri)
            unreadable = false
        }.onFailure { read = null; unreadable = true }
    }
    val title = stringResource(R.string.reports_year_title, year.toString())
    val marker = stringResource(R.string.reports_past_marker, mv.mns.ngo.ui.Dates.shown(mv.mns.ngo.data.Conditions.today()))
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (unreadable) add(ClassicRow.Line("unreadable", stringResource(R.string.reports_import_unreadable), error = true, live = true))
        add(ClassicRow.Line("how", stringResource(R.string.reports_past_how)))
        fileName?.let { add(ClassicRow.Line("file", stringResource(R.string.import_file_name, it))) }
        add(ClassicRow.Action("choose", stringResource(if (read == null) R.string.import_choose_word else R.string.reports_import_other_file),
            if (read == null) ClassicRow.FILLED else ClassicRow.OUTLINED, enabled = !busy) { chooseFile.launch(arrayOf(SharedContent.DOCX)) })
        read?.let { found ->
            val words = found.wordsKept
            add(ClassicRow.Heading("h-found", pluralStringResource(R.plurals.reports_past_sections, found.parts.size, found.parts.size) + ", " +
                pluralStringResource(R.plurals.reports_import_words, words, words)))
            found.parts.forEachIndexed { i, (heading, text) ->
                val count = mv.mns.ngo.data.PastReport.count(text)
                add(ClassicRow.Line("p$i", heading + ". " + listOfNotNull(pluralStringResource(R.plurals.reports_import_words, count, count),
                    previewOf(text).takeIf { text.isNotBlank() }).joinToString(". "), tone = ClassicRow.GOOD))
            }
            // What was taken out, named, so nothing leaves unseen (owner's rule for documents: name what is not carried over).
            found.repeated.entries.forEachIndexed { i, (line, times) ->
                add(ClassicRow.Line("r$i", pluralStringResource(R.plurals.reports_past_repeated, times, line, times), tone = ClassicRow.WARN))
            }
            add(ClassicRow.Heading("h-year", stringResource(R.string.reports_past_year, year.toString())))
            add(ClassicRow.Action("earlier", stringResource(R.string.reports_past_earlier), ClassicRow.OUTLINED, enabled = !busy) { year -= 1 })
            if (year < thisYear - 1) add(ClassicRow.Action("later", stringResource(R.string.reports_past_later), ClassicRow.OUTLINED, enabled = !busy) { year += 1 })
            when {
                year.toString() in taken -> add(ClassicRow.Line("taken", stringResource(R.string.reports_past_taken, year.toString()), error = true, live = true))
                found.parts.size > mv.mns.ngo.data.PublishedReport.MOST_PARTS ->
                    add(ClassicRow.Line("too-many", stringResource(R.string.reports_past_too_many), error = true, live = true))
                else -> add(ClassicRow.Action("keep", stringResource(R.string.reports_past_keep, year.toString()), ClassicRow.FILLED, enabled = !busy) {
                    val today = mv.mns.ngo.data.Conditions.today()
                    onKeep(mv.mns.ngo.data.PublishedReport(year.toString(), mv.mns.ngo.data.PublishedReport.FINISHED, title, marker, found.parts,
                        today, "", version = 1, finishedOn = today))
                })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.reports_back), onClick = onBack))
    }
    ClassicPage(top = { ReportHeading(stringResource(R.string.reports_past_heading)) }, rows = rows, focusId = if (read != null) "h-found" else null)
}
