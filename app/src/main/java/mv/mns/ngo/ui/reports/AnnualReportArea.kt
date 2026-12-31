package mv.mns.ngo.ui.reports

import mv.mns.ngo.ui.forWords
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import mv.mns.ngo.ui.ClassicList
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivitiesSource
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.AnnualReport
import mv.mns.ngo.data.AnnualReportSource
import mv.mns.ngo.data.Budget
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.FinanceSource
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.Money
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.ReportBuilder
import mv.mns.ngo.data.ReportFormat
import mv.mns.ngo.data.ReportKind
import mv.mns.ngo.data.ReportSection
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.finance.kindName
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/*
 * The annual report module (Home -> Annual report). Those who may see reports read each year's
 * report; those who make them start a year's report from the organisation's format, write each
 * section or fill it from the app (then edit it), mark sections done, and read, copy, share or save
 * the whole report as a Word file. The format (Set up the report) is the organisation's own: sections
 * with their kind and the ministry's instructions, started from pasted headings.
 */

private sealed interface Place {
    data object Years : Place
    data class Report(val year: String) : Place
    data class Section(val year: String, val id: String) : Place
    /** "Choose what goes in" for a filled section. */
    data class Choose(val year: String, val id: String) : Place
    data class Read(val year: String) : Place
    /** The organisation's format; [year]: changing that year's report's own sections instead. */
    data class Format(val year: String? = null) : Place
    data class FormatSection(val year: String?, val id: String?) : Place
    data class Paste(val year: String?) : Place
    /** A report written in Word, brought in section by section. */
    data class ImportWord(val year: String) : Place
    /** A past year's report written in Word, brought in as it was written and kept as that year's finished report. */
    data object ImportPast : Place
    /** A past year's report brought in, read as members read it. */
    data class ReadPast(val year: String) : Place
    /** How the official report's pages look: colours, and words, pictures and drawings on the cover or every page. */
    data object Design : Place
}

