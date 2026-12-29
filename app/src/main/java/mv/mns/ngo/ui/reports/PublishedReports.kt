package mv.mns.ngo.ui.reports

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.R
import mv.mns.ngo.data.PublishedReport
import mv.mns.ngo.data.PublishedReportsSource
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates

/**
 * The annual reports published to members (owner, 2026-12-29), for those given "Read published annual reports": every
 * published year, newest first; a year opens as its sections, each section read paragraph by paragraph (headings as
 * headings, a table's rows as sentences), as a notice is. The report being written is never here.
 */
@Composable
fun PublishedReportsArea(orgId: String, orgName: String, onBack: () -> Unit, source: PublishedReportsSource = PublishedReportsSource()) {
    var reports by remember { mutableStateOf<List<PublishedReport>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(orgId) { source.watchAll(orgId).collect { a -> a.onSuccess { reports = it; failed = false }.onFailure { failed = true } } }
    var year by rememberSaveable { mutableStateOf<String?>(null) }
    var backFrom by rememberSaveable { mutableStateOf<String?>(null) }
    val open = reports?.firstOrNull { it.year == year }
    if (open != null) {
        BackHandler { backFrom = "y-${open.year}"; year = null }
        PublishedReportPage(orgId, orgName, open, onBack = { backFrom = "y-${open.year}"; year = null })
        return
    }
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        when {
            failed -> add(ClassicRow.Line("failed", stringResource(R.string.reports_published_failed), error = true, live = true))
            reports == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            reports!!.isEmpty() -> add(ClassicRow.Line("none", stringResource(R.string.reports_published_none), tone = ClassicRow.EMPTY))
        }
        reports.orEmpty().forEach { r ->
            add(ClassicRow.Item("y-${r.year}", r.title, stageWords(r), openWord) { year = r.year })
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack))
    }
    ClassicPage(top = { ReportHeading(stringResource(R.string.reports_heading)) }, rows = rows, focusId = backFrom)
}

/** "Draft for the general meeting. Published to members on 12 Feb 2027." */
@Composable
internal fun stageWords(r: PublishedReport): String = stringResource(R.string.reports_published_version,
    stringResource(if (r.approved) R.string.reports_stage_approved else R.string.reports_stage_draft), Dates.shown(r.publishedOn), r.version)