@Composable
fun AnnualReportArea(membership: Membership, actor: Actor, onBack: () -> Unit, source: AnnualReportSource = AnnualReportSource(),
                     /** This person's name, as others see it while they work on a section. */
                     myName: String = actor.email,
                     /**
                      * A document shared into the app (owner, 2026-12-16): its year, section and words. The section opens
                      * with them after its own words, to check and save as any section is.
                      */
                     startShared: Triple<String, String, String>? = null) {
    val orgId = membership.orgId
    val canEdit = membership.can(Permission.EditReports.id)
    // Years finished (approved by the authority): read by all who may, changed by no one until opened again.
    var finished by remember { mutableStateOf(mapOf<String, String>()) }
    // Every published year, for the past years' reports brought in as they were written (owner, 2026-12-31).
    var published by remember { mutableStateOf(emptyList<mv.mns.ngo.data.PublishedReport>()) }
    LaunchedEffect(orgId) {
        mv.mns.ngo.data.PublishedReportsSource().watchAll(orgId).collect { a ->
            a.getOrNull()?.let { all -> published = all; finished = all.filter { it.finished }.associate { it.year to it.finishedOn } }
        }
    }
    fun edits(year: String) = canEdit && year !in finished
    var reports by remember { mutableStateOf<List<AnnualReport>?>(null) }
    var format by remember { mutableStateOf<ReportFormat?>(null) }
    var reportDesign by remember { mutableStateOf(mv.mns.ngo.data.DocDesign()) }
    LaunchedEffect(orgId) { source.watchDesign(orgId).collect { a -> a.getOrNull()?.let { reportDesign = it } } }
    var problem by remember { mutableStateOf<Int?>(null) }
    var place by remember { mutableStateOf<Place>(Place.Years) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    // Words typed on a section and not saved yet, kept while choosing what goes in (by "year/section").
    var drafts by remember { mutableStateOf(mapOf<String, String>()) }
    // The section's words as they were when this person started writing (by "year/section"): a save is made only
    // if nobody saved the section since, and words saved meanwhile are shown, never written over (owner, 2026-11-15).
    var bases by remember { mutableStateOf(mapOf<String, String>()) }
    var backFromChoose by remember { mutableStateOf(false) }
    // Live writing (owner, 2026-12-18): words being saved now (by "year/section"), never taken for someone else's; the
    // sections written in on this visit (one history entry each on leaving); and why the last save could not be made.
    var sending by remember { mutableStateOf(mapOf<String, String>()) }
    var wrote by remember { mutableStateOf(setOf<String>()) }
    var saveProblem by remember { mutableStateOf<Notice?>(null) }
    // One save at a time, each from the words last saved, so this person's own saves never look like someone else's.
    val saving = remember { kotlinx.coroutines.sync.Mutex() }
    // What sections read from other modules (meetings, members...), once per year and section.
    val reads = remember { androidx.compose.runtime.mutableStateMapOf<String, SectionRead>() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(orgId) { source.watchReports(orgId).collect { a -> a.fold({ reports = it; problem = null }, { problem = messageForDatabaseError(it) }) } }
    LaunchedEffect(orgId) { source.watchFormat(orgId).collect { a -> a.getOrNull().let { format = it } } }
    // What the app fills sections from: read only by those who may see it, and only here.
    val fill = rememberFillData(membership)
    // Who is writing or sorting which section of the report open, live; and this person saying so while they do.
    val openYear = when (val p = place) { is Place.Report -> p.year; is Place.Section -> p.year; is Place.Choose -> p.year; else -> null }
    var presence by remember { mutableStateOf<List<mv.mns.ngo.data.ReportPresence>>(emptyList()) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(orgId, openYear) {
        presence = emptyList()
        if (openYear != null) source.watchPresence(orgId, openYear).collect { a -> a.getOrNull()?.let { presence = it } }
    }
    // Someone whose phone closed without leaving drops off after a while, so the clock is read again now and then.
    LaunchedEffect(openYear) { while (openYear != null) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(30_000) } }
    val working = when (val p = place) {
        is Place.Section -> if (canEdit) Triple(p.year, p.id, mv.mns.ngo.data.ReportPresence.WRITING) else null
        is Place.Choose -> Triple(p.year, p.id, mv.mns.ngo.data.ReportPresence.SORTING)
        else -> null
    }
    LaunchedEffect(working) {
        working?.let { (year, section, doing) ->
            while (true) {
                source.here(orgId, year, section, doing, myName, actor)
                kotlinx.coroutines.delay(mv.mns.ngo.data.ReportPresence.EVERY)
            }
        }
    }
    // Leaving the section says so at once; a phone closed while in one drops off when it goes stale.
    val leftYear = remember { mutableStateOf<String?>(null) }
    LaunchedEffect(working?.first) { working?.first?.let { leftYear.value = it } }
    LaunchedEffect(working == null) { if (working == null) leftYear.value?.let { source.gone(orgId, it, actor) } }
    fun othersOn(section: String) = mv.mns.ngo.data.ReportPresence.others(presence, section, actor.email, now)

    fun go(to: Place) { notice = null; place = to }
    fun run(done: Int, action: suspend () -> ActionResult, then: () -> Unit) {
        busy = true
        notice = null
        scope.launch {
            when (val r = action()) {
                ActionResult.Done -> { notice = Notice(done, isError = false); then() }
                is ActionResult.Problem -> notice = Notice(r.message)
            }
            busy = false
        }
    }

    // Once the reports are read: the shared words are put in the section's draft, and the section opens.
    var sharedPlaced by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(reports != null) {
        val (year, id, words) = startShared ?: return@LaunchedEffect
        val r = reports?.firstOrNull { it.year == year } ?: return@LaunchedEffect
        if (sharedPlaced || !canEdit || r.sections.none { it.id == id }) return@LaunchedEffect
        sharedPlaced = true
        drafts = drafts + ("$year/$id" to listOf(r.text(id), words.trim()).filter { it.isNotBlank() }.joinToString("\n\n"))
        returnTo = id
        place = Place.Section(year, id)
    }
    val list = reports
    if (list == null) {
        BackHandler(onBack = onBack)
        ClassicPage(top = { ReportHeading(stringResource(R.string.reports_heading)) }, rows = listOf(
            ClassicRow.Line("loading", problem?.let { stringResource(it) } ?: stringResource(R.string.working), error = problem != null, live = true),
            ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack)))
        return
    }
    // The organisation's format, or the starting one until it saves its own: the ministry's headings, in the language
    // chosen for it (Dhivehi until another is chosen).
    var starterLanguage by rememberSaveable { mutableStateOf(REPORT_LANGUAGE_FIRST) }
    val orgFormat = format ?: starterFormat(starterLanguage)
    // A report's own sections are changed there; the organisation's format otherwise.
    fun sectionsFor(year: String?) = if (year == null) orgFormat.sections else list.firstOrNull { it.year == year }?.sections.orEmpty()
    fun languageFor(year: String?) = if (year == null) orgFormat.language else list.firstOrNull { it.year == year }?.language.orEmpty()
    fun saveSections(year: String?, sections: List<ReportSection>, then: () -> Unit) = if (year == null)
        run(R.string.access_saved, { source.saveFormat(orgId, orgFormat.copy(sections = sections), actor) }, then)
    else run(R.string.access_saved, { source.saveSections(orgId, year, sections, actor) }, then)
    // The report's words are written in its language ([inReportLanguage]); everything around them in the app's.
    val reportLanguage = when (val p = place) {
        is Place.Report -> languageFor(p.year)
        is Place.Section -> languageFor(p.year)
        is Place.Choose -> languageFor(p.year)
        is Place.Read -> languageFor(p.year)
        is Place.Format -> languageFor(p.year)
        else -> orgFormat.language
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalReportLanguage provides reportLanguage) {
    when (val shown = place) {
        Place.Years -> {
            BackHandler(onBack = onBack)
            YearsPage(list, published.filter { p -> list.none { it.year == p.year } }, canEdit, busy, notice, returnTo,
                onStart = { year -> run(R.string.reports_started, { source.start(orgId, year, orgFormat, actor) }) { returnTo = year; place = Place.Report(year) } },
                onOpen = { year -> returnTo = year; go(Place.Report(year)) },
                onOpenPast = { year -> returnTo = "past-$year"; go(Place.ReadPast(year)) },
                onPast = if (canEdit) ({ returnTo = "past"; go(Place.ImportPast) }) else null,
                onFormat = if (canEdit) ({ returnTo = "format"; go(Place.Format()) }) else null,
                onBack = onBack)
        }
        Place.ImportPast -> {
            if (!canEdit) { LaunchedEffect(Unit) { go(Place.Years) }; return@CompositionLocalProvider }
            BackHandler(enabled = !busy) { go(Place.Years) }
            val taken = (list.map { it.year } + published.map { it.year }).toSet()
            PastReportImportPage(orgFormat.sections.map { it.title }, taken, busy, notice, onKeep = { report ->
                run(R.string.reports_past_saved, { mv.mns.ngo.data.PublishedReportsSource().publish(orgId, report.copy(publishedBy = myName), actor) }) {
                    returnTo = "past-${report.year}"; place = Place.Years
                }
            }, onBack = { go(Place.Years) })
        }
        is Place.ReadPast -> {
            val r = published.firstOrNull { it.year == shown.year }
            if (r == null) { LaunchedEffect(Unit) { go(Place.Years) }; return@CompositionLocalProvider }
            BackHandler { go(Place.Years) }
            PublishedReportPage(orgId, r, onBack = { go(Place.Years) })
        }
        is Place.Report -> {
            val r = list.firstOrNull { it.year == shown.year }
            if (r == null) { LaunchedEffect(Unit) { go(Place.Years) }; return@CompositionLocalProvider }
            BackHandler { go(Place.Years) }
            ReportPage(r, edits(r.year), notice, returnTo, finishedOn = finished[r.year],
                busyWith = { id -> othersOn(id) },
                onSection = { id -> returnTo = id; go(Place.Section(r.year, id)) },
                // The whole report on one page, to save, share and publish: for those who make reports. Those who only
                // see it read it section by section (owner, 2026-12-30: one way to read, not two).
                onRead = if (canEdit) ({ returnTo = "read"; go(Place.Read(r.year)) }) else null,
                onFormat = if (edits(r.year)) ({ returnTo = "format"; go(Place.Format(r.year)) }) else null,
                onImport = if (edits(r.year)) ({ returnTo = "import"; go(Place.ImportWord(r.year)) }) else null,
                onBack = { returnTo = r.year; go(Place.Years) })
        }
        is Place.ImportWord -> {
            val r = list.firstOrNull { it.year == shown.year }
            if (r == null || !edits(r.year)) { LaunchedEffect(Unit) { go(Place.Years) }; return@CompositionLocalProvider }
            BackHandler(enabled = !busy) { go(Place.Report(r.year)) }
            ReportImportPage(r, busy, notice, onPut = { texts ->
                // Each section saved as any section is: only over the words it holds now, never over someone else's
                // saved meanwhile; stops at the first that cannot be saved, saying so, with those before it kept.
                run(R.string.reports_import_done, {
                    var result: ActionResult = ActionResult.Done
                    for ((id, words) in texts) {
                        val section = r.sections.firstOrNull { it.id == id } ?: continue
                        result = source.saveWords(orgId, r.year, id, r.text(id), words, actor)
                        if (result !is ActionResult.Done) break
                        source.noteWritten(orgId, r.year, section, actor)
                    }
                    result
                }) { returnTo = "import"; place = Place.Report(r.year) }
            }, onBack = { go(Place.Report(r.year)) })
        }
        is Place.Section -> {
            val r = list.firstOrNull { it.year == shown.year }
            val s = r?.sections?.firstOrNull { it.id == shown.id }
            if (r == null || s == null) { LaunchedEffect(Unit) { go(Place.Years) }; return@CompositionLocalProvider }
            // Those who only see the report, and everyone once it is finished, read a section as a notice reads, live,
            // with the next and previous sections a tap away (owner, 2026-12-30, from his recording).
            if (!edits(r.year)) {
                val at = r.sections.indexOf(s)
                BackHandler { returnTo = s.id; go(Place.Report(r.year)) }
                SectionReadPage("${at + 1}. ${s.title}", r.text(s.id).ifBlank { stringResource(R.string.reports_not_written) },
                    onPrevious = r.sections.getOrNull(at - 1)?.let { p -> { go(Place.Section(r.year, p.id)) } },
                    onNext = r.sections.getOrNull(at + 1)?.let { n -> { go(Place.Section(r.year, n.id)) } },
                    onBack = { returnTo = s.id; go(Place.Report(r.year)) })
                return@CompositionLocalProvider
            }
            val draftKey = "${r.year}/${s.id}"
            if (draftKey !in bases) bases = bases + (draftKey to r.text(s.id))
            val base = bases[draftKey] ?: r.text(s.id)
            /** Saves [text] now, if nobody changed the section since this person last had it; then the part the app filled. */
            fun saveNow(text: String, block: String?) = scope.launch {
                saving.withLock {
                    val from = bases[draftKey] ?: return@withLock
                    if (text == from) return@withLock
                    sending = sending + (draftKey to text)
                    when (val res = source.saveWords(orgId, r.year, s.id, from, text, actor)) {
                        ActionResult.Done -> {
                            bases = bases + (draftKey to text)
                            if (drafts[draftKey]?.trim() == text) drafts = drafts - draftKey
                            wrote = wrote + draftKey
                            saveProblem = null
                            if (block != null && block != r.choices(s.id).filled)
                                source.saveChoices(orgId, r.year, s.id, r.choices(s.id), r.choices(s.id).copy(filled = block, filledOn = Conditions.today()), actor)
                        }
                        // Someone else's words came first: the page shows them with these, to put together.
                        is ActionResult.Problem -> if (res.message != R.string.report_section_changed_meanwhile) saveProblem = Notice(res.message, args = res.args)
                    }
                    sending = sending - draftKey
                }
            }
            fun leave() {
                // Words not saved yet go with leaving (unless someone else's are waiting to be put together with them).
                val pending = drafts[draftKey]?.trim()
                if (pending != null && r.text(s.id) == bases[draftKey]) saveNow(pending, null)
                if (draftKey in wrote) scope.launch { source.noteWritten(orgId, r.year, s, actor) }
                drafts = drafts - draftKey; bases = bases - draftKey; wrote = wrote - draftKey; saveProblem = null
                go(Place.Report(r.year))
            }
            BackHandler(enabled = !busy) { leave() }
            val inYear = fill.activities?.filter { it.date.startsWith(r.year) }
            val read = sectionRead(s, r.year, orgId, membership.can(Permission.ViewPeople.id), reads)
            val reportContext = LocalContext.current
            SectionPage(r, s, edits(r.year), busy, saveProblem ?: notice, inReportLanguage { fillFor(s, r.year, r.choices(s.id), membership, fill, read) },
                draft = drafts[draftKey], onDraft = { drafts = drafts + (draftKey to it) },
                warning = (read as? SectionRead.Committee)?.let { committeeWarning(reportContext, it.year) }
                    ?: plansWarning(reportContext, s, r.year, fill, membership),
                choose = if (edits(r.year)) chooseSummary(s, r.choices(s.id), inYear, read, membership) else null,
                focusChoose = backFromChoose,
                onChoose = { backFromChoose = false; go(Place.Choose(r.year, s.id)) },
                lastFilled = r.choices(s.id).filled,
                lastFilledOn = r.choices(s.id).filledOn,
                saved = base,
                onWords = { text, block -> saveNow(text, block) },
                onDone = { done -> scope.launch { (source.markDone(orgId, r.year, s.id, done, actor) as? ActionResult.Problem)?.let {
                    saveProblem = Notice(it.message, args = it.args) } } },
                onBack = { leave() },
                others = othersOn(s.id),
                // Saved by someone else since this person last had it: their words, to be joined with these (never this
                // person's own words on their way to being saved).
                theirs = r.text(s.id).takeIf { it != base && it != sending[draftKey] },
                onJoined = { bases = bases + (draftKey to r.text(s.id)) })
        }
        is Place.Choose -> {
            val r = list.firstOrNull { it.year == shown.year }
            val s = r?.sections?.firstOrNull { it.id == shown.id }
            if (r == null || s == null || !edits(r.year)) { LaunchedEffect(Unit) { go(Place.Years) }; return@CompositionLocalProvider }
            val back = { backFromChoose = true; go(Place.Section(r.year, s.id)) }
            val save: ChoiceSave = { base, c -> source.saveChoices(orgId, r.year, s.id, base, c, actor) }
            // Who else is working on this section, said at the top of its sorting pages.
            androidx.compose.runtime.CompositionLocalProvider(LocalOthersAtWork provides presenceWords(othersOn(s.id))) {
                when (s.kind) {
                    ReportKind.ACTIVITIES -> {
                        val all = fill.activities
                        if (all == null) ChooseLoading(false, back)
                        else {
                            // Last year's categories, offered to start with (most organisations keep theirs from year to year).
                            val lastYear = list.firstOrNull { it.year == (r.year.toInt() - 1).toString() }?.let { old ->
                                old.sections.filter { it.kind == ReportKind.ACTIVITIES }.flatMap { old.choices(it.id).categories }.map { it.name }.distinct()
                            }.orEmpty()
                            ChooseActivities(r.year, r.choices(s.id), all.filter { it.date.startsWith(r.year) }, lastYear, save, onBack = back)
                        }
                    }
                    ReportKind.MEETINGS, ReportKind.MEMBERS -> {
                        val context = LocalContext.current.inLanguage(LocalReportLanguage.current)
                        when (val read = sectionRead(s, r.year, orgId, membership.can(Permission.ViewPeople.id), reads)) {
                            is SectionRead.Meetings -> ChooseMeetings(r.choices(s.id), reportMeetings(context, read.years), save, onBack = back)
                            is SectionRead.Members -> ChooseMembers(r.year, r.choices(s.id), read.changes, save, onBack = back)
                            else -> ChooseLoading(read == SectionRead.Failed, back)
                        }
                    }
                    ReportKind.FINANCE -> {
                        val entries = fill.entries
                        val settings = fill.settings
                        if (entries == null || settings == null) ChooseLoading(false, back)
                        else {
                            // Each kind of money received in the year and how many gave, across currencies.
                            val income = mv.mns.ngo.data.YearStatements.of(r.year, settings.accounts, entries, fill.budgets.orEmpty()).flatMap { it.income }
                                .groupBy { it.title }.map { (kind, groups) -> kind to groups.sumOf { it.rows.size } }
                            ChooseFinance(r.choices(s.id), income, save, onBack = back)
                        }
                    }
                    ReportKind.PLANS -> ChoosePlans(r.choices(s.id), save, onBack = back)
                    ReportKind.APPROVAL -> when (val read = sectionRead(s, r.year, orgId, membership.can(Permission.ViewPeople.id), reads)) {
                        is SectionRead.Approval -> ChooseSigners(r.choices(s.id), mv.mns.ngo.data.ReportSigners.of(read.holders, read.order), save, onBack = back)
                        else -> ChooseLoading(read == SectionRead.Failed, back)
                    }
                    else -> LaunchedEffect(Unit) { back() }
                }
            }
        }
        is Place.Read -> {
            val r = list.firstOrNull { it.year == shown.year }
            if (r == null || !canEdit) { LaunchedEffect(Unit) { go(Place.Years) }; return@CompositionLocalProvider }
            BackHandler { go(Place.Report(r.year)) }
            // Approved only once the meeting after the year passed it (reviewer, 2026-12-27); until then every copy says draft.
            val approvedOn by androidx.compose.runtime.produceState("", r.year) {
                value = runCatching {
                    val source = mv.mns.ngo.data.ReportFillSource()
                    val meetings = (source.meetings(orgId, r.year) + source.meetings(orgId, (r.year.toInt() + 1).toString())).flatMap { it.meetings }
                    if (reportApproval(meetings, r.year) != null) reportMeeting(meetings, r.year)?.date.orEmpty() else ""
                }.getOrDefault("")
            }
            // The report is written in the app's language, so its title takes the organisation's name in that language
            // when the profile has one (owner's 2026 report: a Dhivehi report titled with the English name).
            val titleLanguage = LocalReportLanguage.current.ifEmpty { mv.mns.ngo.Languages.current() }
            val shownName by androidx.compose.runtime.produceState(membership.name.orEmpty(), orgId, titleLanguage) {
                runCatching { mv.mns.ngo.data.OrgProfileSource().watch(orgId).first().getOrNull() }.getOrNull()
                    ?.nameIn(titleLanguage)?.let { value = it }
            }
            ReadPage(r, shownName, mv.mns.ngo.ui.documents.rememberOrgLook(orgId), reportDesign,
                publishing = Publishing(orgId, actor, myName),
                standing = mv.mns.ngo.data.ReportStanding.of(r, approvedOn), onBack = { go(Place.Report(r.year)) })
        }
        is Place.Format -> {
            val back = { if (shown.year != null) go(Place.Report(shown.year)) else go(Place.Years) }
            BackHandler(enabled = !busy, onBack = back)
            FormatPage(shown.year, sectionsFor(shown.year), saved = shown.year != null || format != null, busy, notice, returnTo,
                language = languageFor(shown.year),
                onLanguage = { lang ->
                    when {
                        shown.year != null -> run(R.string.access_saved, { source.saveLanguage(orgId, shown.year, lang, actor) }) {}
                        format == null -> starterLanguage = lang
                        else -> run(R.string.access_saved, { source.saveFormat(orgId, orgFormat.copy(language = lang), actor) }) {}
                    }
                },
                onSection = { id -> returnTo = id ?: "add"; go(Place.FormatSection(shown.year, id)) },
                onMove = { id, by -> returnTo = id; saveSections(shown.year, ReportFormat(sectionsFor(shown.year)).move(id, by).sections) {} },
                onPaste = { go(Place.Paste(shown.year)) },
                onSaveStarter = { saveSections(null, orgFormat.sections) {} },
                onDesign = if (shown.year == null) ({ go(Place.Design) }) else null,
                onAdopt = shown.year?.let { year -> list.firstOrNull { it.year == year } }
                    ?.takeIf { r -> format != null && r.sections.map { it.title to it.kind } != orgFormat.sections.map { it.title to it.kind } }
                    ?.let { r -> {
                        val sections = ReportFormat.adopted(r.sections, orgFormat.sections, r.texts)
                        // The format's language comes with it when the report has none of its own yet.
                        run(R.string.reports_adopted, {
                            val saved = source.saveSections(orgId, r.year, sections, actor)
                            if (saved is ActionResult.Done && r.language.isBlank() && orgFormat.language.isNotBlank())
                                source.saveLanguage(orgId, r.year, orgFormat.language, actor) else saved
                        }) { returnTo = null }
                    } },
                onBack = back)
        }
        is Place.Design -> {
            BackHandler { go(Place.Format(null)) }
            val look = mv.mns.ngo.ui.documents.rememberOrgLook(orgId)
            val ink = reportDesign.on(look).main.takeIf { mv.mns.ngo.data.Looks.readableOnPaper(it) } ?: android.graphics.Color.BLACK
            val coverTitle = stringResource(R.string.reports_pdf_title, java.time.LocalDate.now().year.minus(1).toString())
            ReportDesignPage(reportDesign, look, membership.name.orEmpty(), AnnualReportPdf.coverBody(coverTitle, membership.name.orEmpty(), emptyList(), ink),
                onChange = { d -> reportDesign = d; scope.launch { (source.saveDesign(orgId, d, actor) as? ActionResult.Problem)?.let { notice = Notice(it.message) } } },
                onBack = { go(Place.Format(null)) })
        }
        is Place.FormatSection -> {
            val existing = shown.id?.let { id -> sectionsFor(shown.year).firstOrNull { it.id == id } }
            BackHandler(enabled = !busy) { go(Place.Format(shown.year)) }
            // The committees and teams a meetings or committee section can be about; none when they cannot be read.
            val groups by androidx.compose.runtime.produceState(emptyList<mv.mns.ngo.data.Group>(), orgId) {
                mv.mns.ngo.data.GroupsSource().watchList(orgId).collect { a ->
                    a.getOrNull()?.let { all -> value = all.filter { !it.closed }.sortedBy { it.name.lowercase() } }
                }
            }
            SectionFormatPage(existing, groups, busy, notice,
                onSave = { s -> saveSections(shown.year, ReportFormat(sectionsFor(shown.year)).with(s).sections) { returnTo = s.id; place = Place.Format(shown.year) } },
                onRemove = existing?.let { e -> { saveSections(shown.year, ReportFormat(sectionsFor(shown.year)).without(e.id).sections) { returnTo = null; place = Place.Format(shown.year) } } },
                onCancel = { go(Place.Format(shown.year)) })
        }
        is Place.Paste -> {
            BackHandler(enabled = !busy) { go(Place.Format(shown.year)) }
            PastePage(busy, notice,
                onUse = { text ->
                    val pasted = ReportFormat.fromHeadings(text).sections
                    if (pasted.isNotEmpty()) saveSections(shown.year, pasted) { returnTo = null; place = Place.Format(shown.year) }
                },
                onCancel = { go(Place.Format(shown.year)) })
        }
    }
    }
}

/** "Choose what goes in" while its records are being read (or could not be). */
@Composable
private fun ChooseLoading(failed: Boolean, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    ClassicPage(top = { ReportHeading(stringResource(R.string.choose_heading)) }, rows = listOf(
        ClassicRow.Line("loading", stringResource(if (failed) R.string.choose_could_not_read else R.string.working), error = failed, live = true),
        ClassicRow.Action("back", stringResource(R.string.choose_back_to_section), onClick = onBack)))
}

/**
 * A section read as a notice is (owner, 2026-12-30): its title, then its words paragraph by paragraph, its small titles
 * ("Decisions:", an activity's name) as headings a screen reader moves between; Previous and Next kept below the words,
 * never scrolled away, to go through the report section by section. Nothing here changes the report.
 */
@Composable
internal fun SectionReadPage(title: String, words: String, onPrevious: (() -> Unit)?, onNext: (() -> Unit)?, onBack: () -> Unit) {
    val lines = words.lines().map { it.trim() }.filter { it.isNotEmpty() }.map(::spokenLine)
    val rows = lines.mapIndexed { i, line ->
        if (line.endsWith(":") && line.length <= 160) ClassicRow.Heading("l$i", line) else ClassicRow.Line("l$i", line, paragraph = true)
    }
    mv.mns.ngo.ui.PageFrame({
        Column(Modifier.padding(horizontal = 4.dp)) {
            androidx.compose.material3.TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_action_back), contentDescription = null,
                    modifier = Modifier.size(22.dp))
                androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.reports_back_to_report), style = MaterialTheme.typography.titleMedium)
            }
            ReportHeading(title)
        }
    }) { modifier ->
        Column(modifier) {
            ClassicList(rows, modifier = Modifier.weight(1f))
            if (onPrevious != null || onNext != null) androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedButton(onClick = { onPrevious?.invoke() }, enabled = onPrevious != null,
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text(stringResource(R.string.reports_previous_section)) }
                androidx.compose.material3.Button(onClick = { onNext?.invoke() }, enabled = onNext != null,
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text(stringResource(R.string.reports_next_section_short)) }
            }
        }
    }
}

@Composable
internal fun ReportHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium.forWords(text), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

/**
 * The starting format, for an organisation that has not set its own (owner, 2026-12-28): the twelve parts of the annual
 * report the ministry accepted from BVISM for 2025, with their headings as written there, in [language]. Changed or
 * replaced at any time, as the ministry's form changes. The executive committee's meetings are the main committees'; the
 * general meetings are left for the organisation to point at its general meeting group.
 */
@Composable
private fun starterFormat(language: String): ReportFormat = inReportLanguage(language) {
    ReportFormat(listOf(
        ReportKind.ORGANISATION to R.string.reports_ministry_1,
        ReportKind.WRITTEN to R.string.reports_ministry_2,
        ReportKind.WRITTEN to R.string.reports_ministry_3,
        ReportKind.MEETINGS to R.string.reports_ministry_4,
        ReportKind.WRITTEN to R.string.reports_ministry_5,
        ReportKind.COMMITTEE to R.string.reports_ministry_6,
        ReportKind.ACTIVITIES to R.string.reports_ministry_7,
        ReportKind.MEETINGS to R.string.reports_ministry_8,
        ReportKind.MEMBERS to R.string.reports_ministry_9,
        ReportKind.FINANCE to R.string.reports_ministry_10,
        ReportKind.PLANS to R.string.reports_ministry_11,
        ReportKind.APPROVAL to R.string.reports_ministry_12
    ).mapIndexed { i, (kind, title) ->
        ReportSection("starter$i", stringResource(title), kind, scope = when (i) { 3 -> ReportSection.MAIN; 7 -> ReportSection.ASSEMBLY; else -> "" })
    }, language)
}

@Composable
internal fun reportKindName(kind: String): String = stringResource(when (kind) {
    ReportKind.ORGANISATION -> R.string.reports_kind_organisation
    ReportKind.ACTIVITIES -> R.string.reports_kind_activities
    ReportKind.MEETINGS -> R.string.reports_kind_meetings
    ReportKind.MEMBERS -> R.string.reports_kind_members
    ReportKind.COMMITTEE -> R.string.reports_kind_committee
    ReportKind.FINANCE -> R.string.reports_kind_finance
    ReportKind.PLANS -> R.string.reports_kind_plans
    ReportKind.APPROVAL -> R.string.reports_kind_approval
    ReportKind.CLASSES -> R.string.reports_kind_classes
    else -> R.string.reports_kind_written
})

/** Every year's report, newest first; those who make reports start this year's (or last year's). */
@Composable
private fun YearsPage(list: List<AnnualReport>, past: List<mv.mns.ngo.data.PublishedReport>, canEdit: Boolean, busy: Boolean, notice: Notice?,
                      returnTo: String?, onStart: (String) -> Unit, onOpen: (String) -> Unit, onOpenPast: (String) -> Unit,
                      onPast: (() -> Unit)?, onFormat: (() -> Unit)?, onBack: () -> Unit) {
    val thisYear = Conditions.today().take(4)
    val lastYear = (thisYear.toInt() - 1).toString()
    val open = stringResource(R.string.org_open)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("intro", stringResource(R.string.reports_intro)))
        if (canEdit) {
            // A year's report is usually written early the next year: both are offered while not started.
            listOf(thisYear, lastYear).filter { y -> list.none { it.year == y } && past.none { it.year == y } }.forEach { y ->
                add(ClassicRow.Action("start-$y", stringResource(R.string.reports_start, y), if (y == thisYear) ClassicRow.FILLED else ClassicRow.OUTLINED,
                    enabled = !busy) { onStart(y) })
            }
            onFormat?.let { add(ClassicRow.Action("format", stringResource(R.string.reports_format), onClick = it)) }
            onPast?.let { add(ClassicRow.Action("past", stringResource(R.string.reports_past_bring), ClassicRow.OUTLINED, enabled = !busy, onClick = it)) }
        }
        if (list.isEmpty() && past.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.reports_none), tone = ClassicRow.EMPTY))
        else if (list.isNotEmpty()) {
            add(ClassicRow.Heading("h-years", stringResource(R.string.reports_years)))
            list.forEach { r -> add(ClassicRow.Item(r.year, stringResource(R.string.reports_year_title, r.year),
                stringResource(R.string.reports_progress, r.doneCount, r.sections.size), open) { onOpen(r.year) }) }
        }
        // Years written before the app (or published without a report here): read as members read them.
        if (past.isNotEmpty()) {
            add(ClassicRow.Heading("h-past", stringResource(R.string.reports_past_list)))
            past.forEach { r -> add(ClassicRow.Item("past-${r.year}", r.title, r.marker.ifBlank { stageWords(r) }, open) { onOpenPast(r.year) }) }
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack))
    }
    ClassicPage(top = { ReportHeading(stringResource(R.string.reports_heading)) }, rows = rows, focusId = returnTo)
}

/** One year's report: its sections in order, each with how far it is, and reading the whole. */
@Composable
internal fun ReportPage(r: AnnualReport, canEdit: Boolean, notice: Notice?, returnTo: String?,
                       /** When it was finished (approved by the authority); null while it is still being made. */
                       finishedOn: String? = null,
                       /** Who else is working on a section now. */
                       busyWith: (String) -> List<mv.mns.ngo.data.ReportPresence>,
                       onSection: (String) -> Unit, onRead: (() -> Unit)?, onFormat: (() -> Unit)?,
                       /** Bringing in a report written in Word; null for those who only read. */
                       onImport: (() -> Unit)? = null, onBack: () -> Unit) {
    val open = stringResource(R.string.org_open)
    val notYet = stringResource(R.string.reports_not_written)
    val done = stringResource(R.string.reports_section_done)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        finishedOn?.let { add(ClassicRow.Line("finished", stringResource(R.string.reports_finished_line, Dates.shown(it)), tone = ClassicRow.GOOD)) }
        // A completion dashboard (reviewer, 2026-12-27): done, being written and not started as cards; the next section
        // to work on one tap away; each section marked by its state in colour and words.
        val started = r.sections.count { it.id !in r.done && r.text(it.id).isNotBlank() }
        val notStarted = r.sections.size - r.doneCount - started
        add(ClassicRow.Line("progress", stringResource(R.string.reports_progress, r.doneCount, r.sections.size), live = true))
        add(ClassicRow.Figures("glance", listOf(
            ClassicRow.Figure(done, r.doneCount.toString()),
            ClassicRow.Figure(stringResource(R.string.reports_in_progress), started.toString()),
            ClassicRow.Figure(notYet, notStarted.toString()))))
        val next = r.sections.firstOrNull { it.id !in r.done }
        if (canEdit && next != null) add(ClassicRow.Action("next", stringResource(R.string.reports_next_section, next.title), ClassicRow.FILLED) { onSection(next.id) })
        // Its name says saving is there too (owner, 2026-12-27: not found): Word or PDF at any time, a draft marked so.
        onRead?.let { add(ClassicRow.Action("read", stringResource(R.string.reports_read_save), if (next == null || !canEdit) ClassicRow.FILLED else ClassicRow.OUTLINED, onClick = it)) }
        add(ClassicRow.Heading("h-sections", stringResource(R.string.reports_sections)))
        r.sections.forEachIndexed { i, s ->
            val text = r.text(s.id)
            val (state, accent) = when {
                s.id in r.done -> done to 0xFF1B6B35.toInt()
                text.isBlank() -> notYet to 0xFF5F6B73.toInt()
                else -> stringResource(R.string.reports_in_progress) to 0xFF8A5A00.toInt()
            }
            add(ClassicRow.Item(s.id, "${i + 1}. ${s.title}", listOfNotNull(state, presenceWords(busyWith(s.id)), previewOf(text))
                .filter { it.isNotBlank() }.joinToString(". "), open,
                if (s.id in r.done) R.drawable.ic_action_done else if (canEdit) R.drawable.ic_action_edit else R.drawable.ic_tool_reports, accent) { onSection(s.id) })
        }
        onImport?.let { add(ClassicRow.Action("import", stringResource(R.string.reports_import_heading), onClick = it)) }
        onFormat?.let { add(ClassicRow.Action("format", stringResource(R.string.reports_this_format), onClick = it)) }
        add(ClassicRow.Action("back", stringResource(R.string.reports_back), onClick = onBack))
    }
    ClassicPage(top = { ReportHeading(stringResource(R.string.reports_year_title, r.year)) }, rows = rows, focusId = returnTo)
}

/**
 * One section: the ministry's instructions, "Choose what goes in" ([choose]: what is chosen so far) for
 * sections the app fills, its words (written, or filled from the app and then edited), and Done. [draft]:
 * words typed and not saved yet, kept while choosing ([onDraft]); [focusChoose]: back from choosing, focus
 * returns to that button.
 */