/** One published year: how it stands, its sections, and the report to save or share as PDF or Word. */
@Composable
private fun PublishedReportPage(orgId: String, orgName: String, r: PublishedReport, onBack: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(r.year, r.stage, r.publishedOn, r.version) { SeenPublished.mark(context, orgId, r) }
    var section by rememberSaveable(r.year) { mutableStateOf<Int?>(null) }
    var backFrom by rememberSaveable(r.year) { mutableStateOf<String?>(null) }
    section?.let { i ->
        val (heading, words) = r.parts.getOrNull(i) ?: return@let
        BackHandler { backFrom = "s$i"; section = null }
        val lines = words.lines().map { it.trim() }.filter { it.isNotEmpty() }.map(::spokenLine)
        // Its small headings ("Decisions:", an activity's title) are headings, so a screen reader moves between them.
        val small = lines.filter { it.endsWith(":") && it.length <= 160 }.toSet()
        mv.mns.ngo.ui.meetings.MinutesPage(heading, lines, null, onBack = { backFrom = "s$i"; section = null },
            backLabel = stringResource(R.string.reports_back_to_report), headings = small)
        return
    }
    var status by remember { mutableStateOf<Int?>(null) }
    val look = mv.mns.ngo.ui.documents.rememberOrgLook(orgId)
    val design by androidx.compose.runtime.produceState(mv.mns.ngo.data.DocDesign(), orgId) {
        mv.mns.ngo.data.AnnualReportSource().watchDesign(orgId).collect { a -> a.getOrNull()?.let { value = it } }
    }
    val pdfWords = AnnualReportPdf.Words(stringResource(R.string.reports_pdf_contents), stringResource(R.string.reports_pdf_section),
        stringResource(R.string.reports_pdf_page))
    val rtl = (r.title + r.parts.joinToString("") { it.second }).any { it in '\u0780'..'\u07BF' }
    fun pdf(): ByteArray? = runCatching {
        AnnualReportPdf.make(look, design, orgName, r.title, listOf(r.marker).filter { it.isNotBlank() }, r.parts, pdfWords, rtl)
    }.getOrNull()
    val saveWord = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mv.mns.ngo.ui.home.SharedContent.DOCX)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        status = runCatching {
            context.contentResolver.openOutputStream(uri)!!.use { it.write(mv.mns.ngo.data.Docx.fromHtml(reportDocument(r.title, r.parts, r.marker.ifBlank { null }))) }
        }.fold({ R.string.reports_saved }, { R.string.export_failed })
    }
    val rows = buildList {
        add(ClassicRow.Line("stage", stageWords(r), tone = if (r.approved) ClassicRow.GOOD else ClassicRow.WAIT))
        if (r.marker.isNotBlank()) add(ClassicRow.Line("marker", r.marker))
        add(ClassicRow.Heading("h-sections", stringResource(R.string.reports_published_sections)))
        val openWord = stringResource(R.string.org_open)
        r.parts.forEachIndexed { i, (heading, words) ->
            // The section's first words under its heading, so it can be chosen by what it is about.
            val first = words.lines().map { it.trim() }.firstOrNull { it.isNotEmpty() }?.let(::spokenLine)?.take(120)
            add(ClassicRow.Item("s$i", heading, first, openWord) { section = i })
        }
        add(ClassicRow.Heading("h-files", stringResource(R.string.reports_published_files)))
        add(ClassicRow.Action("share-pdf", stringResource(if (r.approved) R.string.reports_share_pdf else R.string.reports_share_draft_pdf)) {
            pdf()?.let { mv.mns.ngo.ui.ShareFile.share(context, it, r.title.take(120), "application/pdf") } ?: run { status = R.string.export_failed }
        })
        add(ClassicRow.Action("save-word", stringResource(R.string.reports_save_word)) { saveWord.launch("${r.title}.docx") })
        add(ClassicRow.Action("back", stringResource(R.string.reports_published_back), onClick = onBack))
    }
    ClassicPage(top = { ReportHeading(r.title) }, rows = rows, focusId = backFrom)
    status?.let { LaunchedEffect(it) { android.widget.Toast.makeText(context, context.getString(it), android.widget.Toast.LENGTH_SHORT).show(); status = null } }
}

/** Which published reports this phone has opened: the year, its stage and the day published (published again: new). */
private object SeenPublished {
    private fun prefs(context: android.content.Context) = context.getSharedPreferences("published_reports_seen", android.content.Context.MODE_PRIVATE)
    fun key(orgId: String, r: PublishedReport) = "$orgId/${r.year}/${r.stage}/${r.publishedOn}/${r.version}"
    fun seen(context: android.content.Context, orgId: String, r: PublishedReport) = prefs(context).getBoolean(key(orgId, r), false)
    fun mark(context: android.content.Context, orgId: String, r: PublishedReport) = prefs(context).edit().putBoolean(key(orgId, r), true).apply()
}

/**
 * On Home (owner, 2026-12-29: members told when the report is published): each report published to members and not yet
 * opened on this phone, until it is opened. [onOpen] opens the annual reports.
 */
@Composable
fun publishedReportRows(orgId: String, onOpen: () -> Unit, source: PublishedReportsSource = PublishedReportsSource()): List<ClassicRow> {
    val context = LocalContext.current
    var reports by remember(orgId) { mutableStateOf<List<PublishedReport>>(emptyList()) }
    LaunchedEffect(orgId) { source.watchAll(orgId).collect { a -> a.getOrNull()?.let { reports = it } } }
    val openWord = stringResource(R.string.org_open)
    return reports.filter { !SeenPublished.seen(context, orgId, it) }.map { r ->
        ClassicRow.Item("published-${r.year}", stringResource(R.string.reports_published_new, r.year,
            stringResource(if (r.approved) R.string.reports_stage_approved else R.string.reports_stage_draft)), null, openWord,
            icon = R.drawable.ic_tool_reports) { SeenPublished.mark(context, orgId, r); onOpen() }
    }
}