@Composable
internal fun SectionPage(r: AnnualReport, s: ReportSection, canEdit: Boolean, busy: Boolean, notice: Notice?, filled: Filled,
                        draft: String?, onDraft: (String) -> Unit, choose: String?, focusChoose: Boolean, onChoose: () -> Unit,
                        /** The words as last saved, from which this person writes. */
                        saved: String,
                        /** The words to save now, and the part the app filled when it is in them (null: none). */
                        onWords: (String, String?) -> Unit,
                        /** The section marked done or not. */
                        onDone: (Boolean) -> Unit, onBack: () -> Unit,
                        /** Something to put right before filling (a position held by someone not in the register). */
                        warning: String? = null,
                        /** The part the app filled last time ([mv.mns.ngo.data.SectionChoices.filled]). */
                        lastFilled: String = "",
                        /** The day it was filled, to say the filled part is a copy of that day. */
                        lastFilledOn: String = "",
                        /** Who else is writing or sorting this section now. */
                        others: List<mv.mns.ngo.data.ReportPresence> = emptyList(),
                        /** The section's words saved by someone else since this person started; null when none. */
                        theirs: String? = null,
                        /** This person has put the words saved meanwhile together with theirs (or took them). */
                        onJoined: () -> Unit = {}) {
    val words = remember { InputFocus() }
    var text by rememberSaveable(s.id) { mutableStateOf(draft ?: r.text(s.id)) }
    // Nothing typed here yet: words someone else saved meanwhile are simply taken, nothing to join.
    LaunchedEffect(theirs) { if (theirs != null && draft == null) { text = theirs; onJoined() } }
    // Done as it is saved, so a colleague's tick shows here at once.
    val done = s.id in r.done
    var filledNow by remember(s.id) { mutableStateOf(false) }
    var replacing by remember(s.id) { mutableStateOf(false) }
    // The part the app filled: from this visit, else from last time; while the words still hold it, filling
    // again replaces only that part, so the committee's own paragraphs stay (owner, 2026-11-03).
    var block by rememberSaveable(s.id) { mutableStateOf(lastFilled) }
    val chooseFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(focusChoose) { if (focusChoose && choose != null) runCatching { chooseFocus.requestFocus() } }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    fun change(new: String) { text = new; onDraft(new) }
    // Read, and changed, one paragraph at a time (owner, 2026-12-28): like the notice board, instead of moving through
    // one long box.
    var byParagraph by rememberSaveable(s.id) { mutableStateOf(false) }
    if (byParagraph) {
        BackHandler { byParagraph = false }
        ParagraphsPage(s.title, text, canEdit && theirs == null, busy, onChange = { change(it) }, onClose = { byParagraph = false })
        return
    }
    // Saved a moment after typing stops (owner, 2026-12-18: live), unless someone else's words wait to be put together.
    LaunchedEffect(text, theirs, saved) {
        if (!canEdit || theirs != null || text.trim() == saved) return@LaunchedEffect
        kotlinx.coroutines.delay(1200)
        onWords(text.trim(), block.takeIf { it.isNotBlank() && text.contains(it) })
    }
    Page(top = { ReportHeading(s.title) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            notice != null -> StatusText(notice.spoken(), notice.isError, paragraph)
        }
        presenceWords(others)?.let { StatusText(it, isError = false, paragraph) }
        // A filled part is a copy of the day it was filled (reviewer, 2026-12-27: a meeting recorded since did not
        // show): said, so filling again is chosen knowingly; it is never changed by itself.
        if (!filledNow && lastFilledOn.isNotEmpty() && lastFilled.isNotBlank() && text.contains(lastFilled))
            StatusText(stringResource(R.string.reports_filled_on, Dates.shown(lastFilledOn)), isError = false, paragraph, live = false)
        // Saved by someone else while this person was writing: their words shown; these kept in the box, never lost.
        if (canEdit && theirs != null && draft != null) {
            StatusText(stringResource(R.string.report_section_changed_meanwhile), isError = true, paragraph)
            SectionTitle(stringResource(R.string.report_their_words))
            Section {
                Column(Modifier.padding(16.dp)) {
                    theirs.lines().filter { it.isNotBlank() }.ifEmpty { listOf(stringResource(R.string.reports_not_written)) }
                        .forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
                }
            }
            OutlinedButton(onClick = { change(theirs); onJoined() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.report_use_their_words))
            }
            OutlinedButton(onClick = onJoined, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.report_joined_words))
            }
        }
        if (text.isNotBlank()) Button(onClick = { byParagraph = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.reports_by_paragraph))
        }
        Text(stringResource(R.string.reports_kind_is, reportKindName(s.kind)), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        if (s.help.isNotBlank()) Text(stringResource(R.string.reports_help_is, s.help), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        if (!canEdit) {
            Text(text.ifBlank { stringResource(R.string.reports_not_written) }, style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        } else {
            warning?.let { StatusText(it, isError = true, paragraph) }
            if (choose != null) {
                Text(choose, style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
                Button(onClick = onChoose, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).focusRequester(chooseFocus)) {
                    Text(stringResource(R.string.choose_open))
                }
            }
            val newBlock = (filled as? Filled.Ready)?.lines?.joinToString("\n").orEmpty().trim()
            val holdsBlock = block.isNotBlank() && text.contains(block)
            when {
                filled is Filled.Ready && holdsBlock && newBlock.isNotBlank() -> {
                    if (newBlock == block) StatusText(stringResource(R.string.reports_fill_up_to_date), isError = false, paragraph)
                    else {
                        StatusText(stringResource(R.string.reports_fill_changed), isError = false, paragraph)
                        Button(onClick = { change(text.replace(block, newBlock)); block = newBlock; filledNow = true }, enabled = !busy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.reports_fill_update)) }
                    }
                    if (filledNow) StatusText(stringResource(R.string.reports_filled), isError = false, paragraph)
                }
                filled is Filled.Ready -> {
                    OutlinedButton(onClick = {
                        // Filled words replace what is there only when it is empty; otherwise they are added below, never lost.
                        change(if (text.isBlank()) newBlock else text.trimEnd() + "\n\n" + newBlock)
                        block = newBlock
                        filledNow = true
                        replacing = false
                    }, enabled = !busy && filled.lines.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(if (text.isBlank()) R.string.reports_fill else R.string.reports_fill_add))
                    }
                    // Filling again after new choices or records: the person may want the new words instead, asked first.
                    if (text.isNotBlank() && filled.lines.isNotEmpty()) {
                        if (!replacing) OutlinedButton(onClick = { replacing = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.reports_fill_replace))
                        } else {
                            StatusText(stringResource(R.string.reports_fill_replace_sure), isError = true, paragraph)
                            Button(onClick = { change(newBlock); block = newBlock; filledNow = true; replacing = false }, enabled = !busy,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.reports_fill_replace_yes)) }
                            OutlinedButton(onClick = { replacing = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                                Text(stringResource(R.string.reports_fill_replace_keep))
                            }
                        }
                    }
                    // Records waiting to be sorted are not "nothing" (reviewer, 2026-12-28: it said both at once).
                    if (filled.lines.isEmpty()) StatusText(stringResource(if (choose != null) R.string.reports_fill_sort_first else R.string.reports_fill_nothing),
                        isError = false, paragraph)
                    if (filledNow) StatusText(stringResource(R.string.reports_filled), isError = false, paragraph)
                }
                filled is Filled.NotAllowed -> StatusText(stringResource(R.string.reports_fill_not_allowed, stringResource(filled.who)), isError = false, paragraph)
                filled == Filled.Loading -> StatusText(stringResource(R.string.working), isError = false, paragraph)
                // Written by people: nothing to fill.
                else -> Unit
            }
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // A short hint, so a screen reader reaches "edit box" quickly (owner, 2026-12-27); what the marks
                    // mean is said once with the formatting buttons below.
                    TextInput(text, { change(it) }, stringResource(R.string.reports_words), kind = InputKind.Lines, enabled = !busy,
                        help = stringResource(R.string.reports_words_help_short), focus = words)
                }
            }
            // Formatting without learning the marks (reviewer, 2026-12-27): a small toolbar, side by side where there is
            // room. Each button puts its mark where the cursor is, as typing would, and the cursor goes back to the words.
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.reports_format_tools), style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { heading() })
                    Text(stringResource(R.string.reports_format_marks), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(Triple(R.string.reports_format_list, "\n• ", "•"), Triple(R.string.reports_format_cell, " | ", "|"),
                            Triple(R.string.reports_format_heading, ":\n", ":")).forEach { (label, mark, glyph) ->
                            androidx.compose.material3.FilledTonalButton(onClick = {
                                // At the very start means the cursor was never placed: the end, where writing goes on.
                                val end = (words.text() ?: text).length
                                val at = words.cursor()?.takeIf { it > 0 } ?: end
                                if (words.insert(at, at, mark)) words.request() else change(text + mark)
                            }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                                // The mark it puts in, shown for sighted readers; the label alone is read aloud.
                                Text(glyph, style = MaterialTheme.typography.titleMedium, modifier = Modifier
                                    .padding(end = 8.dp).semantics { invisibleToUser() })
                                Text(stringResource(label))
                            }
                        }
                    }
                }
            }
            Section { CheckRow(stringResource(R.string.reports_done_check), stringResource(R.string.reports_done_help), done, !busy) { onDone(it) } }
            StatusText(stringResource(R.string.reports_saved_as_written), isError = false, paragraph, live = false)
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.reports_back_to_report)) }
    }
}

/** The words an annual report's document is made with, in the report's language. */
private class DocWords(val title: String, val marker: String?, val notFinished: String, val notWritten: String, val coverTitle: String,
                       val registration: String?, val pdf: AnnualReportPdf.Words, val rtl: Boolean)

/** What publishing to members needs: where, who, and the name said with it. */
internal class Publishing(val orgId: String, val actor: Actor, val myName: String)

/** The whole report as it will read: each section's title and words, to copy, save or share as the official PDF, or as a Word file. */
@Composable
private fun ReadPage(r: AnnualReport, orgName: String, look: mv.mns.ngo.data.OrgLook, design: mv.mns.ngo.data.DocDesign,
                     standing: mv.mns.ngo.data.ReportStanding, onBack: () -> Unit, publishing: Publishing? = null) {
    val draft = standing is mv.mns.ngo.data.ReportStanding.Draft
    val context = LocalContext.current
    // The document's own words are in the report's language, and it reads right to left when that is Dhivehi
    // (owner, 2026-12-28), whatever language the app is in.
    val words = inReportLanguage(r.language) {
        // A draft can be saved and shared at any time (owner, 2026-12-27), as drafts are passed round for comments: it says
        // so at the top, and each section not yet marked done says it is not finished.
        // Changed after it was approved: the changes are an amendment the next general meeting approves (reviewer, 2026-12-27).
        val registration = r.sections.firstOrNull { it.kind == mv.mns.ngo.data.ReportKind.ORGANISATION }?.registration.orEmpty()
        DocWords(
            title = stringResource(R.string.reports_file_title, orgName, r.year).trim(),
            marker = when (standing) {
                mv.mns.ngo.data.ReportStanding.Draft -> stringResource(R.string.reports_draft_marker)
                is mv.mns.ngo.data.ReportStanding.Amended -> stringResource(R.string.reports_amended_marker, reportDate(standing.approvedOn),
                    reportDate(standing.changedOn))
                is mv.mns.ngo.data.ReportStanding.Approved -> null
            },
            notFinished = stringResource(R.string.reports_section_not_finished),
            notWritten = stringResource(R.string.reports_not_written),
            coverTitle = stringResource(R.string.reports_pdf_title, r.year),
            registration = registration.ifBlank { null }?.let { stringResource(R.string.reports_pdf_registration, it) },
            pdf = AnnualReportPdf.Words(stringResource(R.string.reports_pdf_contents), stringResource(R.string.reports_pdf_section),
                stringResource(R.string.reports_pdf_page)),
            rtl = androidx.compose.ui.platform.LocalConfiguration.current.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL)
    }
    val title = words.title
    val marker = words.marker
    val parts = r.sections.mapIndexed { i, s ->
        val heading = "${i + 1}. ${s.title}"
        (if (draft && s.id !in r.done) "$heading (${words.notFinished})" else heading) to r.text(s.id).ifBlank { words.notWritten }
    }
    var status by remember { mutableStateOf<Int?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mv.mns.ngo.ui.home.SharedContent.DOCX)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        status = runCatching {
            context.contentResolver.openOutputStream(uri)!!.use { it.write(mv.mns.ngo.data.Docx.fromHtml(reportDocument(title, parts, marker))) }
        }.fold({ R.string.reports_saved }, { R.string.export_failed })
    }
    // The official document (owner, 2026-12-20): cover, contents with pages, each section on its own pages, numbered.
    val cover = listOfNotNull(words.registration, marker)
    fun pdf(): ByteArray? = runCatching { AnnualReportPdf.make(look, design, orgName, words.coverTitle, cover, parts, words.pdf, words.rtl) }.getOrNull()
    var pdfBytes by remember { mutableStateOf<ByteArray?>(null) }
    val savePdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val bytes = pdfBytes
        if (uri != null && bytes != null) status = runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) } }
            .fold({ R.string.reports_saved }, { R.string.export_failed })
        pdfBytes = null
    }
    val lines = parts.flatMap { (heading, words) -> listOf(heading) + words.lines().map { spokenLine(it) } }
    // Publishing to members (owner, 2026-12-29): the words as they read now, as the draft the executive committee passed
    // or, once the general meeting approved it, as the approved report; published again to replace, or taken back.
    val publishRows = publishing?.let { p ->
        val source = remember { mv.mns.ngo.data.PublishedReportsSource() }
        val published by androidx.compose.runtime.produceState<mv.mns.ngo.data.PublishedReport?>(null, p.orgId, r.year) {
            source.watchAll(p.orgId).collect { a -> a.getOrNull()?.let { all -> value = all.firstOrNull { it.year == r.year } } }
        }
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        val approvedNow = !draft
        var finishing by remember { mutableStateOf(false) }
        fun run(done: Int, action: suspend () -> mv.mns.ngo.data.ActionResult) {
            scope.launch {
                status = when (val result = action()) {
                    mv.mns.ngo.data.ActionResult.Done -> done
                    is mv.mns.ngo.data.ActionResult.Problem -> result.message
                }
            }
        }
        buildList {
            add(ClassicRow.Heading("h-publish", stringResource(R.string.reports_publish_heading)))
            add(ClassicRow.Line("published", published?.let { stageWords(it) } ?: stringResource(R.string.reports_not_published),
                tone = if (published == null) ClassicRow.PLAIN else if (published!!.approved) ClassicRow.GOOD else ClassicRow.WAIT))
            val now = published
            when {
                // Finished: the last step, said; opened again only to correct it, back to approved by the general meeting.
                now != null && now.finished -> add(ClassicRow.Action("reopen", stringResource(R.string.reports_open_again), ClassicRow.QUIET) {
                    run(R.string.reports_opened_again) { source.publish(p.orgId, now.copy(stage = mv.mns.ngo.data.PublishedReport.APPROVED, finishedOn = ""), p.actor) }
                })
                else -> {
                    add(ClassicRow.Action("publish", stringResource(if (approvedNow) R.string.reports_publish_approved else R.string.reports_publish_draft)) {
                        val copy = mv.mns.ngo.data.PublishedReport(r.year, if (approvedNow) mv.mns.ngo.data.PublishedReport.APPROVED else mv.mns.ngo.data.PublishedReport.DRAFT,
                            title, marker.orEmpty(), parts, mv.mns.ngo.data.Conditions.today(), p.myName, version = (published?.version ?: 0) + 1)
                        run(R.string.reports_published_done) { source.publish(p.orgId, copy, p.actor) }
                    })
                    // After the general meeting approved it and it was published so, the authority's approval ends it
                    // (owner, 2026-12-30): asked once more, as the report is then no longer changed.
                    if (now != null && now.approved) {
                        if (!finishing) add(ClassicRow.Action("finish", stringResource(R.string.reports_finish)) { finishing = true })
                        else {
                            add(ClassicRow.Line("finish-ask", stringResource(R.string.reports_finish_ask), live = true))
                            add(ClassicRow.Action("finish-yes", stringResource(R.string.reports_finish_yes), ClassicRow.FILLED) {
                                finishing = false
                                run(R.string.reports_finished_done) { source.publish(p.orgId, now.copy(stage = mv.mns.ngo.data.PublishedReport.FINISHED,
                                    finishedOn = mv.mns.ngo.data.Conditions.today()), p.actor) }
                            })
                            add(ClassicRow.Action("finish-no", stringResource(R.string.quiz_send_not_yet), ClassicRow.QUIET) { finishing = false })
                        }
                    }
                    if (now != null) add(ClassicRow.Action("unpublish", stringResource(R.string.reports_unpublish), ClassicRow.REMOVES) {
                        run(R.string.reports_unpublished_done) { source.withdraw(p.orgId, r.year) }
                    })
                }
            }
        }
    }.orEmpty()
    // One way to take it out, at the top where it is found (owner, 2026-12-30), opening its choices: PDF or Word, shared
    // or saved (a draft saved and shared as a draft); publishing after the words, under its own heading.
    var choosing by remember { mutableStateOf(false) }
    val takeOutRows = listOf<ClassicRow>(
        ClassicRow.Action("save-or-share", stringResource(R.string.reports_save_or_share), ClassicRow.FILLED) { choosing = !choosing }) +
        if (!choosing) emptyList() else listOf(
            ClassicRow.Action("share-pdf", stringResource(if (draft) R.string.reports_share_draft_pdf else R.string.reports_share_pdf)) {
                pdf()?.let { mv.mns.ngo.ui.ShareFile.share(context, it, title.take(120), "application/pdf") } ?: run { status = R.string.export_failed }
            },
            ClassicRow.Action("save-pdf", stringResource(if (draft) R.string.reports_save_draft_pdf else R.string.reports_save_pdf)) {
                pdf()?.let { pdfBytes = it; savePdf.launch("$title.pdf") } ?: run { status = R.string.export_failed }
            },
            ClassicRow.Action("save", stringResource(R.string.reports_save_word)) { save.launch("$title.docx") })
    mv.mns.ngo.ui.meetings.MinutesPage(title, lines, marker, onBack = onBack,
        first = takeOutRows.first(), extra = takeOutRows.drop(1),
        after = publishRows,
        backLabel = stringResource(R.string.reports_back_to_report))
    status?.let { LaunchedEffect(it) { android.widget.Toast.makeText(context, context.getString(it), android.widget.Toast.LENGTH_SHORT).show() } }
}

/** A table row read on the screen: its parts as one sentence ("Dhiraagu, 30,000 MVR"), empty parts left out. */
internal fun spokenLine(line: String): String =
    if (TABLE.containsMatchIn(line)) line.split(TABLE).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ") else line

/** Parts of a table row: " | " between them (typed or filled by the app). */
private val GROUP = Regex("^[0-9]+[.)]\\s+\\S.*")
private val TABLE = Regex("\\s\\|\\s?|\\s?\\|\\s")

/**
 * A Word file (HTML Word opens), laid out as an annual report is (owner, 2026-11-02, BVISM's accepted
 * 2025 report): the title centred and underlined, each section a numbered, underlined heading. In the
 * words: a line starting with "•" or "- " is a list item; lines with " | " between parts are a table
 * (the first row its heading; a row with only its first part filled is a group title across the row);
 * a short line ending with ":" is a small heading ("Decisions:"); other lines are paragraphs. Written in
 * a right-to-left script (Dhivehi, Arabic), the whole file reads right to left, in a Thaana font.
 */
internal fun reportDocument(title: String, parts: List<Pair<String, String>>, draft: String? = null, org: String = ""): String {
    val all = title + parts.joinToString("") { it.first + it.second }
    val rtl = all.any { it in '\u0780'..'\u07BF' || it in '\u0600'..'\u06FF' || it in '\u0590'..'\u05FF' }
    val font = if (rtl) "Faruma, 'MV Boli', Arial" else "Calibri, Arial"
    val style = "body{font-family:$font;font-size:12pt}h1{text-align:center;text-decoration:underline;font-size:16pt}" +
        "h2{text-decoration:underline;font-size:14pt}h3{font-size:13pt;margin-bottom:2pt}h4{font-size:12pt;margin-bottom:2pt}" +
        "table{border-collapse:collapse;width:100%}td,th{border:1px solid #000;padding:4pt;vertical-align:top}"
    return "<html${if (rtl) " dir=\"rtl\"" else ""}><head><meta charset=\"utf-8\"><title>${esc(title)}</title><style>$style</style></head>" +
        "<body${if (rtl) " dir=\"rtl\"" else ""}><h1>${esc(title)}</h1>" +
        // The draft marker in red under the title, where anyone opening the file sees it first.
        (draft?.let { "<p style=\"color:#B00020;font-weight:bold;text-align:center\">${esc(it)}</p>" } ?: "") +
        // The organisation's name under the title where given (a note); a part without a heading is its words alone.
        (if (org.isBlank()) "" else "<p style=\"text-align:center\">${esc(org)}</p>") +
        parts.joinToString("") { (heading, words) -> (if (heading.isBlank()) "" else "<h2>${esc(heading)}</h2>") + blocks(words) } + "</body></html>"
}

private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

/** A section's words as paragraphs, lists, tables and small headings (see [reportDocument]). */
private fun blocks(words: String): String {
    val out = StringBuilder()
    val paragraph = mutableListOf<String>()
    val items = mutableListOf<String>()
    val rows = mutableListOf<List<String>>()
    fun flush() {
        if (paragraph.isNotEmpty()) out.append("<p>").append(paragraph.joinToString("<br>") { esc(it) }).append("</p>")
        if (items.isNotEmpty()) out.append("<ul>").append(items.joinToString("") { "<li>${esc(it)}</li>" }).append("</ul>")
        if (rows.isNotEmpty()) {
            val width = rows.maxOf { it.size }
            out.append("<table>")
            rows.forEachIndexed { i, r ->
                val cells = r + List(width - r.size) { "" }
                out.append("<tr>").append(when {
                    i == 0 -> cells.joinToString("") { "<th>${esc(it)}</th>" }
                    width > 1 && cells.drop(1).all { it.isEmpty() } -> "<td colspan=\"$width\"><b>${esc(cells[0])}</b></td>"
                    else -> cells.joinToString("") { "<td>${esc(it)}</td>" }
                }).append("</tr>")
            }
            out.append("</table>")
        }
        paragraph.clear(); items.clear(); rows.clear()
    }
    val all = words.lines().map { it.trim() }
    all.forEachIndexed { i, line ->
        // A line on its own between empty lines (owner's 2026 report: "1. Laws, policies and national plans").
        val starts = i == 0 || all[i - 1].isEmpty()
        val alone = starts && (i == all.lastIndex || all[i + 1].isEmpty())
        when {
            line.isEmpty() -> flush()
            TABLE.containsMatchIn(line) -> { if (rows.isEmpty()) flush(); rows += line.split(TABLE).map { it.trim() } }
            line.startsWith("•") || line.startsWith("- ") -> { if (items.isEmpty()) flush(); items += line.removePrefix("•").removePrefix("- ").trim() }
            // A numbered group's name standing alone is a heading over the smaller ones under it, so the parts of a long
            // section are found by heading in Word, as in the ministry's reports.
            alone && GROUP.matches(line) && line.length <= 160 && !line.endsWith(".") -> { flush(); out.append("<h3>").append(esc(line)).append("</h3>") }
            // A title ending in ":" heads what follows: short anywhere, longer when it starts a paragraph (owner's 2026
            // report: long activity titles with their words straight under them came out as plain paragraphs).
            line.endsWith(":") && (line.length <= 80 || (starts && line.length <= 160)) -> { flush(); out.append("<h4>").append(esc(line)).append("</h4>") }
            else -> { if (paragraph.isEmpty()) flush(); paragraph += line }
        }
    }
    flush()
    return out.toString()
}

/** The format: its sections in order, each opening to change; add one; start from pasted headings. */
@Composable
private fun FormatPage(year: String?, sections: List<ReportSection>, saved: Boolean, busy: Boolean, notice: Notice?, returnTo: String?,
                       onSection: (String?) -> Unit, onMove: (String, Int) -> Unit, onPaste: () -> Unit, onSaveStarter: () -> Unit,
                       onDesign: (() -> Unit)? = null, onBack: () -> Unit, language: String = "", onLanguage: (String) -> Unit = {},
                       /** A year's report whose sections differ from the organisation's format: bring them to it. */
                       onAdopt: (() -> Unit)? = null) {
    val change = stringResource(R.string.access_change)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("intro", stringResource(if (year == null) R.string.reports_format_intro else R.string.reports_this_format_intro)))
        // The report's own language (owner, 2026-12-28); a format saved before it was asked: the app's language, said so.
        add(ClassicRow.Choice("language", stringResource(R.string.reports_language), REPORT_LANGUAGES, language.ifBlank { null }) { if (!busy) onLanguage(it) })
        if (language.isBlank()) add(ClassicRow.Line("language-help", stringResource(R.string.reports_language_not_chosen)))
        if (!saved) {
            add(ClassicRow.Line("starter", stringResource(R.string.reports_format_starter)))
            add(ClassicRow.Action("use-starter", stringResource(R.string.reports_format_use_starter), ClassicRow.FILLED, enabled = !busy, onClick = onSaveStarter))
        } else {
            add(ClassicRow.Action("add", stringResource(R.string.reports_format_add), ClassicRow.FILLED, enabled = !busy) { onSection(null) })
        }
        onAdopt?.let {
            add(ClassicRow.Line("adopt-help", stringResource(R.string.reports_adopt_help)))
            add(ClassicRow.Action("adopt", stringResource(R.string.reports_adopt), ClassicRow.FILLED, enabled = !busy, onClick = it))
        }
        add(ClassicRow.Action("paste", stringResource(R.string.reports_format_paste), enabled = !busy, onClick = onPaste))
        onDesign?.let { add(ClassicRow.Action("design", stringResource(R.string.reports_design), enabled = !busy, onClick = it)) }
        add(ClassicRow.Heading("h-sections", pluralStringResource(R.plurals.reports_sections_count, sections.size, sections.size)))
        sections.forEachIndexed { i, s ->
            add(ClassicRow.Item(s.id, "${i + 1}. ${s.title}", reportKindName(s.kind), if (saved) change else null, onClick = if (saved) ({ onSection(s.id) }) else null))
            // Moving as two small buttons under the section, not two full-width ones (reviewer, 2026-12-27); each named
            // in full for screen readers, and the section is focused again after, its new number said.
            if (saved && sections.size > 1) add(ClassicRow.Chips("move-${s.id}", listOfNotNull(
                ClassicRow.Chip("up-${s.id}", stringResource(R.string.reports_move_up, s.title), R.drawable.ic_move_up) { if (!busy) onMove(s.id, -1) }
                    .takeIf { i > 0 },
                ClassicRow.Chip("down-${s.id}", stringResource(R.string.reports_move_down, s.title), R.drawable.ic_move_down) { if (!busy) onMove(s.id, 1) }
                    .takeIf { i < sections.lastIndex })))
        }
        add(ClassicRow.Action("back", stringResource(if (year == null) R.string.reports_back else R.string.reports_back_to_report), onClick = onBack))
    }
    ClassicPage(top = { ReportHeading(stringResource(if (year == null) R.string.reports_format else R.string.reports_this_format)) }, rows = rows, focusId = returnTo)
}

/** Adding or changing a section: its title, what fills it, and the ministry's instructions. */
@Composable
private fun SectionFormatPage(existing: ReportSection?, groups: List<mv.mns.ngo.data.Group>, busy: Boolean, notice: Notice?,
                              onSave: (ReportSection) -> Unit, onRemove: (() -> Unit)?, onCancel: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    var group by rememberSaveable { mutableStateOf(existing?.group.orEmpty()) }
    // Whose meetings (reviewer, 2026-12-21): main committees by default for a new section; one saved before says what it said.
    var scope by rememberSaveable { mutableStateOf(when {
        existing == null -> ReportSection.MAIN
        existing.effectiveScope.isNotEmpty() -> existing.effectiveScope
        existing.group.isEmpty() -> ReportSection.ALL
        else -> ReportSection.CHOSEN
    }) }
    var chosenGroups by rememberSaveable { mutableStateOf(existing?.let { e -> if (e.scope.isEmpty() && e.group.isNotEmpty()) listOf(e.group) else e.groups }.orEmpty()) }
    // A new committee section is about the one top-level committee, when there is just one (the governing body,
    // as annual reports list); "every committee" stays a choice, and with several the person chooses.
    var groupChosen by rememberSaveable { mutableStateOf(existing != null) }
    var registration by rememberSaveable { mutableStateOf(existing?.registration.orEmpty()) }
    var registeredOn by rememberSaveable { mutableStateOf(existing?.registeredOn.orEmpty()) }
    var kind by rememberSaveable { mutableStateOf(existing?.kind ?: ReportKind.WRITTEN) }
    var help by rememberSaveable { mutableStateOf(existing?.help.orEmpty()) }
    var removing by rememberSaveable { mutableStateOf(false) }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { ReportHeading(stringResource(if (existing == null) R.string.reports_format_add else R.string.reports_format_change)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            notice != null -> StatusText(notice.spoken(), notice.isError, paragraph)
        }
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(title, { title = it }, stringResource(R.string.reports_section_title), enabled = !busy)
            }
            DropDownChoice(stringResource(R.string.reports_section_kind), ReportKind.ALL.map { it to reportKindName(it) }, kind, !busy) { kind = it }
            if (kind == ReportKind.MEETINGS) {
                DropDownChoice(stringResource(R.string.reports_meetings_whose), listOf(
                    ReportSection.MAIN to stringResource(R.string.reports_meetings_main),
                    ReportSection.ASSEMBLY to stringResource(R.string.reports_meetings_assembly),
                    ReportSection.ALL to stringResource(R.string.reports_meetings_all),
                    ReportSection.CHOSEN to stringResource(R.string.reports_meetings_chosen)), scope, !busy) { scope = it }
                if (scope == ReportSection.CHOSEN) {
                    // A group no longer listed (closed) is kept as chosen, and can be taken off.
                    val listed = groups.map { it.id to it.name } + chosenGroups.filter { id -> groups.none { it.id == id } }
                        .map { it to stringResource(R.string.reports_section_group_closed) }
                    listed.forEach { (id, name) ->
                        CheckRow(name, null, id in chosenGroups, !busy) { on -> chosenGroups = if (on) chosenGroups + id else chosenGroups - id }
                    }
                }
                // The preview: which groups' meetings it will count; a joint meeting counts once, with the group keeping it.
                val whose = ReportSection("", "", kind, scope = scope, groups = chosenGroups).meetingGroups(groups)
                val names = groups.filter { whose == null || it.id in whose }.map { it.name }
                Text(if (names.isEmpty()) stringResource(R.string.reports_meetings_from_none) else stringResource(R.string.reports_meetings_from, names.joinToString(", ")),
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            }
            if (kind == ReportKind.COMMITTEE) {
                // A group no longer listed (closed) is kept as chosen.
                val top = groups.filter { it.parent == null }
                if (!groupChosen && kind == ReportKind.COMMITTEE && top.size == 1) LaunchedEffect(Unit) { group = top.single().id; groupChosen = true }
                DropDownChoice(stringResource(R.string.reports_section_group),
                    listOf("" to stringResource(R.string.reports_section_group_all)) + groups.map { it.id to it.name } +
                        (if (group.isNotEmpty() && groups.none { it.id == group }) listOf(group to stringResource(R.string.reports_section_group_closed)) else emptyList()),
                    group, !busy) { group = it; groupChosen = true }
            }
            if (kind == ReportKind.ORGANISATION) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextInput(registration, { registration = it }, stringResource(R.string.reports_section_registration), enabled = !busy)
                    TextInput(registeredOn, { registeredOn = it }, stringResource(R.string.reports_section_registered_on), enabled = !busy,
                        help = stringResource(R.string.reports_section_registered_on_help))
                }
            }
            Column(Modifier.padding(16.dp)) {
                TextInput(help, { help = it }, stringResource(R.string.reports_section_help), kind = InputKind.Lines, enabled = !busy,
                    help = stringResource(R.string.reports_section_help_help))
            }
        }
        Button(onClick = {
            val about = kind == ReportKind.COMMITTEE
            val meetings = kind == ReportKind.MEETINGS
            val org = kind == ReportKind.ORGANISATION
            onSave(ReportSection(existing?.id ?: ReportSection.newId(), title.trim(), kind, help.trim(),
                scope = if (meetings) scope else "", groups = if (meetings && scope == ReportSection.CHOSEN) chosenGroups else emptyList(),
                group = if (about) group else "", registration = if (org) registration.trim() else "", registeredOn = if (org) registeredOn.trim() else ""))
        },
            enabled = !busy && title.isNotBlank() && !(kind == ReportKind.MEETINGS && scope == ReportSection.CHOSEN && chosenGroups.isEmpty()),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.reports_save)) }
        if (onRemove != null) {
            if (!removing) OutlinedButton(onClick = { removing = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.reports_section_remove))
            } else {
                StatusText(stringResource(R.string.reports_section_remove_sure), isError = true, paragraph)
                Button(onClick = onRemove, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.reports_section_remove_yes)) }
            }
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** Starting the format from the ministry's headings, pasted one per line. */
@Composable
private fun PastePage(busy: Boolean, notice: Notice?, onUse: (String) -> Unit, onCancel: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val count = ReportFormat.fromHeadings(text).sections.size
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { ReportHeading(stringResource(R.string.reports_format_paste)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            notice != null -> StatusText(notice.spoken(), notice.isError, paragraph)
        }
        Text(stringResource(R.string.reports_paste_intro), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(text, { text = it }, stringResource(R.string.reports_paste_box), kind = InputKind.Lines, enabled = !busy)
            }
        }
        if (text.isNotBlank()) StatusText(pluralStringResource(R.plurals.reports_sections_count, count, count), isError = false, paragraph)
        Button(onClick = { onUse(text) }, enabled = !busy && count > 0, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.reports_paste_use))
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

// ---- Filling sections from the app ---------------------------------------------------------------

/** What the app can put into a section: words ready, not allowed for this person, still loading, or nothing (written by people). */
internal sealed interface Filled {
    data class Ready(val lines: List<String>) : Filled
    data class NotAllowed(val who: Int) : Filled
    data object Loading : Filled
    data object Written : Filled
}

/** The data the fillable sections use, read only for those allowed to see it (null while not read). */
private class FillData(val activities: List<Activity>?, approved: List<FinanceEntry>?, val settings: FinanceSettings?, val budgets: List<Budget>?,
                       contacts: List<mv.mns.ngo.data.Contact>?) {
    /** The approved entries as reports show them (a well-wisher's name never appears); null until both are read. */
    val entries: List<FinanceEntry>? = if (approved == null || contacts == null) null else mv.mns.ngo.data.FinanceMath.forReports(approved, contacts)
}

@Composable
private fun rememberFillData(membership: Membership): FillData {
    val orgId = membership.orgId
    var activities by remember { mutableStateOf<List<Activity>?>(null) }
    var entries by remember { mutableStateOf<List<FinanceEntry>?>(null) }
    var settings by remember { mutableStateOf<FinanceSettings?>(null) }
    var budgets by remember { mutableStateOf<List<Budget>?>(null) }
    var contacts by remember { mutableStateOf<List<mv.mns.ngo.data.Contact>?>(null) }
    val seesActivities = membership.can(Permission.ViewActivities.id)
    val seesFinance = membership.can(Permission.ViewFinance.id)
    LaunchedEffect(orgId, seesActivities) { if (seesActivities) ActivitiesSource().watchList(orgId).collect { a -> a.getOrNull()?.let { activities = it } } }
    LaunchedEffect(orgId, seesFinance) {
        if (seesFinance) {
            val finance = FinanceSource()
            launch { finance.watchEntries(orgId, approvedOnly = true).collect { a -> a.getOrNull()?.let { entries = it } } }
            launch { finance.watchSettings(orgId).collect { a -> a.getOrNull()?.let { settings = it } } }
            launch { finance.watchBudgets(orgId).collect { a -> a.getOrNull()?.let { budgets = it } } }
            launch { finance.watchContacts(orgId).collect { a -> a.getOrNull()?.let { contacts = it } } }
        }
    }
    return remember(activities, entries, settings, budgets, contacts) { FillData(activities, entries, settings, budgets, contacts) }
}

/** The words the app offers for a section of [kind] in [year]. */
@Composable
private fun fillFor(s: ReportSection, year: String, choices: mv.mns.ngo.data.SectionChoices, membership: Membership, d: FillData, read: SectionRead): Filled = when (s.kind) {
    // Read once when the section opens (meetings, members, committees, approval).
    ReportKind.MEETINGS, ReportKind.COMMITTEE, ReportKind.APPROVAL -> readFill(read, choices, year)
    ReportKind.MEMBERS -> if (!membership.can(Permission.ViewPeople.id)) Filled.NotAllowed(R.string.perm_people_view_title) else readFill(read, choices, year)
    ReportKind.ORGANISATION -> {
        val name = membership.name.orEmpty()
        Filled.Ready(listOfNotNull(
            s.registeredOn.takeIf { it.isNotBlank() }?.let { stringResource(R.string.reports_fill_registered_on, name, it) },
            s.registration.takeIf { it.isNotBlank() }?.let { stringResource(R.string.reports_fill_registration_number, it) },
            stringResource(R.string.reports_fill_period, name, reportDate("$year-01-01"), reportDate("$year-12-31"))))
    }
    ReportKind.ACTIVITIES -> when {
        !membership.can(Permission.ViewActivities.id) -> Filled.NotAllowed(R.string.perm_activities_view_title)
        d.activities == null -> Filled.Loading
        else -> {
            val inYear = d.activities.filter { it.date.startsWith(year) }
            // As sorted under the report's categories; the whole year grouped by kind until anything is sorted.
            Filled.Ready(sortedActivityLines(inYear, choices) ?: ReportBuilder.groups(inYear).map { "• " + mv.mns.ngo.ui.activities.draftFor(it) })
        }
    }
    ReportKind.FINANCE -> when {
        !membership.can(Permission.ViewFinance.id) -> Filled.NotAllowed(R.string.perm_finance_view_title)
        d.entries == null || d.settings == null -> Filled.Loading
        // The year's statement as tables, worked out from the approved entries (totals always add up).
        else -> Filled.Ready(statementLines(mv.mns.ngo.data.YearStatements.of(year, d.settings.accounts, d.entries, d.budgets.orEmpty(),
            choices.groupBy.ifEmpty { mv.mns.ngo.data.SectionChoices.BY_BUDGET }, reportTag()), choices))
    }
    ReportKind.PLANS -> when {
        !membership.can(Permission.ViewFinance.id) -> Filled.NotAllowed(R.string.perm_finance_view_title)
        d.budgets == null || d.settings == null -> Filled.Loading
        else -> {
            val next = (year.toInt() + 1).toString()
            Filled.Ready(planLines(d.budgets.filter { it.year == next }, d.settings.openAccounts.firstOrNull()?.currency.orEmpty(),
                byProgramme = choices.groupBy != mv.mns.ngo.data.SectionChoices.BY_NONE))
        }
    }
    else -> Filled.Written
}

/** What "Choose what goes in" says on a section's page; null for sections with nothing to choose, or that this person cannot fill. */
@Composable
private fun chooseSummary(s: ReportSection, c: mv.mns.ngo.data.SectionChoices, activities: List<Activity>?, read: SectionRead, membership: Membership): String? = when (s.kind) {
    ReportKind.ACTIVITIES -> if (!membership.can(Permission.ViewActivities.id) || activities == null) null else {
        val open = unsortedCount(activities, c)
        val all = mv.mns.ngo.data.ActivitySort.items(activities).size
        if (c.categories.isEmpty()) stringResource(R.string.choose_activities_not_yet)
        else stringResource(R.string.choose_summary_activities, all - open, all, c.categories.size, activities.size) +
            (if (open > 0) " " + stringResource(R.string.choose_unsorted_left, open) else "")
    }
    // Tick what goes in: how many are left out so far.
    ReportKind.MEETINGS -> if (read !is SectionRead.Meetings) null else
        pluralStringResource(R.plurals.choose_summary_left_out, c.leftOut.size, c.leftOut.size)
    ReportKind.MEMBERS -> if (read !is SectionRead.Members || !membership.can(Permission.ViewPeople.id)) null else
        pluralStringResource(R.plurals.choose_summary_left_out, c.leftOut.size, c.leftOut.size)
    // Who signs: as many as the ministry's form has rows for, chosen by position.
    ReportKind.APPROVAL -> if (read !is SectionRead.Approval) null else
        mv.mns.ngo.data.ReportSigners.of(read.holders, read.order, c.leftOut).size.let { pluralStringResource(R.plurals.choose_summary_signers, it, it) }
    ReportKind.FINANCE -> if (!membership.can(Permission.ViewFinance.id)) null else stringResource(R.string.choose_summary_finance, when (c.groupBy) {
        mv.mns.ngo.data.SectionChoices.BY_PROGRAMME -> stringResource(R.string.choose_by_programme)
        mv.mns.ngo.data.SectionChoices.BY_KIND -> stringResource(R.string.choose_by_kind)
        else -> stringResource(R.string.choose_by_budget)
    })
    ReportKind.PLANS -> if (!membership.can(Permission.ViewFinance.id)) null else stringResource(R.string.choose_summary_plans,
        stringResource(if (c.groupBy == mv.mns.ngo.data.SectionChoices.BY_NONE) R.string.choose_one_list else R.string.choose_by_programme))
    else -> null
}

/**
 * What a section needs from other modules, read once (owner: the report needs what happened, not live
 * screens) and kept while the person moves between the section and "Choose what goes in".
 */
internal sealed interface SectionRead {
    data object Loading : SectionRead
    /** Nothing to read: written by people, or filled from live data (activities, finance). */
    data object Nothing : SectionRead
    data object Failed : SectionRead
    data class Meetings(val years: List<mv.mns.ngo.data.YearMeetings>) : SectionRead
    data class Members(val changes: mv.mns.ngo.data.MemberChanges) : SectionRead
    data class Committee(val year: mv.mns.ngo.data.CommitteeYear) : SectionRead
    data class Lines(val lines: List<String>) : SectionRead
    /** The approval: the meetings that may approve the report, who holds each position, and the positions' order. */
    data class Approval(val meetings: List<mv.mns.ngo.data.Meeting>, val holders: mv.mns.ngo.data.OfficeHolders?, val order: List<String>) : SectionRead
}

/** Reads [s]'s data once per year and section into [cache] (meetings, members, committees, approval). */
@Composable
private fun sectionRead(s: ReportSection, year: String, orgId: String, canPeople: Boolean,
                        cache: androidx.compose.runtime.snapshots.SnapshotStateMap<String, SectionRead>): SectionRead {
    // What is read is turned into the report's words: in its own language.
    val context = LocalContext.current.inLanguage(LocalReportLanguage.current)
    val key = "$year/${s.id}/${s.kind}/${s.group}/${s.scope}/${s.groups}"
    val reads = s.kind in setOf(ReportKind.MEETINGS, ReportKind.COMMITTEE, ReportKind.APPROVAL, ReportKind.CLASSES) || (s.kind == ReportKind.MEMBERS && canPeople)
    LaunchedEffect(key, reads) {
        if (!reads || cache[key].let { it != null && it != SectionRead.Failed }) return@LaunchedEffect
        cache[key] = SectionRead.Loading
        // A section about one committee or team takes only its meetings or people.
        fun <T> about(list: List<T>, id: (T) -> String) = if (s.group.isEmpty()) list else list.filter { id(it) == s.group }
        val source = mv.mns.ngo.data.ReportFillSource()
        val people = mv.mns.ngo.data.ReportPeopleSource()
        // Office holders are readable by everyone in the organisation; a failure only leaves them out.
        suspend fun holders() = runCatching { people.officeHolders(orgId) }.getOrNull()
        val lang = context.resources.configuration.locales[0].language
        cache[key] = runCatching {
            when (s.kind) {
                ReportKind.MEETINGS -> {
                    val whose = s.meetingGroups(source.groups(orgId))
                    SectionRead.Meetings(source.meetings(orgId, year).filter { whose == null || it.group.id in whose })
                }
                // Office holders of the organisation belong to the section about all committees only.
                ReportKind.COMMITTEE -> {
                    val positions = runCatching { mv.mns.ngo.data.PositionsSource().watchList(orgId).first().getOrThrow() }.getOrDefault(emptyList())
                    SectionRead.Committee(mv.mns.ngo.data.CommitteeYears.of(year, source.groups(orgId), holders(), positions, s.group,
                        lang, people.register(orgId)))
                }
                ReportKind.MEMBERS -> SectionRead.Members(people.changes(orgId, year))
                // Each class's days read on their own: one that cannot be read leaves only its days out.
                ReportKind.CLASSES -> {
                    val classes = mv.mns.ngo.data.ClassesSource()
                    val all = classes.watchAll(orgId).first().getOrThrow()
                    val days = all.associate { c -> c.id to runCatching { classes.watchSessions(orgId, c.id).first().getOrThrow() }.getOrNull() }
                    SectionRead.Lines(classLines(context, mv.mns.ngo.data.ClassesInYear.of(year, all, days)))
                }
                ReportKind.APPROVAL -> {
                    val positions = runCatching { mv.mns.ngo.data.PositionsSource().watchList(orgId).first().getOrThrow() }.getOrDefault(emptyList())
                    // Who signs, named in the report's language where a name in it is given (owner, 2026-12-29).
                    val register = people.register(orgId)
                    val named = holders()?.let { h -> h.copy(now = h.now.map { o -> o.copy(
                        position = positions.firstOrNull { it.id == o.positionId }?.nameIn(lang) ?: o.position,
                        name = o.memberId?.let { register[it] }?.nameIn(lang) ?: o.name) }) }
                    SectionRead.Approval((source.meetings(orgId, year) + source.meetings(orgId, (year.toInt() + 1).toString()))
                        .flatMap { it.meetings }, named, positions.map { it.id })
                }
                else -> SectionRead.Nothing
            }
        }.getOrElse { SectionRead.Failed }
    }
    return if (!reads) SectionRead.Nothing else cache[key] ?: SectionRead.Loading
}

/** The words from what was read, with the section's choices. */
@Composable
private fun readFill(read: SectionRead, choices: mv.mns.ngo.data.SectionChoices, year: String): Filled {
    val context = LocalContext.current
    return when (read) {
        SectionRead.Loading -> Filled.Loading
        SectionRead.Nothing -> Filled.Written
        SectionRead.Failed -> Filled.Ready(emptyList())
        is SectionRead.Meetings -> Filled.Ready(meetingLines(context, read.years, choices))
        is SectionRead.Members -> Filled.Ready(memberLines(context, read.changes, choices))
        is SectionRead.Committee -> Filled.Ready(committeeWords(context, read.year, year))
        is SectionRead.Lines -> Filled.Ready(read.lines)
        is SectionRead.Approval -> Filled.Ready(approvalLines(context, read.meetings, year, read.holders, read.order, choices.leftOut))
    }
}

/**
 * Each meeting of the year as the ministry's format asks (owner, 2026-11-02, BVISM's accepted 2025
 * report): "Executive committee: 11 meetings.", then for each "Meeting 1:", its date, how many were
 * present, and the decisions taken, each as an item (a vote with its count). From the group's own
 * record (decisions that passed), or what it shared where its own record cannot be read. Meetings and
 * decisions ticked off in "Choose what goes in" ([c] leftOut, see [reportMeetings]) are not said.
 */
internal fun meetingLines(context: android.content.Context, years: List<mv.mns.ngo.data.YearMeetings>, c: mv.mns.ngo.data.SectionChoices): List<String> =
    reportMeetings(context, years).flatMap { (group, all) ->
        val chosen = all.filter { it.key !in c.leftOut }
        buildList {
            add(context.resources.getQuantityString(R.plurals.reports_fill_group_meetings, chosen.size,
                group.nameIn(context.resources.configuration.locales[0].language), chosen.size))
            chosen.forEachIndexed { i, m ->
                val decisions = m.decisions.filter { it.first !in c.leftOut }.map { it.second }
                add("")
                add(context.getString(if (m.kind == mv.mns.ngo.data.Meeting.ANNUAL) R.string.reports_fill_meeting_agm else R.string.reports_fill_meeting_n, i + 1))
                add(context.getString(R.string.reports_fill_date, reportDate(context, m.date)))
                add(if (m.total > 0) context.getString(R.string.reports_fill_attended_of, m.present, m.total) else context.getString(R.string.reports_fill_attended, m.present))
                if (decisions.isEmpty()) add(context.getString(R.string.reports_fill_no_decisions))
                else { add(context.getString(R.string.reports_fill_decisions_heading)); decisions.forEach { add("• $it") } }
            }
            add("")
        }
    }

/** One meeting as the report says it; [key] "m:<id>", and each decision with its key "d:<meeting id>:<n>" (for leaving out). */
internal class ReportMeeting(val key: String, val date: String, val kind: String, val present: Int, val total: Int, val decisions: List<Pair<String, String>>)

/** Each group's meetings of the year, by date, from its own record or what it shared. */
internal fun reportMeetings(context: android.content.Context, years: List<mv.mns.ngo.data.YearMeetings>): List<Pair<mv.mns.ngo.data.Group, List<ReportMeeting>>> =
    years.map { y ->
        y.group to (y.meetings.map { m ->
            ReportMeeting("m:" + m.id, m.date, m.kind, m.present.size, m.total,
                m.decisions.mapIndexedNotNull { n, d -> if (d.passed) "d:${m.id}:$n" to (d.text.trim() + votes(context, d)) else null })
        } + y.shared.map { m ->
            ReportMeeting("m:" + m.id, m.date, m.kind, m.present.size, m.total, m.decisions.mapIndexed { n, d -> "d:${m.id}:$n" to d })
        }).sortedBy { it.date }
    }

/** A vote's count after its decision; nothing for decisions agreed by everyone. */
private fun votes(context: android.content.Context, d: mv.mns.ngo.data.Decision): String =
    if (d.how == mv.mns.ngo.data.Decision.BY_VOTE) " " + context.getString(R.string.reports_fill_votes, d.inFavour, d.against, d.abstained) else ""

/**
 * The committee section (owner, 2026-11-03): each committee with its seats in the organisation's positions order
 * ("1. Raees, Hussain Shareef"), then its changes during the year with their dates, or one line saying there were
 * none; office holders in no committee after (only when the section is about every committee).
 */
internal fun committeeWords(context: android.content.Context, cy: mv.mns.ngo.data.CommitteeYear, year: String): List<String> = buildList {
    fun seatLine(i: Int, seat: mv.mns.ngo.data.CommitteeSeat) = "${i + 1}. " + if (seat.position.isBlank()) seat.name else "${seat.position}, ${seat.name}"
    cy.blocks.forEach { b ->
        add(b.name + ":")
        if (b.seats.isEmpty()) add(context.getString(R.string.reports_fill_nobody))
        b.seats.forEachIndexed { i, seat -> add(seatLine(i, seat)) }
        add("")
        if (b.changes.isEmpty()) add(context.getString(R.string.reports_fill_no_changes, b.name, year))
        else {
            add(context.getString(R.string.reports_fill_changes_heading))
            b.changes.forEach { c ->
                add("• " + context.getString(R.string.reports_fill_served_as_until, c.name, c.position, reportDate(context, c.until)) +
                    if (c.by.isNotBlank()) " " + context.getString(R.string.reports_fill_took_over, c.by, reportDate(context, c.from.ifBlank { c.until })) else "")
            }
        }
        add("")
    }
    if (cy.others.isNotEmpty()) {
        add(context.getString(R.string.reports_fill_office_holders))
        cy.others.forEachIndexed { i, seat -> add(seatLine(i, seat)) }
        add("")
    }
}

/**
 * For next year's plans: what is held every year but not planned for that year yet (see [PlanSuggestions]), so
 * nothing is forgotten; Finance, Budgets makes their budgets. Null for other sections, or when all are planned.
 */
private fun plansWarning(context: android.content.Context, s: ReportSection, year: String, d: FillData, membership: Membership): String? {
    if (s.kind != ReportKind.PLANS || !membership.can(Permission.ViewFinance.id)) return null
    val budgets = d.budgets ?: return null
    val entries = d.entries ?: return null
    val next = ((year.toIntOrNull() ?: return null) + 1).toString()
    val missing = mv.mns.ngo.data.PlanSuggestions.of(budgets, entries, next)
    return if (missing.isEmpty()) null else context.getString(R.string.reports_plans_missing, next, missing.joinToString(", ") { it.last.name })
}

/** What needs putting right before the committee section is filled; null when nothing. */
internal fun committeeWarning(context: android.content.Context, cy: mv.mns.ngo.data.CommitteeYear): String? = listOfNotNull(
    cy.notLinked.takeIf { it.isNotEmpty() }?.let { context.getString(R.string.reports_committee_not_linked, it.joinToString(", ")) },
    cy.shared.takeIf { it.isNotEmpty() }?.let { context.getString(R.string.reports_committee_shared, it.joinToString(", ")) }
).joinToString(" ").ifBlank { null }

/**
 * Who joined and who left during the year, and the members now. With member numbers, each list is a
 * table (number, name; and why someone left), as the ministry's sample has them; otherwise one name per
 * item. Members ticked off in "Choose what goes in" ([c] leftOut "j:id" and "l:id") are not said.
 */
internal fun memberLines(context: android.content.Context, all: mv.mns.ngo.data.MemberChanges, c: mv.mns.ngo.data.SectionChoices): List<String> = buildList {
    val joined = all.joined.filter { "j:" + it.id !in c.leftOut }
    val left = all.left.filter { "l:" + it.id !in c.leftOut }
    fun heading(text: String, empty: Boolean) = if (empty) text.trimEnd(':') + "." else text
    val number = context.getString(R.string.reports_fill_member_number)
    val name = context.getString(R.string.reports_fill_name)
    // Names as given in the report's language (owner, 2026-12-29), else as recorded.
    val lang = context.resources.configuration.locales[0].language
    add(heading(context.resources.getQuantityString(R.plurals.reports_fill_joined, joined.size, joined.size), joined.isEmpty()))
    if (joined.any { it.number.isNotEmpty() }) { add("$number | $name"); joined.forEach { add("${it.number} | ${it.nameIn(lang)}") } }
    else joined.forEach { add("• ${it.nameIn(lang)}") }
    add("")
    add(heading(context.resources.getQuantityString(R.plurals.reports_fill_left, left.size, left.size), left.isEmpty()))
    fun why(m: mv.mns.ngo.data.ReportMember) = m.reason?.takeIf { it.isNotBlank() }?.let { reasonWords(context, it) }.orEmpty()
    if (left.any { it.number.isNotEmpty() }) {
        add("$number | $name | ${context.getString(R.string.reports_fill_reason)}")
        left.forEach { add("${it.number} | ${it.nameIn(lang)} | ${why(it)}") }
    } else left.forEach { add("• " + if (why(it).isEmpty()) it.nameIn(lang) else "${it.nameIn(lang)} (${why(it)})") }
    add("")
    add(context.resources.getQuantityString(R.plurals.reports_fill_members_now, all.now, all.now))
}

/** Ready-made reasons for leaving in words; the organisation's own reasons are already words. */
private fun reasonWords(context: android.content.Context, reason: String): String = when (reason) {
    "@resigned" -> context.getString(R.string.reason_resigned)
    "@removed" -> context.getString(R.string.reason_removed)
    "@suspended" -> context.getString(R.string.reason_suspended)
    "@died" -> context.getString(R.string.reason_died)
    else -> reason
}

/** "Arabic class: 24 students. Held on 30 days, attendance 82%." One line a class; none: one line saying so. */
internal fun classLines(context: android.content.Context, classes: List<mv.mns.ngo.data.ClassYear>): List<String> =
    if (classes.isEmpty()) listOf(context.getString(R.string.reports_fill_classes_none))
    else classes.map { c ->
        listOfNotNull(context.resources.getQuantityString(R.plurals.reports_fill_class_students, c.students, c.name, c.students),
            c.days?.let { context.resources.getQuantityString(R.plurals.reports_fill_class_days, it, it) },
            c.attendance?.let { context.getString(R.string.reports_fill_class_attendance, it) }).joinToString(" ")
    }

/**
 * A section's first words for the list, as reading (reviewer, 2026-12-27: Finance showed rows of a table with their |
 * marks): table rows and list marks left out of the preview; the whole table stays in the section and the document.
 */
internal fun previewOf(text: String): String? = text.lines().map { it.trim() }
    .filter { it.isNotEmpty() && !it.contains(" | ") && !it.startsWith("|") }
    .joinToString(" ") { it.removePrefix("• ").trimEnd(':') }.take(160).ifBlank { null }

/** The annual general meeting after [year], where its report is approved. */
internal fun reportMeeting(meetings: List<mv.mns.ngo.data.Meeting>, year: String): mv.mns.ngo.data.Meeting? =
    meetings.filter { it.kind == mv.mns.ngo.data.Meeting.ANNUAL && it.date > "$year-12-31" }.minByOrNull { it.date }

/** The passed decision of that meeting marked as approving [year]'s report; null while the report is a draft. */
internal fun reportApproval(meetings: List<mv.mns.ngo.data.Meeting>, year: String): mv.mns.ngo.data.Decision? =
    reportMeeting(meetings, year)?.decisions?.firstOrNull { it.approvesReport == year && it.passed }

/**
 * Approval: the annual general meeting after the year that approves the report (or a line to complete
 * after it), a table to sign for each office holder, and "Prepared by" and "Checked by" to sign.
 */
internal fun approvalLines(context: android.content.Context, meetings: List<mv.mns.ngo.data.Meeting>, year: String, h: mv.mns.ngo.data.OfficeHolders?,
                           positionOrder: List<String> = emptyList(), leftOut: Set<String> = emptySet()): List<String> {
    val agm = reportMeeting(meetings, year)
    fun s(id: Int) = context.getString(id)
    return buildList {
        // As the ministry's form says it (owner, 2026-12-27; BVISM 2025: "by a majority of the 33 members who voted"): the
        // vote on the report when the meeting recorded one, otherwise how many were present.
        // Only a decision marked as approving this year's report says it was approved (reviewer, 2026-12-27): by vote,
        // with who voted and how; agreed by everyone, with how many were present; none marked: still to be approved.
        val approval = reportApproval(meetings, year)
        add(when {
            agm == null || approval == null -> s(R.string.reports_fill_approval_pending)
            approval.how == mv.mns.ngo.data.Decision.BY_VOTE -> context.getString(R.string.reports_fill_approved_votes, reportDate(context, agm.date),
                approval.inFavour + approval.against + approval.abstained, approval.inFavour, approval.against, approval.abstained)
            else -> context.getString(R.string.reports_fill_approved_at, reportDate(context, agm.date), agm.present.size)
        })
        val signing = mv.mns.ngo.data.ReportSigners.of(h, positionOrder, leftOut)
        if (signing.isNotEmpty()) {
            add("")
            add("${s(R.string.reports_fill_position)} | ${s(R.string.reports_fill_name)} | ${s(R.string.reports_fill_signature)}")
            signing.forEach { add("${it.position} | ${it.name} | ") }
        }
        // The ministry's form says who signs when no committee is registered (owner's 2025 report, under the table).
        add(s(R.string.reports_fill_founders_note))
        add("")
        add("${s(R.string.reports_fill_prepared)} | ${s(R.string.reports_fill_checked)}")
        listOf(R.string.reports_fill_signature_line, R.string.reports_fill_name_line, R.string.reports_fill_position_line, R.string.reports_fill_date_line)
            .forEach { add("${s(it)} | ${s(it)}") }
    }
}

/**
 * The year's statement as three tables (per currency): money received (the balance at the start, then
 * each kind as [c] incomeAs chooses: each giver, one line with how many gave, or each event), money
 * spent (grouped as [c] groupBy chooses, each group with its rows and total), and the totals with the
 * balance at the end.
 */
@Composable
private fun statementLines(statements: List<mv.mns.ngo.data.YearStatement>, c: mv.mns.ngo.data.SectionChoices): List<String> {
    val byKind = c.groupBy == mv.mns.ngo.data.SectionChoices.BY_KIND
    val context = LocalContext.current
    val others = stringResource(R.string.reports_fill_others)
    val wellWisher = stringResource(R.string.finance_well_wisher)
    // Gifts not tied to an event, as the 2025 report said them ("given by well-wishers"), not "not for an event".
    val notForEvent = stringResource(R.string.reports_fill_given_generally)
    val otherSpending = stringResource(R.string.reports_fill_other_spending)
    val total = stringResource(R.string.reports_fill_total)
    val amount = stringResource(R.string.reports_fill_amount)
    val words = listOf(R.string.reports_fill_money_in, R.string.reports_fill_opening, R.string.reports_fill_money_out,
        R.string.reports_fill_total_in, R.string.reports_fill_total_out, R.string.reports_fill_closing).map { stringResource(it) }
    val names = statements.flatMap { st -> st.income.map { it.title } + st.spending.flatMap { g -> listOf(g.title) + g.rows.map { it.first } } }.distinct()
        .associateWith { kindName(it) }
    val inCurrency = statements.map { stringResource(R.string.reports_fill_in_currency, it.currency) }
    return buildList {
        statements.forEachIndexed { n, st ->
            fun money(v: Long) = "${Money.shown(v)} ${st.currency}".trim()
            if (statements.size > 1) add(inCurrency[n])
            add("${words[0]} | $amount")
            add("${words[1]} | ${money(st.opening)}")
            st.income.forEachIndexed { i, g ->
                // Sales are counted as sales, gifts as givers ("47 givers", "5 sales").
                fun count(n: Int) = context.resources.getQuantityString(if (g.title == "@sales") R.plurals.reports_fill_sales else R.plurals.reports_fill_givers, n, n)
                when (c.incomeShown(g.title)) {
                    // Many small gifts as one line: how many gave and how much ("47 givers | 2,350.00 MVR").
                    mv.mns.ngo.data.SectionChoices.ONE_LINE -> add("${i + 1}. ${names[g.title]}, ${count(g.rows.size)} | ${money(g.total)}")
                    // Each event with how many gave ("Sausage Sizzle, 40 givers | 8,364.00 MVR").
                    mv.mns.ngo.data.SectionChoices.BY_EVENT -> {
                        add("${i + 1}. ${names[g.title]} | ")
                        g.events.forEach { e -> add("${e.name.ifBlank { notForEvent }}, ${count(e.givers)} | ${money(e.total)}") }
                        add("$total | ${money(g.total)}")
                    }
                    // Each event a small heading across the table, each giver named under it ("Road Race 2025" /
                    // "Dhiraagu | 36,831.00 MVR"), then the kind's total: as BVISM's 2025 report the ministry accepted.
                    mv.mns.ngo.data.SectionChoices.EVENT_GIVERS -> {
                        add("${i + 1}. ${names[g.title]} | ")
                        g.events.forEach { e ->
                            add("${e.name.ifBlank { notForEvent }} | ")
                            e.rows.forEach { (who, v) -> add("${if (who == mv.mns.ngo.data.FinanceMath.WELL_WISHER) wellWisher else who.ifBlank { others }} | ${money(v)}") }
                        }
                        add("$total | ${money(g.total)}")
                    }
                    else -> {
                        add("${i + 1}. ${names[g.title]} | ")
                        g.rows.forEach { (who, v) -> add("${if (who == mv.mns.ngo.data.FinanceMath.WELL_WISHER) wellWisher else who.ifBlank { others }} | ${money(v)}") }
                        add("$total | ${money(g.total)}")
                    }
                }
            }
            add("")
            add("${words[2]} | $amount")
            st.spending.forEachIndexed { i, g ->
                // By kind: each kind with what it was spent for; otherwise each budget, programme or label with its kinds.
                add("${i + 1}. ${if (byKind) names[g.title] else g.title.ifBlank { otherSpending }} | ")
                g.rows.forEach { (row, v) -> add("${if (byKind) row.ifBlank { otherSpending } else names[row]} | ${money(v)}") }
                add("$total | ${money(g.total)}")
            }
            add("")
            add("${words[3]} | ${money(st.received)}")
            add("${words[4]} | ${money(st.spent)}")
            add("${words[5]} | ${money(st.closing)}")
            add("")
        }
    }
}

/** Next year's budgets as a table: each plan with its amount per quarter and total, grouped by programme unless [byProgramme] is off. */
@Composable
private fun planLines(plans: List<Budget>, currency: String, byProgramme: Boolean): List<String> {
    if (plans.isEmpty()) return emptyList()
    // Said as proposed (reviewer, 2026-12-27): next year's budgets are plans put forward, not yet approved by the meeting.
    val proposed = stringResource(R.string.reports_fill_plans_proposed)
    val head = listOf(R.string.reports_fill_plan, R.string.reports_fill_q1, R.string.reports_fill_q2, R.string.reports_fill_q3, R.string.reports_fill_q4,
        R.string.reports_fill_total).map { stringResource(it) }
    val otherPlans = stringResource(R.string.reports_fill_other_plans)
    fun money(v: Long) = if (v == 0L) "" else "${Money.shown(v)} $currency".trim()
    fun quarter(b: Budget, q: Int) = b.quarters.getOrNull(q) ?: 0L
    val groups = plans.sortedBy { it.from }.groupBy { if (byProgramme) it.programme.trim() else "" }.toList().sortedBy { it.first.isBlank() }
    val lang = reportTag()
    return buildList {
        add(proposed)
        add("")
        add(head.joinToString(" | "))
        groups.forEach { (programme, list) ->
            if (groups.size > 1 || programme.isNotBlank()) add("${programme.ifBlank { otherPlans }} | ")
            list.forEach { b -> add((listOf(b.nameIn(lang)) + (0..3).map { money(quarter(b, it)) } + money(b.total)).joinToString(" | ")) }
        }
        add((listOf(head[5]) + (0..3).map { q -> money(plans.sumOf { quarter(it, q) }) } + money(plans.sumOf { it.total })).joinToString(" | "))
    }
}

/**
 * "Ali is writing this section.", "Ali is choosing what goes in this section.", or "Ali and Mariyam are working on
 * this section."; null when nobody else is (owner, 2026-11-15: so two people do not unknowingly do the same work).
 */
@Composable
internal fun presenceWords(others: List<mv.mns.ngo.data.ReportPresence>): String? {
    if (others.isEmpty()) return null
    val one = others.singleOrNull()
    return when {
        one?.doing == mv.mns.ngo.data.ReportPresence.WRITING -> stringResource(R.string.report_presence_writing, one.name)
        one != null -> stringResource(R.string.report_presence_sorting, one.name)
        else -> stringResource(R.string.report_presence_many, others.dropLast(1).joinToString(", ") { it.name },
            others.last().name)
    }
}

/**
 * How the official annual report's pages look (owner, 2026-12-20): its own colours or the organisation's, and words,
 * pictures, drawings and shapes on its cover, on every page, or on every page after the cover. Saved at each change.
 */
@Composable
private fun ReportDesignPage(design: mv.mns.ngo.data.DocDesign, look: mv.mns.ngo.data.OrgLook, orgName: String,
                             cover: mv.mns.ngo.ui.documents.DocumentPdf.Writer.() -> Unit, onChange: (mv.mns.ngo.data.DocDesign) -> Unit, onBack: () -> Unit) {
    mv.mns.ngo.ui.Page(top = { ReportHeading(stringResource(R.string.reports_design)) }) {
        Text(stringResource(R.string.reports_design_about), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        mv.mns.ngo.ui.documents.DesignChoices(design, emptyList(), true, look,
            onColours = { main, accent -> onChange(design.copy(main = main, accent = accent)) }) { onChange(it) }
        mv.mns.ngo.ui.documents.ElementsEditor(design, look, orgName, true, cover) { onChange(design.copy(elements = it)) }
        androidx.compose.material3.OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.reports_back))
        }
    }
}

/** A section's words in paragraphs: blank lines part them; words with none are parted by their lines. */
internal object Paragraphs {
    private val BLANK = Regex("\\n\\s*\\n")

    fun of(text: String): Pair<List<String>, String> {
        val blocks = text.trim().split(BLANK).map { it.trim() }.filter { it.isNotEmpty() }
        return if (blocks.size == 1 && blocks[0].contains('\n')) blocks[0].lines().map { it.trim() }.filter { it.isNotEmpty() } to "\n"
        else blocks to "\n\n"
    }

    /** [text] with paragraph [index] made [new] (removed when blank), the rest exactly as they were. */
    fun changed(text: String, index: Int, new: String): String {
        val (parts, joint) = of(text)
        return parts.toMutableList().apply { if (new.isBlank()) removeAt(index) else set(index, new.trim()) }.joinToString(joint)
    }
}

/**
 * The section read paragraph by paragraph (owner, 2026-12-28): each one item, said with its place ("Paragraph 2 of 7"),
 * swiped through one at a time; tapping one opens just it to change, or remove. Saved as the whole words are.
 */
@Composable
private fun ParagraphsPage(title: String, text: String, canEdit: Boolean, busy: Boolean, onChange: (String) -> Unit, onClose: () -> Unit) {
    val (parts, _) = Paragraphs.of(text)
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    var lastEdited by rememberSaveable { mutableStateOf<Int?>(null) }
    var notice by remember { mutableStateOf<Int?>(null) }
    val open = editing
    if (open != null && open < parts.size) {
        var words by rememberSaveable(open) { mutableStateOf(parts[open]) }
        BackHandler { editing = null }
        Page(top = { ReportHeading(stringResource(R.string.reports_paragraph_of, open + 1, parts.size)) }) {
            TextInput(words, { words = it }, stringResource(R.string.reports_paragraph_words), kind = InputKind.Lines, enabled = !busy)
            Button(onClick = { onChange(Paragraphs.changed(text, open, words)); lastEdited = open; notice = R.string.reports_paragraph_saved; editing = null },
                enabled = !busy && words.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.reports_paragraph_save)) }
            OutlinedButton(onClick = { editing = null }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.cancel))
            }
            TextButton(onClick = { onChange(Paragraphs.changed(text, open, "")); lastEdited = null; notice = R.string.reports_paragraph_removed; editing = null },
                enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.reports_paragraph_remove), color = MaterialTheme.colorScheme.error)
            }
        }
        return
    }
    val rows = buildList {
        add(ClassicRow.Action(mv.mns.ngo.ui.BACK, stringResource(R.string.reports_whole_text), onClick = onClose))
        notice?.let { add(ClassicRow.Line("notice", stringResource(it), live = true)) }
        parts.forEachIndexed { i, p ->
            val said = stringResource(R.string.reports_paragraph_of, i + 1, parts.size)
            if (canEdit) add(ClassicRow.Item("p$i", p, said, stringResource(R.string.reports_paragraph_change), onClick = { editing = i }))
            else add(ClassicRow.Line("p$i", "$said. $p"))
        }
    }
    ClassicPage(top = { ReportHeading(title) }, rows = rows, focusId = lastEdited?.let { "p$it" })
}

/** The language the report's words are being made in (the one [inReportLanguage] chose), for names given in it. */
@Composable
private fun reportTag(): String = LocalContext.current.resources.configuration.locales[0].language
